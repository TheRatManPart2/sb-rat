package com.sbrat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

/**
 * The dungeon room database used to recognise rooms for secret waypoints: Skyblocker's room files (each
 * room's notable blocks and its secrets), which are derived from DungeonRoomsMod. They're GPL/LGPL data, so
 * SB-Rat doesn't bundle them: it downloads them from one pinned Skyblocker commit the first time you need a
 * room shape, checks every file against the sha256 in {@code assets/sbrat/data/dungeon_rooms.txt}, and keeps
 * them in {@code config/sbrat/cache/dungeon-rooms}. See THIRD_PARTY_NOTICES.md.
 */
public final class DungeonRoomData {
	public static final String COMMIT = "2ba8ff93cfdda05e9f0a33ac53edb36b0a874fbf";
	private static final String BASE = "https://raw.githubusercontent.com/SkyblockerMod/Skyblocker/" + COMMIT
			+ "/src/main/resources/assets/skyblocker/dungeons/catacombs/";
	private static final int MAX_FILE_BYTES = 4 * 1024 * 1024;
	private static final int MAX_RAW_BYTES = 16 * 1024 * 1024;
	private static final int MAX_BLOCKS = 2_000_000;

	/** One file in the index. */
	public record Entry(String shape, String file, String sha256, int size) {}
	/** A secret or route spot, in room coordinates. */
	public record Secret(String name, String category, int x, int y, int z) {}
	/** A room: its id ("archway-3"), display name, sorted notable blocks and secrets. */
	public record Room(String shape, String id, String name, int[] blocks, List<Secret> secrets) {}

	private static volatile List<Entry> index;
	private static final Map<String, CompletableFuture<List<Room>>> SHAPES = new ConcurrentHashMap<>();
	private static final Map<String, Long> FAILED_AT = new ConcurrentHashMap<>();
	private static final ExecutorService EXECUTOR = Executors.newSingleThreadExecutor(r -> {
		Thread t = new Thread(r, "SB-Rat dungeon rooms");
		t.setDaemon(true);
		return t;
	});
	private static volatile Runnable onFirstDownload = () -> {};
	private static volatile boolean announced;

	private DungeonRoomData() {}

	/** Called once (on a background thread) when SB-Rat starts downloading room files that aren't cached yet. */
	public static void onFirstDownload(Runnable r) {
		onFirstDownload = r;
	}

	public static List<Entry> index() {
		List<Entry> i = index;
		if (i != null) return i;
		try (InputStream in = DungeonRoomData.class.getResourceAsStream("/assets/sbrat/data/dungeon_rooms.txt")) {
			i = in == null ? List.of() : parseIndex(new String(in.readAllBytes(), StandardCharsets.UTF_8));
		} catch (IOException e) {
			SkyTools.LOGGER.warn("Couldn't read the dungeon room index: {}", e.toString());
			i = List.of();
		}
		index = i;
		return i;
	}

	/** Parses the index ("1x1/admin-0.skeleton <sha256> <bytes>" per line). Public for the self-test. */
	public static List<Entry> parseIndex(String text) {
		List<Entry> out = new ArrayList<>();
		for (String line : text.split("\n")) {
			line = line.trim();
			if (line.isEmpty() || line.startsWith("#")) continue;
			String[] p = line.split("\\s+");
			if (p.length != 3) continue;
			int slash = p[0].indexOf('/');
			if (slash <= 0 || p[0].contains("..") || p[0].indexOf('/', slash + 1) >= 0) continue;
			if (!p[1].matches("[0-9a-f]{64}")) continue;
			out.add(new Entry(p[0].substring(0, slash), p[0].substring(slash + 1), p[1], Integer.parseInt(p[2])));
		}
		return List.copyOf(out);
	}

