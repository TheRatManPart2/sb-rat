package com.sbrat.feature.misc;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.Notify;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Step-by-step guides for SkyBlock's NPC quests (the Dean's Mage questline, the Lapis Miner's pickaxe...), from
 * {@code assets/sbrat/data/quest_guides.json}. The active step shows in the quest helper box with a waypoint to
 * its NPC. Talking to the next step's NPC moves the guide on by itself; /sbr quest next / back do it by hand.
 */
public final class QuestGuides {
	/** "[NPC] Dean: Perfect, well then..." -> "Dean". */
	public static final Pattern NPC_CHAT = Pattern.compile("^\\[NPC] ([^:]+): .+");

	/** {@code at} is a fixed spot to use instead of the NPC's usual one; {@code island} where this step happens. */
	public record Step(String text, String npc, String island, BlockPos at, String label) {}

	public record Guide(String id, String name, String island, List<Step> steps) {}

	private static List<Guide> guides;
	/** Guides already offered this session, so walking past an NPC twice doesn't offer it twice. */
	private static final Set<String> offered = new HashSet<>();

	private QuestGuides() {}

	public static void init() {
		ChatBus.onChat((message, plain) -> onChat(plain));
	}

	public static List<Guide> all() {
		if (guides == null) {
			List<Guide> out = List.of();
			try (InputStream in = QuestGuides.class.getResourceAsStream("/assets/sbrat/data/quest_guides.json")) {
				if (in != null) out = parse(JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject());
			} catch (Exception ex) {
				SkyTools.LOGGER.error("Could not read quest guides", ex);
			}
			guides = out;
		}
		return guides;
	}

	/** Public for the self-test. */
	public static List<Guide> parse(JsonObject root) {
		List<Guide> out = new ArrayList<>();
		for (JsonElement ge : root.getAsJsonArray("guides")) {
			JsonObject g = ge.getAsJsonObject();
			String island = str(g, "island");
			List<Step> steps = new ArrayList<>();
			for (JsonElement se : g.getAsJsonArray("steps")) {
				JsonObject s = se.getAsJsonObject();
				BlockPos at = null;
				if (s.has("at")) {
					JsonArray a = s.getAsJsonArray("at");
					at = new BlockPos(a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt());
				}
				String stepIsland = s.has("island") ? str(s, "island") : island;
				steps.add(new Step(str(s, "text"), s.has("npc") ? str(s, "npc") : "", stepIsland, at, s.has("label") ? str(s, "label") : ""));
			}
			if (!steps.isEmpty()) out.add(new Guide(str(g, "id"), str(g, "name"), island, List.copyOf(steps)));
		}
		return List.copyOf(out);
	}

	private static String str(JsonObject o, String key) {
		return o.get(key).getAsString();
	}

	public static Guide byId(String id) {
		for (Guide g : all()) if (g.id().equalsIgnoreCase(id)) return g;
		return null;
	}

	/** The guide you're following, or null. */
	public static Guide active() {
		String id = SkyToolsConfig.get().misc.questGuide;
		return id == null || id.isEmpty() ? null : byId(id);
	}

	/** The step you're on in the active guide, or null. */
	public static Step step() {
		Guide g = active();
		if (g == null) return null;
		return g.steps().get(Math.max(0, Math.min(g.steps().size() - 1, SkyToolsConfig.get().misc.questStep)));
	}

	public static int stepIndex() {
		return SkyToolsConfig.get().misc.questStep;
	}

	public static void start(String id) {
		Guide g = byId(id);
		if (g == null) {
			Notify.chat(Component.literal("There's no quest guide called \"" + id + "\". ").withStyle(ChatFormatting.RED)
					.append(Component.literal("[See them all]").withStyle(s -> s.withColor(ChatFormatting.AQUA)
							.withClickEvent(new ClickEvent.RunCommand("/sbrat quest")))));
			return;
		}
		var c = SkyToolsConfig.get().misc;
		c.questGuide = g.id();
		c.questStep = 0;
		SkyToolsConfig.save();
		announce();
	}

	public static void stop() {
		var c = SkyToolsConfig.get().misc;
		if (c.questGuide == null || c.questGuide.isEmpty()) {
			Notify.chat("You're not following a quest guide.");
			return;
		}
		c.questGuide = "";
		c.questStep = 0;
		SkyToolsConfig.save();
		Notify.chat("Quest guide stopped.");
	}

	/** Moves {@code by} steps (next = 1, back = -1). Going past the last step finishes the guide. */
	public static void move(int by) {
		Guide g = active();
		if (g == null) {
			Notify.chat("You're not following a quest guide. Pick one with /sbr quest.");
			return;
		}
		var c = SkyToolsConfig.get().misc;
		int next = c.questStep + by;
		if (next >= g.steps().size()) {
			finish(g);
			return;
		}
		c.questStep = Math.max(0, next);
		SkyToolsConfig.save();
		announce();
	}

