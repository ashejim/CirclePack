package frames;

import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.ImageObserver;
import java.net.URL;

/**
 * Borderless splash window.
 * Top area  : Owl_Splash.gif, which plays once and stops, or a still.
 * Bottom strip: status label + progress bar.
 *
 * The splash stays up until BOTH startup has finished and the animation has
 * played out; clicking anywhere skips the rest of the animation, jumps to its
 * final frame, and lets startup finish (or close the splash, if it already
 * has).  See tools/owlanim for how the artwork is built.
 */
public class OwlSplashScreen extends JWindow {

    private static final int W     = 620;
    private static final int IMG_H = 285;
    private static final int BAR_H =  54;

    /**
     * Watchdog.  The animation ending is signalled by AWT (see
     * ImagePanel.imageUpdate); if that signal never arrives -- a decoder that
     * does not report it, a GIF that was rebuilt as an endless loop -- the
     * splash would sit there for ever, on top, with CirclePack running
     * invisibly behind it.  Clicking is the real escape hatch; this is the
     * backstop.  Generous: startup alone is ~12s and the animation ~13s.
     */
    private static final int ANIMATION_WATCHDOG_MS = 30_000;

    /**
     * How long the final image stays up before the splash goes.  AWT signals
     * the animation's end on REACHING its last frame, without waiting out that
     * frame's delay, so the closing hold the GIF was authored with is lost --
     * without this the owl would settle and the splash would vanish in the same
     * instant.  It is also what makes a click read as "jump to the end" rather
     * than as "dismiss".  Skipped if the animation finished a while ago.
     */
    private static final int FINAL_DWELL_MS = 550;

    private final JProgressBar progressBar;
    private final JLabel       statusLabel;
    private final ImagePanel   imagePanel;

    private boolean  animationFinished;
    private long     animationFinishedAt;
    private Runnable whenFinished;

