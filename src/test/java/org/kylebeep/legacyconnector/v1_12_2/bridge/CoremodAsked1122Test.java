package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import askedmod.AskedContainers;
import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiIngameMenu;
import legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerWorkbench;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/** The places made from the hook list for methods each class of a family has: which keys they ask for and which class's hooks an object gets. */
class CoremodAsked1122Test {
    private static final String REACH = "(Lnet/minecraft/entity/player/EntityPlayer;)Z", BENCH = "net/minecraft/inventory/ContainerWorkbench";

    @Test
    void theListIsSortedByClass() {
        var listed = List.of(BENCH + ".func_75145_c" + REACH + "#after:aload 0", BENCH + ".func_75145_c" + REACH + "#tail",
                "swapped:net/minecraft/inventory/ContainerChest.func_75145_c" + REACH + "#tail",
                BENCH + ".func_75142_b()V#head", "net/minecraft/block/Block.func_75145_c" + REACH + "#head", "net/minecraft/inventory/Container");
        assertEquals(Map.of(BENCH, Set.of(BENCH + ".func_75145_c" + REACH),
                "net/minecraft/inventory/ContainerChest", Set.of("net/minecraft/inventory/ContainerChest.func_75145_c" + REACH)),
                CoremodAsked1122.byClass(listed, "net/minecraft/inventory/", "func_75145_c("));
    }

    @Test
    void aModsClassWithItsOwnMethodDoesNotRunTheGames() {
        assertEquals(BENCH, CoremodAsked1122.runs(ContainerWorkbench.class, "canInteractWith"));
        assertEquals(BENCH, CoremodAsked1122.runs(AskedContainers.Kept.class, "canInteractWith"));
        assertNull(CoremodAsked1122.runs(AskedContainers.Own.class, "canInteractWith"));
        assertNull(CoremodAsked1122.runs(AskedContainers.AboveOwn.class, "canInteractWith"));
        assertNull(CoremodAsked1122.runs(String.class, "length"));
    }

    @Test
    void theLayersViewStandsForTheGamesClass() {
        assertEquals(BENCH, CoremodAsked1122.runs(org.kylebeep.legacyconnector.v1_12_2.gui.ModernWorkbenchContainer1122.class, "canInteractWith"));
    }

    @Test
    void aScreenGetsTheHooksOfItsOwnClass() {
        String menu = "net/minecraft/client/gui/GuiIngameMenu", base = "net/minecraft/client/gui/GuiScreen";
        var ofMenu = new CoremodAsked1122.Method("menu", Set.of(menu + ".func_73866_w_()V"), null, null, GuiScreen.class);
        var ofBase = new CoremodAsked1122.Method("screen", Set.of(base + ".func_73866_w_()V"), null, null, GuiScreen.class);
        assertEquals(List.of(ofMenu), CoremodAsked1122.Client.screen(GuiIngameMenu.class, Map.of(menu, ofMenu, base, ofBase)));
        assertEquals(List.of(), CoremodAsked1122.Client.screen(GuiIngameMenu.class, Map.of(base, ofBase)), "GuiIngameMenu.initGui replaces the empty one");
        assertEquals(List.of(ofBase), CoremodAsked1122.Client.screen(GuiScreen.class, Map.of(menu, ofMenu, base, ofBase)));
    }

    /** GuiInventory.initGui calls GuiContainer's, and that calls GuiScreen's. */
    @Test
    void aContainerScreenRunsTheHooksOfTheClassesItsMethodCalls() {
        String own = "net/minecraft/client/gui/inventory/GuiInventory", container = "net/minecraft/client/gui/inventory/GuiContainer", base = "net/minecraft/client/gui/GuiScreen";
        var ofOwn = new CoremodAsked1122.Method("inventory", Set.of(own + ".func_73866_w_()V"), null, null, GuiScreen.class);
        var ofContainer = new CoremodAsked1122.Method("container", Set.of(container + ".func_73866_w_()V"), null, null, GuiScreen.class);
        var ofBase = new CoremodAsked1122.Method("screen", Set.of(base + ".func_73866_w_()V"), null, null, GuiScreen.class);
        var all = Map.of(own, ofOwn, container, ofContainer, base, ofBase);
        var inventory = legacyconnector.v1_12_2.net.minecraft.client.gui.inventory.GuiInventory.class;
        assertEquals(List.of(ofOwn, ofContainer, ofBase), CoremodAsked1122.Client.screen(inventory, all));
        assertEquals(List.of(ofBase), CoremodAsked1122.Client.screen(inventory, Map.of(base, ofBase)));
        assertEquals(List.of(ofBase), CoremodAsked1122.Client.screen(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiErrorScreen.class, all));
        assertEquals(List.of(ofBase), CoremodAsked1122.Client.screen(legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreenWorking.class, all));
    }

