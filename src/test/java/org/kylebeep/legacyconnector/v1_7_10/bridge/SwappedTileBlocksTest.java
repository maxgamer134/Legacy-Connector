package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertNotNull;

import net.minecraft.world.level.block.Blocks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod's block over a vanilla one, with a tile entity of the mod's own class, runs in the world's vanilla block: a jukebox and a door. */
class SwappedTileBlocksTest {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    public static class Tile1710 extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity {}

    static class Door1710 extends legacyconnector.v1_7_10.net.minecraft.block.BlockDoor implements legacyconnector.v1_7_10.net.minecraft.block.ITileEntityProvider {
        Door1710() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.iron);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
            return new Tile1710();
        }
    }

    static class Lamp1710 extends legacyconnector.v1_7_10.net.minecraft.block.BlockContainer {
        Lamp1710() {
            super(legacyconnector.v1_7_10.net.minecraft.block.material.Material.rock);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity createNewTileEntity(legacyconnector.v1_7_10.net.minecraft.world.World world, int meta) {
            return new Tile1710();
        }
    }

    private static void runs(String name, legacyconnector.v1_7_10.net.minecraft.block.Block mine, net.minecraft.world.level.block.Block modern) throws Exception {
        var registry = legacyconnector.v1_7_10.net.minecraft.block.Block.blockRegistry;
        var before = (legacyconnector.v1_7_10.net.minecraft.block.Block) registry.getObject("minecraft:" + name);
        try {
            registry.putObject("minecraft:" + name, mine);
            assertNotNull(VanillaSwap1710.swapOf(modern, modern.defaultBlockState()), name);
        } finally { // the other tests of this JVM see the vanilla block
            VanillaSwap1710.forget(modern);
            BlockBridge.adoptVanilla(before, mine);
            var f = legacyconnector.v1_7_10.net.minecraft.util.RegistryNamespaced.class.getDeclaredField("REPLACEMENT_BY_NAME");
            f.setAccessible(true);
            ((java.util.Map<?, ?>) f.get(registry)).remove("minecraft:" + name);
            registry.putObject("minecraft:" + name, before);
        }
    }

    @Test
    void aDoor() throws Exception {
        runs("iron_door", new Door1710(), Blocks.IRON_DOOR);
    }

    @Test
    void aBlockWithABlockEntityOfTheGames() throws Exception {
        runs("jukebox", new Lamp1710(), Blocks.JUKEBOX);
    }
}
