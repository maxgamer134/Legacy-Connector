package org.kylebeep.legacyconnector.v1_7_10.adapter;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntityType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_7_10.bridge.TileEntityBridge;

/**
 * What a tile entity is saved as and read as: the game's two tables say it, also where a mod wrote into them by reflection (one that makes the classes of its
 * tiles while the game runs has all of them saved under one id, which a class of its own reads). Data nobody can read stay in the save.
 */
class SavedNames1710Test {
    /** Keeps the data until the mod puts the real tile in its place. */
    public static class Holder extends TileEntity {
        NBTTagCompound data;

        @Override public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            data = tag;
        }
    }

    /** Made while the game runs. */
    public static class Made extends TileEntity {
        @Override public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setString("parts", "cover");
        }
    }

    public static class Store extends TileEntity {
        int stored;

        @Override public void readFromNBT(NBTTagCompound tag) {
            super.readFromNBT(tag);
            stored = tag.getInteger("stored");
        }

        @Override public void writeToNBT(NBTTagCompound tag) {
            super.writeToNBT(tag);
            tag.setInteger("stored", stored);
        }
    }

    public static class OldStore extends Store {}

    private Map<String, Class<?>> byName;
    private Map<Class<?>, String> byClass;
    private java.lang.reflect.Field type;
    private Object before;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        if (net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE instanceof net.minecraft.core.MappedRegistry<?> r) r.unfreeze();
    }

    @BeforeEach
    @SuppressWarnings("unchecked")
    void asAModGetsThem() throws Exception {
        byName = (Map<String, Class<?>>) table("nameToClassMap");
        byClass = (Map<Class<?>, String>) table("classToNameMap");
        type = TileEntityBridge.class.getDeclaredField("type");
        type.setAccessible(true);
        before = type.get(null);
        type.set(null, BlockEntityType.Builder.of(LegacyBlockEntity::new, Blocks.STONE, Blocks.COMMAND_BLOCK).build(null));
    }

    @AfterEach
    void putBack() throws Exception {
        type.set(null, before);
        for (String id : new String[] {"names_test_many", "savedMultipart", "names_test_store", "names_test_gone", "names_test_older", "names_test_lent"}) byName.remove(id);
        for (Class<?> cls : new Class<?>[] {Holder.class, Made.class, Store.class, OldStore.class}) byClass.remove(cls);
    }

    private static Object table(String name) throws Exception {
        var field = TileEntity.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(null);
    }

    private static LegacyBlockEntity host(Block block) {
        return new LegacyBlockEntity(BlockPos.ZERO, block.defaultBlockState());
    }

    private static LegacyBlockEntity read(Block block, CompoundTag tag) {
        var host = host(block);
        host.loadWithComponents(tag, RegistryAccess.EMPTY);
        return host;
    }

    private static CompoundTag data(String id) {
        var data = new CompoundTag();
        data.putString("id", id);
        for (String at : new String[] {"x", "y", "z"}) data.putInt(at, 0);
        data.putInt("stored", 41);
        return data;
    }

    private static CompoundTag hosted(CompoundTag data) {
        var tag = new CompoundTag();
        tag.put("legacy", data);
        return tag;
    }

    private static CompoundTag saved(LegacyBlockEntity host) {
        return host.saveWithoutMetadata(RegistryAccess.EMPTY).copy();
    }

    @Test
    void classesMadeWhileTheGameRunsAreSavedUnderTheIdTheModGaveThem() {
        byName.put("names_test_many", Holder.class);
        byClass.put(Made.class, "names_test_many");
        var host = host(Blocks.STONE);
        host.replaceLegacy(new Made());
        CompoundTag tag = saved(host);
        assertEquals("names_test_many", tag.getCompound("legacy").getString("id"));
        assertEquals("cover", tag.getCompound("legacy").getString("parts"));
        var again = read(Blocks.STONE, tag);
        assertInstanceOf(Holder.class, again.legacy());
        assertEquals("cover", ((Holder) again.legacy()).data.getString("parts"));
        assertEquals(tag.getCompound("legacy"), saved(again).getCompound("legacy"), "saved before the mod came to it: the data stay as they are");
    }

    /** The table can be filled after the first tile of a class was saved: that one went to the disk under the name of its class. */
    @Test
    void dataUnderTheNameOfTheClassAreReadAsWhatTheClassIsNow() {
        var host = host(Blocks.STONE);
        host.replaceLegacy(new Made());
        CompoundTag tag = saved(host);
        assertEquals("mcc:" + Made.class.getName(), tag.getCompound("legacy").getString("id"));
        assertFalse(byClass.containsKey(Made.class), "the game's table has what was registered");
        byName.put("names_test_many", Holder.class);
        byClass.put(Made.class, "names_test_many");
        var again = read(Blocks.STONE, tag);
        assertInstanceOf(Holder.class, again.legacy());
        assertEquals("names_test_many", ((Holder) again.legacy()).data.getString("id"), "the mod asks for its own id");
        assertEquals("cover", ((Holder) again.legacy()).data.getString("parts"));
    }

    /** Worlds of earlier builds have ForgeMultipart's tiles under the name their class had in that one run. */
    @Test
    void theNamesOfAnEarlierRunAreReadAgain() {
        byName.put("savedMultipart", Holder.class);
        for (String made : new String[] {"mcc:TileMultipart_cmp$$13", "mcc:TileMultipartClient_cmp$$2"}) {
            var host = read(Blocks.STONE, hosted(data(made)));
            assertInstanceOf(Holder.class, host.legacy(), made);
            assertEquals("savedMultipart", ((Holder) host.legacy()).data.getString("id"));
            assertEquals(41, saved(host).getCompound("legacy").getInt("stored"));
        }
        assertNull(TileEntityBridge.create("mcc:TileMultipart_cmp$$13"), "a client whose game made no such class waits for the mod's packet; the reader is for saved data only");
        assertInstanceOf(Store.class, TileEntityBridge.create("mcc:" + Store.class.getName()), "a class that is there can be made by its name");
        byName.remove("savedMultipart");
        CompoundTag tag = hosted(data("mcc:TileMultipart_cmp$$13"));
        var host = read(Blocks.STONE, tag);
        assertNull(host.legacy());
        assertEquals(tag.get("legacy"), saved(host).get("legacy"), "the mod is not there: the data wait for it");
    }

    /** What libraries do for a tile they renamed. */
    @Test
    void anOlderNameAModPutsIntoTheTable() {
        TileEntity.addMapping(Store.class, "names_test_store");
        assertSame(Store.class, byName.get("names_test_store"));
        assertEquals("names_test_store", byClass.get(Store.class));
        assertFalse(byName.containsKey("names_test_older"));
        byName.put("names_test_older", Store.class);
        var host = read(Blocks.STONE, hosted(data("names_test_older")));
        assertEquals(41, assertInstanceOf(Store.class, host.legacy()).stored);
        assertEquals("names_test_store", saved(host).getCompound("legacy").getString("id"));
        assertInstanceOf(HashMap.class, byName);
        assertInstanceOf(HashMap.class, byClass);
    }

    @Test
    void dataOfAnUnknownIdStay() {
        CompoundTag tag = hosted(data("names_test_gone"));
        var host = read(Blocks.STONE, tag);
        assertNull(host.legacy());
        CompoundTag once = saved(host);
        assertEquals(tag.get("legacy"), once.get("legacy"));
        host = read(Blocks.STONE, once);
        assertNull(host.legacy());
        TileEntity.addMapping(Store.class, "names_test_gone"); // the mod is back
        host = read(Blocks.STONE, saved(host));
        assertEquals(41, assertInstanceOf(Store.class, host.legacy()).stored);
    }

    /** The block makes itself a new tile meanwhile. What is put into that one counts, and the old data do not come over it. */
    @Test
    void besideANewTileOfTheBlock() throws Exception {
        World world = World.mcc$wrap(BlocksLevel.of(Map.of()).withServer().withWorldData());
        var host = read(Blocks.COMMAND_BLOCK, hosted(data("names_test_gone")));
        TileEntity made = host.legacy(world);
        assertNotNull(made, "the block makes one");
        CompoundTag fresh = saved(host);
        assertNotEquals("names_test_gone", fresh.getCompound("legacy").getString("id"));

        CompoundTag used = fresh.copy();
        used.getCompound("legacy").putString("Command", "mine");
        TileEntity.addMapping(Store.class, "names_test_gone");
        host = read(Blocks.COMMAND_BLOCK, fresh);
        assertEquals(41, assertInstanceOf(Store.class, host.legacy()).stored);
        assertFalse(saved(host).contains("mcc$unknown"));

        host = read(Blocks.COMMAND_BLOCK, used);
        assertSame(made.getClass(), host.legacy().getClass());
        CompoundTag both = saved(host);
        assertEquals("mine", both.getCompound("legacy").getString("Command"));
        assertEquals(41, both.getCompound("mcc$unknown").getInt("stored"), "and nothing is thrown away");
    }

    /** The mod is away for a while: the game's own tile entity has what it held, which goes back to the mod only as long as nobody has taken anything of it. */
    @Test
    void whatTheGamesTileTookOver() throws Exception {
        CompoundTag old = data("names_test_lent");
        old.putString("Command", "lent");
        var host = read(Blocks.COMMAND_BLOCK, hosted(old));
        host.legacy(World.mcc$wrap(BlocksLevel.of(Map.of()).withServer().withWorldData()));
        CompoundTag away = saved(host);
        assertEquals("lent", away.getCompound("legacy").getString("Command"));
        assertEquals("lent", saved(read(Blocks.COMMAND_BLOCK, away)).getCompound("legacy").getString("Command"), "nor does a second start change it");

        CompoundTag taken = away.copy();
        taken.getCompound("legacy").putString("Command", "");
        CompoundTag run = away.copy();
        run.getCompound("legacy").putInt("SuccessCount", 7); // it ran meanwhile, which takes nothing out of it
        host = read(Blocks.COMMAND_BLOCK, away);
        host.legacy();
        host.replaceLegacy(new legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityCommandBlock());
        assertFalse(saved(host).contains("mcc$unknown"), "another tile entity stands there now");

        TileEntity.addMapping(Store.class, "names_test_lent");
        assertEquals(41, assertInstanceOf(Store.class, read(Blocks.COMMAND_BLOCK, away).legacy()).stored);
        assertEquals(41, assertInstanceOf(Store.class, read(Blocks.COMMAND_BLOCK, run).legacy()).stored);

        host = read(Blocks.COMMAND_BLOCK, taken);
        assertEquals(41, assertInstanceOf(Store.class, host.legacy()).stored, "what the game's tile could not show");
        assertFalse(saved(host).contains("mcc$unknown"));

        CompoundTag named = away.copy();
        named.getCompound("legacy").putString("CustomName", "mine"); // the mod's data have none: nothing says that it would keep it
        host = read(Blocks.COMMAND_BLOCK, named);
        assertInstanceOf(legacyconnector.v1_7_10.net.minecraft.tileentity.TileEntityCommandBlock.class, host.legacy());
        assertEquals("mine", saved(host).getCompound("legacy").getString("CustomName"));
        assertEquals(41, saved(host).getCompound("mcc$unknown").getInt("stored"), "and nothing is thrown away");
    }
}
