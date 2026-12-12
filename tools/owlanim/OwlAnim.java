import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

import allMains.CPBase;
import allMains.CirclePack;
import geometry.CircleSimple;
import geometry.HyperbolicMath;
import input.CommandStrParser;
import packing.PackData;

/**
 * Frame generator for the CirclePack "owl" animation (packings/Owl.p).
 *
 * Three acts:
 *
 *  1. SPHERE.  'max_pack' Owl.p in H; in the euclidean picture of that maximal
 *     packing every boundary circle is a horocycle internally tangent to |z|=1.
 *     So the complementary disc |z|>1 is one more circle of the same packing --
 *     circle b -- and owl+b is a genuine circle packing of the SPHERE for the
 *     closed complex.  Spherical packings are rigid up to Moebius, so the whole
 *     family "b of a prescribed size" is nothing but the dilation z -> lambda*z:
 *
 *         cos(rho_b) = (lambda^2 - 1)/(lambda^2 + 1).
 *
 *     The act runs lambda down from 1.15 (b a little smaller than a hemisphere,
 *     owl wrapped past the equator, nothing legible but the eyes) to 0.03 (owl
 *     in a cap so small it is euclidean to within a part in 10^3), the camera
 *     zooming in to hold the owl's cap in frame.  A disc automorphism keeps the
 *     eyes toward the viewer at the start and relaxes to the alpha-centred
 *     normalization by the end, so the hand-off to act 2 is seamless.
 *
 *  2. SHAPE.   b is dropped and the boundary circles -- infinite hyperbolic
 *     radius in the max packing -- are drawn in to Owl.p's own prescribed
 *     radii, repacking every step.  The owl grows out of the round disc.
 *     Interpolation is in s = exp(-h): s = sigma * s_owl, sigma: 0 -> 1.
 *
 *  3. WING.    the right wing's boundary radii are pushed past Owl.p's values
 *     -- upper edge smaller, lower edge larger -- which curls that wing up into
 *     the pose the splash screen uses.
 *
 * Projection is CirclePack's own (SphericalMath): z |-> (2x,2y,1-|z|^2)/(1+|z|^2),
 * so the origin is the NORTH pole, facing the camera.  The euclidean circle
 * |z-a|=r becomes the cap with unit axis m = (2a.x, 2a.y, 1-k)/|n| and
 * cos(rho) = (1+k)/|n|, where k = |a|^2-r^2 and |n| = sqrt(4|a|^2+(k-1)^2).
 *
 * Usage:  java OwlAnim <mode> <outdir> [canvas px] [path to Owl.p]
 *            render    the full run, one PNG per frame
 *            turn      the same, opening on the far side (sideways turn)
 *            wave      the same, b starting small, rolling top-over-bottom,
 *                      ending with the owl waving
 *            waveloop  one seamless flap of the wing, on transparency -- the
 *                      splash screen's animation
 *            stills    single high-resolution frames, on transparency
 *            start / back / grid3 / wing / norm   parameter sweeps for tuning
 */
public class OwlAnim {

	// Owl.p is stored in the standard normalization: alpha=8 at 0, gamma=26 up.
	static final int EYE_R = 21, EYE_L = 22, GAMMA = 26;

	// the right wing's boundary chain, outward: upper edge / lower edge / tip
	static final int[] WING_TOP = { 41, 44, 45, 50, 51 };
	static final int[] WING_BOT = { 43, 47, 53 };

	// ---- the run ----
	static final int HOLD0 = 12, SPHERE = 62, HOLD1 = 6, SHAPE = 48, HOLD2 = 12, WING = 26, HOLD3 = 34;
	// the optional opening: look at the far side of the sphere, then turn to the face
	static final int HOLDB = 14, TURN = 46;
	static final double LAM_BACK = 1.45; // b small enough that the owl fringes the rim
	// third cut ('wave'): b starts small enough to pass for an ordinary circle of
	// the packing, the sphere rolls top-over-bottom, and the owl waves at the end
	static final double LAM0_W = 2.40, T0_W = 0.45;
	static final int HOLDB_W = 12, TURN_W = 48, SPHERE_W = 76;
	static final double LAM0 = 1.15;  // opening: b a little smaller than a hemisphere
	static final double LAM1 = 0.030; // closing: owl in an essentially euclidean cap
	static final double T0 = 0.30;    // how far the eyes are pulled to the front at the start
	static final double LIFT = 0.22;  // final wing lift
	static final double SIG0 = 0.02;  // "still a max packing" end of the shape morph
	// lift keyframes of the wave, and the frames spent reaching each
	static final double[] WAVE_KEY = { LIFT, 0.03, LIFT, 0.03, LIFT, 0.0 };
	static final int[] WAVE_LEN = { 22, 11, 11, 11, 11, 16 };
	static final int WAVE_LOOP = 28; // frames in one flap of the splash-screen loop

