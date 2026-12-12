# Owl animation

`Owl_sphere_to_splash.gif` â€” 520x520, 8 s, loops. The CirclePack owl starts as a
circle packing of the **sphere** and ends as the splash-screen owl.

![the animation](Owl_sphere_to_splash.gif)

## What is happening

**Act 1 â€” the sphere.** `max_pack` of `packings/Owl.p` in H. In the euclidean
picture of a maximal packing every boundary circle is a horocycle internally
tangent to `|z|=1`, so the complementary disc `|z|>1` is *one more circle of the
same packing* â€” circle **b**. Owl + b is therefore a genuine circle packing of
the sphere for the closed complex, and because spherical packings are rigid up
to MÃ¶bius, the entire family "b of a prescribed size" is just the dilation
`z -> lambda*z`:

```
cos(rho_b) = (lambda^2 - 1) / (lambda^2 + 1)
```

The act runs `lambda` from 1.15 (b a little smaller than a hemisphere, the owl
wrapped past the equator, nothing legible but the eyes) down to 0.03 (the owl in
a cap so small it is euclidean to within a part in 10^3), with the camera
zooming in to hold the owl's cap in frame. A disc automorphism keeps the eyes
turned toward the viewer at the start and relaxes to the alpha-centred
normalization by the end, so act 2 picks up without a seam. No repacking is
needed anywhere in this act â€” it is one MÃ¶bius family over a single packing.

**Act 2 â€” the shape.** b is dropped. The boundary circles, of infinite
hyperbolic radius in the max packing, are drawn in to `Owl.p`'s own prescribed
radii, repacking at every step: `s = sigma * s_owl` with `s = exp(-h)` and
`sigma: 0 -> 1`. The owl grows out of the round disc; `sigma = 1` reproduces
`Owl.p` exactly (agrees to 4 decimals on every centre).

**Act 3 â€” one wing up.** The right wing's boundary radii are pushed past
`Owl.p`'s values â€” upper edge (41, 44, 45, 50, 51) smaller, lower edge
(43, 47, 53) larger â€” which curls that wing up into the splash-screen pose.
Radii move in `h = -log(s)`, never in `s` directly: driving `s` toward 1
degenerates circles and wrecks the layout.

The eyes (vertices 21 and 22) are the only coloured circles, start to finish.

### A note on act 3

`Owl.p` as committed is the **symmetric** owl (it matches
`Resources/figwork/JiveOwl_straight.jpg`). The one-wing-up owl on the splash
screen is a different set of boundary radii that is not in the repository, so
act 3 reconstructs the pose rather than reproducing it. `LIFT = 0.22` was
matched by eye against `Owl_Splash.png`. If the original packing turns up, point
`OwlAnim` at it and delete act 3.

## Pacing

Each act is re-timed by `evenPace`: the stage is sampled densely, the distance
the circles travel on screen is measured, and frame parameters are chosen to
split that total into equal steps (with smoothstep easing at the ends). Without
it the acts crawl where the packing is insensitive to the parameter and then
lurch â€” the shape morph, for instance, does almost nothing until `sigma` is
near 1.

## The splash screen

`OwlSplashScreen` plays `Owl_Splash.gif` once and stops on its last frame. The
splash comes down when **both** startup has finished and the animation has
played out; clicking anywhere skips the rest of the animation and jumps to
`Owl_Splash_end.png`, its final frame. If neither file is on the classpath it
falls back to `Owl_Splash.png` and behaves exactly as it always did, so the
original still is intact and nothing here is load-bearing.

Waiting on the animation costs almost nothing in practice: `new CirclePack(1)`
alone is ~12 s and the run is 13.4 s, so the animation is very nearly free.

`make_splash.py` composites the frames into the existing splash, repainting only
the panel to the right of the text, so the border, the typography and the text
position stay pixel-identical to what Ken set. It has two modes:

- `once` takes a full run (`render`/`turn`/`wave`) and writes a GIF with **no**
  netscape loop extension, plus `Owl_Splash_end.png`. This is what ships.
- `loop` takes a `waveloop` run and writes an endless cycle — the owl waving
  while it loads, never ending. Swap to it by rebuilding with `loop` and
  deleting `Owl_Splash_end.png`; the watchdog below covers the fact that an
  endless GIF never reports finishing.

It also writes five still candidates (A–E) — the sphere, the sphere with b
small, sphere-and-owl, the waving owl alone, and the owl with a sphere inset —
if a static splash is wanted instead; drop the chosen one over `Owl_Splash.png`
and delete the GIF.

### Four things that will bite you on the Swing side

Each of these was a real bug, in this order:

1. **Load the icon once and keep it.** An animated GIF only runs if the same
   `Image` instance is drawn repeatedly with the component as its
   `ImageObserver`. The old code built a new `ImageIcon` inside
   `paintComponent`, which restarts image production on every repaint and
   freezes it on frame 0.
