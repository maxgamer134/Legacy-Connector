package legacyconnector.v1_12_2.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.text.TextComponentTranslation;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.ScreenshotEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** Answers of 1.12.2's utility classes, as its bytecode gives them. */
class SmallThings1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void anIdMapCountsItsObjects() {
        var map = new ObjectIntIdentityMap<Object>();
        Object a = new Object(), b = new Object();
        map.put(a, 0);
        map.put(b, 5);
        assertEquals(2, map.size());
        assertEquals(5, map.get(b));
        assertNull(map.getByValue(3));
    }

    @Test
    void aSpawnerEntryWritesAWholeId() {
        var data = new NBTTagCompound();
        data.setString("id", "Zombie");
        var tag = new WeightedSpawnerEntity(4, data).toCompoundTag();
        assertEquals("minecraft:zombie", tag.getCompoundTag("Entity").getString("id"));
        assertEquals(4, tag.getInteger("Weight"));
        assertEquals("minecraft:pig", new WeightedSpawnerEntity(1, new NBTTagCompound()).toCompoundTag().getCompoundTag("Entity").getString("id"));
        data.setString("id", "some:beast");
        assertEquals("some:beast", new WeightedSpawnerEntity(4, data).toCompoundTag().getCompoundTag("Entity").getString("id"));
    }

    public static final class Shots {
        File given, instead;
        boolean refuse;

        @SubscribeEvent
        public void on(ScreenshotEvent e) {
            given = e.getScreenshotFile();
            if (instead != null) e.setScreenshotFile(instead);
            e.setCanceled(refuse);
        }
    }

    /** The picture is on the disk when the call returns, and the message names the file. */
    @Test
    void aScreenshotIsWrittenAtOnce(@TempDir Path folder) throws Exception {
        var shots = new Shots();
        MinecraftForge.EVENT_BUS.register(shots);
        try {
            var picture = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
            var said = assertInstanceOf(TextComponentTranslation.class, ScreenShotHelper.mcc$save(folder.toFile(), "one.png", () -> picture));
            assertEquals("screenshot.success", said.getKey());
            var one = folder.resolve("screenshots").resolve("one.png");
            assertEquals(3, javax.imageio.ImageIO.read(one.toFile()).getWidth());
            assertEquals(one.toFile().getCanonicalFile(), shots.given);

            ScreenShotHelper.mcc$save(folder.toFile(), null, () -> picture);
            assertTrue(shots.given.getName().matches("\\d{4}-\\d\\d-\\d\\d_\\d\\d\\.\\d\\d\\.\\d\\d(_\\d+)?\\.png"), shots.given.getName());

            shots.instead = folder.resolve("mine.png").toFile();
            ScreenShotHelper.mcc$save(folder.toFile(), "two.png", () -> picture);
            assertTrue(Files.isRegularFile(folder.resolve("mine.png")));
            assertTrue(Files.notExists(folder.resolve("screenshots").resolve("two.png")));

            shots.instead = null;
            shots.refuse = true;
            assertEquals("Screenshot canceled", ScreenShotHelper.mcc$save(folder.toFile(), "three.png", () -> picture).getUnformattedText());
            assertTrue(Files.notExists(folder.resolve("screenshots").resolve("three.png")));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(shots);
        }
        var failed = assertInstanceOf(TextComponentTranslation.class, ScreenShotHelper.mcc$save(folder.toFile(), "four.png", () -> {
            throw new IllegalStateException("no picture");
        }));
        assertEquals("screenshot.failure", failed.getKey());
    }
}