    @Test
    void thePlacesAskForTheStartAndTheEnd() throws Exception {
        String temperature = "net/minecraft/world/biome/Biome.func_180626_a(Lnet/minecraft/util/math/BlockPos;)F";
        check(CoremodAsked1122.TEMPERATURE, "start", temperature + "#after:aload 1", "Biome BlockPos", "void");
        check(CoremodAsked1122.TEMPERATURE, "changed", temperature + "#tail", "float Biome BlockPos", "float");
        String chat = "net/minecraft/network/NetHandlerPlayServer.func_147354_a(Lnet/minecraft/network/play/client/CPacketChatMessage;)V";
        check(CoremodAsked1122.CHAT, "start", chat + "#after:aload 1", "NetHandlerPlayServer CPacketChatMessage", "void");
        check(CoremodAsked1122.CHAT, "done", chat + "#tail", "NetHandlerPlayServer CPacketChatMessage", "void");
    }

    @Test
    void withoutAHookTheGamesAnswerStays() {
        assertFalse(CoremodAsked1122.TEMPERATURE.listed());
        assertFalse(CoremodAsked1122.CHAT.listed());
        assertEquals(0.5F, CoremodAsked1122.TEMPERATURE.answer(0.5F, null, null));
        assertTrue(CoremodAsked1122.mayInteract(null, true));
        assertFalse(CoremodAsked1122.Client.anyScreen());
    }

    /** PacketThreadUtil.checkThreadAndEnqueue ended the first call, on the network thread: its start ran, its end did not. */
    @Test
    void theStartOfAChatMessageRunsOnBothThreads() {
        var queue = new java.util.ArrayList<Runnable>();
        var seen = new java.util.ArrayList<String>();
        CoremodAsked1122.inTurn(false, false, queue::add, () -> seen.add("start"));
        assertEquals(List.of("start"), seen);
        CoremodAsked1122.inTurn(false, true, queue::add, () -> seen.add("end"));
        assertEquals(List.of("start"), seen);
        queue.forEach(Runnable::run);
        assertEquals(List.of("start", "start", "end"), seen);
        seen.clear();
        CoremodAsked1122.inTurn(true, false, Runnable::run, () -> seen.add("start"));
        assertEquals(List.of("start"), seen, "already on the server's thread");
    }

    /** A hook names its texture as 1.12.2 did; the texture a mod registered under that name stands under today's. */
    @Test
    void aHooksTextureIsTheOneTheOldNameBinds() {
        var own = net.minecraft.resources.ResourceLocation.parse("minecraft:textures/entity/cow/cow.png");
        var answer = new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("textures/blocks/stone.png");
        assertEquals("minecraft:textures/block/stone.png", CoremodAsked1122.Client.modern(answer, own).toString());
        assertEquals(own, CoremodAsked1122.Client.modern(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("textures/entity/cow/cow.png"), own));
        assertEquals("othermod:textures/entity/own_cow.png",
                CoremodAsked1122.Client.modern(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("othermod", "textures/entity/own_cow.png"), own).toString());
    }

    private static void check(CoremodAsked1122.Method m, String place, String key, String offered, String answer) throws Exception {
        Object site = read(CoremodAsked1122.Method.class, m, place);
        String[] keys = (String[]) read(CoremodSites.Site.class, site, "keys");
        assertTrue(Arrays.asList(keys).contains(key), () -> Arrays.toString(keys));
        assertEquals(List.of(offered.split(" ")), Arrays.stream((Class<?>[]) read(CoremodSites.Site.class, site, "offered")).map(Class::getSimpleName).toList());
        assertEquals(answer, ((Class<?>) read(CoremodSites.Site.class, site, "result")).getSimpleName());
    }

    private static Object read(Class<?> type, Object of, String name) throws ReflectiveOperationException {
        Field f = type.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(of);
    }
}