	private static void finish(Guide g) {
		var c = SkyToolsConfig.get().misc;
		if (!c.questGuidesDone.contains(g.id())) c.questGuidesDone.add(g.id());
		c.questGuide = "";
		c.questStep = 0;
		SkyToolsConfig.save();
		Notify.chat(Component.literal("Quest guide done: ").withStyle(ChatFormatting.GREEN)
				.append(Component.literal(g.name()).withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD)));
	}

	/** Prints the current step with Back / Next / Stop buttons. */
	public static void announce() {
		Guide g = active();
		Step s = step();
		if (g == null || s == null) return;
		Notify.chat(Component.literal(g.name() + " ").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD)
				.append(Component.literal("(" + (stepIndex() + 1) + "/" + g.steps().size() + ") ").withStyle(ChatFormatting.GRAY))
				.append(Component.literal(s.text()).withStyle(ChatFormatting.WHITE)));
		Notify.chat(Component.literal("  ")
				.append(button("[Back]", "/sbrat quest back", "Go back a step"))
				.append(" ")
				.append(button("[Next]", "/sbrat quest next", "Done with this step"))
				.append(" ")
				.append(button("[Stop]", "/sbrat quest stop", "Stop following this guide")));
	}

	private static MutableComponent button(String text, String command, String hover) {
		return Component.literal(text).withStyle(s -> s.withColor(ChatFormatting.AQUA)
				.withClickEvent(new ClickEvent.RunCommand(command))
				.withHoverEvent(new HoverEvent.ShowText(Component.literal(hover))));
	}

	/** Lists every guide with a [Start] button. */
	public static void list() {
		Notify.chat(Component.literal("Quest guides (click one to follow it):").withStyle(ChatFormatting.YELLOW));
		var done = SkyToolsConfig.get().misc.questGuidesDone;
		for (Guide g : all()) {
			boolean finished = done.contains(g.id());
			Notify.chat(Component.literal("  ")
					.append(button("[" + g.name() + "]", "/sbrat quest " + g.id(), g.steps().size() + " steps, " + NpcLocations.islandName(g.island())))
					.append(finished ? Component.literal(" ✔").withStyle(ChatFormatting.GREEN) : Component.empty()));
		}
	}

	/** Index of the step talking to {@code npc} moves you to (only ever the very next one), or -1. Public for the self-test. */
	public static int advanceFor(Guide g, int current, String npc) {
		if (g == null || npc.isEmpty()) return -1;
		int next = current + 1;
		if (next >= g.steps().size()) return -1;
		Step cur = g.steps().get(current);
		Step nxt = g.steps().get(next);
		// Talking to the NPC of the step you're on (handing things in, chatting) doesn't move you on.
		if (cur.npc().equalsIgnoreCase(npc)) return -1;
		return nxt.npc().equalsIgnoreCase(npc) ? next : -1;
	}

	/** The guide whose first step is talking to this NPC on this island, for offering it. Public for the self-test. */
	public static Guide startingWith(String npc, String island, Set<String> skip) {
		for (Guide g : all()) {
			if (skip.contains(g.id())) continue;
			Step first = g.steps().get(0);
			if (first.npc().equalsIgnoreCase(npc) && first.island().equalsIgnoreCase(island)) return g;
		}
		return null;
	}

	static void onChat(String plain) {
		var c = SkyToolsConfig.get().misc;
		if (!c.questHelper) return;
		Matcher m = NPC_CHAT.matcher(plain);
		if (!m.matches()) return;
		String npc = m.group(1).trim();
		Guide g = active();
		if (g != null) {
			int to = advanceFor(g, c.questStep, npc);
			if (to >= 0) {
				c.questStep = to;
				SkyToolsConfig.save();
				announce();
			}
			return;
		}
		if (!c.questGuideOffers) return;
		Set<String> skip = new HashSet<>(offered);
		skip.addAll(c.questGuidesDone);
		Guide offer = startingWith(npc, com.sbrat.util.Locraw.mode(), skip);
		if (offer == null) return;
		offered.add(offer.id());
		Notify.chatLater(Component.literal("Quest guide: ").withStyle(ChatFormatting.AQUA)
				.append(Component.literal(offer.name() + " ").withStyle(ChatFormatting.WHITE))
				.append(button("[Guide me]", "/sbrat quest " + offer.id(), "Step-by-step help with waypoints")));
	}

	/** For command suggestions. */
	public static List<String> ids() {
		List<String> out = new ArrayList<>();
		for (Guide g : all()) out.add(g.id().toLowerCase(Locale.ROOT));
		return out;
	}
}
