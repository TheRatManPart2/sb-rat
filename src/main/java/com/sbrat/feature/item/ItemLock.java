package com.sbrat.feature.item;

import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Keybinds;
import com.sbrat.core.Notify;
import com.sbrat.core.ScreenOverlays;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.SkyblockItems;
import com.sbrat.util.SkyblockState;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenKeyboardEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.List;
import java.util.Locale;

/**
 * Item lock: hover an item in any inventory and press L (Controls › SB-Rat) to lock it. A locked item can't be
 * dropped, and in sell, salvage, auction, bazaar and NPC shop menus you can't click it in. Press L again to
 * unlock. Unique items lock by their SkyBlock id; stackable ones lock by item type.
 */
public final class ItemLock {
	private static long lastWarned;

	private ItemLock() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container)) return;
			ScreenKeyboardEvents.allowKeyPress(screen).register((s, event) -> {
				if (Keybinds.itemLock == null || !Keybinds.itemLock.matches(event) || !SkyblockState.inSkyblock()
						|| s.getFocused() instanceof net.minecraft.client.gui.components.EditBox) return true;
				Slot slot = ((ContainerScreenAccessor) container).sbrat$hoveredSlot();
				if (slot == null || !slot.hasItem()) return true;
				toggle(slot.getItem());
				return false;
			});
			ScreenOverlays.add(screen, (s, g, mx, my, delta) -> drawLocks(container, g));
		});
	}

	/** What a lock is stored under: the item's uuid, or for stackable items its SkyBlock id; "" if neither. */
	public static String key(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return "";
		String uuid = SkyblockItems.uuid(stack);
		if (!uuid.isEmpty()) return uuid;
		String id = SkyblockItems.skyblockId(stack);
		return id.isEmpty() ? "" : "id:" + id;
	}

	public static boolean isLocked(ItemStack stack) {
		String k = key(stack);
		return !k.isEmpty() && SkyToolsConfig.get().items.lockedItems.contains(k);
	}

	private static void toggle(ItemStack stack) {
		String k = key(stack);
		if (k.isEmpty()) {
			Notify.chat(Component.literal("You can only lock SkyBlock items.").withStyle(ChatFormatting.GRAY));
			return;
		}
		List<String> locked = SkyToolsConfig.get().items.lockedItems;
		boolean now = !locked.remove(k);
		if (now) locked.add(k);
		SkyToolsConfig.save();
		Notify.chat(Component.literal(now ? "Locked " : "Unlocked ").withStyle(now ? ChatFormatting.GOLD : ChatFormatting.GRAY)
				.append(stack.getHoverName().copy())
				.append(Component.literal(now ? ". It can't be dropped, sold, salvaged or auctioned until you press " + keyName() + " on it again." : ".")
						.withStyle(ChatFormatting.GRAY)));
	}

	/** The key as it's bound now, not always L. */
	private static String keyName() {
		return Keybinds.itemLock.getTranslatedKeyMessage().getString();
	}

	/** Says once in a while that a locked item was protected. */
	static void warn(ItemStack stack, String what) {
		if (System.currentTimeMillis() - lastWarned < 1500) return;
		lastWarned = System.currentTimeMillis();
		Notify.chat(stack.getHoverName().copy().append(Component.literal(" is locked, so it can't be " + what + ". Press " + keyName() + " on it to unlock.")
				.withStyle(ChatFormatting.GRAY)));
	}

	/** A menu where clicking your own item sells, salvages, auctions or trades it away. Public for the self-test. */
	public static boolean dangerousTitle(String title) {
		String t = title.toLowerCase(Locale.ROOT);
		return t.contains("salvage") || t.contains("auction") || t.contains("sell") || t.contains("bazaar")
				|| t.contains("shop") || t.contains("trade") || t.contains("museum");
	}

	/** Dangerous by title, or an NPC shop (they have a "Sell Item" slot, or say how to sell). */
	private static boolean dangerous(AbstractContainerScreen<?> screen) {
		if (dangerousTitle(Text.strip(screen.getTitle()))) return true;
		for (Slot slot : screen.getMenu().slots) {
			if (slot.container instanceof Inventory || !slot.hasItem()) continue;
			ItemStack s = slot.getItem();
			if (SkyblockItems.name(s).equals("Sell Item")) return true;
			for (String line : SkyblockItems.lore(s)) if (line.contains("Click items in your inventory to sell")) return true;
		}
		return false;
	}

	/**
	 * Whether a click should be stopped: moving a locked item out of your inventory into a sell / salvage /
	 * auction / shop menu, or dropping one. Called from ContainerDropMixin.
	 */
	public static boolean blocksClick(AbstractContainerScreen<?> screen, Slot slot, int slotId, boolean throwing) {
		if (!SkyToolsConfig.get().items.itemLock || !SkyblockState.inSkyblock()) return false;
		ItemStack carried = screen.getMenu().getCarried();
		if (throwing && slot != null && isLocked(slot.getItem())) {
			warn(slot.getItem(), "dropped");
			return true;
		}
		if (slotId == -999 && isLocked(carried)) { // clicking outside the window drops what you hold
			warn(carried, "dropped");
			return true;
		}
		if (!dangerous(screen)) return false;
		if (slot != null && slot.container instanceof Inventory && isLocked(slot.getItem())) {
			warn(slot.getItem(), "sold, salvaged or auctioned");
			return true;
		}
		if (slot != null && !(slot.container instanceof Inventory) && isLocked(carried)) {
			warn(carried, "sold, salvaged or auctioned");
			return true;
		}
		return false;
	}

	/** The slots with a locked item, looked up once a tick. */
	private static final List<Slot> lockedSlots = new java.util.ArrayList<>();
	private static AbstractContainerScreen<?> lockedIn;
	private static int lockedAt = -1;

	/** A small padlock in the top-left corner of every locked item. */
	private static void drawLocks(AbstractContainerScreen<?> screen, GuiGraphicsExtractor g) {
		if (!SkyToolsConfig.get().items.itemLock || SkyToolsConfig.get().items.lockedItems.isEmpty()) return;
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		if (lockedAt != com.sbrat.util.ClientTicks.now() || lockedIn != screen) {
			lockedAt = com.sbrat.util.ClientTicks.now();
			lockedIn = screen;
			lockedSlots.clear();
			for (Slot slot : screen.getMenu().slots) if (slot.hasItem() && isLocked(slot.getItem())) lockedSlots.add(slot);
		}
		for (Slot slot : lockedSlots) {
			if (!slot.hasItem()) continue;
			int x = acc.sbrat$left() + slot.x, y = acc.sbrat$top() + slot.y;
			padlock(g, x, y);
		}
	}

	/** A 5×6 padlock drawn with fills (shackle on top, gold body). */
	static void padlock(GuiGraphicsExtractor g, int x, int y) {
		int dark = 0xFF2A2A2A, gold = 0xFFFFC857;
		g.fill(x, y + 2, x + 7, y + 8, dark);
		g.fill(x + 1, y + 3, x + 6, y + 7, gold);
		g.fill(x + 1, y, x + 6, y + 1, dark);
		g.fill(x + 1, y, x + 2, y + 3, dark);
		g.fill(x + 5, y, x + 6, y + 3, dark);
		g.fill(x + 3, y + 4, x + 4, y + 6, dark);
	}
}
