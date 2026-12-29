package com.sbrat.config;

import com.sbrat.core.Fonts;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.core.Theme;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/** Copies your HUD layout, theme and font as a {@link SetupCode}, and uses one a friend sent you. */
public final class SetupShare {
	private SetupShare() {}

	private static boolean known(String id) {
		return HudManager.widgets().stream().anyMatch(w -> w.id.equals(id));
	}

	/** Your setup as it is now. Public for the self-test. */
	public static SetupCode current() {
		SkyToolsConfig c = SkyToolsConfig.get();
		SetupCode code = new SetupCode();
		code.theme = c.look.theme;
		code.font = c.look.font;
		code.backgrounds = c.hud.backgrounds;
		code.smartPresets = c.hud.smartPresets;
		for (HudWidget w : HudManager.widgets()) code.boxes.put(w.id, w.enabled());
		c.hudPositions.forEach((id, p) -> { if (p != null) code.positions.put(id, p); });
		c.hudScales.forEach((id, s) -> { if (s != null) code.scales.put(id, s); });
		c.hudPresets.forEach((place, p) -> code.presets.put(place, p.copy()));
		return code;
	}

	/** Switches to this setup. Public for the self-test. */
	public static void use(SetupCode code) {
		SkyToolsConfig c = SkyToolsConfig.get();
		c.look.theme = SetupCode.pick(code.theme, Theme.names(), c.look.theme);
		c.look.font = SetupCode.pick(code.font, Fonts.NAMES, c.look.font);
		c.hud.backgrounds = code.backgrounds;
		c.hud.smartPresets = code.smartPresets;
		for (HudWidget w : HudManager.widgets()) {
			Boolean on = code.boxes.get(w.id);
			if (on != null && on != w.enabled()) w.setEnabled(on);
		}
		c.hudPositions.clear();
		c.hudPositions.putAll(code.positions);
		c.hudScales.clear();
		c.hudScales.putAll(code.scales);
		c.hudPresets.clear();
		c.hudPresets.putAll(code.presets);
		SkyToolsConfig.save(); // this also applies the theme and the font
	}

	public static void copy() {
		Minecraft.getInstance().keyboardHandler.setClipboard(current().write());
		Notify.chat("Copied your setup code: HUD layout, presets, theme and font. A friend copies it and types /sbr setup paste.");
	}

	public static void paste() {
		SetupCode code = SetupCode.read(Minecraft.getInstance().keyboardHandler.getClipboard(), SetupShare::known);
		if (code == null) {
			Notify.chat(Component.literal("There's no setup code on your clipboard. Copy one first; it starts with SBR1.").withStyle(ChatFormatting.RED));
			return;
		}
		String mine = current().write();
		use(code);
		SkyToolsConfig.get().look.setupBefore = mine;
		SkyToolsConfig.save();
		Notify.chat(Component.literal("You're using the setup you pasted. ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal("[Undo]").withStyle(s -> s.withColor(ChatFormatting.YELLOW)
						.withClickEvent(new ClickEvent.RunCommand("/sbrat setup undo")))));
	}

	/** Back to your own setup from before the last paste; doing it again returns to the pasted one. */
	public static void undo() {
		SetupCode before = SetupCode.read(SkyToolsConfig.get().look.setupBefore, SetupShare::known);
		if (before == null) {
			Notify.chat("You haven't pasted a setup code yet, so there's nothing to undo.");
			return;
		}
		String now = current().write();
		use(before);
		SkyToolsConfig.get().look.setupBefore = now;
		SkyToolsConfig.save();
		Notify.chat("Your setup from before is back.");
	}
}
