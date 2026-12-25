package com.sbrat.feature.fishing;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.feature.profit.ProfitTracker;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientEntityEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Fishing: rare sea creature alerts, double hook, trophy fish, a "You caught 2× Raw Salmon" line after each
 * catch, and a tracker HUD (catches, per hour, time and catches since each rare creature).
 */
public final class Fishing extends HudWidget {
	public static final String[] RARITY = {"Common", "Uncommon", "Rare", "Epic", "Legendary", "Mythic"};
	private static final ChatFormatting[] RARITY_COLOR = {ChatFormatting.WHITE, ChatFormatting.GREEN, ChatFormatting.BLUE,
			ChatFormatting.DARK_PURPLE, ChatFormatting.GOLD, ChatFormatting.LIGHT_PURPLE};
	/** RGB of the same colors, kept as numbers (ChatFormatting's getter differs between MC versions). */
	private static final int[] RARITY_RGB = {0xFFFFFF, 0x55FF55, 0x5555FF, 0xAA00AA, 0xFFAA00, 0xFF55FF};

	/** A sea creature: its name, rarity (0-5), catch message, and whether it's a Jerry's Workshop one. */
	public record Creature(String name, int rarity, String message, boolean winter) {}

	public static final List<Creature> CREATURES = List.of(
			c("Squid", 0, "A Squid appeared."), c("Sea Walker", 0, "You caught a Sea Walker."),
			c("Sea Witch", 1, "It looks like you've disrupted the Sea Witch's brewing session. Watch out, she's furious!"),
			c("Sea Archer", 1, "You reeled in a Sea Archer."), c("Rider of the Deep", 1, "The Rider of the Deep has emerged."),
			c("Catfish", 2, "Huh? A Catfish!"), c("Sea Leech", 2, "Gross! A Sea Leech!"),
			c("Outpost Protector", 3, "You have awoken the Outpost Protector, prepare for a battle!"),
			c("Hub Guardian", 4, "You've discovered a Hub Guardian of the sea."),
			c("Night Squid", 0, "Pitch darkness reveals a Night Squid."), c("Sea Guardian", 0, "You stumbled upon a Sea Guardian."),
			c("Manta Ray", 3, "A majestic creature rises from the water. It's a Manta Ray."),
			// the two names these had before Hypixel renamed them
			c("Guardian Defender", 3, "You've discovered a Guardian Defender of the sea."),
			c("Deep Sea Protector", 3, "You have awoken the Deep Sea Protector, prepare for a battle!"),
			c("Water Hydra", 5, "The Water Hydra has come to test your strength."),
			c("Trash Gobbler", 0, "The Trash Gobbler is hungry for you!"), c("Dumpster Diver", 1, "A Dumpster Diver has emerged from the swamp!"),
			c("Banshee", 2, "The desolate wail of a Banshee breaks the silence."), c("Bayou Sludge", 3, "A swampy mass of slime emerges, the Bayou Sludge!"),
			c("Alligator", 4, "A long snout breaks the surface of the water. It's an Alligator!"),
			c("Titanoboa", 5, "A massive Titanoboa surfaces. It's body stretches as far as the eye can see."),
			c("Titanoboa", 5, "A massive Titanoboa surfaces. Its body stretches as far as the eye can see."),
			c("Atoll Croaker", 0, "An inquisitive Atoll Croaker takes the bait!"), c("Lotus Guardian", 1, "A Lotus Guardian emerges, ready to protect the Atoll."),
			c("gorF", 2, "What even is that?! A... gorF?"), c("Drowned Captain", 3, "A Drowned Captain takes hold of your bobber!"),
			c("Puddle Jumper", 4, "A Puddle Jumper is preparing for liftoff—cast your rod into it and hold on tight!"),
			c("Frog Prince", 5, "Bow down before the Frog Prince... or pay the hefty price!"),
			c("Bogged", 0, "You've hooked a Bogged!"), c("Wetwing", 1, "Look! A Wetwing emerges!"), c("Tadgang", 2, "A gang of Liltads!"),
			c("Stridersurfer", 2, "You caught a Stridersurfer."), c("Ent", 3, "You've hooked an Ent, as ancient as the forest itself."),
			c("The Loch Emperor", 4, "The Loch Emperor arises from the depths."),
			c("Nessie", 5, "You've caused a disturbance in the loch. Could it be... Nessie?"),
			c("Haggard", 0, "A Haggard stumbles to the shore, ready for a fight!"), c("Brineling", 1, "A Brineling interrupts you with a stream of bubbles!"),
			c("Sprawl", 2, "A Sprawl emerges from the blue, and it's looking for you!"), c("Torrid", 3, "The laughter of a Torrid echoes through the air."),
			c("Silkbreeze", 4, "Something zips through the air - it's a Silkbreeze!"), c("Giant Isopod", 5, "A Giant Isopod was dredged up from the depths!"),
			c("Fried Chicken", 0, "Smells of burning. Must be a Fried Chicken."),
			c("Volcanic Snail", 1, "You feel a burning sensation as you reel in a Volcanic Snail!"),
			c("Magma Slug", 2, "From beneath the lava appears a Magma Slug."), c("Moogma", 2, "You hear a faint Moo from the lava... A Moogma appears."),
			c("Fireproof Witch", 2, "Trouble's brewing, it's a Fireproof Witch!"), c("Lava Leech", 2, "A small but fearsome Lava Leech emerges."),
			c("Pyroclastic Worm", 2, "You feel the heat radiating as a Pyroclastic Worm surfaces."),
			c("Lava Flame", 2, "A Lava Flame flies out from beneath the lava."), c("Fire Eel", 2, "A Fire Eel slithers out from the depths."),
			c("Magma Pillar", 3, "A Magma Pillar rises from the lava."), c("Taurus", 2, "Taurus and his steed emerge."),
			c("Fiery Scuttler", 4, "A Fiery Scuttler inconspicuously waddles up to you, friends in tow."),
			c("Thunder", 5, "You hear a massive rumble as Thunder emerges."),
			c("Lord Jawbus", 5, "You have angered a legendary creature... Lord Jawbus has arrived."),
			c("Ragnarok", 5, "The sky darkens and the air thickens. The end times are upon us: Ragnarok is here."),
			w("Frosty", 0, "It's a snowman! He looks harmless."),
			w("Frozen Steve", 0, "Frozen Steve fell into the pond long ago, never to resurface...until now!"),
			w("Grinch", 1, "The Grinch stole Jerry's Gifts...get them back!"), w("Yeti", 4, "What is this creature!?"),
			w("Nutcracker", 3, "You found a forgotten Nutcracker laying beneath the ice."), w("Reindrake", 5, "A Reindrake forms from the depths."),
			c("Jumpin' Jack", 0, "Watch out! It's Jumpin' Jack."), c("Scarecrow", 0, "Phew! It's only a Scarecrow."),
			c("Nightmare", 2, "You hear trotting from beneath the waves, you caught a Nightmare."),
			c("Werewolf", 3, "It must be a full moon, a Werewolf appears."),
			c("Phantom Fisher", 4, "The spirit of a long lost Phantom Fisher has come to haunt you."),
			c("Grim Reaper", 4, "This can't be! The manifestation of death himself!"),
			c("Nurse Shark", 0, "A tiny fin emerges from the water, you've caught a Nurse Shark."),
			c("Blue Shark", 1, "You spot a fin as blue as the water it came from, it's a Blue Shark."),
			c("Tiger Shark", 3, "A striped beast bounds from the depths, the wild Tiger Shark!"),
			c("Great White Shark", 4, "Hide no longer, a Great White Shark has tracked your scent and thirsts for your blood!"),
			c("Frog Man", 0, "Is it a frog? Is it a man? Well, yes, sorta, IT'S FROG MAN!!!!!!"),
			c("Inkling", 1, "You get an inkling that you've caught... an Inkling!"),
			c("Snapping Turtle", 2, "A Snapping Turtle is coming your way, and it's ANGRY!"),
			c("Blue Ringed Octopus", 4, "A garish set of tentacles arise. It's a Blue Ringed Octopus!"),
			c("Wiki Tiki", 5, "The water bubbles and froths. A massive form emerges- you have disturbed the Wiki Tiki! You shall pay the price."),
			c("Mithril Grubber", 1, "A leech of the mines surfaces... you've caught a Mithril Grubber."),
			c("Medium Mithril Grubber", 1, "A leech of the mines surfaces... you've caught a Medium Mithril Grubber."),
			c("Large Mithril Grubber", 1, "A leech of the mines surfaces... you've caught a Large Mithril Grubber."),
			c("Bloated Mithril Grubber", 1, "A leech of the mines surfaces... you've caught a Bloated Mithril Grubber."),
			c("Oasis Sheep", 1, "An Oasis Sheep appears from the water."), c("Oasis Rabbit", 1, "An Oasis Rabbit appears from the water."),
			c("Carrot King", 2, "Is this even a fish? It's the Carrot King!"), c("Agarimoo", 2, "Your Chumcap Bucket trembles, it's an Agarimoo."),
			c("Water Worm", 2, "A Water Worm surfaces!"), c("Poisoned Water Worm", 2, "A Poisoned Water Worm surfaces!"),
			c("Flaming Worm", 2, "A Flaming Worm surfaces from the depths!"), c("Lava Blaze", 2, "A Lava Blaze has surfaced from the depths!"),
			c("Lava Pigman", 2, "A Lava Pigman arose from the depths!"), c("Abyssal Miner", 4, "An Abyssal Miner breaks out of the water!"),
			c("Plhlegblast", 5, "WOAH! A Plhlegblast appeared."));

