package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

import net.minecraft.core.RegistryAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;

/**
 * Stacks a mod saved in its own inventory in a world with raised stack sizes: {@code Count} is a whole number there (as a coremod made 1.12.2 write it). Read as
 * a byte 8192, 4096 and 2048 are 0, 200 is negative and 300 is 44.
 */
class SavedCountsTest {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        MigrateContext.remember(RegistryAccess.EMPTY);
    }

    private static CompoundTag entry(int count) {
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:stick");
        tag.putInt("Count", count);
        tag.putShort("Damage", (short) 0);
        return tag;
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 64, 65, 99, 100, 127, 128, 200, 256, 300, 2048, 4096, 8192, 1_000_000})
    void aWholeNumberIsReadInFull(int count) {
        var of1122 = new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(entry(count)));
        assertFalse(of1122.isEmpty(), "1.12.2: the stack is gone");
        assertEquals(count, of1122.getCount(), "1.12.2");

        var of1710 = legacyconnector.v1_7_10.net.minecraft.item.ItemStack.loadItemStackFromNBT(
                new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(entry(count)));
        assertEquals(count, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(of1710), "1.7.10");

        CompoundTag of1201 = entry(count);
        of1201.remove("Damage");
        assertEquals(count, ItemStackNbt.of(of1201).getCount(), "1.20.1");
    }

    /** The slots of a mod's machine, through Forge's own handler. */
    @Test
    void aModsInventoryKeepsItsBigStacks() {
        int[] counts = {64, 127, 128, 300, 2048, 4096, 8192};
        var items = new net.minecraft.nbt.ListTag();
        for (int i = 0; i < counts.length; i++) {
            CompoundTag one = entry(counts[i]);
            one.putInt("Slot", i);
            items.add(one);
        }
        CompoundTag world = new CompoundTag();
        world.put("Items", items);
        world.putInt("Size", counts.length);
        var handler = new legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler(counts.length);
        handler.deserializeNBT(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(world));
        var again = new legacyconnector.v1_12_2.net.minecraftforge.items.ItemStackHandler(counts.length);
        again.deserializeNBT(handler.serializeNBT()); // the next save
        for (int i = 0; i < counts.length; i++) {
            assertEquals(counts[i], handler.getStackInSlot(i).getCount(), "slot " + i);
            assertEquals(counts[i], again.getStackInSlot(i).getCount(), "slot " + i + " after a save");
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 64, 127, 128, 200, 256, 300, 8192})
    void everyVersionWritesWhatItReads(int count) {
        var nbt1122 = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK, count).writeToNBT(nbt1122);
        assertEquals(count, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(nbt1122).getCount());
        asTheOldGame(nbt1122.mcc$modern(), count);

        var nbt1710 = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        new legacyconnector.v1_7_10.net.minecraft.item.ItemStack(legacyconnector.v1_7_10.net.minecraft.init.Items.stick, count).writeToNBT(nbt1710);
        assertEquals(count, legacyconnector.v1_7_10.net.minecraft.item.ItemStack.mcc$get$stackSize(
                legacyconnector.v1_7_10.net.minecraft.item.ItemStack.loadItemStackFromNBT(nbt1710)));
        asTheOldGame(nbt1710.mcc$modern(), count);

        var beta = new legacyconnector.vb1_7_3.net.minecraft.nbt.NbtCompound();
        new legacyconnector.vb1_7_3.net.minecraft.item.ItemStack(280, count, 0).writeNbt(beta);
        assertEquals((byte) count, beta.getByte("Count"), "Beta's tags cannot be asked for a byte where a whole number stands");
        assertEquals(count, new legacyconnector.vb1_7_3.net.minecraft.item.ItemStack(beta).count);

        assertEquals(count, ItemStackNbt.of(ItemStackNbt.save(new net.minecraft.world.item.ItemStack(Items.STICK, count), new CompoundTag())).getCount());
    }

    /** A count the byte holds stays the byte it was; a larger one still has the old game's low byte for code that asks for a byte. */
    private static void asTheOldGame(CompoundTag saved, int count) {
        assertEquals(count <= 127 ? Tag.TAG_BYTE : Tag.TAG_INT, saved.getTagType("Count"));
        assertEquals((byte) count, saved.getByte("Count"));
    }

    /** The same tag written again with fewer items: nothing of the larger number is left. */
    @Test
    void aTagUsedAgainSaysTheNewCount() {
        var beta = new legacyconnector.vb1_7_3.net.minecraft.nbt.NbtCompound();
        new legacyconnector.vb1_7_3.net.minecraft.item.ItemStack(280, 306, 0).writeNbt(beta);
        new legacyconnector.vb1_7_3.net.minecraft.item.ItemStack(280, 50, 0).writeNbt(beta);
        assertEquals(50, new legacyconnector.vb1_7_3.net.minecraft.item.ItemStack(beta).count);
        beta.putByte("Count", (byte) 7); // a mod's own change
        assertEquals(7, new legacyconnector.vb1_7_3.net.minecraft.item.ItemStack(beta).count);

        var nbt = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK, 306).writeToNBT(nbt);
        new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(legacyconnector.v1_12_2.net.minecraft.init.Items.STICK, 50).writeToNBT(nbt);
        assertEquals(50, new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(nbt).getCount());
    }

    /** Beside today's count (ItemStackNbt.save) a mod's own whole number under the old key counts, as its byte did. */
    @Test
    void aChangedOldNumberWins() {
        CompoundTag saved = ItemStackNbt.save(new net.minecraft.world.item.ItemStack(Items.STICK, 300), new CompoundTag());
        assertEquals(300, ItemStackNbt.of(saved).getCount());
        saved.putInt("Count", 2048);
        assertEquals(2048, ItemStackNbt.of(saved).getCount());
        saved.putByte("Count", (byte) 5);
        assertEquals(5, ItemStackNbt.of(saved).getCount());
    }
}
