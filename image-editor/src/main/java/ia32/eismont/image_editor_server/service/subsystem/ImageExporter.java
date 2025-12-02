package ia32.eismont.image_editor_server.service.subsystem;

import org.springframework.stereotype.Component;
import javax.imageio.*;
import javax.imageio.stream.ImageOutputStream;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;

@Component
public class ImageExporter {
    public byte[] export(BufferedImage image, String formatName, float quality) throws IOException {
        if (formatName.equalsIgnoreCase("jpg") || formatName.equalsIgnoreCase("bmp")) {
            BufferedImage newImage = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_RGB);
            newImage.createGraphics().drawImage(image, 0, 0, java.awt.Color.WHITE, null);
            image = newImage;
        }
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            if (formatName.equalsIgnoreCase("jpg")) {
                Iterator<ImageWriter> writers = ImageIO.getImageWritersByFormatName("jpg");
                if (writers.hasNext()) {
                    ImageWriter writer = writers.next();
                    try (ImageOutputStream ios = ImageIO.createImageOutputStream(baos)) {
                        writer.setOutput(ios);
                        ImageWriteParam param = writer.getDefaultWriteParam();
                        if (param.canWriteCompressed()) {
                            param.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
                            param.setCompressionQuality(quality);
                        }
                        writer.write(null, new IIOImage(image, null, null), param);
                        writer.dispose();
                    }
                }
            } else {
                ImageIO.write(image, formatName, baos);
            }
            return baos.toByteArray();
        }
    }
}