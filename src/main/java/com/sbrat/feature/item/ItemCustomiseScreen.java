package com.sbrat.feature.item;

import com.sbrat.compat.Keys;
import com.sbrat.config.SkyToolsConfig;
import com.sbrat.core.Icon;
import com.sbrat.core.Keybinds;
import com.sbrat.core.SearchClear;
import com.sbrat.core.Theme;
import com.sbrat.core.Ui;
import com.sbrat.data.ExtraItems;
import com.sbrat.data.ItemRepo;
import com.sbrat.util.SkyblockItems;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Tools › Customise items, or K over an item: pick an item on the left, then give it a name, another item's look, a dye,
 * an armor trim or a glint on the right. You see it on yourself straight away; it's saved when you close the screen.
 */
public final class ItemCustomiseScreen extends Screen {
	private static final int PAD = 10, SLOT = 18, LEFT = 9 * SLOT, H = 232;
	/** Height of the preview, a text field, a color swatch and the color picker's square. */
	private static final int PREVIEW = 82, FIELD = 18, SWATCH = 14, PICKER = 80;
	/** The picker's square is made of this many colors each way. */
	private static final int CELLS = 20;
	private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
	private static final String[] TABS = {"Name", "Look", "Dye", "Trim"};
	private static final String[][] TEXT_STYLES = {{"B", "&l", "Bold"}, {"I", "&o", "Italic"}, {"U", "&n", "Underlined"},
			{"S", "&m", "Crossed out"}, {"R", "&r", "Back to normal"}};
	private static final String[][] DYE_STYLES = {{"Solid", ""}, {"Fade", "fade"}, {"Rainbow", "rainbow"}};

	/** The tab that was open last. */
	private static int tab;

	private record Slot(ItemStack stack, int x, int y) {}

	private record Hit(int[] area, Runnable action) {}

	/** Something an item can look like: {@code key} is what's saved, {@code slot} where it's worn (or null). */
	private record Choice(String key, String name, String category, EquipmentSlot slot) {
		boolean skyblock() { return key.startsWith(ItemCustomiser.SKYBLOCK); }
	}

	private enum Drag { NONE, SQUARE, HUE }

	private final Screen parent;
	/** The item K was pressed on, or null. */
	private final ItemStack asked;
	private final List<Slot> slots = new ArrayList<>();
	private final List<Hit> hits = new ArrayList<>();
	private ItemStack selected = ItemStack.EMPTY;
	private EditBox name, hex;
	private SearchClear.Box search;
	private String query = "";

	private List<Choice> choices = List.of();
	private int choicesFrom = -1;
	private List<Choice> results = List.of();
	private String resultsFor;
	private double scroll;

	/** The dye color being changed: 0 the first one, 1 the one it fades to. And the picker's hue, saturation and brightness. */
	private int dyePart;
	private float[] hsv = {0, 1, 1};
	private Drag drag = Drag.NONE;
	private Component tip;

	public ItemCustomiseScreen(Screen parent) {
		this(parent, null);
	}

	/** Opens on {@code item}. */
	public ItemCustomiseScreen(Screen parent, ItemStack item) {
		super(Minecraft.getInstance(), Ui.font(), Component.literal("Customise items"));
		this.parent = parent;
		this.asked = item;
	}

	// ---------------------------------------------------------------- where things are

	private int w() { return Math.min(width - 16, 440); }
	private int left() { return (width - w()) / 2; }
	private int top() { return Math.max(4, (height - H) / 2); }
	private int bodyY() { return top() + Ui.HEADER + 8; }
	private int divider() { return left() + PAD + LEFT + 8; }
	private int rx() { return divider() + 9; }
	private int rw() { return left() + w() - PAD - rx(); }
	private int tabsY() { return bodyY() + 26; }
	private int pageY() { return tabsY() + 23; }
	private int buttonsY() { return top() + H - PAD - FIELD; }
	private int[] closeRect() { return new int[]{left() + w() - 21, top() + 5, 16, 16}; }

	private int cols() { return Math.max(1, (rw() - 5) / SLOT); }
	private int gridY() { return pageY() + FIELD + 5; }
	private int rows() { return Math.max(1, (buttonsY() - 6 - gridY()) / SLOT); }
	private int maxScroll() { return Math.max(0, (results.size() + cols() - 1) / cols() - rows()); }