    public OwlSplashScreen() {
        JPanel content = new JPanel(new BorderLayout());
        content.setBackground(Color.WHITE);

        imagePanel = new ImagePanel();
        content.add(imagePanel, BorderLayout.CENTER);

        // --- bottom status strip ---
        JPanel statusPanel = new JPanel(new BorderLayout(0, 4));
        statusPanel.setBorder(BorderFactory.createLineBorder(new Color(0, 0, 180), 2));
        statusPanel.setBackground(Color.WHITE);

        statusLabel = new JLabel("Starting...");
        statusLabel.setFont(statusLabel.getFont().deriveFont(15f));

        progressBar = new JProgressBar(0, 100);
        progressBar.setForeground(new Color(0, 0, 200));
        progressBar.setPreferredSize(new Dimension(0, 14));

        statusPanel.add(statusLabel, BorderLayout.NORTH);
        statusPanel.add(progressBar, BorderLayout.SOUTH);
        content.add(statusPanel, BorderLayout.SOUTH);

        // a click anywhere skips the rest of the animation.  The listener goes
        // on every child too: whichever component is under the pointer consumes
        // the event, so putting it only on the content pane would miss most of
        // the window.
        MouseAdapter skip = new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                skipAnimation();
            }
        };
        for (Component c : new Component[] { content, imagePanel, statusPanel,
                                             statusLabel, progressBar }) {
            c.addMouseListener(skip);
        }

        setContentPane(content);
        setSize(W, IMG_H + BAR_H);
        setLocationRelativeTo(null);

        if (!imagePanel.isAnimated()) {
            animationFinished = true;   // a still: nothing to wait for
        } else {
            Timer watchdog = new Timer(ANIMATION_WATCHDOG_MS, e -> animationEnded());
            watchdog.setRepeats(false);
            watchdog.start();
        }
    }

    // ===================== the animation =====================

    /** true once the animation has played out, or the user has skipped it */
    public boolean isAnimationFinished() {
        return animationFinished;
    }

    /**
     * Jump to the animation's last frame and treat it as finished.  Safe to
     * call at any time, including after it has already finished.
     */
    public void skipAnimation() {
        imagePanel.showFinalFrame();
        animationEnded();
    }

    /**
     * Run {@code task} once the animation has finished -- immediately, if it
     * already has.  EDT only; the callback runs on the EDT.  Only one task is
     * held, and it runs at most once.
     */
    public void whenAnimationFinished(Runnable task) {
        if (animationFinished) {
            runAfterDwell(task);
        } else {
            whenFinished = task;
        }
    }

    private void animationEnded() {
        if (animationFinished) {
            return;
        }
        animationFinished = true;
        animationFinishedAt = System.currentTimeMillis();
        // settle on the last image either way, so a skip and a play-through end
        // on exactly the same picture
        imagePanel.showFinalFrame();
        Runnable task = whenFinished;
        whenFinished = null;
        if (task != null) {
            runAfterDwell(task);
        }
    }

    /** run task once the final image has been up for FINAL_DWELL_MS */
    private void runAfterDwell(Runnable task) {
        long left = FINAL_DWELL_MS - (System.currentTimeMillis() - animationFinishedAt);
        if (left <= 0) {
            task.run();
            return;
        }
        Timer dwell = new Timer((int) left, e -> task.run());
        dwell.setRepeats(false);
        dwell.start();
    }

    private final class ImagePanel extends JPanel {

        // Loaded once and kept.  An animated GIF only keeps running if the SAME
        // Image instance is drawn repeatedly with this component as its
        // ImageObserver: AWT then calls imageUpdate as each frame is decoded,
        // and Component.imageUpdate repaints.  Building a new ImageIcon inside
        // paintComponent restarts image production every repaint, which freezes
        // it on frame 0.
        private final ImageIcon animation;  // null if there is no GIF
        private final ImageIcon still;      // its last frame, or the old still
        private boolean showStill;

        ImagePanel() {
            animation = load("/Owl_Splash.gif");
            still = load("/Owl_Splash_end.png", "/Owl_Splash.png");
            showStill = (animation == null);
            setPreferredSize(new Dimension(W, IMG_H));
            setBackground(Color.WHITE);
        }

        boolean isAnimated() {
            return animation != null;
        }

        void showFinalFrame() {
            if (still != null && !showStill) {
                showStill = true;
                repaint();
            }
        }

        private ImageIcon current() {
            return (showStill && still != null) ? still : animation;
        }

        /**
         * A GIF written with no netscape loop extension plays through once and
         * then reports ALLBITS -- that is the animation ending.  (An endless
         * one never does, which is what the watchdog above is for.)
         */
        @Override
        public boolean imageUpdate(Image img, int flags, int x, int y, int w, int h) {
            if (animation != null && img == animation.getImage()
                    && (flags & ImageObserver.ALLBITS) != 0) {
                SwingUtilities.invokeLater(OwlSplashScreen.this::animationEnded);
            }
            return super.imageUpdate(img, flags, x, y, w, h);
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            ImageIcon icon = current();
            if (icon == null) {
                g.setFont(g.getFont().deriveFont(Font.BOLD, 22f));
                g.setColor(new Color(30, 30, 40));
                g.drawString("Owl App", 150, getHeight() / 2);
                return;
            }
            double scale = Math.min(
                (double) getWidth()  / icon.getIconWidth(),
                (double) getHeight() / icon.getIconHeight()
            );
            int dw = (int)(icon.getIconWidth()  * scale);
            int dh = (int)(icon.getIconHeight() * scale);
            int x  = (getWidth()  - dw) / 2;
            int y  = (getHeight() - dh) / 2;
            Graphics2D g2 = (Graphics2D) g;
            g2.setRenderingHint(RenderingHints.KEY_INTERPOLATION,
                                RenderingHints.VALUE_INTERPOLATION_BICUBIC);
            g2.drawImage(icon.getImage(), x, y, dw, dh, this);
        }
    }

    /** the first of these resources that is on the classpath, else null */
    private static ImageIcon load(String... names) {
        for (String name : names) {
            URL url = OwlSplashScreen.class.getResource(name);
            if (url != null) {
                return new ImageIcon(url);
            }
        }
        return null;
    }

    // ===================== progress =====================

    /**
     * Shows a known percentage of progress (0-100) with the given status
     * message. Cancels indeterminate ("busy") mode if it was active.
     */
    public void setStatus(String message, int percent) {
        statusLabel.setText(message);
        progressBar.setIndeterminate(false);
        progressBar.setValue(percent);
    }

    /**
     * Shows the given status message with the bar animating in
     * indeterminate ("busy"/barber-pole) mode, for stretches of work with
     * no natural percentage checkpoints to report (e.g. PackControl's
     * initialization, which is one long uninstrumented call) — so the bar
     * visibly keeps moving instead of sitting frozen at whatever the last
     * setStatus(..., percent) value was for however long that work takes.
     */
    public void setBusy(String message) {
        statusLabel.setText(message);
        progressBar.setIndeterminate(true);
    }
}
