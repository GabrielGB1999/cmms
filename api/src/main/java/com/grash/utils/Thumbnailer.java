package com.grash.utils;

import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.ImageReadParam;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteOrder;
import java.util.Iterator;

public final class Thumbnailer {
    static final int MAX_SIDE = 320;
    private static final long MAX_PIXELS = 50_000_000;

    private Thumbnailer() {
    }

    /**
     * Shrinks an image to {@link #MAX_SIDE} on its long side: PNG when it has an alpha channel, JPEG otherwise.
     *
     * @return null when ImageIO can't read the format, or the image is already small enough to be its own thumbnail
     */
    // One at a time: the decoder holds a progressive JPEG whole, up to 6 bytes per pixel, whatever the subsampling.
    public static synchronized MultipartFile create(InputStream image) throws IOException {
        try (ImageInputStream input = ImageIO.createImageInputStream(image)) {
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) return null;
            ImageReader reader = readers.next();
            try {
                reader.setInput(input);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                int longSide = Math.max(width, height);
                if (longSide <= MAX_SIDE) return null;
                if ((long) width * height > MAX_PIXELS)
                    throw new IOException("Image too large to decode: " + width + "x" + height);
                // Skip pixels while decoding, so most big photos are never held in memory at full size.
                int step = Math.max(1, longSide / (MAX_SIDE * 4));
                ImageReadParam param = reader.getDefaultReadParam();
                param.setSourceSubsampling(step, step, 0, 0);
                return encode(rotate(shrink(reader.read(0, param)), exifOrientation(input)));
            } finally {
                reader.dispose();
            }
        }
    }

    // Halves repeatedly: bilinear scaling only looks at neighbouring pixels, so one big step leaves jagged edges.
    private static BufferedImage shrink(BufferedImage image) {
        int longSide = Math.max(image.getWidth(), image.getHeight());
        int target = Math.max(MAX_SIDE, (longSide + 1) / 2);
        double scale = Math.min(1, (double) target / longSide);
        int width = Math.max(1, (int) Math.round(image.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(image.getHeight() * scale));
        BufferedImage result = blank(image, width, height);
        Graphics2D graphics = result.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        graphics.drawImage(image, 0, 0, width, height, null);
        graphics.dispose();
        return target > MAX_SIDE ? shrink(result) : result;
    }

    private static BufferedImage rotate(BufferedImage image, int orientation) {
        // shortcut: mirrored EXIF orientations (2, 4, 5, 7) are left as is, handle them if a camera turns up using them
        int quarterTurns = orientation == 6 ? 1 : orientation == 3 ? 2 : orientation == 8 ? 3 : 0;
        if (quarterTurns == 0) return image;
        boolean sideways = quarterTurns != 2;
        BufferedImage result = blank(image, sideways ? image.getHeight() : image.getWidth(),
                sideways ? image.getWidth() : image.getHeight());
        Graphics2D graphics = result.createGraphics();
        graphics.translate(result.getWidth() / 2.0, result.getHeight() / 2.0);
        graphics.rotate(quarterTurns * Math.PI / 2);
        graphics.translate(-image.getWidth() / 2.0, -image.getHeight() / 2.0);
        graphics.drawImage(image, 0, 0, null);
        graphics.dispose();
        return result;
    }

    private static BufferedImage blank(BufferedImage like, int width, int height) {
        return new BufferedImage(width, height, like.getColorModel().hasAlpha()
                ? BufferedImage.TYPE_INT_ARGB : BufferedImage.TYPE_INT_RGB);
    }

    private static MultipartFile encode(BufferedImage image) throws IOException {
        String format = image.getColorModel().hasAlpha() ? "png" : "jpg";
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, format, output);
        return new MultipartFileImpl(output.toByteArray(), "thumbnail." + format);
    }

    // Phones store photos sideways plus an EXIF orientation tag, which browsers apply and ImageIO ignores.
    // Read by hand: ImageIO's metadata API rejects JPEGs whose EXIF segment comes before the JFIF one.
    private static int exifOrientation(ImageInputStream input) {
        try {
            input.seek(0);
            if (input.readUnsignedShort() != 0xFFD8) return 1; // not a JPEG
            int marker;
            while ((marker = input.readUnsignedShort()) >= 0xFFC0 && marker != 0xFFDA) { // 0xFFDA: pixels start
                long segment = input.getStreamPosition();
                int length = input.readUnsignedShort();
                if (marker == 0xFFE1 && input.readInt() == 0x45786966) { // "Exif"
                    long tiff = segment + 8;
                    input.seek(tiff);
                    input.setByteOrder(input.readUnsignedShort() == 0x4949 // "II"
                            ? ByteOrder.LITTLE_ENDIAN : ByteOrder.BIG_ENDIAN);
                    input.seek(tiff + 4);
                    input.seek(tiff + input.readUnsignedInt());
                    for (int entries = input.readUnsignedShort(); entries > 0; entries--) {
                        int tag = input.readUnsignedShort();
                        input.skipBytes(6);
                        int value = input.readUnsignedShort();
                        input.skipBytes(2);
                        if (tag == 0x0112) return value;
                    }
                    return 1;
                }
                input.seek(segment + length);
            }
        } catch (IOException | RuntimeException malformedMetadata) {
            // The picture itself decoded fine; show it unrotated.
        }
        return 1;
    }
}
