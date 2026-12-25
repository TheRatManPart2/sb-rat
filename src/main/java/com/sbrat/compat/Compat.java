package com.sbrat.compat;

import com.sbrat.SkyTools;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket;
import net.minecraft.resources.Identifier;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.net.URI;

/**
 * The few Minecraft calls that differ between the versions SB-Rat supports, so one jar runs on all of them.
 * Each one is looked up once, by name: whichever form the running Minecraft has gets used.
 * (26.3 moved keyboard input from GLFW to SDL, made the particle packet a record, and takes URIs for links.)
 *
 * <p>Everything else in SB-Rat must compile to the same bytecode against every supported version; CI checks that
 * (tools/check_binary_compat.py). If a new Minecraft version changes a call, add it here (looked up by name)
 * rather than splitting the code per version.
 */
public final class Compat {
	private Compat() {}

	private static final MethodHandles.Lookup L = MethodHandles.publicLookup();
	private static final String INPUT = "com.mojang.blaze3d.platform.InputConstants";

	/** A server particle packet, read the same way on every version. dx, dy and dz are its spread (or direction, if count is 0). */
	public record Particle(ParticleType<?> type, double x, double y, double z, int count, double dx, double dy, double dz) {}

	// 26.2: getParticle(), getX()...; 26.3 (record): particle(), x()...
	private static final MethodHandle P_PARTICLE = getter(ClientboundLevelParticlesPacket.class, "getParticle", "particle");
	private static final MethodHandle P_X = getter(ClientboundLevelParticlesPacket.class, "getX", "x");
	private static final MethodHandle P_Y = getter(ClientboundLevelParticlesPacket.class, "getY", "y");
	private static final MethodHandle P_Z = getter(ClientboundLevelParticlesPacket.class, "getZ", "z");
	private static final MethodHandle P_COUNT = getter(ClientboundLevelParticlesPacket.class, "getCount", "count");
	private static final MethodHandle P_DX = getter(ClientboundLevelParticlesPacket.class, "getXDist", "xDist");
	private static final MethodHandle P_DY = getter(ClientboundLevelParticlesPacket.class, "getYDist", "yDist");
	private static final MethodHandle P_DZ = getter(ClientboundLevelParticlesPacket.class, "getZDist", "zDist");

	public static Particle particle(ClientboundLevelParticlesPacket p) {
		try {
			ParticleOptions options = (ParticleOptions) P_PARTICLE.invoke(p);
			return new Particle(options.getType(), ((Number) P_X.invoke(p)).doubleValue(), ((Number) P_Y.invoke(p)).doubleValue(),
					((Number) P_Z.invoke(p)).doubleValue(), ((Number) P_COUNT.invoke(p)).intValue(),
					spread(P_DX, p), spread(P_DY, p), spread(P_DZ, p));
		} catch (Throwable t) {
			throw rethrow(t);
		}
	}

	/** 0 if this version has no such getter, so the helpers that only need the position keep working. */
	private static double spread(MethodHandle getter, ClientboundLevelParticlesPacket p) throws Throwable {
		return getter == null ? 0 : ((Number) getter.invoke(p)).doubleValue();
	}

	// 26.3: InputConstants.isKeyDown(int); 26.2: InputConstants.isKeyDown(Window, int)
	private static final MethodHandle KEY_DOWN_SDL = staticOrNull(INPUT, "isKeyDown", MethodType.methodType(boolean.class, int.class));
	private static final MethodHandle KEY_DOWN_GLFW = KEY_DOWN_SDL != null ? null : staticOrNull(INPUT, "isKeyDown",
			withWindow());

	/** True while a key (a {@link Keys} constant) is held. */
	public static boolean isKeyDown(int key) {
		try {
			if (KEY_DOWN_SDL != null) return (boolean) KEY_DOWN_SDL.invoke(key);
			return (boolean) KEY_DOWN_GLFW.invoke((Object) Minecraft.getInstance().getWindow(), key);
		} catch (Throwable t) {
			throw rethrow(t);
		}
	}

	// 26.3: Blaze3D.openUri(URI); 26.2: Util.getPlatform().openUri(URI)
	private static final MethodHandle OPEN_URI_BLAZE = staticOrNull("com.mojang.blaze3d.Blaze3D", "openUri",
			MethodType.methodType(void.class, URI.class));

	/** Opens a link in the system browser. */
	public static void openUri(URI uri) {
		try {
			if (OPEN_URI_BLAZE != null) {
				OPEN_URI_BLAZE.invoke(uri);
				return;
			}
			var getPlatform = Class.forName("net.minecraft.util.Util").getMethod("getPlatform");
			getPlatform.getReturnType().getMethod("openUri", URI.class).invoke(getPlatform.invoke(null), uri);
		} catch (Throwable t) {
			throw rethrow(t);
		}
	}

