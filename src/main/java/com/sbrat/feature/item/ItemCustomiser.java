package com.sbrat.feature.item;

import com.google.common.collect.MapMaker;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.data.ItemRepo;
import com.sbrat.feature.pv.LegacyItems;
import com.sbrat.util.SkyblockState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.DataComponentHolder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.Equippable;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Item customisation: give any of your SkyBlock items (anything with a uuid) its own name, look (another item's, in your
 * inventory, in your hand and when you wear it), armor dye, armor trim or enchant glint. Only you see it; the item itself
 * never changes. Edited in Tools › Customise items.
 */
public final class ItemCustomiser {
	/** Starts a look taken from a SkyBlock item: "skyblock:HYPERION". */
	public static final String SKYBLOCK = "skyblock:";

	private static volatile boolean active;
	/** Per thread, so a name read on another thread can never leave customisation switched off. */
	private static final ThreadLocal<int[]> BYPASS = ThreadLocal.withInitial(() -> new int[1]);
	/** uuid per item data, by identity (item data never changes in place). */
	private static final Map<CustomData, String> UUIDS = new MapMaker().weakKeys().makeMap();
	private static final Map<String, Optional<ArmorTrim>> TRIMS = new ConcurrentHashMap<>();
	private static final Map<String, Component> NAMES = new ConcurrentHashMap<>();
	private static final Map<String, ItemStack> SOURCES = new ConcurrentHashMap<>();
	private static RegistryAccess lastRegistries;

	private ItemCustomiser() {}

	public static void tick(Minecraft mc) {
		var c = SkyToolsConfig.get().items;
		active = c.customise && !c.looks.isEmpty() && SkyblockState.inSkyblock();
		RegistryAccess r = mc.level == null ? null : mc.level.registryAccess();
		if (r != lastRegistries) {
			lastRegistries = r;
			TRIMS.clear();
			SOURCES.clear();
		}
		PackLooks.refresh(ItemCustomiser::lookOf);
	}

	/** Runs {@code read} with customisation off, so SB-Rat's own features see an item's real name. */
	public static <T> T raw(Supplier<T> read) {
		int[] depth = BYPASS.get();
		depth[0]++;
		try {
			return read.get();
		} finally {
			depth[0]--;
		}
	}

	/** The item's SkyBlock uuid, or "". */
	public static String uuid(ItemStack stack) {
		CustomData data = stack.getComponents().get(DataComponents.CUSTOM_DATA);
		if (data == null) return "";
		return UUIDS.computeIfAbsent(data, d -> d.copyTag().getStringOr("uuid", ""));
	}

	/** Called for every component read (see ItemLookMixin), so the quick checks come first. */
	public static Object component(DataComponentHolder holder, DataComponentType<?> type, Object original) {
		if (!active) return original;
		if (type != DataComponents.CUSTOM_NAME && type != DataComponents.ITEM_MODEL && type != DataComponents.DYED_COLOR
				&& type != DataComponents.TRIM && type != DataComponents.ENCHANTMENT_GLINT_OVERRIDE
				&& type != DataComponents.EQUIPPABLE && type != DataComponents.PROFILE) return original;
		if (BYPASS.get()[0] > 0) return original;
		if (!(holder instanceof ItemStack stack)) return original;
		SkyToolsConfig.ItemLook look = lookOf(stack);
		if (look == null) return original;
		if (type == DataComponents.ITEM_MODEL || type == DataComponents.EQUIPPABLE) PackLooks.sync(stack, look);
		return resolve(type, look, original);
	}

	/** What a customised item answers for one component. Public for the self-test. */
	public static Object resolve(DataComponentType<?> type, SkyToolsConfig.ItemLook look, Object original) {
		if (type == DataComponents.CUSTOM_NAME) return look.name.isEmpty() ? original : NAMES.computeIfAbsent(look.name, LookName::component);
		if (type == DataComponents.TRIM) {
			if (look.trimPattern.isEmpty() || look.trimMaterial.isEmpty()) return original;
			return trim(look.trimPattern, look.trimMaterial).map(t -> (Object) t).orElse(original);
		}
		if (type == DataComponents.ENCHANTMENT_GLINT_OVERRIDE) return look.glint.isEmpty() ? original : (Object) look.glint.equals("on");
		if (type == DataComponents.DYED_COLOR) {
			int dye = LookColor.dye(look.dyeStyle, look.dye, look.dyeTo, System.currentTimeMillis());
			if (dye >= 0) return new DyedItemColor(dye);
		}
		ItemStack source = source(look.model);
		if (source.isEmpty()) return original;
		if (type == DataComponents.EQUIPPABLE) return original instanceof Equippable real ? worn(real, source) : original;
		Object like = source.get(type); // the look's model, head texture or leather color
		return like == null ? original : like;
	}

