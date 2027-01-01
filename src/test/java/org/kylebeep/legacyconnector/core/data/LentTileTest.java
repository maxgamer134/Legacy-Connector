package org.kylebeep.legacyconnector.core.data;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import org.junit.jupiter.api.Test;

class LentTileTest {
    private static CompoundTag hopper(int cooldown, int coal) {
        var tag = new CompoundTag();
        tag.putString("id", "Hopper");
        tag.putInt("x", 1);
        tag.putInt("TransferCooldown", cooldown);
        var items = new ListTag();
        if (coal > 0) {
            var stack = new CompoundTag();
            stack.putByte("Count", (byte) coal);
            items.add(stack);
        }
        tag.put("Items", items);
        return tag;
    }

    @Test
    void aClockThatWentOnTakesNothing() {
        assertTrue(LentTile.untouched(hopper(0, 5), hopper(-1, 5)));
        var moved = hopper(0, 5);
        moved.putInt("x", 9);
        assertTrue(LentTile.untouched(moved, hopper(-1, 5)));
    }

    @Test
    void whatWasTakenOrPutInCounts() {
        assertFalse(LentTile.untouched(hopper(-1, 4), hopper(-1, 5)));
        assertFalse(LentTile.untouched(hopper(-1, 6), hopper(-1, 5)));
        var named = hopper(-1, 5);
        named.putString("CustomName", "mine");
        assertFalse(LentTile.untouched(named, hopper(-1, 5)));
    }

    @Test
    void nothingIsKnownOfAnEmptyOne() {
        assertFalse(LentTile.untouched(new CompoundTag(), new CompoundTag()));
    }

    /** A tile entity's data with these stacks: slot, item, count each. */
    private static CompoundTag holding(Object... stacks) {
        var tag = new CompoundTag();
        tag.putString("id", "Furnace");
        var items = new ListTag();
        for (int i = 0; i < stacks.length; i += 3) {
            var stack = new CompoundTag();
            stack.putByte("Slot", ((Integer) stacks[i]).byteValue());
            stack.putString("id", (String) stacks[i + 1]);
            stack.putByte("Count", ((Integer) stacks[i + 2]).byteValue());
            items.add(stack);
        }
        tag.put("Items", items);
        return tag;
    }

    private static CompoundTag mods(Object... stacks) {
        var tag = holding(stacks);
        tag.putString("id", "a mod's");
        tag.putInt("Energy", 41);
        return tag;
    }

    /** What the game's tile entity never showed comes back with what is left of the rest. */
    @Test
    void theModGetsWhatIsLeftAndAllThatWasNeverShown() {
        var away = mods(0, "diamond", 3, 2, "iron", 5, 10, "gold", 7);
        var before = away.copy();
        var back = LentTile.back(holding(0, "diamond", 1), holding(0, "diamond", 3, 2, "iron", 5), away);
        assertEquals(mods(0, "diamond", 1, 10, "gold", 7), back.data());
        assertTrue(back.left().isEmpty());
        assertEquals(before, away, "the kept data themselves are not written into");
        assertEquals(away, LentTile.back(holding(0, "diamond", 3, 2, "iron", 5), holding(0, "diamond", 3, 2, "iron", 5), away).data());
    }

    @Test
    void aStackPutInMeanwhileComesAlongBesideThem() {
        // slot 1 had a stack nobody here knows, slot 2 nothing: neither may be written over, and nothing says that the mod has a slot 2
        var back = LentTile.back(holding(0, "emerald", 2, 1, "coal", 4, 2, "glass", 6), holding(0, "diamond", 3), mods(0, "diamond", 3, 1, "the mod's", 9));
        assertEquals(mods(0, "emerald", 2, 1, "the mod's", 9), back.data());
        assertEquals(java.util.List.of(4, 6), back.left().stream().map(s -> s.getInt("Count")).toList());
    }

    @Test
    void whatCannotBePutTogetherStaysApart() {
        assertNull(LentTile.back(holding(), holding(0, "stone", 44), mods(0, "stone", 3)), "the game's has more than there was");
        var named = holding(0, "diamond", 3);
        named.putString("CustomName", "mine");
        assertNull(LentTile.back(named, holding(0, "diamond", 3), mods(0, "diamond", 3)), "the mod's data have no such name");
        var record = mods();
        record.putString("Record", "the mod's");
        var played = holding();
        played.putString("Record", "13");
        assertNull(LentTile.back(played, holding(), record), "a record that the game's could not read lies in it");
        assertNull(LentTile.back(holding(), new CompoundTag(), mods()));
    }

    /** The game's tile entities read the slot as a byte, and the last stack of a slot is the one they have. */
    @Test
    void aSlotPastTheByteIsTheModsOwn() {
        var away = mods(3, "dirt", 2, 3, "sand", 5);
        ((ListTag) away.get("Items")).getCompound(1).putInt("Slot", 259);
        var data = LentTile.back(holding(), holding(3, "sand", 5), away).data();
        assertEquals(mods(3, "dirt", 2), data);
        data = LentTile.back(holding(3, "sand", 1), holding(3, "sand", 5), away).data();
        assertEquals(259, ((ListTag) data.get("Items")).getCompound(1).getInt("Slot"));
        assertEquals(1, ((ListTag) data.get("Items")).getCompound(1).getInt("Count"));
    }

    @Test
    void whatIsHiddenWhenTheBlockGoes() {
        var hidden = LentTile.hidden(mods(0, "diamond", 3, 1, "the mod's", 9, 10, "gold", 7), holding(0, "diamond", 3));
        assertEquals(java.util.List.of(9, 7), hidden.stacks().stream().map(s -> s.getInt("Count")).toList());
        var energy = new CompoundTag();
        energy.putInt("Energy", 41);
        assertEquals(energy, hidden.rest());
    }

