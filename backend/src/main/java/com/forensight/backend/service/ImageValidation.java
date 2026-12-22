package com.forensight.backend.service;

import java.io.IOException;
import java.io.InputStream;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;

/** Validate the actual image format and dimensions before allocating decoded pixels. */
final class ImageValidation {
    static final long MAX_PIXELS = 12_500_000;
    static final int MAX_SIDE = 8192;

    private ImageValidation() {}

    static void validate(InputStream input, boolean jpeg) throws IOException {
        try (ImageInputStream stream = ImageIO.createImageInputStream(input)) {
            if (stream == null) throw new IllegalArgumentException("Unreadable image.");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(stream);
            if (!readers.hasNext()) throw new IllegalArgumentException("Unreadable image.");
            ImageReader reader = readers.next();
            try {
                reader.setInput(stream, true, true);
                String format = reader.getFormatName();
                if (!(jpeg ? "JPEG" : "PNG").equalsIgnoreCase(format)) {
                    throw new IllegalArgumentException("Image contents do not match the file extension.");
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_SIDE || height > MAX_SIDE
                        || (long) width * height > MAX_PIXELS) {
                    throw new IllegalArgumentException("Image exceeds the 12.5 megapixel or 8192-pixel-side limit.");
                }
                if (reader.read(0) == null) throw new IllegalArgumentException("Unreadable image.");
            } finally {
                reader.dispose();
            }
        } catch (javax.imageio.IIOException ex) {
            throw new IllegalArgumentException("Malformed or unreadable image.", ex);
        }
    }
}
