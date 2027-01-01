package org.kylebeep.legacyconnector.v1_12_2.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.client.particle.IParticleFactory;
import legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleCrit;
import legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleDigging;
import legacyconnector.v1_12_2.net.minecraft.client.particle.ParticleManager;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockModelShapes;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockRendererDispatcher;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.BufferBuilder;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.BakedQuad;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model.IBakedModel;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.vertex.DefaultVertexFormats;
import legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;

/** 1.12.2's block and particle drawing for mods that ask for it themselves. */
class DrawnByMods1122Test {
    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @SuppressWarnings("unchecked")
    private static <T> T proxy(Class<T> type, java.util.Map<String, Object> answers) {
        return (T) java.lang.reflect.Proxy.newProxyInstance(DrawnByMods1122Test.class.getClassLoader(), new Class<?>[] {type}, (self, method, args) -> {
            Object answer = answers.get(method.getName());
            if (answer instanceof java.util.function.Function<?, ?> f) return ((java.util.function.Function<Object[], Object>) f).apply(args);
            if (answer != null) return answer;
            return switch (method.getName()) {
                case "hashCode" -> System.identityHashCode(self);
                case "equals" -> self == args[0];
                case "toString" -> "proxy";
                default -> null;
            };
        });
    }

    private static IBakedModel model(EnumFacing only, boolean shaded, List<Object> askedFor) {
        java.util.function.Function<Object[], Object> quads = args -> {
            askedFor.add(args[0]);
            if (args[1] != only) return List.of();
            int[] data = new int[28];
            for (int i = 0; i < 4; i++) data[i * 7 + 3] = -1;
            return List.of(new BakedQuad(data, -1, only == null ? EnumFacing.UP : only, null, shaded, DefaultVertexFormats.BLOCK)); // also a quad of no side looks somewhere
        };
        return proxy(IBakedModel.class, java.util.Map.of("getQuads", quads, "isAmbientOcclusion", false));
    }

    private static IBlockState extended;

    private static final class Fence extends Block {
        private Fence() {
            super(null);
        }

        @Override
        public IBlockState getExtendedState(IBlockState state, IBlockAccess world, BlockPos pos) {
            return extended;
        }
    }

    private static Object modelOf;

    private static final class Shapes extends BlockModelShapes {
        static IBakedModel model;

        private Shapes() {
            super(null);
        }

        @Override
        public IBakedModel getModelForState(IBlockState state) {
            modelOf = state;
            return model;
        }
    }

    @Test
    void aBlockIsDrawnAsItStandsAmongItsNeighbours() throws Exception {
        List<Object> askedFor = new ArrayList<>();
        Shapes.model = model(null, true, askedFor);
        // what every state answers: Forge's renderer asks it for its offset, its light and its shape
        extended = proxy(IBlockState.class, java.util.Map.of("getOffset", Vec3d.ZERO, "getPackedLightmapCoords", 0, "getLightValue", 0, "isFullCube", false));
        IBlockState actual = proxy(IBlockState.class, java.util.Map.of("getBlock", Allocated.of(Fence.class)));
        IBlockState state = proxy(IBlockState.class, java.util.Map.of("getRenderType", EnumBlockRenderType.MODEL, "getActualState", actual));
        IBlockAccess world = proxy(IBlockAccess.class, java.util.Map.of("getCombinedLight", 0));
        var dispatcher = new BlockRendererDispatcher(Allocated.of(Shapes.class), null);
        BufferBuilder buffer = new BufferBuilder(4096);
        buffer.begin(7, DefaultVertexFormats.BLOCK);
        dispatcher.renderBlock(state, new BlockPos(0, 0, 0), world, buffer);
        assertSame(actual, modelOf);
        assertSame(extended, askedFor.get(0));
        assertEquals(4, buffer.getVertexCount());
        for (var type : new EnumBlockRenderType[] {EnumBlockRenderType.INVISIBLE, EnumBlockRenderType.ENTITYBLOCK_ANIMATED}) {
            IBlockState none = proxy(IBlockState.class, java.util.Map.of("getRenderType", type, "getActualState", actual));
            assertFalse(dispatcher.renderBlock(none, new BlockPos(0, 0, 0), world, buffer));
        }
        assertEquals(4, buffer.getVertexCount());
    }

    @Test
    void aParticleOfTheGameComesBackToTheMod() throws Exception {
        ParticleManager manager = new ParticleManager(Allocated.of(World.class), null);
        assertInstanceOf(ParticleCrit.class, manager.spawnEffectParticle(9, 1, 2, 3, 0, 0, 0));
        var types = ParticleManager.class.getDeclaredField("particleTypes");
        types.setAccessible(true);
        assertInstanceOf(ParticleDigging.Factory.class, ((java.util.Map<?, ?>) types.get(manager)).get(37));
        IParticleFactory own = (id, world, x, y, z, vx, vy, vz, more) -> null;
        manager.registerParticle(37, own);
        assertSame(own, ((java.util.Map<?, ?>) types.get(manager)).get(37));
    }
}
