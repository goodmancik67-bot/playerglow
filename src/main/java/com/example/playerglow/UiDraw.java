package com.example.playerglow;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.class_10142;
import net.minecraft.class_1309;
import net.minecraft.class_2561;
import net.minecraft.class_2583;
import net.minecraft.class_286;
import net.minecraft.class_287;
import net.minecraft.class_289;
import net.minecraft.class_290;
import net.minecraft.class_293;
import net.minecraft.class_2960;
import net.minecraft.class_310;
import net.minecraft.class_327;
import net.minecraft.class_332;
import net.minecraft.class_4587;
import org.joml.Matrix4f;

public final class UiDraw {
	private UiDraw() {}

	// ---------- palette ----------
	public static final int C1 = 0xFF9B6CFF;      // blue
	public static final int C2 = 0xFF6B4DFF;      // red / pink
	public static final int WHITE = 0xFFFFFFFF;
	public static final int TEXT = 0xFFF2F4F8;
	public static final int MUTED = 0xFF8C919C;
	public static final int WIN_BG = 0xE00D0F13;
	public static final int CARD_OFF = 0x0DFFFFFF;
	public static final int BORDER = 0x16FFFFFF;
	public static final int TRACK = 0xFF23232E;

	public static final int[] PALETTE = {
			0x3A9BFF, 0x2EE6D6, 0x4ADE80, 0xF2C14E, 0xFB923C, 0xF43F5E, 0xA78BFA, 0xFFFFFF
	};

	public static final class_2583 FONT = class_2583.field_24360.method_27704(class_2960.method_60655("playerglow", "ui"));

	public static class_2561 fnt(String s) {
		return class_2561.method_43470(s).method_10862(FONT);
	}

	public static int alpha(int color, float mul) {
		int a = (color >> 24) & 255;
		a = Math.max(0, Math.min(255, Math.round(a * mul)));
		return (a << 24) | (color & 0xFFFFFF);
	}

	public static int lerp(int a, int b, float t) {
		t = Math.max(0f, Math.min(1f, t));
		int aa = (a >> 24) & 255, ar = (a >> 16) & 255, ag = (a >> 8) & 255, ab = a & 255;
		int ba = (b >> 24) & 255, br = (b >> 16) & 255, bg = (b >> 8) & 255, bb = b & 255;
		int oa = (int) (aa + (ba - aa) * t);
		int or = (int) (ar + (br - ar) * t);
		int og = (int) (ag + (bg - ag) * t);
		int ob = (int) (ab + (bb - ab) * t);
		return (oa << 24) | (or << 16) | (og << 8) | ob;
	}

	/** h in degrees 0..360, s and v in 0..1. Returns 0xRRGGBB. */
	public static int hsv(float h, float s, float v) {
		h = ((h % 360f) + 360f) % 360f;
		float c = v * s;
		float x = c * (1f - Math.abs((h / 60f) % 2f - 1f));
		float m = v - c;
		float r, g, b;
		if (h < 60) { r = c; g = x; b = 0; }
		else if (h < 120) { r = x; g = c; b = 0; }
		else if (h < 180) { r = 0; g = c; b = x; }
		else if (h < 240) { r = 0; g = x; b = c; }
		else if (h < 300) { r = x; g = 0; b = c; }
		else { r = c; g = 0; b = x; }
		int ri = Math.round((r + m) * 255), gi = Math.round((g + m) * 255), bi = Math.round((b + m) * 255);
		return (ri << 16) | (gi << 8) | bi;
	}

	public static float hueOf(int rgb) {
		float r = ((rgb >> 16) & 255) / 255f, g = ((rgb >> 8) & 255) / 255f, b = (rgb & 255) / 255f;
		float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
		float d = max - min;
		if (d < 0.001f) return 0f;
		float h;
		if (max == r) h = ((g - b) / d) % 6f;
		else if (max == g) h = (b - r) / d + 2f;
		else h = (r - g) / d + 4f;
		h *= 60f;
		return h < 0 ? h + 360f : h;
	}