	/** The rooms of one shape ("1x1", "l-shape", "puzzle"…), downloading any files that aren't cached yet. */
	public static CompletableFuture<List<Room>> shape(String shape) {
		Long failed = FAILED_AT.get(shape);
		if (failed != null && System.currentTimeMillis() - failed < 5 * 60_000L) {
			return CompletableFuture.failedFuture(new IllegalStateException("Retrying in a few minutes"));
		}
		return SHAPES.computeIfAbsent(shape, s -> {
			CompletableFuture<List<Room>> f = CompletableFuture.supplyAsync(() -> loadShape(s), EXECUTOR);
			f.whenComplete((rooms, e) -> {
				if (e != null) {
					SkyTools.LOGGER.warn("Couldn't load the {} dungeon rooms: {}", s, e.toString());
					FAILED_AT.put(s, System.currentTimeMillis());
					SHAPES.remove(s);
				}
			});
			return f;
		});
	}

	/** Frees the loaded rooms (they're read again from the cache next time). */
	public static void unload() {
		SHAPES.entrySet().removeIf(e -> e.getValue().isDone());
	}

	public static boolean loaded() {
		return !SHAPES.isEmpty();
	}

	private static List<Room> loadShape(String shape) {
		List<Entry> entries = index().stream().filter(e -> e.shape().equals(shape)).toList();
		if (entries.isEmpty()) throw new IllegalStateException("No rooms of shape " + shape);
		Map<Entry, byte[]> bytes = new HashMap<>();
		List<Entry> missing = new ArrayList<>();
		for (Entry e : entries) {
			byte[] cached = readCached(e);
			if (cached != null) bytes.put(e, cached);
			else missing.add(e);
		}
		if (!missing.isEmpty() && !announced) {
			announced = true;
			onFirstDownload.run();
		}
		for (int start = 0; start < missing.size(); start += 12) { // a dozen at a time
			Map<Entry, CompletableFuture<byte[]>> batch = new HashMap<>();
			for (Entry e : missing.subList(start, Math.min(missing.size(), start + 12))) {
				batch.put(e, Http.getGithubFile(URI.create(BASE + e.shape() + "/" + e.file()), MAX_FILE_BYTES));
			}
			for (Map.Entry<Entry, CompletableFuture<byte[]>> d : batch.entrySet()) {
				Entry e = d.getKey();
				byte[] b = d.getValue().join();
				if (!sha256(b).equals(e.sha256())) throw new IllegalStateException(e.file() + " didn't match its checksum");
				writeCached(e, b);
				bytes.put(e, b);
			}
		}
		Map<String, byte[]> skeletons = new HashMap<>();
		Map<String, byte[]> infos = new HashMap<>();
		for (Map.Entry<Entry, byte[]> b : bytes.entrySet()) {
			String file = b.getKey().file();
			if (file.endsWith(".skeleton")) skeletons.put(file.substring(0, file.length() - ".skeleton".length()), b.getValue());
			else if (file.endsWith(".json")) infos.put(file.substring(0, file.length() - ".json".length()), b.getValue());
		}
		List<Room> rooms = new ArrayList<>();
		for (Map.Entry<String, byte[]> s : skeletons.entrySet()) {
			byte[] info = infos.get(s.getKey());
			rooms.add(room(shape, s.getKey(), parseSkeleton(s.getValue()), info == null ? "{}" : new String(info, StandardCharsets.UTF_8)));
		}
		rooms.sort((a, b) -> a.id().compareTo(b.id()));
		SkyTools.LOGGER.info("Loaded {} {} dungeon rooms", rooms.size(), shape);
		return List.copyOf(rooms);
	}

	private static byte[] readCached(Entry e) {
		try {
			Path p = Http.cacheFile("dungeon-rooms/" + e.shape() + "/" + e.file());
			if (!Files.isRegularFile(p) || Files.size(p) != e.size()) return null;
			byte[] b = Files.readAllBytes(p);
			return sha256(b).equals(e.sha256()) ? b : null;
		} catch (IOException | RuntimeException ex) {
			return null;
		}
	}

	private static void writeCached(Entry e, byte[] b) {
		try {
			Path p = Http.cacheFile("dungeon-rooms/" + e.shape() + "/" + e.file());
			Files.createDirectories(p.getParent());
			Files.write(p, b);
		} catch (IOException | RuntimeException ex) {
			SkyTools.LOGGER.warn("Couldn't cache {}: {}", e.file(), ex.toString());
		}
	}