	private int[] square() { return new int[]{rx(), pageY(), PICKER, PICKER}; }
	private int[] hueBar() { return new int[]{rx() + PICKER + 4, pageY(), 10, PICKER}; }
	private int dyeX() { return rx() + PICKER + 22; }

	// ---------------------------------------------------------------- the look

	private String uuid() {
		return selected.isEmpty() ? "" : ItemCustomiser.uuid(selected);
	}

	/** This item's look, or null if it has none. */
	private SkyToolsConfig.ItemLook current() {
		return SkyToolsConfig.get().items.looks.get(uuid());
	}

	/** This item's look, made on first edit. */
	private SkyToolsConfig.ItemLook look() {
		return SkyToolsConfig.get().items.looks.computeIfAbsent(uuid(), k -> new SkyToolsConfig.ItemLook());
	}

	private boolean editable() {
		return minecraft.player != null && !uuid().isEmpty();
	}

	private void select(ItemStack stack) {
		selected = stack;
		resultsFor = null;
		scroll = 0;
		dyePart = 0;
		rebuild();
	}

	private void rebuild() {
		clearWidgets();
		init();
	}

	// ---------------------------------------------------------------- setup

	@Override
	protected void init() {
		slots.clear();
		name = hex = null;
		search = null;
		if (ItemRepo.count() == 0) ItemRepo.load();
		if (minecraft.player != null) {
			var inv = minecraft.player.getInventory();
			int x = left() + PAD + 1, y = bodyY() + PREVIEW + 7;
			for (int i = 0; i < ARMOR.length; i++) slots.add(new Slot(minecraft.player.getItemBySlot(ARMOR[i]), x + i * SLOT, y));
			y += SLOT + 4;
			for (int i = 9; i < 36; i++) slots.add(new Slot(inv.getItem(i), x + i % 9 * SLOT, y + (i / 9 - 1) * SLOT));
			y += 3 * SLOT + 4;
			for (int i = 0; i < 9; i++) slots.add(new Slot(inv.getItem(i), x + i * SLOT, y));
			// one that isn't in your inventory (from a chest or a backpack) gets its own slot next to your armor
			if (asked != null && slots.stream().noneMatch(s -> same(s.stack(), asked))) {
				slots.add(new Slot(asked, x + 8 * SLOT, bodyY() + PREVIEW + 7));
			}
			if (selected.isEmpty()) {
				ItemStack start = asked != null ? asked : inv.getItem(inv.getSelectedSlot());
				selected = slots.stream().map(Slot::stack).filter(s -> same(s, start)).findFirst().orElse(start);
			}
		}
		int bx = rx(), bw = rw(), by = buttonsY();
		addRenderableWidget(Ui.button("Done", bx + bw - 50, by, 50, FIELD, Ui.Kind.PRIMARY, b -> onClose()));
		if (!editable()) return;
		addRenderableWidget(Ui.button("Glint: " + glint(), bx, by, 84, FIELD, Ui.Kind.NEUTRAL, b -> {
			SkyToolsConfig.ItemLook l = look();
			l.glint = l.glint.isEmpty() ? "on" : l.glint.equals("on") ? "off" : "";
			b.setMessage(Component.literal("Glint: " + glint()));
		}));
		Button reset = Ui.button("Reset item", bx + 88, by, 66, FIELD, Ui.Kind.DANGER, b -> {
			SkyToolsConfig.get().items.looks.remove(uuid());
			rebuild();
		});
		addRenderableWidget(reset);
		switch (tab) {
			case 0 -> {
				name = field(bx, pageY(), bw, current() == null ? "" : current().name, "New name", 160, v -> look().name = v);
				setInitialFocus(name);
			}
			case 1 -> {
				search = new SearchClear.Box(font, bx, pageY(), bw, FIELD, "Search any item");
				search.setValue(query);
				search.setResponder(v -> {
					query = v;
					scroll = 0;
				});
				addRenderableWidget(search);
				setInitialFocus(search);
			}
			case 2 -> {
				hex = field(dyeX(), pageY() + 21, 62, "", "#RRGGBB", 7, v -> {
					int rgb = LookColor.parse(v);
					if (rgb >= 0 && rgb != dye()) setDye(rgb, false);
				});
				showDye();
			}
			default -> {}
		}
	}

	private static boolean same(ItemStack a, ItemStack b) {
		if (a == b) return true;
		if (a.isEmpty() || b.isEmpty()) return false;
		String id = ItemCustomiser.uuid(a);
		return !id.isEmpty() && id.equals(ItemCustomiser.uuid(b));
	}