	// ---------- text ----------

	/** Smooth text at any scale (uses the matrix stack, so it stays sharp). */
	public static void txt(class_332 c, class_327 tr, String s, float x, float y, float scale, int color) {
		if (((color >> 24) & 255) < 8) return;
		class_4587 ms = c.method_51448();
		ms.method_22903();
		ms.method_46416(x, y, 0f);
		ms.method_22905(scale, scale, 1f);
		c.method_51439(tr, fnt(s), 0, 0, color, false);
		ms.method_22909();
	}

	public static float width(class_327 tr, String s, float scale) {
		return tr.method_27525(fnt(s)) * scale;
	}

	// ---------- smooth anti-aliased 2D shapes (real triangles, not pixel fills) ----------

	public static final class Gfx {
		private Gfx() {}

		private static class_287 bb;
		private static Matrix4f mat;
		private static float feather = 0.5f;

		public static float feather() {
			return feather;
		}

		public static void begin(class_332 c, float scale) {
			c.method_51452();
			mat = new Matrix4f(c.method_51448().method_23760().method_23761());
			double gs = class_310.method_1551().method_22683().method_4495();
			feather = (float) (1.0 / (gs * Math.max(0.1f, scale)));
			bb = null;
		}

		public static void end() {
			if (bb == null) return;
			RenderSystem.setShader(class_10142.field_53876);
			RenderSystem.enableBlend();
			RenderSystem.defaultBlendFunc();
			RenderSystem.disableDepthTest();
			RenderSystem.disableCull();
			class_286.method_43433(bb.method_60800());
			RenderSystem.enableCull();
			RenderSystem.enableDepthTest();
			bb = null;
		}

		private static void v(float x, float y, int argb) {
			if (bb == null) {
				bb = class_289.method_1348().method_60827(class_293.class_5596.field_27379, class_290.field_1576);
			}
			bb.method_22918(mat, x, y, 0f).method_1336((argb >> 16) & 255, (argb >> 8) & 255, argb & 255, (argb >>> 24) & 255);
		}

		private static void tri(float x1, float y1, int c1, float x2, float y2, int c2, float x3, float y3, int c3) {
			v(x1, y1, c1);
			v(x2, y2, c2);
			v(x3, y3, c3);
		}

		private static void quadStrip(float ax, float ay, int ac, float bx, float by, int bc,
				float cx, float cy, int cc, float dx, float dy, int dc) {
			tri(ax, ay, ac, bx, by, bc, cx, cy, cc);
			tri(ax, ay, ac, cx, cy, cc, dx, dy, dc);
		}

		private static int segs(float r) {
			return r > 10f ? 10 : r > 4f ? 7 : 5;
		}

		/** Points of a rounded rect grown by off (clockwise, y down). */
		private static float[] ring(float x, float y, float w, float h, float r, float off, int n) {
			r = Math.max(0f, Math.min(r, Math.min(w, h) / 2f));
			float rr = Math.max(0.01f, r + off);
			float[] p = new float[(n + 1) * 8];
			float[][] ctr = {{x + r, y + r}, {x + w - r, y + r}, {x + w - r, y + h - r}, {x + r, y + h - r}};
			float[] start = {(float) Math.PI, (float) (Math.PI * 1.5), 0f, (float) (Math.PI * 0.5)};
			int k = 0;
			for (int c = 0; c < 4; c++) {
				for (int i = 0; i <= n; i++) {
					float a = start[c] + (float) (Math.PI / 2 * i / n);
					p[k++] = ctr[c][0] + (float) Math.cos(a) * rr;
					p[k++] = ctr[c][1] + (float) Math.sin(a) * rr;
				}
			}
			return p;
		}

		/** gradient: mode 0 solid(c0), 1 horizontal, 2 vertical, 3 diagonal over the box g*. */
		private static int colorAt(float px, float py, int c0, int c1, int mode, float gx, float gy, float gw, float gh) {
			if (mode == 0) return c0;
			float t;
			if (mode == 1) t = (px - gx) / gw;
			else if (mode == 2) t = (py - gy) / gh;
			else t = ((px - gx) / gw + (py - gy) / gh) * 0.5f;
			return lerp(c0, c1, t);
		}

