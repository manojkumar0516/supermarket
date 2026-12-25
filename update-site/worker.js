export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (url.pathname.startsWith("/download/")) {
      const key = url.pathname.slice("/download/".length);
      if (!key) {
        return new Response("Missing file key", { status: 400 });
      }
      const obj = await env.annachi_pos_releases.get(key);
      if (!obj) {
        return new Response("File not found", { status: 404 });
      }
      const headers = new Headers();
      obj.writeHttpMetadata(headers);
      headers.set("etag", obj.httpEtag);
      const filename = key.split("/").pop() || "cooldrinks-erp-1.0.0.jar";
      const contentType = filename.toLowerCase().endsWith(".zip")
        ? "application/zip"
        : "application/java-archive";
      headers.set("Content-Type", contentType);
      headers.set("Content-Disposition", `attachment; filename="${filename}"`);
      return new Response(obj.body, { headers });
    }
    return env.ASSETS.fetch(request);
  }
};
