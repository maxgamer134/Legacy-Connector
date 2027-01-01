package legacyconnector.v1_12_2.net.minecraft.client.renderer.block.model;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import legacyconnector.v1_12_2.net.minecraft.client.renderer.BlockModelShapes;
import legacyconnector.v1_12_2.net.minecraft.client.renderer.texture.TextureMap;
import legacyconnector.v1_12_2.net.minecraft.client.resources.IResourceManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** 1.12.2's ModelBakery keeps the three things it is made with and starts its own collections. */
class BakeryFields1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @Test
    void theConstructorKeepsWhatItIsGiven() throws Exception {
        IResourceManager resources = (IResourceManager) java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[] {IResourceManager.class}, (p, m, a) -> null);
        TextureMap textures = new TextureMap("test");
        BlockModelShapes shapes = Allocated.of(BlockModelShapes.class);
        ModelBakery bakery = new ModelBakery(resources, textures, shapes);
        assertSame(resources, bakery.resourceManager);
        assertSame(textures, bakery.textureMap);
        assertSame(shapes, bakery.blockModelShapes);
        assertNotNull(bakery.faceBakery);
        assertNotNull(bakery.sprites);
        assertNotNull(bakery.bakedRegistry);
    }
}
