package faang.school.postservice.service.picture;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import faang.school.postservice.exception.DataValidationException;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Map;
import java.util.zip.CRC32;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PictureProcessorTest {
    private final PictureProcessor processor = new PictureProcessor();

    @Test
    void savesWholePictureAsJpgInTwoSizes() throws IOException {
        Map<PictureSize, byte[]> pictures = processor.process(write(picture(3000, 1500), "png"));

        for (PictureSize size : PictureSize.values()) {
            byte[] file = pictures.get(size);
            assertEquals((byte) 0xFF, file[0]);
            assertEquals((byte) 0xD8, file[1]);
            assertSize(size.getPixels(), size.getPixels() / 2, read(file));
        }
    }

    @Test
    void doesNotEnlargeSmallPictures() throws IOException {
        assertSize(80, 50, read(processor.process(write(picture(80, 50), "jpg")).get(PictureSize.LARGE)));
    }

    @Test
    void keepsVeryNarrowPictures() throws IOException {
        assertSize(1, 800, read(processor.process(write(picture(1, 5000), "png")).get(PictureSize.SMALL)));
    }

    @Test
    void makesTransparentPartsWhite() throws IOException {
        byte[] png = write(new BufferedImage(200, 200, BufferedImage.TYPE_INT_ARGB), "png");

        assertEquals(Color.WHITE.getRGB(), read(processor.process(png).get(PictureSize.SMALL)).getRGB(40, 40));
    }

    /** The red corner starts at the top left. */
    @ParameterizedTest
    @CsvSource({"1, left, top", "2, right, top", "3, right, bottom", "4, left, bottom",
            "5, left, top", "6, right, top", "7, right, bottom", "8, left, bottom"})
    void turnsPhotosUpright(int orientation, String side, String end) throws IOException {
        byte[] photo = withExif(write(picture(800, 400), "jpg"), orientation);

        BufferedImage result = read(processor.process(photo).get(PictureSize.SMALL));

        assertSize(orientation < 5 ? 800 : 400, orientation < 5 ? 400 : 800, result);
        for (String x : new String[]{"left", "right"}) {
            for (String y : new String[]{"top", "bottom"}) {
                Color corner = new Color(result.getRGB(x.equals("left") ? 60 : result.getWidth() - 60,
                        y.equals("top") ? 60 : result.getHeight() - 60));
                assertEquals(x.equals(side) && y.equals(end), corner.getRed() > 200 && corner.getBlue() < 60,
                        x + " " + y + " " + corner);
            }
        }
    }

    @Test
    void removesHiddenDetails() throws IOException {
        byte[] photo = withExif(write(picture(300, 300), "jpg"), 1);
        assertTrue(contains(photo, "Exif"));

        processor.process(photo).values().forEach(file -> assertFalse(contains(file, "Exif")));
    }

    @Test
    void refusesOtherAndDamagedFiles() throws IOException {
        byte[] jpg = write(picture(300, 300), "jpg");
        byte[] png = write(picture(300, 300), "png");

        assertRefused("<svg><script>alert(1)</script></svg>".getBytes(StandardCharsets.UTF_8));
        assertRefused(new byte[0]);
        assertRefused(write(picture(300, 300), "gif"));
        assertRefused(Arrays.copyOf(jpg, 100));
        assertRefused(Arrays.copyOf(png, 60));
    }

    @Test
    void refusesHugePictureInSmallFile() throws IOException {
        byte[] png = write(picture(10, 10), "png");
        // Claims to be 50000 x 50000 pixels
        ByteBuffer.wrap(png).putInt(16, 50_000).putInt(20, 50_000);
        CRC32 crc = new CRC32();
        crc.update(png, 12, 17);
        ByteBuffer.wrap(png).putInt(29, (int) crc.getValue());

        assertRefused(png);
    }

    private static void assertSize(int width, int height, BufferedImage picture) {
        assertEquals(width, picture.getWidth());
        assertEquals(height, picture.getHeight());
    }

    private void assertRefused(byte[] file) {
        assertThrows(DataValidationException.class, () -> processor.process(file));
    }

    private static BufferedImage picture(int width, int height) {
        BufferedImage picture = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = picture.createGraphics();
        graphics.setColor(Color.BLUE);
        graphics.fillRect(0, 0, width, height);
        graphics.setColor(Color.RED);
        graphics.fillRect(0, 0, width / 2, height / 2);
        graphics.dispose();
        return picture;
    }

    private static byte[] withExif(byte[] jpg, int orientation) {
        byte[] exif = {(byte) 0xFF, (byte) 0xE1, 0, 34, 'E', 'x', 'i', 'f', 0, 0, 'M', 'M', 0, 42, 0, 0, 0, 8,
                0, 1, 1, 0x12, 0, 3, 0, 0, 0, 1, 0, (byte) orientation, 0, 0, 0, 0, 0, 0};
        return ByteBuffer.allocate(jpg.length + exif.length)
                .put(jpg, 0, 2).put(exif).put(jpg, 2, jpg.length - 2).array();
    }

    private static boolean contains(byte[] file, String text) {
        return new String(file, StandardCharsets.ISO_8859_1).contains(text);
    }

    private static byte[] write(BufferedImage picture, String format) throws IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        assertTrue(ImageIO.write(picture, format, output));
        return output.toByteArray();
    }

    private static BufferedImage read(byte[] file) throws IOException {
        return ImageIO.read(new ByteArrayInputStream(file));
    }
}
