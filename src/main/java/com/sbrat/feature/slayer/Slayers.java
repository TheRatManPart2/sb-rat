package com.sbrat.feature.slayer;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ChatBus;
import com.sbrat.core.HudManager;
import com.sbrat.core.HudWidget;
import com.sbrat.core.Notify;
import com.sbrat.core.Waypoints;
import com.sbrat.feature.party.Party;
import com.sbrat.util.Numbers;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Slayer helpers: your quest and progress, boss spawn and miniboss alerts, an outline on your own boss,
 * party members' boss spawn alerts, kill times, bosses and XP per hour, and boss mechanics (Voidgloom beacons, Inferno attunement,
 * Bloodfiend twinclaws / stake).
 */
public final class Slayers extends HudWidget {
	public static final Pattern QUEST = Pattern.compile("\\b(Revenant Horror|Atoned Horror|Tarantula Broodfather|Conjoined Brood|Sven Packmaster|Packmaster Soul"
			+ "|Voidgloom Seraph|Inferno Demonlord|Riftstalker Bloodfiend|Bloodfiend)(?:\\s+(V|IV|III|II|I))?\\b");
	public static final Pattern PROGRESS = Pattern.compile("\\(?([\\d,.]+[kKmM]?)/([\\d,.]+[kKmM]?)\\)? (?:Combat XP|Kills)");
	public static final Pattern NEXT_LEVEL = Pattern.compile("^\\W*(Wolf|Zombie|Spider|Enderman|Blaze|Vampire) Slayer LVL (\\d) - (?:Next LVL in ([\\d,]+) XP!|LVL MAXED OUT!)");
	public static final Pattern MINIBOSS = Pattern.compile("^SLAYER MINI-BOSS (.+?) has spawned!");
	/** Slayer miniboss name tags, e.g. "[Lv460] Revenant Champion 1.2M❤". */
	public static final Pattern MINIBOSS_TAG = Pattern.compile("\\b(Revenant Sycophant|Revenant Champion|Deformed Revenant|Atoned Champion|Atoned Revenant"
			+ "|Tarantula Vermin|Tarantula Beast|Mutant Tarantula|Primordial Jockey|Primordial Viscount"
			+ "|Pack Enforcer|Sven Follower|Sven Alpha|Follower Soul|Primal Soul|Voidling Devotee|Voidling Radical"
			+ "|Voidcrazed Maniac|Flare Demon|Kindleheart Demon|Burningsoul Demon)\\b");
	private static final MinibossMemory minibossMemory = new MinibossMemory();
	/** Slayer minibosses near you, for the through-walls outline. */
	private static List<Entity> minibosses = List.of();
	/** The world {@link #minibosses} were found in, so a world change never outlines mobs from the old one. */
	private static net.minecraft.client.multiplayer.ClientLevel minibossLevel;
	/** The server {@link #minibossLevel} is on, "" until it's known for sure. */
	private static String minibossServer = "";
	private static long minibossWorldAt;
	private static final long WORLD_SETTLE_MS = 2000;
	/** A name tag younger than this just appeared. */
	private static final int NEW_TAG_TICKS = 40;
	private static long lastMinibossAlert;
	/** The chat line and the name tag both report one spawn, and either can trail the other by a few seconds. */
	private static final long MINIBOSS_DEDUPE_MS = 5000;
	/** False until the first scan of a quest, which only notes the tags already around (other players' minibosses). */
	private static boolean minibossScanPrimed;
	private static final int[] XP = {5, 25, 100, 500, 1500};
	private static final int[] VAMPIRE_XP = {10, 25, 60, 120, 150};

	// quest state
	private static String boss = "";
	private static int tier;
	private static String progress = "";
	private static boolean bossAlive;
	/**
	 * Whether the next "Slay the boss!" may alert. Spent when the boss spawns and only re-armed by a new quest
	 * (quest started, or kill progress on the sidebar), so the sidebar still saying "Slay the boss!" after you die
	 * or respawn doesn't alert again.
	 */
	private static boolean spawnAlertArmed = true;
	private static long questStartAt, spawnAt;
	/** When the last boss died or the quest failed: the sidebar can still say "Slay the boss!" for a moment after. */
	private static long endedAt;
	private static final long STALE_SIDEBAR_MS = 5000;
	private static Entity bossEntity;
	private static String mechanic = "";
	private static String bossHp = "";
	/** Blaze slayer fire pillar tag: "5s 8 hits". */
	public static final Pattern PILLAR = Pattern.compile("(\\d+)s \\d+ hits");
	private static int lastPillarAlert = -1;
	/** "   RNG Meter - 728,269 Stored XP" after a kill. */
	public static final Pattern RNG = Pattern.compile("^RNG Meter - ([\\d,]+) Stored XP");
	/** Slayer ("zombie") and tier of the last boss that spawned: the lines after it can come once the sidebar has moved on. */
	private static String lastFamily = "";
	private static int lastTier;
	/** What the current quest cost, 0 if not seen. */
	private static double questPaid;
	/** Slayer XP the last boss of {@link #gainFamily} at {@link #gainTier} gave, so mayor bonuses count. */
	private static String gainFamily = "";
	private static int gainTier;
	private static double gain;
	private static long laserSince;
	public static final Pattern HP = Pattern.compile("([\\d.,]+[kKmMbB]?)(?:/[\\d.,]+[kKmMbB]?)?❤");
	private static int mechanicColor = 0xFFFFFF;
	private static final List<BlockPos> beacons = new ArrayList<>();
	private static long lastTwinclaws;

