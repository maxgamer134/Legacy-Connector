package legacyconnector.v1_12_2.net.minecraftforge.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.EntityRenderer;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureAtlasSprite;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.client.event.EntityViewRenderEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.fml.client.registry.ClientRegistry;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.SubscribeEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge's view hooks: each posts its event and answers what the handlers left in it. */
public class ForgeHooksClientViewAnswers1122Test {
    @BeforeAll
    static void bootstrap() {
        GameForTests.boot();
    }

    public static final class Fov {
        double partial;

        @SubscribeEvent
        public void on(EntityViewRenderEvent.FOVModifier event) {
            partial = event.getRenderPartialTicks();
            event.setFOV(event.getFOV() + 5.0F);
        }
    }

    public static final class Fog {
        boolean cancel;

        @SubscribeEvent
        public void on(EntityViewRenderEvent.FogDensity event) {
            event.setDensity(event.getDensity() * 2.0F);
            if (cancel) event.setCanceled(true);
        }
    }

    public static final class FogSetUp {
        final List<Object> seen = new ArrayList<>();

        @SubscribeEvent
        public void on(EntityViewRenderEvent.RenderFogEvent event) {
            seen.add(event.getRenderPartialTicks());
            seen.add(event.getFogMode());
            seen.add(event.getFarPlaneDistance());
        }
    }

    private static final class Screen extends EntityRenderer {
        ResourceLocation loaded;

        Screen() {
            super(null, null);
        }

        @Override public void loadShader(ResourceLocation shader) {
            loaded = shader;
        }
    }

    private static final class Watched extends EntityItem {
        Watched() {
            super((World) null);
        }
    }

    @Test
    void theFieldOfViewIsWhatTheHandlersLeave() {
        var listener = new Fov();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            assertEquals(75.0F, ForgeHooksClient.getFOVModifier(null, null, null, 0.25D, 70.0F));
            assertEquals(0.25D, listener.partial);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }

    /** The handler's density counts only when it cancels the event; else -1. */
    @Test
    void theFogDensityCountsOnlyWhenCancelled() {
        assertEquals(-1.0F, ForgeHooksClient.getFogDensity(null, null, null, 0.5F, 0.1F));
        var listener = new Fog();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            assertEquals(-1.0F, ForgeHooksClient.getFogDensity(null, null, null, 0.5F, 0.25F));
            listener.cancel = true;
            assertEquals(0.5F, ForgeHooksClient.getFogDensity(null, null, null, 0.5F, 0.25F));
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
    }

    @Test
    void theFogEventCarriesModeAndDistance() {
        var listener = new FogSetUp();
        MinecraftForge.EVENT_BUS.register(listener);
        try {
            ForgeHooksClient.onFogRender(null, null, null, 0.5F, -1, 192.0F);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        assertEquals(List.of(0.5D, -1, 192.0F), listener.seen);
    }

    /** The shader registered for the viewed entity's class is loaded; none for no entity. */
    @Test
    void theViewedEntitysShaderIsLoaded() throws Exception {
        var shader = new ResourceLocation("testmod", "shaders/post/answers.json");
        Entity entity = Allocated.of(Watched.class);
        var screen = Allocated.of(Screen.class);
        ForgeHooksClient.loadEntityShader(null, screen);
        assertNull(screen.loaded);
        ClientRegistry.registerEntityShader(Watched.class, shader);
        ForgeHooksClient.loadEntityShader(entity, screen);
        assertSame(shader, screen.loaded);
    }

    /** A block's mod model that wants smooth light only in the state it is asked about. */
    private static class Cracked implements IBakedModel {
        final List<IBlockState> asked = new ArrayList<>();
        final TextureAtlasSprite particle;
        final IBlockState lit;

        Cracked(TextureAtlasSprite particle, IBlockState lit) {
            this.particle = particle;
            this.lit = lit;
        }

        @Override public List<BakedQuad> getQuads(IBlockState state, EnumFacing side, long rand) {
            asked.add(state);
            return List.of();
        }

        @Override public boolean isAmbientOcclusion() {
            return false;
        }

        @Override public boolean isAmbientOcclusion(IBlockState state) {
            return state == lit;
        }

        @Override public boolean isGui3d() {
            return false;
        }

        @Override public boolean isBuiltInRenderer() {
            return false;
        }

        @Override public TextureAtlasSprite getParticleTexture() {
            return particle;
        }
    }

    private static Block extendingTo(IBlockState extended) {
        return new Block(Material.ROCK) {
            @Override public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
                return extended;
            }
        };
    }

