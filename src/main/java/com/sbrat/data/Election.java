package com.sbrat.data;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;

/** Current SkyBlock mayor and minister, from Hypixel's public election resource. */
public final class Election {
	public record Official(String name, String key, List<String> perks) {}

	private static volatile Official mayor;
	private static volatile Official minister;
	private static volatile long lastFetch;
	private static final AtomicBoolean fetching = new AtomicBoolean();

	private Election() {}

	public static Official mayor() { return mayor; }
	public static Official minister() { return minister; }

	/** Whether the mayor or minister has this perk right now. */
	public static boolean hasPerk(String perk) {
		return hasPerk(mayor, perk) || hasPerk(minister, perk);
	}

	private static boolean hasPerk(Official o, String perk) {
		return o != null && o.perks() != null && o.perks().stream().anyMatch(p -> p.contains(perk));
	}

	public static void tick() {
		if (System.currentTimeMillis() - lastFetch > 60 * 60_000L) refresh();
	}

	public static void refresh() {
		if (!fetching.compareAndSet(false, true)) return;
		lastFetch = System.currentTimeMillis();
		Http.get(Http.Endpoints.ELECTION)
				.thenAccept(body -> {
					JsonObject root = JsonParser.parseString(body).getAsJsonObject();
					if (!root.has("mayor")) return;
					JsonObject m = root.getAsJsonObject("mayor");
					mayor = official(m);
					minister = m.has("minister") ? official(m.getAsJsonObject("minister")) : null;
				})
				.exceptionally(e -> {
					SkyTools.LOGGER.warn("Election download failed: {}", e.toString());
					return null;
				})
				.whenComplete((a, b) -> fetching.set(false));
	}

	private static Official official(JsonObject o) {
		List<String> perks = new ArrayList<>();
		if (o.has("perks")) {
			for (JsonElement p : o.getAsJsonArray("perks")) perks.add(p.getAsJsonObject().get("name").getAsString());
		} else if (o.has("perk")) {
			perks.add(o.getAsJsonObject("perk").get("name").getAsString());
		}
		return new Official(
				o.has("name") ? o.get("name").getAsString() : "?",
				o.has("key") ? o.get("key").getAsString() : "",
				List.copyOf(perks));
	}
}