	/**
	 * The item a look is taken from: one of the game's ("diamond_sword") or a SkyBlock one ("skyblock:HYPERION"). Empty if
	 * there's none, or if the SkyBlock item list hasn't loaded yet. Needs a world.
	 */
	static ItemStack source(String model) {
		ItemStack known = SOURCES.get(model);
		if (known != null) return known;
		if (model.isEmpty() || !Minecraft.getInstance().isSameThread()) return ItemStack.EMPTY;
		ItemStack found;
		if (model.startsWith(SKYBLOCK)) {
			String id = model.substring(SKYBLOCK.length());
			if (ItemRepo.count() == 0 || ItemRepo.get(id) == null) return ItemStack.EMPTY; // may still come
			found = LegacyItems.icon(id);
		} else {
			Identifier id = Identifier.tryParse(model.contains(":") ? model : "minecraft:" + model);
			if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return ItemStack.EMPTY;
			found = new ItemStack(BuiltInRegistries.ITEM.getValue(id));
		}
		SOURCES.put(model, found);
		return found;
	}

	private static SkyToolsConfig.ItemLook lookOf(ItemStack stack) {
		if (!active) return null;
		String uuid = uuid(stack);
		return uuid.isEmpty() ? null : SkyToolsConfig.get().items.looks.get(uuid);
	}

	/** The item to draw on someone's head instead of {@code real} (see WornLookMixin). */
	public static Item wornItem(ItemStack stack, Item real) {
		SkyToolsConfig.ItemLook look = lookOf(stack);
		if (look == null) return real;
		ItemStack source = source(look.model);
		return source.isEmpty() ? real : source.getItem();
	}

	/**
	 * How a customised piece of armor looks when worn. Only its texture changes: where and how it can be put on stays the
	 * same, because the game also reads that when you click. On your head you can wear any item; other slots need armor
	 * for that slot.
	 */
	private static Equippable worn(Equippable real, ItemStack source) {
		Equippable like = source.get(DataComponents.EQUIPPABLE);
		boolean fits = like != null && like.slot() == real.slot();
		if (!fits && real.slot() != EquipmentSlot.HEAD) return real;
		return new Equippable(real.slot(), real.equipSound(), fits ? like.assetId() : Optional.empty(), real.cameraOverlay(),
				real.allowedEntities(), real.dispensable(), real.swappable(), real.damageOnHurt(), real.equipOnInteract(),
				real.canBeSheared(), real.shearingSound());
	}

	/** The slot an item is worn in, or null. */
	static EquipmentSlot slot(ItemStack stack) {
		Equippable e = raw(() -> stack.get(DataComponents.EQUIPPABLE));
		return e == null || !e.slot().isArmor() ? null : e.slot();
	}

	/** True if a dye shows on this item with its current look. */
	static boolean takesDye(ItemStack stack, SkyToolsConfig.ItemLook look) {
		ItemStack source = look == null ? ItemStack.EMPTY : source(look.model);
		return BuiltInRegistries.ITEM.getKey((source.isEmpty() ? stack : source).getItem()).getPath().startsWith("leather_");
	}

	/** True if the bundled Catharsis can be told about looks. Public for the self-test. */
	public static boolean packsListen() {
		return PackLooks.available();
	}

	private static Optional<ArmorTrim> trim(String pattern, String material) {
		return TRIMS.computeIfAbsent(pattern + "|" + material, k -> {
			RegistryAccess r = lastRegistries;
			if (r == null) return Optional.empty();
			Optional<? extends Holder<TrimPattern>> p = r.lookupOrThrow(Registries.TRIM_PATTERN).get(Identifier.parse(pattern));
			Optional<? extends Holder<TrimMaterial>> m = r.lookupOrThrow(Registries.TRIM_MATERIAL).get(Identifier.parse(material));
			return p.isPresent() && m.isPresent() ? Optional.of(new ArmorTrim(m.get(), p.get())) : Optional.empty();
		});
	}

	/** Trim patterns or materials this server knows ("minecraft:sentry"…). */
	static List<String> trimOptions(boolean patterns) {
		RegistryAccess r = lastRegistries;
		if (r == null) return List.of();
		var registry = patterns ? r.lookupOrThrow(Registries.TRIM_PATTERN) : r.lookupOrThrow(Registries.TRIM_MATERIAL);
		return registry.listElementIds().map(k -> k.identifier().toString()).sorted().toList();
	}
}
