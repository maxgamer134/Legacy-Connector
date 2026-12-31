package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.init.Blocks;
import legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.GenRegionForTests;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;

/** Whom Forge 1.7.10 told about a changed tile entity (World.func_147453_f), what a new spawner held and what counted as ground, read from the bytecode. */
class PlacedByMods1710Test {
    private static final BlockPos AT = new BlockPos(3, 70, 5);

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    private static <T extends Block> T hosted(T block) {
        block.mcc$modern = LegacyBlockAdapter.create(block).block();
        return block;
    }

    static class Reader extends Block {
        final List<String> told = new ArrayList<>();

        Reader() {
            super(Material.rock);
        }

        @Override
        public boolean getWeakChanges(IBlockAccess world, int x, int y, int z) {
            return true;
        }

        @Override
        public void onNeighborChange(IBlockAccess world, int x, int y, int z, int tileX, int tileY, int tileZ) {
            told.add("tile " + (tileX - x) + " " + (tileY - y) + " " + (tileZ - z));
        }

        @Override
        public void onNeighborBlockChange(World world, int x, int y, int z, Block block) {
            told.add("block");
        }
    }

    static class Rock extends Block {
        Rock(Material material) {
            super(material);
        }
    }

    @Test
    void aBlockHearsOfTheTileEntityBesideIt() throws ReflectiveOperationException {
        var reader = hosted(new Reader());
        var level = BlocksLevel.of(Map.of(AT, reader.mcc$modern.defaultBlockState())).withServer().withWorldData();
        level.updateNeighbourForOutputSignal(AT.north(), net.minecraft.world.level.block.Blocks.CHEST);
        assertEquals(List.of("tile 0 0 -1"), reader.told);
    }

    @Test
    void andOfOneBehindASolidBlockWhenItAsksForThat() throws ReflectiveOperationException {
        var reader = hosted(new Reader());
        var state = reader.mcc$modern.defaultBlockState();
        var level = BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData();
        assertTrue(state.getWeakChanges(level, AT));
        assertFalse(hosted(new Rock(Material.rock)).mcc$modern.defaultBlockState().getWeakChanges(level, AT));
        state.handleNeighborChanged(level, AT, net.minecraft.world.level.block.Blocks.CHEST, AT.north(2), false);
        state.handleNeighborChanged(level, AT, net.minecraft.world.level.block.Blocks.CHEST, AT.north(), false);
        assertEquals(List.of("tile 0 0 -2", "block"), reader.told);
    }

    private static String mob(net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        var data = ((SpawnerBlockEntity) level.getBlockEntity(pos)).getSpawner().nextSpawnData;
        return data == null ? null : data.entityToSpawn().getString("id");
    }