	private EditBox field(int x, int y, int w, String value, String hint, int max, java.util.function.Consumer<String> set) {
		EditBox box = new Ui.Field(font, x, y, w, FIELD, Component.literal(hint));
		box.setMaxLength(max);
		box.setValue(value);
		box.setHint(Ui.hint(hint));
		box.setResponder(set);
		return addRenderableWidget(box);
	}

	private String glint() {
		SkyToolsConfig.ItemLook l = current();
		return l == null || l.glint.isEmpty() ? "normal" : l.glint;
	}

	// ---------------------------------------------------------------- looks

	/** Every item there is: the game's and SkyBlock's. Made again once SkyBlock's list has loaded. */
	private List<Choice> choices() {
		if (choicesFrom == ItemRepo.count()) return choices;
		choicesFrom = ItemRepo.count();
		List<Choice> out = new ArrayList<>();
		for (var id : BuiltInRegistries.ITEM.keySet()) {
			Item item = BuiltInRegistries.ITEM.getValue(id);
			ItemStack stack = new ItemStack(item);
			if (stack.isEmpty()) continue; // air
			String key = id.getNamespace().equals("minecraft") ? id.getPath() : id.toString();
			out.add(new Choice(key, stack.getHoverName().getString(), "", ItemCustomiser.slot(stack)));
		}
		Set<String> known = new HashSet<>();
		List<ItemRepo.Info> skyblock = new ArrayList<>(ItemRepo.all());
		for (ItemRepo.Info i : skyblock) known.add(i.id());
		if (!skyblock.isEmpty()) for (ItemRepo.Info i : ExtraItems.all()) if (!known.contains(i.id())) skyblock.add(i);
		for (ItemRepo.Info i : skyblock) {
			EquipmentSlot slot = switch (i.category()) {
				case "HELMET" -> EquipmentSlot.HEAD;
				case "CHESTPLATE" -> EquipmentSlot.CHEST;
				case "LEGGINGS" -> EquipmentSlot.LEGS;
				case "BOOTS" -> EquipmentSlot.FEET;
				default -> null;
			};
			out.add(new Choice(ItemCustomiser.SKYBLOCK + i.id(), i.name(), i.category(), slot));
		}
		return choices = out;
	}

	/** What the search finds. With nothing typed: armor for the same slot, or SkyBlock items of the same kind. */
	private void search() {
		String key = query + "|" + ItemRepo.count();
		if (key.equals(resultsFor)) return;
		resultsFor = key;
		String q = query.toLowerCase(Locale.ROOT).trim();
		List<Choice> found = new ArrayList<>();
		if (q.isEmpty()) {
			EquipmentSlot slot = ItemCustomiser.slot(selected);
			ItemRepo.Info info = ItemRepo.get(SkyblockItems.skyblockId(selected));
			String category = info == null ? "" : info.category();
			for (Choice c : choices()) if (slot != null ? c.slot() == slot : !category.isEmpty() && c.category().equals(category)) found.add(c);
			if (found.isEmpty()) found.addAll(choices());
			found.sort(Comparator.comparing(Choice::skyblock).thenComparing(Choice::name));
		} else {
			String id = q.replace(' ', '_');
			for (Choice c : choices()) if (c.name().toLowerCase(Locale.ROOT).contains(q) || c.key().toLowerCase(Locale.ROOT).contains(id)) found.add(c);
			found.sort(Comparator.comparing((Choice c) -> !c.name().toLowerCase(Locale.ROOT).startsWith(q)).thenComparing(Choice::name));
		}
		results = found;
	}

	private int resultAt(double mx, double my) {
		if (tab != 1 || !editable() || !Ui.in(new int[]{rx(), gridY(), cols() * SLOT, rows() * SLOT}, mx, my)) return -1;
		int i = ((int) scroll + (int) (my - gridY()) / SLOT) * cols() + (int) (mx - rx()) / SLOT;
		return i < results.size() ? i : -1;
	}

	// ---------------------------------------------------------------- dyes

	/** The dye color being changed, or -1. */
	private int dye() {
		SkyToolsConfig.ItemLook l = current();
		return l == null ? -1 : dyePart == 1 ? l.dyeTo : l.dye;
	}

