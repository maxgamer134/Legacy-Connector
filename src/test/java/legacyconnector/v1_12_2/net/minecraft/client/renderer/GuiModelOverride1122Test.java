package legacyconnector.v1_12_2.net.minecraft.client.renderer;

import static org.junit.jupiter.api.Assertions.*;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's renderItemIntoGUI and renderItemAndEffectIntoGUI call the virtual renderItemModelIntoGUI, so a subclass's is asked. */
class GuiModelOverride1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static class Tinting extends RenderItem {
        Tinting() {
            super(null, null, null);
        }

        @Override
        public void renderItemModelIntoGUI(ItemStack stack, int x, int y, IBakedModel model) {
        }
    }

    private static final class Below extends Tinting {
    }

    @Test
    void anOverrideIsSeenAlsoFromBelow() {
        assertTrue(RenderItem.mcc$ownGuiModel(Tinting.class));
        assertTrue(RenderItem.mcc$ownGuiModel(Below.class));
        assertFalse(RenderItem.mcc$ownGuiModel(RenderItem.class));
    }
}