	// party bosses: "Spawned by" tags already alerted on, and the last alert per player
	private static final Set<Integer> seenPartyTags = new HashSet<>();
	private static final Map<String, Long> lastPartyAlert = new HashMap<>();
	/** Party members' bosses near you, outlined only in carry mode. */
	private static List<Entity> partyBosses = List.of();
	private static long lastPartyRefresh;

	// session
	private static int kills;
	private static long sessionStart;
	private static long totalKillMs, bestKillMs;
	private static double xpGained;

	public Slayers() {
		super("slayer", "Slayer", 4, 156);
	}

	/** /sbr reset slayer: starts the session over (kills, kill times, XP gained). */
	public static void resetSession() {
		kills = 0;
		sessionStart = 0;
		totalKillMs = 0;
		bestKillMs = 0;
		xpGained = 0;
	}

	public static void init() {
		HudManager.add(new Slayers());
		ChatBus.onChat((message, plain) -> onChat(plain.trim()));
	}

	/** Tier XP for a boss. Public for the self-test. */
	public static int xpFor(String bossName, int tier) {
		if (tier < 1 || tier > 5) return 0;
		return bossName.contains("Bloodfiend") ? VAMPIRE_XP[tier - 1] : XP[tier - 1];
	}

	public static void onChat(String plain) {
		long now = System.currentTimeMillis();
		SkyToolsConfig.Slayer c = SkyToolsConfig.get().slayer;
		switch (plain) {
			case "SLAYER QUEST STARTED!" -> {
				questStartAt = now;
				spawnAlertArmed = true;
				spawnAt = 0;
				return;
			}
			case "Your Slayer Quest has been cancelled!", "SLAYER QUEST FAILED!" -> {
				endedAt = now;
				spawnAt = 0;
				bossAlive = false;
				bossEntity = null;
				return;
			}
			case "NICE! SLAYER BOSS SLAIN!", "SLAYER QUEST COMPLETE!" -> {
				if (spawnAt > 0) {
					long took = now - spawnAt;
					if (sessionStart == 0) sessionStart = questStartAt > 0 ? questStartAt : spawnAt;
					kills++;
					totalKillMs += took;
					if (bestKillMs == 0 || took < bestKillMs) bestKillMs = took;
					xpGained += xpPerBoss(slayerFamily(boss), tier); // with the mayor's bonus, like "Next level"
					SlayerKillsTooltip.learnPaid(lastFamily, lastTier, questPaid);
					questPaid = 0;
					if (c.killTime) {
						String total = questStartAt > 0 ? "  (quest " + secs(now - questStartAt) + ")" : "";
						Notify.chat(Component.literal("Boss killed in ").withStyle(ChatFormatting.GRAY)
								.append(Component.literal(secs(took)).withStyle(ChatFormatting.GREEN, ChatFormatting.BOLD))
								.append(Component.literal(total).withStyle(ChatFormatting.DARK_GRAY)));
					}
				}
				endedAt = now;
				spawnAt = 0;
				bossAlive = false;
				bossEntity = null;
				return;
			}
			default -> { }
		}
		Matcher m = MINIBOSS.matcher(plain);
		if (m.find()) {
			if (c.minibossAlert && now - lastMinibossAlert > MINIBOSS_DEDUPE_MS) minibossAlert(m.group(1));
			lastMinibossAlert = now;
			return;
		}
		Matcher rng = RNG.matcher(plain);
		if (rng.find()) {
			com.sbrat.feature.rng.RngMeter.onSlayerStored(lastFamily, Numbers.parse(rng.group(1)));
			return;
		}
		Matcher n = NEXT_LEVEL.matcher(plain);
		if (n.find()) {
			onLevelLine(n.group(1).toLowerCase(Locale.ROOT), Integer.parseInt(n.group(2)), n.group(3) == null ? 0 : (int) Numbers.parse(n.group(3)));
		}
	}

