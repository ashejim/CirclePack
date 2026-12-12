package frames;

import javax.swing.*;
import java.awt.*;
import java.net.URL;

/**
 * Borderless splash window.
 * Top area  : Owl_Splash.gif (animated) or Owl_Splash.png, scaled to fit.
 * Bottom strip: status label + progress bar.
 */
public class OwlSplashScreen extends JWindow {

    private static final int W     = 620;
    private static final int IMG_H = 285;
    private static final int BAR_H =  54;

    private final JProgressBar progressBar;
    private final JLabel       statusLabel;

    public OwlSplashScreen() {
        JPanel content = new JPanel(new BorderLayout());
        content.setBackground(Color.WHITE);

        content.add(buildImagePanel(), BorderLayout.CENTER);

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

        setContentPane(content);
        setSize(W, IMG_H + BAR_H);
        setLocationRelativeTo(null);
    }

    private JPanel buildImagePanel() {
        return new JPanel() {
            // Loaded once and kept.  An animated GIF only keeps animating if the
            // SAME Image instance is drawn repeatedly with this component as the
            // ImageObserver: AWT then calls imageUpdate with FRAMEBITS as each
            // frame is decoded, and Component.imageUpdate repaints.  Building a
            // new ImageIcon inside paintComponent (as this used to) restarts
            // image production on every repaint, which freezes it on frame 0.
            private final ImageIcon icon = loadSplashIcon();

            {
                setPreferredSize(new Dimension(W, IMG_H));
                setBackground(Color.WHITE);
            }

            @Override
            protected void paintComponent(Graphics g) {
                super.paintComponent(g);
                if (icon == null) {
                    g.setFont(g.getFont().deriveFont(Font.BOLD, 22f));
                    g.setColor(new Color(30, 30, 40));
                    g.drawString("Owl App", 150, getHeight() / 2);
                    return;
                }
                double    scale = Math.min(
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
        };
    }

    /**
     * The animated splash (the owl waving) if it is on the classpath, else the
     * still one; null if neither, in which case the panel draws a text
     * placeholder.  Both are built by tools/owlanim -- see its README.
     */
    private static ImageIcon loadSplashIcon() {
        for (String name : new String[] { "/Owl_Splash.gif", "/Owl_Splash.png" }) {
            URL url = OwlSplashScreen.class.getResource(name);
            if (url != null) {
                return new ImageIcon(url);
            }
        }
        return null;
    }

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