	// 26.3: new ConfirmLinkScreen(BooleanConsumer, URI, boolean); 26.2: (BooleanConsumer, String, boolean)
	private static final MethodHandle LINK_SCREEN_URI = constructorOrNull(ConfirmLinkScreen.class,
			MethodType.methodType(void.class, BooleanConsumer.class, URI.class, boolean.class));
	private static final MethodHandle LINK_SCREEN_STRING = LINK_SCREEN_URI != null ? null : constructorOrNull(ConfirmLinkScreen.class,
			MethodType.methodType(void.class, BooleanConsumer.class, String.class, boolean.class));

	/** Minecraft's "open this link?" screen. */
	public static Screen confirmLinkScreen(BooleanConsumer callback, URI uri) {
		try {
			if (LINK_SCREEN_URI != null) return (Screen) LINK_SCREEN_URI.invoke(callback, uri, true);
			return (Screen) LINK_SCREEN_STRING.invoke(callback, uri.toString(), true);
		} catch (Throwable t) {
			throw rethrow(t);
		}
	}

	/** Null if every lookup found a match on this Minecraft, else what's missing (for the self-test). */
	public static String missing() {
		StringBuilder sb = new StringBuilder();
		if (P_PARTICLE == null || P_X == null || P_Y == null || P_Z == null || P_COUNT == null
				|| P_DX == null || P_DY == null || P_DZ == null) sb.append("particle packet getters; ");
		if (KEY_DOWN_SDL == null && KEY_DOWN_GLFW == null) sb.append("InputConstants.isKeyDown; ");
		if (LINK_SCREEN_URI == null && LINK_SCREEN_STRING == null) sb.append("ConfirmLinkScreen constructor; ");
		if (OPEN_URI_BLAZE == null && !hasClass("net.minecraft.util.Util")) sb.append("openUri; ");
		if (BLIT == null) sb.append("GuiGraphicsExtractor.blit; ");
		return sb.isEmpty() ? null : sb.toString();
	}

	// ---- lookups ----

	/**
	 * Draws part of a texture, tinted: the {@code w}×{@code h} piece at (u, v) stretched to {@code drawW}×{@code drawH}.
	 * (26.3 moved RenderPipeline, which this call takes, to another package.)
	 */
	public static void blit(GuiGraphicsExtractor g, Identifier texture, int x, int y, float u, float v, int drawW, int drawH,
							int w, int h, int textureW, int textureH, int tint) {
		try {
			BLIT.invoke(g, texture, x, y, u, v, drawW, drawH, w, h, textureW, textureH, tint);
		} catch (Throwable t) {
			throw rethrow(t);
		}
	}

	private static final MethodHandle BLIT = guiBlit();

	private static MethodHandle guiBlit() {
		try {
			var pipeline = RenderPipelines.class.getField("GUI_TEXTURED");
			MethodHandle blit = L.findVirtual(GuiGraphicsExtractor.class, "blit", MethodType.methodType(void.class, pipeline.getType(), Identifier.class,
					int.class, int.class, float.class, float.class, int.class, int.class, int.class, int.class, int.class, int.class, int.class));
			return MethodHandles.insertArguments(blit, 1, pipeline.get(null));
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	private static MethodHandle getter(Class<?> owner, String... names) {
		for (String name : names) {
			try {
				return L.unreflect(owner.getMethod(name)).asType(MethodType.methodType(Object.class, owner));
			} catch (ReflectiveOperationException ignored) {
			}
		}
		SkyTools.LOGGER.error("SB-Rat compat: no {} on {}", String.join("/", names), owner.getName());
		return null;
	}

	private static MethodHandle staticOrNull(String owner, String name, MethodType type) {
		if (type == null) return null;
		try {
			MethodHandle h = L.findStatic(Class.forName(owner), name, type);
			// isKeyDown(Window, int) is called with the window as an Object, so this class needn't name Window's type
			return h.asType(h.type().erase());
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	private static MethodHandle constructorOrNull(Class<?> owner, MethodType type) {
		try {
			return L.findConstructor(owner, type);
		} catch (ReflectiveOperationException e) {
			return null;
		}
	}

	private static MethodType withWindow() {
		try {
			return MethodType.methodType(boolean.class, Class.forName("com.mojang.blaze3d.platform.Window"), int.class);
		} catch (ClassNotFoundException e) {
			return null;
		}
	}

	private static boolean hasClass(String name) {
		try {
			Class.forName(name, false, Compat.class.getClassLoader());
			return true;
		} catch (ClassNotFoundException e) {
			return false;
		}
	}

	private static RuntimeException rethrow(Throwable t) {
		if (t instanceof RuntimeException r) return r;
		if (t instanceof Error e) throw e;
		return new IllegalStateException(t);
	}
}
