package ia32.eismont.image_editor_server.service.subsystem;

import org.springframework.stereotype.Component;
import java.awt.*;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;

@Component
public class TransformationEngine {

    public BufferedImage rotate(BufferedImage img, double angle) {
        // Нормалізація кута (0..360)
        double tempDeg = angle % 360;
        if (tempDeg < 0) tempDeg += 360;
        
        // --- ВИПРАВЛЕННЯ ---
        // Створюємо фінальну змінну, яку не будемо змінювати.
        // Саме її можна безпечно передавати в лямбди.
        final double deg = tempDeg; 

        int w = img.getWidth();
        int h = img.getHeight();

        // Обробка прямих кутів (90, 180, 270)
        if (Math.abs(deg - 180.0) < 0.1) {
            return createTransformed(img, w, h, at -> {
                at.translate(w, h);
                at.rotate(Math.PI);
            });
        }
        
        if (Math.abs(deg - 90.0) < 0.1 || Math.abs(deg - 270.0) < 0.1) {
            return createTransformed(img, h, w, at -> {
                at.translate((h - w) / 2.0, (w - h) / 2.0);
                // Використовуємо фінальну змінну 'deg'
                at.rotate(Math.toRadians(deg), w / 2.0, h / 2.0); 
            });
        }

        // Обробка довільних кутів
        double rads = Math.toRadians(deg);
        double sin = Math.abs(Math.sin(rads));
        double cos = Math.abs(Math.cos(rads));
        int newW = (int) Math.floor(w * cos + h * sin);
        int newH = (int) Math.floor(h * cos + w * sin);

        return createTransformed(img, newW, newH, at -> {
            at.translate((newW - w) / 2.0, (newH - h) / 2.0);
            at.rotate(rads, w / 2.0, h / 2.0);
        });
    }

    public BufferedImage resize(BufferedImage img, int newWidth, int newHeight) {
        return createTransformed(img, newWidth, newHeight, at -> {
            double sx = (double) newWidth / img.getWidth();
            double sy = (double) newHeight / img.getHeight();
            at.scale(sx, sy);
        });
    }

    public BufferedImage crop(BufferedImage img, int x, int y, int w, int h) {
        if (x < 0) x = 0;
        if (y < 0) y = 0;
        if (w <= 0 || h <= 0) return img;
        if (x + w > img.getWidth()) w = img.getWidth() - x;
        if (y + h > img.getHeight()) h = img.getHeight() - y;
        return img.getSubimage(x, y, w, h);
    }

    private BufferedImage createTransformed(BufferedImage src, int w, int h, TransformAction action) {
        BufferedImage dest = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = dest.createGraphics();
        
        g2d.setComposite(AlphaComposite.Clear);
        g2d.fillRect(0, 0, w, h);
        g2d.setComposite(AlphaComposite.SrcOver);

        g2d.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g2d.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        AffineTransform at = new AffineTransform();
        action.apply(at); // Викликаємо лямбду
        g2d.drawImage(src, at, null);
        g2d.dispose();
        
        return dest;
    }

    @FunctionalInterface
    private interface TransformAction {
        void apply(AffineTransform at);
    }
}