package com.sbrat.feature.fishing;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.feature.chat.DropTooltips;
import com.sbrat.util.SkyblockState;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;

/**
 * Hover a catch in chat to see what it is: sea creatures, trophy fish, treasure, and the items in SB-Rat's own
 * "You caught 2× Raw Salmon" line.
 */
public final class CatchTooltips {
	/** Where a creature is fished up and its fishing XP before any bonus (0: not known). */
	public record Info(String place, int xp) {}

	/** Place, then its creatures as name=xp. From SkyHanni's public repo data (MIT), see THIRD_PARTY_NOTICES.md. */
	private static final String[][] PLACES = {
			{"Hub and the outposts", "Sea Walker=25,Sea Archer=25,Sea Leech=25,Outpost Protector=30,Hub Guardian=1452,Water Hydra=3100,Deep Sea Protector=30,Guardian Defender=1452"},
			{"The Park", "Night Squid=270"},
			{"Anywhere, with a Chumcap Bucket", "Agarimoo=80"},
			{"Anywhere, with Carrot Bait", "Carrot King=810"},
			{"Water, most islands", "Squid=41,Sea Guardian=101,Rider of the Deep=270,Sea Witch=0,Catfish=405"},
			{"Jerry's Workshop", "Frozen Steve=101,Frosty=203,Grinch=405,Nutcracker=950,Yeti=4050,Reindrake=0"},
			{"Spooky Festival", "Scarecrow=420,Nightmare=820,Werewolf=1235,Phantom Fisher=2525,Grim Reaper=3950,Jumpin' Jack=210"},
			{"Fishing Festival", "Nurse Shark=405,Blue Shark=810,Tiger Shark=1013,Great White Shark=2025"},
			{"Oasis (Mushroom Desert)", "Oasis Sheep=0,Oasis Rabbit=0"},
			{"Abandoned Quarry (Dwarven Mines)", "Mithril Grubber=245,Medium Mithril Grubber=245,Large Mithril Grubber=245,Bloated Mithril Grubber=245"},
			{"Magma Fields (Crystal Hollows)", "Lava Blaze=548,Lava Pigman=568"},
			{"Precursor Remnants (Crystal Hollows)", "Flaming Worm=240"},
			{"Goblin Holdout (Crystal Hollows)", "Water Worm=240,Poisoned Water Worm=270"},
			{"Crystal Hollows water", "Abyssal Miner=770"},
			{"Crimson Isle lava", "Moogma=950,Magma Slug=730,Pyroclastic Worm=1100,Lava Flame=2100,Fire Eel=2200,Lava Leech=1400,Taurus=4300,Thunder=12000,Lord Jawbus=40000"},
			{"Crimson Isle, Plhlegblast Pool", "Plhlegblast=5000"},
			{"Backwater Bayou", "Trash Gobbler=175,Banshee=1000,Alligator=1250,Dumpster Diver=250,Bayou Sludge=1000,Titanoboa=4500"},
			{"Lava hotspots", "Ragnarok=20000,Volcanic Snail=0,Fireproof Witch=1250,Fried Chicken=400,Magma Pillar=0,Fiery Scuttler=15000"},
			{"Water hotspots", "Wiki Tiki=7500,Blue Ringed Octopus=5000,Snapping Turtle=500,Frog Man=200,Inkling=0,Manta Ray=0"},
			{"Moonglade Marsh", "Wetwing=0,Ent=0,Tadgang=0,Bogged=225,Stridersurfer=0,The Loch Emperor=3375,Nessie=7500"},
			{"Lotus Atoll", "Atoll Croaker=0,Lotus Guardian=0,gorF=0,Drowned Captain=0,Puddle Jumper=0,Frog Prince=0"},
			{"Torrhus Canyon", "Haggard=0,Brineling=0,Sprawl=0,Torrid=0,Silkbreeze=0,Giant Isopod=0"}
	};
	private static final Map<String, Info> INFO = new HashMap<>();

	static {
		for (String[] place : PLACES) {
			for (String c : place[1].split(",")) {
				int eq = c.indexOf('=');
				INFO.put(c.substring(0, eq), new Info(place[0], Integer.parseInt(c.substring(eq + 1))));
			}
		}
	}

	private CatchTooltips() {}

	static void init() {
		ChatBus.modifyChat((message, plain) -> {
			if (!SkyToolsConfig.get().fishing.catchTooltips || !SkyblockState.onHypixel()) return message;
			HoverEvent hover = hoverFor(plain.trim());
			return hover == null ? message : message.copy().withStyle(s -> s.getHoverEvent() == null ? s.withHoverEvent(hover) : s);
		});
	}

	/** The hover for a catch line, or null if it isn't one. Public for the self-test. */
	public static HoverEvent hoverFor(String plain) {
		Fishing.Creature creature = Fishing.creatureFor(plain);
		if (creature != null) return text(creature(creature, Fishing.caughtCount(creature.name())));
		Matcher trophy = Fishing.TROPHY.matcher(plain);
		if (trophy.matches()) return text(TrophyFish.tooltip(trophy.group(1), trophy.group(2)));
		String item = treasureItem(plain);
		return item == null ? null : DropTooltips.hoverFor(DropTooltips.idFor(item), item);
	}

	/** The item in a "GOOD CATCH!" line without its amount, or null (also for coins: there's nothing to add). Public for the tests. */
	public static String treasureItem(String plain) {
		Matcher m = Fishing.TREASURE.matcher(plain.trim());
		if (!m.matches()) return null;
		String s = m.group(2).trim();
		if (s.matches("[\\d,.]+[kKmM]? Coins?")) return null;
		s = s.replaceFirst("^[\\d,]+[x×]? ", "").replaceFirst(" [x×][\\d,]+$", "").trim();
		return s.isEmpty() ? null : s;
	}

	/** What's known about a sea creature, or null. Public for the tests. */
	public static Info info(String creature) {
		return INFO.get(creature);
	}

	/** A sea creature's tooltip. Public for the tests. */
	public static List<Component> creature(Fishing.Creature c, int caught) {
		List<Component> out = new ArrayList<>();
		out.add(Component.literal(c.name()).withStyle(s -> s.withColor(Fishing.rarityRgb(c.rarity())).withBold(true)));
		out.add(Component.literal(Fishing.RARITY[c.rarity()] + " sea creature").withStyle(ChatFormatting.DARK_GRAY));
		out.add(Component.empty());
		Info info = info(c.name());
		if (info != null) {
			out.add(row("Where", info.place()));
			if (info.xp() > 0) out.add(row("Fishing XP", String.format(Locale.ROOT, "%,d", info.xp())));
		}
		out.add(row("Caught this session", String.valueOf(caught)));
		return out;
	}

	/** The tooltip of the very item you caught, or null. */
	static HoverEvent item(ItemStack stack) {
		if (stack == null || stack.isEmpty() || !SkyToolsConfig.get().fishing.catchTooltips) return null;
		try {
			return new HoverEvent.ShowItem(ItemStackTemplate.fromNonEmptyStack(stack));
		} catch (RuntimeException e) {
			return null;
		}
	}

	private static Component row(String name, String value) {
		return Component.literal(name + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(value).withStyle(ChatFormatting.WHITE));
	}

	private static HoverEvent text(List<Component> lines) {
		MutableComponent all = Component.empty();
		for (int i = 0; i < lines.size(); i++) {
			if (i > 0) all.append(Component.literal("\n"));
			all.append(lines.get(i));
		}
		return new HoverEvent.ShowText(all);
	}
}