	// act 1's opening, and the cross-fade points along it.  The defaults are the
	// first two cuts; 'wave' overrides them (see main) because it starts with a
	// far smaller b and so travels a much longer stretch of the family.
	static double lamStart = LAM0, tStart = T0;
	static double ballFadeA = 0.10, ballFadeB = 0.26;
	static double bFadeA = 0.34, bFadeB = 0.60;
	static double tFadeA = 0.08, tFadeB = 0.62;
	static int sphereFrames = SPHERE;

	static PackData pack;
	static int N;
	static double[] ex, ey, er; // euclidean plane picture of the current packing
	static double[] sOwl;       // Owl.p's own boundary s-radii, s = exp(-h)
	static boolean[] bdry;

	// ======================= packing =======================

	static void cmd(String s) {
		CommandStrParser.jexecute(pack, s);
	}

	static void boot(String owlFile) {
		new CirclePack(0);
		pack = CPBase.packings[0];
		cmd("Read " + owlFile);
		N = pack.nodeCount;
		sOwl = new double[N + 1];
		bdry = new boolean[N + 1];
		for (int v = 1; v <= N; v++) {
			bdry[v] = pack.isBdry(v);
			if (bdry[v])
				sOwl[v] = Math.sqrt(Math.max(0, 1.0 - pack.getRadius(v)));
		}
		maxPack();
	}

	static void maxPack() {
		cmd("max_pack");
		grabEuclid();
	}

	/** euclidean picture of the current hyperbolic packing, rotated upright */
	static void grabEuclid() {
		ex = new double[N + 1];
		ey = new double[N + 1];
		er = new double[N + 1];
		for (int v = 1; v <= N; v++) {
			CircleSimple cs = HyperbolicMath.h_to_e_data(pack.getCenter(v), pack.getRadius(v));
			ex[v] = cs.center.x;
			ey[v] = cs.center.y;
			er[v] = cs.rad;
		}
		double rot = Math.PI / 2 - Math.atan2(ey[GAMMA], ex[GAMMA]);
		double c = Math.cos(rot), s = Math.sin(rot);
		for (int v = 1; v <= N; v++) {
			double x = ex[v], y = ey[v];
			ex[v] = c * x - s * y;
			ey[v] = s * x + c * y;
		}
	}

	/** +1 grows the circle, -1 shrinks it (in hyperbolic radius) */
	static double wingWeight(int v) {
		for (int t : WING_TOP) if (t == v) return -1;
		for (int t : WING_BOT) if (t == v) return +1;
		return 0;
	}

	/**
	 * Prescribe every boundary radius, repack, lay out, refresh the picture.
	 * Radii are moved in h = -log(s), which keeps s strictly inside (0,1) --
	 * driving s itself toward 1 degenerates circles and wrecks the layout.
	 * sigma=0 is the max packing; sigma=1, lift=0 is Owl.p itself.
	 */
	static void setShape(double sigma, double lift) {
		for (int v = 1; v <= N; v++) {
			if (!bdry[v])
				continue;
			double h = -Math.log(sOwl[v]) * Math.exp(wingWeight(v) * lift);
			double sv = sigma * Math.exp(-h);
			pack.setRadius(v, 1.0 - sv * sv);
		}
		cmd("repack");
		cmd("layout");
		grabEuclid();
	}

	// ======================= moebius =======================

	static double[] circ3(double x1, double y1, double x2, double y2, double x3, double y3) {
		double a = x1 - x2, b = y1 - y2, c = x1 - x3, d = y1 - y3;
		double e = ((x1 * x1 - x2 * x2) + (y1 * y1 - y2 * y2)) / 2.0;
		double f = ((x1 * x1 - x3 * x3) + (y1 * y1 - y3 * y3)) / 2.0;
		double det = a * d - b * c;
		double cx = (e * d - b * f) / det, cy = (a * f - e * c) / det;
		return new double[] { cx, cy, Math.hypot(x1 - cx, y1 - cy) };
	}

	/** images of the circles under the disc automorphism z -> (z-a)/(1-conj(a)z) */
	static double[][] discAut(double[] px, double[] py, double[] pr, double ax, double ay) {
		if (ax * ax + ay * ay < 1e-18)
			return new double[][] { px, py, pr };
		double[] nx = new double[N + 1], ny = new double[N + 1], nr = new double[N + 1];
		for (int v = 1; v <= N; v++) {
			double[] q = new double[6];
			for (int j = 0; j < 3; j++) {
				double t = 2 * Math.PI * j / 3.0;
				double zx = px[v] + pr[v] * Math.cos(t), zy = py[v] + pr[v] * Math.sin(t);
				double ux = zx - ax, uy = zy - ay;
				double wx = 1 - (ax * zx + ay * zy), wy = -(ax * zy - ay * zx);
				double den = wx * wx + wy * wy;
				q[2 * j] = (ux * wx + uy * wy) / den;
				q[2 * j + 1] = (uy * wx - ux * wy) / den;
			}
			double[] cc = circ3(q[0], q[1], q[2], q[3], q[4], q[5]);
			nx[v] = cc[0]; ny[v] = cc[1]; nr[v] = cc[2];
		}
		return new double[][] { nx, ny, nr };
	}

	// ======================= sphere =======================

