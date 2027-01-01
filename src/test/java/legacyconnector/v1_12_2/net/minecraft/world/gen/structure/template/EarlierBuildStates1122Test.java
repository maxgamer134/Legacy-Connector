package legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTUtil;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What mods saved while the game's blocks had our metadata property (up to 0.6.3) keeps its variant and its direction: painted blocks, facades, templates. */
class EarlierBuildStates1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static CompoundTag saved(String block, String property, String value) {
        var properties = new CompoundTag();
        properties.putString(property, value);
        var tag = new CompoundTag();
        tag.putString("Name", block);
        tag.put("Properties", properties);
        return tag;
    }

    private static String read(String block, String property, String value) {
        return NBTUtil.readBlockState(new NBTTagCompound(saved(block, property, value))).toString();
    }

    @Test
    void theMetadataIsReadOnAsItsState() {
        assertEquals("minecraft:hay_block[axis=x]", read("minecraft:hay_block", "meta", "4"));
        assertEquals("minecraft:carpet[color=red]", read("minecraft:carpet", "meta", "14"));
        assertEquals("minecraft:black_glazed_terracotta[facing=west]", read("minecraft:black_glazed_terracotta", "meta", "1"));
        assertEquals("minecraft:glass", read("minecraft:glass", "meta", "0"));
    }

    @Test
    void otherTagsAreReadAsTheyWere() {
        assertEquals("minecraft:hay_block[axis=z]", read("minecraft:hay_block", "axis", "z"));
        assertEquals("minecraft:hay_block[axis=y]", read("minecraft:hay_block", "meta", "many"));
        assertEquals("minecraft:hay_block[axis=y]", read("minecraft:hay_block", "meta", "16"));
        for (int meta : new int[] {0, 4, 8}) {
            IBlockState state = Block.getBlockFromName("minecraft:hay_block").getStateFromMeta(meta);
            assertEquals(state, NBTUtil.readBlockState(NBTUtil.writeBlockState(new NBTTagCompound(), state)));
        }
    }

    private static ListTag ints(int... values) {
        var list = new ListTag();
        for (int v : values) list.add(IntTag.valueOf(v));
        return list;
    }

    @Test
    void aTemplatePlacesThem() throws ReflectiveOperationException {
        var palette = new ListTag();
        palette.add(saved("minecraft:hay_block", "meta", "4"));
        palette.add(saved("minecraft:hay_block", "axis", "z"));
        var blocks = new ListTag();
        for (int i = 0; i < 2; i++) {
            var block = new CompoundTag();
            block.put("pos", ints(i, 0, 0));
            block.putInt("state", i);
            blocks.add(block);
        }
        var file = new CompoundTag();
        file.put("size", ints(2, 1, 1));
        file.put("palette", palette);
        file.put("blocks", blocks);
        var template = new Template();
        template.read(new NBTTagCompound(file));
        var axis = net.minecraft.world.level.block.RotatedPillarBlock.AXIS;
        var field = Template.class.getDeclaredField("blocks");
        field.setAccessible(true);
        List<Template.BlockInfo> read = ((List<?>) field.get(template)).stream().map(Template.BlockInfo.class::cast).toList();
        assertEquals("minecraft:hay_block[axis=x]", read.get(0).blockState.toString());
        assertSame(net.minecraft.core.Direction.Axis.X, read.get(0).mcc$modern.getValue(axis));
        assertSame(net.minecraft.core.Direction.Axis.Z, read.get(1).mcc$modern.getValue(axis));
    }
}