		public static void fill(float x, float y, float w, float h, float r, int c0, int c1, int mode,
				float gx, float gy, float gw, float gh) {
			if (w <= 0 || h <= 0) return;
			int n = segs(r);
			float[] in = ring(x, y, w, h, r, -feather * 0.5f, n);
			float[] out = ring(x, y, w, h, r, feather * 0.5f, n);
			float cx = x + w / 2f, cy = y + h / 2f;
			int cc = colorAt(cx, cy, c0, c1, mode, gx, gy, gw, gh);
			int cnt = in.length / 2;
			for (int i = 0; i < cnt; i++) {
				int j = (i + 1) % cnt;
				int ci = colorAt(in[i * 2], in[i * 2 + 1], c0, c1, mode, gx, gy, gw, gh);
				int cj = colorAt(in[j * 2], in[j * 2 + 1], c0, c1, mode, gx, gy, gw, gh);
				tri(cx, cy, cc, in[i * 2], in[i * 2 + 1], ci, in[j * 2], in[j * 2 + 1], cj);
				quadStrip(in[i * 2], in[i * 2 + 1], ci, out[i * 2], out[i * 2 + 1], alpha(ci, 0f),
						out[j * 2], out[j * 2 + 1], alpha(cj, 0f), in[j * 2], in[j * 2 + 1], cj);
			}
		}

		public static void rr(float x, float y, float w, float h, float r, int color) {
			fill(x, y, w, h, r, color, color, 0, x, y, w, h);
		}

		public static void rrGrad(float x, float y, float w, float h, float r, int c0, int c1, int mode) {
			fill(x, y, w, h, r, c0, c1, mode, x, y, w, h);
		}

		public static void circle(float cx, float cy, float rad, int color) {
			rr(cx - rad, cy - rad, rad * 2, rad * 2, rad, color);
		}

		public static void stroke(float x, float y, float w, float h, float r, float lw, int color) {
			int n = segs(r);
			float[][] rg = {
					ring(x, y, w, h, r, -lw / 2f - feather, n),
					ring(x, y, w, h, r, -lw / 2f, n),
					ring(x, y, w, h, r, lw / 2f, n),
					ring(x, y, w, h, r, lw / 2f + feather, n)};
			int[] col = {alpha(color, 0f), color, color, alpha(color, 0f)};
			int cnt = rg[0].length / 2;
			for (int s = 0; s < 3; s++) {
				for (int i = 0; i < cnt; i++) {
					int j = (i + 1) % cnt;
					quadStrip(rg[s][i * 2], rg[s][i * 2 + 1], col[s],
							rg[s + 1][i * 2], rg[s + 1][i * 2 + 1], col[s + 1],
							rg[s + 1][j * 2], rg[s + 1][j * 2 + 1], col[s + 1],
							rg[s][j * 2], rg[s][j * 2 + 1], col[s]);
				}
			}
		}

		public static void ringCircle(float cx, float cy, float rad, float lw, int color) {
			stroke(cx - rad, cy - rad, rad * 2, rad * 2, rad, lw, color);
		}

		/** Soft shadow / glow under a rounded rect. */
		public static void shadow(float x, float y, float w, float h, float r, float blur, int color) {
			int n = segs(r + blur);
			float[][] rg = {
					ring(x, y, w, h, r, -blur * 0.45f, n),
					ring(x, y, w, h, r, 0f, n),
					ring(x, y, w, h, r, blur, n)};
			int[] col = {color, alpha(color, 0.42f), alpha(color, 0f)};
			float cx = x + w / 2f, cy = y + h / 2f;
			int cnt = rg[0].length / 2;
			for (int i = 0; i < cnt; i++) {
				int j = (i + 1) % cnt;
				tri(cx, cy, col[0], rg[0][i * 2], rg[0][i * 2 + 1], col[0], rg[0][j * 2], rg[0][j * 2 + 1], col[0]);
				for (int s = 0; s < 2; s++) {
					quadStrip(rg[s][i * 2], rg[s][i * 2 + 1], col[s],
							rg[s + 1][i * 2], rg[s + 1][i * 2 + 1], col[s + 1],
							rg[s + 1][j * 2], rg[s + 1][j * 2 + 1], col[s + 1],
							rg[s][j * 2], rg[s][j * 2 + 1], col[s]);
				}
			}
		}