	/** "Zombie Slayer LVL 7 - Next LVL in 12,345 XP!" after a boss: says what the way there costs. */
	private static void onLevelLine(String family, int level, int left) {
		int before = SlayerKillsTooltip.left(family);
		SlayerKillsTooltip.fromChat(family, level, left);
		if (!family.equals(lastFamily) || lastTier < 1) return;
		double base = SlayerKillsTooltip.xp(family, lastTier), got = before - left;
		// anything else means a level-up or bosses done without the mod
		if (left > 0 && got >= base && got <= base * 1.5) {
			gainFamily = family;
			gainTier = lastTier;
			gain = got;
		}
		String cost = SlayerKillsTooltip.costToLevel(family, lastTier, left, xpPerBoss(family, lastTier));
		if (cost.isEmpty() || !SkyToolsConfig.get().slayer.levelCost) return;
		int bosses = (int) Math.ceil(left / xpPerBoss(family, lastTier));
		Notify.chat(Component.literal("Slayer LVL " + (level + 1) + " costs ").withStyle(ChatFormatting.GRAY)
				.append(Component.literal(cost).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
				.append(Component.literal(" more (" + Numbers.full(bosses) + " T" + lastTier + ")").withStyle(ChatFormatting.GRAY)));
	}

	/** Coins a quest just took from your purse or bank. Called by the profit tracker, which watches both. */
	public static void onQuestPaid(double coins) {
		questPaid = coins;
	}

	/** Slayer XP one boss gives: what the last one gave, else the usual amount with the mayor's bonus. */
	private static double xpPerBoss(String family, int tier) {
		if (gain > 0 && family.equals(gainFamily) && tier == gainTier) return gain;
		return SlayerKillsTooltip.xp(family, tier) * (com.sbrat.data.Election.hasPerk("Slayer XP Buff") ? 1.25 : 1);
	}

	private static List<String> lastSidebar;

	public static void tick(Minecraft mc) {
		if (mc.player == null || mc.level == null || !SkyblockState.inSkyblock()) {
			minibosses = List.of(); // don't keep outlining mobs from a world you've left
			partyBosses = List.of();
			return;
		}
		List<String> sidebar = SkyblockState.sidebar();
		if (sidebar != lastSidebar) { // a new list twice a second
			lastSidebar = sidebar;
			readSidebar(sidebar);
		}
		if (!SkyToolsConfig.get().slayer.carryMode) partyBosses = List.of();
		else if (mc.player.tickCount % 10 == 0) tickPartyBosses(mc);
		tickMinibossWorld(mc);
		tickMinibosses(mc); // every tick: a miniboss alert a quarter second late is noticeable
		if (mc.player.tickCount % 5 == 0) {
			minibosses = scanMinibosses(mc);
		}
		if (!bossAlive) {
			mechanic = "";
			beacons.clear();
			return;
		}
		if (bossEntity == null || !bossEntity.isAlive() || bossEntity.isRemoved()) bossEntity = findBoss(mc);
		if (bossEntity != null && SkyToolsConfig.get().slayer.bossMechanics) {
			tickMechanics(mc);
		} else { // out of sight: an old "BEACON!" or attunement would be wrong by now
			mechanic = "";
			beacons.clear();
		}
		bossHp = bossEntity == null ? "" : readHp(mc);
	}

	/** Reads the quest, progress and "Slay the boss!" from the sidebar lines. Public for the self-test. */
	public static void readSidebar(List<String> lines) {
		String foundBoss = "";
		int foundTier = 0;
		String foundProgress = "";
		boolean slay = false;
		boolean inQuest = false;
		for (String raw : lines) {
			String line = raw.trim();
			if (line.equals("Slayer Quest")) { inQuest = true; continue; }
			Matcher q = QUEST.matcher(line);
			if (q.find() && (inQuest || line.startsWith(q.group(1)))) {
				foundBoss = q.group(1);
				foundTier = q.group(2) == null ? 0 : Numbers.roman(q.group(2));
				continue;
			}
			if (!foundBoss.isEmpty()) {
				Matcher p = PROGRESS.matcher(line);
				if (p.find()) foundProgress = p.group(1) + "/" + p.group(2) + (p.group().endsWith("Kills") ? " kills" : " XP");
				if (line.equals("Slay the boss!")) slay = true;
				if (line.equals("Boss slain!")) foundProgress = "slain";
			}
		}
		boss = foundBoss;
		tier = foundTier;
		progress = foundProgress;
		if (!slay && !foundProgress.isEmpty() && !foundProgress.equals("slain")) spawnAlertArmed = true;
		if (slay && !bossAlive) {
			if (System.currentTimeMillis() - endedAt < STALE_SIDEBAR_MS) return; // the one you just killed
			bossAlive = true;
			spawnAt = System.currentTimeMillis();
			lastFamily = slayerFamily(boss);
			lastTier = tier;
			bossEntity = null;
			boolean alert = spawnAlertArmed;
			spawnAlertArmed = false;
			if (alert && SkyToolsConfig.get().slayer.spawnAlert) {
				Notify.title(Component.literal("BOSS SPAWNED").withStyle(ChatFormatting.DARK_RED, ChatFormatting.BOLD),
						Component.literal(boss).withStyle(ChatFormatting.RED), 30);
				Notify.chat(Component.literal("Your ").withStyle(ChatFormatting.GRAY)
						.append(Component.literal(boss + (tier > 0 ? " " + roman(tier) : "")).withStyle(ChatFormatting.RED, ChatFormatting.BOLD))
						.append(Component.literal(" spawned!").withStyle(ChatFormatting.GRAY)));
				Notify.ping();
			}
		} else if (!slay && bossAlive && !foundBoss.isEmpty()) {
			bossAlive = false; // slain, left the quest area or the boss despawned
		}
	}

	public static boolean bossAlive() { return bossAlive; }

	/** "MINIBOSS SPAWNED" title and a ping. No chat line: Hypixel already posts one, and a second read as a double alert. */
	private static void minibossAlert(String name) {
		Notify.title(Component.literal("MINIBOSS SPAWNED").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
				Component.literal(name).withStyle(ChatFormatting.YELLOW), 25);
		Notify.ping();
	}

	/** Notices a new world, and which server it is once the sidebar shows it. */
	private static void tickMinibossWorld(Minecraft mc) {
		long now = System.currentTimeMillis();
		if (minibossLevel != mc.level) {
			minibossLevel = mc.level;
			minibossServer = "";
			minibossWorldAt = now;
			minibossScanPrimed = false;
			minibosses = List.of();
			minibossMemory.newWorld();
		}
		// the sidebar can still name the last server for a moment
		if (minibossServer.isEmpty() && now - minibossWorldAt > WORLD_SETTLE_MS) minibossServer = SkyblockState.serverId();
	}

	/**
	 * Backup for the "SLAYER MINI-BOSS ... has spawned!" chat line: a new miniboss name tag near you while your quest is
	 * still collecting kills. Each miniboss alerts once, also when you leave and come back, and not right after the chat
	 * line already did.
	 */
	private static void tickMinibosses(Minecraft mc) {
		if (boss.isEmpty() || bossAlive || !SkyToolsConfig.get().slayer.minibossAlert || minibossServer.isEmpty()) {
			minibossScanPrimed = false;
			return;
		}
		// minibosses spawn where you killed the mob. With a Hyperion you're often 10+ blocks away by the time the tag shows,
		// so look 20 blocks out, but only alert for tags that just appeared, not another player's miniboss walking up.
		for (com.sbrat.util.NameTags.Tag named : com.sbrat.util.NameTags.in(mc, mc.player.getBoundingBox().inflate(20))) {
			ArmorStand tag = named.stand();
			String name = MINIBOSS_ON_TAG.of(named);
			if (name == null) continue;
			boolean isNew = minibossMemory.isNew(minibossServer, tag.getId(), name, tag.position());
			if (!isNew || !minibossCounts(name) || !minibossScanPrimed || tag.tickCount > NEW_TAG_TICKS) continue;
			long now = System.currentTimeMillis();
			if (now - lastMinibossAlert > MINIBOSS_DEDUPE_MS) minibossAlert(name);
			lastMinibossAlert = now;
		}
		minibossScanPrimed = true;
	}

	/**
	 * Every slayer miniboss the server sends: remembers where it is, for when you walk out of range.
	 *
	 * @return the mobs under the tags within the ESP range, to outline
	 */
	private static List<Entity> scanMinibosses(Minecraft mc) {
		if (boss.isEmpty()) return List.of();
		List<Entity> out = new ArrayList<>();
		Set<Integer> loaded = new HashSet<>();
		long now = System.currentTimeMillis();
		Vec3 player = mc.player.position();
		AABB espArea = mc.player.getBoundingBox().inflate(SkyToolsConfig.get().misc.espRange());
		for (com.sbrat.util.NameTags.Tag named : com.sbrat.util.NameTags.in(mc, mc.player.getBoundingBox().inflate(160))) {
			ArmorStand tag = named.stand();
			String name = MINIBOSS_ON_TAG.of(named);
			if (name == null) continue;
			loaded.add(tag.getId());
			minibossMemory.see(tag.getId(), name, tag.position(), dying(mc, named), player, SkyblockState.location(), now);
			// a tag that just appeared is left to tickMinibosses, which may still alert for it
			if (tag.tickCount > NEW_TAG_TICKS && !minibossServer.isEmpty()) minibossMemory.isNew(minibossServer, tag.getId(), name, tag.position());
			if (!minibossCounts(name) || !espArea.intersects(tag.getBoundingBox())) continue;
			Entity body = com.sbrat.util.NameTags.near(mc, tag, 1, 3);
			if (body != null && !out.contains(body)) out.add(body);
		}
		minibossMemory.update(loaded, player, now);
		return out;
	}

	/**
	 * Whether a miniboss is worth an alert or outline: it matches the slayer you're doing, or carry mode is on and
	 * you're in a party (a party member's quest can be a different slayer). No quest, no minibosses.
	 */
	private static boolean minibossCounts(String miniboss) {
		if (boss.isEmpty()) return false;
		if (SkyToolsConfig.get().slayer.carryMode && Party.inParty()) return true;
		return sameSlayer(boss, miniboss);
	}

	/** Whether a quest boss and a miniboss belong to the same slayer, e.g. Revenant Horror and Revenant Champion. Public for the self-test. */
	public static boolean sameSlayer(String questBoss, String miniboss) {
		String a = slayerFamily(questBoss);
		return !a.isEmpty() && a.equals(slayerFamily(miniboss));
	}

	/** "zombie", "spider", ... from a slayer boss or miniboss name, or "". */
	public static String slayerFamily(String name) {
		if (name.contains("Revenant") || name.contains("Atoned")) return "zombie";
		if (name.contains("Tarantula") || name.contains("Brood") || name.contains("Primordial")) return "spider";
		if (name.contains("Sven") || name.contains("Pack Enforcer") || name.contains("Soul")) return "wolf";
		if (name.contains("Voidgloom") || name.contains("Voidling") || name.contains("Voidcrazed")) return "enderman";
		if (name.contains("Inferno") || name.contains("Demon")) return "blaze";
		if (name.contains("Bloodfiend")) return "vampire";
		return "";
	}

	/** The miniboss on a name tag, or null. */
	private static final com.sbrat.util.NameTags.Reader<String> MINIBOSS_ON_TAG = new com.sbrat.util.NameTags.Reader<>(Slayers::minibossName);

	/** Whether the mob under a name tag is dying: the tag says 0 health, or the only mob there is playing its death animation. */
	private static boolean dying(Minecraft mc, com.sbrat.util.NameTags.Tag named) {
		if (MinibossMemory.noHealth(named.text())) return true;
		ArmorStand tag = named.stand();
		return com.sbrat.util.NameTags.near(mc, tag, 1, 3) == null
				&& com.sbrat.util.NameTags.closest(mc, tag, tag.getBoundingBox().inflate(1, 3, 1), 1.5, 3,
						e -> e instanceof LivingEntity mob && !(e instanceof ArmorStand) && e != mc.player && mob.isDeadOrDying()) != null;
	}

	/** "Revenant Champion" from a miniboss name tag, or null. Public for the self-test. */
	public static String minibossName(String tag) {
		if (tag.startsWith("Spawned by")) return null;
		Matcher m = MINIBOSS_TAG.matcher(tag);
		return m.find() ? m.group(1) : null;
	}

	/** Alerts once when a boss "Spawned by" a party member shows up near you. */
	private static void tickPartyBosses(Minecraft mc) {
		long now = System.currentTimeMillis();
		// keep the party list fresh: once at the start, and a few seconds after chat says the party changed
		if (((lastPartyRefresh == 0 && Party.updatedAt() == 0) || Party.changedAt() > Party.updatedAt()) && now - Party.changedAt() > 2000
				&& now - lastPartyRefresh > 60_000) {
			lastPartyRefresh = now;
			Party.requestList();
		}
		if (!Party.inParty() || Party.members().size() < 2) {
			seenPartyTags.clear();
			partyBosses = List.of();
			return;
		}
		List<Entity> bodies = new ArrayList<>();
		List<String> names = new ArrayList<>();
		for (Party.Member m : Party.members()) names.add(m.name());
		String me = mc.player.getName().getString();
		Set<Integer> present = new HashSet<>();
		for (com.sbrat.util.NameTags.Tag named : com.sbrat.util.NameTags.in(mc, mc.player.getBoundingBox().inflate(48))) {
			ArmorStand tag = named.stand();
			String who = partySpawner(named.text(), me, names);
			if (who == null) continue;
			present.add(tag.getId());
			Entity body = bodyUnder(mc, tag);
			if (body != null) bodies.add(body);
			if (!seenPartyTags.add(tag.getId()) || !SkyToolsConfig.get().slayer.partySpawnAlert) continue;
			Long last = lastPartyAlert.get(who.toLowerCase(Locale.ROOT));
			if (last != null && now - last < 15_000) continue; // Hypixel sometimes re-sends the tag
			lastPartyAlert.put(who.toLowerCase(Locale.ROOT), now);
			String bossName = bossNameNear(mc, tag);
			Notify.title(Component.literal("PARTY BOSS").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
					Component.literal(who + "'s " + (bossName.isEmpty() ? "boss" : bossName) + " spawned").withStyle(ChatFormatting.YELLOW), 30);
			Notify.chat(Component.literal(who).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD)
					.append(Component.literal("'s ").withStyle(ChatFormatting.GRAY))
					.append(Component.literal(bossName.isEmpty() ? "slayer boss" : bossName).withStyle(ChatFormatting.RED))
					.append(Component.literal(" spawned!").withStyle(ChatFormatting.GRAY)));
			Notify.ping();
		}
		seenPartyTags.retainAll(present);
		partyBosses = bodies;
	}

