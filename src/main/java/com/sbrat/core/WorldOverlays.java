package com.sbrat.core;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.minecraft.client.Minecraft;

/**
 * Everything SB-Rat draws in the world (waypoints, mining markers, starred mobs, marked players) is drawn
 * here once per frame, at the end of Minecraft's level extraction — inside the game's per-frame gizmo
 * collection. Per-frame (instead of per-tick) means moving things are outlined exactly where they're drawn.
 */
public final class WorldOverlays {
	private WorldOverlays() {}

	public static void register() {
		LevelExtractionEvents.END_EXTRACTION.register(ctx -> {
			Minecraft mc = Minecraft.getInstance();
			if (mc.player == null || mc.level == null) return;
			Waypoints.setPartialTick(ctx.deltaTracker().getGameTimeDeltaPartialTick(false));
			Waypoints.setEye(ctx.camera().position());
			run("waypoints", () -> Waypoints.render(mc));
			run("mining", () -> com.sbrat.feature.mining.Commissions.render(mc));
			run("crystal hollows", () -> com.sbrat.feature.mining.CrystalHollowsMap.render(mc));
			run("goblin esp", () -> com.sbrat.feature.mining.GoblinEsp.render(mc));
			run("ender nodes", () -> com.sbrat.feature.misc.EnderNodes.render(mc));
			run("starred mobs", () -> com.sbrat.feature.dungeon.StarredMobs.render(mc));
			run("dungeon doors", () -> com.sbrat.feature.dungeon.DungeonDoors.render(mc));
			run("etherwarp", () -> com.sbrat.feature.item.EtherwarpHighlight.render(mc));
			run("placement preview", () -> com.sbrat.feature.item.PlacementPreview.render(mc));
			run("teleport preview", () -> com.sbrat.feature.item.TeleportPreview.render(mc));
			run("jerry's workshop", () -> com.sbrat.feature.winter.JerryWorkshop.render(mc));
			run("century cakes", () -> com.sbrat.feature.misc.CenturyCakes.render(mc));
			run("fairy souls", () -> com.sbrat.feature.misc.FairySouls.render(mc));
			run("dungeon puzzles", () -> com.sbrat.feature.dungeon.Puzzles.render(mc));
			run("room puzzles", () -> com.sbrat.feature.dungeon.RoomPuzzles.render(mc));
			run("water board", () -> com.sbrat.feature.dungeon.WaterBoard.render(mc));
			run("dungeon devices", () -> com.sbrat.feature.dungeon.Devices.render(mc));
			run("secret waypoints", () -> com.sbrat.feature.dungeon.SecretWaypoints.render(mc));
			run("dwarven npcs", () -> com.sbrat.feature.mining.DwarvenNpcs.render(mc));
			run("slayer", () -> com.sbrat.feature.slayer.Slayers.render(mc));
			run("garden", () -> com.sbrat.feature.farming.Garden.render(mc));
			run("trapper", () -> com.sbrat.feature.farming.Trapper.render(mc));
			run("hunting", () -> com.sbrat.feature.hunting.Hunting.render(mc));
			run("metal detector", () -> com.sbrat.feature.mining.MetalDetector.render(mc));
			run("titanium glow", () -> com.sbrat.feature.mining.TitaniumGlow.render(mc));
			run("hotspots", () -> com.sbrat.feature.fishing.Hotspots.render(mc));
			run("fish marks", () -> com.sbrat.feature.hud.FishingHelper.render(mc));
			run("kuudra", () -> com.sbrat.feature.crimson.Kuudra.render(mc));
			run("burrows", () -> com.sbrat.feature.events.Burrows.render(mc));
			run("egglocator", () -> com.sbrat.feature.events.HoppityEggs.render(mc));
			run("pest locator", () -> com.sbrat.feature.farming.PestLocator.render(mc));
			run("dojo", () -> com.sbrat.feature.crimson.Dojo.render(mc));
			run("carnival", () -> com.sbrat.feature.events.Carnival.render(mc));
			run("fruit digging", () -> com.sbrat.feature.events.FruitDigging.render(mc));
			run("thunder sparks", () -> com.sbrat.feature.fishing.Bait.render(mc));
			run("wishing compass", () -> com.sbrat.feature.mining.WishingCompass.render(mc));
			run("mineshaft corpses", () -> com.sbrat.feature.mining.MineshaftCorpses.render(mc));
			run("bedrock warning", () -> com.sbrat.feature.mining.BedrockWarning.render(mc));
			run("pickobulus preview", () -> com.sbrat.feature.mining.PickobulusPreview.render(mc));
			run("treasure chests", () -> com.sbrat.feature.mining.TreasureChests.render(mc));
			run("rift", () -> com.sbrat.feature.rift.Rift.render(mc));
			run("mirrorverse", () -> com.sbrat.feature.rift.Mirrorverse.render(mc));
			run("temple puzzles", () -> com.sbrat.feature.foraging.TemplePuzzles.render(mc));
			run("quest helper", () -> com.sbrat.feature.misc.QuestHelper.render(mc));
		});
	}

	private static void run(String what, Runnable r) {
		try {
			r.run();
		} catch (RuntimeException e) {
			ErrorLog.once("Drawing " + what, e);
		}
	}
}
