package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Map;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.OptionInstance;
import net.minecraft.client.Options;
import net.minecraft.world.entity.player.PlayerModelPart;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/**
 * A key registered at client setup, and a mod that reads options.txt itself, while the window still has its first size (no GUI scale above 2 fits): the game's
 * own {@code Options.load} on a real file with scale 4.
 */
class OptionsFileTest {
    @TempDir
    Path dir;
    private Options options;
    private Object before;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static sun.misc.Unsafe unsafe() throws ReflectiveOperationException {
        Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        return (sun.misc.Unsafe) f.get(null);
    }

    @SuppressWarnings("removal")
    private static void put(Object target, Class<?> owner, String name, Object value) throws ReflectiveOperationException {
        unsafe().putObject(target, unsafe().objectFieldOffset(owner.getDeclaredField(name)), value);
    }

    private static Field instance() throws ReflectiveOperationException {
        Field f = Minecraft.class.getDeclaredField("instance");
        f.setAccessible(true);
        return f;
    }

    @BeforeEach
    void aStartingGame() throws Exception {
        Path file = dir.resolve("options.txt");
        Files.writeString(file, "version:3955\nguiScale:4\nkey_key.test.late:key.keyboard.k\n");
        Minecraft mc = (Minecraft) unsafe().allocateInstance(Minecraft.class);
        options = (Options) unsafe().allocateInstance(Options.class);
        put(mc, Minecraft.class, "fixerUpper", net.minecraft.util.datafix.DataFixers.getDataFixer());
        put(mc, Minecraft.class, "options", options);
        put(options, Options.class, "minecraft", mc);
        put(options, Options.class, "optionsFile", file.toFile());
        put(options, Options.class, "keyMappings", new KeyMapping[0]);
        put(options, Options.class, "modelParts", EnumSet.allOf(PlayerModelPart.class));
        put(options, Options.class, "soundSourceVolumes", Map.of());
        put(options, Options.class, "framerateLimit", new OptionInstance<>("options.framerateLimit", OptionInstance.noTooltip(), (c, v) -> c,
                new OptionInstance.IntRange(1, 26), 12, v -> {}));
        OptionInstance<Integer> scale = new OptionInstance<>("options.guiScale", OptionInstance.noTooltip(), (c, v) -> c,
                new OptionInstance.ClampingLazyMaxIntRange(0, () -> 2, 2147483646), 0, v -> {});
        scale.value = 4; // as the game read it before it ran
        put(options, Options.class, "guiScale", scale);
        before = instance().get(null);
        instance().set(null, mc);
    }

    @AfterEach
    void theGameBefore() throws Exception {
        instance().set(null, before);
    }

    @Test
    void aLateKeyGetsItsSavedKeyAndTheScaleStays() {
        KeyMapping key = new KeyMapping("key.test.late", InputConstants.KEY_G, "key.categories.misc");
        OptionsFile.addKey(options, key);
        assertEquals("key.keyboard.k", key.saveString());
        assertEquals(4, options.guiScale().get());
        assertEquals(1, options.keyMappings.length);
        OptionsFile.addKey(options, key);
        assertEquals(1, options.keyMappings.length, "once");
    }

    @Test
    void forgesClientRegistryLeavesTheScale() {
        legacyconnector.v1_20_1.net.minecraftforge.client.ClientRegistry.drain();
        KeyMapping key = new KeyMapping("key.test.late", InputConstants.KEY_G, "key.categories.misc");
        legacyconnector.v1_20_1.net.minecraftforge.client.ClientRegistry.registerKeyBinding(key);
        assertEquals("key.keyboard.k", key.saveString());
        assertEquals(4, options.guiScale().get());
    }

    @Test
    void theGameItselfWouldLimitIt() {
        options.load();
        assertEquals(2, options.guiScale().get(), "what the readings here must not do");
    }

    @Test
    void anOldModsReadingTakesTheScaleOfTheFile() {
        options.guiScale().value = 1;
        OptionsFile.load(options);
        assertEquals(4, options.guiScale().get());
    }

    @Test
    void theLineOfTheFile() throws Exception {
        Path file = dir.resolve("some.txt");
        assertEquals(-1, OptionsFile.savedGuiScale(file.toFile()), "no file");
        Files.write(file, new byte[] {'l', 'a', 's', 't', ':', (byte) 0xFC, '\r', '\n', 'g', 'u', 'i', 'S', 'c', 'a', 'l', 'e', ':', '0', '\r', '\n'});
        assertEquals(0, OptionsFile.savedGuiScale(file.toFile()), "automatic");
        Files.writeString(file, "guiScale:big\n");
        assertEquals(-1, OptionsFile.savedGuiScale(file.toFile()));
        assertTrue(Files.exists(file));
    }
}
