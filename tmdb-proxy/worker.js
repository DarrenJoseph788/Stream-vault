const ALLOWED = [
  /^\/trending\/all\/week$/,
  /^\/movie\/popular$/,
  /^\/movie\/top_rated$/,
  /^\/tv\/popular$/,
  /^\/tv\/top_rated$/,
  /^\/discover\/movie$/,
  /^\/discover\/tv$/,
  /^\/search\/multi$/,
  /^\/movie\/\d+$/,
  /^\/tv\/\d+$/,
  /^\/tv\/\d+\/season\/\d+$/
];

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") {
      return new Response(null, {
        status: 204,
        headers: {
          "Access-Control-Allow-Origin": "*",
          "Access-Control-Allow-Methods": "GET, OPTIONS",
          "Access-Control-Allow-Headers": "Content-Type"
        }
      });
    }

    if (request.method !== "GET") {
      return Response.json({ error: "Method not allowed" }, { status: 405 });
    }

    const key = (env.TMDB_API_KEY || "").trim();
    const url = new URL(request.url);
    const path = url.pathname.replace(/^\/3(?=\/|$)/, "").replace(/\/+$/, "") || "/";

    if (path === "/" || path === "/health") {
      return Response.json(
        {
          ok: key.length > 0,
          service: "svtv-tmdb-proxy",
          tmdbKeyConfigured: key.length > 0,
          authMode: key.includes(".") ? "v4_bearer" : "v3_api_key"
        },
        { status: key.length > 0 ? 200 : 500, headers: { "Access-Control-Allow-Origin": "*" } }
      );
    }

    if (!key) {
      return Response.json({ error: "TMDB_API_KEY secret is not set." }, { status: 500 });
    }

    if (!ALLOWED.some((re) => re.test(path))) {
      return Response.json({ error: "Endpoint not allowed." }, { status: 403 });
    }

    const upstream = new URL("https://api.themoviedb.org/3" + path);
    for (const [k, v] of url.searchParams.entries()) {
      if (k !== "api_key") upstream.searchParams.set(k, v);
    }

    const reqHeaders = { Accept: "application/json" };
    if (key.includes(".") || key.length > 40) {
      reqHeaders["Authorization"] = "Bearer " + key;
    } else {
      upstream.searchParams.set("api_key", key);
    }

    const res = await fetch(upstream.toString(), {
      headers: reqHeaders,
      cf: { cacheTtl: 300, cacheEverything: true }
    });

    const outHeaders = new Headers(res.headers);
    outHeaders.set("Access-Control-Allow-Origin", "*");
    outHeaders.set("Cache-Control", "public, max-age=300");

    return new Response(res.body, { status: res.status, headers: outHeaders });
  }
};