	/** A rarity's color as RGB (0 common .. 5 mythic). */
	public static int rarityRgb(int rarity) {
		return RARITY_RGB[Math.max(0, Math.min(5, rarity))];
	}

	private static Creature c(String n, int r, String m) { return new Creature(n, r, m, false); }

	private static Creature w(String n, int r, String m) { return new Creature(n, r, m, true); }

	private static final Map<String, Creature> BY_MESSAGE = new HashMap<>();

	static {
		for (Creature cr : CREATURES) BY_MESSAGE.put(cr.message(), cr);
	}

	/** Hypixel puts a symbol in front of these lines: "♔ TROPHY FISH! You caught Blobfish BRONZE!" */
	private static final String SYMBOL = "^(?:[^\\w\\s\\[] ?)?";
	public static final Pattern TROPHY = Pattern.compile(SYMBOL + "TROPHY FISH! You caught (?:an? )?(.+?) (BRONZE|SILVER|GOLD|DIAMOND)[.!]$");
	/** "⛃ GOOD CATCH! You caught 36,064 Coins!", or an item. */
	public static final Pattern TREASURE = Pattern.compile(SYMBOL + "(GOOD|GREAT|OUTSTANDING) CATCH! You caught (?:an? )?(.+?)[.!]$");
	private static final Pattern DOUBLE_HOOK = Pattern.compile("Double Hook!");
	private static final Pattern TOLD_ALREADY = Pattern.compile(SYMBOL + "(?:(?:GOOD|GREAT|OUTSTANDING) CATCH!|TROPHY FISH!)");

