package org.kylebeep.legacyconnector.compat.jdk;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagInt;
import legacyconnector.v1_12_2.net.minecraft.world.storage.MapStorage;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.SavedDataFiles;

/** What a 1.12.2 mod kept under the name of a class of the game in a world of an earlier build is found by the name the mod is told now. */
class SavedNameKeys1122Test {
    private static final String NAME = "net.minecraft.entity.Entity", OLD = "legacyconnector.v1_12_2." + NAME, SYNTH = "legacyconnector_synth.v1_12_2." + NAME;
    private final java.util.function.Supplier<String> before = LegacyClassNames.caller;

    @BeforeAll
    static void game() {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @BeforeEach
    void aModAsks() {
        LegacyClassNames.caller = () -> "1.12.2";
    }

    @AfterEach
    void asItWas() {
        LegacyClassNames.caller = before;
    }

    private static CompoundTag number(String key, int value) {
        CompoundTag tag = new CompoundTag();
        tag.putInt(key, value);
        tag.putInt("other", 1);
        return tag;
    }

    @Test
    void everyKindOfValueIsFound() {
        for (String old : new String[] {OLD, SYNTH}) {
            NBTTagCompound tag = new NBTTagCompound(number(old, 7));
            assertTrue(tag.hasKey(NAME) && tag.hasKey(NAME, 3) && tag.hasKey(NAME, 99), old);
            assertFalse(tag.hasKey(NAME, 8));
            assertEquals(7, tag.getInteger(NAME));
            assertEquals(7, tag.getByte(NAME));
            assertEquals(7, tag.getShort(NAME));
            assertEquals(7L, tag.getLong(NAME));
            assertEquals(7f, tag.getFloat(NAME));
            assertEquals(7.0, tag.getDouble(NAME));
            assertEquals(7, ((NBTTagInt) tag.getTag(NAME)).getInt());
            assertEquals(3, tag.getTagId(NAME));
        }
        CompoundTag more = new CompoundTag();
        more.putString(OLD, "text");
        more.putByteArray(OLD + "#field", new byte[] {1, 2});
        more.putIntArray("[L" + OLD + ";", new int[] {3});
        more.putBoolean("seen:" + OLD, true);
        more.put(OLD + "$Part", new CompoundTag());
        NBTTagCompound tag = new NBTTagCompound(more);
        assertEquals("text", tag.getString(NAME));
        assertArrayEquals(new byte[] {1, 2}, tag.getByteArray(NAME + "#field"));
        assertArrayEquals(new int[] {3}, tag.getIntArray("[L" + NAME + ";"));
        assertTrue(tag.getBoolean("seen:" + NAME));
        NBTTagCompound part = tag.getCompoundTag(NAME + "$Part");
        part.setInteger("n", 4);
        assertSame(part, tag.getCompoundTag(NAME + "$Part"));
        assertEquals(4, more.getCompound(OLD + "$Part").getInt("n"), "the entry itself, not a copy");
        assertFalse(tag.hasKey("net.minecraft.entity.Entity2"));
    }

    @Test
    void theKeysAreTheNamesTheModKnows() {
        NBTTagCompound tag = new NBTTagCompound(number(OLD, 7));
        assertEquals(Set.of(NAME, "other"), new HashSet<>(tag.getKeySet()));
        Map<?, ?> map = NBTTagCompound.mcc$get$tagMap(tag);
        assertEquals(Set.of(NAME, "other"), map.keySet());
        assertEquals(2, map.size());
        assertTrue(map.containsKey(NAME));
        assertEquals(new NBTTagInt(7), map.get(NAME));
        assertTrue(tag.getKeySet().remove(NAME), "a live view");
        assertEquals(Set.of("other"), tag.mcc$modern().getAllKeys());

        NBTTagCompound plain = new NBTTagCompound(number("plain", 7));
        assertTrue(plain.getKeySet().remove("plain"), "live as well");
        assertFalse(plain.hasKey("plain"));
    }

    @Test
    void aWriteTakesThePlaceOfTheOldEntry() {
        List<java.util.function.Consumer<NBTTagCompound>> writes = List.of(t -> t.setInteger(NAME, 8), t -> t.setByte(NAME, (byte) 8), t -> t.setShort(NAME, (short) 8),
                t -> t.setLong(NAME, 8), t -> t.setFloat(NAME, 8), t -> t.setDouble(NAME, 8), t -> t.setString(NAME, "8"), t -> t.setBoolean(NAME, true),
                t -> t.setByteArray(NAME, new byte[1]), t -> t.setIntArray(NAME, new int[1]), t -> t.setTag(NAME, new NBTTagInt(8)), t -> t.setTag(NAME, new NBTTagCompound()),
                t -> put(NBTTagCompound.mcc$get$tagMap(t)));
        for (int i = 0; i < writes.size(); i++) {
            NBTTagCompound tag = new NBTTagCompound(number(OLD, 7));
            writes.get(i).accept(tag);
            assertEquals(Set.of(NAME, "other"), tag.mcc$modern().getAllKeys(), "write " + i);
        }
        NBTTagCompound tag = new NBTTagCompound(number(OLD, 7));
        tag.removeTag(NAME);
        assertFalse(tag.hasKey(NAME));
        assertEquals(Set.of("other"), tag.mcc$modern().getAllKeys());

        CompoundTag nested = new CompoundTag();
        nested.put(OLD, number("n", 3));
        tag = new NBTTagCompound(nested);
        tag.setTag(NAME, tag.getCompoundTag(NAME)); // read and put back
        assertEquals(3, tag.getCompoundTag(NAME).getInteger("n"));
        assertEquals(Set.of(NAME), nested.getAllKeys());
    }

    @SuppressWarnings("unchecked")
    private static void put(Map<?, ?> map) {
        ((Map<String, Object>) map).put(NAME, new NBTTagInt(8));
    }

    @Test
    void theNewerEntryCountsWhereBothAreThere() throws Exception {
        CompoundTag both = number(OLD, 7);
        both.putInt(NAME, 9);
        NBTTagCompound tag = new NBTTagCompound(both);
        assertEquals(9, tag.getInteger(NAME));
        assertEquals(2, NBTTagCompound.mcc$get$tagMap(tag).size());
        assertEquals(List.of(1, 9), tag.getKeySet().stream().map(k -> tag.getInteger(k)).sorted().toList());
        tag.removeTag(NAME);
        assertFalse(tag.hasKey(NAME), "the old one does not come back");

        // played on a build that told the original names already: both are in the save, and the next write leaves one
        CompoundTag saved = again(both(7, 9));
        NBTTagCompound played = new NBTTagCompound(saved);
        assertEquals(9, played.getInteger(NAME));
        assertEquals(Set.of(NAME, "other"), new HashSet<>(played.getKeySet()));
        assertEquals(2, played.getKeySet().size());
        assertEquals(Set.of(OLD, NAME, "other"), saved.getAllKeys(), "reading changes nothing");
        played.setInteger(NAME, 10);
        CompoundTag reopened = again(saved);
        assertEquals(Set.of(NAME, "other"), reopened.getAllKeys());
        assertEquals(10, new NBTTagCompound(reopened).getInteger(NAME));
    }

    private static CompoundTag both(int old, int now) {
        CompoundTag tag = number(OLD, old);
        tag.putInt(NAME, now);
        return tag;
    }

    /** Written to a file's bytes and read again. */
    private static CompoundTag again(CompoundTag tag) throws java.io.IOException {
        var out = new java.io.ByteArrayOutputStream();
        net.minecraft.nbt.NbtIo.writeCompressed(tag, out);
        return net.minecraft.nbt.NbtIo.readCompressed(new java.io.ByteArrayInputStream(out.toByteArray()), net.minecraft.nbt.NbtAccounter.unlimitedHeap());
    }

    @Test
    void copiesAndComparisons() {
        CompoundTag outer = new CompoundTag(), now = new CompoundTag();
        outer.put("in", number(OLD, 7));
        now.put("in", number(NAME, 7));
        NBTTagCompound old = new NBTTagCompound(outer), made = new NBTTagCompound(now);
        assertEquals(7, ((NBTTagCompound) old.copy()).getCompoundTag("in").getInteger(NAME));
        assertEquals(old, made);
        assertEquals(made, old);
        assertEquals(old.hashCode(), made.hashCode());
        now.getCompound("in").putInt(NAME, 8);
        assertNotEquals(old, made);
    }

    @Test
    void merging() {
        NBTTagCompound into = new NBTTagCompound(number(OLD, 7));
        into.merge(new NBTTagCompound(number(NAME, 8)));
        assertEquals(Set.of(NAME, "other"), into.mcc$modern().getAllKeys());
        assertEquals(8, into.getInteger(NAME));
        NBTTagCompound fresh = new NBTTagCompound();
        fresh.merge(new NBTTagCompound(number(OLD, 7)));
        assertEquals(Set.of(NAME, "other"), fresh.mcc$modern().getAllKeys());
        assertEquals(2, new NBTTagCompound(number(OLD, 7)).getSize());
    }

    @Test
    void othersSeeWhatWasSaved() {
        NBTTagCompound tag = new NBTTagCompound(number(OLD, 7));
        LegacyClassNames.caller = () -> "1.6.4"; // told the relocated names, as before
        assertFalse(tag.hasKey(NAME));
        assertTrue(tag.hasKey(OLD));
        assertEquals(Set.of(OLD, "other"), tag.getKeySet());
        assertNotEquals(tag, new NBTTagCompound(number(NAME, 7)));
        tag.setInteger(NAME, 1);
        assertEquals(7, tag.getInteger(OLD));
        LegacyClassNames.caller = () -> ""; // the layer
        assertEquals(Set.of(OLD, NAME, "other"), tag.getKeySet());
    }

    @Test
    void anOrdinaryKeyAsksNobody() {
        LegacyClassNames.caller = () -> {
            throw new AssertionError("asked who calls");
        };
        NBTTagCompound tag = new NBTTagCompound(number("plain", 7));
        assertEquals(7, tag.getInteger("plain"));
        assertFalse(tag.hasKey("absent"));
        assertNull(tag.getTag("a longer key that is not there"));
        assertFalse(tag.hasKey(NAME), "nothing of an earlier build is there");
        tag.setInteger(NAME, 1);
        assertEquals(3, tag.getKeySet().size());
        assertNotEquals(tag, new NBTTagCompound());
    }

    @Test
    void aCounterGoesOn() {
        MapStorage.IdCounts counts = new MapStorage.IdCounts("idcounts");
        CompoundTag saved = new CompoundTag();
        saved.putShort(OLD, (short) 4);
        counts.readFromNBT(new NBTTagCompound(saved));
        MapStorage storage = new MapStorage((net.minecraft.world.level.storage.DimensionDataStorage) null);
        storage.setData("idcounts", counts);
        assertEquals(5, storage.getUniqueDataId(NAME));
        assertEquals(6, storage.getUniqueDataId(NAME));
        NBTTagCompound out = new NBTTagCompound();
        counts.writeToNBT(out);
        assertEquals(Set.of(NAME), out.mcc$modern().getAllKeys());
    }

    @Test
    void aFileNamedAfterAClassIsFound(@org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws Exception {
        var old = dir.resolve(SavedDataFiles.file(OLD) + ".dat");
        var now = dir.resolve(SavedDataFiles.file(NAME) + ".dat");
        Files.writeString(old, "what was saved");
        var storage = new net.minecraft.world.level.storage.DimensionDataStorage(dir.toFile(), null, net.minecraft.core.RegistryAccess.EMPTY);
        SavedDataFiles.adoptOlder(storage, NAME, LegacyPrefixes.API_1122);
        assertTrue(Files.exists(now) && !Files.exists(old));
        Files.writeString(old, "older");
        SavedDataFiles.adoptOlder(storage, NAME, LegacyPrefixes.API_1122);
        assertEquals("what was saved", Files.readString(now), "never over a file that is there");
        assertTrue(Files.exists(old));
    }

    public static final class Tile extends legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity {}

    @Test
    void aTileNamedAfterAClassIsFound() {
        String name = "net.minecraft.tileentity.tileentitylcnamed";
        org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122.registerClass(Tile.class, "minecraft:" + name);
        assertSame(Tile.class, org.kylebeep.legacyconnector.v1_12_2.bridge.TileEntityBridge1122.classOf("minecraft:legacyconnector.v1_12_2." + name));
    }

    private static final class Kept implements legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.ICapabilitySerializable<NBTTagInt> {
        int value;

        @Override
        public boolean hasCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<?> capability, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
            return false;
        }

        @Override
        public <T> T getCapability(legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.Capability<T> capability, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing facing) {
            return null;
        }

        @Override
        public NBTTagInt serializeNBT() {
            return new NBTTagInt(value);
        }

        @Override
        public void deserializeNBT(NBTTagInt nbt) {
            value = nbt.getInt();
        }
    }

    /** {@code new ResourceLocation(MODID, IInventory.class.getName())}; the layer reads it, no mod is on the stack. */
    @Test
    void aCapabilityNamedAfterAClassIsRead() {
        LegacyClassNames.caller = () -> "";
        String path = "net.minecraft.inventory.iinventory";
        Kept kept = new Kept();
        var all = new legacyconnector.v1_12_2.net.minecraftforge.common.capabilities.CapabilityDispatcher(Map.of(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("lctest", path), kept), null);
        CompoundTag saved = new CompoundTag();
        saved.putInt("lctest:legacyconnector.v1_12_2." + path, 7);
        assertNull(all.mcc$load(new NBTTagCompound(saved)));
        assertEquals(7, kept.value);
        assertEquals(Set.of("lctest:" + path), all.serializeNBT().mcc$modern().getAllKeys(), "the old entry is not kept beside it for a missing mod");
    }
}
