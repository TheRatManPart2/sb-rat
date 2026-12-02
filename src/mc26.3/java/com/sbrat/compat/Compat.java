package com.sbrat.compat;

import com.mojang.blaze3d.Blaze3D;
import com.mojang.blaze3d.platform.InputConstants;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;

import java.net.URI;

/**
 * The few Minecraft calls that differ between versions. This copy is for Minecraft 26.3 (keyboard input moved
 * from GLFW to SDL, the particle packet became a record, links take a URI); src/mc26.2 has the same class for
 * 26.2. Everything else in SB-Rat is shared. Keep both copies in step (same methods, same behaviour).
 */
public final class Compat {
	private Compat() {}

	/** A server particle packet, read the same way on every version. */
	public record Particle(ParticleType<?> type, double x, double y, double z, int count) {}

	public static Particle particle(ClientboundLevelParticlesPacket p) {
		return new Particle(p.particle().getType(), p.x(), p.y(), p.z(), p.count());
	}

	/** True while a key (an {@code InputConstants.KEY_*} constant) is held. */
	public static boolean isKeyDown(int key) {
		return InputConstants.isKeyDown(key);
	}

	/** Opens a link in the system browser. */
	public static void openUri(URI uri) {
		Blaze3D.openUri(uri);
	}

	/** Minecraft's "open this link?" screen. */
	public static Screen confirmLinkScreen(BooleanConsumer callback, URI uri) {
		return new ConfirmLinkScreen(callback, uri, true);
	}
}
