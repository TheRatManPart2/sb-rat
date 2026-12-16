package com.sbrat.core;

import com.sbrat.config.SkyToolsConfig;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;

import java.util.List;
import java.util.Map;

/**
 * The game's font (Settings › General › Font). Minecraft's default font is swapped for the one you pick wherever
 * the game asks for it; symbols a font doesn't have (✯ ❤ ⚔…) still come from Minecraft's own font.
 */
public final class Fonts {
	public static final List<String> NAMES = List.of("Minecraft", "Inter", "Nunito", "Rubik", "Open Sans", "Unifont");
	private static final Map<String, FontDescription> FONTS = Map.of(
			"Inter", new FontDescription.Resource(Identifier.fromNamespaceAndPath("sbrat", "inter")),
			"Nunito", new FontDescription.Resource(Identifier.fromNamespaceAndPath("sbrat", "nunito")),
			"Rubik", new FontDescription.Resource(Identifier.fromNamespaceAndPath("sbrat", "rubik")),
			"Open Sans", new FontDescription.Resource(Identifier.fromNamespaceAndPath("sbrat", "open_sans")),
			"Unifont", new FontDescription.Resource(Identifier.withDefaultNamespace("uniform")));
	private static final Map<String, String> BLURBS = Map.of(
			"Minecraft", "the classic blocky look",
			"Inter", "clean and modern, easy to read small",
			"Nunito", "soft and rounded, the friendliest of the bunch",
			"Rubik", "slightly rounded and a little bolder",
			"Open Sans", "plain and familiar, like a web page",
			"Unifont", "Minecraft's pixel font with wider letters");

	private Fonts() {}

	/** A few words about what a font looks like, for the settings screen. */
	public static String blurb(String name) {
		return BLURBS.getOrDefault(name, "");
	}

	/** The font to really use for a font the game asked for (called from FontMixin). */
	public static FontDescription map(FontDescription asked) {
		if (!FontDescription.DEFAULT.equals(asked)) return asked;
		FontDescription chosen = FONTS.get(SkyToolsConfig.get().look.font);
		return chosen == null ? asked : chosen;
	}
}
