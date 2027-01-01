package org.kylebeep.legacyconnector.compat.nei;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.codechicken.nei.guihook.GuiContainerManager;
import legacyconnector.v1_7_10.codechicken.nei.guihook.IContainerTooltipHandler;
import legacyconnector.v1_7_10.net.minecraft.client.gui.inventory.GuiContainer;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.neoforged.fml.loading.FMLPaths;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** The key, mouse and tooltip handlers mods gave NEI for every window with slots, in 1.7.10's shape and in 1.6.4's. */
class ContainerHooksTest {
    private final List<Object> mine = new ArrayList<>();
    private final List<String> told = new ArrayList<>();

    @BeforeAll
    static void boot(@TempDir Path gameDir) {
        GameForTests.boot();
        if (FMLPaths.GAMEDIR.get() == null) FMLPaths.loadAbsolutePaths(gameDir);
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @AfterEach
    void leaveNothingBehind() {
        GuiContainerManager.tooltipHandlers.removeAll(mine);
        GuiContainerManager.drawHandlers.removeAll(mine);
        legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.drawHandlers.removeAll(mine);
        legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.tooltipHandlers.removeAll(mine);
        legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.inputHandlers.removeAll(mine);
        GuiContainerManager.objectHandlers.removeAll(mine);
        legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.objectHandlers.removeAll(mine);
    }

    private void input(String name, boolean takes) {
        var handler = new legacyconnector.v1_7_10.codechicken.nei.forge.IContainerInputHandler() {
            @Override
            public void onMouseClicked(GuiContainer gui, int mousex, int mousey, int button) {
                told.add(name + " hears " + mousex + "," + mousey + "," + button);
            }

            @Override
            public boolean mouseClicked(GuiContainer gui, int mousex, int mousey, int button) {
                told.add(name + " asked");
                return takes;
            }

            @Override
            public boolean keyTyped(GuiContainer gui, char keyChar, int keyCode) {
                if (!takes) throw new IllegalStateException("broken handler");
                return keyChar == 'r' && keyCode == 19;
            }
        };
        mine.add(handler);
        legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.addInputHandler(handler);
    }

    @Test
    void theObjectHandlersHearOfEveryTickOfAWindow() {
        var now = (legacyconnector.v1_7_10.codechicken.nei.guihook.IContainerObjectHandler) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {legacyconnector.v1_7_10.codechicken.nei.guihook.IContainerObjectHandler.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "guiTick" -> {
                        told.add("now");
                        yield null;
                    }
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> 7;
                    default -> throw new IllegalStateException(method.getName());
                });
        var then = new legacyconnector.v1_7_10.codechicken.nei.forge.IContainerObjectHandler() {
            @Override
            public void guiTick(GuiContainer gui) {
                told.add("then");
                throw new IllegalStateException("broken handler");
            }
        };
        mine.add(now);
        mine.add(then);
        GuiContainerManager.addObjectHandler(now);
        legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.addObjectHandler(then);
        ContainerHooks.tick(null);
        ContainerHooks.tick(null);
        assertEquals(List.of("now", "then", "now"), told);
    }

    @Test
    void everyHandlerHearsOfAClickAndTheFirstThatTakesItKeepsIt() {
        input("a", false);
        input("b", true);
        input("c", true);
        assertTrue(ContainerHooks.click(null, 10, 20, 1));
        assertEquals(List.of("a hears 10,20,1", "b hears 10,20,1", "c hears 10,20,1", "a asked", "b asked"), told);
    }

    @Test
    void aBrokenHandlerDoesNotKeepTheKeyFromTheOthers() {
        input("broken", false);
        input("b", true);
        assertTrue(ContainerHooks.key(null, 'r', 19));
        assertFalse(ContainerHooks.key(null, 'x', 45));
        assertFalse(ContainerHooks.click(null, 0, 0, 0) && told.contains("broken asked"), "one that threw is not asked again");
    }

    @Test
    void bothShapesOfTooltipHandlerChangeTheTooltip() {
        var now = new IContainerTooltipHandler() {
            @Override
            public List<String> handleTooltip(GuiContainer gui, int mousex, int mousey, List<String> currenttip) {
                if (mousex == 3) currenttip.add("gauge");
                return currenttip;
            }

            @Override
            public List<String> handleItemTooltip(GuiContainer gui, ItemStack itemstack, int mousex, int mousey, List<String> currenttip) {
                currenttip.add(itemstack == null ? "no stack" : "new");
                return currenttip;
            }
        };
        var then = new legacyconnector.v1_7_10.codechicken.nei.forge.IContainerTooltipHandler() {
            @Override
            public List<String> handleItemTooltip(GuiContainer gui, ItemStack itemstack, List<String> currenttip) {
                currenttip.add("old");
                return currenttip;
            }
        };
        mine.add(now);
        mine.add(then);
        GuiContainerManager.addTooltipHandler(now);
        legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.addTooltipHandler(then);
        assertEquals(List.of("Stick", "old", "new"), ContainerHooks.stackLines(null, new ItemStack(Items.stick), 0, 0, List.of("Stick")));
        assertEquals(List.of("no stack"), ContainerHooks.stackLines(null, null, 0, 0, List.of()));
        assertEquals(List.of("gauge"), ContainerHooks.pointerLines(null, 3, 0));
        assertEquals(List.of(), ContainerHooks.pointerLines(null, 4, 0));
    }

    @Test
    void bothShapesOfDrawHandlerDrawRoundTheSlotsAndOverTheWindow() {
        var now = new legacyconnector.v1_7_10.codechicken.nei.guihook.IContainerDrawHandler() {
            @Override
            public void onPreDraw(GuiContainer gui) {
                told.add("new before");
            }

            @Override
            public void renderObjects(GuiContainer gui, int mousex, int mousey) {
                told.add("new objects " + mousex + "," + mousey);
            }

            @Override
            public void postRenderObjects(GuiContainer gui, int mousex, int mousey) {
                told.add("new after");
            }

            @Override
            public void renderSlotUnderlay(GuiContainer gui, legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot) {
                told.add("new under");
            }
        };
        var then = new legacyconnector.v1_7_10.codechicken.nei.forge.IContainerDrawHandler() {
            @Override
            public void renderObjects(GuiContainer gui, int mousex, int mousey) {
                told.add("old objects");
            }

            @Override
            public void renderSlotOverlay(GuiContainer gui, legacyconnector.v1_7_10.net.minecraft.inventory.Slot slot) {
                told.add("old over");
            }
        };
        mine.add(now);
        mine.add(then);
        GuiContainerManager.addDrawHandler(now);
        legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager.addDrawHandler(then);
        ContainerHooks.preDraw(null);
        ContainerHooks.underlay(null, null);
        ContainerHooks.overlay(null, null);
        ContainerHooks.objects(null, 5, 6);
        assertEquals(List.of("new before", "new under", "old over", "new objects 5,6", "old objects", "new after"), told);
    }
}