	// session tracking
	private static int seaCreatures, doubleHooks;
	private static long sessionStart;
	private static final Map<String, Integer> caught = new LinkedHashMap<>();
	private static final Map<String, Long> lastRareAt = new LinkedHashMap<>();
	private static final Map<String, Integer> sinceRare = new LinkedHashMap<>();
	private static final int[] trophies = new int[4];

	// "You caught ..." tracking
	private static Vec3 hookPos;
	private static long hookOutSince, reelAt, toldAt;
	private static final List<ItemEntity> flying = new ArrayList<>();
	private static final Map<String, Integer> fromEntities = new LinkedHashMap<>();
	private static final Map<String, ItemStack> sampleStack = new HashMap<>();
	private static Map<String, Integer> inventoryBefore = Map.of();

	public Fishing() {
		super("fishing_tracker", "Fishing tracker", 4, 177);
	}

	public static void init() {
		HudManager.add(new Fishing());
		ChatBus.onChat((message, plain) -> onChat(plain.trim()));
		CatchTooltips.init(); // after the listener above, so the counts include the catch itself
		ClientEntityEvents.ENTITY_LOAD.register((entity, level) -> {
			if (!(entity instanceof ItemEntity item) || hookPos == null) return;
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.player.fishing != null) return;
			// The bobber is gone (maybe this very tick, before our tick noticed) and an item appears where it was.
			boolean justReeled = hookOutSince > 0 || (reelAt > 0 && System.currentTimeMillis() - reelAt < 1500);
			if (justReeled && item.position().distanceTo(hookPos) < 4) flying.add(item);
		});
	}

	/** How many of this sea creature you've caught since the tracker (re)started. */
	static int caughtCount(String creature) {
		return caught.getOrDefault(creature, 0);
	}

	/** The sea creature for a catch message, or null. Public for the self-test. */
	public static Creature creatureFor(String plain) {
		return BY_MESSAGE.get(plain.trim());
	}

	public static void onChat(String plain) {
		if (!SkyblockState.inSkyblock() && !SkyblockState.onHypixel()) return;
		long now = System.currentTimeMillis();
		SkyToolsConfig.Fishing c = SkyToolsConfig.get().fishing;
		Creature cr = creatureFor(plain);
		if (cr != null) {
			toldAt = now;
			ProfitTracker.onCatch();
			if (sessionStart == 0) sessionStart = now;
			seaCreatures++;
			caught.merge(cr.name(), 1, Integer::sum);
			for (Map.Entry<String, Integer> e : sinceRare.entrySet()) e.setValue(e.getValue() + 1);
			if (cr.rarity() >= 4) {
				lastRareAt.put(cr.name(), now);
				sinceRare.put(cr.name(), 0);
			}
			boolean winterHandled = cr.winter() && SkyToolsConfig.get().winter.seaCreatureAlert;
			if (c.rareAlert && cr.rarity() >= c.alertRarity && !winterHandled) {
				Notify.title(Component.literal(cr.name() + "!").withStyle(RARITY_COLOR[cr.rarity()], ChatFormatting.BOLD),
						Component.literal(RARITY[cr.rarity()] + " sea creature").withStyle(ChatFormatting.GRAY), 40);
				Notify.ping();
			}
			if (cr.rarity() >= c.alertRarity) SeaCreatures.announce(cr);
			return;
		}
		if (DOUBLE_HOOK.matcher(plain).find() && !plain.contains(": ")) {
			doubleHooks++;
			if (c.doubleHookAlert) Notify.title(Component.literal("Double Hook!").withStyle(ChatFormatting.AQUA, ChatFormatting.BOLD), null, 25);
			return;
		}
		Matcher t = TROPHY.matcher(plain);
		if (t.matches()) {
			toldAt = now;
			ProfitTracker.onCatch();
			trophies[switch (t.group(2)) { case "SILVER" -> 1; case "GOLD" -> 2; case "DIAMOND" -> 3; default -> 0; }]++;
			TrophyFish.onCatch(t.group(1), t.group(2));
			return;
		}
		if (TOLD_ALREADY.matcher(plain).find()) {
			toldAt = now;
			ProfitTracker.onCatch();
		}
	}

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || !SkyblockState.inSkyblock()) return;
		long now = System.currentTimeMillis();
		FishingHook hook = mc.player.fishing;
		if (hook != null) {
			if (hookOutSince == 0) hookOutSince = now;
			hookPos = hook.position();
			if (mc.player.tickCount % 10 == 0) inventoryBefore = inventory(mc);
		} else if (hookOutSince > 0) {
			// Reeled in: watch for the item that flies to you.
			if (now - hookOutSince > 800) {
				reelAt = now;
				fromEntities.clear();
			} else {
				flying.clear();
			}
			hookOutSince = 0;
		}
		for (int i = flying.size() - 1; i >= 0; i--) {
			ItemStack s = flying.get(i).getItem();
			if (s.isEmpty()) continue;
			String name = SkyblockItems.name(s).trim();
			fromEntities.merge(name, s.getCount(), Integer::sum);
			sampleStack.put(name, s.copy());
			flying.remove(i);
		}
		if (reelAt > 0 && now - reelAt > 2000) {
			Map<String, Integer> got = new LinkedHashMap<>(fromEntities);
			if (got.isEmpty()) got = gained(inventoryBefore, inventory(mc));
			boolean told = toldAt >= reelAt - 1500;
			if (!got.isEmpty() && !told) {
				ProfitTracker.onCatch();
				if (SkyToolsConfig.get().fishing.catchMessages) announce(got);
			}
			reelAt = 0;
			flying.clear();
		}
	}

	/** /sbr reset fishing: starts the tracker over (catches, trophies, time since each rare creature). */
	public static void resetTracker() {
		seaCreatures = 0;
		doubleHooks = 0;
		sessionStart = 0;
		caught.clear();
		lastRareAt.clear();
		sinceRare.clear();
		java.util.Arrays.fill(trophies, 0);
	}

	/** Whether a name tag ("[Lv45] Sea Walker 1,000❤") is a sea creature's. Public for the self-test. */
	public static boolean isSeaCreatureTag(String tag) {
		if (!tag.contains("❤")) return false;
		for (Creature c : CREATURES) if (tag.contains(c.name())) return true;
		return false;
	}

	private static Map<String, Integer> inventory(Minecraft mc) {
		Map<String, Integer> out = new HashMap<>();
		var inv = mc.player.getInventory();
		for (int i = 0; i < 36; i++) {
			ItemStack s = inv.getItem(i);
			if (s.isEmpty()) continue;
			String name = SkyblockItems.name(s).trim();
			out.merge(name, s.getCount(), Integer::sum);
			sampleStack.putIfAbsent(name, s.copy());
		}
		return out;
	}

	/** What's new in the inventory. Public for the self-test. */
	public static Map<String, Integer> gained(Map<String, Integer> before, Map<String, Integer> after) {
		Map<String, Integer> out = new LinkedHashMap<>();
		for (Map.Entry<String, Integer> e : after.entrySet()) {
			int d = e.getValue() - before.getOrDefault(e.getKey(), 0);
			if (d > 0) out.put(e.getKey(), d);
		}
		return out;
	}

	/** "You caught 2× Raw Salmon" in the item's rarity color. Public for the self-test. */
	public static Component catchLine(Map<String, Integer> got) {
		MutableComponent line = Component.literal("You caught ").withStyle(ChatFormatting.AQUA);
		boolean first = true;
		for (Map.Entry<String, Integer> e : got.entrySet()) {
			if (!first) line.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
			first = false;
			ItemStack sample = sampleStack.get(e.getKey());
			int color = sample == null ? -1 : SkyblockItems.rarityColor(SkyblockItems.rarity(sample));
			int rgb = color >= 0 ? color & 0xFFFFFF : 0xFFFFFF;
			line.append(Component.literal(e.getValue() + "× ").withStyle(ChatFormatting.WHITE))
					.append(Component.literal(e.getKey()).withStyle(s -> s.withColor(rgb).withHoverEvent(CatchTooltips.item(sample))));
		}
		return line;
	}

	private static void announce(Map<String, Integer> got) {
		Notify.chat(catchLine(got));
	}

	// ---------------------------------------------------------------- HUD

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().fishing.trackerHud;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && (!SeaCreatures.nearby().isEmpty() || seaCreatures + trophies[0] + trophies[1] + trophies[2] + trophies[3] > 0);
	}

	@Override
	public List<Component> lines() {
		List<Component> out = build(seaCreatures, sessionStart == 0 ? 0 : System.currentTimeMillis() - sessionStart, doubleHooks, lastRareAt, sinceRare, trophies);
		int alive = SeaCreatures.alive();
		for (SeaCreatures.Nearby n : SeaCreatures.nearby()) {
			out.add(1, Component.literal(n.name()).withStyle(s -> s.withColor(rarityRgb(n.rarity())).withBold(true))
					.append(Component.literal((n.hp().isEmpty() ? "" : "  " + n.hp() + "❤") + "  " + n.distance() + "m").withStyle(ChatFormatting.GRAY)));
		}
		if (alive > 0) out.add(1, Component.literal("Alive nearby: ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(String.valueOf(alive)).withStyle(alive >= SkyToolsConfig.get().fishing.capWarnAt ? ChatFormatting.RED : ChatFormatting.WHITE)));
		Component bait = Bait.hudLine();
		if (bait != null) out.add(1, bait);
		return out;
	}

	@Override
	public List<Component> exampleLines() {
		Map<String, Long> last = new LinkedHashMap<>();
		last.put("Thunder", System.currentTimeMillis() - 7 * 60_000);
		Map<String, Integer> since = new LinkedHashMap<>();
		since.put("Thunder", 23);
		return build(140, 40 * 60_000L, 9, last, since, new int[]{12, 4, 1, 0});
	}

	static List<Component> build(int creatures, long sessionMs, int doubles, Map<String, Long> last, Map<String, Integer> since, int[] trophy) {
		List<Component> out = new ArrayList<>();
		out.add(title("Fishing", ChatFormatting.AQUA));
		if (creatures > 0) {
			MutableComponent l = Component.literal("Sea creatures: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(String.valueOf(creatures)).withStyle(ChatFormatting.WHITE));
			if (sessionMs > 60_000) l.append(Component.literal(String.format(Locale.ROOT, "  %.0f/h", creatures / (sessionMs / 3_600_000.0))).withStyle(ChatFormatting.DARK_GRAY));
			out.add(l);
		}
		if (doubles > 0) out.add(Component.literal("Double hooks: ").withStyle(ChatFormatting.GRAY).append(Component.literal(String.valueOf(doubles)).withStyle(ChatFormatting.AQUA)));
		long now = System.currentTimeMillis();
		for (Map.Entry<String, Long> e : last.entrySet()) {
			long mins = (now - e.getValue()) / 60_000;
			out.add(Component.literal(e.getKey()).withStyle(ChatFormatting.GOLD)
					.append(Component.literal("  " + mins + "m ago, " + since.getOrDefault(e.getKey(), 0) + " catches since").withStyle(ChatFormatting.GRAY)));
		}
		int totalTrophy = trophy[0] + trophy[1] + trophy[2] + trophy[3];
		if (totalTrophy > 0) {
			out.add(Component.literal("Trophy: ").withStyle(ChatFormatting.GRAY)
					.append(Component.literal(trophy[0] + " ").withStyle(ChatFormatting.DARK_GRAY))
					.append(Component.literal(trophy[1] + " ").withStyle(ChatFormatting.WHITE))
					.append(Component.literal(trophy[2] + " ").withStyle(ChatFormatting.GOLD))
					.append(Component.literal(String.valueOf(trophy[3])).withStyle(ChatFormatting.AQUA)));
		}
		return out;
	}
}
