package com.cooldrinks.erp.service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Consumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Offline-first English -> Tamil translator for supermarket product names.
 * Combines a grocery/retail dictionary, unit conversion (g/kg/ml/l), phonetic transliteration
 * for brand names, and optional non-blocking online enhancement when internet is available.
 */
public final class TamilTranslator {

    private static final Map<String, String> WORD_DICT = new LinkedHashMap<>();
    private static final Pattern TOKEN_PATTERN = Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(kg|kgs|gm|gms|g|ml|ltr|l|pcs|pc|pack|pkt)\\b", Pattern.CASE_INSENSITIVE);
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofMillis(1500))
            .build();

    static {
        // Common supermarket groceries, staples, dairy, beverages, personal care, household
        WORD_DICT.put("milk", "பால்");
        WORD_DICT.put("curd", "தயிர்");
        WORD_DICT.put("butter", "வெண்ணெய்");
        WORD_DICT.put("ghee", "நெய்");
        WORD_DICT.put("cheese", "சீஸ்");
        WORD_DICT.put("paneer", "பன்னீர்");
        WORD_DICT.put("rice", "அரிசி");
        WORD_DICT.put("basmati", "பாஸ்மதி");
        WORD_DICT.put("boiled", "புழுங்கல்");
        WORD_DICT.put("raw", "பச்சரிசி");
        WORD_DICT.put("wheat", "கோதுமை");
        WORD_DICT.put("atta", "கோதுமை மாவு");
        WORD_DICT.put("flour", "மாவு");
        WORD_DICT.put("maida", "மைதா");
        WORD_DICT.put("rava", "ரவை");
        WORD_DICT.put("suji", "ரவை");
        WORD_DICT.put("sugar", "சர்க்கரை");
        WORD_DICT.put("jaggery", "வெல்லம்");
        WORD_DICT.put("salt", "உப்பு");
        WORD_DICT.put("oil", "எண்ணெய்");
        WORD_DICT.put("refined", "சுத்திகரிக்கப்பட்ட");
        WORD_DICT.put("sunflower", "சூரியகாந்தி");
        WORD_DICT.put("groundnut", "கடலை");
        WORD_DICT.put("coconut", "தேங்காய்");
        WORD_DICT.put("gingelly", "நல்லெண்ணெய்");
        WORD_DICT.put("sesame", "எள்");
        WORD_DICT.put("mustard", "கடுகு");
        WORD_DICT.put("cumin", "சீரகம்");
        WORD_DICT.put("pepper", "மிளகு");
        WORD_DICT.put("chilli", "மிளகாய்");
        WORD_DICT.put("chili", "மிளகாய்");
        WORD_DICT.put("turmeric", "மஞ்சள்");
        WORD_DICT.put("coriander", "கொத்தமல்லி");
        WORD_DICT.put("tamarind", "புளி");
        WORD_DICT.put("garlic", "பூண்டு");
        WORD_DICT.put("ginger", "இஞ்சி");
        WORD_DICT.put("onion", "வெங்காயம்");
        WORD_DICT.put("tomato", "தக்காளி");
        WORD_DICT.put("potato", "உருளைக்கிழங்கு");
        WORD_DICT.put("lemon", "எலுமிச்சை");
        WORD_DICT.put("powder", "தூள்");
        WORD_DICT.put("masala", "மசாலா");
        WORD_DICT.put("sambar", "சாம்பார்");
        WORD_DICT.put("rasam", "ரசம்");
        WORD_DICT.put("dal", "பருப்பு");
        WORD_DICT.put("dhal", "பருப்பு");
        WORD_DICT.put("toor", "துவரம்");
        WORD_DICT.put("moong", "பாசிப்");
        WORD_DICT.put("urad", "உளுந்து");
        WORD_DICT.put("chana", "கடலை");
        WORD_DICT.put("gram", "கடலை");
        WORD_DICT.put("tea", "தேயிலை");
        WORD_DICT.put("coffee", "காபி");
        WORD_DICT.put("water", "தண்ணீர்");
        WORD_DICT.put("juice", "ஜூஸ்");
        WORD_DICT.put("soda", "சோடா");
        WORD_DICT.put("cola", "கோலா");
        WORD_DICT.put("drink", "பானம்");
        WORD_DICT.put("biscuit", "பிஸ்கட்");
        WORD_DICT.put("biscuits", "பிஸ்கட்");
        WORD_DICT.put("bread", "பிரெட்");
        WORD_DICT.put("cake", "கேக்");
        WORD_DICT.put("chocolate", "சாக்லேட்");
        WORD_DICT.put("sweet", "இனிப்பு");
        WORD_DICT.put("honey", "தேன்");
        WORD_DICT.put("jam", "ஜாம்");
        WORD_DICT.put("pickle", "ஊறுகாய்");
        WORD_DICT.put("noodles", "நூடுல்ஸ்");
        WORD_DICT.put("vermicelli", "சேமியா");
        WORD_DICT.put("semi", "சேமியா");
        WORD_DICT.put("egg", "முட்டை");
        WORD_DICT.put("eggs", "முட்டை");
        WORD_DICT.put("soap", "சோப்பு");
        WORD_DICT.put("shampoo", "ஷாம்பு");
        WORD_DICT.put("paste", "பற்பசை");
        WORD_DICT.put("toothpaste", "பற்பசை");
        WORD_DICT.put("brush", "பிரஷ்");
        WORD_DICT.put("detergent", "சலவைத் தூள்");
        WORD_DICT.put("liquid", "திரவம்");
        WORD_DICT.put("cleaner", "கிளீனர்");
        WORD_DICT.put("cream", "கிரீம்");
        WORD_DICT.put("lotion", "லோஷன்");
        WORD_DICT.put("chips", "சிப்ஸ்");
        WORD_DICT.put("mixture", "மிக்சர்");
        WORD_DICT.put("murukku", "முறுக்கு");
        WORD_DICT.put("gold", "கோல்ட்");
        WORD_DICT.put("blue", "நீலம்");
        WORD_DICT.put("green", "பச்சை");
        WORD_DICT.put("red", "சிவப்பு");
        WORD_DICT.put("white", "வெள்ளை");
        WORD_DICT.put("black", "கருப்பு");
        WORD_DICT.put("fresh", "ஃபிரெஷ்");
        WORD_DICT.put("pure", "சுத்தமான");
        WORD_DICT.put("special", "ஸ்பெஷல்");
        WORD_DICT.put("super", "சூப்பர்");
        WORD_DICT.put("mini", "மினி");
        WORD_DICT.put("family", "ஃபேமிலி");
        WORD_DICT.put("pack", "பேக்");
        WORD_DICT.put("pouch", "பவுச்");
        WORD_DICT.put("bottle", "பாட்டில்");
        WORD_DICT.put("tin", "டின்");
        WORD_DICT.put("box", "பாக்ஸ்");
    }

    private TamilTranslator() {}

    /** Instant offline English-to-Tamil conversion (dictionary + unit conversion + phonetic transliteration). */
    public static String translateOffline(String english) {
        if (english == null || english.trim().isEmpty()) return "";

        // Normalize unit tokens like "500 ml" -> "500மி.லி"
        StringBuffer unitNormalized = new StringBuffer();
        Matcher m = TOKEN_PATTERN.matcher(english.trim());
        while (m.find()) {
            String num = m.group(1);
            String u = m.group(2).toLowerCase();
            String taUnit = switch (u) {
                case "kg", "kgs" -> "கிலோ";
                case "g", "gm", "gms" -> "கி";
                case "ml" -> "மி.லி";
                case "l", "ltr" -> "லி";
                case "pcs", "pc" -> "எண்";
                case "pack", "pkt" -> "பேக்";
                default -> u;
            };
            m.appendReplacement(unitNormalized, Matcher.quoteReplacement(" " + num + taUnit + " "));
        }
        m.appendTail(unitNormalized);

        String[] words = unitNormalized.toString().trim().split("\\s+");
        StringBuilder out = new StringBuilder();
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (out.length() > 0) out.append(" ");

            // Already Tamil or numeric/unit
            if (containsTamil(w) || w.matches("[0-9.+\\-/]+")) {
                out.append(w);
                continue;
            }
            String lower = w.toLowerCase().replaceAll("[^a-z]", "");
            if (!lower.isEmpty() && WORD_DICT.containsKey(lower)) {
                out.append(WORD_DICT.get(lower));
            } else {
                out.append(transliterateWord(w));
            }
        }
        return out.toString().trim();
    }

    /**
     * Translates offline immediately, then attempts non-blocking online translation for higher accuracy.
     * Both callbacks run on background/caller-safe flow; caller should wrap UI updates in Platform.runLater.
     */
    public static void translateAsync(String english, Consumer<String> onResult) {
        if (english == null || english.trim().isEmpty()) {
            onResult.accept("");
            return;
        }
        String offline = translateOffline(english);
        onResult.accept(offline);

        Thread t = new Thread(() -> {
            String online = fetchOnlineTamil(english.trim());
            if (online != null && !online.isBlank() && containsTamil(online)) {
                onResult.accept(online.trim());
            }
        }, "tamil-translate");
        t.setDaemon(true);
        t.start();
    }

    private static String fetchOnlineTamil(String text) {
        try {
            String encoded = URLEncoder.encode(text, StandardCharsets.UTF_8);
            String url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=en&tl=ta&dt=t&q=" + encoded;
            HttpRequest req = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofMillis(2000))
                    .GET()
                    .build();
            HttpResponse<String> resp = HTTP.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (resp.statusCode() != 200) return null;
            String body = resp.body();
            // Response format: [[["தமிழ்...","English...",null,null,1]],...]
            if (body != null && body.startsWith("[[[\"")) {
                StringBuilder sb = new StringBuilder();
                int idx = 0;
                while (idx < body.length()) {
                    int start = body.indexOf("[\"", idx);
                    if (start < 0) break;
                    int qStart = start + 2;
                    int qEnd = findUnescapedQuote(body, qStart);
                    if (qEnd < 0) break;
                    String seg = body.substring(qStart, qEnd)
                            .replace("\\n", " ")
                            .replace("\\\"", "\"")
                            .replace("\\\\", "\\");
                    if (containsTamil(seg)) {
                        sb.append(seg);
                    }
                    int nextLine = body.indexOf("],[", qEnd);
                    if (nextLine < 0) break;
                    idx = nextLine + 2;
                }
                String res = sb.toString().trim();
                return res.isEmpty() ? null : res;
            }
        } catch (Exception ignored) {}
        return null;
    }

    private static int findUnescapedQuote(String s, int from) {
        for (int i = from; i < s.length(); i++) {
            if (s.charAt(i) == '"' && (i == 0 || s.charAt(i - 1) != '\\')) return i;
        }
        return -1;
    }

    private static boolean containsTamil(String s) {
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c >= '\u0B80' && c <= '\u0BFF') return true;
        }
        return false;
    }

    /** Phonetic English -> Tamil script transliteration for brand/proper names. */
    private static String transliterateWord(String raw) {
        String s = raw.toLowerCase();
        StringBuilder sb = new StringBuilder();
        int i = 0;
        boolean startOfWord = true;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (!Character.isLetter(c)) {
                sb.append(c);
                i++;
                startOfWord = true;
                continue;
            }

            // 2-letter consonant clusters
            String two = (i + 1 < s.length()) ? s.substring(i, i + 2) : "";
            String cons = null;
            int step = 1;
            switch (two) {
                case "ch", "sh" -> { cons = two.equals("ch") ? "ச" : "ஷ"; step = 2; }
                case "th", "dh" -> { cons = "த"; step = 2; }
                case "bh" -> { cons = "ப"; step = 2; }
                case "gh" -> { cons = "க"; step = 2; }
                case "kh" -> { cons = "க"; step = 2; }
                case "ph" -> { cons = "ஃப"; step = 2; }
                case "ng" -> { cons = "ங்"; step = 2; }
                case "nj" -> { cons = "ஞ்"; step = 2; }
                default -> {}
            }

            if (cons == null) {
                cons = switch (c) {
                    case 'k', 'c', 'q' -> "க";
                    case 'g' -> "க";
                    case 'j' -> "ஜ";
                    case 't' -> "ட";
                    case 'd' -> "ட";
                    case 'n' -> "ந";
                    case 'p', 'b' -> "ப";
                    case 'f' -> "ஃப";
                    case 'm' -> "ம";
                    case 'y' -> "ய";
                    case 'r' -> "ர";
                    case 'l' -> "ல";
                    case 'v', 'w' -> "வ";
                    case 's' -> "ச";
                    case 'z' -> "ஸ";
                    case 'h' -> "ஹ";
                    case 'x' -> "க்ஸ";
                    default -> null;
                };
            }

            if (cons != null) {
                i += step;
                // Check following vowel
                String v = readVowel(s, i);
                if (v != null) {
                    String matra = vowelMatra(v);
                    sb.append(cons).append(matra);
                    i += v.length();
                } else {
                    // Doubled consonant or end-of-word gets pulli
                    sb.append(cons).append("்");
                }
                startOfWord = false;
            } else {
                // Standalone vowel
                String v = readVowel(s, i);
                if (v != null) {
                    sb.append(startOfWord ? independentVowel(v) : vowelMatra(v));
                    i += v.length();
                } else {
                    i++;
                }
                startOfWord = false;
            }
        }
        return sb.toString();
    }

    private static String readVowel(String s, int i) {
        if (i >= s.length()) return null;
        if (i + 1 < s.length()) {
            String two = s.substring(i, i + 2);
            if (two.equals("aa") || two.equals("ee") || two.equals("oo") || two.equals("ai") || two.equals("au") || two.equals("ou")) {
                return two;
            }
        }
        char c = s.charAt(i);
        if (c == 'a' || c == 'e' || c == 'i' || c == 'o' || c == 'u') return String.valueOf(c);
        return null;
    }

    private static String independentVowel(String v) {
        return switch (v) {
            case "a" -> "அ";
            case "aa" -> "ஆ";
            case "i" -> "இ";
            case "ee" -> "ஈ";
            case "u" -> "உ";
            case "oo" -> "ஊ";
            case "e" -> "எ";
            case "ai" -> "ஐ";
            case "o" -> "ஒ";
            case "au", "ou" -> "ஔ";
            default -> "அ";
        };
    }

    private static String vowelMatra(String v) {
        return switch (v) {
            case "a" -> "";
            case "aa" -> "ா";
            case "i" -> "ி";
            case "ee" -> "ீ";
            case "u" -> "ு";
            case "oo" -> "ூ";
            case "e" -> "ெ";
            case "ai" -> "ை";
            case "o" -> "ொ";
            case "au", "ou" -> "ௌ";
            default -> "";
        };
    }
}
