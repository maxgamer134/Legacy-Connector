package legacyconnector.v1_12_2.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentString;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.ScreenshotEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2 had written the picture when {@code saveScreenshot} returned, and answered with the chat line about it. */
class ScreenShotHelper1122Test {
    @TempDir
    Path folder;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static BufferedImage picture() {
        var image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(1, 0, 0xFF8800);
        return image;
    }

    @Test
    void theFileIsThereWhenTheCallReturns() throws Exception {
        var said = assertInstanceOf(TextComponentTranslation.class, ScreenShotHelper.mcc$save(folder.toFile(), "one.png", ScreenShotHelper1122Test::picture));
        assertEquals("screenshot.success", said.getKey());
        assertEquals(0xFFFF8800, javax.imageio.ImageIO.read(folder.resolve("screenshots/one.png").toFile()).getRGB(1, 0));
        ScreenShotHelper.mcc$save(folder.toFile(), null, ScreenShotHelper1122Test::picture);
        ScreenShotHelper.mcc$save(folder.toFile(), null, ScreenShotHelper1122Test::picture);
        try (var files = Files.list(folder.resolve("screenshots"))) {
            assertEquals(3, files.count(), "two in one second have different names");
        }
    }

    @Test
    void aFailureIsAnswered() {
        var said = assertInstanceOf(TextComponentTranslation.class, ScreenShotHelper.mcc$save(folder.toFile(), "two.png", () -> {
            throw new IllegalStateException("no picture");
        }));
        assertEquals("screenshot.failure", said.getKey());
        assertEquals("no picture", said.getFormatArgs()[0]);
    }

    public static final class Handler {
        final TextComponentString answer = new TextComponentString("not now");

        @SubscribeEvent
        public void taken(ScreenshotEvent event) {
            event.setCanceled(true);
            event.setResultMessage(answer);
        }
    }

    @Test
    void aHandlerMayCancelIt() {
        var handler = new Handler();
        MinecraftForge.EVENT_BUS.register(handler);
        try {
            assertSame(handler.answer, ScreenShotHelper.mcc$save(folder.toFile(), "three.png", ScreenShotHelper1122Test::picture));
            assertTrue(Files.notExists(folder.resolve("screenshots/three.png")));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(handler);
        }
    }
}
