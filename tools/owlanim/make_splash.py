"""Composite new artwork into CirclePack's splash image.

src/main/resources/Owl_Splash.png is 804x400 with a 14px border of
RGB(30,60,150).  Its text block occupies cols 38-406 / rows 124-275 and the owl
sits in cols 442-760 / rows 53-342.  This keeps the border and the text exactly
as Ken set them and repaints only the artwork panel on the right, so the splash
keeps its typography and its layout.

Two outputs:

  * still candidates (A-E), from a 'stills' run, and
  * Owl_Splash.gif -- the whole splash, animated, composited frame by frame from
    a run of OwlAnim.  The border and the text are identical in every frame, so
    GIF frame-differencing keeps it small.

    "once" mode takes a full run (render/turn/wave) and writes a GIF with NO
    netscape loop extension, so it plays through and stops on its last frame;
    Owl_Splash_end.png is that frame, which the splash swaps in when the user
    clicks to skip.  "loop" mode takes a 'waveloop' run and writes an endless
    cycle instead.

Usage:
  python make_splash.py <stills dir> <out dir> [frames dir] [once|loop]
"""
import glob
import sys
from PIL import Image, ImageDraw

SRC = "src/main/resources/Owl_Splash.png"
BORDER = (30, 60, 150)

PANEL = (418, 16, 788, 384)   # repaintable, inside the border and right of the text
OWL_BOX = (442, 53, 760, 342)  # where the original owl sits; new art matches it
BCX = (OWL_BOX[0] + OWL_BOX[2]) // 2
BCY = (OWL_BOX[1] + OWL_BOX[3]) // 2
BW = OWL_BOX[2] - OWL_BOX[0]
BH = OWL_BOX[3] - OWL_BOX[1]

stills_dir, out_dir = sys.argv[1], sys.argv[2]
anim_dir = sys.argv[3] if len(sys.argv) > 3 else None
anim_mode = sys.argv[4] if len(sys.argv) > 4 else "once"

# A full run is already framed consistently inside its square canvas, so it is
# pasted whole rather than cropped to each frame's own bounding box -- cropping
# per frame would re-centre and re-scale the owl on every frame.
SQUARE = 344
SQ_CX, SQ_CY = (PANEL[0] + PANEL[2]) // 2, (PANEL[1] + PANEL[3]) // 2


def base():
    im = Image.open(SRC).convert("RGB").copy()
    ImageDraw.Draw(im).rectangle(PANEL, fill="white")
    return im


def load(name, box_w, box_h):
    """the still, trimmed and scaled to fit inside box_w x box_h"""
    im = Image.open(f"{stills_dir}/still_{name}.png").convert("RGBA")
    im = im.crop(im.getbbox())
    sc = min(box_w / im.width, box_h / im.height)
    return im.resize((max(1, round(im.width * sc)), max(1, round(im.height * sc))),
                     Image.LANCZOS)


def paste(canvas, art, cx, cy):
    canvas.paste(art, (round(cx - art.width / 2), round(cy - art.height / 2)), art)


def arrow(canvas, cx, cy, half=11):
    d = ImageDraw.Draw(canvas)
    d.line([(cx - half, cy), (cx + half - 4, cy)], fill=BORDER, width=3)
    d.polygon([(cx + half - 5, cy - 5), (cx + half - 5, cy + 5), (cx + half + 4, cy)],
              fill=BORDER)


# ---- A: the sphere alone, filling the owl's slot -------------------------
a = base()
paste(a, load("sphere", BW, BH), BCX, BCY)
a.save(f"{out_dir}/splash_A_sphere.png")

# ---- B: the sphere with b small enough to pass for an ordinary circle ----
b = base()
paste(b, load("ball", BW, BH), BCX, BCY)
b.save(f"{out_dir}/splash_B_ball.png")