    @Test
    void aSpawnerAModPutsThereHoldsAPig() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        level.writes = true;
        level.madeTiles = new HashMap<>();
        World.mcc$wrap(level).setBlock(AT.getX(), AT.getY(), AT.getZ(), Blocks.mob_spawner, 0, 3);
        assertEquals("minecraft:pig", mob(level, AT));
        level.setBlock(AT.above(), net.minecraft.world.level.block.Blocks.SPAWNER.defaultBlockState(), 3);
        assertNull(mob(level, AT.above()), "the game's own spawners stay as they are");
        var region = GenRegionForTests.empty().withTiles();
        World.mcc$wrap(region).setBlock(AT.getX(), AT.getY(), AT.getZ(), Blocks.mob_spawner, 0, 2);
        assertEquals("minecraft:pig", mob(region.getChunk(AT), AT));
    }

    private interface Placing {
        void at(World world, int x, int y, int z, int id);
    }

    /** The versions before 1.7 write by number, each through calls of its own: 1.6.4 and 1.5.2, then 1.4.7 and 1.2.5. */
    @Test
    void soDoTheOnesOfTheOlderVersions() throws ReflectiveOperationException {
        var calls = new java.util.LinkedHashMap<String, Placing>();
        calls.put("1.6.4", (w, x, y, z, id) -> legacyconnector.v1_6_4.facade.net.minecraft.world.World.setBlock(w, x, y, z, id, 0, 2));
        calls.put("1.6.4 short", legacyconnector.v1_6_4.facade.net.minecraft.world.World::setBlock);
        calls.put("1.4.7", (w, x, y, z, id) -> org.kylebeep.legacyconnector.v1_6_4.bridge.Redirects147.setBlockAndMetadataWithNotify(w, x, y, z, id, 0));
        calls.put("1.4.7 short", org.kylebeep.legacyconnector.v1_6_4.bridge.Redirects147::setBlockWithNotify);
        calls.put("1.2.5", (w, x, y, z, id) -> org.kylebeep.legacyconnector.v1_6_4.bridge.Redirects147.setBlockAndMetadataWithUpdate(w, x, y, z, id, 0, true));
        int id = legacyconnector.v1_6_4.net.minecraft.util.Ids.blockId(Blocks.mob_spawner);
        assertEquals(52, id);
        for (var call : calls.entrySet()) {
            var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
            level.writes = true;
            level.madeTiles = new HashMap<>();
            call.getValue().at(World.mcc$wrap(level), AT.getX(), AT.getY(), AT.getZ(), id);
            assertEquals("minecraft:pig", mob(level, AT), call.getKey());
        }
    }

    @Test
    void theMobTheModSetsNextIsTheOne() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        level.writes = true;
        level.madeTiles = new HashMap<>();
        var world = World.mcc$wrap(level);
        world.setBlock(AT.getX(), AT.getY(), AT.getZ(), Blocks.mob_spawner, 0, 2);
        var spawner = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner((SpawnerBlockEntity) level.getBlockEntity(AT));
        assertEquals("Pig", spawner.func_145881_a().getEntityNameToSpawn());
        spawner.func_145881_a().setEntityName("Zombie");
        assertEquals("minecraft:zombie", mob(level, AT));
        world.setBlock(AT.getX(), AT.getY(), AT.getZ(), Blocks.mob_spawner, 0, 2);
        assertEquals("minecraft:zombie", mob(level, AT), "written over itself it stays");
    }

    private static void holdsNobody(SpawnerBlockEntity block, String how) {
        var saved = block.getSpawner().save(new net.minecraft.nbt.CompoundTag());
        assertEquals("", saved.getCompound("SpawnData").getCompound("entity").getString("id"), how);
        assertFalse(saved.toString().contains("minecraft:"), how + ": nor does the list it draws the next one from: " + saved);
    }

    /** MobSpawnerBaseLogic looked the name up at every spawn and made nothing when there was no such mob. */
    @Test
    void aMobNobodyKnowsIsNoPig() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        level.writes = true;
        level.madeTiles = new HashMap<>();
        World.mcc$wrap(level).setBlock(AT.getX(), AT.getY(), AT.getZ(), Blocks.mob_spawner, 0, 2);
        var block = (SpawnerBlockEntity) level.getBlockEntity(AT);
        var tile = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner(block);
        var logic = tile.func_145881_a();
        assertEquals("minecraft:pig", mob(level, AT));
        logic.setEntityName("NoSuchMob");
        holdsNobody(block, "setEntityName");
        logic.setEntityName("Zombie");
        assertEquals("minecraft:zombie", mob(level, AT));
        logic.setEntityName(null);
        holdsNobody(block, "no name");
        logic.setEntityName("Zombie");
        tile.setMobID("NoSuchMob");
        holdsNobody(block, "1.4.7's setMobID");
        logic.setEntityName("Zombie");
        logic.setRandomEntity(logic.new WeightedRandomMinecart(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(), "NoSuchMob"));
        holdsNobody(block, "setRandomEntity");
        logic.setRandomEntity(logic.new WeightedRandomMinecart(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(), "Zombie"));
        logic.setEntityName("NoSuchMob");
        assertEquals("minecraft:zombie", mob(level, AT), "the entry goes before the name");
        for (String name : new String[] {"NoSuchMob", ""}) {
            logic.setRandomEntity(null);
            logic.setEntityName("Zombie");
            var saved = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
            if (!name.isEmpty()) saved.setString("EntityId", name);
            saved.setShort("Delay", (short) 20);
            logic.readFromNBT(saved);
            holdsNobody(block, "readFromNBT '" + name + "'");
        }
    }

    @Test
    void norIsTheOneOfATileOfTheModsOwn() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of()).withServer().withWorldData();
        level.writes = true;
        level.madeTiles = new HashMap<>();
        World.mcc$wrap(level).setBlock(AT.getX(), AT.getY(), AT.getZ(), Blocks.mob_spawner, 0, 2);
        var block = (SpawnerBlockEntity) level.getBlockEntity(AT);
        var own = new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityMobSpawner();
        own.func_145881_a().setEntityName("NoSuchMob");
        assertTrue(TileEntityBridge.fill(block, own, level.registryAccess()));
        holdsNobody(block, "setTileEntity");
    }

    static class Bushy extends Block {
        Bushy() {
            super(Material.wood);
        }

        @Override
        public boolean isFoliage(IBlockAccess world, int x, int y, int z) {
            return true;
        }
    }

    private static int ground(Block top) throws ReflectiveOperationException {
        var region = GenRegionForTests.readable();
        region.setBlock(new BlockPos(3, 60, 5), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 2);
        var state = hosted(top).mcc$modern.defaultBlockState();
        state.initCache(); // as the game does when all blocks are there
        region.setBlock(new BlockPos(3, 61, 5), state, 2);
        return World.mcc$wrap(region).getTopSolidOrLiquidBlock(3, 5);
    }

    @Test
    void leavesAndFoliageAreNoGround() throws ReflectiveOperationException {
        assertEquals(62, ground(new Rock(Material.wood)));
        assertEquals(61, ground(new Rock(Material.leaves)));
        assertEquals(61, ground(new Bushy()));
    }
}
