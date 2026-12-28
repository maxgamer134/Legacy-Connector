package org.kylebeep.legacyconnector.core.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A recipe viewer's tooltip asked for in the middle of a legacy container screen waits; the screen's own does not. */
class TooltipOnTopTest {
    private static GuiGraphicsExtractor graphics;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        var u = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        u.setAccessible(true);
        graphics = (GuiGraphicsExtractor) ((sun.misc.Unsafe) u.get(null)).allocateInstance(GuiGraphicsExtractor.class);
        for (var f : GuiGraphicsExtractor.class.getDeclaredFields()) {
            if (f.getType() != PoseStack.class) continue;
            f.setAccessible(true);
            f.set(graphics, new PoseStack());
        }
    }

    private static RenderTooltipEvent.Pre tooltip() {
        return new RenderTooltipEvent.Pre(ItemStack.EMPTY, graphics, 3, 4, 480, 252, null, List.of(), null);
    }

    @Test
    void waitsOnlyBetweenBeginAndEnd() {
        var later = new TooltipOnTop.Later();
        assertFalse(TooltipOnTop.Later.keeps(tooltip()));
        later.begin();
        var viewer = tooltip();
        assertTrue(TooltipOnTop.Later.keeps(viewer));
        assertTrue(viewer.isCanceled());
        later.end();
        var own = tooltip();
        assertFalse(TooltipOnTop.Later.keeps(own));
        assertFalse(own.isCanceled());
    }

    @Test
    void oneAnotherModCancelledIsNotKept() {
        var later = new TooltipOnTop.Later();
        later.begin();
        var e = tooltip();
        e.setCanceled(true);
        assertFalse(TooltipOnTop.Later.keeps(e));
        later.end();
    }
}