# ---- C: sphere -> waving owl --------------------------------------------
c = base()
cell_h = 158
gap = 34
left = load("sphere", 160, cell_h)
right = load("wave", 184, cell_h)
total = left.width + gap + right.width
x0 = BCX - total / 2
paste(c, left, x0 + left.width / 2, BCY)
paste(c, right, x0 + left.width + gap + right.width / 2, BCY)
arrow(c, round(x0 + left.width + gap / 2), BCY)
c.save(f"{out_dir}/splash_C_pair.png")

# ---- D: the waving owl alone, in the original owl's slot -----------------
d = base()
paste(d, load("wave", BW, BH), BCX, BCY)
d.save(f"{out_dir}/splash_D_wave.png")

# ---- E: the waving owl, with the sphere it came from inset ---------------
e = base()
paste(e, load("wave", round(BW * 0.92), round(BH * 0.92)), BCX + 12, BCY + 10)
paste(e, load("sphere", 96, 96), PANEL[0] + 54, PANEL[1] + 56)
e.save(f"{out_dir}/splash_E_inset.png")

print("wrote 5 candidates to", out_dir)

# ---- the animated splash ---------------------------------------------------
if anim_dir:
    files = sorted(glob.glob(f"{anim_dir}/f*.png"))
    if not files:
        sys.exit(f"no frames in {anim_dir}")

    def composite(path):
        art = Image.open(path).convert("RGBA")
        if anim_mode == "loop":
            art = art.crop(LOOP_BOX).resize(LOOP_SIZE, Image.LANCZOS)
            canvas = base()
            paste(canvas, art, BCX, BCY)
        else:
            art = art.resize((SQUARE, SQUARE), Image.LANCZOS)
            canvas = base()
            paste(canvas, art, SQ_CX, SQ_CY)
        return canvas

    if anim_mode == "loop":
        # one crop box and one scale for the whole loop -- cropping each frame to
        # its own bbox would re-centre and re-scale the owl every frame, so the
        # wave would come with a pulse
        boxes = [Image.open(f).convert("RGBA").getbbox() for f in files]
        LOOP_BOX = (min(b[0] for b in boxes), min(b[1] for b in boxes),
                    max(b[2] for b in boxes), max(b[3] for b in boxes))
        w_, h_ = LOOP_BOX[2] - LOOP_BOX[0], LOOP_BOX[3] - LOOP_BOX[1]
        sc = min(BW / w_, BH / h_)
        LOOP_SIZE = (round(w_ * sc), round(h_ * sc))

    # palette from frames spread across the run, so no frame shifts colour
    picks = [composite(files[i]) for i in
             (0, len(files) // 4, len(files) // 2, 3 * len(files) // 4, -1)]
    montage = Image.new("RGB", (picks[0].width * len(picks), picks[0].height))
    for i, im in enumerate(picks):
        montage.paste(im, (i * picks[0].width, 0))
    pal = montage.quantize(colors=32, method=Image.MEDIANCUT)

    # quantize one frame at a time; a full run is hundreds of 804x400 frames
    out = []
    last = None
    for f in files:
        last = composite(f)
        out.append(last.quantize(palette=pal, dither=Image.Dither.NONE))

    # collapse runs of identical frames into one with a long delay.  Pillow's
    # writer drops duplicates on its own but does NOT carry their time over, so
    # every hold in the run would silently vanish.
    keep, delays = [], []
    for im in out:
        if keep and im.tobytes() == keep[-1].tobytes():
            delays[-1] += 40
        else:
            keep.append(im)
            delays.append(40)

    kw = {"loop": 0} if anim_mode == "loop" else {}
    keep[0].save(f"{out_dir}/Owl_Splash.gif", save_all=True, append_images=keep[1:],
                 duration=delays, optimize=True, disposal=1, **kw)
    print("wrote", f"{out_dir}/Owl_Splash.gif", len(keep), "frames,",
          sum(delays) / 1000.0, "s",
          "(endless loop)" if anim_mode == "loop" else "(plays once)")

    if anim_mode == "once":
        last.save(f"{out_dir}/Owl_Splash_end.png")
        print("wrote", f"{out_dir}/Owl_Splash_end.png")
