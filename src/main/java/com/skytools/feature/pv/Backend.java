package com.skytools.feature.pv;

import com.skytools.config.SkyToolsConfig;

/**
 * Where the profile viewer gets its data.
 *
 * For a PUBLIC release, set {@link #DEFAULT_URL} to your deployed Cloudflare Worker URL
 * (see RELEASE.md and backend/README.md) before building the jar. Players then need nothing:
 * the mod asks your server, which holds the one API key. Hypixel's policy forbids shipping a key
 * in the mod, so this is how a published build must work.
 *
 * The in-game command {@code /skytools pvbackend <url>} overrides this at runtime (handy while
 * testing). A developer with their own key can instead use {@code /skytools apikey} to query
 * Hypixel directly, with no backend.
 */
public final class Backend {
	/** Baked-in backend URL for release builds. Leave empty for source; the owner sets it before publishing. */
	public static final String DEFAULT_URL = "";

	private Backend() {}

	/** The backend base URL to use: the runtime override if set, otherwise the baked-in default. Never ends with '/'. */
	public static String url() {
		String configured = SkyToolsConfig.get().profileViewer.backendUrl;
		String url = configured != null && !configured.isBlank() ? configured.trim() : DEFAULT_URL;
		while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
		return url;
	}

	public static boolean configured() {
		return !url().isEmpty();
	}
}
