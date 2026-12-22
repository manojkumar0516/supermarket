package com.cooldrinks.erp.service;

import com.cooldrinks.erp.config.AppConfig;
import javafx.application.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.function.DoubleConsumer;
import java.util.prefs.Preferences;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipFile;

/**
 * Checks for application updates from a free static manifest (version.json) or GitHub Releases API,
 * creates an automatic database backup before updating, downloads & verifies the new JAR,
 * and performs a safe self-replacing restart while keeping the customer's SQLite database untouched.
 */
public class AppUpdateService {
    private static final Logger logger = LoggerFactory.getLogger(AppUpdateService.class);

    public static final String DEFAULT_UPDATE_URL =
            "https://annachi-pos-updates.guttbrains.workers.dev/version.json";

    private static final String PREF_UPDATE_URL = "updateManifestUrl";

    public record UpdateInfo(String version, String jarUrl, String notes, String sha256) {}

    public record CheckResult(boolean updateAvailable, UpdateInfo info, String message) {}

    private static Preferences prefs() {
        return Preferences.userRoot().node("supermarket-pos");
    }

    public static String getUpdateUrl() {
        String url = prefs().get(PREF_UPDATE_URL, DEFAULT_UPDATE_URL);
        return (url == null || url.isBlank()) ? DEFAULT_UPDATE_URL : url.trim();
    }

    public static void setUpdateUrl(String url) {
        if (url == null || url.isBlank()) {
            prefs().remove(PREF_UPDATE_URL);
        } else {
            prefs().put(PREF_UPDATE_URL, url.trim());
        }
    }

    /** Checks the configured URL for a newer version. Safe to call offline (never throws). */
    public static CheckResult checkForUpdate() {
        return checkForUpdate(getUpdateUrl());
    }

    public static CheckResult checkForUpdate(String manifestUrl) {
        try {
            HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(Duration.ofSeconds(5))
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build();

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(manifestUrl))
                    .timeout(Duration.ofSeconds(10))
                    .header("Accept", "application/json")
                    .header("User-Agent", "Annachi-Supermarket-POS/" + AppConfig.APP_VERSION)
                    .GET()
                    .build();

            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
                return new CheckResult(false, null, "Update server returned HTTP " + resp.statusCode());
            }

            UpdateInfo info = parseManifest(resp.body());
            if (info == null || info.version() == null || info.version().isBlank()) {
                return new CheckResult(false, null, "Could not read version info from update server.");
            }
            if (info.jarUrl() == null || info.jarUrl().isBlank()) {
                return new CheckResult(false, info, "No downloadable JAR found for version " + info.version() + ".");
            }