	public static String sha256(byte[] b) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(b));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}

	/** A room from its skeleton and json ({"info": {"name"}, "secrets": [...]}). Public for the self-test. */
	public static Room room(String shape, String id, int[] blocks, String json) {
		String name = id;
		List<Secret> secrets = new ArrayList<>();
		JsonElement root = JsonParser.parseString(json);
		if (root.isJsonObject()) {
			JsonObject o = root.getAsJsonObject();
			if (o.has("info") && o.get("info").isJsonObject() && o.getAsJsonObject("info").has("name")) {
				name = o.getAsJsonObject("info").get("name").getAsString();
			}
			if (o.has("secrets") && o.get("secrets").isJsonArray()) {
				for (JsonElement e : o.getAsJsonArray("secrets")) {
					if (!e.isJsonObject()) continue;
					JsonObject s = e.getAsJsonObject();
					if (!s.has("x") || !s.has("y") || !s.has("z")) continue;
					secrets.add(new Secret(s.has("secretName") ? s.get("secretName").getAsString() : "Secret",
							s.has("category") ? s.get("category").getAsString() : "default",
							s.get("x").getAsInt(), s.get("y").getAsInt(), s.get("z").getAsInt()));
				}
			}
		}
		return new Room(shape, id, name, blocks, List.copyOf(secrets));
	}

	/**
	 * Reads a room skeleton: a zlib-compressed, Java-serialized {@code int[]} of encoded blocks. It's parsed
	 * by hand (header, class "[I", length, ints), never with Java deserialization, so a bad file can only fail
	 * to load. Public for the self-test.
	 */
	public static int[] parseSkeleton(byte[] compressed) {
		ByteBuffer b = ByteBuffer.wrap(inflate(compressed));
		try {
			if (b.getShort() != (short) 0xACED || b.getShort() != 5) throw new IllegalArgumentException("Not a room skeleton");
			if (b.get() != 0x75 || b.get() != 0x72) throw new IllegalArgumentException("Not an array");
			int nameLength = b.getShort() & 0xFFFF;
			byte[] name = new byte[nameLength];
			b.get(name);
			if (!"[I".equals(new String(name, StandardCharsets.UTF_8))) throw new IllegalArgumentException("Not an int array");
			b.getLong(); // serialVersionUID
			b.get(); // flags
			if (b.getShort() != 0) throw new IllegalArgumentException("Unexpected fields");
			if (b.get() != 0x78 || b.get() != 0x70) throw new IllegalArgumentException("Unexpected class data");
			int n = b.getInt();
			if (n < 0 || n > MAX_BLOCKS || b.remaining() != n * 4) throw new IllegalArgumentException("Bad block count");
			int[] out = new int[n];
			b.asIntBuffer().get(out);
			for (int i = 1; i < n; i++) {
				if (out[i - 1] > out[i]) {
					Arrays.sort(out);
					break;
				}
			}
			return out;
		} catch (java.nio.BufferUnderflowException e) {
			throw new IllegalArgumentException("Truncated room skeleton");
		}
	}

	private static byte[] inflate(byte[] compressed) {
		Inflater inflater = new Inflater();
		try {
			inflater.setInput(compressed);
			ByteArrayOutputStream out = new ByteArrayOutputStream(compressed.length * 4);
			byte[] buf = new byte[65536];
			while (!inflater.finished()) {
				int n = inflater.inflate(buf);
				if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) throw new IllegalArgumentException("Truncated room skeleton");
				out.write(buf, 0, n);
				if (out.size() > MAX_RAW_BYTES) throw new IllegalArgumentException("Room skeleton too large");
			}
			return out.toByteArray();
		} catch (DataFormatException e) {
			throw new IllegalArgumentException("Bad room skeleton: " + e.getMessage());
		} finally {
			inflater.end();
		}
	}
}
