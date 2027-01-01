package legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** A template names a block no mod has (an absent mod's, an exporter's UNKNOWN_NAME): 1.12.2 placed air there, and every other block as it was. */
class TemplateUnknownNames1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static ListTag ints(int... values) {
        var list = new ListTag();
        for (int v : values) list.add(IntTag.valueOf(v));
        return list;
    }

    @Test
    void anUnknownNameIsAirAndTheOthersKeepTheirStates() throws ReflectiveOperationException {
        var palette = new ListTag();
        for (var name : List.of("UNKNOWN_NAME", "gonemod:Machine", "minecraft:oak_stairs", "Minecraft:Stone", "minecraft:planks", "wool")) {
            var entry = new CompoundTag();
            entry.putString("Name", name);
            if (name.endsWith("stairs")) {
                var properties = new CompoundTag();
                properties.putString("facing", "west");
                properties.putString("half", "top");
                properties.putString("shape", "straight");
                entry.put("Properties", properties);
            }
            palette.add(entry);
        }
        var blocks = new ListTag();
        for (int i = 0; i < palette.size(); i++) {
            var block = new CompoundTag();
            block.put("pos", ints(i, 0, 0));
            block.putInt("state", i);
            blocks.add(block);
        }
        var file = new CompoundTag();
        file.put("size", ints(palette.size(), 1, 1));
        file.put("palette", palette);
        file.put("blocks", blocks);

        var before = new HashMap<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (int i = 0; i < palette.size(); i++) before.put(new net.minecraft.core.BlockPos(i, 64, 0), Blocks.DIRT.defaultBlockState());
        var level = BlocksLevel.of(Map.copyOf(before)).withWorldData().withServer().writable();
        var nobody = java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[] {net.minecraft.world.level.redstone.NeighborUpdater.class}, (p, m, a) -> null);
        org.kylebeep.legacyconnector.Allocated.set(level, net.minecraft.world.level.Level.class, "neighborUpdater", nobody);
        var template = new Template();
        template.read(new NBTTagCompound(file));
        template.addBlocksToWorld(org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level), new BlockPos(0, 64, 0), new PlacementSettings());

        assertSame(Blocks.AIR, level.getBlockState(new net.minecraft.core.BlockPos(0, 64, 0)).getBlock());
        assertSame(Blocks.AIR, level.getBlockState(new net.minecraft.core.BlockPos(1, 64, 0)).getBlock());
        var stairs = level.getBlockState(new net.minecraft.core.BlockPos(2, 64, 0));
        assertSame(Blocks.OAK_STAIRS, stairs.getBlock());
        assertEquals(net.minecraft.core.Direction.WEST, stairs.getValue(StairBlock.FACING));
        assertEquals(net.minecraft.world.level.block.state.properties.Half.TOP, stairs.getValue(StairBlock.HALF));
        assertSame(Blocks.STONE, level.getBlockState(new net.minecraft.core.BlockPos(3, 64, 0)).getBlock());
        // a block of several kinds named without one: its default state
        assertSame(Blocks.OAK_PLANKS, level.getBlockState(new net.minecraft.core.BlockPos(4, 64, 0)).getBlock());
        assertSame(Blocks.WHITE_WOOL, level.getBlockState(new net.minecraft.core.BlockPos(5, 64, 0)).getBlock());
    }
}
