package com.sbrat.feature.chat;

import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.util.SkyblockState;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Hides spammy Hypixel messages by category, plus the user's own regexes. Only active on Hypixel. */
public final class ChatFilter {
	private record Category(Predicate<SkyToolsConfig.Chat> enabled, List<Pattern> patterns) {}

	private static final List<Category> CATEGORIES = List.of(
			cat(c -> c.hideLobbyJoins,
					"^.* (?:joined|spooked into|slid into|sled into) the lobby!.*$"),
			cat(c -> c.hideWatchdog,
					"^\\[WATCHDOG ANNOUNCEMENT\\]$",
					"^Watchdog has banned [\\d,]+ players in the last 7 days\\.$",
					"^Staff have banned an additional [\\d,]+ players in the last 7 days\\.$",
					"^Blacklisted modifications are a bannable offense!$"),
			cat(c -> c.hideWarping,
					"^Warping\\.\\.\\.$",
					"^Warping you to your SkyBlock island\\.\\.\\.$",
					"^Sending to server .*$",
					"^Sending you to .*$",
					"^Request join for .*$",
					"^Evacuating to Hub\\.\\.\\.$"),
			cat(c -> c.hideWelcome,
					"^Welcome to Hypixel SkyBlock!$",
					"^Latest update: .*$"),
			cat(c -> c.hideProfileInfo,
					"^You are playing on profile: .*$",
					"^Profile ID: .*$"),
			cat(c -> c.hideAbilityCooldown,
					"^This ability is on cooldown for [\\d.]+s\\.$",
					"^Whow! Slow down there!$"),
			cat(c -> c.hideBlocksInWay,
					"^There are blocks in the way!$"),
			cat(c -> c.hideAbilityDamage,
					"^Your .{1,40}? hit [\\d,.]+ (?:enem(?:y|ies)|entit(?:y|ies)|mobs?|targets?) for [\\d,.]+[kKmMbB]? damage\\.?$"),
			cat(c -> c.hideKillCombo,
					"^\\+\\d+ Kill Combo.*$",
					"^Your Kill Combo has expired!.*$"),
			cat(c -> c.hideTeleportPad,
					"^Warped from the .* Teleport Pad to the .* Teleport Pad!$",
					"^This Teleport Pad does not have a destination set!$"),
			cat(c -> c.hideSkyMall,
					"^New buff: .*$",
					"^New day! Your Sky Mall buff changed!$",
					"^You can disable this messaging by toggling Sky Mall in your /hotm!$"),
			cat(c -> c.hideSacks,
					"^\\[Sacks\\] [+-][\\d,]+ items?.*$"),
			cat(c -> c.hideEmptyLines,
					"^\\s*$"),
			cat(c -> c.hideFriendGuildStatus,
					"^(?:Friend|Guild) > \\w{1,16} (?:joined|left)\\.$"),
			cat(c -> c.hideAutopet,
					"^Autopet equipped your .*$"),
			cat(c -> c.hideBossDialogue,
					"^\\[BOSS\\] .*$"),
			cat(c -> c.hideFireSaleReminder,
					"^(?:♨ )?(?:A )?Fire Sale .*(?:ending|starting|reminder|in \\d).*$"),
			cat(c -> c.hideOtherDeaths,
					"^ ?☠ (?!You )\\w{1,16} .*$"),
			cat(c -> c.hideDungeonSpam && SkyblockState.inDungeon(),
					"^(?:RARE DROP!|VERY RARE DROP!) .*$",
					"^\\[NPC] Mort: .*$",
					"^Starting in \\d+ seconds?\\.$",
					"^Your \\w+ stats are doubled because you are the only player using this class!$",
					"^DUNGEON BUFF! .*$",
					"^\\s+(?:Also )?[Gg]ranted you .*$",
					"^\\w{1,16} has obtained (?:Superboom TNT|Revive Stone|Premium Flesh|Beating Heart|Vitamin Death|Optical Lens|Decoy|Inflatable Jerry|Spirit Leap|Trap|Training Weights|Healing Potion[\\w ]*)(?: x\\d+)?!$",
					"^\\w+ Milestone .: .*$",
					"^Your [\\w' ]+ is now available!$",
					"^Your [\\w' ]+ is ready to use! Press DROP to activate it!$",
					"^Used [\\w' ]+!$",
					"^.{1,40} found an? (?:Wither|Undead) Essence! .*$",
					"^This chest has already been searched!$",
					"^That chest is locked!$",
					"^Your bone plating reduced the damage you took by .*$",
					"^This creature is immune to this kind of magic!$")
	);

	private static List<Pattern> custom = List.of();

	private ChatFilter() {}

	private static Category cat(Predicate<SkyToolsConfig.Chat> enabled, String... regexes) {
		List<Pattern> list = new ArrayList<>();
		for (String r : regexes) list.add(Pattern.compile(r));
		return new Category(enabled, List.copyOf(list));
	}

	public static void init() {
		SkyToolsConfig.onReload(ChatFilter::compileCustom);
		compileCustom();
		ChatBus.filter((message, plain) -> shouldHide(plain));
	}

	private static void compileCustom() {
		List<Pattern> out = new ArrayList<>();
		for (String r : SkyToolsConfig.get().chat.customFilters) {
			if (r == null || r.isBlank()) continue;
			try {
				out.add(com.sbrat.util.SafeRegex.compile(r));
			} catch (PatternSyntaxException e) {
				SkyTools.LOGGER.warn("Ignoring invalid chat filter: {}", r);
			}
		}
		custom = List.copyOf(out);
	}

	static boolean shouldHide(String plain) {
		SkyToolsConfig.Chat config = SkyToolsConfig.get().chat;
		if (!config.filterEnabled || !SkyblockState.onHypixel()) return false;
		for (Category category : CATEGORIES) {
			if (!category.enabled().test(config)) continue;
			for (Pattern p : category.patterns()) {
				if (p.matcher(plain).find()) return true;
			}
		}
		// Your own filters run with a time budget: chat text comes from other players (see SafeRegex).
		for (Pattern p : custom) {
			if (com.sbrat.util.SafeRegex.find(p, plain)) return true;
		}
		return false;
	}
}
