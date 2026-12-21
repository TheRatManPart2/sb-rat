package com.sbrat.api;

/**
 * An SB-Rat addon: a separate mod made to work with SB-Rat. Point an {@code "sbrat:addon"} entrypoint in your
 * fabric.mod.json at a class implementing this, and SB-Rat lists your mod under Tools › Addons (where players turn
 * it on or off) and calls {@link #onSbRatReady()} once SB-Rat has finished loading. See ADDONS.md in the SB-Rat repo.
 *
 * Mods with no code to run can instead add {@code "custom": {"sbrat:addon": true}} to be listed.
 */
public interface SbRatAddon {
	/** Called once, on the client, after SB-Rat has loaded its config and registered its features. */
	default void onSbRatReady() {}
}
