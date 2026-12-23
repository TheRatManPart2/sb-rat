package com.sbrat.debugger;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.util.Locraw;
import com.sbrat.util.SkyblockState;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;

import java.io.IOException;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Stream;

/** Writes everything the debugger knows into one text file. */
final class Report {
	private static final DateTimeFormatter CLOCK = DateTimeFormatter.ofPattern("HH:mm:ss.SSS").withZone(ZoneId.systemDefault());
	private static final DateTimeFormatter FILE = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
	private static final String FEATURES = "com/sbrat/feature";
	/** Features whose memory is about people (chat, party, profiles, the scammer list), so it stays out of reports. */
	private static final List<String> LEFT_OUT = List.of("chat.", "party.", "pv.", "safety.");
	private static final StateReader STATE = new StateReader(Values::known);

	private Report() {}

	static Path folder() {
		return FabricLoader.getInstance().getGameDir().resolve("sbr-debugger");
	}

	/** Reads the game now (call on the game thread) and returns the job that writes the file, for another thread. */
	static Job prepare(String note) {
		StringBuilder now = new StringBuilder();
		section(now, "ABOUT", () -> about(now, note));
		section(now, "RIGHT NOW", () -> rightNow(now));
		section(now, "SB-RAT SETTINGS CHANGED FROM DEFAULT", () -> settings(now));
		section(now, "WHAT SB-RAT'S FEATURES REMEMBER", () -> features(now));
		section(now, "NEARBY ENTITIES", () -> entities(now));
		return new Job(now.toString(), Recorder.ownName(), Recorder.events.copy(), Recorder.menus.copy(), Recorder.actionBar.copy(),
				Recorder.sounds.copy(), Recorder.particles.copy());
	}

	record Job(String now, String ownName, List<Recorder.Event> events, List<Recorder.Event> menus, List<Recorder.Event> bar,
			List<Recorder.Sound> sounds, List<Recorder.Particle> particles) {
		Path write() throws IOException {
			StringBuilder sb = new StringBuilder(now);
			section(sb, "TIMELINE (oldest first)", () -> events.forEach(e -> line(sb, e.time()).append(e.kind()).append(" | ").append(e.text()).append('\n')));
			section(sb, "SB-RAT IN THE GAME LOG", () -> log(sb, ownName));
			section(sb, "MENUS YOU OPENED", () -> menus.forEach(e -> line(sb, e.time()).append(e.text()).append('\n')));
			section(sb, "ACTION BAR", () -> bar.forEach(e -> line(sb, e.time()).append(e.text()).append('\n')));
			section(sb, "SOUNDS (name, pitch, volume)", () -> sounds.forEach(s -> line(sb, s.time()).append(s.name())
					.append(String.format(Locale.ROOT, " %.4f %.2f%n", s.pitch(), s.volume()))));
			section(sb, "PARTICLES (type, count, x y z)", () -> particles.forEach(p -> line(sb, p.time()).append(p.type()).append(' ')
					.append(p.count()).append(String.format(Locale.ROOT, " %.4f %.4f %.4f%n", p.x(), p.y(), p.z()))));
			Files.createDirectories(folder());
			String name = "report-" + LocalDateTime.now().format(FILE);
			Path file = folder().resolve(name + ".txt");
			for (int i = 2; Files.exists(file); i++) file = folder().resolve(name + "-" + i + ".txt");
			Files.writeString(file, sb);
			return file;
		}
	}

	private static StringBuilder line(StringBuilder sb, long time) {
		return sb.append(CLOCK.format(Instant.ofEpochMilli(time))).append("  ");
	}

	/** One part failing doesn't lose the rest of the report. */
	private static void section(StringBuilder sb, String title, Runnable body) {
		sb.append("\n==== ").append(title).append(" ====\n");
		try {
			body.run();
		} catch (RuntimeException | LinkageError e) {
			sb.append("(this part failed: ").append(e).append(")\n");
			Debugger.LOGGER.error("SBR-DEBUGGER: report part \"{}\" failed", title, e);
		}
	}