		public static void line(float x1, float y1, float x2, float y2, float wd, int color) {
			float dx = x2 - x1, dy = y2 - y1;
			float len = (float) Math.sqrt(dx * dx + dy * dy);
			if (len < 0.001f) return;
			float nx = -dy / len, ny = dx / len;
			float h = wd / 2f, f = feather;
			int tr = alpha(color, 0f);
			quadStrip(x1 + nx * (h + f), y1 + ny * (h + f), tr, x1 + nx * h, y1 + ny * h, color,
					x2 + nx * h, y2 + ny * h, color, x2 + nx * (h + f), y2 + ny * (h + f), tr);
			quadStrip(x1 + nx * h, y1 + ny * h, color, x1 - nx * h, y1 - ny * h, color,
					x2 - nx * h, y2 - ny * h, color, x2 + nx * h, y2 + ny * h, color);
			quadStrip(x1 - nx * h, y1 - ny * h, color, x1 - nx * (h + f), y1 - ny * (h + f), tr,
					x2 - nx * (h + f), y2 - ny * (h + f), tr, x2 - nx * h, y2 - ny * h, color);
		}

		/** Horizontal rainbow bar (hue slider). */
		public static void rainbow(float x, float y, float w, float h) {
			int n = 36;
			for (int i = 0; i < n; i++) {
				float x0 = x + w * i / n, x1 = x + w * (i + 1) / n;
				int c0 = 0xFF000000 | hsv(360f * i / n, 0.75f, 1f);
				int c1 = 0xFF000000 | hsv(360f * (i + 1) / n, 0.75f, 1f);
				quadStrip(x0, y, c0, x1, y, c1, x1, y + h, c1, x0, y + h, c0);
			}
		}

		public static void snowflake(float cx, float cy, float size, float rot, int color) {
			float lw = Math.max(0.5f, size * 0.16f);
			for (int k = 0; k < 3; k++) {
				float a = rot + (float) (k * Math.PI / 3);
				float ca = (float) Math.cos(a), sa = (float) Math.sin(a);
				line(cx - ca * size, cy - sa * size, cx + ca * size, cy + sa * size, lw, color);
			}
			for (int k = 0; k < 6; k++) {
				float a = rot + (float) (k * Math.PI / 3);
				float bx = cx + (float) Math.cos(a) * size * 0.58f, by = cy + (float) Math.sin(a) * size * 0.58f;
				for (int sgn = -1; sgn <= 1; sgn += 2) {
					float b = a + sgn * 0.95f;
					line(bx, by, bx + (float) Math.cos(b) * size * 0.34f, by + (float) Math.sin(b) * size * 0.34f,
							lw * 0.85f, color);
				}
			}
		}
	}

	// ---------- HUD: target / hit marker / info ----------

	private static class_1309 lastHit = null;
	private static long lastHitNanos = 0L;
	private static float shownHealth = 0f;

	public static void noteHit(class_1309 e) {
		if (e != lastHit) {
			lastHit = e;
			shownHealth = e.method_6032();
		}
		lastHitNanos = System.nanoTime();
	}

