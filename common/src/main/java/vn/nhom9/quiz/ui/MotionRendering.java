package vn.nhom9.quiz.ui;

import javax.swing.JComponent;
import javax.swing.RepaintManager;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.geom.NoninvertibleTransformException;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

/** Native-size painting helpers. Animation never changes a font's device scale. */
public final class MotionRendering {
    private static final Map<BufferedImage, Scale> CAPTURES = Collections.synchronizedMap(new WeakHashMap<>());
    private MotionRendering() { }

    /**
     * Manual animation layers bypass Swing's normal parent painting traversal.
     * Disable only the nested buffer dispatch, otherwise a JPanel can paint into
     * the ancestor's shared buffer at the wrong origin and duplicate whole cards.
     * This keeps the normal paint/font path; it does not enable printing mode.
     */
    public static void paintLive(JComponent component, Graphics2D graphics) {
        withoutNestedBuffer(component, () -> component.paint(graphics));
    }

    private static void withoutNestedBuffer(Component component, Runnable painter) {
        RepaintManager manager = RepaintManager.currentManager(component);
        boolean buffered = manager.isDoubleBufferingEnabled();
        if (buffered) manager.setDoubleBufferingEnabled(false);
        try { painter.run(); }
        finally { if (buffered) manager.setDoubleBufferingEnabled(true); }
    }

    /** Snap the added movement, preserving the stationary glyphs' subpixel phase. */
    public static void translate(Graphics2D graphics, double x, double y) {
        AffineTransform transform = graphics.getTransform();
        Point2D delta = transform.deltaTransform(new Point2D.Double(x, y), null);
        delta.setLocation(Math.rint(delta.getX()), Math.rint(delta.getY()));
        try {
            Point2D logical = transform.createInverse().deltaTransform(delta, null);
            graphics.translate(logical.getX(), logical.getY());
        } catch (NoninvertibleTransformException ignored) {
            graphics.translate(Math.rint(x), Math.rint(y));
        }
    }

    public static BufferedImage capture(Component component, int imageType) {
        return capture(component, imageType, component::paint);
    }

    /** Rasterize at the monitor's actual pixel density, including125/150/200% DPI. */
    public static BufferedImage capture(Component component, int imageType, Consumer<Graphics2D> painter) {
        GraphicsConfiguration configuration = component.getGraphicsConfiguration();
        AffineTransform transform = configuration == null ? new AffineTransform() : configuration.getDefaultTransform();
        double sx = Math.max(1e-6, Math.abs(transform.getScaleX()));
        double sy = Math.max(1e-6, Math.abs(transform.getScaleY()));
        int width = Math.max(1, (int)Math.ceil(component.getWidth() * sx));
        int height = Math.max(1, (int)Math.ceil(component.getHeight() * sy));
        if ((long)width * height > 48_000_000) throw new IllegalArgumentException("Animation capture is too large.");
        BufferedImage image = new BufferedImage(width, height, imageType);
        Graphics2D graphics = image.createGraphics();
        graphics.scale(sx, sy); Theme.quality(graphics);
        try { withoutNestedBuffer(component, () -> painter.accept(graphics)); }
        finally { graphics.dispose(); }
        CAPTURES.put(image, new Scale(sx, sy));
        return image;
    }

    /** Map stored device pixels back one-to-one; do not resample a low-DPI bitmap. */
    public static void drawImage(Graphics2D graphics, BufferedImage image, int logicalWidth, int logicalHeight) {
        Scale scale = CAPTURES.get(image);
        if (scale == null) scale = new Scale(image.getWidth() / (double)Math.max(1, logicalWidth),
                image.getHeight() / (double)Math.max(1, logicalHeight));
        Graphics2D copy = (Graphics2D)graphics.create();
        copy.clipRect(0, 0, logicalWidth, logicalHeight);
        copy.drawImage(image, AffineTransform.getScaleInstance(1 / scale.x, 1 / scale.y), null);
        copy.dispose();
    }
    private record Scale(double x, double y) { }
}
