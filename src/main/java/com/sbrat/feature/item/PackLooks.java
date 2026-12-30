package com.sbrat.feature.item;

import com.google.common.collect.MapMaker;
import com.sbrat.SkyTools;
import com.sbrat.config.SkyToolsConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

import java.lang.reflect.Method;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Looks and SkyBlock texture packs. Catharsis (bundled) draws a pack's own model for an item by its SkyBlock ID, whatever
 * look you picked. It lets other mods say which item a stack should be drawn as, or that packs should leave it alone,
 * so this does that for items with a look. Without Catharsis it does nothing.
 */
final class PackLooks {
	private PackLooks() {}

	private static final String LEAVE_ALONE = "off";
	private static final Method SET_ID = hook("catharsis$setExtraId", Identifier.class);
	private static final Method SET_DISABLED = hook("catharsis$setDisabled", boolean.class);
	/** What each stack was last told, by identity. */
	private static final Map<ItemStack, String> TOLD = new MapMaker().weakKeys().makeMap();

	private static Method hook(String name, Class<?> argument) {
		try {
			return ItemStack.class.getMethod(name, argument);
		} catch (NoSuchMethodException e) {
			return null;
		}
	}

	static boolean available() {
		return SET_ID != null && SET_DISABLED != null;
	}

	/** Called when a customised item is about to be drawn. */
	static void sync(ItemStack stack, SkyToolsConfig.ItemLook look) {
		if (!available() || !Minecraft.getInstance().isSameThread()) return;
		tell(stack, wanted(look));
	}

	/** Undoes it for stacks whose look was changed or removed. */
	static void refresh(Function<ItemStack, SkyToolsConfig.ItemLook> looks) {
		if (TOLD.isEmpty()) return;
		for (ItemStack stack : TOLD.keySet()) tell(stack, wanted(looks.apply(stack)));
	}

	/** "" for the pack's normal model, {@link #LEAVE_ALONE}, or the ID of the item to draw. */
	static String wanted(SkyToolsConfig.ItemLook look) {
		if (look == null) return "";
		if (look.model.startsWith(ItemCustomiser.SKYBLOCK)) {
			String id = look.model.substring(ItemCustomiser.SKYBLOCK.length()).toLowerCase(Locale.ROOT).replace(':', '.');
			return id.matches("[a-z0-9_.-]+") ? "skyblock:" + id : LEAVE_ALONE;
		}
		return look.model.isEmpty() && !look.dyed() ? "" : LEAVE_ALONE; // a dye wouldn't show on a pack's own texture
	}

	private static void tell(ItemStack stack, String what) {
		if (what.equals(TOLD.getOrDefault(stack, ""))) return;
		if (what.isEmpty()) TOLD.remove(stack);
		else TOLD.put(stack, what);
		try {
			boolean off = what.equals(LEAVE_ALONE);
			SET_DISABLED.invoke(stack, off);
			SET_ID.invoke(stack, off || what.isEmpty() ? null : Identifier.tryParse(what));
		} catch (ReflectiveOperationException e) {
			SkyTools.LOGGER.warn("Could not set an item's texture pack model: {}", e.toString());
		}
	}
}