	public static void drawTargetHud(class_332 c) {
		class_310 mc = class_310.method_1551();
		if (!PlayerGlowClient.targetHud || lastHit == null || mc.field_1724 == null) return;
		float age = (System.nanoTime() - lastHitNanos) / 1_000_000_000f;
		if (age > 2.0f) return;
		float a = Math.min(1f, age / 0.15f) * Math.min(1f, (2.0f - age) / 0.35f);

		class_327 tr = mc.field_1772;
		shownHealth += (lastHit.method_6032() - shownHealth) * 0.12f;
		float w = 124f, h = 36f;
		float x = c.method_51421() / 2f + 24f;
		float y = c.method_51443() / 2f + 18f + (1f - a) * 6f;

		Gfx.begin(c, 1f);
		Gfx.shadow(x, y + 2, w, h, 9, 10, alpha(0xFF000000, 0.45f * a));
		Gfx.rr(x, y, w, h, 9, alpha(WIN_BG, a));
		Gfx.stroke(x, y, w, h, 9, 1f, alpha(BORDER, a));
		float max = Math.max(1f, lastHit.method_6063());
		float frac = Math.max(0f, Math.min(1f, shownHealth / max));
		float bx = x + 10, by = y + 24, bw = w - 20;
		Gfx.rr(bx, by, bw, 5, 2.5f, alpha(TRACK, a));
		if (bw * frac > 3f) Gfx.fill(bx, by, bw * frac, 5, 2.5f, alpha(C1, a), alpha(C2, a), 1, bx, by, bw, 5);
		Gfx.end();

		String name = lastHit.method_5477().getString();
		if (name.length() > 14) name = name.substring(0, 14);
		txt(c, tr, name, x + 10, y + 8, 0.95f, alpha(TEXT, a));
		String hp = String.format("%.1f", Math.max(0f, lastHit.method_6032()));
		txt(c, tr, hp, x + w - 10 - width(tr, hp, 0.95f), y + 8, 0.95f, alpha(WHITE, a));
	}

	public static void drawHitMarker(class_332 c) {
		if (!PlayerGlowClient.hitMarker || lastHitNanos == 0L) return;
		float t = (System.nanoTime() - lastHitNanos) / 1_000_000_000f / 0.4f;
		if (t >= 1f) return;
		float cx = c.method_51421() / 2f;
		float cy = c.method_51443() / 2f;
		float gap = 3.5f + t * 4f, len = 4.5f;
		int col = alpha(lerp(WHITE, C2, t), 1f - t);
		Gfx.begin(c, 1f);
		for (int sx = -1; sx <= 1; sx += 2) {
			for (int sy = -1; sy <= 1; sy += 2) {
				Gfx.line(cx + sx * gap, cy + sy * gap, cx + sx * (gap + len), cy + sy * (gap + len), 1.3f, col);
			}
		}
		Gfx.end();
	}

	public static void drawInfoHud(class_332 c) {
		class_310 mc = class_310.method_1551();
		if (!PlayerGlowClient.infoHud || mc.field_1724 == null) return;
		class_327 tr = mc.field_1772;
		String l1 = "FPS  " + mc.method_47599();
		String l2 = String.format("XYZ  %.0f  %.0f  %.0f", mc.field_1724.method_23317(), mc.field_1724.method_23318(), mc.field_1724.method_23321());
		String l3 = "Facing  " + mc.field_1724.method_5735().method_15434();
		float tw = Math.max(width(tr, l1, 0.95f), Math.max(width(tr, l2, 0.95f), width(tr, l3, 0.95f)));
		float w = tw + 20f, h = 48f, x = 8f, y = 8f;
		Gfx.begin(c, 1f);
		Gfx.shadow(x, y + 2, w, h, 9, 10, alpha(0xFF000000, 0.4f));
		Gfx.rr(x, y, w, h, 9, WIN_BG);
		Gfx.stroke(x, y, w, h, 9, 1f, BORDER);
		Gfx.rrGrad(x + 6, y + 9, 2.2f, h - 18, 1.1f, C1, C2, 2);
		Gfx.end();
		txt(c, tr, l1, x + 14, y + 8, 0.95f, TEXT);
		txt(c, tr, l2, x + 14, y + 21, 0.95f, MUTED);
		txt(c, tr, l3, x + 14, y + 34, 0.95f, MUTED);
	}

	// ---------- 3D helpers ----------

