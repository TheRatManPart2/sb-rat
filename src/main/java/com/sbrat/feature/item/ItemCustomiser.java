package com.sbrat.feature.item;

import com.google.common.collect.MapMaker;
import com.sbrat.config.SkyToolsConfig;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import net.minecraft.world.item.equipment.trim.TrimMaterial;
import net.minecraft.world.item.equipment.trim.TrimPattern;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Item customisation: give any of your SkyBlock items (anything with a uuid) its own name, look (drawn as another
 * item), armor dye, armor trim or enchant glint. Only you see it; the item itself never changes. Edited in
 * Tools › Customise items.
 */
public final class ItemCustomiser {
	private static volatile boolean active;
	/** Per thread, so a name read on another thread can never leave customisation switched off. */
	private static final ThreadLocal<int[]> BYPASS = ThreadLocal.withInitial(() -> new int[1]);
	/** uuid per item data, by identity (item data never changes in place). */
	private static final Map<CustomData, String> UUIDS = new MapMaker().weakKeys().makeMap();
	private static final Map<String, Optional<ArmorTrim>> TRIMS = new ConcurrentHashMap<>();
	private static final Map<String, Component> NAMES = new ConcurrentHashMap<>();
	private static RegistryAccess lastRegistries;

	private ItemCustomiser() {}

	public static void tick(Minecraft mc) {
		var c = SkyToolsConfig.get().items;
		active = c.customise && !c.looks.isEmpty() && SkyblockState.inSkyblock();
		RegistryAccess r = mc.level == null ? null : mc.level.registryAccess();
		if (r != lastRegistries) {
			lastRegistries = r;
			TRIMS.clear();
		}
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
				&& type != DataComponents.TRIM && type != DataComponents.ENCHANTMENT_GLINT_OVERRIDE) return original;
		if (BYPASS.get()[0] > 0) return original;
		if (!(holder instanceof ItemStack stack)) return original;
		String uuid = uuid(stack);
		if (uuid.isEmpty()) return original;
		SkyToolsConfig.ItemLook look = SkyToolsConfig.get().items.looks.get(uuid);
		return look == null ? original : resolve(type, look, original);
	}

	/** What a customised item answers for one component. Public for the self-test. */
	public static Object resolve(DataComponentType<?> type, SkyToolsConfig.ItemLook look, Object original) {
		if (type == DataComponents.CUSTOM_NAME) return look.name.isEmpty() ? original : name(look.name);
		if (type == DataComponents.ITEM_MODEL) {
			Identifier model = model(look.model);
			return model == null ? original : model;
		}
		if (type == DataComponents.DYED_COLOR) return look.dye < 0 ? original : new DyedItemColor(look.dye & 0xFFFFFF);
		if (type == DataComponents.TRIM) {
			if (look.trimPattern.isEmpty() || look.trimMaterial.isEmpty()) return original;
			return trim(look.trimPattern, look.trimMaterial).map(t -> (Object) t).orElse(original);
		}
		return look.glint.isEmpty() ? original : (Object) look.glint.equals("on");
	}

	/** "&6Golden &lBlade" -> the name with colors and styles, not italic. */
	static Component name(String text) {
		return NAMES.computeIfAbsent(text, t -> {
			net.minecraft.network.chat.MutableComponent out = Component.empty();
			net.minecraft.network.chat.Style plain = net.minecraft.network.chat.Style.EMPTY.withItalic(false), style = plain;
			StringBuilder part = new StringBuilder();
			for (int i = 0; i < t.length(); i++) {
				char ch = t.charAt(i);
				net.minecraft.ChatFormatting f = (ch == '&' || ch == '§') && i + 1 < t.length()
						? net.minecraft.ChatFormatting.getByCode(Character.toLowerCase(t.charAt(i + 1))) : null;
				if (f == null) {
					part.append(ch);
					continue;
				}
				if (!part.isEmpty()) out.append(Component.literal(part.toString()).withStyle(style));
				part.setLength(0);
				char code = Character.toLowerCase(t.charAt(i + 1));
				boolean color = code >= '0' && code <= '9' || code >= 'a' && code <= 'f';
				style = f == net.minecraft.ChatFormatting.RESET ? plain : color ? plain.withColor(f) : style.applyFormat(f);
				i++;
			}
			if (!part.isEmpty()) out.append(Component.literal(part.toString()).withStyle(style));
			return out.withStyle(s -> s.withItalic(false));
		});
	}

	/** The model of the item with this id ("diamond_sword"), or null if there's no such item. */
	static Identifier model(String itemId) {
		if (itemId.isEmpty()) return null;
		Identifier id = Identifier.tryParse(itemId.contains(":") ? itemId : "minecraft:" + itemId);
		if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return null;
		return BuiltInRegistries.ITEM.getValue(id).components().get(DataComponents.ITEM_MODEL);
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

	/** "#55ffaa" / "55FFAA" -> 0x55FFAA, or -1. Public for the self-test. */
	public static int parseColor(String text) {
		String t = text.trim();
		if (t.startsWith("#")) t = t.substring(1);
		if (!t.matches("[0-9a-fA-F]{6}")) return -1;
		return Integer.parseInt(t, 16);
	}
}
