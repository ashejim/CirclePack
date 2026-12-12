"""Composite new artwork into CirclePack's splash image.

src/main/resources/Owl_Splash.png is 804x400 with a 14px border of
RGB(30,60,150).  Its text block occupies cols 38-406 / rows 124-275 and the owl
sits in cols 442-760 / rows 53-342.  This keeps the border and the text exactly
as Ken set them and repaints only the artwork panel on the right, so the splash
keeps its typography and its layout.

Two outputs:

  * still candidates (A-E), from a 'stills' run, and
  * Owl_Splash.gif -- the whole splash with the owl waving, composited frame by
    frame from a 'waveloop' run.  The border and the text are identical in every
    frame, so GIF frame-differencing keeps it small.

Usage:  python make_splash.py <stills dir> <out dir> [waveloop dir]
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
loop_dir = sys.argv[3] if len(sys.argv) > 3 else None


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

# ---- the animated splash: the whole thing, with the owl waving -------------
if loop_dir:
    files = sorted(glob.glob(f"{loop_dir}/f*.png"))
    if not files:
        sys.exit(f"no loop frames in {loop_dir}")
    # one crop box and one scale for the whole loop -- cropping each frame to
    # its own bbox would re-centre and re-scale the owl every frame, so the wave
    # would come with a pulse
    arts = [Image.open(f).convert("RGBA") for f in files]
    box = arts[0].getbbox()
    for a_ in arts[1:]:
        b_ = a_.getbbox()
        box = (min(box[0], b_[0]), min(box[1], b_[1]),
               max(box[2], b_[2]), max(box[3], b_[3]))
    w_, h_ = box[2] - box[0], box[3] - box[1]
    sc = min(BW / w_, BH / h_)
    size = (round(w_ * sc), round(h_ * sc))

    frames = []
    for a_ in arts:
        art = a_.crop(box).resize(size, Image.LANCZOS)
        canvas = base()
        paste(canvas, art, BCX, BCY)
        frames.append(canvas)

    # one palette for the whole loop, so no frame shifts colour
    montage = Image.new("RGB", (frames[0].width * 3, frames[0].height))
    for i, k in enumerate((0, len(frames) // 3, 2 * len(frames) // 3)):
        montage.paste(frames[k], (i * frames[0].width, 0))
    pal = montage.quantize(colors=32, method=Image.MEDIANCUT)
    out = [f.quantize(palette=pal, dither=Image.Dither.NONE) for f in frames]
    out[0].save(f"{out_dir}/Owl_Splash.gif", save_all=True, append_images=out[1:],
                duration=42, loop=0, optimize=True, disposal=1)
    print("wrote", f"{out_dir}/Owl_Splash.gif", len(out), "frames")
