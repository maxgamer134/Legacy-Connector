package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import testmod1710.OwnWorld1710;

/** A world a 1.7.10 mod makes itself keeps its blocks in the provider its class answers in {@code createChunkProvider}. */
class OwnWorlds1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void theProviderOfTheClassIsAskedOnceAndIsTheWorlds() {
        var world = new OwnWorld1710.Building();
        assertEquals(1, world.asked);
        assertInstanceOf(OwnWorld1710.Chunks.class, world.getChunkProvider());
        assertFalse(world.blockExists(5, 64, 5));
        world.setBlock(5, 64, 5, Blocks.stone);
        assertTrue(world.blockExists(5, 64, 5));
        assertFalse(world.blockExists(5, 256, 5));
    }

    @Test
    void blocksStayWhereTheyArePut() {
        var world = new OwnWorld1710.Building();
        assertTrue(world.setBlock(-3, 70, 40, Blocks.wool, 4, 3));
        assertSame(Blocks.wool, world.getBlock(-3, 70, 40));
        assertEquals(4, world.getBlockMetadata(-3, 70, 40));
        assertFalse(world.setBlock(-3, 70, 40, Blocks.wool, 4, 3), "nothing changed");
        assertTrue(world.setBlockMetadataWithNotify(-3, 70, 40, 7, 3));
        assertEquals(7, world.getBlockMetadata(-3, 70, 40));
        assertFalse(world.isAirBlock(-3, 70, 40));
        assertTrue(world.isAirBlock(-3, 71, 40));
        assertFalse(world.setBlock(0, 256, 0, Blocks.stone, 0, 3));
        assertSame(Blocks.air, world.getBlock(0, -1, 0));
        assertTrue(world.setBlockToAir(-3, 70, 40));
        assertTrue(world.isAirBlock(-3, 70, 40));
    }

    @Test
    void aBlockIsToldAndHasItsTileEntity() {
        var world = new OwnWorld1710.Building();
        var machine = new OwnWorld1710.Machine();
        assertTrue(world.setBlock(17, 5, -1, machine, 2, 3));
        assertEquals(java.util.List.of("added 17 5 -1"), machine.told);
        var part = assertInstanceOf(OwnWorld1710.Part.class, world.getTileEntity(17, 5, -1));
        assertSame(part, world.getTileEntity(17, 5, -1));
        assertSame(world, part.getWorldObj());
        assertEquals(17, part.xCoord);
        assertEquals(-1, part.zCoord);
        assertEquals(java.util.List.of(part), World.mcc$get$loadedTileEntityList(world));
        world.getChunkFromChunkCoords(1, -1).onChunkLoad();
        world.setBlock(17, 5, -1, Blocks.stone, 0, 3);
        assertEquals(java.util.List.of("added 17 5 -1", "broken 2"), machine.told);
        assertTrue(part.isInvalid());
        assertNull(world.getTileEntity(17, 5, -1));
    }

    @Test
    void theBlockBesideIsTold() {
        var world = new OwnWorld1710.Building();
        var machine = new OwnWorld1710.Machine();
        world.setBlock(0, 5, 0, machine, 0, 2);
        machine.told.clear();
        world.setBlock(0, 6, 0, new OwnWorld1710.Machine(), 0, 3);
        assertEquals(java.util.List.of("beside BlockAir"), machine.told);
        world.setBlock(0, 7, 0, machine, 0, 2);
        machine.told.clear();
        world.notifyBlocksOfNeighborChange(0, 6, 0, Blocks.stone, 1);
        assertEquals(1, machine.told.size(), "not the one above");
        world.scheduleBlockUpdate(0, 5, 0, machine, 4);
        assertFalse(world.isBlockTickScheduledThisTick(0, 5, 0, machine));
    }

    @Test
    void aNormalCubeIsReadFromItsChunks() {
        var world = new OwnWorld1710.Building();
        world.setBlock(1, 5, 1, Blocks.stone, 0, 2);
        world.setBlock(2, 5, 1, Blocks.glass, 0, 2);
        assertTrue(world.isBlockNormalCubeDefault(1, 5, 1, false));
        assertFalse(world.isBlockNormalCubeDefault(2, 5, 1, true));
        assertFalse(world.isBlockNormalCubeDefault(1, 6, 1, true));
        assertTrue(world.isBlockNormalCubeDefault(30000000, 5, 1, true), "out of the world the asker's answer holds");
        var up = legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.UP;
        assertTrue(world.isSideSolid(1, 5, 1, up, false));
        assertFalse(world.isSideSolid(1, 6, 1, up, true));
        assertTrue(world.isBlockFullCube(1, 5, 1));
        assertFalse(world.isBlockFullCube(1, 6, 1));
        assertTrue(world.checkChunksExist(0, 0, 0, 15, 255, 15));
        assertFalse(world.checkChunksExist(0, 0, 0, 16, 255, 15));
        assertFalse(world.checkChunksExist(0, 256, 0, 1, 300, 1));
        var none = new OwnWorld1710.Fake();
        assertTrue(none.isBlockNormalCubeDefault(1, 5, 1, true));
        assertTrue(none.isSideSolid(1, 5, 1, up, true));
    }

    /** The game's own blocks have their tile entities there too. */
    @Test
    void aChestHoldsThings() {
        var world = new OwnWorld1710.Building();
        world.setBlock(1, 5, 1, Blocks.chest, 0, 2);
        var chest = (legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityChest) world.getTileEntity(1, 5, 1);
        chest.setInventorySlotContents(3, new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(Blocks.stone, 5));
        assertSame(chest, world.getTileEntity(1, 5, 1));
        assertSame(world, chest.getWorldObj());
        assertEquals(5, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(chest.getStackInSlot(3)));
        world.setBlock(2, 5, 1, Blocks.mob_spawner, 0, 2);
        assertNotNull(world.getTileEntity(2, 5, 1));
        assertNull(world.getTileEntity(3, 5, 1));
    }

    @Test
    void aWorldWithoutAProviderIsEmptyAndRefuses() {
        for (World world : new World[] {new OwnWorld1710.Fake(), new OwnWorld1710.Broken()}) {
            assertSame(Blocks.air, world.getBlock(0, 64, 0));
            assertFalse(world.setBlock(0, 64, 0, Blocks.stone, 0, 3));
            assertNull(world.getTileEntity(0, 64, 0));
            assertFalse(world.blockExists(0, 64, 0));
            world.removeTileEntity(0, 64, 0);
            assertNotNull(world.getChunkFromChunkCoords(0, 0));
            assertNotNull(world.getChunkProvider());
        }
    }

    /** A world class that answers a provider, made with each constructor the older versions had. */
    private static final class Old extends World {
        int asked;

        /** The saved world's: 1.3.2 to 1.7.10, with settings before the provider (1.5.2 and 1.6.4 with a log agent after it, which the forward rows drop). */
        Old(legacyconnector.v1_7_10.net.minecraft.world.WorldSettings settings, legacyconnector.v1_7_10.net.minecraft.world.WorldProvider provider,
                legacyconnector.v1_7_10.net.minecraft.profiler.Profiler profiler) {
            super(null, "Old", settings, provider, profiler);
        }

        /** The client world's, provider first: from 1.3.2 on Forge leaves the asking to the class ({@code finishSetup}). */
        Old(legacyconnector.v1_7_10.net.minecraft.world.WorldProvider provider, legacyconnector.v1_7_10.net.minecraft.world.WorldSettings settings,
                legacyconnector.v1_7_10.net.minecraft.profiler.Profiler profiler) {
            super(null, "Old", provider, settings, profiler);
        }

        /** 1.2.5's three. */
        Old(legacyconnector.v1_7_10.net.minecraft.world.WorldSettings settings, legacyconnector.v1_7_10.net.minecraft.world.WorldProvider provider) {
            super(null, "Old", settings, provider);
        }

        Old(legacyconnector.v1_7_10.net.minecraft.world.WorldProvider provider, legacyconnector.v1_7_10.net.minecraft.world.WorldSettings settings) {
            super(null, "Old", provider, settings);
        }

        Old(World other, legacyconnector.v1_7_10.net.minecraft.world.WorldProvider provider) {
            super(other, provider);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider createChunkProvider() {
            asked++;
            return new OwnWorld1710.Chunks(this);
        }
    }

    private static legacyconnector.v1_7_10.net.minecraft.world.WorldProvider provider() {
        return new legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface();
    }

    private static void keepsBlocks(Old world) {
        assertEquals(1, world.asked);
        assertTrue(world.setBlock(3, 64, 3, Blocks.stone, 0, 3));
        assertSame(Blocks.stone, world.getBlock(3, 64, 3));
    }

    @Test
    void settingsFirstAsksForTheProvider() {
        var settings = new legacyconnector.v1_7_10.net.minecraft.world.WorldSettings();
        keepsBlocks(new Old(settings, provider(), null));
    }

    @Test
    void providerFirstLeavesItToTheClass() {
        var settings = new legacyconnector.v1_7_10.net.minecraft.world.WorldSettings();
        var world = new Old(provider(), settings, null);
        assertEquals(0, world.asked);
        world.finishSetup();
        keepsBlocks(world);
    }

    @Test
    void everyConstructorOf125Asks() {
        var settings = new legacyconnector.v1_7_10.net.minecraft.world.WorldSettings();
        keepsBlocks(new Old(settings, provider()));
        keepsBlocks(new Old(provider(), settings));
        var provider = provider();
        var world = new Old(new OwnWorld1710.Building(), provider);
        keepsBlocks(world);
        assertSame(world, provider.worldObj, "registered before the class is asked");
    }
}
