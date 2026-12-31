package org.kylebeep.legacyconnector.compat.waila;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.mcp.mobius.waila.addons.core.HUDHandlerBlocks;
import legacyconnector.v1_12_2.mcp.mobius.waila.addons.core.HUDHandlerEntities;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaDataAccessor;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaDataProvider;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.IWailaRegistrar;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.impl.ConfigHandler;
import legacyconnector.v1_12_2.mcp.mobius.waila.api.impl.ModuleRegistrar;
import legacyconnector.v1_12_2.mcp.mobius.waila.overlay.DisplayUtil;
import legacyconnector.v1_12_2.mcp.mobius.waila.utils.Constants;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.event.FMLInterModComms;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2 mods that register at Waila by message, and Waila's own handlers that mods extend. */
class WailaMessages1122Test {
    private static final IWailaDataProvider PROVIDER = new IWailaDataProvider() {};
    private static int calls;

    @BeforeAll
    static void boot(@TempDir Path gameDir) {
        GameForTests.boot();
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
    }

    /** Into Waila's queue: without a game nothing stands for Waila, and a message to a mod that is not there is dropped. */
    private static void send(String mod, String key, String value) {
        FMLInterModComms.mcc$receive(mod, key, value, "lctest");
    }

    public static void callback(IWailaRegistrar registrar) {
        calls++;
        registrar.registerHeadProvider(PROVIDER, WailaMessages1122Test.class);
    }

    @Test
    void theNamedMethodIsCalledOnce() {
        var reg = ModuleRegistrar.instance();
        String method = WailaMessages1122Test.class.getName() + ".callback";
        try {
            send("waila", "register", method);
            send("Waila", "Register", method);
            send("waila", "register", "no.such.Class.method");
            send("waila", "addconfig", "A Mod$$a_mod.option$$An option");
            assertEquals(1, Waila1122.processMessages());
            assertEquals(1, calls);
            assertTrue(reg.head.stream().anyMatch(r -> r.provider() == PROVIDER));
            assertEquals("An option", reg.getConfigKeys("A Mod").get("a_mod.option"));
            assertEquals(0, Waila1122.processMessages());
        } finally {
            reg.head.removeIf(r -> r.provider() == PROVIDER);
        }
    }

    /** An accessor that only knows its block. */
    private static IWailaDataAccessor looksAtStone() {
        return (IWailaDataAccessor) java.lang.reflect.Proxy.newProxyInstance(WailaMessages1122Test.class.getClassLoader(), new Class<?>[] {IWailaDataAccessor.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "getBlock" -> Blocks.STONE;
                    case "getBlockState" -> Blocks.STONE.getDefaultState();
                    case "getMetadata" -> 0;
                    default -> null;
                });
    }

    @Test
    void theBlockHandlerWritesNameAndMod() {
        var handler = new HUDHandlerBlocks();
        ItemStack stone = new ItemStack(Blocks.STONE);
        assertEquals(List.of(DisplayUtil.itemDisplayNameShort(stone)), handler.getWailaHead(stone, new ArrayList<>(), looksAtStone(), ModuleRegistrar.instance()));
        List<String> head;
        ConfigHandler.instance().setConfig("general", Constants.CFG_WAILA_METADATA, true);
        try {
            head = handler.getWailaHead(stone, new ArrayList<>(), looksAtStone(), ModuleRegistrar.instance());
        } finally {
            ConfigHandler.instance().setConfig("general", Constants.CFG_WAILA_METADATA, false);
        }
        assertEquals(DisplayUtil.itemDisplayNameShort(stone), head.get(0));
        assertTrue(head.get(0).startsWith("\u00a7f\u00a7f"), head.get(0));
        assertEquals("\u00a7r\u00a77[minecraft:stone@0]", head.get(1));
        assertEquals(List.of("\u00a79\u00a7oMinecraft"), handler.getWailaTail(stone, new ArrayList<>(), looksAtStone(), ModuleRegistrar.instance()));
        assertEquals(List.of(), handler.getWailaBody(stone, new ArrayList<>(), looksAtStone(), ModuleRegistrar.instance()), "the states are off");
        assertFalse(DisplayUtil.itemDisplayNameShort(new ItemStack(Items.APPLE)).contains("Unnamed"));
    }

    @Test
    void theEntityHandlersNumbersAreWailas() {
        assertEquals(20, HUDHandlerEntities.nhearts);
        assertEquals(40.0F, HUDHandlerEntities.maxhpfortext);
    }
}