	private void setDye(int rgb, boolean write) {
		SkyToolsConfig.ItemLook l = look();
		if (l.dyeStyle.equals("rainbow")) l.dyeStyle = "";
		if (dyePart == 1) l.dyeTo = rgb;
		else l.dye = rgb;
		if (write) {
			if (hex != null) hex.setValue(LookColor.hex(rgb));
		} else {
			hsv = LookColor.hsv(rgb);
		}
	}

	/** Puts the color being changed in the picker and the field. */
	private void showDye() {
		int rgb = dye();
		if (rgb >= 0) hsv = LookColor.hsv(rgb);
		if (hex != null) hex.setValue(rgb < 0 ? "" : LookColor.hex(rgb));
	}

	private void setDyeStyle(String style) {
		SkyToolsConfig.ItemLook l = look();
		l.dyeStyle = style;
		if (style.equals("fade")) {
			if (l.dye < 0) l.dye = 0xFF5555;
			if (l.dyeTo < 0) l.dyeTo = 0x5555FF;
		}
		dyePart = 0;
		showDye();
	}

	private void pick(double mx, double my) {
		int[] r = drag == Drag.HUE ? hueBar() : square();
		float x = (float) Math.max(0, Math.min(1, (mx - r[0]) / (r[2] - 1))), y = (float) Math.max(0, Math.min(1, (my - r[1]) / (r[3] - 1)));
		if (drag == Drag.HUE) {
			hsv[0] = Math.min(y, 0.999f);
			if (dye() < 0) hsv[1] = hsv[2] = 1; // nothing picked yet: start with the full color
		} else {
			hsv[1] = x;
			hsv[2] = 1 - y;
		}
		float[] keep = hsv.clone(); // grey has no hue, so writing the color would lose it
		setDye(LookColor.rgb(hsv[0], hsv[1], hsv[2]), true);
		hsv = keep;
	}

	/** Turns a piece of armor into its leather version, which is what shows dyes. */
	private void leather(EquipmentSlot slot) {
		look().model = switch (slot) {
			case HEAD -> "leather_helmet";
			case CHEST -> "leather_chestplate";
			case LEGS -> "leather_leggings";
			default -> "leather_boots";
		};
	}

	// ---------------------------------------------------------------- trims

	private void setTrim(boolean pattern, String id) {
		SkyToolsConfig.ItemLook l = look();
		boolean off = id.equals(pattern ? l.trimPattern : l.trimMaterial);
		if (off) {
			l.trimPattern = l.trimMaterial = "";
			return;
		}
		if (pattern) l.trimPattern = id;
		else l.trimMaterial = id;
		// a trim needs both, so picking one is enough to see something
		if (l.trimMaterial.isEmpty()) l.trimMaterial = first(false, "minecraft:gold");
		if (l.trimPattern.isEmpty()) l.trimPattern = first(true, "minecraft:sentry");
	}

	private static String first(boolean pattern, String wish) {
		List<String> all = ItemCustomiser.trimOptions(pattern);
		return all.contains(wish) || all.isEmpty() ? wish : all.getFirst();
	}

	/** The item that stands for a trim pattern or material. */
	private static ItemStack trimIcon(boolean pattern, String id) {
		String path = id.substring(id.indexOf(':') + 1);
		for (String item : pattern ? new String[]{path + "_armor_trim_smithing_template"}
				: new String[]{path + "_ingot", path + "_shard", path + "_brick", path, path + "_lazuli"}) {
			ItemStack found = ItemCustomiser.source(item);
			if (!found.isEmpty()) return found;
		}
		return ItemCustomiser.source("paper");
	}

	private static String words(String id) {
		String s = id.substring(id.indexOf(':') + 1).replace('_', ' ');
		return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
	}

