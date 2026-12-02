package com.example.playerglow;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.DoubleSupplier;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;
import net.minecraft.class_2561;
import net.minecraft.class_310;
import net.minecraft.class_332;
import net.minecraft.class_437;
import net.minecraft.class_4587;

import static com.example.playerglow.UiDraw.alpha;
import static com.example.playerglow.UiDraw.lerp;

/**
 * Menu: dark window, text tabs on top, two-column list of rows (label, "..." settings, switch),
 * floating dock under the window. Everything is drawn in a 400 x 250 design space.
 */
public class PlayerGlowScreen extends class_437 {
	// ---- design space ----
	private static final int W = 400, H = 250, WRAD = 5;
	private static final float PAD = 12f, GAP = 8f, COLW = (W - 2 * PAD - GAP) / 2f;
	private static final float ROWH = 26f, PITCH = 30f, TOP = 44f, VIEW_TOP = 38f;
	// dock (floating pill that overlaps the bottom edge of the window)
	private static final float DW = 68f, DH = 28f, DX = (W - DW) / 2f, DY = H - 12.5f;

	// ---- palette ----
	private static final int BG = 0xFF0D0D17;
	private static final int CARD = 0xFF141421;
	private static final int LINE = 0x14FFFFFF;
	private static final int ACC = 0xFF5B47E8;
	private static final int ACC2 = 0xFF7A5CF6;
	private static final int TXT = 0xFFEDEDF5;
	private static final int DIM = 0xFF4E4E60;
	private static final int DIM2 = 0xFF7B7B8E;
	private static final int OFF_TRACK = 0xFF232331;
	private static final int OFF_KNOB = 0xFF5A5A70;
	private static final int GREEN = 0xFF3DDC6B;
	private static final float TXT_SCALE = 0.85f;

	private static final int CAT_COMBAT = 0, CAT_RENDER = 1, CAT_SETTINGS = 2, CAT_UTILS = 3;
	private static final int[] TAB_ORDER = { CAT_COMBAT, CAT_RENDER, CAT_UTILS };
	private static final String[] CAT_NAMES = { "Combat", "Render", "Settings", "Utilities" };
	private static final int VIEW_LIST = -1, VIEW_AIMBOT = 0, VIEW_CRYSTAL = 1, VIEW_ESP = 2, VIEW_HAT = 3, VIEW_ITEM = 4, VIEW_FASTPLACE = 5, VIEW_SPRINT = 6, VIEW_BLOCK = 7, VIEW_VEL = 8, VIEW_TARGET = 9, VIEW_ARROW = 10, VIEW_CYCLONE = 11;
	private Module listening = null;

	// window position offset (kept while the game is running)
	static float offX = 0f, offY = 0f;
	// menu settings (kept while the game is running)
	static float menuScale = 1.0f, pendingScale = 1.0f, menuOpacity = 0.88f;

	private static final class Module {
		final String name, desc;
		final int cat, gearView;
		final BooleanSupplier get;
		final Consumer<Boolean> set;
		float x, y, baseY, w, h;
		float on, hover, dotsHover;
		boolean visible;

		Module(String name, String desc, int cat, int gearView, BooleanSupplier get, Consumer<Boolean> set) {
			this.name = name;
			this.desc = desc;
			this.cat = cat;
			this.gearView = gearView;
			this.get = get;
			this.set = set;
			this.on = get.getAsBoolean() ? 1f : 0f;
		}

		boolean contains(double mx, double my) {
			return visible && mx >= x && mx < x + w && my >= y && my < y + h;
		}

		/** centre of the "..." button */
		float dotsX() { return x + w - 10f - 17f - 12f; }
	}

	private static final class Toggle {
		final String label;
		final BooleanSupplier get;
		final Consumer<Boolean> set;
		float x, y, w, h, on, hover;