2. **Crop and scale frames as a group, never per frame.** Cropping each to its
   own bounding box re-centres and re-scales the owl every frame, and the
   animation comes with a pulse.
3. **Dedupe frames yourself.** Pillow's writer drops frames identical to their
   predecessor but does *not* carry their delay over, so every hold in the run
   silently vanishes — 13.4 s of authored animation came out as 11.2 s.
4. **AWT ends the animation early by one frame's delay.** `ALLBITS` arrives on
   *reaching* the last frame, not after waiting out its delay, so the closing
   hold is lost and the owl would settle and the splash vanish in the same
   instant. `FINAL_DWELL_MS` puts that back, and doubles as what makes a click
   read as "jump to the end" rather than "dismiss".

There is also a watchdog (`ANIMATION_WATCHDOG_MS`, 30 s): if the end signal
never arrives — a decoder that does not report it, or a GIF rebuilt as an
endless loop — the splash would otherwise sit there for ever, on top, with
CirclePack running invisibly behind it.

Measured on a live window: plays through in 13345 ms against 13400 ms authored;
a click at 2.5 s repaints 152964 pixels and releases the splash 550 ms later;
with no GIF on the classpath it releases at once.

## Rebuilding

Needs the built CirclePack jar (`mvn package`) and Python with Pillow.

```sh
# from the repository root
javac -cp target/CirclePack-vbeta.jar -d build_owlanim tools/owlanim/OwlAnim.java
java  -cp "build_owlanim;target/CirclePack-vbeta.jar" OwlAnim render out_owlanim 760
python tools/owlanim/makegif.py out_owlanim tools/owlanim/Owl_sphere_to_splash.gif 520 40 32

# ... and the cuts that open on the far side
java  -cp "build_owlanim;target/CirclePack-vbeta.jar" OwlAnim turn out_owlanim 760
python tools/owlanim/makegif.py out_owlanim tools/owlanim/Owl_turn_to_splash.gif 520 40 32

java  -cp "build_owlanim;target/CirclePack-vbeta.jar" OwlAnim wave out_owlanim 760
python tools/owlanim/makegif.py out_owlanim tools/owlanim/Owl_wave.gif 520 40 32
```

The splash screen, which needs both a `stills` run (for the A-E candidates) and
a `waveloop` run (for the animation):

```sh
java -cp "build_owlanim;target/CirclePack-vbeta.jar" OwlAnim stills out_stills 1000
java -cp "build_owlanim;target/CirclePack-vbeta.jar" OwlAnim wave   out_run    760
python tools/owlanim/make_splash.py out_stills out_splash out_run once
cp out_splash/Owl_Splash.gif out_splash/Owl_Splash_end.png src/main/resources/
```

For the endless waving loop instead:

```sh
java -cp "build_owlanim;target/CirclePack-vbeta.jar" OwlAnim waveloop out_loop 760
python tools/owlanim/make_splash.py out_stills out_splash out_loop loop
```

(`OwlAnim` resolves `packings/Owl.p` relative to the working directory; pass a
path as a fourth argument to use a different packing.)

`OwlAnim` drives CirclePack headlessly through `ShellControl` (`new CirclePack(0)`)
and issues ordinary commands â€” `Read`, `max_pack`, `repack`, `layout` â€” then
renders the result itself with Java2D rather than through the GUI canvas. It
does need a display available (AWT is not run headless).

`turn` and `wave` render the same run with act 0 in front; `render` on its own
stays byte-identical to the shortest cut. Several modes help with tuning:
`start` sweeps opening `lambda`/centring values, `back` and `grid3` sweep
far-side views, `wing` sweeps the lift, and `norm` prints how uniform the
spherical radii are across the family (useful for choosing `LAM0_W`, where the
goal is for b to be indistinguishable). All take the same `<outdir> [px]`
arguments.

| knob | where | effect |
| --- | --- | --- |
| `LAM_BACK`, `HOLDB`, `TURN` | act 0 (`turn`) | far-side framing and how long the turn takes |
| `LAM0_W`, `T0_W`, `HOLDB_W`, `TURN_W` | act 0 (`wave`) | how small b starts, and the roll |
| `WAVE_KEY`, `WAVE_LEN` | act 3 (`wave`) | the beats of the wave |
| `WAVE_LOOP` | `waveloop` | frames in one flap of the splash loop |
| `LAM0` | act 1 start | how far the owl wraps round the sphere |
| `T0` | act 1 start | how far the eyes are pulled to face the viewer |
| `LIFT` | act 3 | how far the right wing comes up |
| `HOLD0..3`, `SPHERE`, `SHAPE`, `WING` | timing | frame counts per act |