	// ---------------------------------------------------------------- input

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (search != null && search.clearClicked(event)) {
			setFocused(search);
			return true;
		}
		if (super.mouseClicked(event, doubleClick)) return true;
		if (event.button() != Keys.MOUSE_BUTTON_LEFT) return false;
		double mx = event.x(), my = event.y();
		if (Ui.in(closeRect(), mx, my)) {
			onClose();
			return true;
		}
		for (Slot s : slots) {
			if (Ui.in(new int[]{s.x() - 1, s.y() - 1, SLOT, SLOT}, mx, my)) {
				select(s.stack());
				return true;
			}
		}
		if (tab == 2 && editable()) {
			drag = Ui.in(square(), mx, my) ? Drag.SQUARE : Ui.in(hueBar(), mx, my) ? Drag.HUE : Drag.NONE;
			if (drag != Drag.NONE) {
				pick(mx, my);
				return true;
			}
		}
		int at = resultAt(mx, my);
		if (at >= 0) {
			String key = results.get(at).key();
			look().model = key.equals(look().model) ? "" : key;
			return true;
		}
		for (Hit hit : List.copyOf(hits)) {
			if (Ui.in(hit.area(), mx, my)) {
				hit.action().run();
				return true;
			}
		}
		return false;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (drag != Drag.NONE) {
			pick(event.x(), event.y());
			return true;
		}
		return super.mouseDragged(event, dx, dy);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		drag = Drag.NONE;
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseScrolled(double mx, double my, double dx, double dy) {
		if (tab == 1 && mx > divider()) {
			scroll = Math.max(0, Math.min(maxScroll(), scroll - Math.signum(dy) * (minecraft.hasShiftDown() ? rows() : 1)));
			return true;
		}
		return super.mouseScrolled(mx, my, dx, dy);
	}

	// ---------------------------------------------------------------- drawing

	@Override
	public void extractRenderState(GuiGraphicsExtractor g, int mx, int my, float delta) {
		hits.clear();
		tip = null;
		int x = left(), y = top(), w = w();
		Theme.window(g, x, y, w, H);
		int end = Ui.header(g, "Customise items", x + PAD, y);
		String note = "Only you see this";
		if (end + 8 + font.width(note) <= closeRect()[0] - 6) Ui.right(g, note, closeRect()[0] - 6, y + 9, Theme.FAINT);
		Ui.button(g, closeRect(), Icon.CLOSE, Ui.Kind.PLAIN, true, Ui.in(closeRect(), mx, my));
		if (minecraft.player == null) {
			Ui.empty(g, "Join SkyBlock first", "Your items show up here.", x + PAD, bodyY(), w - PAD * 2);
			super.extractRenderState(g, mx, my, delta);
			return;
		}
		g.fill(divider(), y + Ui.HEADER, divider() + 1, y + H - 1, Theme.LINE);
		preview(g, x + PAD, bodyY(), mx, my);
		ItemStack hovered = ItemStack.EMPTY;
		for (Slot s : slots) {
			Ui.slot(g, s.x(), s.y());
			Ui.item(g, s.stack(), s.x(), s.y());
			String id = s.stack().isEmpty() ? "" : ItemCustomiser.uuid(s.stack());
			if (!s.stack().isEmpty() && id.isEmpty()) g.fill(s.x(), s.y(), s.x() + 16, s.y() + 16, Theme.withAlpha(Theme.SIDE, 0xA0));
			SkyToolsConfig.ItemLook l = id.isEmpty() ? null : SkyToolsConfig.get().items.looks.get(id);
			if (l != null && !l.isEmpty()) g.fill(s.x() + 12, s.y(), s.x() + 16, s.y() + 4, Theme.ACCENT); // has a look
			if (same(s.stack(), selected) || s.stack() == selected && !selected.isEmpty()) Theme.outline(g, s.x() - 1, s.y() - 1, SLOT, SLOT, Theme.ACCENT);
			if (Ui.in(new int[]{s.x() - 1, s.y() - 1, SLOT, SLOT}, mx, my)) {
				Ui.slotHover(g, s.x(), s.y());
				hovered = s.stack();
			}
		}
		if (selected.isEmpty()) {
			Ui.empty(g, "Pick an item", "Click one on the left." + Keybinds.hint(Keybinds.customiseItem, " You can also press %s over an item in any inventory."), rx(), bodyY(), rw());
		} else if (!editable()) {
			Ui.empty(g, "This item can't be customised", "Only items SkyBlock tracks one by one can: gear, tools, pets and accessories, not stacks or menu items.",
					rx(), bodyY(), rw());
		} else {
			page(g, mx, my);
		}
		super.extractRenderState(g, mx, my, delta);
		if (!hovered.isEmpty()) g.setTooltipForNextFrame(font, hovered, mx, my);
		else if (tip != null) g.setTooltipForNextFrame(font, List.of(tip.getVisualOrderText()), mx, my);
	}