    /** Built from the block's extended state: the model is asked for every side and the unculled quads in it; the particle stays the model's. */
    @Test
    void theDamageModelAsksForTheExtendedState() throws Exception {
        IBlockState extended = Blocks.DIRT.getDefaultState();
        var model = new Cracked(Allocated.of(TextureAtlasSprite.class), extended);

        var damaged = ForgeHooksClient.getDamageModel(model, Allocated.of(TextureAtlasSprite.class), extendingTo(extended).getDefaultState(), null, new BlockPos(1, 2, 3));

        assertEquals(7, model.asked.size(), "six sides and the unculled quads");
        assertTrue(model.asked.stream().allMatch(state -> state == extended));
        assertSame(model.particle, damaged.getParticleTexture());
        assertFalse(damaged.isGui3d());
        assertFalse(damaged.isBuiltInRenderer());
    }

    private static TextureAtlasSprite spriteAt(float minU, float maxU, float minV, float maxV) throws ReflectiveOperationException {
        var sprite = Allocated.of(TextureAtlasSprite.class);
        String[] names = {"minU", "maxU", "minV", "maxV"};
        float[] values = {minU, maxU, minV, maxV};
        for (int i = 0; i < names.length; i++) {
            var field = TextureAtlasSprite.class.getDeclaredField(names[i]);
            field.setAccessible(true);
            field.setFloat(sprite, values[i]);
        }
        return sprite;
    }

    /** A face of the whole sprite, in the item vertex format: seven ints a vertex, u and v at the fifth and sixth. */
    private static BakedQuad wholeSprite(TextureAtlasSprite sprite) {
        int[] data = new int[28];
        float[][] uv = {{sprite.getMinU(), sprite.getMinV()}, {sprite.getMinU(), sprite.getMaxV()},
                {sprite.getMaxU(), sprite.getMaxV()}, {sprite.getMaxU(), sprite.getMinV()}};
        for (int i = 0; i < 4; i++) {
            data[i * 7 + 4] = Float.floatToRawIntBits(uv[i][0]);
            data[i * 7 + 5] = Float.floatToRawIntBits(uv[i][1]);
        }
        return new BakedQuad(data, -1, EnumFacing.UP, sprite);
    }

    /** Every quad of the model, one of a side and one unculled, comes back drawn with the crack texture at the same spot of it. */
    @Test
    void theDamageModelsQuadsWearTheCrackTexture() throws Exception {
        TextureAtlasSprite own = spriteAt(0.25F, 0.5F, 0.125F, 0.25F), cracks = spriteAt(0.5F, 0.75F, 0.5F, 0.625F);
        BakedQuad side = wholeSprite(own), loose = wholeSprite(own);
        IBlockState extended = Blocks.DIRT.getDefaultState();
        var model = new Cracked(own, extended) {
            @Override public List<BakedQuad> getQuads(IBlockState state, EnumFacing facing, long rand) {
                return facing == EnumFacing.UP ? List.of(side) : facing == null ? List.of(loose) : List.of();
            }
        };

        var damaged = ForgeHooksClient.getDamageModel(model, cracks, extendingTo(extended).getDefaultState(), null, BlockPos.ORIGIN);

        var quads = new ArrayList<BakedQuad>(damaged.getQuads(extended, EnumFacing.UP, 0L));
        quads.addAll(damaged.getQuads(extended, null, 0L));
        assertEquals(2, quads.size());
        int[] expected = wholeSprite(cracks).getVertexData();
        for (BakedQuad quad : quads) {
            assertSame(cracks, quad.getSprite());
            org.junit.jupiter.api.Assertions.assertArrayEquals(expected, quad.getVertexData());
        }
        org.junit.jupiter.api.Assertions.assertArrayEquals(wholeSprite(own).getVertexData(), side.getVertexData(), "the model's own quad stays as it was");
    }

    /** Forge's builder asks {@code isAmbientOcclusion(state)} with the extended state, not the form without one. */
    @Test
    void theDamageModelTakesTheStatesAmbientOcclusion() throws Exception {
        IBlockState extended = Blocks.DIRT.getDefaultState();
        var model = new Cracked(Allocated.of(TextureAtlasSprite.class), extended);

        var damaged = ForgeHooksClient.getDamageModel(model, Allocated.of(TextureAtlasSprite.class), extendingTo(extended).getDefaultState(), null, BlockPos.ORIGIN);

        assertTrue(damaged.isAmbientOcclusion());
    }
}
