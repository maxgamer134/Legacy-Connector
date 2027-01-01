package org.kylebeep.legacyconnector.v1_7_10.client;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Set;
import org.junit.jupiter.api.Test;

class VanillaBlockRenderersTest {
    @Test
    void registryMapsTypesToHandlers() {
        // every type 1.7.10's RenderBlocks dispatcher draws that no static model shows (1, 6, 22, 27 and 40 are models)
        assertEquals(Set.of(2, 3, 4, 5, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17, 18, 19, 20, 21, 23, 24, 25, 26, 28, 29, 30, 31, 32, 33, 34, 35, 36, 37, 38,
                39, 41), VanillaBlockRenderers.handledTypes());
        assertNotNull(VanillaBlockRenderers.forRenderType(32));
        assertNotNull(VanillaBlockRenderers.forRenderType(7));
        assertSame(VanillaBlockRenderers.forRenderType(18), VanillaBlockRenderers.forRenderType(41));
        assertNotSame(VanillaBlockRenderers.forRenderType(7), VanillaBlockRenderers.forRenderType(18));
        assertNotNull(VanillaBlockRenderers.forRenderType(26));
        assertNull(VanillaBlockRenderers.forRenderType(0));
        assertNull(VanillaBlockRenderers.forRenderType(-1));
        assertNull(VanillaBlockRenderers.forRenderType(1000));
    }

    /** A block of render type 0 that is wider than its place, as Runic Dungeons draws its circles. */
    public static class Circle extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        public Circle(float size) {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.circuits);
            setBlockBounds(0, 0, 0, size, 0.0625F, size);
        }
    }

    @Test
    void aBlockBiggerThanItsPlaceIsDrawnAtItsSize() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        assertNotNull(VanillaBlockRenderers.forBlock(new Circle(4), 0));
        assertNull(VanillaBlockRenderers.forBlock(new Circle(1), 0), "a flat block of its own place has a static model");
    }

    /** A cube that answers its own light, as glowing ores and lamps do. */
    public static class Shining extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        public Shining() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock);
        }

        @Override
        public int getMixedBrightnessForBlock(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            return 0xF000F0;
        }
    }

    /** One that changes nothing about light. */
    public static class Dull extends legacyconnector.v1_7_10.net.minecraft.block.Block {
        public Dull() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock);
        }
    }

    @Test
    void aCubeIsAskedForItsOwnLightWhenItIsDrawn() {
        org.kylebeep.legacyconnector.GameForTests.boot();
        assertNotNull(VanillaBlockRenderers.forBlock(new Shining(), 0), "1.7.10 asked the block for the light of each face");
        assertNotNull(VanillaBlockRenderers.forBlock(new Shining() { }, 0), "also where a parent class answers");
        assertNull(VanillaBlockRenderers.forBlock(new Dull(), 0), "the world lights every other cube");
    }

    @Test
    void unhandledVanillaTypesAreTheOnesNoModelOrHandlerDraws() {
        // every vanilla type has a static model or a built-in handler
        for (int type = -1; type <= 41; type++) assertFalse(VanillaBlockRenderers.isUnhandledVanillaType(type), "type " + type);
        // a mod's own ids are not vanilla types
        assertFalse(VanillaBlockRenderers.isUnhandledVanillaType(42));
        assertFalse(VanillaBlockRenderers.isUnhandledVanillaType(4000));
    }

    @Test
    void typesOutsideTheVanillaOnesDrawNothingWithoutAHandler() {
        // -2 for a block its tile's renderer draws: 1.7.10 found no shape and no handler for it, here it became a cube over the tile's model
        // a fresh id: 42 is the first one handed out, and another test of this JVM may have registered a handler for it
        int free = legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.getNextAvailableRenderId();
        for (int type : new int[] {-1, -2, -100, free, 4000}) assertTrue(org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.drawnByNobody(type), "type " + type);
        for (int type = 0; type <= 41; type++) assertFalse(org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockCore.drawnByNobody(type), "type " + type);
    }
}