		Toggle(String label, BooleanSupplier get, Consumer<Boolean> set) {
			this.label = label;
			this.get = get;
			this.set = set;
			this.on = get.getAsBoolean() ? 1f : 0f;
		}

		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}
	}

	private static final class Slider {
		final String label;
		final double min, max, step;
		final DoubleSupplier get;
		final DoubleConsumer set;
		final String fmt;
		final boolean rainbow;
		float x, y, w, h, hover;

		Slider(String label, double min, double max, double step, DoubleSupplier get, DoubleConsumer set,
				String fmt, boolean rainbow) {
			this.label = label;
			this.min = min;
			this.max = max;
			this.step = step;
			this.get = get;
			this.set = set;
			this.fmt = fmt;
			this.rainbow = rainbow;
		}

		boolean contains(double mx, double my) {
			return mx >= x && mx < x + w && my >= y && my < y + h;
		}

		float trackX() { return x + 12; }
		float trackW() { return w - 24; }
	}

	private static final class Swatches {
		final IntSupplier get;
		final IntConsumer set;
		float x, y, w, h;

		Swatches(IntSupplier get, IntConsumer set) {
			this.get = get;
			this.set = set;
		}

		float cellX(int i) {
			int n = UiDraw.PALETTE.length;
			float inner = w - 28;
			return x + 14 + inner * (i + 0.5f) / n;
		}
	}

	private final List<Module> modules = new ArrayList<>();
	private final List<Toggle> toggles = new ArrayList<>();
	private final List<Slider> sliders = new ArrayList<>();
	private Swatches swatches = null;

	private int cat = CAT_COMBAT;
	private int lastModCat = CAT_COMBAT;
	private int view = VIEW_LIST;
	private String viewTitle = "";
	private String query = "";
	private boolean searchFocus = false;

	private final float[] catOn = {1f, 0f, 0f, 0f};
	private float backHover = 0f;
	private final float[] dockOn = {1f, 0f, 0f};
	private final float[] dockHover = {0f, 0f, 0f};
	private float searchHover = 0f, gearHover = 0f;
	private Slider dragSlider = null;
	private boolean movingWindow = false;
	private boolean closing = false;

	// scrolling of the module list
	private float scroll = 0f, scrollTarget = 0f, maxScroll = 0f;
	private Module hoverMod = null;
	private long hoverSince = 0L;

	private long openStart = System.nanoTime();
	private long closeStart = 0L;
	private long contentStart = 0L;
	private long lastNanos = System.nanoTime();

	// last frame transform, used for mouse mapping
	private float tx = 0f, ty = 0f, ts = 1f;

	public PlayerGlowScreen() {
		super(class_2561.method_43470("Playboi Carti Client"));
		contentStart = openStart - 1_000_000_000L;

		modules.add(new Module("Aimbot", "Наводит прицел на\nигроков и мобов", CAT_COMBAT, VIEW_AIMBOT,
				() -> PlayerGlowClient.aimbot, v -> PlayerGlowClient.aimbot = v));
		modules.add(new Module("CrystalAura", "Ставит кристалл на обсидиан\nи сам его взрывает", CAT_COMBAT, VIEW_CRYSTAL,
				() -> PlayerGlowClient.crystalAura, v -> PlayerGlowClient.crystalAura = v));
		modules.add(new Module("TriggerBot", "Бьёт цель в прицеле\nровно в тайминг", CAT_COMBAT, -1,
				() -> PlayerGlowClient.triggerbot, v -> PlayerGlowClient.triggerbot = v));
		modules.add(new Module("Auto Totem", "Сам кладёт тотем\nбессмертия в левую руку", CAT_COMBAT, -1,
				() -> PlayerGlowClient.autoTotem, v -> PlayerGlowClient.autoTotem = v));
		modules.add(new Module("Auto Weapon", "Берёт лучший меч или\nтопор, когда смотришь на цель", CAT_COMBAT, -1,
				() -> PlayerGlowClient.autoWeapon, v -> PlayerGlowClient.autoWeapon = v));
		modules.add(new Module("Auto Block", "Поднимает щит, когда\nрядом враг", CAT_COMBAT, VIEW_BLOCK,
				() -> PlayerGlowClient.autoBlock, v -> PlayerGlowClient.autoBlock = v));
		modules.add(new Module("Cyclone Aura", "Бьёт всех врагов рядом\nпо кругу, с кольцом", CAT_COMBAT, VIEW_CYCLONE,
				() -> PlayerGlowClient.cyclone, v -> PlayerGlowClient.cyclone = v));
		modules.add(new Module("Velocity", "Уменьшает отбрасывание\nот ударов", CAT_COMBAT, VIEW_VEL,
				() -> PlayerGlowClient.velocity, v -> PlayerGlowClient.velocity = v));
		modules.add(new Module("Criticals", "Каждый удар\nстановится критом", CAT_COMBAT, -1,
				() -> PlayerGlowClient.criticals, v -> PlayerGlowClient.criticals = v));
		modules.add(new Module("Auto Shift", "Приседает после удара\nпо мобу или игроку", CAT_COMBAT, -1,
				() -> PlayerGlowClient.autoShift, v -> PlayerGlowClient.autoShift = v));

		modules.add(new Module("Player Glow", "3D-бокс вокруг игроков\nи мобов сквозь стены", CAT_RENDER, VIEW_ESP,
				() -> PlayerGlowClient.enabled, v -> PlayerGlowClient.enabled = v));
		modules.add(new Module("China Hat", "Шляпа над головой\nигроков и мобов", CAT_RENDER, VIEW_HAT,
				() -> PlayerGlowClient.chinaHat, v -> PlayerGlowClient.chinaHat = v));
		modules.add(new Module("X-Ray", "Показывает только руды\nи включает ночное зрение", CAT_RENDER, -1,
				() -> PlayerGlowClient.xray,
				v -> {
					PlayerGlowClient.xray = v;
					class_310.method_1551().field_1769.method_3279();
				}));
		modules.add(new Module("Target HUD", "Здоровье цели на 2 секунды\nпосле вашего удара", CAT_RENDER, -1,
				() -> PlayerGlowClient.targetHud, v -> PlayerGlowClient.targetHud = v));
		modules.add(new Module("Hit Marker", "Маркер в прицеле\nпри попадании", CAT_RENDER, -1,
				() -> PlayerGlowClient.hitMarker, v -> PlayerGlowClient.hitMarker = v));
		modules.add(new Module("Info HUD", "FPS, координаты\nи направление взгляда", CAT_RENDER, -1,
				() -> PlayerGlowClient.infoHud, v -> PlayerGlowClient.infoHud = v));
		modules.add(new Module("Glow Hand", "Мечи и инструменты в руке\nсветятся фиолетовой заливкой", CAT_RENDER, -1,
				() -> PlayerGlowClient.swordShimmer, v -> PlayerGlowClient.swordShimmer = v));
		modules.add(new Module("Item ESP", "3D-бокс вокруг предметов\nна земле", CAT_RENDER, VIEW_ITEM,
				() -> PlayerGlowClient.itemEsp, v -> PlayerGlowClient.itemEsp = v));
		modules.add(new Module("Block Outline", "Белая подсветка блока\nна который смотришь", CAT_RENDER, -1,
				() -> PlayerGlowClient.blockOutline, v -> PlayerGlowClient.blockOutline = v));
		modules.add(new Module("Armor HUD", "Броня и её прочность\nв правом нижнем углу", CAT_RENDER, -1,
				() -> PlayerGlowClient.armorHud, v -> PlayerGlowClient.armorHud = v));
		modules.add(new Module("Target ESP", "Кристаллы крутятся вокруг\nцели под прицелом", CAT_RENDER, VIEW_TARGET,
				() -> PlayerGlowClient.targetEsp, v -> PlayerGlowClient.targetEsp = v));
		modules.add(new Module("ESP Arrows", "Стрелки вокруг прицела\nуказывают на мобов/игроков", CAT_RENDER, VIEW_ARROW,
				() -> PlayerGlowClient.espArrows, v -> PlayerGlowClient.espArrows = v));
		modules.add(new Module("Tracers", "Линии от прицела\nк игрокам", CAT_RENDER, -1,
				() -> PlayerGlowClient.tracers, v -> PlayerGlowClient.tracers = v));
		modules.add(new Module("Fast Place", "Очень быстро ставит\nблоки, скорость в настройках", CAT_UTILS, VIEW_FASTPLACE,
				() -> PlayerGlowClient.fastPlace, v -> PlayerGlowClient.fastPlace = v));
		modules.add(new Module("Auto Sprint", "Всегда бежишь,\nпока идёшь вперёд", CAT_UTILS, VIEW_SPRINT,
				() -> PlayerGlowClient.autoSprint, v -> PlayerGlowClient.autoSprint = v));
		modules.add(new Module("Trajectories", "Линия полёта перла,\nзелий, лука и трезубца", CAT_RENDER, -1,
				() -> PlayerGlowClient.trajectories, v -> PlayerGlowClient.trajectories = v));
	}

	// ---------- layout ----------

	@Override
	protected void method_25426() {
		layout();
	}

	private void layout() {
		toggles.clear();
		sliders.clear();
		swatches = null;

		if (view == VIEW_LIST) {
			layoutList();
		} else {
			scroll = 0f;
			scrollTarget = 0f;
			maxScroll = 0f;
			layoutSettings();
		}
		applyScroll();
	}

	private boolean matches(Module m) {
		if (!query.isEmpty()) {
			return m.name.toLowerCase().contains(query.toLowerCase());
		}
		return m.cat == cat;
	}

	private void layoutList() {
		int i = 0;
		for (Module m : modules) {
			m.visible = matches(m);
			if (!m.visible) continue;
			m.x = PAD + (i % 2) * (COLW + GAP);
			m.baseY = TOP + (i / 2) * PITCH;
			m.w = COLW;
			m.h = ROWH;
			i++;
		}
		int rows = (i + 1) / 2;
		float contentBottom = TOP + rows * PITCH - (PITCH - ROWH) + 30f; // room for the dock
		maxScroll = Math.max(0f, contentBottom - H);
		scrollTarget = Math.max(0f, Math.min(maxScroll, scrollTarget));
		scroll = Math.max(0f, Math.min(maxScroll, scroll));

		if (query.isEmpty() && cat == CAT_SETTINGS) {
			pendingScale = menuScale;
			Slider a = new Slider("Menu size", 50.0, 140.0, 5.0,
					() -> pendingScale * 100.0, v -> pendingScale = (float) (v / 100.0), "%.0f%%", false);
			a.x = PAD; a.y = TOP; a.w = W - 2 * PAD; a.h = 32;
			Slider b = new Slider("Menu opacity", 30.0, 100.0, 5.0,
					() -> menuOpacity * 100.0, v -> menuOpacity = (float) (v / 100.0), "%.0f%%", false);
			b.x = PAD; b.y = TOP + 36; b.w = W - 2 * PAD; b.h = 32;
			sliders.add(a);
			sliders.add(b);
		}
	}

	private void applyScroll() {
		for (Module m : modules) m.y = m.baseY - scroll;
	}

	private void layoutSettings() {
		for (Module m : modules) m.visible = false;

		List<Toggle> ts = new ArrayList<>();
		List<Slider> ss = new ArrayList<>();
		Swatches sw = null;

		if (view == VIEW_AIMBOT) {
			viewTitle = "Aimbot";
			ts.add(new Toggle("Hold attack", () -> PlayerGlowClient.aimOnlyWhileAttacking, v -> PlayerGlowClient.aimOnlyWhileAttacking = v));
			ts.add(new Toggle("Players", () -> PlayerGlowClient.aimPlayers, v -> PlayerGlowClient.aimPlayers = v));
			ts.add(new Toggle("Mobs", () -> PlayerGlowClient.aimMobs, v -> PlayerGlowClient.aimMobs = v));
			ss.add(new Slider("Range", 1.0, 8.0, 0.1, () -> PlayerGlowClient.aimRange, v -> PlayerGlowClient.aimRange = v, "%.1f", false));
			ss.add(new Slider("FOV", 30.0, 360.0, 5.0, () -> PlayerGlowClient.aimFov, v -> PlayerGlowClient.aimFov = (float) v, "%.0f deg", false));
			ss.add(new Slider("Smooth", 1.0, 20.0, 0.5, () -> PlayerGlowClient.aimSmooth, v -> PlayerGlowClient.aimSmooth = (float) v, "%.1f", false));
		} else if (view == VIEW_CRYSTAL) {
			viewTitle = "CrystalAura";
			ts.add(new Toggle("Auto place", () -> PlayerGlowClient.crystalAutoPlace, v -> PlayerGlowClient.crystalAutoPlace = v));
			ts.add(new Toggle("Auto break", () -> PlayerGlowClient.crystalAutoBreak, v -> PlayerGlowClient.crystalAutoBreak = v));
			ss.add(new Slider("Range", 1.0, 6.0, 0.5, () -> PlayerGlowClient.crystalRange, v -> PlayerGlowClient.crystalRange = v, "%.1f", false));
			ss.add(new Slider("Delay", 0.0, 10.0, 1.0, () -> PlayerGlowClient.crystalDelayTicks, v -> PlayerGlowClient.crystalDelayTicks = (float) v, "%.0f tick", false));
		} else if (view == VIEW_ESP) {
			viewTitle = "Player Glow";
			ts.add(new Toggle("Players", () -> PlayerGlowClient.espPlayers, v -> PlayerGlowClient.espPlayers = v));
			ts.add(new Toggle("Mobs", () -> PlayerGlowClient.espMobs, v -> PlayerGlowClient.espMobs = v));
			ts.add(new Toggle("3D Box", () -> PlayerGlowClient.espBox, v -> PlayerGlowClient.espBox = v));
			sw = new Swatches(() -> PlayerGlowClient.espColor, v -> PlayerGlowClient.espColor = v);
			ss.add(new Slider("Hue", 0.0, 360.0, 1.0,
					() -> UiDraw.hueOf(PlayerGlowClient.espColor),
					v -> PlayerGlowClient.espColor = UiDraw.hsv((float) v, 0.75f, 1f), "%.0f", true));
			ss.add(new Slider("Opacity", 10.0, 100.0, 5.0,
					() -> PlayerGlowClient.espAlpha * 100.0, v -> PlayerGlowClient.espAlpha = (float) (v / 100.0), "%.0f%%", false));
		} else if (view == VIEW_CYCLONE) {
			viewTitle = "Cyclone Aura";
			ts.add(new Toggle("Players", () -> PlayerGlowClient.cycPlayers, v -> PlayerGlowClient.cycPlayers = v));
			ts.add(new Toggle("Mobs", () -> PlayerGlowClient.cycMobs, v -> PlayerGlowClient.cycMobs = v));
			ts.add(new Toggle("Ring", () -> PlayerGlowClient.cycRing, v -> PlayerGlowClient.cycRing = v));
			sw = new Swatches(() -> PlayerGlowClient.cycColor, v -> PlayerGlowClient.cycColor = v);
			ss.add(new Slider("Range", 3.0, 6.0, 0.1, () -> PlayerGlowClient.cycRange,
					v -> PlayerGlowClient.cycRange = (float) v, "%.1f", false));
		} else if (view == VIEW_ARROW) {
			viewTitle = "ESP Arrows";
			ts.add(new Toggle("Players", () -> PlayerGlowClient.arrowPlayers, v -> PlayerGlowClient.arrowPlayers = v));
			ts.add(new Toggle("Mobs", () -> PlayerGlowClient.arrowMobs, v -> PlayerGlowClient.arrowMobs = v));
			sw = new Swatches(() -> PlayerGlowClient.arrowColor, v -> PlayerGlowClient.arrowColor = v);
			ss.add(new Slider("Hue", 0.0, 360.0, 1.0, () -> UiDraw.hueOf(PlayerGlowClient.arrowColor),
					v -> PlayerGlowClient.arrowColor = UiDraw.hsv((float) v, 0.75f, 1f), "%.0f", true));
			ss.add(new Slider("Opacity", 10.0, 100.0, 5.0, () -> PlayerGlowClient.arrowAlpha * 100.0,
					v -> PlayerGlowClient.arrowAlpha = (float) (v / 100.0), "%.0f%%", false));
		} else if (view == VIEW_TARGET) {
			viewTitle = "Target ESP";
			sw = new Swatches(() -> PlayerGlowClient.targetColor, v -> PlayerGlowClient.targetColor = v);
			ss.add(new Slider("Hue", 0.0, 360.0, 1.0, () -> UiDraw.hueOf(PlayerGlowClient.targetColor),
					v -> PlayerGlowClient.targetColor = UiDraw.hsv((float) v, 0.75f, 1f), "%.0f", true));
			ss.add(new Slider("Opacity", 10.0, 100.0, 5.0, () -> PlayerGlowClient.targetAlpha * 100.0,
					v -> PlayerGlowClient.targetAlpha = (float) (v / 100.0), "%.0f%%", false));
			ss.add(new Slider("Speed", 0.3, 4.0, 0.1, () -> PlayerGlowClient.targetSpeed,
					v -> PlayerGlowClient.targetSpeed = (float) v, "%.1f", false));
		} else if (view == VIEW_BLOCK) {
			viewTitle = "Auto Block";
			ts.add(new Toggle("Players", () -> PlayerGlowClient.abPlayers, v -> PlayerGlowClient.abPlayers = v));
			ts.add(new Toggle("Mobs", () -> PlayerGlowClient.abMobs, v -> PlayerGlowClient.abMobs = v));
			ss.add(new Slider("Range", 2.0, 6.0, 0.5, () -> PlayerGlowClient.abRange, v -> PlayerGlowClient.abRange = (float) v, "%.1f", false));
		} else if (view == VIEW_VEL) {
			viewTitle = "Velocity";
			ss.add(new Slider("Horizontal", 0.0, 100.0, 5.0, () -> PlayerGlowClient.velH, v -> PlayerGlowClient.velH = (float) v, "%.0f%%", false));
			ss.add(new Slider("Vertical", 0.0, 100.0, 5.0, () -> PlayerGlowClient.velV, v -> PlayerGlowClient.velV = (float) v, "%.0f%%", false));
		} else if (view == VIEW_SPRINT) {
			viewTitle = "Auto Sprint";
			ts.add(new Toggle("Stop sprint on hit", () -> PlayerGlowClient.sprintStopOnHit, v -> PlayerGlowClient.sprintStopOnHit = v));
		} else if (view == VIEW_FASTPLACE) {
			viewTitle = "Fast Place";
			ss.add(new Slider("Delay", 0.0, 4.0, 1.0, () -> PlayerGlowClient.fastPlaceDelay,
					v -> PlayerGlowClient.fastPlaceDelay = (float) v, "%.0f tick", false));
		} else if (view == VIEW_ITEM) {
			viewTitle = "Item ESP";
			sw = new Swatches(() -> PlayerGlowClient.itemColor, v -> PlayerGlowClient.itemColor = v);
			ss.add(new Slider("Hue", 0.0, 360.0, 1.0,
					() -> UiDraw.hueOf(PlayerGlowClient.itemColor),
					v -> PlayerGlowClient.itemColor = UiDraw.hsv((float) v, 0.75f, 1f), "%.0f", true));
			ss.add(new Slider("Opacity", 10.0, 100.0, 5.0,
					() -> PlayerGlowClient.itemAlpha * 100.0, v -> PlayerGlowClient.itemAlpha = (float) (v / 100.0), "%.0f%%", false));
		} else {
			viewTitle = "China Hat";
			ts.add(new Toggle("Players", () -> PlayerGlowClient.hatPlayers, v -> PlayerGlowClient.hatPlayers = v));
			ts.add(new Toggle("Mobs", () -> PlayerGlowClient.hatMobs, v -> PlayerGlowClient.hatMobs = v));
			sw = new Swatches(() -> PlayerGlowClient.hatColor, v -> PlayerGlowClient.hatColor = v);
			ss.add(new Slider("Hue", 0.0, 360.0, 1.0,
					() -> UiDraw.hueOf(PlayerGlowClient.hatColor),
					v -> PlayerGlowClient.hatColor = UiDraw.hsv((float) v, 0.75f, 1f), "%.0f", true));
			ss.add(new Slider("Opacity", 10.0, 100.0, 5.0,
					() -> PlayerGlowClient.hatAlpha * 100.0, v -> PlayerGlowClient.hatAlpha = (float) (v / 100.0), "%.0f%%", false));
		}

		float y = TOP;
		int n = 0;
		for (Toggle t : ts) {
			t.x = PAD + (n % 2) * (COLW + GAP);
			t.y = TOP + (n / 2) * PITCH;
			t.w = COLW;
			t.h = ROWH;
			toggles.add(t);
			n++;
		}
		y = TOP + ((n + 1) / 2) * PITCH;
		if (sw != null) {
			sw.x = PAD; sw.y = y; sw.w = W - 2 * PAD; sw.h = 28;
			swatches = sw;
			y += 32;
		}
		for (Slider s : ss) {
			s.x = PAD; s.y = y; s.w = W - 2 * PAD; s.h = 32;
			sliders.add(s);
			y += 36;
		}
	}

	private void setView(int v) {
		view = v;
		dragSlider = null;
		searchFocus = false;
		contentStart = System.nanoTime();
		layout();
	}

	private void setCat(int c) {
		cat = c;
		if (c != CAT_SETTINGS) lastModCat = c;
		query = "";
		searchFocus = false;
		scroll = 0f;
		scrollTarget = 0f;
		contentStart = System.nanoTime();
		layout();
	}

	@Override
	public void method_25419() {
		if (!closing) {
			closing = true;
			closeStart = System.nanoTime();
			dragSlider = null;
		}
	}

	// ---------- helpers ----------

	private static float smooth(float t) {
		t = Math.max(0f, Math.min(1f, t));
		return t * t * (3f - 2f * t);
	}

	private float fade = 1f;

	private int fa(int c) {
		return alpha(c, fade);
	}

	private void txt(class_332 c, String s, float x, float y, float scale, int color) {
		UiDraw.txt(c, this.field_22793, s, x, y, scale, fa(color));
	}

	private float tw(String s, float scale) {
		return UiDraw.width(this.field_22793, s, scale);
	}

	/** x of the i-th tab label (labels are laid out left to right after the logo). */
	private float tabX(int i) {
		float x = 44f;
		for (int k = 0; k < i; k++) x += tw(CAT_NAMES[TAB_ORDER[k]], TXT_SCALE) + 16f;
		return x;
	}

	private static boolean inRect(double mx, double my, float x, float y, float w, float h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private static float dockCx(int i) { return W / 2f + (i - 1) * 22f; }

	private static float dockCy() { return DY + DH / 2f; }

	private boolean inDock(double lmx, double lmy) {
		return inRect(lmx, lmy, DX, DY, DW, DH);
	}

	private int dockIndexAt(double lmx, double lmy) {
		for (int i = 0; i < 3; i++) {
			if (inRect(lmx, lmy, dockCx(i) - 10f, dockCy() - 10f, 20f, 20f)) return i;
		}
		return -1;
	}

	private void goBackToList() {
		view = VIEW_LIST;
		setCat(cat);
	}

	// ---------- render ----------

	@Override
	public void method_25394(class_332 ctx, int mouseX, int mouseY, float delta) {
		long now = System.nanoTime();
		float dt = Math.min(0.1f, (now - lastNanos) / 1_000_000_000f);
		lastNanos = now;
		float time = (now - openStart) / 1_000_000_000f;

		float p;
		if (closing) {
			p = 1f - (now - closeStart) / 1_000_000_000f / 0.3f;
			if (p <= 0f) {
				class_310.method_1551().method_1507(null);
				return;
			}
		} else {
			p = (now - openStart) / 1_000_000_000f / 0.4f;
		}
		float ease = smooth(p);
		float cf = 0.3f + 0.7f * smooth((now - contentStart) / 1_000_000_000f / 0.25f);
		fade = ease;

		this.method_25420(ctx, mouseX, mouseY, delta);

		float screenFit = Math.min((this.field_22789 - 10f) / W, (this.field_22790 - 10f) / (H + 20f));
		float base = Math.max(0.3f, Math.min(screenFit, menuScale));
		float sa = 0.95f + 0.05f * ease;
		ts = base * sa;
		tx = (this.field_22789 - W * ts) / 2f + offX;
		ty = (this.field_22790 - (H + 16f) * ts) / 2f + offY + (1f - ease) * 12f;

		double lmx = (mouseX - tx) / ts, lmy = (mouseY - ty) / ts;
		boolean live = !closing;
		float k = Math.min(1f, dt * 10f);
		float kSlow = Math.min(1f, dt * 8f);

		// ---- animation state ----
		boolean listPage = view == VIEW_LIST && query.isEmpty();
		for (int i = 0; i < 4; i++) {
			float target = (cat == i && listPage && i != CAT_SETTINGS) ? 1f : 0f;
			catOn[i] += (target - catOn[i]) * k;
		}
		boolean modulesPage = view != VIEW_LIST || cat != CAT_SETTINGS || !query.isEmpty();
		dockOn[0] += ((modulesPage ? 1f : 0f) - dockOn[0]) * k;
		dockOn[1] += ((!modulesPage ? 1f : 0f) - dockOn[1]) * k;
		int dIdx = live ? dockIndexAt(lmx, lmy) : -1;
		for (int i = 0; i < 3; i++) dockHover[i] += ((dIdx == i ? 1f : 0f) - dockHover[i]) * k;
		searchHover += (((live && Math.hypot(lmx - 330, lmy - 20) <= 9) ? 1f : 0f) - searchHover) * k;
		gearHover += (((live && Math.hypot(lmx - 348, lmy - 20) <= 9) ? 1f : 0f) - gearHover) * k;
		boolean overBack = live && view != VIEW_LIST && Math.hypot(lmx - (PAD + 9), lmy - 20) <= 11;
		backHover += ((overBack ? 1f : 0f) - backHover) * k;

		scroll += (scrollTarget - scroll) * Math.min(1f, dt * 14f);
		if (Math.abs(scrollTarget - scroll) < 0.05f) scroll = scrollTarget;
		applyScroll();

		Module hovered = null;
		boolean contentHit = live && lmy >= VIEW_TOP && !inDock(lmx, lmy);
		for (Module m : modules) {
			if (!m.visible) continue;
			boolean dOver = contentHit && m.gearView >= 0 && inRect(lmx, lmy, m.dotsX() - 8f, m.y, 16f, m.h)
					&& m.contains(lmx, lmy);
			boolean over = contentHit && m.contains(lmx, lmy);
			if (over) hovered = m;
			m.hover += ((over && !dOver ? 1f : 0f) - m.hover) * k;
			m.dotsHover += ((dOver ? 1f : 0f) - m.dotsHover) * k;
			m.on += ((m.get.getAsBoolean() ? 1f : 0f) - m.on) * kSlow;
		}
		if (hovered != hoverMod) {
			hoverMod = hovered;
			hoverSince = now;
		}
		for (Toggle t : toggles) {
			t.hover += (((live && t.contains(lmx, lmy)) ? 1f : 0f) - t.hover) * k;
			t.on += ((t.get.getAsBoolean() ? 1f : 0f) - t.on) * kSlow;
		}
		for (Slider s : sliders) {
			s.hover += (((live && (s.contains(lmx, lmy) || dragSlider == s)) ? 1f : 0f) - s.hover) * k;
		}

		class_4587 ms = ctx.method_51448();

		// ---- 1) window + header ----
		ms.method_22903();
		ms.method_46416(tx, ty, 0f);
		ms.method_22905(ts, ts, 1f);
		UiDraw.Gfx.begin(ctx, ts);
		UiDraw.Gfx.shadow(0, 10, W, H, WRAD, 28, fa(0x99000000));
		UiDraw.Gfx.rr(0, 0, W, H, WRAD, fa(alpha(BG, menuOpacity)));
		UiDraw.Gfx.stroke(0, 0, W, H, WRAD, 1f, fa(0x1FFFFFFF));
		drawLogo(22f, 20f);
		drawHeaderIcons();
		if (view != VIEW_LIST) drawBackButton();
		UiDraw.Gfx.end();

		if (view != VIEW_LIST) {
			txt(ctx, viewTitle, PAD + 24, 20f - 4f, 0.95f, TXT);
		} else if (searchFocus || !query.isEmpty()) {
			String shown = query.isEmpty() ? "Поиск" : query;
			txt(ctx, shown, 44f, 20f - 3.4f, TXT_SCALE, query.isEmpty() ? DIM2 : TXT);
			if (searchFocus && ((int) (time * 2f) % 2 == 0)) {
				txt(ctx, "|", 44f + (query.isEmpty() ? 0f : tw(query, TXT_SCALE) + 1f), 20f - 4f, 0.95f, TXT);
			}
		} else {
			for (int s = 0; s < TAB_ORDER.length; s++) {
				int ci = TAB_ORDER[s];
				txt(ctx, CAT_NAMES[ci], tabX(s), 20f - 3.4f, TXT_SCALE, lerp(DIM, TXT, catOn[ci]));
			}
		}
		ms.method_22909();

		// ---- 2) scrolling content, clipped under the header ----
		// scissor is set while the matrix is still the identity, so absolute GUI coordinates are right
		int sx1 = (int) Math.floor(tx), sy1 = (int) Math.floor(ty + VIEW_TOP * ts);
		int sx2 = (int) Math.ceil(tx + W * ts), sy2 = (int) Math.ceil(ty + H * ts);
		ctx.method_44379(sx1, sy1, sx2, sy2);
		ms.method_22903();
		ms.method_46416(tx, ty, 0f);
		ms.method_22905(ts, ts, 1f);

		UiDraw.Gfx.begin(ctx, ts);
		for (Module m : modules) {
			if (m.visible && m.y + m.h > VIEW_TOP - 2 && m.y < H + 2) drawModuleShapes(m, cf);
		}
		drawSettingsShapes(cf);
		UiDraw.Gfx.end();

		for (Module m : modules) {
			if (m.visible && m.y + m.h > VIEW_TOP - 2 && m.y < H + 2) drawModuleText(ctx, m, cf);
		}
		drawSettingsText(ctx, cf);
		ms.method_22909();
		ctx.method_44380();

		// ---- 3) dock + tooltip ----
		ms.method_22903();
		ms.method_46416(tx, ty, 0f);
		ms.method_22905(ts, ts, 1f);
		UiDraw.Gfx.begin(ctx, ts);
		drawDock();
		String[] tip = null;
		float tipW = 0f, tipX = 0f, tipY = 0f;
		if (live && hoverMod != null && view == VIEW_LIST && (now - hoverSince) > 350_000_000L && listening == null) {
			tip = hoverMod.desc.split("\n");
			for (String l : tip) tipW = Math.max(tipW, tw(l, 0.72f));
			tipW += 14f;
			float tipH = tip.length * 9f + 7f;
			tipX = (float) Math.min(W - tipW - 4f, lmx + 10f);
			tipY = (float) Math.min(H - tipH - 4f, lmy + 12f);
			UiDraw.Gfx.shadow(tipX, tipY + 2, tipW, tipH, 4, 8, fa(0x80000000));
			UiDraw.Gfx.rr(tipX, tipY, tipW, tipH, 4, fa(0xFF1B1B2B));
			UiDraw.Gfx.stroke(tipX, tipY, tipW, tipH, 4, 1f, fa(0x26FFFFFF));
		}
		UiDraw.Gfx.end();
		if (tip != null) {
			for (int i = 0; i < tip.length; i++) txt(ctx, tip[i], tipX + 7f, tipY + 4f + i * 9f, 0.72f, 0xFFC9C9D8);
		}
		ms.method_22909();
	}

	// ---------- drawing pieces ----------

	/** Small pulse line used as the logo. */
	private void drawLogo(float cx, float cy) {
		float[][] pts = { { -8, 0 }, { -4, 0 }, { -2, -6 }, { 1, 6 }, { 3.5f, -2 }, { 5, 0 }, { 8, 0 } };
		int c = fa(ACC2);
		for (int i = 0; i + 1 < pts.length; i++) {
			UiDraw.Gfx.line(cx + pts[i][0], cy + pts[i][1], cx + pts[i + 1][0], cy + pts[i + 1][1], 1.5f, c);
		}
	}

	private void drawGear(float cx, float cy, float r, float lw, int c) {
		UiDraw.Gfx.ringCircle(cx, cy, r, lw, c);
		for (int a = 0; a < 8; a++) {
			float ca = (float) Math.cos(a * Math.PI / 4), sa = (float) Math.sin(a * Math.PI / 4);
			UiDraw.Gfx.line(cx + ca * (r + 0.5f), cy + sa * (r + 0.5f), cx + ca * (r + 2.2f), cy + sa * (r + 2.2f), lw + 0.4f, c);
		}
	}

	private void drawHeaderIcons() {
		// search
		int sc = fa(lerp(DIM2, TXT, Math.max(searchHover, searchFocus ? 1f : 0f)));
		UiDraw.Gfx.ringCircle(329f, 19.5f, 3.6f, 1.1f, sc);
		UiDraw.Gfx.line(331.6f, 22.1f, 334f, 24.5f, 1.2f, sc);
		// settings
		int gc = fa(lerp(DIM2, TXT, Math.max(gearHover, cat == CAT_SETTINGS && view == VIEW_LIST && query.isEmpty() ? 1f : 0f)));
		drawGear(348f, 20f, 2.8f, 1.3f, gc);
		// avatar with an online dot
		UiDraw.Gfx.circle(380f, 20f, 9f, fa(0xFFE9E9F2));
		UiDraw.Gfx.circle(380f, 17.5f, 3.2f, fa(0xFF2A2A3A));
		UiDraw.Gfx.rr(375f, 21.5f, 10f, 6f, 3f, fa(0xFF2A2A3A));
		UiDraw.Gfx.circle(386.5f, 26.5f, 3.1f, fa(BG));
		UiDraw.Gfx.circle(386.5f, 26.5f, 2.2f, fa(GREEN));
	}

	private void drawBackButton() {
		float cx = PAD + 9f, cy = 20f;
		UiDraw.Gfx.circle(cx, cy, 10f, fa(alpha(CARD, 1f)));
		UiDraw.Gfx.ringCircle(cx, cy, 10f, 1f, fa(LINE));
		int bc = fa(lerp(DIM2, TXT, backHover));
		UiDraw.Gfx.line(cx + 1.6f, cy - 4f, cx - 2.2f, cy, 1.4f, bc);
		UiDraw.Gfx.line(cx - 2.2f, cy, cx + 1.6f, cy + 4f, 1.4f, bc);
	}

	/** One row card with the switch on the right. */
	private void drawCard(float x, float y, float w, float h, float hover, float cf) {
		UiDraw.Gfx.rr(x, y, w, h, 4f, fa(alpha(CARD, cf * (0.45f + 0.55f * menuOpacity))));
		UiDraw.Gfx.stroke(x, y, w, h, 4f, 1f, fa(alpha(LINE, cf)));
		if (hover > 0.02f) UiDraw.Gfx.rr(x, y, w, h, 4f, fa(alpha(0x0DFFFFFF, hover)));
	}

	private void drawSwitch(float x, float y, float w, float h, float on, float cf) {
		float sx = x + w - 10f - 17f, sy = y + (h - 9f) / 2f;
		UiDraw.Gfx.rr(sx, sy, 17f, 9f, 4.5f, fa(alpha(lerp(OFF_TRACK, ACC, on), cf)));
		if (on > 0.02f) UiDraw.Gfx.shadow(sx, sy + 1.5f, 17f, 9f, 4.5f, 6f, fa(alpha(ACC, 0.30f * on * cf)));
		float kx = sx + 4.5f + 8f * on;
		UiDraw.Gfx.circle(kx, sy + 4.5f, 3.3f, fa(alpha(lerp(OFF_KNOB, 0xFFFFFFFF, on), cf)));
	}

	private void drawDots(float cx, float cy, int color) {
		for (int i = -1; i <= 1; i++) UiDraw.Gfx.circle(cx + i * 3f, cy, 0.95f, color);
	}

	private void drawModuleShapes(Module m, float cf) {
		drawCard(m.x, m.y, m.w, m.h, m.hover, cf);
		drawSwitch(m.x, m.y, m.w, m.h, m.on, cf);
		int dc = m.gearView >= 0
				? lerp(lerp(DIM2, 0xFFC9C9D8, m.on), 0xFFFFFFFF, m.dotsHover)
				: lerp(0xFF3A3A4A, DIM2, m.on);
		drawDots(m.dotsX(), m.y + m.h / 2f, fa(alpha(dc, cf)));
	}

	private void drawModuleText(class_332 ctx, Module m, float cf) {
		int nameCol = lerp(lerp(DIM, TXT, m.on), TXT, m.hover * 0.45f);
		txt(ctx, m.name, m.x + 10f, m.y + (m.h - 8f * TXT_SCALE) / 2f, TXT_SCALE, alpha(nameCol, cf));
		Integer bk = PlayerGlowClient.binds.get(m.name);
		if (m == listening || (bk != null && bk > 0)) {
			String lab = m == listening ? "..." : "[" + PlayerGlowClient.keyLabel(bk) + "]";
			float lw = tw(lab, 0.7f);
			txt(ctx, lab, m.dotsX() - 9f - lw, m.y + (m.h - 8f * 0.7f) / 2f, 0.7f,
					alpha(m == listening ? 0xFFFFD84A : lerp(DIM, DIM2, m.on), cf));
		}
	}

	private void drawSettingsShapes(float cf) {
		for (Toggle t : toggles) {
			drawCard(t.x, t.y, t.w, t.h, t.hover, cf);
			drawSwitch(t.x, t.y, t.w, t.h, t.on, cf);
		}
		if (swatches != null) {
			Swatches sw = swatches;
			drawCard(sw.x, sw.y, sw.w, sw.h, 0f, cf);
			int cur = sw.get.getAsInt();
			for (int i = 0; i < UiDraw.PALETTE.length; i++) {
				float cx = sw.cellX(i), cy = sw.y + sw.h / 2f;
				int rgb = UiDraw.PALETTE[i];
				UiDraw.Gfx.circle(cx, cy, 6, fa(alpha(0xFF000000 | rgb, cf)));
				if (rgb == cur) UiDraw.Gfx.ringCircle(cx, cy, 8.2f, 1.2f, fa(alpha(0xFFFFFFFF, cf)));
			}
		}
		for (Slider s : sliders) {
			drawCard(s.x, s.y, s.w, s.h, s.hover * 0.6f, cf);
			double v = s.get.getAsDouble();
			float frac = (float) Math.max(0.0, Math.min(1.0, (v - s.min) / (s.max - s.min)));
			float tx0 = s.trackX(), tw0 = s.trackW(), ty0 = s.y + 22f;
			if (s.rainbow) {
				UiDraw.Gfx.rainbow(tx0, ty0, tw0, 3);
			} else {
				UiDraw.Gfx.rr(tx0, ty0, tw0, 3, 1.5f, fa(alpha(OFF_TRACK, cf)));
				if (tw0 * frac > 2f) {
					UiDraw.Gfx.fill(tx0, ty0, tw0 * frac, 3, 1.5f, fa(ACC), fa(ACC2), 1, tx0, ty0, tw0, 3);
				}
			}
			float kx = tx0 + tw0 * frac;
			UiDraw.Gfx.shadow(kx - 4, ty0, 8, 8, 4, 4, fa(alpha(0xFF000000, 0.4f * cf)));
			UiDraw.Gfx.circle(kx, ty0 + 1.5f, 4f, fa(alpha(0xFFFFFFFF, cf)));
		}
	}

	private void drawSettingsText(class_332 ctx, float cf) {
		for (Toggle t : toggles) {
			txt(ctx, t.label, t.x + 10f, t.y + (t.h - 8f * TXT_SCALE) / 2f, TXT_SCALE, alpha(lerp(DIM, TXT, t.on), cf));
		}
		for (Slider s : sliders) {
			txt(ctx, s.label, s.x + 12, s.y + 7f, TXT_SCALE, alpha(TXT, cf));
			String val = String.format(s.fmt, s.get.getAsDouble());
			txt(ctx, val, s.x + s.w - 12 - tw(val, TXT_SCALE), s.y + 7f, TXT_SCALE, alpha(DIM2, cf));
		}
	}

	private void drawDock() {
		UiDraw.Gfx.shadow(DX, DY + 4, DW, DH, 8, 14, fa(0x88000000));
		UiDraw.Gfx.rr(DX, DY, DW, DH, 7, fa(0xFF121220));
		UiDraw.Gfx.stroke(DX, DY, DW, DH, 7, 1f, fa(0x1FFFFFFF));
		for (int i = 0; i < 3; i++) {
			float cx = dockCx(i), cy = dockCy();
			float on = i < 2 ? dockOn[i] : 0f;
			if (on > 0.01f) {
				UiDraw.Gfx.shadow(cx - 8, cy - 6, 16, 16, 4, 8, fa(alpha(ACC, 0.45f * on)));
				UiDraw.Gfx.rrGrad(cx - 8, cy - 8, 16, 16, 4, fa(alpha(ACC, on)), fa(alpha(ACC2, on)), 3);
			} else if (dockHover[i] > 0.02f) {
				UiDraw.Gfx.rr(cx - 8, cy - 8, 16, 16, 4, fa(alpha(0x14FFFFFF, dockHover[i])));
			}
			int ic = fa(lerp(lerp(DIM2, TXT, dockHover[i]), 0xFFFFFFFF, on));
			if (i == 0) {
				// sliders icon
				UiDraw.Gfx.line(cx - 4f, cy - 2.5f, cx + 4f, cy - 2.5f, 1.1f, ic);
				UiDraw.Gfx.circle(cx + 1.8f, cy - 2.5f, 1.7f, ic);
				UiDraw.Gfx.line(cx - 4f, cy + 2.5f, cx + 4f, cy + 2.5f, 1.1f, ic);
				UiDraw.Gfx.circle(cx - 1.8f, cy + 2.5f, 1.7f, ic);
			} else if (i == 1) {
				drawGear(cx, cy, 2.6f, 1.3f, ic);
			} else {
				UiDraw.Gfx.ringCircle(cx, cy + 0.6f, 4f, 1.1f, ic);
				UiDraw.Gfx.line(cx, cy - 4.6f, cx, cy - 0.6f, 1.3f, ic);
			}
		}
	}

	// ---------- input ----------

	private void updateSlider(Slider s, double lmx) {
		double t = (lmx - s.trackX()) / s.trackW();
		t = Math.max(0.0, Math.min(1.0, t));
		double v = s.min + t * (s.max - s.min);
		v = Math.round(v / s.step) * s.step;
		v = Math.max(s.min, Math.min(s.max, v));
		s.set.accept(v);
	}

	@Override
	public boolean method_25401(double mouseX, double mouseY, double horizontalAmount, double verticalAmount) {
		if (closing) return true;
		if (view == VIEW_LIST && maxScroll > 0f) {
			scrollTarget = Math.max(0f, Math.min(maxScroll, scrollTarget - (float) verticalAmount * 24f));
			return true;
		}
		return super.method_25401(mouseX, mouseY, horizontalAmount, verticalAmount);
	}

	@Override
	public boolean method_25402(double mouseX, double mouseY, int button) {
		if (closing) return true;
		double lmx = (mouseX - tx) / ts, lmy = (mouseY - ty) / ts;

		boolean inWindow = lmx >= 0 && lmy >= 0 && lmx < W && lmy < H;
		if (!inWindow && !inDock(lmx, lmy)) {
			return super.method_25402(mouseX, mouseY, button);
		}
		if (button != 0 && button != 1) return true;
		Module wasListening = listening;
		listening = null;

		// dock
		int di = dockIndexAt(lmx, lmy);
		if (button == 0 && di >= 0) {
			if (di == 0) {
				view = VIEW_LIST;
				setCat(lastModCat);
			} else if (di == 1) {
				view = VIEW_LIST;
				setCat(CAT_SETTINGS);
			} else {
				this.method_25419();
			}
			return true;
		}
		if (inDock(lmx, lmy)) return true;

		// header
		if (button == 0 && lmy < VIEW_TOP) {
			if (Math.hypot(lmx - 330, lmy - 20) <= 9) {
				view = VIEW_LIST;
				searchFocus = !searchFocus;
				if (!searchFocus) {
					query = "";
					layout();
				}
				return true;
			}
			if (Math.hypot(lmx - 348, lmy - 20) <= 9) {
				view = VIEW_LIST;
				setCat(CAT_SETTINGS);
				return true;
			}
			if (view != VIEW_LIST) {
				if (Math.hypot(lmx - (PAD + 9), lmy - 20) <= 11) {
					goBackToList();
					return true;
				}
			} else if (!searchFocus && query.isEmpty()) {
				for (int s = 0; s < TAB_ORDER.length; s++) {
					float x0 = tabX(s);
					if (inRect(lmx, lmy, x0 - 6, 8, tw(CAT_NAMES[TAB_ORDER[s]], TXT_SCALE) + 12, 24)) {
						setCat(TAB_ORDER[s]);
						return true;
					}
				}
			} else if (inRect(lmx, lmy, 40, 8, 280, 24)) {
				searchFocus = true;
				return true;
			}
		}

		if (lmy >= VIEW_TOP) {
			if (view == VIEW_LIST) {
				if (button == 0) {
					for (Slider sl : sliders) {
						if (sl.contains(lmx, lmy)) {
							dragSlider = sl;
							updateSlider(sl, lmx);
							return true;
						}
					}
				}
				for (Module m : modules) {
					if (!m.visible || !m.contains(lmx, lmy)) continue;
					boolean onDots = m.gearView >= 0 && inRect(lmx, lmy, m.dotsX() - 8f, m.y, 16f, m.h);
					if (button == 1) {
						// right click = bind a hotkey to this function
						if (wasListening != m) listening = m;
						return true;
					}
					if (onDots) {
						setView(m.gearView);
						return true;
					}
					boolean now = !m.get.getAsBoolean();
					m.set.accept(now);
					return true;
				}
			} else if (button == 0) {
				for (Toggle t : toggles) {
					if (t.contains(lmx, lmy)) {
						t.set.accept(!t.get.getAsBoolean());
						return true;
					}
				}
				if (swatches != null && inRect(lmx, lmy, swatches.x, swatches.y, swatches.w, swatches.h)) {
					for (int i = 0; i < UiDraw.PALETTE.length; i++) {
						if (Math.abs(lmx - swatches.cellX(i)) <= 9 && Math.abs(lmy - (swatches.y + swatches.h / 2f)) <= 10) {
							swatches.set.accept(UiDraw.PALETTE[i]);
							return true;
						}
					}
				}
				for (Slider s : sliders) {
					if (s.contains(lmx, lmy)) {
						dragSlider = s;
						updateSlider(s, lmx);
						return true;
					}
				}
			}
		}

		if (button == 0) {
			movingWindow = true;
		}
		return true;
	}

	@Override
	public boolean method_25403(double mouseX, double mouseY, int button, double deltaX, double deltaY) {
		if (button == 0) {
			if (dragSlider != null) {
				updateSlider(dragSlider, (mouseX - tx) / ts);
				return true;
			}
			if (movingWindow) {
				offX = Math.max(-this.field_22789 * 0.6f, Math.min(this.field_22789 * 0.6f, offX + (float) deltaX));
				offY = Math.max(-this.field_22790 * 0.6f, Math.min(this.field_22790 * 0.6f, offY + (float) deltaY));
				return true;
			}
		}
		return super.method_25403(mouseX, mouseY, button, deltaX, deltaY);
	}

	@Override
	public boolean method_25406(double mouseX, double mouseY, int button) {
		if (button == 0) {
			dragSlider = null;
			movingWindow = false;
			menuScale = pendingScale;
			PlayerGlowClient.saveConfig();
		}
		return super.method_25406(mouseX, mouseY, button);
	}

	@Override
	public boolean method_25400(char chr, int modifiers) {
		if (searchFocus && view == VIEW_LIST && chr >= 32 && query.length() < 18) {
			query += chr;
			contentStart = System.nanoTime();
			scrollTarget = 0f;
			layout();
			return true;
		}
		return super.method_25400(chr, modifiers);
	}

	@Override
	public boolean method_25404(int keyCode, int scanCode, int modifiers) {
		if (listening != null) {
			if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
				listening = null;
			} else if (keyCode == GLFW.GLFW_KEY_BACKSPACE || keyCode == GLFW.GLFW_KEY_DELETE) {
				PlayerGlowClient.binds.remove(listening.name);
				listening = null;
				PlayerGlowClient.saveConfig();
			} else {
				PlayerGlowClient.binds.put(listening.name, keyCode);
				listening = null;
				PlayerGlowClient.saveConfig();
			}
			return true;
		}
		if (searchFocus && view == VIEW_LIST) {
			if (keyCode == GLFW.GLFW_KEY_BACKSPACE) {
				if (!query.isEmpty()) {
					query = query.substring(0, query.length() - 1);
					layout();
				}
				return true;
			}
			if (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) {
				searchFocus = false;
				return true;
			}
		}
		return super.method_25404(keyCode, scanCode, modifiers);
	}

	@Override
	public void method_25432() {
		PlayerGlowClient.saveConfig();
		super.method_25432();
	}

	@Override
	public boolean method_25421() {
		return false;
	}
}