	/** You, wearing it all, and the picked item up close. */
	private void preview(GuiGraphicsExtractor g, int x, int y, int mx, int my) {
		Theme.panel(g, x, y, LEFT, PREVIEW, Theme.SIDE);
		Theme.outline(g, x, y, LEFT, PREVIEW, Theme.LINE);
		InventoryScreen.extractEntityInInventoryFollowsMouse(g, x + 2, y + 2, x + LEFT / 2, y + PREVIEW - 2, 34, 0.0625f, mx, my, minecraft.player);
		if (selected.isEmpty()) return;
		g.pose().pushMatrix();
		g.pose().translate(x + LEFT / 2f + 16, y + (PREVIEW - 48) / 2f);
		g.pose().scale(3, 3);
		g.item(selected, 0, 0);
		g.pose().popMatrix();
	}

	private void page(GuiGraphicsExtractor g, int mx, int my) {
		int x = rx(), y = bodyY(), w = rw();
		g.enableScissor(x, y - 1, x + w, y + 10);
		g.text(font, selected.getHoverName(), x, y, Theme.TEXT, false);
		g.disableScissor();
		SkyToolsConfig.ItemLook l = current();
		String real = SkyblockItems.name(selected);
		Ui.text(g, Ui.fit(l != null && !l.name.isEmpty() ? "Really " + real : l == null || l.isEmpty() ? "Not changed yet" : "Customised", w), x, y + 11, Theme.FAINT);
		int tw = w / TABS.length;
		for (int i = 0; i < TABS.length; i++) {
			int[] r = {x + i * tw, tabsY(), tw - 2, 16};
			int to = i;
			Ui.tab(g, r, TABS[i], tab == i, Ui.in(r, mx, my));
			hits.add(new Hit(r, () -> {
				tab = to;
				rebuild();
			}));
		}
		switch (tab) {
			case 0 -> namePage(g, mx, my);
			case 1 -> lookPage(g, mx, my);
			case 2 -> dyePage(g, mx, my);
			default -> trimPage(g, mx, my);
		}
	}

	private boolean button(GuiGraphicsExtractor g, int[] r, String label, boolean on, int mx, int my, Runnable press) {
		boolean over = Ui.in(r, mx, my);
		Ui.button(g, r, label, Ui.Kind.NEUTRAL, true, over);
		if (on) Theme.outline(g, r[0], r[1], r[2], r[3], Theme.ACCENT);
		hits.add(new Hit(r, press));
		return over;
	}

	private boolean swatch(GuiGraphicsExtractor g, int x, int y, int size, int rgb, boolean on, int mx, int my, Runnable press) {
		int[] r = {x, y, size, size};
		boolean over = Ui.in(r, mx, my);
		g.fill(x + 1, y + 1, x + size - 1, y + size - 1, rgb < 0 ? Theme.TRACK : 0xFF000000 | rgb);
		Theme.outline(g, x, y, size, size, on ? Theme.ACCENT : over ? Theme.TEXT : Theme.EDGE);
		hits.add(new Hit(r, press));
		return over;
	}

	private void type(String code) {
		if (name == null) return;
		name.insertText(code);
		setFocused(name);
	}

	private void namePage(GuiGraphicsExtractor g, int mx, int my) {
		int x = rx(), y = pageY() + FIELD + 6;
		for (int i = 0; i < 16; i++) {
			String code = "&" + "0123456789abcdef".charAt(i);
			if (swatch(g, x + i % 8 * (SWATCH + 2), y + i / 8 * (SWATCH + 2), SWATCH, LookName.COLORS[i], false, mx, my, () -> type(code)))
				tip = Component.literal("Color what you type next (" + code + ")");
		}
		int sx = x + 8 * (SWATCH + 2) + 6;
		for (int i = 0; i < TEXT_STYLES.length; i++) {
			String[] s = TEXT_STYLES[i];
			if (button(g, new int[]{sx + i % 3 * (SWATCH + 4), y + i / 3 * (SWATCH + 2), SWATCH + 2, SWATCH}, s[0], false, mx, my, () -> type(s[1])))
				tip = Component.literal(s[2] + " (" + s[1] + ")");
		}
		y += 2 * (SWATCH + 2) + 6;
		button(g, new int[]{x, y, Math.min(rw(), 110), 16}, "Edit the real name", false, mx, my, () -> {
			name.setValue(LookName.codes(ItemCustomiser.raw(selected::getHoverName)));
			setFocused(name);
		});
		y += 23;
		for (String line : Ui.wrap("Click a color, then type. For any other color, write its code like &#FF8800.", rw(), 3)) {
			Ui.text(g, line, x, y, Theme.FAINT);
			y += 10;
		}
	}

