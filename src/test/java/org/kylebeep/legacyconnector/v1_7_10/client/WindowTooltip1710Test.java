package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.inventory.AbstractContainerMenu;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.RunningGame;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacyMenu;
import org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import testmod1710.ClickedGui1710;
import testmod1710.TooltipGui1710;

/** 1.7.10's container window drew the picture of an empty slot and, last of all, the tooltip through its own methods. */
class WindowTooltip1710Test {
    private RunningGame game;
    private TooltipGui1710 gui;
    private LegacyContainerScreen screen;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void open() throws ReflectiveOperationException {
        game = new RunningGame();
        gui = new TooltipGui1710();
        var menu = Allocated.of(LegacyMenu.class);
        Allocated.set(menu, AbstractContainerMenu.class, "carried", net.minecraft.world.item.ItemStack.EMPTY);
        screen = Allocated.of(LegacyContainerScreen.class);
        Allocated.set(screen, LegacyContainerScreen.class, "legacy", gui);
        Allocated.set(screen, LegacyContainerScreen.class, "customRenderToolTip", true);
        Allocated.set(screen, AbstractContainerScreen.class, "menu", menu);
        Allocated.set(screen, AbstractContainerScreen.class, "quickCraftSlots", new java.util.HashSet<>());
    }

    @AfterEach
    void close() throws ReflectiveOperationException {
        game.close();
    }

    private Slot slot(int index) {
        return (Slot) gui.inventorySlots.inventorySlots.get(index);
    }

    private void point(int index) throws ReflectiveOperationException {
        Allocated.set(screen, AbstractContainerScreen.class, "hoveredSlot", new LegacySlot(slot(index)));
    }

    private boolean flag(String name) throws ReflectiveOperationException {
        var f = LegacyContainerScreen.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.getBoolean(screen);
    }

    @Test
    void theWindowAsksItsOwnTooltip() throws ReflectiveOperationException {
        slot(0).putStack(new ItemStack(Items.diamond, 7, 0));
        point(0);
        var graphics = Allocated.of(NoPicture.class);
        Allocated.set(graphics, GuiGraphics.class, "pose", new com.mojang.blaze3d.vertex.PoseStack());
        screen.tooltipInWindow(graphics, 30, 40);
        assertEquals(List.of("tip 7 30 40"), gui.asked);
        assertTrue(flag("tooltipAsked") && flag("tooltipDrawn"), "so nothing draws it a second time");
        gui.asked.clear();
        point(1);
        screen.tooltipInWindow(graphics, 30, 40);
        assertEquals(List.of(), gui.asked);
        assertFalse(flag("tooltipDrawn"));
    }

    /** The question comes after the window and its foreground, before the GUI's own super call returns. */
    @Test
    void itIsTheLastThingTheWindowDraws() throws Exception {
        var node = new ClassNode();
        try (var in = LegacyContainerScreen.class.getResourceAsStream("LegacyContainerScreen.class")) {
            new ClassReader(in).accept(node, 0);
        }
        List<String> calls = new ArrayList<>();
        for (var method : node.methods) {
            if (!method.name.equals("drawWindow")) continue;
            for (var insn : method.instructions) {
                if (!(insn instanceof MethodInsnNode call)) continue;
                if (call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("render")) calls.add("window");
                else if (call.name.equals("tooltipInWindow")) calls.add("tooltip");
            }
        }
        assertEquals(List.of("window", "tooltip"), calls);
    }

    @Test
    void thePictureOfAnEmptySlotGoesThroughTheWindow() throws ReflectiveOperationException {
        slot(1).setBackgroundIcon(new TextureAtlasSprite("lctest:shape"));
        assertTrue(screen.asksForPicture(new LegacySlot(slot(1))));
        NoPicture.during(() -> gui.mcc$emptySlot(slot(1)));
        NoPicture.during(() -> gui.mcc$emptySlot(slot(2)));
        assertEquals(List.of("picture 26 18 16 16 at 100.0"), gui.asked, "a slot without a picture draws none");
        slot(1).putStack(new ItemStack(Items.diamond, 1, 0));
        assertFalse(screen.asksForPicture(new LegacySlot(slot(1))), "the item is drawn");
        Allocated.set(screen, LegacyContainerScreen.class, "legacy", new ClickedGui1710());
        Allocated.set(screen, LegacyContainerScreen.class, "ownPicture", null);
        assertFalse(screen.asksForPicture(new LegacySlot(slot(2))), "a window without a way of its own keeps the game's");
    }
}
