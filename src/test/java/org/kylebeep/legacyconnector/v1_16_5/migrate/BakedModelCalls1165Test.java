package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.lang.reflect.Proxy;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import org.junit.jupiter.api.Test;

/** Forge 36's {@code getBakedModel()} and {@code getResourceType()} defaults, which 1.16 model and loader classes call or override. */
class BakedModelCalls1165Test {
    private static BakedModel plain() {
        return (BakedModel) Proxy.newProxyInstance(BakedModel.class.getClassLoader(), new Class<?>[] {BakedModel.class}, (p, m, a) -> null);
    }

    /** A wrapper model as 1.16 mods wrote them: its own getBakedModel answers the model it wraps. */
    abstract static class Wrapper implements BakedModel {
        final BakedModel inner;

        Wrapper(BakedModel inner) {
            this.inner = inner;
        }

        public BakedModel getBakedModel() {
            return inner;
        }
    }

    @Test
    void aModelIsItsOwnBakedModelUnlessItsClassDeclaresOne() {
        BakedModel inner = plain();
        assertSame(inner, ClientCalls1165.getBakedModel(inner));
        BakedModel wrapper = new Wrapper(inner) {
            // the remaining BakedModel members are never called here
            @Override public java.util.List<net.minecraft.client.resources.model.geometry.BakedQuad> getQuads(net.minecraft.world.level.block.state.BlockState s, net.minecraft.core.Direction d, net.minecraft.util.RandomSource r) { return java.util.List.of(); }
            @Override public boolean useAmbientOcclusion() { return false; }
            @Override public boolean isGui3d() { return false; }
            @Override public boolean usesBlockLight() { return false; }
            @Override public boolean isCustomRenderer() { return false; }
            @Override public net.minecraft.client.renderer.texture.TextureAtlasSprite getParticleIcon() { return null; }
            @Override public legacyconnector.v1_21_1.net.minecraft.client.renderer.block.model.ItemOverrides getOverrides() { return null; }
            @Override public net.minecraft.client.resources.model.cuboid.ItemTransforms getTransforms() { return null; }
        };
        assertSame(inner, ClientCalls1165.getBakedModel(wrapper));
        assertSame(wrapper, ClientCalls1165.baseGetBakedModel(wrapper));
    }

    @Test
    void aSelectiveListenerHasNoResourceTypeByDefault() {
        SelectiveReloadListener1165 listener = (manager, types) -> {};
        assertNull(listener.getResourceType());
    }
}