	/**
	 * The party member named on a "Spawned by: name" tag, as written in the party list, or null when the tag is
	 * someone else's (or yours). Public for the self-test.
	 */
	public static String partySpawner(String tag, String me, Collection<String> party) {
		if (!tag.startsWith("Spawned by: ")) return null;
		String who = tag.substring(12).trim();
		if (who.isEmpty() || who.equalsIgnoreCase(me)) return null;
		for (String p : party) if (p.equalsIgnoreCase(who)) return p;
		return null;
	}

	/** "Revenant Horror" from the boss's own name tag just above a "Spawned by" tag, or "". */
	private static String bossNameNear(Minecraft mc, ArmorStand spawnedBy) {
		AABB around = spawnedBy.getBoundingBox().inflate(1.5, 2, 1.5);
		for (com.sbrat.util.NameTags.Tag named : com.sbrat.util.NameTags.in(mc, around)) {
			ArmorStand s = named.stand();
			Matcher q = QUEST.matcher(named.text());
			if (q.find()) return q.group(1);
		}
		return "";
	}

	public static String boss() { return boss; }

	public static int tier() { return tier; }

	/** The boss under your "Spawned by: <you>" tag. */
	private static Entity findBoss(Minecraft mc) {
		String me = mc.player.getName().getString();
		for (com.sbrat.util.NameTags.Tag named : com.sbrat.util.NameTags.in(mc, mc.player.getBoundingBox().inflate(40))) {
			ArmorStand tag = named.stand();
			String n = named.text();
			if (!n.startsWith("Spawned by: ") || !n.substring(12).trim().equals(me)) continue;
			Entity best = bodyUnder(mc, tag);
			if (best != null) return best;
		}
		return null;
	}

