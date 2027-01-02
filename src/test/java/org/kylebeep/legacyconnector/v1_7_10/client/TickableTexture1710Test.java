package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.ITickableTextureObject;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.TextureManager;
import legacyconnector.v1_7_10.net.minecraft.client.resources.IResourceManager;
import legacyconnector.v1_7_10.net.minecraft.util.ResourceLocation;
import org.junit.jupiter.api.Test;

class TickableTexture1710Test {
    private static class Animated implements ITickableTextureObject {
        int frames;

        @Override
        public void tick() {
            frames++;
        }

        @Override
        public void loadTexture(IResourceManager manager) {
        }

        @Override
        public int getGlTextureId() {
            return 0;
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void animatedTexturesAreTickedAndAFailingOneIsDropped() throws Exception {
        TextureManager manager = TextureManager.INSTANCE;
        // registered as loadTickableTexture does it (loading itself needs the game's renderer)
        var field = TextureManager.class.getDeclaredField("mcc$tickables");
        field.setAccessible(true);
        var tickables = (java.util.List<Object>) field.get(manager);
        Animated good = new Animated();
        Animated bad = new Animated() {
            @Override
            public void tick() {
                super.tick();
                throw new IllegalStateException("broken");
            }
        };
        tickables.add(bad);
        tickables.add(good);
        manager.tick();
        manager.tick();
        assertEquals(2, good.frames);
        assertEquals(1, bad.frames);
        tickables.clear();
    }
}
