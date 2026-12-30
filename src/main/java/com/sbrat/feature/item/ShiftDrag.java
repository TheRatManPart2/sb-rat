package com.sbrat.feature.item;

import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.ScreenOverlays;
import com.sbrat.mixin.ContainerScreenAccessor;
import com.sbrat.util.Text;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Shift-drag: hold Shift, press the left mouse button on an item and keep holding it; every item the mouse passes
 * over is shift-clicked too, so it jumps between your inventory and the open chest, backpack or ender chest page.
 * One click per slot you pass over, sent at most one per tick. Only in storage (and your own inventory), so it
 * never presses menu buttons: not SkyBlock's, and not the item-button menus of lobbies, minigame shops or other
 * servers, which are chest screens too. In singleplayer every container counts. Locked items are skipped.
 */
public final class ShiftDrag {
	/** Storage screens (Hypixel's and vanilla's) where moving items is all a click does. */
	private static final Pattern STORAGE = Pattern.compile(
			"^(Ender Chest \\(\\d+/\\d+\\)|.*Backpack.*\\(Slot #\\d+\\)|Chest|Large Chest|Personal Vault|Trap(ped)? Chest|Large Trapped Chest"
					+ "|Ender Chest|Barrel|Shulker Box)$");
	/** How far apart (in GUI pixels) points on the mouse's path are checked, so a fast drag doesn't skip slots. */
	private static final int STEP = 4;

	private ShiftDrag() {}

	public static void init() {
		ScreenEvents.AFTER_INIT.register((mc, screen, w, h) -> {
			if (!(screen instanceof AbstractContainerScreen<?> container) || screen instanceof CreativeModeInventoryScreen) return;
			State st = new State();
			ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
				st.reset();
				if (event.button() != Keys.MOUSE_BUTTON_LEFT || !active(container) || !Minecraft.getInstance().hasShiftDown()) return true;
				if (!container.getMenu().getCarried().isEmpty()) return true;
				st.dragging = true;
				st.lastX = event.x();
				st.lastY = event.y();
				Slot start = slotAt(container, event.x(), event.y());
				if (start != null) st.visited.add(start.index); // Minecraft shift-clicks this one itself
				return true;
			});
			ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> {
				if (event.button() == Keys.MOUSE_BUTTON_LEFT) st.reset();
				return true;
			});
			// Sampled every frame so quick drags still catch every slot; the clicks go out in the tick below.
			ScreenOverlays.add(screen, (s, g, mx, my, delta) -> sample(container, st, mx, my));
			ScreenEvents.afterTick(screen).register(s -> send(container, st));
		});
	}

	private static final class State {
		boolean dragging;
		double lastX, lastY;
		final Set<Integer> visited = new HashSet<>();
		final ArrayDeque<Integer> queue = new ArrayDeque<>();

		void reset() {
			dragging = false;
			visited.clear();
			queue.clear();
		}
	}

	private static boolean active(AbstractContainerScreen<?> screen) {
		if (!SkyToolsConfig.get().items.shiftDrag) return false;
		if (screen instanceof InventoryScreen || Minecraft.getInstance().hasSingleplayerServer()) return true;
		// On a server any chest-like screen can be a menu (Bed Wars shop, lobby selectors), so only storage by its title.
		return isStorageTitle(Text.strip(screen.getTitle()).trim());
	}

	/** Whether a SkyBlock screen title is plain storage (chest, backpack, ender chest page). Public for the self-test. */
	public static boolean isStorageTitle(String title) {
		return STORAGE.matcher(title).matches();
	}

	private static void sample(AbstractContainerScreen<?> screen, State st, double mx, double my) {
		if (!st.dragging) return;
		if (!Minecraft.getInstance().hasShiftDown() || !active(screen)) {
			st.reset();
			return;
		}
		double dx = mx - st.lastX, dy = my - st.lastY;
		int steps = Math.max(1, (int) Math.ceil(Math.max(Math.abs(dx), Math.abs(dy)) / STEP));
		for (int i = 1; i <= steps; i++) {
			Slot slot = slotAt(screen, st.lastX + dx * i / steps, st.lastY + dy * i / steps);
			if (slot != null && slot.hasItem() && st.visited.add(slot.index)) st.queue.add(slot.index);
		}
		st.lastX = mx;
		st.lastY = my;
	}

	private static void send(AbstractContainerScreen<?> screen, State st) {
		Minecraft mc = Minecraft.getInstance();
		if (st.queue.isEmpty() || mc.player == null || mc.gameMode == null || mc.gui.screen() != screen) return;
		AbstractContainerMenu menu = screen.getMenu();
		if (!menu.getCarried().isEmpty()) {
			st.reset();
			return;
		}
		while (!st.queue.isEmpty()) {
			int index = st.queue.poll();
			if (index >= menu.slots.size()) continue;
			Slot slot = menu.slots.get(index);
			ItemStack stack = slot.getItem();
			if (stack.isEmpty() || !slot.mayPickup(mc.player) 
					|| SkyToolsConfig.get().items.itemLock && ItemLock.isLocked(stack)) continue;
			mc.gameMode.handleContainerInput(menu.containerId, index, 0, ContainerInput.QUICK_MOVE, mc.player);
			return; // one per tick
		}
	}

	/** The slot under a point on the screen, or null. */
	private static Slot slotAt(AbstractContainerScreen<?> screen, double x, double y) {
		ContainerScreenAccessor acc = (ContainerScreenAccessor) screen;
		double lx = x - acc.sbrat$left(), ly = y - acc.sbrat$top();
		for (Slot slot : screen.getMenu().slots) {
			if (!slot.isActive()) continue;
			if (lx >= slot.x - 1 && lx < slot.x + 17 && ly >= slot.y - 1 && ly < slot.y + 17) return slot;
		}
		return null;
	}
}
