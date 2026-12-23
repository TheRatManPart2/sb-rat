package com.sbrat.debugger;

import com.sbrat.util.SkyblockItems;
import com.sbrat.util.Text;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.Locale;

/** Short text for game objects, the same everywhere in a report. */
final class Values {
	private Values() {}

	static String pos(BlockPos p) {
		return p.getX() + " " + p.getY() + " " + p.getZ();
	}

	static String vec(Vec3 v) {
		return String.format(Locale.ROOT, "%.2f %.2f %.2f", v.x, v.y, v.z);
	}

	static String block(Minecraft mc, BlockPos pos) {
		return mc.level == null ? "?" : BuiltInRegistries.BLOCK.getKey(mc.level.getBlockState(pos).getBlock()).getPath();
	}

	static String item(ItemStack stack) {
		if (stack.isEmpty()) return "nothing";
		String id = SkyblockItems.skyblockId(stack);
		return (stack.getCount() > 1 ? stack.getCount() + "x " : "") + SkyblockItems.name(stack)
				+ " (" + BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath() + (id.isEmpty() ? "" : ", " + id) + ")";
	}

	/** Other players are only ever "a player". */
	static String entity(Entity e) {
		String type = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath();
		if (e instanceof Player) return type;
		return e.getCustomName() == null ? type : type + " \"" + Text.strip(e.getCustomName()) + "\"";
	}

	/** What an entity wears and holds, and the data the server set on it (number = value). */
	static String details(Entity e) {
		StringBuilder sb = new StringBuilder();
		if (e instanceof LivingEntity living) {
			for (EquipmentSlot slot : EquipmentSlot.values()) {
				ItemStack stack = living.getItemBySlot(slot);
				if (!stack.isEmpty()) sb.append(", ").append(slot.getName()).append(": ").append(item(stack));
			}
		}
		var data = e.getEntityData().getNonDefaultValues();
		if (data != null) {
			for (var d : data) {
				String text = known(d.value());
				if (text == null) text = String.valueOf(d.value());
				sb.append(", ").append(d.id()).append(" = ").append(text.length() > 120 ? text.substring(0, 120) + "..." : text);
			}
		}
		return sb.toString();
	}

	/** For {@link StateReader}: game objects it should show, or null. */
	static String known(Object o) {
		if (o instanceof Vec3 v) return "(" + vec(v) + ")";
		if (o instanceof BlockPos p) return "(" + pos(p) + ")";
		if (o instanceof Component c) return "\"" + Text.strip(c) + "\"";
		if (o instanceof ItemStack s) return item(s);
		if (o instanceof Entity e) return entity(e) + " at (" + vec(e.position()) + ")";
		return null;
	}
}
