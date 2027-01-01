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

    private static final legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock SKY = legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Sky,
            LAMP = legacyconnector.v1_7_10.net.minecraft.world.EnumSkyBlock.Block;

    @Test
    void lightIsTheSkysAndWhatTheModWrote() {
        var world = new OwnWorld1710.Building();
        assertEquals(0, world.getSkyBlockTypeBrightness(LAMP, 5, 64, 5), "no chunk yet");
        world.setBlock(5, 64, 5, Blocks.stone, 0, 2);
        assertEquals(15, world.getBlockLightValue(5, 65, 5));
        assertEquals(15 << 20 | 7 << 4, world.getLightBrightnessForSkyBlocks(5, 65, 5, 7));
        assertEquals(1.0F, world.getLightBrightness(5, 65, 5));
        world.setLightValue(SKY, 5, 65, 5, 3);
        world.setLightValue(LAMP, 5, 65, 5, 9);
        assertEquals(9, world.getBlockLightValue(5, 65, 5));
        assertEquals(3 << 20 | 9 << 4, world.getLightBrightnessForSkyBlocks(5, 65, 5, 7));
        assertEquals(9, world.getSavedLightValue(LAMP, 5, 65, 5));
        assertEquals(0, world.getSavedLightValue(LAMP, 5, 65, 6));
        World.mcc$set$skylightSubtracted(world, 11);
        assertEquals(4, world.getBlockLightValue(5, 66, 5));
        assertEquals(15, world.getFullBlockLightValue(5, 66, 5));
        assertEquals(0, world.getBlockLightValue(5, -1, 5));
        World.mcc$get$provider(world).hasNoSky = true;
        assertEquals(0, world.getSkyBlockTypeBrightness(SKY, 5, 66, 5));
        assertEquals(15, new OwnWorld1710.Fake().getBlockLightValue(5, 66, 5));
    }

    /** A slab has the light of the places above and beside it. */
    @Test
    void aSlabIsAsLightAsBesideIt() {
        var world = new OwnWorld1710.Building();
        world.setBlock(5, 64, 5, Blocks.stone_slab, 0, 2);
        world.setLightValue(LAMP, 6, 64, 5, 12);
        world.setLightValue(SKY, 5, 64, 5, 0);
        assertEquals(12, world.getSkyBlockTypeBrightness(LAMP, 5, 64, 5));
        assertEquals(0, world.getSavedLightValue(LAMP, 5, 64, 5));
        assertEquals(15, world.getBlockLightValue(5, 64, 5));
        assertEquals(0, world.getBlockLightValue_do(5, 64, 5, false));
    }

    @Test
    void heightsAreTheChunks() {
        var world = new OwnWorld1710.Building();
        assertEquals(0, world.getHeightValue(5, 5));
        world.setBlock(5, 40, 5, Blocks.stone, 0, 2);
        world.setBlock(5, 44, 5, Blocks.leaves, 0, 2);
        assertEquals(45, world.getHeightValue(5, 5));
        assertEquals(41, world.getTopSolidOrLiquidBlock(5, 5), "under the leaves");
        assertEquals(45, world.getPrecipitationHeight(5, 5));
        assertTrue(world.canBlockSeeTheSky(5, 45, 5));
        assertFalse(world.canBlockSeeTheSky(5, 43, 5));
        assertEquals(-1, world.getTopSolidOrLiquidBlock(6, 5));
        assertEquals(64, world.getHeightValue(30000000, 5));
    }

    private static legacyconnector.v1_7_10.net.minecraft.util.Vec3 at(double x, double y, double z) {
        return legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(x, y, z);
    }

    @Test
    void aLineMeetsItsBlocks() {
        var world = new OwnWorld1710.Building();
        world.setBlock(5, 64, 5, Blocks.stone, 0, 2);
        var hit = world.rayTraceBlocks(at(0.5, 64.5, 5.5), at(9.5, 64.5, 5.5));
        assertNotNull(hit);
        assertEquals(java.util.List.of(5, 64, 5, 4), java.util.List.of(hit.blockX, hit.blockY, hit.blockZ, hit.sideHit));
        assertEquals(5.0D, hit.hitVec.xCoord, 1.0E-6);
        assertEquals(1, world.rayTraceBlocks(at(5.5, 70.5, 5.5), at(5.5, 60.5, 5.5)).sideHit);
        assertNull(world.rayTraceBlocks(at(0.5, 66.5, 5.5), at(9.5, 66.5, 5.5)));
        assertNull(new OwnWorld1710.Fake().rayTraceBlocks(at(0.5, 66.5, 5.5), at(9.5, 66.5, 5.5)));
    }

    @Test
    void aBoxMeetsItsBlocks() {
        var world = new OwnWorld1710.Building();
        world.setBlock(5, 64, 5, Blocks.stone, 0, 2);
        var in = legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(5.2, 64.5, 5.2, 5.8, 66, 5.8);
        var boxes = world.func_147461_a(in);
        assertEquals(1, boxes.size());
        assertEquals(65.0D, ((legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB) boxes.get(0)).maxY);
        assertEquals(1, world.getCollidingBoundingBoxes(null, in).size());
        assertEquals(0, world.func_147461_a(in.getOffsetBoundingBox(0, 3, 0)).size());
        assertEquals(java.util.List.of(), world.getEntitiesWithinAABB(legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, in));
        assertNull(world.getClosestPlayer(5, 64, 5, -1));
    }

    /** Particles and sounds are for its listeners; nothing of the game hears them. */
    @Test
    void itsListenersAreTold() {
        var world = new OwnWorld1710.Building();
        var told = new java.util.ArrayList<String>();
        world.addWorldAccess(new legacyconnector.v1_7_10.net.minecraft.world.IWorldAccess() {
            @Override
            public void spawnParticle(String name, double x, double y, double z, double vx, double vy, double vz) {
                told.add(name + " " + x);
            }

            @Override
            public void playSound(String name, double x, double y, double z, float volume, float pitch) {
                told.add(name + " " + volume);
            }
        });
        world.spawnParticle("smoke", 1.5, 2, 3, 0, 0, 0);
        world.playSoundEffect(1, 2, 3, "random.click", 0.5F, 1);
        assertEquals(java.util.List.of("smoke 1.5", "random.click 0.5"), told);
    }

    private static class Ticking extends legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity {
        int ticks;

        @Override
        public void updateEntity() {
            ticks++;
        }
    }

    @Test
    void itsTileEntitiesTick() {
        var world = new OwnWorld1710.Building();
        world.setBlock(1, 5, 1, new OwnWorld1710.Machine(), 0, 2);
        var tile = new Ticking();
        world.setTileEntity(1, 5, 1, tile);
        world.updateEntities();
        world.updateEntities();
        assertEquals(2, tile.ticks);
        tile.invalidate();
        world.updateEntities();
        assertEquals(2, tile.ticks);
        assertFalse(World.mcc$get$loadedTileEntityList(world).contains(tile));
    }

    /** A mod's class hears of each block put through the method 1.7.10's setBlock called. */
    private static final class Watching extends World {
        final java.util.List<String> told = new java.util.ArrayList<>();

        Watching() {
            super(null, "Watching", new legacyconnector.v1_7_10.net.minecraft.world.WorldSettings(), provider(), null);
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider createChunkProvider() {
            return new OwnWorld1710.Chunks(this);
        }

        @Override
        public void markAndNotifyBlock(int x, int y, int z, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk chunk,
                legacyconnector.v1_7_10.net.minecraft.block.Block before, legacyconnector.v1_7_10.net.minecraft.block.Block now, int flags) {
            told.add(x + " " + flags);
            super.markAndNotifyBlock(x, y, z, chunk, before, now, flags);
        }
    }

    @Test
    void aPutBlockIsMarkedAndBreaksToAir() {
        var world = new Watching();
        world.setBlock(4, 5, 1, Blocks.stone, 0, 2);
        assertEquals(java.util.List.of("4 2"), world.told);
        assertTrue(world.breakBlock(4, 5, 1, false));
        assertTrue(world.isAirBlock(4, 5, 1));
        assertFalse(world.breakBlock(4, 5, 1, false));
    }

    /** An entity there is as bright as its place, at two thirds of its height. */
    @Test
    void anEntityHasTheLightOfItsPlace() {
        var world = new OwnWorld1710.Building();
        world.setBlock(5, 64, 5, Blocks.stone, 0, 2);
        var zombie = new OwnWorld1710.Rider(world);
        zombie.setPosition(5.5, 65, 5.5);
        world.setLightValue(SKY, 5, 66, 5, 2);
        world.setLightValue(LAMP, 5, 66, 5, 6);
        assertEquals(2 << 20 | 6 << 4, zombie.getBrightnessForRender(1));
        assertEquals(World.mcc$get$provider(world).lightBrightnessTable[6], zombie.getBrightness(1));
        zombie.setPosition(50.5, 65, 5.5);
        assertEquals(0.0F, zombie.getBrightness(1), "no chunk there");
        assertNull(world.findClosestStructure("Stronghold", 0, 0, 0));
    }

    /** A provider may hand over a chunk's tile entities while it still makes the chunk: 1.7.10 put them into the ticking list and asked for nothing. */
    @Test
    void addedTileEntitiesOnlyTick() {
        int[] asked = {0};
        var world = new World(null, "Loading", new legacyconnector.v1_7_10.net.minecraft.world.WorldSettings(), provider(), null) {
            @Override
            public legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk getChunkFromChunkCoords(int x, int z) {
                asked[0]++;
                return super.getChunkFromChunkCoords(x, z);
            }

            @Override
            public legacyconnector.v1_7_10.net.minecraft.world.chunk.IChunkProvider createChunkProvider() {
                return new OwnWorld1710.Chunks(this);
            }
        };
        world.setBlock(1, 5, 1, new OwnWorld1710.Machine(), 0, 2);
        var there = world.getTileEntity(1, 5, 1);
        var tile = new Ticking();
        tile.setWorldObj(world);
        tile.xCoord = 1;
        tile.yCoord = 5;
        tile.zCoord = 1;
        var still = new Ticking() {
            @Override
            public boolean canUpdate() {
                return false;
            }
        };
        asked[0] = 0;
        world.func_147448_a(java.util.List.of(tile, still));
        assertEquals(0, asked[0]);
        assertTrue(World.mcc$get$loadedTileEntityList(world).contains(tile));
        assertFalse(World.mcc$get$loadedTileEntityList(world).contains(still));
        assertSame(there, world.getTileEntity(1, 5, 1));
        assertFalse(there.isInvalid());
        world.updateEntities();
        assertEquals(1, tile.ticks);
    }
}
