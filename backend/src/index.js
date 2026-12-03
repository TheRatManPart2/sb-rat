// SB-Rat profile backend (Cloudflare Worker).
//
// Holds ONE Hypixel API key as a Worker secret (HYPIXEL_KEY) so the mod never ships a key,
// as Hypixel's API policy requires. It returns Hypixel's /v2/skyblock/profiles response
// verbatim for a given UUID. Everything here is defensive:
//   - only GET /v1/profiles is served; everything else is rejected
//   - the uuid must be exactly 32 hex characters, and no other query parameters are allowed
//   - requests are rate limited per client IP
//   - responses are cached 5 minutes to protect the key's rate limit
//   - upstream responses over 12 MB are refused
//   - no CORS headers: the mod isn't a web page, so other websites can't use this backend from a browser
//   - the key is never put in a response, header, log or error
const HYPIXEL_PROFILES = "https://api.hypixel.net/v2/skyblock/profiles";
const CACHE_SECONDS = 300;
const MAX_BODY_BYTES = 12 * 1024 * 1024;

export default {
	async fetch(request, env, ctx) {
		const url = new URL(request.url);

		if (request.method !== "GET" && request.method !== "HEAD") return json(405, { error: "method_not_allowed" }, { allow: "GET" });
		if (url.pathname === "/" || url.pathname === "/health") return json(200, { ok: true, service: "sb-rat" });
		if (url.pathname !== "/v1/profiles") return json(404, { error: "not_found" });

		const keys = [...url.searchParams.keys()];
		if (keys.length !== 1 || keys[0] !== "uuid") return json(400, { error: "bad_request" });
		const uuid = (url.searchParams.get("uuid") || "").toLowerCase();
		if (!/^[0-9a-f]{32}$/.test(uuid)) return json(400, { error: "bad_uuid" });

		// Per-client rate limit (optional binding; see wrangler.toml).
		if (env.RL) {
			const ip = request.headers.get("cf-connecting-ip") || "unknown";
			const { success } = await env.RL.limit({ key: ip });
			if (!success) return json(429, { error: "rate_limited" }, { "retry-after": "60" });
		}

		// Serve from the edge cache when we can, so repeated views don't spend the key's quota.
		const cacheKey = new Request(url.origin + "/v1/profiles?uuid=" + uuid);
		const cache = caches.default;
		const cached = await cache.match(cacheKey);
		if (cached) return cached;

		if (!env.HYPIXEL_KEY) return json(503, { error: "backend_not_configured" });

		let upstream;
		try {
			upstream = await fetch(HYPIXEL_PROFILES + "?uuid=" + uuid, {
				headers: { "API-Key": env.HYPIXEL_KEY, "User-Agent": "SB-Rat-Backend" },
				redirect: "manual", // never forward the key to another host
				cf: { cacheTtl: 0 },
			});
		} catch (e) {
			return json(502, { error: "upstream_unreachable" });
		}

		if (upstream.status === 429) return json(429, { error: "upstream_rate_limited" });
		if (upstream.status !== 200) return json(502, { error: "upstream_error", status: upstream.status });
		const declared = Number(upstream.headers.get("content-length") || 0);
		if (declared > MAX_BODY_BYTES) return json(502, { error: "upstream_too_large" });

		const body = await upstream.arrayBuffer();
		if (body.byteLength > MAX_BODY_BYTES) return json(502, { error: "upstream_too_large" });
		const resp = new Response(body, {
			status: 200,
			headers: secure({
				"content-type": "application/json; charset=utf-8",
				"cache-control": "public, max-age=" + CACHE_SECONDS,
			}),
		});
		ctx.waitUntil(cache.put(cacheKey, resp.clone()));
		return resp;
	},
};

/** Headers every response gets, so a browser never treats a reply as a page or script. */
function secure(headers) {
	return {
		...headers,
		"x-content-type-options": "nosniff",
		"referrer-policy": "no-referrer",
		"content-security-policy": "default-src 'none'; frame-ancestors 'none'",
		"cross-origin-resource-policy": "same-origin",
	};
}

function json(status, obj, extra = {}) {
	return new Response(JSON.stringify(obj), {
		status,
		headers: secure({ "content-type": "application/json; charset=utf-8", "cache-control": "no-store", ...extra }),
	});
}