	public static void vtx(class_287 bb, Matrix4f m, float x, float y, float z, int r, int g, int b, int a) {
		bb.method_22918(m, x, y, z).method_1336(r, g, b, a);
	}

	public static void quad(class_287 bb, Matrix4f m,
			float x1, float y1, float z1, float x2, float y2, float z2,
			float x3, float y3, float z3, float x4, float y4, float z4,
			int r, int g, int b, int a) {
		vtx(bb, m, x1, y1, z1, r, g, b, a);
		vtx(bb, m, x2, y2, z2, r, g, b, a);
		vtx(bb, m, x3, y3, z3, r, g, b, a);
		vtx(bb, m, x4, y4, z4, r, g, b, a);
	}

	public static void cuboid(class_287 bb, Matrix4f m,
			float x1, float y1, float z1, float x2, float y2, float z2,
			int r, int g, int b, int a) {
		quad(bb, m, x1, y1, z1, x2, y1, z1, x2, y2, z1, x1, y2, z1, r, g, b, a);
		quad(bb, m, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, r, g, b, a);
		quad(bb, m, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, r, g, b, a);
		quad(bb, m, x2, y1, z1, x2, y1, z2, x2, y2, z2, x2, y2, z1, r, g, b, a);
		quad(bb, m, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, r, g, b, a);
		quad(bb, m, x1, y2, z1, x2, y2, z1, x2, y2, z2, x1, y2, z2, r, g, b, a);
	}

	/** One glowing elongated crystal (flat bipyramid), spinning around its axis and tilted. */
	public static void crystal(class_287 bb, Matrix4f m, float cx, float cy, float cz,
			float len, float wid, float spin, float tilt, float tiltDir, int rgb, int a, boolean shaded) {
		float wz = wid * 0.55f;
		float[][] v = {
				{ 0f, len, 0f }, { 0f, -len, 0f },
				{ wid, 0f, 0f }, { 0f, 0f, wz }, { -wid, 0f, 0f }, { 0f, 0f, -wz } };
		float cs = (float) Math.cos(spin), sn = (float) Math.sin(spin);
		float ct = (float) Math.cos(tilt), st = (float) Math.sin(tilt);
		float cd = (float) Math.cos(tiltDir), sd = (float) Math.sin(tiltDir);
		float[][] p = new float[6][3];
		for (int i = 0; i < 6; i++) {
			float x = v[i][0], y = v[i][1], z = v[i][2];
			float x1 = x * cs + z * sn, z1 = -x * sn + z * cs; // spin around Y
			float y2 = y * ct - z1 * st, z2 = y * st + z1 * ct; // tilt around X
			float x3 = x1 * cd + z2 * sd, z3 = -x1 * sd + z2 * cd; // turn around Y
			p[i][0] = cx + x3;
			p[i][1] = cy + y2;
			p[i][2] = cz + z3;
		}
		int r0 = (rgb >> 16) & 255, g0 = (rgb >> 8) & 255, b0 = rgb & 255;
		float[] shade = { 1.0f, 0.88f, 0.78f, 0.92f, 0.82f, 0.7f, 0.76f, 0.86f };
		for (int f = 0; f < 8; f++) {
			int apex = f < 4 ? 0 : 1;
			int e0 = 2 + (f % 4), e1 = 2 + ((f + 1) % 4);
			float sh = shaded ? shade[f] : 1f;
			int r = Math.min(255, Math.round(r0 * sh + (shaded ? 22 : 0)));
			int g = Math.min(255, Math.round(g0 * sh + (shaded ? 22 : 0)));
			int b = Math.min(255, Math.round(b0 * sh + (shaded ? 22 : 0)));
			quad(bb, m, p[apex][0], p[apex][1], p[apex][2], p[e0][0], p[e0][1], p[e0][2],
					p[e1][0], p[e1][1], p[e1][2], p[e1][0], p[e1][1], p[e1][2], r, g, b, a);
		}
	}

