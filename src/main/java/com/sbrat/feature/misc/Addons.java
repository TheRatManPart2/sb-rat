package com.sbrat.feature.misc;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.update.FinishUpdate;
import com.sbrat.update.UpdateSwaps;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.fabricmc.loader.api.metadata.ModDependency;
import net.fabricmc.loader.api.metadata.ModOrigin;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Tools › Addons: turns the other mods in your mods folder on or off. Off means the jar is renamed to
 * "name.jar.disabled", which Fabric skips; on renames it back. Changes take effect the next time Minecraft starts.
 * Windows keeps a loaded mod's jar locked, so turning one off there is finished by the updater helper as the game
 * closes ({@link UpdateSwaps#queueDisable}).
 */
public final class Addons {
	private static final Logger LOGGER = LoggerFactory.getLogger("SB-Rat");

	/**
	 * One jar in the mods folder. {@code file} is where it is now. {@code on} is whether it'll load next start;
	 * {@code loaded} whether it's running now. {@code neededBy} lists the running mods that can't start without it.
	 */
	public record Mod(Path file, String name, String version, String description, boolean on, boolean loaded,
			boolean self, List<String> neededBy, List<String> needs) {
		public boolean locked() {
			return self || (on && !neededBy.isEmpty());
		}

		public boolean restartPending() {
			return on != loaded;
		}
	}

	/** Mod ids every setup has without a jar in the mods folder. */
	private static final Set<String> BUILT_IN = Set.of("minecraft", "java", "fabricloader", "fabric-loader", "mixinextras");

	private Addons() {}

	public static Path modsDir() {
		return FabricLoader.getInstance().getGameDir().resolve("mods");
	}

	/** "Foo.jar.disabled" → "Foo.jar"; anything else unchanged. */
	public static String baseName(String fileName) {
		return fileName.endsWith(FinishUpdate.DISABLED_SUFFIX)
				? fileName.substring(0, fileName.length() - FinishUpdate.DISABLED_SUFFIX.length()) : fileName;
	}

	/** The jars and turned-off jars in the mods folder, SB-Rat first, then by name. */
	public static List<Mod> scan() {
		Path dir = modsDir();
		Map<Path, ModContainer> loadedByFile = new HashMap<>();
		Map<String, String> providerName = new HashMap<>();
		for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
			if (m.getOrigin().getKind() != ModOrigin.Kind.PATH) continue;
			for (Path p : m.getOrigin().getPaths()) loadedByFile.put(norm(p), m);
		}
		for (ModContainer m : FabricLoader.getInstance().getAllMods()) {
			for (String id : ids(m)) providerName.putIfAbsent(id, m.getMetadata().getName());
		}

		List<Path> files = new ArrayList<>();
		try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir)) {
			for (Path p : ds) {
				String n = p.getFileName().toString();
				if (!Files.isRegularFile(p) || n.startsWith(".")) continue;
				if (n.endsWith(".jar") || n.endsWith(".jar" + FinishUpdate.DISABLED_SUFFIX)) files.add(p);
			}
		} catch (IOException e) {
			LOGGER.warn("Could not list the mods folder: {}", e.toString());
			return List.of();
		}

		// Which running mods each running jar is needed by (only mods that will still load next time count).
		Map<Path, Set<String>> neededBy = new HashMap<>();
		Map<String, Path> fileOfId = new HashMap<>();
		for (Map.Entry<Path, ModContainer> e : loadedByFile.entrySet()) {
			for (String id : ids(e.getValue())) fileOfId.putIfAbsent(id, e.getKey());
		}
		for (Map.Entry<Path, ModContainer> e : loadedByFile.entrySet()) {
			if (!Files.exists(e.getKey()) || UpdateSwaps.isDisableQueued(e.getKey())) continue;
			for (String dep : depends(e.getValue())) {
				Path provider = fileOfId.get(dep);
				if (provider == null || provider.equals(e.getKey())) continue;
				neededBy.computeIfAbsent(provider, k -> new LinkedHashSet<>()).add(e.getValue().getMetadata().getName());
			}
		}
		Set<String> willLoad = new HashSet<>(BUILT_IN);
		for (Map.Entry<Path, ModContainer> e : loadedByFile.entrySet()) {
			if (Files.exists(e.getKey()) && !UpdateSwaps.isDisableQueued(e.getKey())) willLoad.addAll(ids(e.getValue()));
		}
		Map<Path, JsonObject> metas = new HashMap<>();
		for (Path p : files) {
			JsonObject meta = running(loadedByFile, p) != null ? null : readMeta(p);
			if (meta == null) continue;
			metas.put(p, meta);
			if (p.getFileName().toString().endsWith(".jar")) willLoad.addAll(jsonIds(meta));
		}

		List<Mod> out = new ArrayList<>();
		for (Path p : files) {
			String n = p.getFileName().toString();
			boolean on = n.endsWith(".jar") && !UpdateSwaps.isDisableQueued(p);
			ModContainer running = running(loadedByFile, p);
			String name = baseName(n);
			String version = "";
			String desc = "";
			List<String> needs = List.of();
			if (running != null) {
				name = running.getMetadata().getName();
				version = running.getMetadata().getVersion().getFriendlyString();
				desc = running.getMetadata().getDescription();
			} else if (metas.containsKey(p)) {
				JsonObject meta = metas.get(p);
				name = str(meta, "name", str(meta, "id", name));
				version = str(meta, "version", "");
				desc = str(meta, "description", "");
				List<String> missing = new ArrayList<>();
				Set<String> own = jsonIds(meta);
				for (String dep : jsonDepends(meta)) {
					if (!willLoad.contains(dep) && !own.contains(dep)) missing.add(providerName.getOrDefault(dep, dep));
				}
				needs = missing;
			}
			boolean self = running != null && "sbrat".equals(running.getMetadata().getId())
					|| FinishUpdate.isSbratJarName(baseName(n));
			Path launched = running == null ? norm(p) : norm(p.resolveSibling(baseName(n)));
			out.add(new Mod(p, name, version, desc == null ? "" : desc, on, running != null, self,
					List.copyOf(neededBy.getOrDefault(launched, Set.of())), needs));
		}
		out.sort(Comparator.comparing((Mod m) -> !m.self()).thenComparing(m -> m.name().toLowerCase(Locale.ROOT)));
		return out;
	}

	/**
	 * Turns a mod on or off. Returns null when done, or a short reason it couldn't be.
	 */
	public static String toggle(Mod m) {
		if (m.self()) return "SB-Rat can't turn itself off.";
		try {
			if (m.on()) {
				if (!m.neededBy().isEmpty()) return "Needed by " + String.join(", ", m.neededBy()) + ".";
				if (m.loaded()) {
					// Other systems let us rename a running jar; Windows doesn't, so it's done as the game closes.
					if (!FinishUpdate.disable(m.file(), 1)) UpdateSwaps.queueDisable(m.file());
				} else if (!FinishUpdate.disable(m.file(), 1)) {
					return "Couldn't rename " + m.file().getFileName() + ".";
				}
			} else if (UpdateSwaps.isDisableQueued(m.file())) {
				UpdateSwaps.unqueueDisable(m.file());
			} else {
				Path on = m.file().resolveSibling(baseName(m.file().getFileName().toString()));
				if (Files.exists(on)) return on.getFileName() + " is already there.";
				Files.move(m.file(), on);
			}
			return null;
		} catch (IOException | RuntimeException e) {
			LOGGER.warn("Could not switch {}: {}", m.file().getFileName(), e.toString());
			return "Couldn't change " + m.file().getFileName() + ".";
		}
	}

	/** The running mod that was started from this jar, also after it was renamed to ".disabled" this session. */
	private static ModContainer running(Map<Path, ModContainer> loadedByFile, Path file) {
		ModContainer m = loadedByFile.get(norm(file));
		return m != null ? m : loadedByFile.get(norm(file.resolveSibling(baseName(file.getFileName().toString()))));
	}

	private static Path norm(Path p) {
		return p.toAbsolutePath().normalize();
	}

	/** The ids a running mod and the mods inside it answer to. */
	private static Set<String> ids(ModContainer m) {
		Set<String> out = new HashSet<>();
		out.add(m.getMetadata().getId());
		out.addAll(m.getMetadata().getProvides());
		for (ModContainer c : m.getContainedMods()) out.addAll(ids(c));
		return out;
	}

	/** What a running mod (and the mods inside it) can't start without, minus what it carries itself. */
	private static Set<String> depends(ModContainer m) {
		Set<String> out = new HashSet<>();
		collectDepends(m, out);
		out.removeAll(ids(m));
		out.removeAll(BUILT_IN);
		return out;
	}

	private static void collectDepends(ModContainer m, Set<String> out) {
		for (ModDependency d : m.getMetadata().getDependencies()) {
			if (d.getKind() == ModDependency.Kind.DEPENDS) out.add(d.getModId());
		}
		for (ModContainer c : m.getContainedMods()) collectDepends(c, out);
	}

	static JsonObject readMeta(Path jar) {
		try (ZipFile zip = new ZipFile(jar.toFile())) {
			ZipEntry e = zip.getEntry("fabric.mod.json");
			if (e == null) return null;
			try (InputStream in = zip.getInputStream(e)) {
				JsonElement el = JsonParser.parseString(new String(in.readNBytes(256 * 1024), StandardCharsets.UTF_8));
				return el.isJsonObject() ? el.getAsJsonObject() : null;
			}
		} catch (IOException | RuntimeException e) {
			return null;
		}
	}

	static Set<String> jsonIds(JsonObject meta) {
		Set<String> out = new HashSet<>();
		String id = str(meta, "id", null);
		if (id != null) out.add(id);
		if (meta.has("provides") && meta.get("provides").isJsonArray()) {
			for (JsonElement e : meta.getAsJsonArray("provides")) if (e.isJsonPrimitive()) out.add(e.getAsString());
		}
		return out;
	}

	static List<String> jsonDepends(JsonObject meta) {
		List<String> out = new ArrayList<>();
		if (!meta.has("depends") || !meta.get("depends").isJsonObject()) return out;
		for (String id : meta.getAsJsonObject("depends").keySet()) if (!BUILT_IN.contains(id)) out.add(id);
		return out;
	}

	private static String str(JsonObject o, String key, String fallback) {
		JsonElement e = o.get(key);
		return e != null && e.isJsonPrimitive() ? e.getAsString() : fallback;
	}
}
