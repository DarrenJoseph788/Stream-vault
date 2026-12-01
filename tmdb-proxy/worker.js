const ALLOWED_TMDB_PATHS = [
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

    const tmdbCredential = (env.TMDB_API_KEY || "").trim();
    const incomingUrl = new URL(request.url);
    const normalizedPath =
      incomingUrl.pathname
        .replace(/^\/3(?=\/|$)/, "")
        .replace(/\/+$/, "") || "/";

    if (normalizedPath === "/" || normalizedPath === "/health") {
      return Response.json(
        {
          ok: tmdbCredential.length > 0,
          service: "svtv-tmdb-proxy",
          tmdbKeyConfigured: tmdbCredential.length > 0,
          authMode: tmdbCredential.includes(".") ? "v4_bearer" : "v3_api_key",
          testEndpoint: `${incomingUrl.origin}/trending/all/week`
        },
        {
          status: tmdbCredential.length > 0 ? 200 : 500,
          headers: { "Access-Control-Allow-Origin": "*" }
        }
      );
    }

    if (!tmdbCredential) {
      return Response.json(
        { error: "TMDB_API_KEY secret is not configured on proxy worker." },
        { status: 500 }
      );
    }

    const isAllowed = ALLOWED_TMDB_PATHS.some((pattern) =>
      pattern.test(normalizedPath)
    );
    if (!isAllowed) {
      return Response.json(
        { error: "Endpoint not allowed by SVTV TMDB proxy." },
        { status: 403 }
      );
    }

    const upstreamUrl = new URL(`https://api.themoviedb.org/3${normalizedPath}`);
    for (const [key, value] of incomingUrl.searchParams.entries()) {
      if (key !== "api_key") {
        upstreamUrl.searchParams.set(key, value);
      }
    }

    const upstreamHeaders = { Accept: "application/json" };
    if (tmdbCredential.includes(".") || tmdbCredential.length > 40) {
      upstreamHeaders["Authorization"] = `Bearer ${tmdbCredential}`;
    } else {
      upstreamUrl.searchParams.set("api_key", tmdbCredential);
    }

    const upstreamResponse = await fetch(upstreamUrl.toString(), {
      headers: upstreamHeaders,
      cf: { cacheTtl: 300, cacheEverything: true }
    });

    const headers = new Headers(upstreamResponse.headers);
    headers.set("Access-Control-Allow-Origin", "*");
    headers.set("Cache-Control", "public, max-age=300");

    return new Response(upstreamResponse.body, {
      status: upstreamResponse.status,
      headers
    });
  }
};
