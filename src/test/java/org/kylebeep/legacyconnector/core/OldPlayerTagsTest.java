package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** A mod that reads a player's file finds the items as its game saved them, and the file stays one of the present game. */
class OldPlayerTagsTest {
    @org.junit.jupiter.api.io.TempDir
    java.nio.file.Path dir;
    private CompoundTag saved;

    @BeforeEach
    void aSavedPlayer() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        saved = new CompoundTag();
        saved.putInt("DataVersion", 3955);
        saved.putInt("playerGameType", 0);
        ListTag items = new ListTag();
        var hoe = new ItemStack(Items.IRON_HOE);
        hoe.setDamageValue(7);
        items.add(entry(hoe, 0));
        items.add(entry(new ItemStack(Items.STICK, 5), 1));
        saved.put("Inventory", items);
        saved.put("EnderItems", new ListTag());
    }

    private static CompoundTag entry(ItemStack stack, int slot) {
        CompoundTag tag = new CompoundTag();
        tag.putByte("Slot", (byte) slot);
        return (CompoundTag) stack.save(Stacks1122.registries(), tag);
    }

    private static byte[] bytes(CompoundTag tag) throws Exception {
        var out = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, out);
        return out.toByteArray();
    }

    private static CompoundTag read(ByteArrayOutputStream out) throws Exception {
        return NbtIo.readCompressed(new ByteArrayInputStream(out.toByteArray()), NbtAccounter.unlimitedHeap());
    }

    @Test
    void of1122() throws Exception {
        var tag = legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
        var items = tag.getTagList("Inventory", 10);
        assertTrue(items.getCompoundTagAt(0).hasKey("Count", 1));
        assertEquals(7, items.getCompoundTagAt(0).getShort("Damage"));
        assertEquals(5, items.getCompoundTagAt(1).getByte("Count"));
        assertEquals("minecraft:stick", items.getCompoundTagAt(1).getString("id"));

        var out = new ByteArrayOutputStream();
        legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
        assertEquals(saved, read(out)); // nothing changed: the file as it was

        items.getCompoundTagAt(1).setByte("Count", (byte) 3);
        out.reset();
        legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
        var now = read(out).getList("Inventory", 10);
        assertEquals(saved.getList("Inventory", 10).get(0), now.get(0));
        assertEquals(entry(new ItemStack(Items.STICK, 3), 1), now.get(1));
    }

    @Test
    void of1710() throws Exception {
        var tag = legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
        var items = tag.getTagList("Inventory", 10);
        assertEquals(7, items.getCompoundTagAt(0).getShort("Damage"));
        assertEquals(5, items.getCompoundTagAt(1).getByte("Count"));

        var out = new ByteArrayOutputStream();
        legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
        assertEquals(saved, read(out));

        items.getCompoundTagAt(1).setByte("Count", (byte) 3);
        out.reset();
        legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
        assertEquals(entry(new ItemStack(Items.STICK, 3), 1), read(out).getList("Inventory", 10).get(1));
    }

    @Test
    void anotherFileIsLeftAlone() throws Exception {
        saved.remove("playerGameType");
        var tag = legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
        assertFalse(tag.getTagList("Inventory", 10).getCompoundTagAt(0).hasKey("Count"));
        assertEquals(saved, tag.mcc$modern());
    }

    @Test
    void aStackAboveTheGamesMostOf1122() throws Exception {
        var file = dir.resolve("player.dat").toFile();
        NbtIo.write(saved, file.toPath());
        var tag = legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
        tag.getTagList("Inventory", 10).getCompoundTagAt(1).setByte("Count", (byte) 127);
        legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.write(tag, file);
        var now = NbtIo.read(file.toPath()).getList("Inventory", 10);
        assertEquals(saved.getList("Inventory", 10).get(0), now.get(0));
        assertEquals(127, now.getCompound(1).getInt("count"));
        assertEquals("minecraft:stick", now.getCompound(1).getString("id"));
        assertEquals(1, now.getCompound(1).getByte("Slot"));
    }

    @Test
    void aWriteThatFailsLeavesTheFileOf1122() throws Exception {
        var file = dir.resolve("player.dat");
        NbtIo.write(saved, file);
        byte[] before = java.nio.file.Files.readAllBytes(file);
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        tag.setInteger("first", 1);
        tag.mcc$modern().put("broken", new CompoundTag() {
            @Override
            public void write(java.io.DataOutput out) throws java.io.IOException {
                throw new java.io.IOException("for the test");
            }
        });
        org.junit.jupiter.api.Assertions.assertThrows(java.io.IOException.class, () -> legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.write(tag, file.toFile()));
        org.junit.jupiter.api.Assertions.assertArrayEquals(before, java.nio.file.Files.readAllBytes(file));
    }

    /** The game brings such a file up to date from the version it names, so what is in it stays of that version. */
    @Test
    void aFileOfAnOlderVersionStaysOneFor1122() throws Exception {
        saved.putInt("DataVersion", 1343);
        CompoundTag old = new CompoundTag();
        old.putByte("Slot", (byte) 0);
        old.putString("id", "minecraft:stick");
        old.putByte("Count", (byte) 5);
        old.putShort("Damage", (short) 0);
        ListTag items = new ListTag();
        items.add(old);
        saved.put("Inventory", items);
        var tag = legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
        tag.getTagList("Inventory", 10).getCompoundTagAt(0).setByte("Count", (byte) 3);
        var out = new ByteArrayOutputStream();
        legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
        old.putByte("Count", (byte) 3);
        assertEquals(saved, read(out));
    }

    @Test
    void whatTheOldFormCannotSayStaysOf1122() throws Exception {
        var stick = new ItemStack(Items.STICK, 5);
        stick.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 16);
        saved.getList("Inventory", 10).set(1, entry(stick, 1));
        var tag = legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
        tag.getTagList("Inventory", 10).getCompoundTagAt(1).setByte("Count", (byte) 3);
        var out = new ByteArrayOutputStream();
        legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
        stick.setCount(3);
        assertEquals(entry(stick, 1), read(out).getList("Inventory", 10).get(1));
    }

    @Test
    void aStackAboveTheGamesMostOf1710() throws Exception {
        var file = dir.resolve("player.dat").toFile();
        NbtIo.write(saved, file.toPath());
        var tag = legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
        tag.getTagList("Inventory", 10).getCompoundTagAt(1).setByte("Count", (byte) 127);
        legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.write(tag, file);
        var now = NbtIo.read(file.toPath()).getList("Inventory", 10);
        assertEquals(saved.getList("Inventory", 10).get(0), now.get(0));
        assertEquals(127, now.getCompound(1).getInt("count"));
        assertEquals("minecraft:stick", now.getCompound(1).getString("id"));
        assertEquals(1, now.getCompound(1).getByte("Slot"));
    }

    @Test
    void aWriteThatFailsLeavesTheFileOf1710() throws Exception {
        var file = dir.resolve("player.dat");
        NbtIo.write(saved, file);
        byte[] before = java.nio.file.Files.readAllBytes(file);
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        tag.setInteger("first", 1);
        tag.mcc$modern().put("broken", new CompoundTag() {
            @Override
            public void write(java.io.DataOutput out) throws java.io.IOException {
                throw new java.io.IOException("for the test");
            }
        });
        org.junit.jupiter.api.Assertions.assertThrows(java.io.IOException.class, () -> legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.write(tag, file.toFile()));
        org.junit.jupiter.api.Assertions.assertArrayEquals(before, java.nio.file.Files.readAllBytes(file));
    }

    /** The game brings such a file up to date from the version it names, so what is in it stays of that version. */
    @Test
    void aFileOfAnOlderVersionStaysOneFor1710() throws Exception {
        saved.putInt("DataVersion", 1343);
        CompoundTag old = new CompoundTag();
        old.putByte("Slot", (byte) 0);
        old.putString("id", "minecraft:stick");
        old.putByte("Count", (byte) 5);
        old.putShort("Damage", (short) 0);
        ListTag items = new ListTag();
        items.add(old);
        saved.put("Inventory", items);
        var tag = legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
        tag.getTagList("Inventory", 10).getCompoundTagAt(0).setByte("Count", (byte) 3);
        var out = new ByteArrayOutputStream();
        legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
        old.putByte("Count", (byte) 3);
        assertEquals(saved, read(out));
    }

    @Test
    void whatTheOldFormCannotSayStaysOf1710() throws Exception {
        var stick = new ItemStack(Items.STICK, 5);
        stick.set(net.minecraft.core.component.DataComponents.MAX_STACK_SIZE, 16);
        saved.getList("Inventory", 10).set(1, entry(stick, 1));
        var tag = legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
        tag.getTagList("Inventory", 10).getCompoundTagAt(1).setByte("Count", (byte) 3);
        var out = new ByteArrayOutputStream();
        legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
        stick.setCount(3);
        assertEquals(entry(stick, 1), read(out).getList("Inventory", 10).get(1));
    }

    /** Nothing in the file shows the form of its items then, only its version. */
    @Test
    void aStackAddedToAnEmptyPlayerOf1122() throws Exception {
        for (int version : new int[] {3837, 3953, 3955}) {
            saved.putInt("DataVersion", version);
            saved.put("Inventory", new ListTag());
            var tag = legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
            for (String list : new String[] {"Inventory", "EnderItems"}) {
                var added = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
                added.setByte("Slot", (byte) 1);
                added.setString("id", "minecraft:stick");
                added.setByte("Count", (byte) 3);
                added.setShort("Damage", (short) 0);
                tag.getTagList(list, 10).appendTag(added);
            }
            var out = new ByteArrayOutputStream();
            legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
            for (String list : new String[] {"Inventory", "EnderItems"}) {
                assertEquals(entry(new ItemStack(Items.STICK, 3), 1), read(out).getList(list, 10).get(0), version + " " + list);
            }
        }
    }

    @Test
    void aStackAddedToAnEmptyPlayerOf1710() throws Exception {
        for (int version : new int[] {3837, 3953, 3955}) {
            saved.putInt("DataVersion", version);
            saved.put("Inventory", new ListTag());
            var tag = legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.readCompressed(new ByteArrayInputStream(bytes(saved)));
            for (String list : new String[] {"Inventory", "EnderItems"}) {
                var added = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
                new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.stick, 3, 0).writeToNBT(added);
                added.setByte("Slot", (byte) 1);
                tag.getTagList(list, 10).appendTag(added);
            }
            var out = new ByteArrayOutputStream();
            legacyconnector.v1_7_10.net.minecraft.nbt.CompressedStreamTools.writeCompressed(tag, out);
            for (String list : new String[] {"Inventory", "EnderItems"}) {
                assertEquals(entry(new ItemStack(Items.STICK, 3), 1), read(out).getList(list, 10).get(0), version + " " + list);
            }
        }
    }

    /** A mod opens the file, which empties it, and then hands the tag over: one entry nobody can convert must not cost the player. */
    @Test
    void anEntryThatCannotBeConvertedStopsNothing() {
        var shape = new OldPlayerTags.Shape(entry -> {
            CompoundTag old = new CompoundTag();
            old.put("id", entry.get("id"));
            old.putByte("Count", (byte) entry.getInt("count"));
            return old;
        }, old -> {
            throw new IllegalStateException("for the test");
        }, Stacks1122::registries);
        CompoundTag given = OldPlayerTags.give(saved, shape);
        given.getList("Inventory", 10).getCompound(1).putByte("Count", (byte) 3);
        assertEquals(saved, OldPlayerTags.take(given, shape));
    }
}
