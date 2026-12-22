package com.grash.utils;

import org.junit.jupiter.api.Test;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;

import static org.junit.jupiter.api.Assertions.*;

class ThumbnailerTest {

    /** Left half red, right half blue (translucent when the type has alpha). */
    private static byte[] image(int width, int height, int type, String format) throws IOException {
        BufferedImage image = new BufferedImage(width, height, type);
        Graphics2D graphics = image.createGraphics();
        graphics.setColor(Color.RED);
        graphics.fillRect(0, 0, width / 2, height);
        graphics.setColor(new Color(0, 0, 255, 128));
        graphics.fillRect(width / 2, 0, width - width / 2, height);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, format, output);
        return output.toByteArray();
    }

    /** Inserts an EXIF segment holding only the orientation tag right after the JPEG start marker. */
    private static byte[] withOrientation(byte[] jpeg, int orientation) {
        ByteBuffer exif = ByteBuffer.allocate(jpeg.length + 36);
        exif.put(jpeg, 0, 2);
        exif.putShort((short) 0xFFE1).putShort((short) 34).put("Exif\0\0".getBytes());
        exif.put("MM".getBytes()).putShort((short) 42).putInt(8);
        exif.putShort((short) 1);
        exif.putShort((short) 0x0112).putShort((short) 3).putInt(1).putShort((short) orientation).putShort((short) 0);
        exif.putInt(0);
        exif.put(jpeg, 2, jpeg.length - 2);
        return exif.array();
    }

    private static MultipartFile thumbnail(byte[] image) throws IOException {
        return Thumbnailer.create(new ByteArrayInputStream(image));
    }

    private static BufferedImage decode(MultipartFile file) throws IOException {
        return ImageIO.read(file.getInputStream());
    }

    @Test
    void aPhotoBecomesASmallJpeg() throws IOException {
        MultipartFile thumbnail = thumbnail(image(4000, 3000, BufferedImage.TYPE_INT_RGB, "jpg"));

        assertEquals("image/jpeg", thumbnail.getContentType());
        assertEquals(320, decode(thumbnail).getWidth());
        assertEquals(240, decode(thumbnail).getHeight());
    }

    @Test
    void transparencyIsKeptAsPng() throws IOException {
        MultipartFile thumbnail = thumbnail(image(500, 1000, BufferedImage.TYPE_INT_ARGB, "png"));

        assertEquals("image/png", thumbnail.getContentType());
        BufferedImage decoded = decode(thumbnail);
        assertEquals(160, decoded.getWidth());
        assertEquals(320, decoded.getHeight());
        assertEquals(255, new Color(decoded.getRGB(20, 160), true).getAlpha());
        assertEquals(128, new Color(decoded.getRGB(140, 160), true).getAlpha(), 2);
    }

    @Test
    void aSidewaysPhonePhotoIsTurnedUpright() throws IOException {
        byte[] photo = image(1000, 500, BufferedImage.TYPE_INT_RGB, "jpg");

        BufferedImage clockwise = decode(thumbnail(withOrientation(photo, 6)));
        assertEquals(160, clockwise.getWidth());
        assertEquals(320, clockwise.getHeight());
        assertTrue(new Color(clockwise.getRGB(80, 40)).getRed() > 200, "the left edge must end up on top");

        BufferedImage counterClockwise = decode(thumbnail(withOrientation(photo, 8)));
        assertTrue(new Color(counterClockwise.getRGB(80, 280)).getRed() > 200, "the left edge must end up below");

        BufferedImage upsideDown = decode(thumbnail(withOrientation(photo, 3)));
        assertEquals(320, upsideDown.getWidth());
        assertTrue(new Color(upsideDown.getRGB(280, 80)).getRed() > 200, "the left edge must end up on the right");
    }

    @Test
    void smallImagesAndOtherFilesHaveNoThumbnail() throws IOException {
        assertNull(thumbnail(image(320, 200, BufferedImage.TYPE_INT_RGB, "jpg")));
        assertNull(thumbnail("just text".getBytes()));
    }

    @Test
    void refusesToDecodeAnImageOverThePixelLimit() throws IOException {
        byte[] png = image(400, 400, BufferedImage.TYPE_INT_RGB, "png");
        ByteBuffer.wrap(png).putInt(16, 7_100).putInt(20, 7_100);

        IOException exception = assertThrows(IOException.class, () -> thumbnail(png));
        assertTrue(exception.getMessage().contains("too large"));
    }
}
