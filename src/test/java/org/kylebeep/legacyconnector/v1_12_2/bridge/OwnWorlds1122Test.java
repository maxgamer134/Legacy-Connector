package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import testmod1122.OwnWorld1122;

/** A world a 1.12.2 mod makes itself keeps its blocks in the provider it gives itself. */
class OwnWorlds1122Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void blocksStayWhereTheyArePut() {
        var world = new OwnWorld1122.Building();
        var pos = new BlockPos(-3, 70, 40);
        var stone = Blocks.STONE.getDefaultState();
        assertTrue(world.setBlockState(pos, stone, 3));
        assertSame(Blocks.STONE, world.getBlockState(pos).getBlock());
        assertFalse(world.setBlockState(pos, stone, 3), "nothing changed");
        assertFalse(world.isAirBlock(pos));
        assertTrue(world.isAirBlock(pos.up()));
        assertFalse(world.setBlockState(new BlockPos(0, 256, 0), stone, 3));
        assertFalse(world.setBlockState(new BlockPos(0, -1, 0), stone, 3));
        assertTrue(world.setBlockToAir(pos));
        assertTrue(world.isAirBlock(pos));
    }

    @Test
    void aBlockIsToldAndHasItsTileEntity() {
        var world = new OwnWorld1122.Building();
        var machine = new OwnWorld1122.Machine();
        var pos = new BlockPos(17, 5, -1);
        assertTrue(world.setBlockState(pos, machine.getDefaultState(), 3));
        assertEquals(java.util.List.of("added 17 5 -1"), machine.told);
        var part = assertInstanceOf(OwnWorld1122.Part.class, world.getTileEntity(pos));
        assertSame(part, world.getTileEntity(pos));
        assertSame(world, part.getWorld());
        assertEquals(pos, part.getPos());
        assertEquals(1, part.loads);
        assertEquals(java.util.List.of(part), World.mcc$get$loadedTileEntityList(world));
        world.getChunk(1, -1).onLoad();
        world.setBlockState(pos, Blocks.STONE.getDefaultState(), 3);
        assertEquals(java.util.List.of("added 17 5 -1", "broken"), machine.told);
        assertTrue(part.isInvalid());
        assertNull(world.getTileEntity(pos));
        assertEquals(java.util.List.of(), World.mcc$get$loadedTileEntityList(world));
    }

    @Test
    void theBlockBesideIsTold() {
        var world = new OwnWorld1122.Building();
        var machine = new OwnWorld1122.Machine();
        world.setBlockState(new BlockPos(0, 5, 0), machine.getDefaultState(), 2);
        machine.told.clear();
        world.setBlockState(new BlockPos(0, 6, 0), Blocks.STONE.getDefaultState(), 3);
        assertEquals(java.util.List.of("beside 6"), machine.told);
    }

    @Test
    void aServerWorldAsksItsClassForTheProvider() {
        var world = new OwnWorld1122.Simulation();
        assertEquals(1, world.asked);
        assertFalse(world.isBlockLoaded(new BlockPos(0, 64, 0)));
        world.setBlockState(new BlockPos(0, 64, 0), Blocks.STONE.getDefaultState(), 2);
        assertSame(Blocks.STONE, world.getBlockState(new BlockPos(0, 64, 0)).getBlock());
        assertTrue(world.isBlockLoaded(new BlockPos(0, 64, 0)));
        assertInstanceOf(OwnWorld1122.Chunks.class, World.mcc$get$chunkProvider(world));
    }

    /** Chunk.setBlockState: the first block of a section makes the chunk's sky light anew, the next ones there do not. */
    @Test
    void theFirstBlockOfASectionMakesTheSkyLight() {
        int[] made = {0};
        var world = new OwnWorld1122.Building();
        var chunk = new legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk(world, 0, 0) {
            @Override
            public void generateSkylightMap() {
                made[0]++;
                super.generateSkylightMap();
            }
        };
        var stone = Blocks.STONE.getDefaultState();
        chunk.setBlockState(new BlockPos(1, 5, 1), stone);
        assertEquals(1, made[0]);
        chunk.setBlockState(new BlockPos(2, 6, 1), stone);
        assertEquals(1, made[0]);
        chunk.setBlockState(new BlockPos(2, 70, 1), stone);
        assertEquals(2, made[0]);
    }

    private static final class Climate extends legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider {
        final java.util.List<Integer> heights = new java.util.ArrayList<>();
        float answer;

        @Override
        public float getTemperatureAtHeight(float temperature, int height) {
            heights.add(height);
            return answer;
        }
    }

    /** BlockCauldron.fillWithRain: the biome provider says how warm it is up there, from 0.15 on the rain fills it. */
    @Test
    void theBiomeProviderDecidesWhetherRainFillsACauldron() throws ReflectiveOperationException {
        var climate = new Climate();
        var world = new testmod1122.Cavern1122(1) {
            @Override
            public legacyconnector.v1_12_2.net.minecraft.world.biome.BiomeProvider getBiomeProvider() {
                return climate;
            }
        };
        org.kylebeep.legacyconnector.Allocated.set(world, World.class, "rand", new java.util.Random() {
            @Override
            public int nextInt(int bound) {
                return 1; // it rains into it one time in twenty
            }
        });
        var pos = new BlockPos(3, 60, 3);
        var level = legacyconnector.v1_12_2.net.minecraft.block.BlockCauldron.LEVEL;
        world.setBlockState(pos, Blocks.CAULDRON.getDefaultState(), 2);
        climate.answer = 0.1F;
        Blocks.CAULDRON.fillWithRain(world, pos);
        assertEquals(java.util.List.of(60), climate.heights);
        assertEquals(0, world.getBlockState(pos).getValue(level));
        climate.answer = 0.2F;
        Blocks.CAULDRON.fillWithRain(world, pos);
        assertEquals(1, world.getBlockState(pos).getValue(level));
    }

    /** World.isBlockNormalCube: no chunk there, and the caller's own answer holds; above and below the world nothing is. */
    @Test
    void aNormalCubeIsReadFromItsChunks() {
        var world = new OwnWorld1122.Building();
        world.setBlockState(new BlockPos(1, 5, 1), Blocks.STONE.getDefaultState(), 2);
        world.setBlockState(new BlockPos(2, 5, 1), Blocks.GLASS.getDefaultState(), 2);
        assertTrue(world.isBlockNormalCube(new BlockPos(1, 5, 1), false));
        assertFalse(world.isBlockNormalCube(new BlockPos(2, 5, 1), true));
        assertFalse(world.isBlockNormalCube(new BlockPos(1, 6, 1), true));
        assertTrue(world.isBlockNormalCube(new BlockPos(100, 5, 1), true));
        assertFalse(world.isBlockNormalCube(new BlockPos(100, 5, 1), false));
        assertFalse(world.isBlockNormalCube(new BlockPos(1, 256, 1), true));
        var up = legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;
        assertTrue(world.isSideSolid(new BlockPos(1, 5, 1), up, false));
        assertFalse(world.isSideSolid(new BlockPos(1, 6, 1), up, true));
        assertTrue(world.isSideSolid(new BlockPos(1, 256, 1), up, true), "out of the world the asker's answer holds");
        assertTrue(world.isBlockFullCube(new BlockPos(1, 5, 1)));
        assertFalse(world.isBlockFullCube(new BlockPos(1, 6, 1)));
    }

    /** World.getLightBrightness: the provider's table at the light the world itself answers. */
    @Test
    void theBrightnessFollowsTheWorldsOwnLight() {
        // World's constructor leaves the provider as it got it; the mod fills its table
        var provider = new legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface() {
            {
                generateLightBrightnessTable();
            }
        };
        var world = new World(null, null, provider, null, false) {
            @Override
            public int getLightFromNeighbors(BlockPos pos) {
                return pos.getX();
            }
        };
        var table = World.mcc$get$provider(world).getLightBrightnessTable();
        assertEquals(table[15], world.getLightBrightness(new BlockPos(15, 5, 0)));
        assertEquals(table[4], world.getLightBrightness(new BlockPos(4, 5, 0)));
        assertTrue(table[4] < table[15]);
    }

    /** Block.spawnAsEntity put the item into whatever world it was given. */
    @Test
    void aDroppedItemIsGivenToTheWorld() {
        var put = new java.util.ArrayList<legacyconnector.v1_12_2.net.minecraft.entity.Entity>();
        var world = new World(null, null, new legacyconnector.v1_12_2.net.minecraft.world.WorldProviderSurface(), null, false) {
            @Override
            public boolean spawnEntity(legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
                return put.add(entity);
            }
        };
        var stack = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.APPLE, 3);
        legacyconnector.v1_12_2.net.minecraft.block.Block.spawnAsEntity(world, new BlockPos(4, 60, 5), stack);
        assertEquals(1, put.size());
        var item = assertInstanceOf(legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class, put.get(0));
        assertEquals(3, item.getItem().getCount());
        double x = legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posX(item);
        assertTrue(x >= 4.25 && x <= 4.75, "x " + x);
    }

    private static final class Dummy extends legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer {
        Dummy(World world, com.mojang.authlib.GameProfile profile) {
            super(world, profile);
        }
    }

    /** A player made to be drawn in such a world: its name, its place over the spawn (EntityPlayer's constructor) and slots of its own. */
    @Test
    void aPlayerLivesInAWorldOfAMods() {
        var world = new OwnWorld1122.Building();
        var profile = new com.mojang.authlib.GameProfile(new java.util.UUID(1, 2), "Dummy");
        var player = new Dummy(world, profile);
        assertSame(profile, player.getGameProfile());
        assertEquals("Dummy", player.getName());
        assertFalse(player.isSpectator());
        assertFalse(player.isCreative());
        assertEquals(1.62F, player.getEyeHeight());
        var spawn = world.getSpawnPoint();
        assertEquals(spawn.getX() + 0.5, legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posX(player));
        assertEquals(spawn.getY() + 1.0, legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$posY(player));
        var inventory = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.mcc$get$inventory(player);
        assertEquals(41, inventory.getSizeInventory());
        assertTrue(inventory.isEmpty());
        var apple = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.APPLE);
        inventory.setInventorySlotContents(38, apple);
        assertSame(apple, inventory.getStackInSlot(38));
        assertTrue(legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.NOT_SPECTATING.apply(player));
        assertTrue(legacyconnector.v1_12_2.net.minecraft.util.EntitySelectors.CAN_AI_TARGET.apply(player));
    }

    @Test
    void aWorldThatAnswersItsBlocksItselfIsAskedForAir() {
        var world = new OwnWorld1122.Fake();
        world.there = Blocks.STONE.getDefaultState();
        assertFalse(world.isAirBlock(world.at));
        assertTrue(world.isAirBlock(world.at.up()));
        assertFalse(world.setBlockState(world.at.up(), world.there, 3));
        assertNull(world.getTileEntity(world.at));
    }

    @Test
    void heightsAreTheChunks() {
        var world = new OwnWorld1122.Building();
        assertEquals(0, world.getHeight(5, 5));
        world.setBlockState(new BlockPos(5, 40, 5), Blocks.STONE.getDefaultState(), 2);
        world.setBlockState(new BlockPos(5, 44, 5), Blocks.LEAVES.getDefaultState(), 2);
        assertEquals(45, world.getHeight(5, 5));
        assertEquals(new BlockPos(5, 41, 5), world.getTopSolidOrLiquidBlock(new BlockPos(5, 0, 5)), "under the leaves");
        assertEquals(45, world.getPrecipitationHeight(new BlockPos(5, 0, 5)).getY());
        assertTrue(world.canSeeSky(new BlockPos(5, 45, 5)));
        assertFalse(world.canSeeSky(new BlockPos(5, 43, 5)));
        assertEquals(-1, world.getTopSolidOrLiquidBlock(new BlockPos(6, 0, 5)).getY());
    }

    @Test
    void aBoxMeetsItsBlocks() {
        var world = new OwnWorld1122.Building();
        world.setBlockState(new BlockPos(5, 64, 5), Blocks.STONE.getDefaultState(), 2);
        var in = new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(5.2, 64.5, 5.2, 5.8, 66, 5.8);
        var boxes = world.getCollisionBoxes(null, in);
        assertEquals(1, boxes.size());
        assertEquals(65.0D, boxes.get(0).maxY);
        assertEquals(0, world.getCollisionBoxes(null, in.offset(0, 3, 0)).size());
    }
}