	/** ESP Arrows: small glowing petals around the crosshair pointing toward players/mobs. */
	public static void drawEspArrows(class_332 c) {
		if (!PlayerGlowClient.espArrows) return;
		class_310 mc = class_310.method_1551();
		if (mc.field_1724 == null || mc.field_1687 == null || mc.field_1690.field_1842) return;
		float cx = c.method_51421() / 2f, cy = c.method_51443() / 2f;
		int rgb = PlayerGlowClient.arrowColor & 0xFFFFFF;
		float al = PlayerGlowClient.arrowAlpha;
		float pyaw = mc.field_1724.method_36454();
		double px = mc.field_1724.method_23317(), pz = mc.field_1724.method_23321();
		double t = System.nanoTime() / 1_000_000_000.0;
		Gfx.begin(c, 1f);
		int shown = 0;
		for (net.minecraft.class_1297 e : mc.field_1687.method_18112()) {
			if (shown >= 24) break;
			if (!(e instanceof class_1309) || e == mc.field_1724 || !e.method_5805() || e.method_7325()) continue;
			boolean pl = e instanceof net.minecraft.class_1657;
			if (pl ? !PlayerGlowClient.arrowPlayers : !PlayerGlowClient.arrowMobs) continue;
			double dx = e.method_23317() - px, dz = e.method_23321() - pz;
			double dist = Math.sqrt(dx * dx + dz * dz);
			if (dist < 1.0 || dist > 64.0) continue;
			double ey = Math.toDegrees(Math.atan2(dz, dx)) - 90.0;
			double rel = Math.toRadians(net.minecraft.class_3532.method_15338(ey - pyaw));
			float ux = (float) Math.sin(rel), uy = (float) -Math.cos(rel);
			float rad = 26f + 2f * (float) Math.sin(t * 2.2 + shown);
			float bx = cx + ux * rad, by = cy + uy * rad;
			float near = (float) Math.max(0.55, 1.0 - dist / 80.0);
			float a = al * near;
			Gfx.circle(bx + ux * 2f, by + uy * 2f, 7f, alpha(0xFF000000 | rgb, 0.10f * a));
			Gfx.circle(bx + ux * 2f, by + uy * 2f, 4.8f, alpha(0xFF000000 | rgb, 0.18f * a));
			float[] rr = { 3.0f, 2.7f, 2.2f, 1.6f, 0.9f };
			for (int k = 0; k < rr.length; k++) {
				float d = k * 1.5f;
				Gfx.circle(bx + ux * d, by + uy * d, rr[k], alpha(0xFF000000 | rgb, 0.95f * a));
			}
			Gfx.circle(bx, by, 1.2f, alpha(0xFFFFFFFF, 0.9f * a));
			shown++;
		}
		Gfx.end();
	}

	/** Translucent 3D box with solid edges. */
	public static void espBox(class_287 bb, Matrix4f m,
			float x1, float y1, float z1, float x2, float y2, float z2,
			int rgb, float alpha, float t) {
		int r = (rgb >> 16) & 255, g = (rgb >> 8) & 255, b = rgb & 255;
		int fill = Math.round(255 * alpha * 0.18f);
		int edge = Math.round(255 * alpha);
		cuboid(bb, m, x1, y1, z1, x2, y2, z2, r, g, b, fill);
		for (int iy = 0; iy < 2; iy++) {
			float y = iy == 0 ? y1 : y2;
			for (int iz = 0; iz < 2; iz++) {
				float z = iz == 0 ? z1 : z2;
				cuboid(bb, m, x1 - t, y - t, z - t, x2 + t, y + t, z + t, r, g, b, edge);
			}
		}
		for (int ix = 0; ix < 2; ix++) {
			float x = ix == 0 ? x1 : x2;
			for (int iz = 0; iz < 2; iz++) {
				float z = iz == 0 ? z1 : z2;
				cuboid(bb, m, x - t, y1 - t, z - t, x + t, y2 + t, z + t, r, g, b, edge);
			}
		}
		for (int ix = 0; ix < 2; ix++) {
			float x = ix == 0 ? x1 : x2;
			for (int iy = 0; iy < 2; iy++) {
				float y = iy == 0 ? y1 : y2;
				cuboid(bb, m, x - t, y - t, z1 - t, x + t, y + t, z2 + t, r, g, b, edge);
			}
		}
	}

