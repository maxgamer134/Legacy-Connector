package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.SubscribeEvent;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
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
        assertEquals(0, new OwnWorld1710.Fake().getBlockLightValue(5, 66, 5), "an empty chunk has no light");
    }

    /** Each way to ask for the light where a provider hands out an empty chunk, whether it calls that a chunk or not. */
    @Test
    void anEmptyChunkIsDark() {
        for (boolean exists : new boolean[] {false, true}) {
            var world = new World(null, "Empty", new legacyconnector.v1_7_10.net.minecraft.world.WorldSettings(), new legacyconnector.v1_7_10.net.minecraft.world.WorldProviderSurface(), null) {
                @Override
                public boolean chunkExists(int x, int z) {
                    return exists;
                }
            };
            int sky = exists ? 0 : 15;
            String where = exists ? "an empty chunk" : "no chunk";
            assertEquals(0, world.getBlockLightValue(5, 66, 5), where);
            assertEquals(0, world.getBlockLightValue_do(5, 66, 5, false), where);
            assertEquals(0, world.getFullBlockLightValue(5, 300, 5), where);
            assertEquals(World.mcc$get$provider(world).lightBrightnessTable[0], world.getLightBrightness(5, 66, 5), where);
            assertEquals(sky, world.getSavedLightValue(SKY, 5, 66, 5), where);
            assertEquals(0, world.getSavedLightValue(LAMP, 5, 66, 5), where);
            assertEquals(sky, world.getSkyBlockTypeBrightness(SKY, 5, 66, 5), where);
            assertEquals(0, world.getSkyBlockTypeBrightness(LAMP, 5, 66, 5), where);
            assertEquals(sky << 20 | 7 << 4, world.getLightBrightnessForSkyBlocks(5, 66, 5, 7), where);
            assertFalse(world.canBlockSeeTheSky(5, 66, 5), where);
        }
        assertEquals(15, new OwnWorld1710.Fake().getBlockLightValue(30000000, 66, 5), "past the edge of the world");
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

    /** Full cubes pass on the strong power they get, other blocks their own. */
    @Test
    void powerGoesThroughItsBlocks() {
        var world = new OwnWorld1710.Building();
        var lamp = new OwnWorld1710.Source();
        world.setBlock(5, 64, 5, lamp, 0, 2);
        assertEquals(9, world.isBlockProvidingPowerTo(5, 64, 5, 4));
        assertEquals(12, world.getIndirectPowerLevelTo(5, 64, 5, 4));
        assertTrue(world.getIndirectPowerOutput(5, 64, 5, 4));
        assertEquals(java.util.List.of(4, 4, 4), lamp.sides);
        world.setBlock(6, 64, 5, Blocks.stone, 0, 2);
        assertEquals(9, world.getBlockPowerInput(6, 64, 5));
        assertEquals(12, world.getStrongestIndirectPower(6, 64, 5));
        assertEquals(9, world.getIndirectPowerLevelTo(6, 64, 5, 4));
        assertEquals(9, world.getStrongestIndirectPower(7, 64, 5));
        assertTrue(world.isBlockIndirectlyGettingPowered(7, 64, 5));
        assertFalse(world.isBlockIndirectlyGettingPowered(9, 64, 5));
        assertFalse(new OwnWorld1710.Fake().isBlockIndirectlyGettingPowered(5, 64, 5));
    }

    /** The game's own blocks too: a block of redstone and a wire that lies beside it. */
    @Test
    void theGamesBlocksGivePower() {
        var world = new OwnWorld1710.Building();
        world.setBlock(5, 64, 5, Blocks.redstone_block, 0, 2);
        assertEquals(15, world.getIndirectPowerLevelTo(5, 64, 5, 4));
        assertEquals(0, world.isBlockProvidingPowerTo(5, 64, 5, 4));
        world.setBlock(6, 64, 5, Blocks.redstone_wire, 14, 2);
        assertEquals(14, Blocks.redstone_wire.isProvidingWeakPower(world, 6, 64, 5, 4));
        assertEquals(0, Blocks.redstone_wire.isProvidingWeakPower(world, 6, 64, 5, 2), "the wire runs along x");
    }

    private static OwnWorld1710.Building floor() {
        var world = new OwnWorld1710.Building();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) world.setBlock(x * 16 + 8, 1, z * 16 + 8, Blocks.stone, 0, 2);
        for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) world.setBlock(x, 64, z, Blocks.stone, 0, 2);
        return world;
    }

    private static OwnWorld1710.Crate crate(World world, double x, double y, double z) {
        var crate = new OwnWorld1710.Crate(world);
        crate.setPosition(x, y, z);
        return crate;
    }

    /** It falls on the floor, and the world ticks it, finds it and lets it go. */
    @Test
    void itsEntitiesLive() {
        var world = floor();
        var crate = crate(world, 5.5, 68, 5.5);
        assertTrue(world.spawnEntityInWorld(crate));
        assertEquals(java.util.List.of(crate), World.mcc$get$loadedEntityList(world));
        for (int i = 0; i < 20; i++) world.updateEntities();
        assertEquals(20, crate.ticks);
        assertEquals(20, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$ticksExisted(crate));
        assertEquals(65.0D, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(crate), 1.0E-9);
        assertTrue(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$onGround(crate));
        assertEquals(2.8F, crate.fell, 1.0E-4F, "the last piece, which ends on the floor, was not counted");
        var box = legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(5, 65, 5, 6, 66, 6);
        assertEquals(java.util.List.of(crate), world.getEntitiesWithinAABB(OwnWorld1710.Crate.class, box));
        assertEquals(java.util.List.of(), world.getEntitiesWithinAABB(OwnWorld1710.Rider.class, box));
        assertEquals(java.util.List.of(crate), world.getEntitiesWithinAABBExcludingEntity(null, box));
        assertEquals(java.util.List.of(), world.getEntitiesWithinAABBExcludingEntity(crate, box));
        assertEquals(java.util.List.of(), world.getEntitiesWithinAABB(OwnWorld1710.Crate.class, box.getOffsetBoundingBox(3, 0, 0)));
        crate.setDead();
        world.updateEntities();
        assertEquals(20, crate.ticks);
        assertEquals(java.util.List.of(), World.mcc$get$loadedEntityList(world));
        assertEquals(java.util.List.of(), world.getEntitiesWithinAABBExcludingEntity(null, box));
    }

    /** It goes along with the chunk lists, stops at a wall and steps up where it can. */
    @Test
    void itsEntitiesMove() {
        var world = floor();
        for (int x = 16; x < 32; x++) world.setBlock(x, 64, 5, Blocks.stone, 0, 2);
        var crate = crate(world, 15.5, 65, 5.5);
        assertTrue(world.spawnEntityInWorld(crate));
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$motionX(crate, 1);
        world.updateEntities();
        assertEquals(16.5D, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(crate), 1.0E-9);
        var in = new java.util.ArrayList<Object>();
        var all = legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(-100, 0, -100, 100, 255, 100);
        world.getChunkFromChunkCoords(0, 0).getEntitiesWithinAABBForEntity(null, all, in, null);
        assertEquals(java.util.List.of(), in);
        world.getChunkFromChunkCoords(1, 0).getEntitiesWithinAABBForEntity(null, all, in, null);
        assertEquals(java.util.List.of(crate), in);
        world.setBlock(18, 65, 5, Blocks.stone, 0, 2);
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$motionX(crate, 3);
        crate.moveEntity(3, 0, 0);
        assertEquals(17.75D, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(crate), 1.0E-9);
        assertEquals(0.0D, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$motionX(crate));
        assertTrue(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$isCollidedHorizontally(crate));
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$stepHeight(crate, 1);
        crate.moveEntity(1, -0.1, 0);
        assertEquals(18.75D, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posX(crate), 1.0E-9);
        assertEquals(66.0D, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$posY(crate), 1.0E-9);
    }

    /** A player is let in where no chunk is yet, and is one of the world's players until it is taken out. */
    @Test
    void aPlayerNeedsNoChunk() throws Exception {
        var world = new OwnWorld1710.Building();
        var player = Allocated.of(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP.class);
        assertTrue(world.spawnEntityInWorld(player));
        assertEquals(java.util.List.of(player), World.mcc$get$playerEntities(world));
        assertEquals(java.util.List.of(player), World.mcc$get$loadedEntityList(world));
        world.removeEntity(player);
        assertEquals(java.util.List.of(), World.mcc$get$playerEntities(world));
        assertTrue(Entity.mcc$get$isDead(player));
    }

    /** Hears each chunk an entity goes into. */
    public static class Entered {
        final java.util.List<String> heard = new java.util.ArrayList<>();

        @SubscribeEvent
        public void on(legacyconnector.v1_7_10.net.minecraftforge.event.entity.EntityEvent.EnteringChunk e) {
            if (e.entity instanceof OwnWorld1710.Crate) heard.add(e.oldChunkX + " " + e.oldChunkZ + " to " + e.newChunkX + " " + e.newChunkZ);
        }
    }

    @Test
    void modsHearOfTheChunksItEnters() {
        var world = floor();
        for (int x = 16; x < 32; x++) world.setBlock(x, 64, 5, Blocks.stone, 0, 2);
        var crate = crate(world, 15.5, 65, 5.5);
        var entered = new Entered();
        var bus = legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
        bus.register(entered);
        try {
            assertTrue(world.spawnEntityInWorld(crate));
            Entity.mcc$set$motionX(crate, 1);
            world.updateEntities();
        } finally {
            bus.unregister(entered);
        }
        assertEquals(java.util.List.of("0 0 to 0 0", "0 0 to 1 0"), entered.heard);
    }

    private static OwnWorld1710.Crate used(World world) {
        var crate = crate(world, 4.5, 20, 5.5);
        Entity.mcc$set$motionY(crate, 0.25);
        Entity.mcc$set$rotationYaw(crate, 90);
        Entity.mcc$set$ticksExisted(crate, 40);
        Entity.mcc$set$fallDistance(crate, 3);
        Entity.mcc$set$fire(crate, 60);
        crate.setAir(120);
        crate.getEntityData().setInteger("mark", 7);
        return crate;
    }

    /** All that 1.7.10 wrote for every entity is in the save, and is read again. */
    @Test
    void itsEntitiesAreSaved() {
        var world = floor();
        var crate = used(world);
        var tag = new NBTTagCompound();
        crate.writeToNBT(tag);
        var again = new OwnWorld1710.Crate(world);
        again.readFromNBT(tag);
        assertEquals(4.5, Entity.mcc$get$posX(again));
        assertEquals(20, Entity.mcc$get$prevPosY(again));
        assertEquals(0.25, Entity.mcc$get$motionY(again));
        assertEquals(90, Entity.mcc$get$rotationYaw(again));
        assertEquals(3, Entity.mcc$get$fallDistance(again));
        assertEquals(60, Entity.mcc$get$fire(again));
        assertEquals(120, again.getAir());
        assertEquals(crate.getUniqueID(), again.getUniqueID());
        assertEquals(7, again.getEntityData().getInteger("mark"));
    }

    /** An entity made in no level gets its counterpart in the game when it is spawned in one, and is still where it was put. */
    @Test
    void itKeepsItsPlaceWhenTheGameTakesIt() throws Exception {
        for (World from : new World[] {floor(), null}) {
            var crate = used(from);
            var id = crate.getUniqueID();
            var host = new net.minecraft.world.entity.Marker(net.minecraft.world.entity.EntityType.MARKER, BlocksLevel.of(java.util.Map.of()).withWorldData().withServer());
            crate.mcc$hosted(host);
            assertEquals(new net.minecraft.world.phys.Vec3(4.5, 20, 5.5), host.position());
            assertEquals(20, Entity.mcc$get$posY(crate));
            assertEquals(0.25, host.getDeltaMovement().y);
            assertEquals(90, host.getYRot());
            assertEquals(40, host.tickCount);
            assertEquals(3, host.fallDistance);
            assertEquals(60, host.getRemainingFireTicks());
            assertEquals(id, host.getUUID());
            assertEquals(7, host.getPersistentData().getInt("mark"));
        }
    }

    /** The view of a server that has stopped finds nothing. */
    @Test
    void aStoppedServersWorldFindsNothing() throws Exception {
        var world = World.mcc$wrap(BlocksLevel.of(java.util.Map.of()).withWorldData().withServer());
        var held = World.class.getDeclaredField("mcc$level");
        held.setAccessible(true);
        var ref = (org.kylebeep.legacyconnector.core.worldgen.RegionRef) held.get(world);
        ref.letGo();
        var left = ref.getClass().getDeclaredField("left");
        left.setAccessible(true);
        left.set(ref, null);
        var box = legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(0, 0, 0, 9, 9, 9);
        assertEquals(java.util.List.of(), world.getEntitiesWithinAABBExcludingEntity(null, box));
        assertEquals(java.util.List.of(), world.getEntitiesWithinAABB(Entity.class, box));
    }

    /** Where the world has no chunk nothing is spawned, and where the chunks around are missing nothing moves. */
    @Test
    void itsEntitiesNeedTheirChunks() {
        var world = new OwnWorld1710.Building();
        assertFalse(world.spawnEntityInWorld(crate(world, 5.5, 68, 5.5)));
        assertFalse(new OwnWorld1710.Fake().spawnEntityInWorld(crate(world, 5.5, 68, 5.5)));
        world.setBlock(5, 64, 5, Blocks.stone, 0, 2);
        var crate = crate(world, 5.5, 68, 5.5);
        assertTrue(world.spawnEntityInWorld(crate));
        world.updateEntities();
        assertEquals(0, crate.ticks);
    }

    @Test
    void anEntityNamesItsWorld() {
        var world = new OwnWorld1710.Building();
        var entity = new OwnWorld1710.Rider(world);
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$posX(entity, 1.5);
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$posY(entity, 64);
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$posZ(entity, -2.25);
        assertEquals(String.format("Rider['%s'/%d, l='Dummy', x=%.2f, y=%.2f, z=%.2f]", entity.getCommandSenderName(), entity.getEntityId(), 1.5, 64.0, -2.25), entity.toString());
        var other = new OwnWorld1710.Fake();
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$worldObj(entity, other);
        assertSame(other, legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$worldObj(entity));
        legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$set$worldObj(entity, null);
        assertTrue(entity.toString().contains("l='~NULL~'"));
    }

    /** 1.7.10 worked out a chunk's sky light when a block above the land opened a new section, and only then. */
    @Test
    void aNewSectionAsksForTheSkyLight() {
        var world = new OwnWorld1710.Building();
        var asked = new int[1];
        var chunk = new legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk(world, 0, 0) {
            @Override
            public void generateSkylightMap() {
                asked[0]++;
                super.generateSkylightMap();
            }
        };
        asked[0] = 0;
        assertTrue(chunk.func_150807_a(5, 64, 5, Blocks.stone, 0));
        assertEquals(1, asked[0]);
        assertEquals(65, chunk.getHeightValue(5, 5));
        assertTrue(chunk.func_150807_a(5, 70, 5, Blocks.stone, 0));
        assertEquals(1, asked[0], "the section was there");
        assertEquals(71, chunk.getHeightValue(5, 5));
        assertTrue(chunk.func_150807_a(5, 20, 5, Blocks.stone, 0));
        assertEquals(1, asked[0], "below the top block");
        assertEquals(71, chunk.getHeightValue(5, 5));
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