	/** euclidean circle (a,r) -> spherical cap {axis (unit), cos(rho)} */
	static double[] capOf(double ax, double ay, double r) {
		double A = ax * ax + ay * ay, k = A - r * r;
		double nn = Math.sqrt(4 * A + (k - 1) * (k - 1));
		return new double[] { 2 * ax / nn, 2 * ay / nn, (1 - k) / nn, (1 + k) / nn };
	}

	static double[][] capSamples(double[] cap, int n) {
		double mx = cap[0], my = cap[1], mz = cap[2], c = cap[3];
		double sr = Math.sqrt(Math.max(0, 1 - c * c));
		double ux, uy, uz;
		if (Math.abs(mz) < 0.9) { ux = -my; uy = mx; uz = 0; }
		else { ux = 0; uy = -mz; uz = my; }
		double un = Math.sqrt(ux * ux + uy * uy + uz * uz);
		ux /= un; uy /= un; uz /= un;
		double wx = my * uz - mz * uy, wy = mz * ux - mx * uz, wz = mx * uy - my * ux;
		double[][] q = new double[n][3];
		for (int i = 0; i < n; i++) {
			double t = 2 * Math.PI * i / n, ct = Math.cos(t), st = Math.sin(t);
			q[i][0] = mx * c + sr * (ux * ct + wx * st);
			q[i][1] = my * c + sr * (uy * ct + wy * st);
			q[i][2] = mz * c + sr * (uz * ct + wz * st);
		}
		return q;
	}

	/** the cap boundary, clipped to the hemisphere facing the camera */
	static Path2D frontArcs(double[] cap, double cx, double cy, double sc) {
		double[][] q = capSamples(cap, 512);
		Path2D path = new Path2D.Double();
		boolean pen = false;
		for (double[] pt : q) {
			if (pt[2] >= 0) {
				double X = cx + sc * pt[0], Y = cy - sc * pt[1];
				if (!pen) { path.moveTo(X, Y); pen = true; } else path.lineTo(X, Y);
			} else
				pen = false;
		}
		if (q[0][2] >= 0 && q[q.length - 1][2] >= 0)
			path.lineTo(cx + sc * q[0][0], cy - sc * q[0][1]);
		return path;
	}

	/** the visible part of a cap, as a fillable region (null if it is all behind) */
	static Shape visibleCap(double[] cap, double cx, double cy, double sc) {
		double[][] q = capSamples(cap, 512);
		int n = q.length, nFront = 0;
		for (double[] pt : q) if (pt[2] >= 0) nFront++;
		if (nFront == 0) // the cap can still swallow the near pole (0,0,1)
			return (cap[2] >= cap[3]) ? new Ellipse2D.Double(cx - sc, cy - sc, 2 * sc, 2 * sc) : null;
		Path2D path = new Path2D.Double();
		if (nFront == n) {
			for (int i = 0; i < n; i++) {
				double X = cx + sc * q[i][0], Y = cy - sc * q[i][1];
				if (i == 0) path.moveTo(X, Y); else path.lineTo(X, Y);
			}
			path.closePath();
			return path;
		}
		// straddles the silhouette: the visible arc, closed along the silhouette
		int start = 0;
		for (int i = 0; i < n; i++)
			if (q[i][2] >= 0 && q[(i + n - 1) % n][2] < 0) { start = i; break; }
		int i = start, last = start;
		boolean first = true;
		while (q[i][2] >= 0) {
			double X = cx + sc * q[i][0], Y = cy - sc * q[i][1];
			if (first) { path.moveTo(X, Y); first = false; } else path.lineTo(X, Y);
			last = i;
			i = (i + 1) % n;
			if (i == start) break;
		}
		double thEnd = Math.atan2(q[last][1], q[last][0]);
		double thBeg = Math.atan2(q[start][1], q[start][0]);
		double d = thBeg - thEnd;
		while (d <= 0) d += 2 * Math.PI;
		double mid = thEnd + d / 2;
		if ((cap[0] * Math.cos(mid) + cap[1] * Math.sin(mid)) < cap[3])
			d -= 2 * Math.PI; // take the other arc
		int steps = Math.max(8, (int) (Math.abs(d) / (2 * Math.PI) * 360));
		for (int s = 1; s <= steps; s++) {
			double th = thEnd + d * s / steps;
			path.lineTo(cx + sc * Math.cos(th), cy - sc * Math.sin(th));
		}
		path.closePath();
		return path;
	}

	// ======================= drawing =======================

	static int SIZE = 760;

	/**
	 * Camera: the sphere is turned about the screen-vertical axis by this angle
	 * before projecting.  0 is the view everything else is written in terms of
	 * (north pole, i.e. the owl's face, toward the viewer); PI looks at the far
	 * side, where circle b is.
	 */
	static double camTheta = 0;

	/**
	 * Opacity of circle b's interior.  The main run leaves it 0 and draws only
	 * b's edge; the opening turn fills it, so that the far side -- which is
	 * almost all b -- reads as a circle of the packing rather than as emptiness.
	 */
	static double bFillAmt = 0;