	/** Conical straw hat: curved cone, woven shading, dark rim band and a small top knob. */
	public static void chinaHat(class_287 bb, Matrix4f m,
			float cx, float by, float cz, float radius, float spin, int rgb, float alpha) {
		final int rings = 7, seg = 30;
		float height = radius * 0.62f;
		int a = Math.round(255 * alpha);
		int br = (rgb >> 16) & 255, bg = (rgb >> 8) & 255, bbl = rgb & 255;

		for (int i = 0; i < rings; i++) {
			float t0 = i / (float) rings, t1 = (i + 1) / (float) rings;
			float r0 = radius * t0, r1 = radius * t1;
			float y0 = by + height * (float) Math.pow(1.0 - t0, 1.35);
			float y1 = by + height * (float) Math.pow(1.0 - t1, 1.35);
			for (int j = 0; j < seg; j++) {
				float a0 = spin + (float) (j * Math.PI * 2 / seg);
				float a1 = spin + (float) ((j + 1) * Math.PI * 2 / seg);
				float mid = (a0 + a1) * 0.5f;
				float light = 0.5f + 0.5f * (float) Math.cos(mid - 0.9f);
				float shade = 0.60f + 0.40f * light;
				if ((i & 1) == 0) shade *= 0.93f;
				if ((j & 1) == 0) shade *= 0.96f;
				int r = Math.min(255, Math.round(br * shade));
				int g = Math.min(255, Math.round(bg * shade));
				int b = Math.min(255, Math.round(bbl * shade));
				quad(bb, m,
						cx + (float) Math.cos(a0) * r0, y0, cz + (float) Math.sin(a0) * r0,
						cx + (float) Math.cos(a1) * r0, y0, cz + (float) Math.sin(a1) * r0,
						cx + (float) Math.cos(a1) * r1, y1, cz + (float) Math.sin(a1) * r1,
						cx + (float) Math.cos(a0) * r1, y1, cz + (float) Math.sin(a0) * r1,
						r, g, b, a);
			}
		}

		// dark rim band
		float bandH = 0.05f;
		int dr = Math.round(br * 0.55f), dg = Math.round(bg * 0.55f), db = Math.round(bbl * 0.55f);
		for (int j = 0; j < seg; j++) {
			float a0 = spin + (float) (j * Math.PI * 2 / seg);
			float a1 = spin + (float) ((j + 1) * Math.PI * 2 / seg);
			quad(bb, m,
					cx + (float) Math.cos(a0) * radius, by, cz + (float) Math.sin(a0) * radius,
					cx + (float) Math.cos(a1) * radius, by, cz + (float) Math.sin(a1) * radius,
					cx + (float) Math.cos(a1) * radius, by - bandH, cz + (float) Math.sin(a1) * radius,
					cx + (float) Math.cos(a0) * radius, by - bandH, cz + (float) Math.sin(a0) * radius,
					dr, dg, db, a);
		}

		// top knob
		float kr = radius * 0.10f, kh = radius * 0.16f;
		float ty = by + height;
		int kr8 = Math.min(255, br + 40), kg8 = Math.min(255, bg + 40), kb8 = Math.min(255, bbl + 40);
		for (int j = 0; j < 10; j++) {
			float a0 = spin + (float) (j * Math.PI * 2 / 10);
			float a1 = spin + (float) ((j + 1) * Math.PI * 2 / 10);
			quad(bb, m,
					cx, ty + kh, cz,
					cx, ty + kh, cz,
					cx + (float) Math.cos(a1) * kr, ty, cz + (float) Math.sin(a1) * kr,
					cx + (float) Math.cos(a0) * kr, ty, cz + (float) Math.sin(a0) * kr,
					kr8, kg8, kb8, a);
		}
	}
}