            if (isNewerVersion(info.version(), AppConfig.APP_VERSION)) {
                return new CheckResult(true, info, "New version v" + info.version() + " is available.");
            }
            return new CheckResult(false, info, "You are on the latest version (v" + AppConfig.APP_VERSION + ").");
        } catch (Exception e) {
            logger.debug("Update check skipped/failed (offline or unreachable): {}", e.getMessage());
            return new CheckResult(false, null, "Offline or update server unreachable.");
        }
    }

    /**
     * Parses either:
     * 1) Simple static version.json: {"version":"2.1.0","jarUrl":"...","notes":"...","sha256":"..."}
     * 2) GitHub Releases API JSON: {"tag_name":"v2.1.0","body":"...","assets":[{"name":"...jar","browser_download_url":"..."}]}
     */
    static UpdateInfo parseManifest(String json) {
        if (json == null || json.isBlank()) return null;

        String version = firstNonBlank(
                extractJsonString(json, "version"),
                extractJsonString(json, "tag_name")
        );
        if (version != null) {
            version = version.trim();
            if (version.startsWith("v") || version.startsWith("V")) {
                version = version.substring(1).trim();
            }
        }

        String jarUrl = extractJsonString(json, "jarUrl");
        if (jarUrl == null || jarUrl.isBlank()) {
            jarUrl = extractGitHubJarAssetUrl(json);
        }

        String notes = firstNonBlank(
                extractJsonString(json, "notes"),
                extractJsonString(json, "body")
        );
        String sha256 = extractJsonString(json, "sha256");

        return new UpdateInfo(version, jarUrl, notes != null ? notes : "", sha256 != null ? sha256 : "");
    }

    /** Compares dot-separated version strings (e.g., "2.1.0" > "2.0.0"). */
    public static boolean isNewerVersion(String remote, String current) {
        List<Integer> rParts = parseVersionParts(remote);
        List<Integer> cParts = parseVersionParts(current);
        int max = Math.max(rParts.size(), cParts.size());
        for (int i = 0; i < max; i++) {
            int r = i < rParts.size() ? rParts.get(i) : 0;
            int c = i < cParts.size() ? cParts.get(i) : 0;
            if (r > c) return true;
            if (r < c) return false;
        }
        return false;
    }

    private static List<Integer> parseVersionParts(String v) {
        List<Integer> parts = new ArrayList<>();
        if (v == null) return parts;
        String clean = v.trim().replaceFirst("^[vV]", "");
        int dash = clean.indexOf('-');
        if (dash > 0) clean = clean.substring(0, dash);
        for (String p : clean.split("\\.")) {
            try {
                parts.add(Integer.parseInt(p.replaceAll("\\D", "")));
            } catch (NumberFormatException e) {
                parts.add(0);
            }
        }
        return parts;
    }

    /**
     * 1. Creates a pre-update SQLite database backup in AppConfig.getBackupDirectory()
     * 2. Downloads the new JAR into a staging file (.jar.new)
     * 3. Verifies ZIP/JAR integrity and optional SHA-256 checksum
     * Returns the staged File ready for applyAndRestart().
     */
    public static File downloadAndStageUpdate(UpdateInfo info, DoubleConsumer progressCallback) throws Exception {
        if (info == null || info.jarUrl() == null || info.jarUrl().isBlank()) {
            throw new IllegalArgumentException("Missing update download URL.");
        }

        // Step 1: Always back up the customer's live SQLite database before touching anything
        try {
            File dbFile = new File(AppConfig.getDbPath());
            if (dbFile.exists()) {
                File backup = BackupService.createBackup(AppConfig.getBackupDirectory());
                logger.info("Pre-update database backup created: {}", backup.getAbsolutePath());
            }
        } catch (Exception e) {
            throw new IOException("Pre-update database backup failed; update aborted to keep data safe: " + e.getMessage(), e);
        }

        // Step 2: Determine staging destination
        File runningJar = getRunningJarFile();
        File stageFile;
        if (runningJar != null && runningJar.getParentFile() != null && runningJar.getParentFile().canWrite()) {
            stageFile = new File(runningJar.getParentFile(), runningJar.getName() + ".new");
        } else {
            File updatesDir = new File(AppConfig.getAppBaseDir(), "updates");
            if (!updatesDir.exists()) updatesDir.mkdirs();
            stageFile = new File(updatesDir, "cooldrinks-erp-1.0.0.jar.new");
        }
        File tempFile = new File(stageFile.getParentFile(), stageFile.getName() + ".part");

        // Step 3: Download with progress
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();

        HttpRequest req = HttpRequest.newBuilder()
                .uri(URI.create(info.jarUrl()))
                .timeout(Duration.ofMinutes(5))
                .header("User-Agent", "Annachi-Supermarket-POS/" + AppConfig.APP_VERSION)
                .GET()
                .build();

        HttpResponse<InputStream> resp = client.send(req, HttpResponse.BodyHandlers.ofInputStream());
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            throw new IOException("Download failed with HTTP " + resp.statusCode());
        }

        long totalBytes = resp.headers().firstValueAsLong("Content-Length").orElse(-1L);
        try (InputStream in = resp.body(); OutputStream out = Files.newOutputStream(tempFile.toPath())) {
            byte[] buf = new byte[16384];
            long read = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
                read += n;
                if (progressCallback != null && totalBytes > 0) {
                    progressCallback.accept(Math.min(1.0, (double) read / totalBytes));
                }
            }
        }

        // Step 4: Verify valid JAR/ZIP structure
        try (ZipFile zf = new ZipFile(tempFile)) {
            if (zf.getEntry("META-INF/MANIFEST.MF") == null) {
                Files.deleteIfExists(tempFile.toPath());
                throw new IOException("Downloaded file is not a valid application JAR.");
            }
        } catch (IOException e) {
            Files.deleteIfExists(tempFile.toPath());
            throw new IOException("Downloaded update package is corrupted: " + e.getMessage(), e);
        }

        // Step 5: Optional SHA-256 verification
        if (info.sha256() != null && !info.sha256().isBlank()) {
            String actualHash = computeSha256(tempFile);
            if (!actualHash.equalsIgnoreCase(info.sha256().trim())) {
                Files.deleteIfExists(tempFile.toPath());
                throw new IOException("Checksum mismatch! Expected " + info.sha256() + ", got " + actualHash);
            }
        }

        Files.move(tempFile.toPath(), stageFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
        if (progressCallback != null) progressCallback.accept(1.0);
        logger.info("Update staged successfully at {}", stageFile.getAbsolutePath());
        return stageFile;
    }

    /**
     * Replaces the running JAR with the staged .new file via a detached OS script and relaunches the app.
     * The SQLite database in AppConfig.getDbPath() is untouched and automatically migrated on next launch.
     */
    public static boolean applyAndRestart(File stagedFile) throws IOException {
        File runningJar = getRunningJarFile();
        if (runningJar == null || !stagedFile.getParentFile().equals(runningJar.getParentFile())) {
            return false;
        }

        String os = System.getProperty("os.name", "").toLowerCase();
        String jarPath = runningJar.getAbsolutePath();
        String newPath = stagedFile.getAbsolutePath();
        String bakPath = jarPath + ".bak";

        if (os.contains("win")) {
            File batLauncher = new File(runningJar.getParentFile(), "Run_Supermarket_POS.bat");
            String relaunchCmd = batLauncher.exists()
                    ? "start \"\" \"" + batLauncher.getAbsolutePath() + "\""
                    : "start \"\" javaw -jar \"" + jarPath + "\"";

            File updaterBat = Files.createTempFile("annachi_pos_update_", ".bat").toFile();
            String script = "@echo off\r\n"
                    + "timeout /t 2 /nobreak >nul\r\n"
                    + "if exist \"" + bakPath + "\" del /f /q \"" + bakPath + "\"\r\n"
                    + "if exist \"" + jarPath + "\" move /y \"" + jarPath + "\" \"" + bakPath + "\"\r\n"
                    + "move /y \"" + newPath + "\" \"" + jarPath + "\"\r\n"
                    + relaunchCmd + "\r\n"
                    + "del \"%~f0\"\r\n";
            Files.writeString(updaterBat.toPath(), script, StandardCharsets.UTF_8);
            new ProcessBuilder("cmd", "/c", "start", "/min", "", updaterBat.getAbsolutePath()).start();
        } else {
            String cmd = "sleep 1 && cp -f '" + escSh(jarPath) + "' '" + escSh(bakPath)
                    + "' && mv -f '" + escSh(newPath) + "' '" + escSh(jarPath)
                    + "' && nohup java -jar '" + escSh(jarPath) + "' >/dev/null 2>&1 &";
            new ProcessBuilder("sh", "-c", cmd).start();
        }

        Platform.runLater(() -> {
            Platform.exit();
            System.exit(0);
        });
        return true;
    }

    public static File getRunningJarFile() {
        try {
            URI uri = AppUpdateService.class.getProtectionDomain().getCodeSource().getLocation().toURI();
            File f = new File(uri);
            if (f.isFile() && f.getName().toLowerCase().endsWith(".jar")) {
                return f;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static String escSh(String s) {
        return s.replace("'", "'\\''");
    }

    private static String computeSha256(File file) throws Exception {
        MessageDigest md = MessageDigest.getInstance("SHA-256");
        try (InputStream in = Files.newInputStream(file.toPath())) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) md.update(buf, 0, n);
        }
        StringBuilder sb = new StringBuilder();
        for (byte b : md.digest()) sb.append(String.format("%02x", b));
        return sb.toString();
    }

    private static String firstNonBlank(String a, String b) {
        return (a != null && !a.isBlank()) ? a : b;
    }

    private static String extractJsonString(String json, String key) {
        Pattern p = Pattern.compile("\"" + Pattern.quote(key) + "\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*)\"");
        Matcher m = p.matcher(json);
        if (m.find()) {
            return unescapeJson(m.group(1));
        }
        return null;
    }

    private static String extractGitHubJarAssetUrl(String json) {
        Pattern p = Pattern.compile("\"browser_download_url\"\\s*:\\s*\"((?:\\\\.|[^\"\\\\])*\\.jar)\"");
        Matcher m = p.matcher(json);
        if (m.find()) {
            return unescapeJson(m.group(1));
        }
        return null;
    }

    private static String unescapeJson(String raw) {
        return raw.replace("\\\"", "\"")
                .replace("\\n", "\n")
                .replace("\\r", "")
                .replace("\\t", "\t")
                .replace("\\\\", "\\");
    }
}