	private static String version(String mod) {
		return FabricLoader.getInstance().getModContainer(mod).map(m -> m.getMetadata().getVersion().getFriendlyString()).orElse("not installed");
	}

	private static void about(StringBuilder sb, String note) {
		if (!note.isBlank()) sb.append("Note: ").append(Privacy.clean(note, Recorder.ownName())).append('\n');
		sb.append("Saved: ").append(LocalDateTime.now().format(FILE)).append('\n');
		sb.append("SB-Rat ").append(version("sbrat")).append(", SBR-DEBUGGER ").append(version(Debugger.ID))
				.append(", Minecraft ").append(version("minecraft")).append(", Fabric Loader ").append(version("fabricloader"))
				.append(", Fabric API ").append(version("fabric-api")).append('\n');
		sb.append("Java ").append(System.getProperty("java.version")).append(", ").append(System.getProperty("os.name")).append('\n');
		Runtime rt = Runtime.getRuntime();
		sb.append("Memory: ").append((rt.totalMemory() - rt.freeMemory()) >> 20).append(" of ").append(rt.maxMemory() >> 20).append(" MB, FPS: ")
				.append(Minecraft.getInstance().getFps()).append('\n');
		List<String> mods = new ArrayList<>();
		for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
			String id = m.getMetadata().getId();
			if (m.getContainingMod().isEmpty() && !id.equals("java")) mods.add(id + " " + m.getMetadata().getVersion().getFriendlyString());
		}
		mods.sort(null);
		sb.append("Mods: ").append(String.join(", ", mods)).append('\n');
	}

	private static void rightNow(StringBuilder sb) {
		Minecraft mc = Minecraft.getInstance();
		String own = Recorder.ownName();
		sb.append("Hypixel: ").append(SkyblockState.onHypixel()).append(", SkyBlock: ").append(SkyblockState.inSkyblock())
				.append(", dungeon floor: ").append(SkyblockState.dungeonFloor()).append('\n');
		sb.append("Area: ").append(SkyblockState.area()).append(", location: ").append(SkyblockState.location())
				.append(", mode: ").append(Locraw.mode()).append(", map: ").append(Locraw.map()).append(", server: ").append(SkyblockState.serverId()).append('\n');
		if (mc.player != null) {
			sb.append("You: ").append(Values.vec(mc.player.position()))
					.append(String.format(Locale.ROOT, " yaw %.1f pitch %.1f", mc.player.getYRot(), mc.player.getXRot()))
					.append(", holding ").append(Privacy.clean(Values.item(mc.player.getMainHandItem()), own)).append('\n');
		}
		sb.append("Scoreboard:\n");
		for (String l : SkyblockState.sidebar()) sb.append("  | ").append(Privacy.clean(l, own)).append('\n');
		sb.append("Tab list (players left out):\n");
		for (String l : SkyblockState.tabLines()) {
			if (!l.isBlank() && !l.matches("^\\[\\d+] .*")) sb.append("  | ").append(Privacy.clean(l, own)).append('\n');
		}
	}

	/** Only switches and numbers: text settings can hold names, messages or a link of your own. */
	private static void settings(StringBuilder sb) {
		Gson gson = new Gson();
		Map<String, String> now = new TreeMap<>(), standard = new TreeMap<>();
		flatten("", gson.toJsonTree(SkyToolsConfig.get()), now);
		flatten("", gson.toJsonTree(new SkyToolsConfig()), standard);
		now.forEach((k, v) -> {
			String before = standard.get(k);
			if (before != null && !before.equals(v)) sb.append(k).append(" = ").append(v).append(" (default ").append(before).append(")\n");
		});
	}

	private static void flatten(String path, JsonElement e, Map<String, String> out) {
		if (e instanceof JsonObject o) {
			for (var entry : o.entrySet()) flatten(path.isEmpty() ? entry.getKey() : path + "." + entry.getKey(), entry.getValue(), out);
		} else if (e.isJsonPrimitive() && !e.getAsJsonPrimitive().isString()) {
			out.put(path, e.getAsString());
		}
	}

	/** SB-Rat's feature classes as "events.Burrows", from its own jar. */
	static List<String> featureNames() {
		List<Path> roots = new ArrayList<>(FabricLoader.getInstance().getModContainer("sbrat").orElseThrow().getRootPaths());
		// Started from Gradle, SB-Rat's classes are in a folder of their own that isn't one of the mod's roots.
		try {
			Path source = Path.of(SkyTools.class.getProtectionDomain().getCodeSource().getLocation().toURI());
			if (Files.isDirectory(source) && !roots.contains(source)) roots.add(source);
		} catch (URISyntaxException | RuntimeException ignored) {
			// not from a folder: the mod's roots have everything
		}
		Set<String> out = new TreeSet<>();
		for (Path root : roots) {
			Path dir = root.resolve(FEATURES);
			if (!Files.isDirectory(dir)) continue;
			try (Stream<Path> files = Files.walk(dir)) {
				files.map(f -> dir.relativize(f).toString().replace('\\', '/')).filter(n -> n.endsWith(".class") && n.indexOf('$') < 0)
						.map(n -> n.substring(0, n.length() - 6).replace('/', '.'))
						.filter(n -> !n.endsWith("Screen") && LEFT_OUT.stream().noneMatch(n::startsWith)).forEach(out::add);
			} catch (IOException e) {
				Debugger.LOGGER.warn("SBR-DEBUGGER: couldn't list SB-Rat's features", e);
			}
		}
		return List.copyOf(out);
	}

	/** What one feature ("events.Burrows") remembers, as lines. */
	static List<String> feature(String name) {
		List<String> out = new ArrayList<>();
		try {
			String own = Recorder.ownName();
			STATE.read(Class.forName(FEATURES.replace('/', '.') + "." + name)).forEach((k, v) -> out.add(k + " = " + Privacy.clean(v, own)));
		} catch (ClassNotFoundException | RuntimeException | LinkageError e) {
			out.add("(couldn't read: " + e + ")");
		}
		return out;
	}

	private static void features(StringBuilder sb) {
		for (String name : featureNames()) {
			List<String> lines = feature(name);
			if (lines.isEmpty()) continue;
			sb.append(name).append('\n');
			for (String l : lines) sb.append("  ").append(l.replace('\n', ' ')).append('\n');
		}
	}

	private static void entities(StringBuilder sb) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) return;
		List<Entity> near = new ArrayList<>();
		for (Entity e : mc.level.entitiesForRendering()) if (e != mc.player && e.distanceTo(mc.player) < 30) near.add(e);
		near.sort(Comparator.comparingDouble(e -> e.distanceTo(mc.player)));
		String own = Recorder.ownName();
		for (Entity e : near.subList(0, Math.min(near.size(), 100))) {
			sb.append(String.format(Locale.ROOT, "%5.1f blocks  ", e.distanceTo(mc.player))).append(Privacy.clean(Values.entity(e), own))
					.append(" at ").append(Values.vec(e.position())).append('\n');
		}
	}

	/** SB-Rat's own lines and errors from latest.log. Chat lines in the log are skipped. */
	private static void log(StringBuilder sb, String ownName) {
		Path file = FabricLoader.getInstance().getGameDir().resolve("logs").resolve("latest.log");
		String text;
		try {
			if (!Files.isRegularFile(file)) return;
			text = new String(Files.readAllBytes(file), StandardCharsets.UTF_8);
		} catch (IOException e) {
			sb.append("(couldn't read the log: ").append(e.getClass().getSimpleName()).append(")\n");
			return;
		}
		List<String> found = LogLines.about(text);
		for (String entry : found.subList(Math.max(0, found.size() - 300), found.size())) sb.append(Privacy.clean(entry, ownName)).append('\n');
	}
}
