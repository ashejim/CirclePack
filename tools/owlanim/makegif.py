"""Assemble the rendered PNG frames into an animated GIF."""
import glob
import sys
from PIL import Image

src = sys.argv[1]
dst = sys.argv[2]
size = int(sys.argv[3]) if len(sys.argv) > 3 else 520
dur = int(sys.argv[4]) if len(sys.argv) > 4 else 40
colors = int(sys.argv[5]) if len(sys.argv) > 5 else 32

files = sorted(glob.glob(src + "/f*.png"))
frames = [Image.open(f).convert("RGB").resize((size, size), Image.LANCZOS) for f in files]

# one shared palette, sampled from frames spread across the run
picks = [frames[i] for i in (0, len(frames) // 4, len(frames) // 2, 3 * len(frames) // 4, -1)]
montage = Image.new("RGB", (size * len(picks), size))
for i, im in enumerate(picks):
    montage.paste(im, (i * size, 0))
pal = montage.quantize(colors=colors, method=Image.MEDIANCUT)

out = [f.quantize(palette=pal, dither=Image.Dither.NONE) for f in frames]

# collapse runs of identical frames (the holds) into one frame with a long delay
keep, delays = [], []
for im in out:
    if keep and im.tobytes() == keep[-1].tobytes():
        delays[-1] += dur
    else:
        keep.append(im)
        delays.append(dur)

keep[0].save(dst, save_all=True, append_images=keep[1:], duration=delays, loop=0,
             optimize=True, disposal=1)
print("wrote", dst, len(keep), "frames,", sum(delays) / 1000.0, "s")
