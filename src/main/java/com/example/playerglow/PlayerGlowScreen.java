package com.example.playerglow;

import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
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

import static com.example.playerglow.UiDraw.BORDER;
import static com.example.playerglow.UiDraw.C1;
import static com.example.playerglow.UiDraw.C2;
import static com.example.playerglow.UiDraw.CARD_OFF;
import static com.example.playerglow.UiDraw.MUTED;
import static com.example.playerglow.UiDraw.TEXT;
import static com.example.playerglow.UiDraw.TRACK;
import static com.example.playerglow.UiDraw.WHITE;
import static com.example.playerglow.UiDraw.WIN_BG;
import static com.example.playerglow.UiDraw.alpha;
import static com.example.playerglow.UiDraw.lerp;

public class PlayerGlowScreen extends class_437 {
	// design size of the window (GUI units); everything is laid out in this space
	private static final int W = 452, H = 300, SB = 62, WRAD = 16;
	private static final int CX = SB + 12, CW = W - SB - 24;

	private static final int CAT_COMBAT = 0, CAT_RENDER = 1, CAT_SETTINGS = 2, CAT_UTILS = 3;
	private static final int[] CAT_ORDER = { CAT_COMBAT, CAT_RENDER, CAT_UTILS, CAT_SETTINGS };
	private static final String[] CAT_NAMES = { "Combat", "Render", "Settings", "Utilities" };
	private static final int VIEW_LIST = -1, VIEW_AIMBOT = 0, VIEW_CRYSTAL = 1, VIEW_ESP = 2, VIEW_HAT = 3, VIEW_ITEM = 4, VIEW_FASTPLACE = 5, VIEW_SPRINT = 6, VIEW_BLOCK = 7, VIEW_VEL = 8, VIEW_TARGET = 9, VIEW_ARROW = 10, VIEW_CYCLONE = 11;
	private boolean tight = false;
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
		float x, y, w, h;
		float on, hover, gearHover, rip = -1f;
		int idx;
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

	private static final class Flake {
		float x, y, speed, size, phase, rot, rotSpeed, alpha;
	}

	private static final class Spark {
		float x, y, vx, vy, age, life, size;
	}

	private final List<Module> modules = new ArrayList<>();
	private final List<Toggle> toggles = new ArrayList<>();
	private final List<Slider> sliders = new ArrayList<>();
	private Swatches swatches = null;
	private final List<Flake> flakes = new ArrayList<>();
	private final List<Spark> sparks = new ArrayList<>();
	private final Random rnd = new Random();

	private int cat = CAT_COMBAT;
	private int view = VIEW_LIST;
	private boolean compact = false;
	private String viewTitle = "";
	private String query = "";
	private boolean searchFocus = false;

	private final float[] catOn = {1f, 0f, 0f, 0f};
	private float backHover = 0f, exitHover = 0f;
	private Slider dragSlider = null;
	private boolean movingWindow = false;
	private boolean closing = false;

	private long openStart = System.nanoTime();
	private long closeStart = 0L;
	private long contentStart = 0L;
	private long lastNanos = System.nanoTime();

	// last frame transform, used for mouse mapping
	private float tx = 0f, ty = 0f, ts = 1f;