	private void lookPage(GuiGraphicsExtractor g, int mx, int my) {
		search();
		scroll = Math.max(0, Math.min(maxScroll(), scroll));
		int x = rx(), y = gridY(), cols = cols(), rows = rows(), first = (int) scroll * cols, over = resultAt(mx, my);
		String on = current() == null ? "" : current().model;
		for (int i = first; i < Math.min(results.size(), first + rows * cols); i++) {
			int ix = x + 1 + (i - first) % cols * SLOT, iy = y + 1 + (i - first) / cols * SLOT;
			Choice c = results.get(i);
			boolean picked = c.key().equals(on);
			if (picked || i == over) g.fill(ix - 1, iy - 1, ix + 17, iy + 17, picked ? Theme.ROW_HOVER : Theme.ROW);
			if (picked) Theme.outline(g, ix - 1, iy - 1, SLOT, SLOT, Theme.ACCENT);
			g.item(ItemCustomiser.source(c.key()), ix, iy);
			if (i == over) tip = Component.literal(picked ? c.name() + " (click to take it off)" : c.name());
		}
		if (results.isEmpty()) Ui.text(g, "No items match.", x, y + 4, Theme.MUTED);
		Ui.scrollbar(g, x + rw() - Ui.SCROLLBAR, y, rows * SLOT, scroll, maxScroll());
	}

	private void dyePage(GuiGraphicsExtractor g, int mx, int my) {
		SkyToolsConfig.ItemLook l = current();
		String style = l == null ? "" : l.dyeStyle;
		int[] sq = square(), hue = hueBar();
		int cell = PICKER / CELLS;
		for (int i = 0; i < CELLS; i++) for (int j = 0; j < CELLS; j++) {
			int px = sq[0] + i * cell, py = sq[1] + j * cell;
			g.fill(px, py, px + cell, py + cell, 0xFF000000 | LookColor.rgb(hsv[0], i / (CELLS - 1f), 1 - j / (CELLS - 1f)));
		}
		for (int j = 0; j < PICKER; j++) g.fill(hue[0], hue[1] + j, hue[0] + hue[2], hue[1] + j + 1, 0xFF000000 | LookColor.rgb(j / (float) PICKER, 1, 1));
		int cx = sq[0] + Math.round(hsv[1] * (PICKER - 1)), cy = sq[1] + Math.round((1 - hsv[2]) * (PICKER - 1)), hy = hue[1] + Math.round(hsv[0] * (PICKER - 1));
		Theme.outline(g, cx - 3, cy - 3, 7, 7, 0xFF000000);
		Theme.outline(g, cx - 2, cy - 2, 5, 5, 0xFFFFFFFF);
		g.fill(hue[0] - 1, hy - 1, hue[0] + hue[2] + 1, hy + 2, 0xFF000000);
		g.fill(hue[0] - 1, hy, hue[0] + hue[2] + 1, hy + 1, 0xFFFFFFFF);

		int x = dyeX(), w = rx() + rw() - x, y = pageY(), at = x;
		for (String[] s : DYE_STYLES) {
			int bw = font.width(s[0]) + 10;
			button(g, new int[]{at, y, bw, 16}, s[0], style.equals(s[1]), mx, my, () -> setDyeStyle(s[1]));
			at += bw + 3;
		}
		y += 21;
		if (style.equals("fade")) {
			for (int i = 0; i < 2; i++) {
				int part = i;
				if (swatch(g, x + 66 + i * 21, y, FIELD, i == 0 ? l.dye : l.dyeTo, dyePart == i, mx, my, () -> {
					dyePart = part;
					showDye();
				})) tip = Component.literal(i == 0 ? "Fades from this color" : "Fades to this color");
			}
		} else {
			int shown = l == null ? -1 : LookColor.dye(l.dyeStyle, l.dye, l.dyeTo, System.currentTimeMillis());
			g.fill(x + 67, y + 1, x + 83, y + FIELD - 1, shown < 0 ? Theme.TRACK : 0xFF000000 | shown);
			Theme.outline(g, x + 66, y, FIELD, FIELD, Theme.EDGE);
		}
		y += FIELD + 5;
		int per = Math.max(1, Math.min(8, w / (SWATCH + 1)));
		for (int i = 0; i < DyeColor.VALUES.size(); i++) {
			DyeColor c = DyeColor.VALUES.get(i);
			int rgb = c.getTextureDiffuseColor() & 0xFFFFFF;
			if (swatch(g, x + i % per * (SWATCH + 1), y + i / per * (SWATCH + 1), SWATCH, rgb, rgb == dye(), mx, my, () -> {
				setDye(rgb, true);
				hsv = LookColor.hsv(rgb);
			})) tip = Component.literal(words(c.getName()));
		}
		y = pageY() + PICKER + 6;
		EquipmentSlot slot = ItemCustomiser.slot(selected);
		if (l != null && l.dyed()) {
			button(g, new int[]{rx(), y, 64, 16}, "No dye", false, mx, my, () -> {
				SkyToolsConfig.ItemLook now = look();
				now.dye = now.dyeTo = -1;
				now.dyeStyle = "";
				dyePart = 0;
				showDye();
			});
		}
		if (ItemCustomiser.takesDye(selected, l)) return;
		int nx = l != null && l.dyed() ? rx() + 70 : rx();
		if (slot != null) {
			if (button(g, new int[]{nx, y, 94, 16}, "Make it leather", false, mx, my, () -> leather(slot)))
				tip = Component.literal("Wear it as leather armor, in the color you pick");
			Ui.left(g, Ui.fit("Only leather shows dyes.", Math.max(0, rx() + rw() - nx - 100)), nx + 100, y, 16, Theme.MUTED);
		} else {
			Ui.left(g, Ui.fit("Dyes only show on leather armor.", rx() + rw() - nx), nx, y, 16, Theme.MUTED);
		}
	}

