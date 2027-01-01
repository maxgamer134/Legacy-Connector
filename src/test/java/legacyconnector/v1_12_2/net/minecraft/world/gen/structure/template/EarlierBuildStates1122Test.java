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

    /** As Chisels & Bits, Blood Magic and Dimensional Doors read a saved state: the container's property of that name, the value by its text, the state with it. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState byName(String id, String name, String value) {
        Block block = Block.getBlockFromName(id);
        legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty property = block.getBlockState().getProperty(name);
        return property == null ? null : block.getDefaultState().withProperty(property, (Comparable) property.parseValue(value).get());
    }

    @Test
    void aContainerKnowsTheOldNameAndNobodySeesIt() {
        assertEquals("minecraft:hay_block[axis=x]", byName("minecraft:hay_block", "meta", "4").toString());
        assertEquals("minecraft:hay_block[axis=x]", byName("minecraft:hay_block", "axis", "x").toString());
        assertEquals("minecraft:gold_block", byName("minecraft:gold_block", "meta", "0").toString());
        assertEquals(null, byName("minecraft:hay_block", "facing", "4"));
        for (Block block : List.of(Block.getBlockFromName("minecraft:hay_block"), Block.getBlockFromName("minecraft:gold_block"))) {
            var container = block.getBlockState();
            var property = container.getProperty("meta");
            assertEquals(16, property.getAllowedValues().size());
            assertEquals(false, container.getProperties().contains(property));
            for (var state : container.getValidStates()) {
                assertEquals(false, state.getPropertyKeys().contains(property));
                assertEquals(false, state.toString().contains("meta"));
            }
        }
        var own = new Block(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
        own.setRegistryName("amod", "ablock");
        assertEquals(null, own.getBlockState().getProperty("meta"), "a mod's block never had it");
    }

    /** As Immersive Engineering, Astral Sorcery, Modular Machinery and RTSBuilding read one: the block's own properties, each looked up in the tag. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static IBlockState byItsProperties(String id, java.util.Map<String, String> tag, java.util.function.Function<IBlockState, java.util.Collection<?>> list) {
        IBlockState state = Block.getBlockFromName(id).getDefaultState();
        for (Object key : list.apply(state)) {
            var property = (legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty) key;
            String value = tag.get(property.getName());
            if (value == null) continue;
            var parsed = property.parseValue(value);
            if (parsed.isPresent()) state = state.withProperty(property, (Comparable) parsed.get());
        }
        return state;
    }

    private static String walked(String id, java.util.Map<String, String> tag) {
        return byItsProperties(id, tag, org.kylebeep.legacyconnector.v1_12_2.bridge.EarlierMeta1122::keys).toString();
    }

    @Test
    void aModThatGoesThroughTheBlocksProperties() {
        assertEquals("minecraft:hay_block[axis=x]", walked("minecraft:hay_block", java.util.Map.of("meta", "4")));
        assertEquals("minecraft:carpet[color=red]", walked("minecraft:carpet", java.util.Map.of("meta", "14")));
        assertEquals("minecraft:gold_block", walked("minecraft:gold_block", java.util.Map.of("meta", "0")));
        assertEquals("minecraft:hay_block[axis=z]", walked("minecraft:hay_block", java.util.Map.of("axis", "z")));
        assertEquals("minecraft:hay_block[axis=z]", walked("minecraft:hay_block", java.util.Map.of("meta", "4", "axis", "z")), "what the tag says in today's words wins");
        assertEquals("minecraft:hay_block[axis=y]", walked("minecraft:hay_block", java.util.Map.of("meta", "many")));
        assertEquals("minecraft:hay_block[axis=y]", walked("minecraft:hay_block", java.util.Map.of()));
        // every state a mod saves today reads back as itself, for every block of the game
        for (Block block : blocks()) {
            for (IBlockState state : block.getBlockState().getValidStates()) {
                var tag = new java.util.HashMap<String, String>();
                for (var e : state.getProperties().entrySet()) tag.put(e.getKey().getName(), name(e.getKey(), e.getValue()));
                String id = block.getRegistryName().toString();
                assertEquals(byItsProperties(id, tag, IBlockState::getPropertyKeys), byItsProperties(id, tag, org.kylebeep.legacyconnector.v1_12_2.bridge.EarlierMeta1122::keys), id + tag);
            }
        }
        var own = new Block(legacyconnector.v1_12_2.net.minecraft.block.material.Material.ROCK);
        own.setRegistryName("amod", "another");
        var state = own.getDefaultState();
        assertSame(state.getPropertyKeys(), org.kylebeep.legacyconnector.v1_12_2.bridge.EarlierMeta1122.keys(state), "a mod's block never had it");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String name(legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty property, Comparable value) {
        return property.getName(value);
    }

    private static List<Block> blocks() {
        var out = new java.util.ArrayList<Block>();
        for (var field : legacyconnector.v1_12_2.net.minecraft.init.Blocks.class.getFields()) {
            try {
                if (field.get(null) instanceof Block block && block.getRegistryName() != null) out.add(block);
            } catch (IllegalAccessException e) {
                throw new AssertionError(e);
            }
        }
        assertEquals(true, out.size() > 200);
        return out;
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