    private static CompoundTag many(int count) {
        var more = mods(0, "stone", 3);
        ((ListTag) more.get("Items")).getCompound(0).putInt("Count", count);
        return more;
    }

    /** The game's tile entity reads a byte: 44 of 300. */
    @Test
    void moreThanTheGamesCouldCount() {
        var shown = holding(0, "stone", 44);
        assertEquals(many(256), LentTile.back(holding(), shown, many(300)).data());
        assertEquals(many(266), LentTile.back(holding(0, "stone", 10), shown, many(300)).data());
        var other = LentTile.back(holding(0, "dirt", 5), shown, many(300));
        assertEquals(many(256), other.data());
        assertEquals(java.util.List.of(5), other.left().stream().map(s -> s.getInt("Count")).toList());

        var hidden = LentTile.hidden(many(300), shown);
        assertEquals(java.util.List.of(256), hidden.stacks().stream().map(s -> s.getInt("Count")).toList());
        assertFalse(hidden.rest().contains("Items"));
        assertEquals(java.util.List.of(300), LentTile.hidden(many(300), holding()).stacks().stream().map(s -> s.getInt("Count")).toList());
    }

    /** A mod's stack in the first slot, and what it saved beside it under names of its own. */
    private static CompoundTag beside(CompoundTag tag, String key, net.minecraft.nbt.Tag value) {
        ((ListTag) tag.get("Items")).getCompound(0).put(key, value);
        return tag;
    }

    /** CodeChickenLib 1.12.2 saves 300 of something as Count 44 and Quantity 300. */
    @Test
    void aCountUnderANameOfTheMods() {
        var quantity = net.minecraft.nbt.IntTag.valueOf(300);
        var away = beside(mods(0, "stone", 44, 2, "iron", 5), "Quantity", quantity);
        var shown = holding(0, "stone", 44, 2, "iron", 5);
        assertNull(LentTile.back(holding(0, "stone", 10, 2, "iron", 5), shown, away), "some taken");
        assertNull(LentTile.back(holding(2, "iron", 5), shown, away), "all taken");
        assertEquals(beside(mods(0, "stone", 44, 2, "iron", 1), "Quantity", quantity), LentTile.back(holding(0, "stone", 44, 2, "iron", 1), shown, away).data(),
                "another slot was used");

        var hidden = LentTile.hidden(away, shown);
        assertTrue(hidden.stacks().isEmpty());
        assertEquals(beside(holding(0, "stone", 44), "Quantity", quantity).get("Items"), hidden.rest().get("Items"), "the log tells of it");
        hidden = LentTile.hidden(away, holding(2, "iron", 5)); // a slot the game's tile entity does not have
        assertEquals(java.util.List.of(44), hidden.stacks().stream().map(s -> s.getInt("Count")).toList());
        assertEquals(beside(holding(0, "stone", 44), "Quantity", quantity).get("Items"), hidden.rest().get("Items"));
    }

    /** What Minecraft, Forge or this layer writes is no name of the mod's, and nothing in it is nothing. */
    @Test
    void theUsualNamesOfAStack() {
        var away = beside(beside(mods(0, "stone", 3), "tag", new CompoundTag()), "mcc:item", net.minecraft.nbt.StringTag.valueOf("minecraft:stone"));
        assertEquals(mods(0, "stone", 1), LentTile.back(holding(0, "stone", 1), holding(0, "stone", 3), away).data());
        var written = new CompoundTag();
        written.putInt("charge", 5);
        var hidden = LentTile.hidden(beside(beside(mods(0, "stone", 3), "tag", written), "ForgeCaps", written.copy()), holding());
        assertEquals(1, hidden.stacks().size());
        assertFalse(hidden.rest().contains("Items"));
    }

    /** All of it lies there as stacks of its size, up to a bound; one of the absent mod's is only told of. */
    @Test
    void whatLiesThere() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.living();
        var level = org.kylebeep.legacyconnector.BlocksLevel.of(java.util.Map.of()).withServer().withWorldData();
        java.util.function.Function<CompoundTag, net.minecraft.world.item.ItemStack> reader = s -> switch (s.getString("id")) {
            case "stone" -> new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE, s.getByte("Count"));
            case "pearl" -> new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ENDER_PEARL, s.getByte("Count"));
            default -> net.minecraft.world.item.ItemStack.EMPTY;
        };
        var stacks = new ListTag();
        stacks.add(((ListTag) many(300).get("Items")).getCompound(0));
        stacks.add(((ListTag) mods(1, "the mod's", 9).get("Items")).getCompound(0));
        stacks.add(((ListTag) mods(2, "pearl", 40).get("Items")).getCompound(0));
        LentDrops.drop(level, net.minecraft.core.BlockPos.ZERO, stacks, reader);
        int stone = 0, pearls = 0;
        for (var e : level.added) {
            var stack = ((net.minecraft.world.entity.item.ItemEntity) e).getItem();
            assertTrue(stack.getCount() <= stack.getMaxStackSize());
            if (stack.is(net.minecraft.world.item.Items.STONE)) stone += stack.getCount();
            else pearls += stack.getCount();
        }
        assertEquals(300, stone);
        assertEquals(40, pearls);

        level.added.clear();
        stacks.clear();
        stacks.add(((ListTag) many(1_000_000).get("Items")).getCompound(0));
        LentDrops.drop(level, net.minecraft.core.BlockPos.ZERO, stacks, reader);
        assertEquals((LentDrops.MORE + 1) * 64, level.added.stream().mapToInt(e -> ((net.minecraft.world.entity.item.ItemEntity) e).getItem().getCount()).sum());
    }
}
