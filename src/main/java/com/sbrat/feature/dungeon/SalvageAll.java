package com.sbrat.feature.dungeon;

import com.mojang.blaze3d.platform.InputConstants;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Notify;
import com.sbrat.core.ScreenOverlays;
import com.sbrat.data.ItemRepo;
import com.sbrat.feature.item.ItemLock;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * A sign in the top-middle slot of the Blacksmith's "Salvage Items" menu. Clicking it moves every common dungeon
 * mob drop from your inventory into the menu, one item at a time; you still press Hypixel's salvage button yourself.
 * Only common dungeon mob gear goes in (see {@link #keepReason}); chest loot and starred, locked or bought items
 * stay where they are. Enchants and reforges don't matter: mob drops come with them. Off by default (it makes several clicks from one press).
 */
public final class SalvageAll {
	public static final String TITLE = "Salvage Items";
	/** The top-middle slot of the menu, where the sign goes. */
	public static final int BUTTON_SLOT = 4;
	private static final int GAP_TICKS = 4;
	private static final int WAIT_TICKS = 20;

	private static AbstractContainerScreen<?> open;
	private static final ArrayDeque<Integer> queue = new ArrayDeque<>();
	private static boolean running;
	private static int waitingSlot = -1;
	private static ItemStack waitingFor = ItemStack.EMPTY;
	private static int waited;
	private static int cooldown;
	private static int added;
	private static int total;

	private SalvageAll() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			// "Salvage Items" (SkyHanni has also seen "Salvage Item")
			if (!enabled() || !Text.strip(screen.getTitle()).trim().startsWith("Salvage Item")) return;
			if (container.getMenu().slots.size() <= BUTTON_SLOT || container.getMenu().slots.get(BUTTON_SLOT).container instanceof Inventory) return;
			if (open != container) stop(null);
			open = container;
			ScreenOverlays.add(screen, (s, g, mx, my, delta) -> draw(container, g, mx, my));
			ScreenEvents.afterTick(screen).register(s -> tick(container));
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				if (!overButton(container, event.x(), event.y())) return true;
				if (event.button() == InputConstants.MOUSE_BUTTON_LEFT) press(container);
				return false;
			});
			ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> !overButton(container, event.x(), event.y()));
			ScreenEvents.remove(screen).register(s -> {
				if (open == container) {
					stop(null);
					open = null;
				}
			});
		});
		// The sign's tooltip replaces whatever Hypixel keeps in that slot (a glass pane).
		com.sbrat.core.SafeTooltip.register((stack, context, flag, lines) -> {
			AbstractContainerScreen<?> s = open;
			if (s == null || Minecraft.getInstance().gui.screen() != s || !enabled()) return;
			if (stack != s.getMenu().slots.get(BUTTON_SLOT).getItem()) return;
			lines.clear();
			lines.addAll(tooltip(s));
		});
	}

	static boolean enabled() {
		return SkyToolsConfig.get().dungeons.salvageAll && SkyblockState.inSkyblock();
	}

	/**
	 * Why an item stays out of Salvage All, or "" if it goes in. Public for the self-test.
	 * Dungeon mob drops come enchanted and reforged, so neither counts. What stays out: anything that isn't
	 * common dungeon mob gear (chest loot such as Livid Dagger or Bonzo's Staff, and non-dungeon gear such as
	 * Arachne or Snow Suit), starred items, locked items, and items that didn't drop in a run (no quality or
	 * floor tier, so bought from an NPC or crafted) or that someone put coins into (recombobulator, potato books,
	 * gemstones, dye, skin).
	 *
	 * @param salvageable Hypixel's flag for common mob gear the Blacksmith salvages
	 * @param dungeonItem Hypixel's flag for dungeon items
	 */
	public static String keepReason(String id, boolean salvageable, boolean dungeonItem, CompoundTag data, String name, boolean locked) {
		if (id.isEmpty()) return "not a SkyBlock item";
		if (!salvageable || !dungeonItem) return "not a dungeon mob drop";
		if (locked) return "locked";
		int stars = data.getIntOr("upgrade_level", -1);
		if (stars < 0) stars = data.getIntOr("dungeon_item_level", 0);
		if (stars > 0 || name.indexOf('✪') >= 0 || name.matches(".*[➊➋➌➍➎].*")) return "starred";
		if (!data.contains("item_tier") && !data.contains("baseStatBoostPercentage")) return "not from a dungeon run";
		if (data.getIntOr("rarity_upgrades", 0) > 0) return "recombobulated";
		if (data.getIntOr("hot_potato_count", 0) > 0) return "has potato books";
		if (data.contains("gems")) return "has gemstones";
		if (data.contains("dye_item") || data.contains("skin")) return "dyed or skinned";
		return "";
	}

	public static boolean goesIn(ItemStack stack) {
		return stack != null && !stack.isEmpty() && keepReason(stack).isEmpty();
	}

	private static String keepReason(ItemStack stack) {
		CompoundTag data = SkyblockItems.customData(stack);
		String id = data.getStringOr("id", "");
		ItemRepo.Info info = id.isEmpty() ? null : ItemRepo.get(id);
		return keepReason(id, info != null && info.salvageable(), info != null && info.dungeonItem(), data,
				stack.getHoverName().getString(), ItemLock.isLocked(stack));
	}

	/** "2 enchanted, 1 starred": why the mob drops in your inventory were kept out, or "" if there are none. */
	private static String keptOut(AbstractContainerMenu menu) {
		java.util.Map<String, Integer> counts = new java.util.LinkedHashMap<>();
		for (Slot slot : menu.slots) {
			if (!(slot.container instanceof Inventory) || !slot.hasItem()) continue;
			String reason = keepReason(slot.getItem());
			if (reason.isEmpty() || reason.equals("not a SkyBlock item") || reason.equals("not a dungeon mob drop")) continue;
			counts.merge(reason, 1, Integer::sum);
		}
		StringBuilder sb = new StringBuilder();
		counts.forEach((reason, n) -> sb.append(sb.isEmpty() ? "" : ", ").append(n).append(' ').append(reason));
		return sb.toString();
	}

	/** Menu slots (your inventory part) holding items that would go in. */
	private static List<Integer> candidates(AbstractContainerMenu menu) {
		List<Integer> out = new ArrayList<>();
		for (int i = 0; i < menu.slots.size(); i++) {
			Slot slot = menu.slots.get(i);
			if (slot.container instanceof Inventory && goesIn(slot.getItem())) out.add(i);
		}
		return out;
	}

	private static void press(AbstractContainerScreen<?> screen) {
		Minecraft mc = Minecraft.getInstance();
		mc.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0f));
		if (running) {
			stop("Stopped. Added " + added + (added == 1 ? " item." : " items."));
			return;
		}
		if (!screen.getMenu().getCarried().isEmpty()) {
			Notify.chat(Component.literal("Put down the item you're holding first.").withStyle(ChatFormatting.GRAY));
			return;
		}
		List<Integer> slots = candidates(screen.getMenu());
		if (slots.isEmpty()) {
			String kept = keptOut(screen.getMenu());
			Notify.chat(Component.literal(kept.isEmpty() ? "Nothing to add: no common dungeon mob drops in your inventory."
					: "Nothing to add. Mob drops kept out: " + kept + ".").withStyle(ChatFormatting.GRAY));
			return;
		}
		queue.clear();
		queue.addAll(slots);
		running = true;
		added = 0;
		total = slots.size();
		waitingSlot = -1;
		cooldown = 0;
	}

	private static void tick(AbstractContainerScreen<?> screen) {
		if (!running || open != screen) return;
		Minecraft mc = Minecraft.getInstance();
		AbstractContainerMenu menu = screen.getMenu();
		if (mc.player == null || mc.gameMode == null || mc.gui.screen() != screen) {
			stop(null);
			return;
		}
		if (waitingSlot >= 0) {
			ItemStack now = menu.slots.get(waitingSlot).getItem();
			if (!ItemStack.matches(now, waitingFor)) {
				added++;
				waitingSlot = -1;
				cooldown = GAP_TICKS;
			} else if (++waited > WAIT_TICKS) {
				stop("Hypixel didn't take " + waitingFor.getHoverName().getString() + ", so I stopped (the menu may be full). Added "
						+ added + (added == 1 ? " item." : " items."));
			}
			return;
		}
		if (cooldown > 0) {
			cooldown--;
			return;
		}
		if (!menu.getCarried().isEmpty()) {
			stop("Stopped: you picked up an item. Added " + added + (added == 1 ? " item." : " items."));
			return;
		}
		while (!queue.isEmpty()) {
			int slot = queue.poll();
			if (slot >= menu.slots.size()) continue;
			ItemStack stack = menu.slots.get(slot).getItem();
			if (!goesIn(stack)) continue; // it moved or changed since the press
			waitingSlot = slot;
			waitingFor = stack.copy();
			waited = 0;
			mc.gameMode.handleContainerInput(menu.containerId, slot, 0, ContainerInput.QUICK_MOVE, mc.player);
			return;
		}
		stop("Added " + added + (added == 1 ? " item" : " items") + " to the salvage menu. Check them, then salvage.");
	}

	private static void stop(String message) {
		boolean was = running;
		running = false;
		queue.clear();
		waitingSlot = -1;
		waitingFor = ItemStack.EMPTY;
		if (was && message != null) Notify.chat(Component.literal(message).withStyle(ChatFormatting.GRAY));
	}

	private static int[] buttonPos(AbstractContainerScreen<?> screen) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		Slot slot = screen.getMenu().slots.get(BUTTON_SLOT);
		return new int[]{acc.sbrat$left() + slot.x, acc.sbrat$top() + slot.y};
	}

	private static boolean overButton(AbstractContainerScreen<?> screen, double mx, double my) {
		if (!enabled()) return false;
		int[] p = buttonPos(screen);
		return mx >= p[0] - 1 && mx < p[0] + 17 && my >= p[1] - 1 && my < p[1] + 17;
	}

	private static List<Component> tooltip(AbstractContainerScreen<?> screen) {
		List<Component> out = new ArrayList<>();
		out.add(Component.literal("Salvage All").withStyle(ChatFormatting.GOLD));
		if (running) {
			out.add(Component.literal("Adding items… (" + added + " so far)").withStyle(ChatFormatting.GRAY));
			out.add(Component.literal("Click to stop").withStyle(ChatFormatting.YELLOW));
			return out;
		}
		int n = candidates(screen.getMenu()).size();
		out.add(Component.literal("Adds the gear dungeon mobs drop from").withStyle(ChatFormatting.GRAY));
		out.add(Component.literal("your inventory to this menu (it never salvages).").withStyle(ChatFormatting.GRAY));
		out.add(Component.literal("Never adds chest loot, or starred, locked or").withStyle(ChatFormatting.DARK_GRAY));
		out.add(Component.literal("bought items.").withStyle(ChatFormatting.DARK_GRAY));
		out.add(Component.empty());
		out.add(n == 0 ? Component.literal("Nothing to add right now").withStyle(ChatFormatting.RED)
				: Component.literal("Click to add " + n + (n == 1 ? " item" : " items")).withStyle(ChatFormatting.YELLOW));
		return out;
	}

	private static void draw(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g, int mx, int my) {
		if (!enabled()) return;
		int[] p = buttonPos(screen);
		int x = p[0], y = p[1];
		g.fill(x, y, x + 16, y + 16, 0xFF8B8B8B); // a plain slot background hides Hypixel's pane
		g.item(new ItemStack(Items.OAK_SIGN), x, y);
		if (running && total > 0) g.fill(x, y + 14, x + Math.max(1, 16 * added / total), y + 16, 0xFF55FF55);
		if (overButton(screen, mx, my)) {
			g.fill(x, y, x + 16, y + 16, 0x80FFFFFF);
			if (!screen.getMenu().slots.get(BUTTON_SLOT).hasItem()) {
				List<net.minecraft.util.FormattedCharSequence> lines = new ArrayList<>();
				for (Component c : tooltip(screen)) lines.add(c.getVisualOrderText());
				g.setTooltipForNextFrame(Minecraft.getInstance().font, lines, mx, my);
			}
		}
	}
}