	public PlayerGlowScreen() {
		super(class_2561.method_43470("Playboi Carti Client"));
		contentStart = openStart + 120_000_000L;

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
			layoutSettings();
		}
	}

	private boolean matches(Module m) {
		if (!query.isEmpty()) {
			return m.name.toLowerCase().contains(query.toLowerCase());
		}
		return m.cat == cat;
	}

	private void layoutList() {
		float cw = (CW - 8) / 2f;
		int count = 0;
		for (Module m : modules) if (matches(m)) count++;
		compact = count > 8;
		tight = count > 12;
		float ch = tight ? 32f : compact ? 34f : 44f;
		float gap = tight ? 3f : compact ? 4f : 8f;
		float top = tight ? 44f : compact ? 46f : 50f;
		int i = 0;
		for (Module m : modules) {
			m.visible = matches(m);
			if (!m.visible) continue;
			m.x = CX + (i % 2) * (cw + 8);
			m.y = top + (i / 2) * (ch + gap);
			m.w = cw;
			m.h = ch;
			m.idx = i;
			i++;
		}
		if (query.isEmpty() && cat == CAT_SETTINGS) {
			pendingScale = menuScale;
			Slider a = new Slider("Menu size", 50.0, 140.0, 5.0,
					() -> pendingScale * 100.0, v -> pendingScale = (float) (v / 100.0), "%.0f%%", false);
			a.x = CX; a.y = 50; a.w = CW; a.h = 36;
			Slider b = new Slider("Menu opacity", 30.0, 100.0, 5.0,
					() -> menuOpacity * 100.0, v -> menuOpacity = (float) (v / 100.0), "%.0f%%", false);
			b.x = CX; b.y = 90; b.w = CW; b.h = 36;
			sliders.add(a);
			sliders.add(b);
		}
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

		float y = 50;
		for (Toggle t : ts) {
			t.x = CX; t.y = y; t.w = CW; t.h = 26;
			toggles.add(t);
			y += 30;
		}
		if (sw != null) {
			sw.x = CX; sw.y = y; sw.w = CW; sw.h = 30;
			swatches = sw;
			y += 34;
		}
		for (Slider s : ss) {
			s.x = CX; s.y = y; s.w = CW; s.h = 36;
			sliders.add(s);
			y += 40;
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
		query = "";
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
	private float contentT = 1f;

	private int fa(int c) {
		return alpha(c, fade);
	}

	private void txt(class_332 c, String s, float x, float y, float scale, int color) {
		UiDraw.txt(c, this.field_22793, s, x, y, scale, fa(color));
	}

	private float tw(String s, float scale) {
		return UiDraw.width(this.field_22793, s, scale);
	}

	private void initFlakes() {
		if (!flakes.isEmpty()) return;
		for (int i = 0; i < 26; i++) {
			Flake f = new Flake();
			resetFlake(f, true);
			flakes.add(f);
		}
	}

	private void resetFlake(Flake f, boolean anywhere) {
		f.x = rnd.nextFloat() * W;
		f.y = anywhere ? rnd.nextFloat() * H : -8f;
		f.speed = 5f + rnd.nextFloat() * 9f;
		f.size = 2.2f + rnd.nextFloat() * 3.6f;
		f.phase = rnd.nextFloat() * 6.28f;
		f.rot = rnd.nextFloat() * 3.14f;
		f.rotSpeed = (rnd.nextFloat() - 0.5f) * 0.5f;
		f.alpha = 0.22f + rnd.nextFloat() * 0.45f;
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
			p = 1f - (now - closeStart) / 1_000_000_000f / 0.35f;
			if (p <= 0f) {
				class_310.method_1551().method_1507(null);
				return;
			}
		} else {
			p = (now - openStart) / 1_000_000_000f / 0.5f;
		}
		float ease = smooth(p);
		float cf = 0.25f + 0.75f * smooth((now - contentStart) / 1_000_000_000f / 0.3f);
		fade = ease;
		contentT = (now - contentStart) / 1_000_000_000f;

		this.method_25420(ctx, mouseX, mouseY, delta);

		float screenFit = Math.min((this.field_22789 - 10f) / W, (this.field_22790 - 10f) / H);
		float base = Math.max(0.3f, Math.min(screenFit, menuScale));
		float sa = 0.94f + 0.06f * ease;
		ts = base * sa;
		tx = (this.field_22789 - W * ts) / 2f + offX;
		ty = (this.field_22790 - H * ts) / 2f + offY + (1f - ease) * 14f;

		double lmx = (mouseX - tx) / ts, lmy = (mouseY - ty) / ts;
		boolean live = !closing;
		float k = Math.min(1f, dt * 8f);
		float kSlow = Math.min(1f, dt * 6f);

		// ---- animation state ----
		catOn[0] += ((cat == CAT_COMBAT && view == VIEW_LIST && query.isEmpty() ? 1f : 0f) - catOn[0]) * k;
		catOn[1] += ((cat == CAT_RENDER && view == VIEW_LIST && query.isEmpty() ? 1f : 0f) - catOn[1]) * k;
		catOn[2] += ((cat == CAT_SETTINGS && view == VIEW_LIST && query.isEmpty() ? 1f : 0f) - catOn[2]) * k;
		catOn[3] += ((cat == CAT_UTILS && view == VIEW_LIST && query.isEmpty() ? 1f : 0f) - catOn[3]) * k;
		boolean overExit = live && inRect(lmx, lmy, SB / 2f - 17, H - 44, 34, 30);
		exitHover += ((overExit ? 1f : 0f) - exitHover) * k;
		boolean overBack = live && view != VIEW_LIST && Math.hypot(lmx - (CX + 11), lmy - 25) <= 12;
		backHover += ((overBack ? 1f : 0f) - backHover) * k;

		for (Module m : modules) {
			if (!m.visible) continue;
			boolean gOver = live && m.gearView >= 0 && Math.hypot(lmx - gearX(m), lmy - gearY(m)) <= 9;
			boolean over = live && m.contains(lmx, lmy) && !gOver;
			m.hover += ((over ? 1f : 0f) - m.hover) * k;
			m.gearHover += ((gOver ? 1f : 0f) - m.gearHover) * k;
			m.on += ((m.get.getAsBoolean() ? 1f : 0f) - m.on) * kSlow;
			if (m.rip >= 0f) {
				m.rip += dt / 0.7f;
				if (m.rip > 1f) m.rip = -1f;
			}
		}
		for (Toggle t : toggles) {
			t.hover += (((live && t.contains(lmx, lmy)) ? 1f : 0f) - t.hover) * k;
			t.on += ((t.get.getAsBoolean() ? 1f : 0f) - t.on) * kSlow;
		}
		for (Slider s : sliders) {
			s.hover += (((live && (s.contains(lmx, lmy) || dragSlider == s)) ? 1f : 0f) - s.hover) * k;
		}
		for (int i = sparks.size() - 1; i >= 0; i--) {
			Spark sp = sparks.get(i);
			sp.age += dt;
			sp.x += sp.vx * dt;
			sp.y += sp.vy * dt;
			sp.vx *= 0.97f;
			sp.vy *= 0.97f;
			if (sp.age >= sp.life) sparks.remove(i);
		}
		initFlakes();
		for (Flake f : flakes) {
			f.y += f.speed * dt;
			f.x += (float) Math.sin(time * 0.7f + f.phase) * 5f * dt;
			f.rot += f.rotSpeed * dt;
			if (f.y > H + 8f) resetFlake(f, false);
		}

		// ---- shapes ----
		class_4587 ms = ctx.method_51448();
		ms.method_22903();
		ms.method_46416(tx, ty, 0f);
		ms.method_22905(ts, ts, 1f);

		UiDraw.Gfx.begin(ctx, ts);
		UiDraw.Gfx.shadow(0, 10, W, H, WRAD, 30, fa(0x99000000));
		UiDraw.Gfx.rr(0, 0, W, H, WRAD, fa(alpha(0xFF0B0B10, menuOpacity)));
		UiDraw.Gfx.stroke(0, 0, W, H, WRAD, 1f, fa(0x26FFFFFF));

		UiDraw.Gfx.rr(SB, 14, 1, H - 28, 0.5f, fa(0x14FFFFFF));


		// sidebar (icons only)
		float scx = SB / 2f;
		UiDraw.Gfx.rrGrad(scx - 14, 14, 28, 28, 10, fa(C1), fa(C2), 3);
		UiDraw.Gfx.circle(scx, 28, 5.5f, fa(WHITE));
		UiDraw.Gfx.circle(scx, 28, 2.4f, fa(C2));
		for (int slot = 0; slot < 4; slot++) {
			int i = CAT_ORDER[slot];
			float cy = 64 + slot * 34, icx = scx, icy = cy + 15;
			if (catOn[i] > 0.01f) {
				UiDraw.Gfx.rr(scx - 17, cy, 34, 30, 10, fa(alpha(C1, 0.20f * catOn[i])));
				UiDraw.Gfx.stroke(scx - 17, cy, 34, 30, 10, 1f, fa(alpha(C1, 0.65f * catOn[i])));
			}
			int ic = fa(lerp(MUTED, WHITE, catOn[i]));
			if (i == 0) {
				UiDraw.Gfx.ringCircle(icx, icy, 5.2f, 1.2f, ic);
				for (int a = 0; a < 4; a++) {
					float ca = (float) Math.cos(a * Math.PI / 2), sa2 = (float) Math.sin(a * Math.PI / 2);
					UiDraw.Gfx.line(icx + ca * 2.5f, icy + sa2 * 2.5f, icx + ca * 7.2f, icy + sa2 * 7.2f, 1.1f, ic);
				}
			} else if (i == 1) {
				UiDraw.Gfx.stroke(icx - 7, icy - 4, 14, 8, 4, 1.2f, ic);
				UiDraw.Gfx.circle(icx, icy, 1.9f, ic);
			} else if (i == CAT_UTILS) {
				for (int r = 0; r < 3; r++) {
					UiDraw.Gfx.line(icx - 7, icy - 4.5f + r * 4.5f, icx + 7, icy - 4.5f + r * 4.5f, 1.2f, ic);
					UiDraw.Gfx.circle(icx - 4.5f + ((r * 5) % 9), icy - 4.5f + r * 4.5f, 1.9f, ic);
				}
			} else {
				UiDraw.Gfx.ringCircle(icx, icy, 3.2f, 1.5f, ic);
				for (int a = 0; a < 8; a++) {
					float ca = (float) Math.cos(a * Math.PI / 4), sa2 = (float) Math.sin(a * Math.PI / 4);
					UiDraw.Gfx.line(icx + ca * 3.8f, icy + sa2 * 3.8f, icx + ca * 5.8f, icy + sa2 * 5.8f, 1.7f, ic);
				}
			}
		}
		if (exitHover > 0.02f) {
			UiDraw.Gfx.rr(scx - 17, H - 44, 34, 30, 10, fa(alpha(0x14FFFFFF, exitHover * 2f)));
		}
		{
			int ec = fa(lerp(MUTED, WHITE, exitHover));
			UiDraw.Gfx.ringCircle(scx, H - 29, 5f, 1.2f, ec);
			UiDraw.Gfx.line(scx, H - 35, scx, H - 29, 1.4f, ec);
		}

		if (view == VIEW_LIST) {
			drawSearchShapes(ctx, time);
			for (Module m : modules) {
				if (m.visible) drawModuleShapes(m, cf, time);
			}
			if (!sliders.isEmpty()) drawSettingsShapes(cf, lmx, lmy);
		} else {
			drawSettingsShapes(cf, lmx, lmy);
		}

		for (Spark sp : sparks) {
			float a = 1f - sp.age / sp.life;
			UiDraw.Gfx.circle(sp.x, sp.y, sp.size * 0.5f * (0.6f + 0.4f * a), fa(alpha(C1, a)));
		}
		UiDraw.Gfx.end();

		// ---- text ----
		if (view == VIEW_LIST) {
			String shown = query.isEmpty() ? "Поиск" : query;
			int sc = query.isEmpty() ? MUTED : TEXT;
			txt(ctx, shown, CX + 28, 12 + 8.5f, 0.9f, sc);
			if (searchFocus && ((int) (time * 2f) % 2 == 0)) {
				txt(ctx, "|", CX + 28 + (query.isEmpty() ? 0 : tw(query, 0.9f) + 1f), 12 + 7.5f, 0.95f, TEXT);
			}
			for (Module m : modules) {
				if (m.visible) drawModuleText(ctx, m, cf);
			}
			if (!sliders.isEmpty()) drawSettingsText(ctx, cf);
			String hint = listening != null ? "Нажми клавишу  (Backspace - убрать, Esc - отмена)" : "ПКМ по функции - назначить клавишу";
			txt(ctx, hint, CX + 2, H - 10.5f, 0.62f, alpha(listening != null ? 0xFFFFD84A : MUTED, 0.85f));
		} else {
			drawSettingsText(ctx, cf);
		}

		ms.method_22909();
	}

	private static boolean inRect(double mx, double my, float x, float y, float w, float h) {
		return mx >= x && mx < x + w && my >= y && my < y + h;
	}

	private float gearX(Module m) {
		return m.x + 8 + tw(m.name, 0.95f) + 11;
	}

	private float gearY(Module m) {
		return m.y + 13;
	}

	private void drawSearchShapes(class_332 ctx, float time) {
		UiDraw.Gfx.rr(CX, 12, CW, 26, 9, fa(CARD_OFF));
		UiDraw.Gfx.stroke(CX, 12, CW, 26, 9, 1f, fa(searchFocus ? 0x55FFFFFF : BORDER));
		UiDraw.Gfx.ringCircle(CX + 15, 24.5f, 4.2f, 1.2f, fa(MUTED));
		UiDraw.Gfx.line(CX + 18.2f, 27.7f, CX + 21.5f, 31f, 1.3f, fa(MUTED));
	}


	private float appearOf(Module m) {
		return smooth((contentT - m.idx * 0.03f) / 0.3f);
	}

	private void drawModuleShapes(Module m, float cf0, float time) {
		float ap = appearOf(m);
		float cf = cf0 * ap;
		float pop = (m.rip >= 0f) ? (float) Math.sin(m.rip * Math.PI) * 1.2f : 0f;
		float x = m.x - pop, y = m.y - pop + (1f - ap) * 8f, w = m.w + pop * 2, h = m.h + pop * 2;

		UiDraw.Gfx.rr(x, y, w, h, 11, fa(alpha(CARD_OFF, cf)));
		UiDraw.Gfx.stroke(x, y, w, h, 11, 1f, fa(alpha(lerp(BORDER, alpha(C1, 0.55f), m.on), cf)));
		if (m.on > 0.01f) {
			UiDraw.Gfx.rr(x, y, w, h, 11, fa(alpha(C1, 0.10f * m.on * cf)));
		}
		if (m.hover > 0.02f) {
			UiDraw.Gfx.rr(x, y, w, h, 11, fa(alpha(0x12FFFFFF, m.hover * cf)));
		}

		float sx = x + w - 38, sy = y + (h - 14) / 2f;
		UiDraw.Gfx.rr(sx, sy, 28, 14, 7, fa(alpha(TRACK, cf)));
		if (m.on > 0.01f) {
			UiDraw.Gfx.shadow(sx, sy + 2, 28, 14, 7, 8, fa(alpha(C1, 0.45f * m.on * cf)));
			UiDraw.Gfx.fill(sx, sy, 28, 14, 7, fa(alpha(C1, m.on * cf)), fa(alpha(C2, m.on * cf)), 1, sx, sy, 28, 14);
		}
		float kx = sx + 7 + 14 * m.on;
		UiDraw.Gfx.circle(kx, sy + 7, 5, fa(alpha(WHITE, cf)));

		if (m.gearView >= 0) {
			float gx = gearX(m), gy = gearY(m) + (1f - ap) * 8f;
			int gc = fa(alpha(lerp(lerp(MUTED, 0xCCFFFFFF, m.on), WHITE, m.gearHover), cf));
			UiDraw.Gfx.ringCircle(gx, gy, 3.1f, 1.5f, gc);
			for (int a = 0; a < 8; a++) {
				float ca = (float) Math.cos(a * Math.PI / 4), sa = (float) Math.sin(a * Math.PI / 4);
				UiDraw.Gfx.line(gx + ca * 3.6f, gy + sa * 3.6f, gx + ca * 5.4f, gy + sa * 5.4f, 1.7f, gc);
			}
		}
	}

	private void drawModuleText(class_332 ctx, Module m, float cf0) {
		float ap = appearOf(m);
		float cf = cf0 * ap;
		float y0 = m.y + (1f - ap) * 8f;
		int nameCol = lerp(TEXT, WHITE, m.on);
		txt(ctx, m.name, m.x + 10, y0 + (tight ? 4.5f : compact ? 5f : 8f), 0.95f, alpha(nameCol, cf));
		Integer bk = PlayerGlowClient.binds.get(m.name);
		if (m == listening || (bk != null && bk > 0)) {
			String lab = m == listening ? "..." : "[" + PlayerGlowClient.keyLabel(bk) + "]";
			float lw = tw(lab, 0.72f);
			txt(ctx, lab, m.x + m.w - 46 - lw, y0 + (compact ? 6f : 9f), 0.72f,
					alpha(m == listening ? 0xFFFFD84A : lerp(MUTED, 0xFFD9CCFF, m.on), cf));
		}
		int dcol = lerp(MUTED, 0xDDFFFFFF, m.on * 0.6f);
		String[] lines = m.desc.split("\n");
		for (int i = 0; i < lines.length; i++) {
			txt(ctx, lines[i], m.x + 10, y0 + (tight ? 14f : compact ? 15.5f : 22f) + i * (tight ? 8.2f : compact ? 8.5f : 9f), 0.72f, alpha(dcol, cf));
		}
	}

	private void drawSettingsShapes(float cf, double lmx, double lmy) {
		if (view != VIEW_LIST) {
			UiDraw.Gfx.circle(CX + 11, 25, 11, fa(alpha(CARD_OFF, 1f + backHover)));
			UiDraw.Gfx.ringCircle(CX + 11, 25, 11, 1f, fa(BORDER));
			int bc = fa(lerp(MUTED, WHITE, backHover));
			UiDraw.Gfx.line(CX + 12.5f, 20.5f, CX + 8.5f, 25f, 1.5f, bc);
			UiDraw.Gfx.line(CX + 8.5f, 25f, CX + 12.5f, 29.5f, 1.5f, bc);
		}

		for (Toggle t : toggles) {
			UiDraw.Gfx.rr(t.x, t.y, t.w, t.h, 9, fa(alpha(CARD_OFF, cf)));
			UiDraw.Gfx.stroke(t.x, t.y, t.w, t.h, 9, 1f, fa(alpha(BORDER, cf)));
			if (t.hover > 0.02f) UiDraw.Gfx.rr(t.x, t.y, t.w, t.h, 9, fa(alpha(0x10FFFFFF, t.hover)));
			float sx = t.x + t.w - 38, sy = t.y + (t.h - 14) / 2f;
			UiDraw.Gfx.rr(sx, sy, 28, 14, 7, fa(alpha(TRACK, cf)));
			if (t.on > 0.01f) {
				UiDraw.Gfx.fill(sx, sy, 28, 14, 7, fa(alpha(C1, t.on * cf)), fa(alpha(C2, t.on * cf)), 1, sx, sy, 28, 14);
			}
			float kx = sx + 7 + 14 * t.on;
			UiDraw.Gfx.shadow(kx - 4.5f, sy + 3, 9, 9, 4.5f, 4, fa(alpha(0xFF000000, 0.35f * cf)));
			UiDraw.Gfx.circle(kx, sy + 7, 5, fa(alpha(WHITE, cf)));
		}
		if (swatches != null) {
			Swatches sw = swatches;
			UiDraw.Gfx.rr(sw.x, sw.y, sw.w, sw.h, 9, fa(alpha(CARD_OFF, cf)));
			UiDraw.Gfx.stroke(sw.x, sw.y, sw.w, sw.h, 9, 1f, fa(alpha(BORDER, cf)));
			int cur = sw.get.getAsInt();
			for (int i = 0; i < UiDraw.PALETTE.length; i++) {
				float cx = sw.cellX(i), cy = sw.y + sw.h / 2f;
				int rgb = UiDraw.PALETTE[i];
				UiDraw.Gfx.circle(cx, cy, 7, fa(alpha(0xFF000000 | rgb, cf)));
				if (rgb == cur) UiDraw.Gfx.ringCircle(cx, cy, 9.2f, 1.4f, fa(alpha(WHITE, cf)));
			}
		}
		for (Slider s : sliders) {
			UiDraw.Gfx.rr(s.x, s.y, s.w, s.h, 9, fa(alpha(CARD_OFF, cf)));
			UiDraw.Gfx.stroke(s.x, s.y, s.w, s.h, 9, 1f, fa(alpha(BORDER, cf)));
			if (s.hover > 0.02f) UiDraw.Gfx.rr(s.x, s.y, s.w, s.h, 9, fa(alpha(0x0CFFFFFF, s.hover)));
			double v = s.get.getAsDouble();
			float frac = (float) Math.max(0.0, Math.min(1.0, (v - s.min) / (s.max - s.min)));
			float tx0 = s.trackX(), tw0 = s.trackW(), ty0 = s.y + 24;
			if (s.rainbow) {
				UiDraw.Gfx.rainbow(tx0, ty0, tw0, 4);
			} else {
				UiDraw.Gfx.rr(tx0, ty0, tw0, 4, 2, fa(alpha(TRACK, cf)));
				if (tw0 * frac > 3f) {
					UiDraw.Gfx.fill(tx0, ty0, tw0 * frac, 4, 2, fa(C1), fa(C2), 1, tx0, ty0, tw0, 4);
				}
			}
			float kx = tx0 + tw0 * frac;
			UiDraw.Gfx.shadow(kx - 5, ty0 + 1, 10, 10, 5, 5, fa(alpha(0xFF000000, 0.4f * cf)));
			UiDraw.Gfx.circle(kx, ty0 + 2, 5.6f, fa(alpha(WHITE, cf)));
		}
	}

	private void drawSettingsText(class_332 ctx, float cf) {
		if (view != VIEW_LIST) txt(ctx, viewTitle, CX + 30, 19.5f, 1.1f, TEXT);
		for (Toggle t : toggles) {
			txt(ctx, t.label, t.x + 11, t.y + 8.5f, 0.9f, alpha(lerp(MUTED, WHITE, 0.4f + 0.6f * t.on), cf));
		}
		for (Slider s : sliders) {
			txt(ctx, s.label, s.x + 12, s.y + 8, 0.9f, alpha(TEXT, cf));
			String val = String.format(s.fmt, s.get.getAsDouble());
			txt(ctx, val, s.x + s.w - 12 - tw(val, 0.9f), s.y + 8, 0.9f, alpha(MUTED, cf));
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

	private void spawnSparks(float cx, float cy) {
		for (int i = 0; i < 9; i++) {
			Spark sp = new Spark();
			double a = rnd.nextDouble() * Math.PI * 2;
			float sp0 = 18f + rnd.nextFloat() * 30f;
			sp.x = cx;
			sp.y = cy;
			sp.vx = (float) Math.cos(a) * sp0;
			sp.vy = (float) Math.sin(a) * sp0;
			sp.age = 0f;
			sp.life = 0.6f + rnd.nextFloat() * 0.4f;
			sp.size = 2f + rnd.nextFloat() * 2f;
			sparks.add(sp);
		}
	}

	@Override
	public boolean method_25402(double mouseX, double mouseY, int button) {
		if (closing) return true;
		double lmx = (mouseX - tx) / ts, lmy = (mouseY - ty) / ts;

		if (lmx < 0 || lmy < 0 || lmx >= W || lmy >= H) {
			return super.method_25402(mouseX, mouseY, button);
		}
		if (button != 0 && button != 1) return true;
		Module wasListening = listening;
		listening = null;

		if (inRect(lmx, lmy, SB / 2f - 17, H - 44, 34, 30)) {
			this.method_25419();
			return true;
		}
		for (int slot = 0; slot < 4; slot++) {
			if (button == 0 && inRect(lmx, lmy, SB / 2f - 17, 64 + slot * 34, 34, 30)) {
				view = VIEW_LIST;
				setCat(CAT_ORDER[slot]);
				return true;
			}
		}

		if (view == VIEW_LIST) {
			if (inRect(lmx, lmy, CX, 12, CW, 26)) {
				searchFocus = true;
				return true;
			}
			searchFocus = false;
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
				boolean onGear = m.gearView >= 0 && Math.hypot(lmx - gearX(m), lmy - gearY(m)) <= 9;
				if (button == 1) {
					// right click = bind a hotkey to this function
					if (wasListening != m) listening = m;
					return true;
				}
				if (button == 0 && onGear) {
					setView(m.gearView);
					return true;
				}
				if (button == 0) {
					boolean now = !m.get.getAsBoolean();
					m.set.accept(now);
					if (now) {
						m.rip = 0f;
						spawnSparks(m.x + m.w / 2f, m.y + m.h / 2f);
					}
					return true;
				}
			}
		} else {
			if (button == 0 && Math.hypot(lmx - (CX + 11), lmy - 25) <= 12) {
				setView(VIEW_LIST);
				return true;
			}
			if (button == 0) {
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
