package com.sbrat.compat;

/**
 * Minecraft's key and mouse-button codes, read from {@code InputConstants} when the game runs.
 *
 * <p>Use these, never {@code InputConstants.KEY_*} directly: those are compile-time constants, so javac copies the
 * number into SB-Rat's code, and the numbers differ between versions (26.2 uses GLFW codes, 26.3 SDL ones). These
 * fields aren't constants, so the running Minecraft's value is used. Add a field here when you need another key.
 */
public final class Keys {
	private Keys() {}

	public static final int KEY_BACKSPACE = get("KEY_BACKSPACE");
	public static final int KEY_DELETE = get("KEY_DELETE");
	public static final int KEY_DOWN = get("KEY_DOWN");
	public static final int KEY_END = get("KEY_END");
	public static final int KEY_ESCAPE = get("KEY_ESCAPE");
	public static final int KEY_F = get("KEY_F");
	public static final int KEY_F4 = get("KEY_F4");
	public static final int KEY_HOME = get("KEY_HOME");
	public static final int KEY_J = get("KEY_J");
	public static final int KEY_K = get("KEY_K");
	public static final int KEY_Y = get("KEY_Y");
	public static final int KEY_L = get("KEY_L");
	public static final int KEY_LALT = get("KEY_LALT");
	public static final int KEY_LEFT = get("KEY_LEFT");
	public static final int KEY_NUMPADENTER = get("KEY_NUMPADENTER");
	public static final int KEY_O = get("KEY_O");
	public static final int KEY_P = get("KEY_P");
	public static final int KEY_PAGEDOWN = get("KEY_PAGEDOWN");
	public static final int KEY_PAGEUP = get("KEY_PAGEUP");
	public static final int KEY_R = get("KEY_R");
	public static final int KEY_RALT = get("KEY_RALT");
	public static final int KEY_RETURN = get("KEY_RETURN");
	public static final int KEY_RIGHT = get("KEY_RIGHT");
	public static final int KEY_TAB = get("KEY_TAB");
	public static final int KEY_UP = get("KEY_UP");
	public static final int KEY_V = get("KEY_V");
	public static final int KEY_Z = get("KEY_Z");
	public static final int MOUSE_BUTTON_LEFT = get("MOUSE_BUTTON_LEFT");
	public static final int MOUSE_BUTTON_RIGHT = get("MOUSE_BUTTON_RIGHT");

	private static int get(String name) {
		try {
			return Class.forName("com.mojang.blaze3d.platform.InputConstants").getField(name).getInt(null);
		} catch (ReflectiveOperationException e) {
			com.sbrat.SkyTools.LOGGER.error("SB-Rat: InputConstants.{} is missing on this Minecraft version", name);
			return -1;
		}
	}
}
