package com.sbrat.config.ui;

import com.sbrat.config.SkyToolsConfig;
import net.minecraft.client.gui.screens.Screen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.ObjIntConsumer;
import java.util.function.ToIntFunction;

/** One row in the settings screen. Values are read from / written to the live config every time. */
public abstract class Setting {
	static final SkyToolsConfig DEFAULTS = SkyToolsConfig.defaults();

	public final String name;
	public final String description;
	/** Faded (but still usable) while this master toggle is off. */
	Toggle master;
	String category = "";
	String section = "";

	Setting(String name, String description) {
		this.name = name;
		this.description = description;
	}

	/** The description as shown right now (some settings add a word about their current value). */
	public String shownDescription() { return description; }

	/** True if the value differs from the default (shown with a dot; right-click resets). */
	public boolean modified() { return false; }

	public void reset() {}

	public boolean faded() {
		return master != null && !master.get();
	}

	public static final class Toggle extends Setting {
		private final Function<SkyToolsConfig, Boolean> getter;
		private final BiConsumer<SkyToolsConfig, Boolean> setter;
		private final boolean def;

		Toggle(String name, String description, Function<SkyToolsConfig, Boolean> getter, BiConsumer<SkyToolsConfig, Boolean> setter) {
			super(name, description);
			this.getter = getter;
			this.setter = setter;
			this.def = getter.apply(DEFAULTS);
		}

		public boolean get() { return getter.apply(SkyToolsConfig.get()); }
		public void set(boolean v) { setter.accept(SkyToolsConfig.get(), v); }
		public void flip() { set(!get()); }
		@Override public boolean modified() { return get() != def; }
		@Override public void reset() { set(def); }
	}

	/** One of a few named options: click for the next one, right-click to reset. */
	public static final class Choice extends Setting {
		public final java.util.List<String> options;
		private final Function<SkyToolsConfig, String> getter;
		private final BiConsumer<SkyToolsConfig, String> setter;
		private final String def;
		/** An optional few words about each option, shown under the row (e.g. what a theme looks like). */
		private Function<String, String> notes;

		Choice(String name, String description, java.util.List<String> options, Function<SkyToolsConfig, String> getter, BiConsumer<SkyToolsConfig, String> setter) {
			super(name, description);
			this.options = options;
			this.getter = getter;
			this.setter = setter;
			this.def = getter.apply(DEFAULTS);
		}

		public String get() { return getter.apply(SkyToolsConfig.get()); }
		public void set(String v) { setter.accept(SkyToolsConfig.get(), v); }

		public void next() {
			int i = options.indexOf(get());
			set(options.get((i + 1) % options.size()));
		}

		/** The option before the current one (Shift+click). */
		public void previous() {
			int i = Math.max(0, options.indexOf(get()));
			set(options.get((i - 1 + options.size()) % options.size()));
		}

		/** Adds a short note about each option to the description. */
		Choice withNotes(Function<String, String> notes) {
			this.notes = notes;
			return this;
		}

		@Override public String shownDescription() {
			if (notes == null) return description;
			String n = notes.apply(get());
			return n == null || n.isEmpty() ? description : get() + ": " + n + ". " + description;
		}

		@Override public boolean modified() { return !get().equals(def); }
		@Override public void reset() { set(def); }
	}

	/** A color: click to step through the palette, right-click to reset. */
	public static final class Color extends Setting {
		public static final int[] PALETTE = {0xFF5555, 0xFF3355, 0xFFAA00, 0xFFFF55, 0x55FF55, 0x00AA00, 0x55FFFF, 0x00AAAA,
				0x5555FF, 0xB04DFF, 0xFF55FF, 0xFF77E0, 0xFFFFFF, 0xAAAAAA, 0x555555, 0x111111};
		private final java.util.function.ToIntFunction<SkyToolsConfig> getter;
		private final java.util.function.ObjIntConsumer<SkyToolsConfig> setter;
		private final int def;

		Color(String name, String description, java.util.function.ToIntFunction<SkyToolsConfig> getter, java.util.function.ObjIntConsumer<SkyToolsConfig> setter) {
			super(name, description);
			this.getter = getter;
			this.setter = setter;
			this.def = getter.applyAsInt(DEFAULTS);
		}

		public int get() { return getter.applyAsInt(SkyToolsConfig.get()) & 0xFFFFFF; }
		public void set(int v) { setter.accept(SkyToolsConfig.get(), v & 0xFFFFFF); }

		/** The next palette color after the current one. */
		public void next() {
			int now = get();
			int i = 0;
			while (i < PALETTE.length && PALETTE[i] != now) i++;
			set(PALETTE[(i + 1) % PALETTE.length]);
		}

		@Override public boolean modified() { return get() != (def & 0xFFFFFF); }
		@Override public void reset() { set(def); }
	}

	public static final class Slider extends Setting {
		public final int min, max, step;
		private final ToIntFunction<SkyToolsConfig> getter;
		private final ObjIntConsumer<SkyToolsConfig> setter;
		private final IntFunction<String> format;
		private final int def;

		Slider(String name, String description, int min, int max, int step, IntFunction<String> format,
			   ToIntFunction<SkyToolsConfig> getter, ObjIntConsumer<SkyToolsConfig> setter) {
			super(name, description);
			this.min = min;
			this.max = max;
			this.step = Math.max(1, step);
			this.format = format;
			this.getter = getter;
			this.setter = setter;
			this.def = getter.applyAsInt(DEFAULTS);
		}

		public int get() { return getter.applyAsInt(SkyToolsConfig.get()); }

		public void set(int v) {
			int snapped = min + Math.round((v - min) / (float) step) * step;
			setter.accept(SkyToolsConfig.get(), Math.max(min, Math.min(max, snapped)));
		}

		public float fraction() {
			return max == min ? 0 : (get() - min) / (float) (max - min);
		}

		public void setFraction(double f) {
			set((int) Math.round(min + Math.max(0, Math.min(1, f)) * (max - min)));
		}

		public String display() { return format.apply(get()); }
		@Override public boolean modified() { return get() != def; }
		@Override public void reset() { set(def); }
	}

	public static final class StringList extends Setting {
		private final Function<SkyToolsConfig, List<String>> getter;
		private final BiConsumer<SkyToolsConfig, List<String>> setter;
		public final String placeholder;
		private final List<String> def;

		StringList(String name, String description, Function<SkyToolsConfig, List<String>> getter,
				   BiConsumer<SkyToolsConfig, List<String>> setter, String placeholder) {
			super(name, description);
			this.getter = getter;
			this.setter = setter;
			this.placeholder = placeholder;
			this.def = List.copyOf(getter.apply(DEFAULTS));
		}

		public List<String> get() {
			List<String> v = getter.apply(SkyToolsConfig.get());
			return v == null ? List.of() : v;
		}

		public void set(List<String> v) { setter.accept(SkyToolsConfig.get(), new ArrayList<>(v)); }
		@Override public boolean modified() { return !get().equals(def); }
		@Override public void reset() { set(def); }
	}

	public static final class Action extends Setting {
		public final String button;
		private final Consumer<Screen> run;

		Action(String name, String description, String button, Consumer<Screen> run) {
			super(name, description);
			this.button = button;
			this.run = run;
		}

		public void run(Screen from) { run.accept(from); }
	}

	/** A line of explanatory text (no control). */
	public static final class Info extends Setting {
		Info(String text) {
			super(text, "");
		}
	}

	public record Section(String title, String description, List<Setting> settings) {}

	/** {@code icon} is the Minecraft item shown on the category's tile. */
	public record Category(String name, com.sbrat.core.Icon icon, String blurb, List<Section> sections) {}
}
