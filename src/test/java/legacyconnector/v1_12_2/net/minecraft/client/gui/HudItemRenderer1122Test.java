package legacyconnector.v1_12_2.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.RenderItem;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat;

/** 1.12.2's HUD had an item renderer of its own, which a mod's HUD draws its stacks with. */
class HudItemRenderer1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void aModsHudHasTheField() throws ReflectiveOperationException {
        var hud = new GuiIngame(null) {};
        var field = ReflectionCompat.getDeclaredField(GuiIngame.class, "itemRenderer");
        ReflectionCompat.setAccessible(field, true);
        assertSame(RenderItem.class, field.getType());
        var renderer = Allocated.of(RenderItem.class);
        ReflectionCompat.set(field, hud, renderer);
        assertSame(renderer, ReflectionCompat.get(field, hud));
    }
}
