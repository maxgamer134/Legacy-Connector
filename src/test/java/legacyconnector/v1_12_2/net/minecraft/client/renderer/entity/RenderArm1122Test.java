package legacyconnector.v1_12_2.net.minecraft.client.renderer.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.entity.AbstractClientPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelPlayer;
import legacyconnector.v1_12_2.net.minecraft.client.model.ModelRenderer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EnumPlayerModelParts;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHandSide;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** RenderPlayer.renderRightArm: the sleeve as the skin options have it, and the texture the caller bound. */
class RenderArm1122Test {
    @BeforeAll
    static void boot(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) {
        if (net.neoforged.fml.loading.FMLPaths.GAMEDIR.get() == null) net.neoforged.fml.loading.FMLPaths.loadAbsolutePaths(dir);
        GameForTests.boot();
    }

    static final class Renderer extends RenderPlayer {
        final List<ResourceLocation> bound = new ArrayList<>();

        Renderer() {
            super(null);
        }

        @Override
        public void bindTexture(ResourceLocation location) {
            bound.add(location);
        }
    }

    /** A player with the right sleeve switched off (made without a constructor: every question the renderer asks is answered here). */
    static final class Sleeveless extends AbstractClientPlayer {
        private Sleeveless() {
            super((net.minecraft.world.entity.player.Player) null);
        }

        @Override
        public boolean isWearing(EnumPlayerModelParts part) {
            return part != EnumPlayerModelParts.RIGHT_SLEEVE;
        }

        @Override
        public boolean isSpectator() {
            return false;
        }

        @Override
        public boolean isSneaking() {
            return false;
        }

        @Override
        public ItemStack getHeldItemMainhand() {
            return ItemStack.EMPTY;
        }

        @Override
        public ItemStack getHeldItemOffhand() {
            return ItemStack.EMPTY;
        }

        @Override
        public EnumHandSide getPrimaryHand() {
            return EnumHandSide.RIGHT;
        }

        @Override
        public ResourceLocation getLocationSkin() {
            return new ResourceLocation("minecraft", "skin");
        }
    }

    /** A part that records its draws instead of drawing. */
    private static ModelRenderer part(ModelPlayer model, List<String> drawn, String name) {
        return new ModelRenderer(model) {
            @Override
            public void render(float scale) {
                if (showModel) drawn.add(name);
            }
        };
    }

    @Test
    void theArmKeepsTheCallersTextureAndTheSkinOptions() throws Exception {
        Renderer renderer = new Renderer();
        ModelPlayer model = renderer.getMainModel();
        List<String> drawn = new ArrayList<>();
        model.bipedRightArm = part(model, drawn, "arm");
        model.bipedRightArmwear = part(model, drawn, "sleeve");
        renderer.renderRightArm(Allocated.of(Sleeveless.class));
        assertEquals(List.of(), renderer.bound, "1.12.2 bound nothing here");
        assertEquals(List.of("arm"), drawn);
        assertFalse(model.bipedRightArmwear.showModel);
        assertTrue(model.bipedLeftArmwear.showModel);
        assertTrue(model.bipedHeadwear.showModel);
    }
}