	/** The mob just under a "Spawned by" tag, or null. */
	private static Entity bodyUnder(Minecraft mc, ArmorStand tag) {
		AABB around = new AABB(tag.getX() - 1.5, tag.getY() - 4, tag.getZ() - 1.5, tag.getX() + 1.5, tag.getY() + 0.5, tag.getZ() + 1.5);
		return com.sbrat.util.NameTags.closest(mc, tag, around, 0, 8, e -> e instanceof LivingEntity && !(e instanceof ArmorStand) && e != mc.player);
	}

	/** The boss's health from the name tag over it. */
	private static String readHp(Minecraft mc) {
		for (com.sbrat.util.NameTags.Tag named : com.sbrat.util.NameTags.in(mc, bossEntity.getBoundingBox().inflate(1.5, 3, 1.5))) {
			ArmorStand s = named.stand();
			String h = hpFrom(named.text());
			if (!h.isEmpty()) return h;
		}
		return "";
	}

	/** "1.5M" from a boss name tag like "☠ Revenant Horror 1.5M❤", or "". Public for the self-test. */
	public static String hpFrom(String tag) {
		if (tag.startsWith("Spawned by")) return "";
		Matcher m = HP.matcher(tag.replace(" ", ""));
		return m.find() ? m.group(1) : "";
	}

