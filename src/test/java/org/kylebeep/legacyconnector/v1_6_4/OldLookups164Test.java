package org.kylebeep.legacyconnector.v1_6_4;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.cpw.mods.fml.common.event.FMLInterModComms;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.item.Item;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.OldMods;
import org.kylebeep.legacyconnector.v1_6_4.bridge.ModLoaderHooks125;
import org.kylebeep.legacyconnector.v1_7_10.Platform1710;
import testmod1710.OldAnswers1710;

/** ModLoader's classes and hooks, messages between mods and tab icons, as Forge 1.4.7 to 1.6.4 had them. */
class OldLookups164Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static Class<?> ask(String version, String name) throws Throwable {
        Class<?> asker = version == null ? OldAnswers1710.Asker.class : OldMods.of(version, OldAnswers1710.Asker.class);
        try {
            return (Class<?>) asker.getMethod("ask", String.class).invoke(null, name);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    @Test
    void modLoaderIsThereForAModOfItsTime() throws Throwable {
        for (String version : List.of("1.6.4", "1.5.2", "1.4.7")) {
            assertSame(legacyconnector.v1_6_4.net.minecraft.src.ModLoader.class, ask(version, "ModLoader"));
            assertSame(legacyconnector.v1_6_4.net.minecraft.src.BaseMod.class, ask(version, "BaseMod"));
        }
        assertSame(legacyconnector.v1_6_4.net.minecraft.src.ModTextureStatic.class, ask("1.4.7", "ModTextureStatic"));
        assertThrows(ClassNotFoundException.class, () -> ask("1.6.4", "ModTextureStatic"));
        assertThrows(ClassNotFoundException.class, () -> ask("1.4.7", "ModLoaderMp"));
        assertThrows(ClassNotFoundException.class, () -> ask(null, "ModLoader"), "1.7.10 had none");
    }

    @Test
    void aMessageCallbackIsAHandler() throws Exception {
        Method handler = Platform1710.class.getDeclaredMethod("isLifecycleHandler", Method.class);
        handler.setAccessible(true);
        assertTrue((boolean) handler.invoke(null, OldAnswers1710.Main.class.getMethod("messages", FMLInterModComms.IMCEvent.class)));
        assertFalse((boolean) handler.invoke(null, OldAnswers1710.Main.class.getMethod("other", FMLInterModComms.IMCEvent.class)));
    }

    @Test
    void aTabThatNamesNoItemShowsStone() {
        assertSame(Item.getItemFromBlock((Block) Blocks.stone), new OldAnswers1710.Tab().getTabIconItem());
    }

    /** FML's BaseModTicker: a hook that uses the clock once per tick, any other every frame, and no hook again that answered false. */
    @Test
    void aHookIsAskedPerTickOrPerFrameAndGoesWithItsNo() {
        var hooks = new ModLoaderHooks125.Hooks<String>();
        hooks.add("clock", true);
        hooks.add("frame", false);
        hooks.add("once", false);
        hooks.add("screen", false);
        List<String> calls = new ArrayList<>();
        for (boolean ticked : new boolean[] {false, true, false}) {
            hooks.run(m -> !m.equals("screen"), m -> ticked, m -> {
                calls.add(m);
                return !m.equals("once");
            });
        }
        assertEquals(List.of("frame", "once", "clock", "frame", "frame"), calls);
        assertEquals(3, hooks.size(), "one that was not asked stays");
        hooks.runEach(m -> m.equals("clock"), m -> false);
        assertEquals(2, hooks.size());
    }

    @Test
    void theProfessionIsRegisteredWithItsSkin() {
        ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.VILLAGER_PROFESSION).unfreeze();
        var villagers = legacyconnector.v1_7_10.cpw.mods.fml.common.registry.VillagerRegistry.instance();
        legacyconnector.v1_6_4.forward.Forward152Calls.registerVillagerType(villagers, 5417, "/mods/oldanswers/villager.png");
        assertTrue(legacyconnector.v1_7_10.cpw.mods.fml.common.registry.VillagerRegistry.getRegisteredVillagers().contains(5417));
    }
}