	/** draw circle b in ink, like any other circle of the packing */
	static boolean bAsCircle = false;

	/** render onto transparency instead of white (for compositing stills) */
	static boolean transparentBg = false;

	/** turn a cap's axis into camera coordinates */
	static boolean camTipping = false;

	static double[] view(double[] cap) {
		if (camTheta == 0)
			return cap;
		double c = Math.cos(camTheta), s = Math.sin(camTheta);
		if (camTipping) // roll the sphere top-over-bottom
			return new double[] { cap[0], cap[1] * c + cap[2] * s, -cap[1] * s + cap[2] * c, cap[3] };
		return new double[] { cap[0] * c + cap[2] * s, cap[1], -cap[0] * s + cap[2] * c, cap[3] };
	}

	static final Color INK = new Color(18, 18, 22);
	static final Color EYE_FILL = new Color(136, 140, 243);
	static final Color EYE_EDGE = new Color(36, 40, 186);
	static final Color BALL = new Color(243, 244, 249);
	static final Color BALL_EDGE = new Color(196, 199, 212);
	static final Color B_EDGE = new Color(170, 174, 190);
	static final Color B_FILL = new Color(231, 234, 245);

	static BufferedImage frame(double[] px, double[] py, double[] pr, double lambda,
			double zoom, double ballAmt, double bAmt, double dx, double dy) {
		BufferedImage img = new BufferedImage(SIZE, SIZE,
				transparentBg ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
		Graphics2D g = img.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		if (!transparentBg) {
			g.setColor(Color.WHITE);
			g.fillRect(0, 0, SIZE, SIZE);
		}
		double cx = SIZE / 2.0 + dx, cy = SIZE / 2.0 + dy, sc = zoom;

		if (ballAmt > 0.004) {
			Composite old = g.getComposite();
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) ballAmt));
			g.setColor(BALL);
			g.fill(new Ellipse2D.Double(cx - sc, cy - sc, 2 * sc, 2 * sc));
			g.setColor(BALL_EDGE);
			g.setStroke(new BasicStroke(1.3f));
			g.draw(new Ellipse2D.Double(cx - sc, cy - sc, 2 * sc, 2 * sc));
			g.setComposite(old);
		}

		if (bAmt > 0.004) { // circle b: the south cap of radius rho_b
			double lb = lambda * lambda;
			double[] capB = view(new double[] { 0, 0, -1, (lb - 1) / (lb + 1) });
			Composite old = g.getComposite();
			g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER, (float) bAmt));
			Shape bs = bFillAmt > 0.004 ? visibleCap(capB, cx, cy, sc) : null;
			if (bs != null) {
				Composite c2 = g.getComposite();
				g.setComposite(AlphaComposite.getInstance(AlphaComposite.SRC_OVER,
						(float) (bAmt * bFillAmt)));
				g.setColor(B_FILL);
				g.fill(bs);
				g.setComposite(c2);
			}
			g.setColor(bAsCircle ? INK : B_EDGE);
			g.setStroke(new BasicStroke(bAsCircle ? 2.2f : 2.0f,
					BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
			g.draw(frontArcs(capB, cx, cy, sc));
			g.setComposite(old);
		}

		g.setColor(EYE_FILL);
		for (int v : new int[] { EYE_R, EYE_L }) {
			Shape sh = visibleCap(view(capOf(lambda * px[v], lambda * py[v], lambda * pr[v])), cx, cy, sc);
			if (sh != null)
				g.fill(sh);
		}
		g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
		for (int v = 1; v <= N; v++) {
			double[] cap = view(capOf(lambda * px[v], lambda * py[v], lambda * pr[v]));
			g.setColor((v == EYE_R || v == EYE_L) ? EYE_EDGE : INK);
			g.draw(frontArcs(cap, cx, cy, sc));
		}
		g.dispose();
		return img;
	}

	/** projected radius of the owl's bounding cap (1 once that cap passes the equator) */
	static double owlExtent(double lambda) {
		double c = (1 - lambda * lambda) / (1 + lambda * lambda);
		double rho = Math.acos(Math.max(-1, Math.min(1, c)));
		return (rho <= Math.PI / 2) ? Math.sin(rho) : 1.0;
	}

	/** {minx, maxx, miny, maxy} of the current plane picture */
	static double[] planeBounds() {
		double a = 9, b = -9, c = 9, d = -9;
		for (int v = 1; v <= N; v++) {
			a = Math.min(a, ex[v] - er[v]); b = Math.max(b, ex[v] + er[v]);
			c = Math.min(c, ey[v] - er[v]); d = Math.max(d, ey[v] + er[v]);
		}
		return new double[] { a, b, c, d };
	}

	/** {half-extent, x-centre, y-centre} of the current plane picture */
	static double[] planeBox() {
		double a = 9, b = -9, c = 9, d = -9;
		for (int v = 1; v <= N; v++) {
			a = Math.min(a, ex[v] - er[v]); b = Math.max(b, ex[v] + er[v]);
			c = Math.min(c, ey[v] - er[v]); d = Math.max(d, ey[v] + er[v]);
		}
		return new double[] { Math.max((b - a) / 2, (d - c) / 2), (a + b) / 2, (c + d) / 2 };
	}

	static double clamp01(double t) { return Math.max(0, Math.min(1, t)); }
	static double smooth(double t) { t = clamp01(t); return t * t * (3 - 2 * t); }
	static double ramp(double u, double a, double b) { return clamp01((u - a) / (b - a)); }

	// ======================= pacing =======================

	/** where every circle lands on screen, for parameter p in [0,1] */
	interface Stage { double[] screen(double p); }

	/**
	 * Re-time a stage so the picture moves at a steady rate: sample it densely,
	 * measure how far the circles travel on screen, then pick the parameters that
	 * split that total into equal steps (with smoothstep easing at the ends).
	 * Without this, acts crawl where the packing is insensitive to the parameter
	 * and then lurch -- the shape morph does almost nothing until sigma is near 1.
	 */
	static double[] evenPace(Stage st, int frames) {
		final int S = 320;
		double[] cum = new double[S + 1];
		double[] prev = st.screen(0);
		for (int i = 1; i <= S; i++) {
			double[] cur = st.screen((double) i / S);
			double d = 0;
			for (int j = 0; j < cur.length; j += 2)
				d += Math.hypot(cur[j] - prev[j], cur[j + 1] - prev[j + 1]);
			cum[i] = cum[i - 1] + d;
			prev = cur;
		}
		double[] out = new double[frames];
		int i = 1;
		for (int k = 0; k < frames; k++) {
			double target = cum[S] * smooth((k + 1.0) / frames);
			while (i < S && cum[i] < target)
				i++;
			double span = cum[i] - cum[i - 1];
			double f = span > 1e-12 ? (target - cum[i - 1]) / span : 0;
			out[k] = ((i - 1) + f) / S;
		}
		return out;
	}

	// ======================= the run =======================

	static int frameNo = 0;

	static void emit(File dir, BufferedImage im) throws Exception {
		ImageIO.write(im, "png", new File(dir, String.format("f%04d.png", frameNo++)));
	}

	// act 1 is a pure Moebius family over the fixed max packing
	static double[] mx, my, mr;
	static double eyeMidY;

	static double act1Lam(double p) {
		return Math.exp(Math.log(lamStart) + p * (Math.log(LAM1) - Math.log(lamStart)));
	}

	/** the act-1 parameter at which lambda takes a given value */
	static double pOfLam(double lam) {
		return (Math.log(lam) - Math.log(lamStart)) / (Math.log(LAM1) - Math.log(lamStart));
	}

	/** {lambda, zoom, centring t, ball opacity, b opacity} at raw parameter p */
	static double[] act1State(double p) {
		double lam = act1Lam(p);
		return new double[] { lam, 0.93 * (SIZE / 2.0) / owlExtent(lam),
				tStart * (1 - ramp(p, tFadeA, tFadeB)),
				1 - ramp(p, ballFadeA, ballFadeB), // the ball's disc leaves the frame about here
				1 - ramp(p, bFadeA, bFadeB) };
	}

	static double[][] act1Picture(double p) {
		double[] st = act1State(p);
		return discAut(mx, my, mr, 0, st[2] * eyeMidY);
	}

	public static void main(String[] args) throws Exception {
		String mode = args.length > 0 ? args[0] : "render";
		String out = args.length > 1 ? args[1] : ".";
		if (args.length > 2) SIZE = Integer.parseInt(args[2]);
		File dir = new File(out);
		dir.mkdirs();
		for (File f : dir.listFiles())
			if (f.getName().endsWith(".png")) f.delete();
		boot(args.length > 3 ? args[3] : "packings/Owl.p");

		if (mode.equals("start")) {
			eyeMidY = (ey[EYE_R] + ey[EYE_L]) / 2;
			mx = ex; my = ey; mr = er;
			for (double lam : new double[] { 1.0, 1.15, 1.3 })
				for (double t : new double[] { 0.15, 0.30, 0.45 }) {
					double[][] q = discAut(mx, my, mr, 0, t * eyeMidY);
					ImageIO.write(frame(q[0], q[1], q[2], lam,
							0.93 * (SIZE / 2.0) / owlExtent(lam), 1, 1, 0, 0), "png",
							new File(dir, String.format("s_l%04.2f_t%04.2f.png", lam, t)));
				}
			System.out.println("done start");
			return;
		}
		if (mode.equals("waveloop")) {
			// One flap of the wing as a seamless cycle, on transparency, for the
			// splash screen.  lift = mid + amp*cos, so the loop joins up with no
			// seam and the wing is at rest at the top and bottom of the stroke --
			// which is what a wave actually does.
			transparentBg = true;
			double planeR0 = owlExtent(LAM1);
			double hi = LIFT, lo = 0.03;

			// frame once, on the union of the two extremes, so the owl does not
			// jitter in the frame as the wing moves
			double[] u = { 9, -9, 9, -9 };
			for (double lf : new double[] { hi, lo }) {
				setShape(1.0, lf);
				double[] bb = planeBounds();
				u[0] = Math.min(u[0], bb[0]); u[1] = Math.max(u[1], bb[1]);
				u[2] = Math.min(u[2], bb[2]); u[3] = Math.max(u[3], bb[3]);
			}
			double half = Math.max((u[1] - u[0]) / 2, (u[3] - u[2]) / 2);
			double zoom = 0.97 * (SIZE / 2.0) / (half * planeR0);
			double dx = -(u[0] + u[1]) / 2 * planeR0 * zoom;
			double dy = (u[2] + u[3]) / 2 * planeR0 * zoom;

			int n = WAVE_LOOP;
			double mid = (hi + lo) / 2, amp = (hi - lo) / 2;
			for (int k = 0; k < n; k++) {
				setShape(1.0, mid + amp * Math.cos(2 * Math.PI * k / n));
				emit(dir, frame(ex, ey, er, LAM1, zoom, 0, 0, dx, dy));
			}
			transparentBg = false;
			System.out.println("wrote " + frameNo + " loop frames to " + out);
			return;
		}
		if (mode.equals("stills")) {
			// single high-resolution frames from the run, on transparency, for
			// compositing into other artwork (the splash screen, say)
			transparentBg = true;
			eyeMidY = (ey[EYE_R] + ey[EYE_L]) / 2;
			mx = ex.clone(); my = ey.clone(); mr = er.clone();
			double planeR0 = owlExtent(LAM1);

			// the sphere, as act 1 opens: b a hemisphere-ish, eyes forward
			double[][] q = discAut(mx, my, mr, 0, T0 * eyeMidY);
			ImageIO.write(frame(q[0], q[1], q[2], LAM0,
					0.93 * (SIZE / 2.0) / owlExtent(LAM0), 1, 1, 0, 0), "png",
					new File(dir, "still_sphere.png"));

			// the sphere with b small enough to pass for an ordinary circle
			bAsCircle = true;
			q = discAut(mx, my, mr, 0, T0_W * eyeMidY);
			ImageIO.write(frame(q[0], q[1], q[2], LAM0_W,
					0.93 * (SIZE / 2.0) / owlExtent(LAM0_W), 1, 1, 0, 0), "png",
					new File(dir, "still_ball.png"));
			bAsCircle = false;

			// the max packing, flat on the disc
			setShape(SIG0, 0);
			double z = 0.93 * (SIZE / 2.0) / planeR0;
			ImageIO.write(frame(ex, ey, er, LAM1, z, 0, 0, 0, 0), "png",
					new File(dir, "still_disc.png"));

			// Owl.p itself, and the splash pose
			for (double[] spec : new double[][] { { 0, 0 }, { LIFT, 1 } }) {
				setShape(1.0, spec[0]);
				double[] bb = planeBox();
				double zz = 0.95 * (SIZE / 2.0) / (bb[0] * planeR0);
				ImageIO.write(frame(ex, ey, er, LAM1, zz, 0, 0,
						-bb[1] * planeR0 * zz, bb[2] * planeR0 * zz), "png",
						new File(dir, spec[1] == 0 ? "still_owl.png" : "still_wave.png"));
			}
			transparentBg = false;
			System.out.println("done stills");
			return;
		}
		if (mode.equals("grid3")) {
			eyeMidY = (ey[EYE_R] + ey[EYE_L]) / 2;
			mx = ex; my = ey; mr = er;
			bAsCircle = true;
			for (double lam : new double[] { 2.0, 2.3, 2.6 })
				for (double t : new double[] { 0.35, 0.55 })
					for (double th : new double[] { 0, Math.PI }) {
						camTheta = th;
						double[][] q = discAut(mx, my, mr, 0, t * eyeMidY);
						ImageIO.write(frame(q[0], q[1], q[2], lam,
								0.93 * (SIZE / 2.0) / owlExtent(lam), 1, 1, 0, 0), "png",
								new File(dir, String.format("g_l%04.2f_t%04.2f_th%03.0f.png",
										lam, t, Math.toDegrees(th))));
					}
			camTheta = 0; bAsCircle = false;
			System.out.println("done grid3");
			return;
		}
		if (mode.equals("norm")) {
			// how uniform are the spherical radii -- b included -- over the
			// (centring t, dilation lambda) family?
			eyeMidY = (ey[EYE_R] + ey[EYE_L]) / 2;
			mx = ex; my = ey; mr = er;
			System.out.printf("%6s %6s %8s %8s %8s %8s %8s%n",
					"t", "lam", "rho_b", "median", "sd(log)", "min", "max");
			for (double t : new double[] { 0.0, 0.2, 0.4, 0.6 })
				for (double lam : new double[] { 1.4, 1.8, 2.2, 2.8, 3.5, 4.5, 6.0 }) {
					double[][] q = discAut(mx, my, mr, 0, t * eyeMidY);
					double[] rho = new double[N + 1];
					double sum = 0, sum2 = 0, lo = 9, hi = 0;
					for (int v = 1; v <= N; v++) {
						double[] cap = capOf(lam * q[0][v], lam * q[1][v], lam * q[2][v]);
						rho[v] = Math.acos(Math.max(-1, Math.min(1, cap[3])));
						double L = Math.log(rho[v]);
						sum += L; sum2 += L * L;
						lo = Math.min(lo, rho[v]); hi = Math.max(hi, rho[v]);
					}
					double rb = Math.acos(Math.max(-1, Math.min(1,
							(lam * lam - 1) / (lam * lam + 1))));
					double Lb = Math.log(rb);
					sum += Lb; sum2 += Lb * Lb;
					lo = Math.min(lo, rb); hi = Math.max(hi, rb);
					double n = N + 1, mean = sum / n;
					double sd = Math.sqrt(Math.max(0, sum2 / n - mean * mean));
					double[] sorted = new double[N];
					System.arraycopy(rho, 1, sorted, 0, N);
					java.util.Arrays.sort(sorted);
					System.out.printf("%6.2f %6.2f %8.1f %8.1f %8.3f %8.1f %8.1f%n",
							t, lam, Math.toDegrees(rb), Math.toDegrees(sorted[N / 2]), sd,
							Math.toDegrees(lo), Math.toDegrees(hi));
				}
			System.out.println("done norm");
			return;
		}
		if (mode.equals("back")) {
			eyeMidY = (ey[EYE_R] + ey[EYE_L]) / 2;
			mx = ex; my = ey; mr = er;
			for (double lam : new double[] { 1.15, 1.30, 1.45 })
				for (double th : new double[] { Math.PI, 5 * Math.PI / 6, 2 * Math.PI / 3 }) {
					camTheta = th;
					double[][] q = discAut(mx, my, mr, 0, T0 * eyeMidY);
					ImageIO.write(frame(q[0], q[1], q[2], lam,
							0.93 * (SIZE / 2.0) / owlExtent(lam), 1, 1, 0, 0), "png",
							new File(dir, String.format("b_l%04.2f_th%03.0f.png", lam,
									Math.toDegrees(th))));
				}
			camTheta = 0;
			System.out.println("done back");
			return;
		}
		if (mode.equals("wing")) {
			double zoom = 0.93 * (SIZE / 2.0) / owlExtent(LAM1);
			for (double lift : new double[] { 0.14, 0.18, 0.22, 0.26, 0.30 }) {
				setShape(1.0, lift);
				ImageIO.write(frame(ex, ey, er, LAM1, zoom, 0, 0, 0, 0), "png",
						new File(dir, String.format("lift%04.2f.png", lift)));
			}
			System.out.println("done wing");
			return;
		}

		if (mode.equals("wave")) {
			lamStart = LAM0_W;
			tStart = T0_W;
			sphereFrames = SPHERE_W;
			// hold the cross-fades at the same lambdas the other cuts use, even
			// though this run covers a much longer stretch of the family
			ballFadeA = pOfLam(0.799);
			ballFadeB = pOfLam(0.446);
			tFadeA = pOfLam(0.859);
			tFadeB = pOfLam(0.120);
			// b is drawn as an ordinary circle here, so it stays right through to
			// the end of act 1 and then fades -- "dropping the boundary"
			bFadeA = 0.80;
			bFadeB = 0.95;
		}

		// final framing, measured from the finished owl so it fills the frame
		setShape(1.0, LIFT);
		double[] endBox = planeBox();
		double planeR = owlExtent(LAM1); // screen radius (per unit zoom) of plane |z|=1
		double endZoom = 0.95 * (SIZE / 2.0) / (endBox[0] * planeR);
		double endDx = -endBox[1] * planeR * endZoom, endDy = endBox[2] * planeR * endZoom;

		// ---------- act 1 : the sphere ----------
		maxPack();
		mx = ex.clone(); my = ey.clone(); mr = er.clone();
		eyeMidY = (my[EYE_R] + my[EYE_L]) / 2;
		double flatZoom = 0.93 * (SIZE / 2.0) / planeR;

		// ---------- act 0 (optional) : the far side, then turn to the face ----------
		// A rigid rotation of the sphere about the screen-vertical axis, ending
		// exactly on act 1's opening frame.  lambda eases in alongside: at the
		// run's own LAM0 circle b covers the far hemisphere right out to the
		// silhouette, so the far side would be a blank disc.
		if (mode.equals("turn") || mode.equals("wave")) {
			boolean w = mode.equals("wave");
			double[][] q = discAut(mx, my, mr, 0, tStart * eyeMidY);
			// 'turn' tints b so the far side -- almost all b -- is not blank;
			// 'wave' starts with b small enough to pass for an ordinary circle,
			// so it is drawn in ink like every other circle and needs no tint.
			bFillAmt = w ? 0 : 1;
			bAsCircle = w;
			camTipping = w; // roll top-over-bottom rather than turning sideways
			camTheta = Math.PI;
			int holdb = w ? HOLDB_W : HOLDB, turn = w ? TURN_W : TURN;
			double lamBack = w ? LAM0_W : LAM_BACK;
			double backZoom = 0.93 * (SIZE / 2.0) / owlExtent(lamBack);
			for (int k = 0; k < holdb; k++)
				emit(dir, frame(q[0], q[1], q[2], lamBack, backZoom, 1, 1, 0, 0));
			for (int k = 0; k < turn; k++) {
				double g = smooth((k + 1.0) / turn);
				camTheta = Math.PI * (1 - g);
				// 'wave' holds b fixed through the turn -- it only starts growing
				// once we are facing the owl; 'turn' eases lambda in as it goes
				double lam = w ? lamBack : lamBack + (lamStart - lamBack) * g;
				emit(dir, frame(q[0], q[1], q[2], lam,
						0.93 * (SIZE / 2.0) / owlExtent(lam), 1, 1, 0, 0));
			}
			camTheta = 0;
			camTipping = false;
			bFillAmt = 0;
		}

		double[] pace1 = evenPace(p -> {
			double[] st = act1State(p);
			double[][] q = act1Picture(p);
			double[] pts = new double[2 * N];
			for (int v = 1; v <= N; v++) {
				double[] cap = capOf(st[0] * q[0][v], st[0] * q[1][v], st[0] * q[2][v]);
				pts[2 * v - 2] = cap[0] * st[1];
				pts[2 * v - 1] = cap[1] * st[1];
			}
			return pts;
		}, sphereFrames);

		double[][] q0 = act1Picture(0);
		double[] s0 = act1State(0);
		for (int k = 0; k < HOLD0; k++)
			emit(dir, frame(q0[0], q0[1], q0[2], s0[0], s0[1], s0[3], s0[4], 0, 0));
		for (double p : pace1) {
			double[] st = act1State(p);
			double[][] q = act1Picture(p);
			emit(dir, frame(q[0], q[1], q[2], st[0], st[1], st[3], st[4], 0, 0));
		}

		// ---------- act 2 : the owl's shape grows in ----------
		double[] pace2 = evenPace(p -> {
			setShape(SIG0 + (1 - SIG0) * p, 0);
			return screenNow(flatZoom + (endZoom - flatZoom) * p, planeR);
		}, SHAPE);

		setShape(SIG0, 0);
		for (int k = 0; k < HOLD1; k++)
			emit(dir, frame(ex, ey, er, LAM1, flatZoom, 0, 0, 0, 0));
		for (int k = 0; k < SHAPE; k++) {
			double p = pace2[k];
			double g = (k + 1.0) / SHAPE;
			setShape(SIG0 + (1 - SIG0) * p, 0);
			emit(dir, frame(ex, ey, er, LAM1, flatZoom + (endZoom - flatZoom) * g,
					0, 0, endDx * g, endDy * g));
		}
		for (int k = 0; k < HOLD2; k++)
			emit(dir, frame(ex, ey, er, LAM1, endZoom, 0, 0, endDx, endDy));

		// ---------- act 3 : one wing up ----------
		if (mode.equals("wave")) {
			// raise the wing to the splash pose, flap it twice, then set it back
			// down symmetric.  The wing genuinely stops at each extreme, so
			// easing each leg in and out is what a wave actually looks like.
			double cur = 0;
			for (int seg = 0; seg < WAVE_KEY.length; seg++) {
				double from = cur, to = WAVE_KEY[seg];
				int len = WAVE_LEN[seg];
				boolean bigLeg = (seg == 0 || seg == WAVE_KEY.length - 1);
				double[] pace = bigLeg ? evenPace(p -> {
					setShape(1.0, from + (to - from) * p);
					return screenNow(endZoom, planeR);
				}, len) : null;
				for (int k = 0; k < len; k++) {
					double g = bigLeg ? pace[k] : smooth((k + 1.0) / len);
					setShape(1.0, from + (to - from) * g);
					emit(dir, frame(ex, ey, er, LAM1, endZoom, 0, 0, endDx, endDy));
				}
				cur = to;
				if (seg == 0) // a beat on the splash pose before the wave starts
					for (int k = 0; k < 5; k++)
						emit(dir, frame(ex, ey, er, LAM1, endZoom, 0, 0, endDx, endDy));
			}
		} else {
			double[] pace3 = evenPace(p -> {
				setShape(1.0, LIFT * p);
				return screenNow(endZoom, planeR);
			}, WING);
			for (double p : pace3) {
				setShape(1.0, LIFT * p);
				emit(dir, frame(ex, ey, er, LAM1, endZoom, 0, 0, endDx, endDy));
			}
		}
		for (int k = 0; k < HOLD3; k++)
			emit(dir, frame(ex, ey, er, LAM1, endZoom, 0, 0, endDx, endDy));

		System.out.println("wrote " + frameNo + " frames to " + out);
	}

	/** screen positions of the current plane picture, flattened */
	static double[] screenNow(double zoom, double planeR) {
		double[] pts = new double[2 * N];
		for (int v = 1; v <= N; v++) {
			pts[2 * v - 2] = ex[v] * planeR * zoom;
			pts[2 * v - 1] = ey[v] * planeR * zoom;
		}
		return pts;
	}
}