	private void trimPage(GuiGraphicsExtractor g, int mx, int my) {
		SkyToolsConfig.ItemLook l = current();
		int x = rx(), y = pageY();
		if (ItemCustomiser.slot(selected) == null) {
			Ui.empty(g, "Trims are for armor", "Pick a helmet, chestplate, leggings or boots.", x, y, rw());
			return;
		}
		if (l != null && !l.trimPattern.isEmpty()) {
			button(g, new int[]{x + rw() - 50, y - 3, 50, 14}, "No trim", false, mx, my, () -> look().trimPattern = look().trimMaterial = "");
		}
		y = trims(g, "Pattern", true, l == null ? "" : l.trimPattern, x, y, mx, my);
		y = trims(g, "Material", false, l == null ? "" : l.trimMaterial, x, y + 5, mx, my);
		ItemStack source = l == null ? ItemStack.EMPTY : ItemCustomiser.source(l.model);
		Item shown = (source.isEmpty() ? selected : source).getItem();
		if (ItemCustomiser.slot(selected) == EquipmentSlot.HEAD && BuiltInRegistries.ITEM.getKey(shown).getPath().endsWith("_head"))
			Ui.text(g, Ui.fit("Heads don't show trims. Pick a helmet in Look.", rw()), x, y + 4, Theme.MUTED);
	}

	private int trims(GuiGraphicsExtractor g, String title, boolean pattern, String on, int x, int y, int mx, int my) {
		Ui.text(g, on.isEmpty() ? title : title + ": " + words(on), x, y, Theme.MUTED);
		y += 13;
		List<String> all = ItemCustomiser.trimOptions(pattern);
		int cols = Math.max(1, rw() / SLOT);
		for (int i = 0; i < all.size(); i++) {
			String id = all.get(i);
			int ix = x + 1 + i % cols * SLOT, iy = y + i / cols * SLOT;
			int[] r = {ix - 1, iy - 1, SLOT, SLOT};
			boolean over = Ui.in(r, mx, my), picked = id.equals(on);
			if (over || picked) g.fill(ix - 1, iy - 1, ix + 17, iy + 17, picked ? Theme.ROW_HOVER : Theme.ROW);
			if (picked) Theme.outline(g, ix - 1, iy - 1, SLOT, SLOT, Theme.ACCENT);
			g.item(trimIcon(pattern, id), ix, iy);
			if (over) tip = Component.literal(words(id));
			hits.add(new Hit(r, () -> setTrim(pattern, id)));
		}
		return y + (all.size() + cols - 1) / cols * SLOT;
	}

	@Override
	public void onClose() {
		SkyToolsConfig.get().items.looks.values().removeIf(SkyToolsConfig.ItemLook::isEmpty);
		SkyToolsConfig.save();
		minecraft.setScreenAndShow(parent);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
