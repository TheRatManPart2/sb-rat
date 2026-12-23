package com.sbrat.debugger;

import com.sbrat.core.HudWidget;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** A small live box, off until you turn it on with /sbrdebug hud. Moves in SB-Rat's HUD editor like the others. */
final class DebugHud extends HudWidget {
	private boolean on;

	DebugHud() {
		super("sbr_debugger", "Debugger", 4, 40);
	}

	@Override
	public boolean enabled() {
		return on;
	}

	@Override
	public void setEnabled(boolean on) {
		this.on = on;
	}

	@Override
	public boolean visible() {
		return true;
	}

	@Override
	public List<Component> lines() {
		Minecraft mc = Minecraft.getInstance();
		List<Component> out = new ArrayList<>();
		out.add(title("Debugger", ChatFormatting.AQUA));
		out.add(row("FPS", String.valueOf(mc.getFps())));
		out.add(row("Area", SkyblockState.area() + " (" + Locraw.mode() + ")"));
		out.add(row("Server", SkyblockState.serverId()));
		out.add(row("Recorded", Recorder.events.size() + " events, " + Recorder.particles.size() + " particles"));
		if (Watch.guess() != null) out.add(row("Burrow guess", Values.vec(Watch.guess())));
		return out;
	}

	@Override
	public List<Component> exampleLines() {
		return List.of(title("Debugger", ChatFormatting.AQUA), row("FPS", "144"), row("Area", "Hub (hub)"), row("Server", "m12A"),
				row("Recorded", "812 events, 9640 particles"));
	}

	private static Component row(String label, String value) {
		return Component.literal(label + ": ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(value).withStyle(ChatFormatting.WHITE));
	}
}