	private static void tickMechanics(Minecraft mc) {
		mechanic = "";
		int pillarSecs = Integer.MAX_VALUE; // the pillar that goes off first
		AABB near = bossEntity.getBoundingBox().inflate(8, 4, 8);
		for (com.sbrat.util.NameTags.Tag named : com.sbrat.util.NameTags.in(mc, near)) {
			ArmorStand s = named.stand();
			String n = named.text();
			for (String a : new String[]{"ASHEN", "SPIRIT", "CRYSTAL", "AURIC"}) {
				if (n.contains(a)) {
					mechanic = "Attunement: " + a;
					mechanicColor = switch (a) {
						case "ASHEN" -> 0xAAAAAA;
						case "SPIRIT" -> 0xFFFFFF;
						case "CRYSTAL" -> 0x55FFFF;
						default -> 0xFFFF55;
					};
				}
			}
			if (n.contains("TWINCLAWS") && System.currentTimeMillis() - lastTwinclaws > 3000) {
				lastTwinclaws = System.currentTimeMillis();
				Notify.title(Component.literal("TWINCLAWS").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), null, 20);
				Notify.ping();
			}
			Matcher pillar = PILLAR.matcher(n);
			if (pillar.find()) pillarSecs = Math.min(pillarSecs, Integer.parseInt(pillar.group(1)));
			if (n.contains("MANIA")) {
				mechanic = "MANIA";
				mechanicColor = 0xFF55FF;
			}
		}
		if (pillarSecs != Integer.MAX_VALUE) {
			mechanic = "Fire pillar: " + pillarSecs + "s";
			mechanicColor = 0xFF5555;
			if (pillarSecs > 3) {
				lastPillarAlert = -1; // a new pillar: warn from 3 again
			} else if (pillarSecs != lastPillarAlert) {
				lastPillarAlert = pillarSecs;
				Notify.title(Component.literal("PILLAR " + pillarSecs + "s").withStyle(ChatFormatting.RED, ChatFormatting.BOLD), null, 12);
			}
		}
		if (bossEntity.hasCustomName() && Text.strip(bossEntity.getCustomName()).contains("҉") || nameTagContains(mc, "҉")) {
			mechanic = "STAKE IT NOW";
			mechanicColor = 0xFF5555;
		}
		// Voidgloom laser phase: the boss rides an armor stand while it spins its lasers.
		if (boss.equals("Voidgloom Seraph") && bossEntity.getVehicle() != null) {
			if (laserSince == 0) laserSince = System.currentTimeMillis();
			mechanic = String.format(Locale.ROOT, "Laser phase %.1fs", (System.currentTimeMillis() - laserSince) / 1000.0);
			mechanicColor = 0xD070FF;
		} else {
			laserSince = 0;
		}
		if (boss.equals("Voidgloom Seraph") && mc.player.tickCount % 5 == 0) {
			beacons.clear();
			BlockPos c = bossEntity.blockPosition();
			for (BlockPos p : BlockPos.betweenClosed(c.offset(-12, -4, -12), c.offset(12, 6, 12))) {
				if (mc.level.getBlockState(p).is(Blocks.BEACON)) beacons.add(p.immutable());
			}
		}
		if (!beacons.isEmpty()) { // every tick, or the text blinks between the scans above
			mechanic = "BEACON! Break it!";
			mechanicColor = 0xFF5555;
		}
	}

	private static boolean nameTagContains(Minecraft mc, String what) {
		AABB above = bossEntity.getBoundingBox().inflate(1, 3, 1);
		for (com.sbrat.util.NameTags.Tag named : com.sbrat.util.NameTags.in(mc, above)) {
			ArmorStand s = named.stand();
			String n = named.text();
			if (n.contains(what) && (n.contains("Bloodfiend") || n.contains("❤"))) return true;
		}
		return false;
	}

	public static void render(Minecraft mc) {
		if (SkyToolsConfig.get().slayer.minibossEsp && minibossLevel == mc.level && mc.player != null) {
			for (Entity e : minibosses) {
				if (e.isAlive() && !e.isRemoved()) Waypoints.outline(Waypoints.lerpedBox(e).inflate(0.1), SkyToolsConfig.get().look.slayerMiniboss, true);
			}
			for (MinibossMemory.LastSeen m : minibossMemory.lastSeen(SkyblockState.location(), mc.player.position(), System.currentTimeMillis())) {
				if (minibossCounts(m.name())) Waypoints.drawMarker(mc, m.name() + " (last seen)", m.at(), SkyToolsConfig.get().look.slayerMiniboss);
			}
		}
		if (SkyToolsConfig.get().slayer.carryMode && SkyToolsConfig.get().slayer.highlightBoss && minibossLevel == mc.level) {
			for (Entity e : partyBosses) {
				if (e.isAlive() && !e.isRemoved()) Waypoints.outline(Waypoints.lerpedBox(e).inflate(0.1), SkyToolsConfig.get().look.slayerBoss, true);
			}
		}
		if (!bossAlive || bossEntity == null || bossEntity.isRemoved() || bossEntity.level() != mc.level || !SkyToolsConfig.get().slayer.highlightBoss) return;
		Waypoints.outline(Waypoints.lerpedBox(bossEntity).inflate(0.1), SkyToolsConfig.get().look.slayerBoss, true);
		for (BlockPos b : beacons) {
			Waypoints.solid(new AABB(b), 0xFF5555, true);
			Waypoints.text(mc, "BEACON", Vec3.atCenterOf(b).add(0, 0.8, 0), 0xFF5555);
		}
	}

	private static String secs(long ms) {
		return String.format(Locale.ROOT, "%.1fs", ms / 1000.0);
	}

	// ---------------------------------------------------------------- HUD

	@Override
	public boolean enabled() {
		return SkyToolsConfig.get().slayer.hud;
	}

	@Override
	public boolean visible() {
		return SkyblockState.inSkyblock() && (!boss.isEmpty() || kills > 0);
	}

	@Override
	public List<Component> lines() {
		String family = boss.isEmpty() ? lastFamily : slayerFamily(boss);
		int t = boss.isEmpty() ? lastTier : tier;
		int left = SlayerKillsTooltip.left(family);
		double per = xpPerBoss(family, t);
		var meter = SkyToolsConfig.get().rng.enabled ? com.sbrat.feature.rng.RngMeter.get(family) : null;
		Component rng = meter == null ? null : com.sbrat.feature.rng.RngMeter.row(family, meter, t >= 3 ? per : 0); // T1 and T2 don't fill it
		return build(boss, tier, progress, bossAlive ? System.currentTimeMillis() - spawnAt : -1, kills,
				sessionStart == 0 ? 0 : System.currentTimeMillis() - sessionStart, totalKillMs, bestKillMs, xpGained, left, per,
				SlayerKillsTooltip.costToLevel(family, t, left, per), mechanic, mechanicColor, rng);
	}

	@Override
	public List<Component> exampleLines() {
		SkyToolsConfig.RngMeterState meter = new SkyToolsConfig.RngMeterState();
		meter.goal = "Warden Heart";
		meter.need = 2_500_000;
		meter.stored = 728_269;
		return build("Revenant Horror", 4, "1,240/5,000 XP", -1, 6, 15 * 60_000L, 6 * 28_000L, 21_000, 3000, 12_500, 500, "1.25M coins", "", 0,
				com.sbrat.feature.rng.RngMeter.row("zombie", meter, 500));
	}

	static List<Component> build(String boss, int tier, String progress, long aliveMs, int kills, long sessionMs,
								 long totalKillMs, long bestMs, double xp, int toNext, double per, String cost,
								 String mechanic, int mechanicColor, Component rng) {
		List<Component> out = new ArrayList<>();
		out.add(title("Slayer", ChatFormatting.RED));
		if (!boss.isEmpty()) {
			out.add(Component.literal(boss + (tier > 0 ? " " + roman(tier) : "")).withStyle(ChatFormatting.WHITE));
			if (aliveMs >= 0) {
				var alive = Component.literal("Boss alive ").withStyle(ChatFormatting.RED, ChatFormatting.BOLD)
						.append(Component.literal(secs(aliveMs)).withStyle(ChatFormatting.WHITE));
				if (!bossHp.isEmpty()) alive.append(Component.literal("  ❤ " + bossHp).withStyle(ChatFormatting.RED));
				out.add(alive);
			} else if (progress.equals("slain")) {
				out.add(Component.literal("Boss slain, go claim it").withStyle(ChatFormatting.GREEN));
			} else if (!progress.isEmpty()) {
				out.add(kv("Progress", progress, ChatFormatting.YELLOW));
			}
		}
		if (!mechanic.isEmpty()) out.add(Component.literal(mechanic).withStyle(s -> s.withColor(mechanicColor).withBold(true)));
		if (kills > 0) {
			MutableComponent k = kv("Kills", Numbers.full(kills), ChatFormatting.GREEN)
					.append(Component.literal("  avg " + secs(totalKillMs / kills) + "  best " + secs(bestMs)).withStyle(ChatFormatting.GRAY));
			out.add(k);
			if (sessionMs > 60_000) {
				double hours = sessionMs / 3_600_000.0;
				out.add(kv("Per hour", String.format(Locale.ROOT, "%.1f bosses", kills / hours), ChatFormatting.AQUA)
						.append(Component.literal("  " + Numbers.coins(xp / hours) + " XP").withStyle(ChatFormatting.GRAY)));
			}
		}
		if (rng != null) out.add(rng);
		if (toNext > 0) {
			String left = per > 0 ? "  (" + Numbers.full(Math.ceil(toNext / per)) + " bosses)" : "";
			out.add(kv("Next level", Numbers.full(toNext) + " XP", ChatFormatting.LIGHT_PURPLE)
					.append(Component.literal(left).withStyle(ChatFormatting.DARK_GRAY)));
			if (!cost.isEmpty()) out.add(kv("Cost to level", cost, ChatFormatting.GOLD));
		}
		return out;
	}

	private static MutableComponent kv(String k, String v, ChatFormatting color) {
		return Component.literal(k + ": ").withStyle(ChatFormatting.GRAY).append(Component.literal(v).withStyle(color));
	}

	private static String roman(int n) {
		return switch (n) {
			case 1 -> "I";
			case 2 -> "II";
			case 3 -> "III";
			case 4 -> "IV";
			case 5 -> "V";
			default -> String.valueOf(n);
		};
	}
}
