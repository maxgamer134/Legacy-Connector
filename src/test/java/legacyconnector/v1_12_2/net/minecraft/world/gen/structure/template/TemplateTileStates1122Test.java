package legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A building a mod places itself: what 1.12.2 kept in a tile entity (skull, bed, banner, pot, note) and what the second pass did to its neighbours. */
class TemplateTileStates1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.entities();
    }

    private final ListTag palette = new ListTag(), blocks = new ListTag();

    private static ListTag ints(int... values) {
        var list = new ListTag();
        for (int v : values) list.add(IntTag.valueOf(v));
        return list;
    }

    private static CompoundTag tile(String id, Object... values) {
        var tag = new CompoundTag();
        tag.putString("id", id);
        for (int i = 0; i < values.length; i += 2) {
            if (values[i + 1] instanceof Integer n) tag.putInt((String) values[i], n);
            else tag.putString((String) values[i], (String) values[i + 1]);
        }
        return tag;
    }

    /** One more block, at x = its number * 3 so that none touches another, unless a place is given. */
    private void block(String name, CompoundTag tile, String... properties) {
        at(palette.size() * 3, name, tile, properties);
    }

    private void at(int x, String name, CompoundTag tile, String... properties) {
        var entry = new CompoundTag();
        entry.putString("Name", name);
        var all = new CompoundTag();
        for (int i = 0; i < properties.length; i += 2) all.putString(properties[i], properties[i + 1]);
        if (properties.length > 0) entry.put("Properties", all);
        var block = new CompoundTag();
        block.put("pos", ints(x, 0, 0));
        block.putInt("state", palette.size());
        if (tile != null) block.put("nbt", tile);
        palette.add(entry);
        blocks.add(block);
    }

    private BlocksLevel placed(Map<net.minecraft.core.BlockPos, BlockState> before, PlacementSettings settings) throws ReflectiveOperationException {
        var file = new CompoundTag();
        file.put("size", ints(100, 1, 1));
        file.put("palette", palette);
        file.put("blocks", blocks);
        file.putInt("DataVersion", 1343);
        var level = BlocksLevel.of(before).withWorldData().writable().withServer().notingBreaks();
        var nobody = java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {net.minecraft.world.level.redstone.NeighborUpdater.class}, (p, m, a) -> null);
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.world.level.Level.class, "neighborUpdater", nobody);
        var template = new Template();
        template.read(new NBTTagCompound(file));
        template.addBlocksToWorld(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level), new BlockPos(0, 64, 0), settings);
        return level;
    }

    private static BlockState get(BlocksLevel level, int x) {
        return level.getBlockState(new net.minecraft.core.BlockPos(x, 64, 0));
    }

    private static void is(Block block, BlocksLevel level, int x) {
        assertSame(block, get(level, x).getBlock());
    }

    @Test
    void theTileEntitySaysWhichBlockItIs() throws ReflectiveOperationException {
        block("minecraft:skull", tile("minecraft:skull", "SkullType", 4, "Rot", 5), "facing", "up", "nodrop", "false");
        block("minecraft:skull", tile("minecraft:skull", "SkullType", 1, "Rot", 0), "facing", "west", "nodrop", "false");
        block("minecraft:skull", null, "facing", "up", "nodrop", "false");
        block("minecraft:flower_pot", tile("minecraft:flower_pot", "Item", "minecraft:tallgrass", "Data", 2), "contents", "empty", "legacy_data", "0");
        block("minecraft:flower_pot", tile("minecraft:flower_pot", "Item", "minecraft:air", "Data", 0), "contents", "empty", "legacy_data", "0");
        block("minecraft:noteblock", tile("minecraft:noteblock", "note", 7));
        block("minecraft:standing_banner", tile("minecraft:banner", "Base", 4), "rotation", "3");
        var level = placed(new HashMap<>(), new PlacementSettings());
        is(Blocks.CREEPER_HEAD, level, 0);
        assertEquals(5, get(level, 0).getValue(BlockStateProperties.ROTATION_16));
        is(Blocks.WITHER_SKELETON_WALL_SKULL, level, 3);
        assertEquals(Direction.WEST, get(level, 3).getValue(BlockStateProperties.HORIZONTAL_FACING));
        is(Blocks.SKELETON_SKULL, level, 6);
        is(Blocks.POTTED_FERN, level, 9);
        is(Blocks.FLOWER_POT, level, 12);
        is(Blocks.NOTE_BLOCK, level, 15);
        assertEquals(7, get(level, 15).getValue(BlockStateProperties.NOTE));
        is(Blocks.BLUE_BANNER, level, 18);
    }

    @Test
    void aBedHasTheColourOfItsTileEntity() throws ReflectiveOperationException {
        for (int part = 0; part < 2; part++) {
            at(part, "minecraft:bed", tile("minecraft:bed", "color", 3), "facing", "east", "occupied", "false", "part", part == 0 ? "foot" : "head");
            // 1.12.2's bed is red until its data names a colour
            at(10 + part, "minecraft:bed", tile("minecraft:bed"), "facing", "east", "occupied", "false", "part", part == 0 ? "foot" : "head");
        }
        var level = placed(new HashMap<>(), new PlacementSettings());
        is(Blocks.LIGHT_BLUE_BED, level, 0);
        is(Blocks.LIGHT_BLUE_BED, level, 1);
        is(Blocks.RED_BED, level, 10);
        is(Blocks.RED_BED, level, 11);
    }

    @Test
    void aSkullTurnsWithTheBuilding() throws ReflectiveOperationException {
        block("minecraft:skull", tile("minecraft:skull", "SkullType", 2, "Rot", 1), "facing", "up", "nodrop", "false");
        var level = placed(new HashMap<>(), new PlacementSettings().setRotation(legacyconnector.v1_12_2.net.minecraft.util.Rotation.CLOCKWISE_90));
        is(Blocks.ZOMBIE_HEAD, level, 0);
        assertEquals(5, get(level, 0).getValue(BlockStateProperties.ROTATION_16));
    }

    /** 1.12.2's panes had no saved connections; its second pass told every neighbour, inside the building and beside it. */
    @Test
    void theNeighboursAreTold() throws ReflectiveOperationException {
        at(0, "minecraft:glass_pane", null, "east", "false", "north", "false", "south", "false", "west", "false");
        at(1, "minecraft:glass_pane", null, "east", "false", "north", "false", "south", "false", "west", "false");
        var before = new HashMap<net.minecraft.core.BlockPos, BlockState>();
        before.put(new net.minecraft.core.BlockPos(2, 64, 0), Blocks.GLASS_PANE.defaultBlockState());
        var level = placed(before, new PlacementSettings());
        assertTrue(get(level, 0).getValue(BlockStateProperties.EAST));
        assertFalse(get(level, 0).getValue(BlockStateProperties.WEST));
        assertTrue(get(level, 1).getValue(BlockStateProperties.WEST));
        assertTrue(get(level, 1).getValue(BlockStateProperties.EAST));
        assertTrue(get(level, 2).getValue(BlockStateProperties.WEST), "the pane that stood there");
    }

    /** A lone half of a door breaks when its neighbour tells it: the air of the building beside it does. */
    @Test
    void halfADoorDoesNotStand() throws ReflectiveOperationException {
        at(0, "minecraft:wooden_door", null, "facing", "north", "half", "lower", "hinge", "left", "open", "false", "powered", "false");
        at(1, "minecraft:air", null);
        var before = new HashMap<net.minecraft.core.BlockPos, BlockState>();
        before.put(new net.minecraft.core.BlockPos(0, 63, 0), Blocks.STONE.defaultBlockState());
        var level = placed(before, new PlacementSettings());
        is(Blocks.AIR, level, 0);
        assertEquals(Map.of(new net.minecraft.core.BlockPos(0, 64, 0), true), level.broken, "1.12.2's door dropped itself");
    }

    @Test
    void theOwnerOfAPlayersHeadIsKept() {
        var id = java.util.UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");
        var owner = new CompoundTag();
        owner.putString("Name", "Somebody");
        owner.putString("Id", id.toString());
        var data = tile("minecraft:skull", "SkullType", 3, "Rot", 2);
        data.put("Owner", owner);
        var skull = new legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntitySkull();
        skull.readFromNBT(new NBTTagCompound(data));
        assertNotNull(skull.getPlayerProfile());
        assertEquals("Somebody", skull.getPlayerProfile().getName());
        assertEquals(id, skull.getPlayerProfile().getId());
        var saved = skull.writeToNBT(new NBTTagCompound());
        assertEquals("Somebody", saved.getCompoundTag("Owner").getString("Name"));
    }
}
