package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** A mod saves a stack, changes {@code Count} or {@code tag} of the entry and reads it back, as 1.20.1 allowed. */
class EditedStackEntry1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        MigrateContext.remember(HolderLookup.Provider.create(Stream.of(BuiltInRegistries.ITEM.asLookup(), BuiltInRegistries.DATA_COMPONENT_TYPE.asLookup())));
    }

    /** With a component that has no 1.20.1 form. */
    private static ItemStack stack() {
        ItemStack s = new ItemStack(Items.STICK, 7);
        s.set(DataComponents.MAX_STACK_SIZE, 16);
        CompoundTag tag = new CompoundTag();
        tag.putInt("ammo", 30);
        tag.putInt("backup", 0);
        ItemStackNbt.setTag(s, tag);
        return s;
    }

    private static CompoundTag entry() {
        return ItemStackNbt.save(stack(), new CompoundTag());
    }

    private static ItemStack read(CompoundTag entry) {
        ItemStack s = ItemStackNbt.of(entry);
        if (!s.isEmpty()) assertEquals(16, s.get(DataComponents.MAX_STACK_SIZE), "the component without an old form stays");
        return s;
    }

    @Test
    void untouched() {
        assertTrue(ItemStack.matches(stack(), read(entry())));
    }

    @Test
    void countChanged() {
        CompoundTag e = entry();
        e.putByte("Count", (byte) 3);
        assertEquals(3, read(e).getCount());
        e.putInt("Count", 2);
        assertEquals(2, read(e).getCount());
        e.putByte("Count", (byte) 0);
        assertTrue(read(e).isEmpty());
        e.remove("Count");
        assertTrue(read(e).isEmpty());
    }

    @Test
    void tagChanged() {
        CompoundTag e = entry();
        e.getCompound("tag").putInt("ammo", 0); // moved over: the two values swapped
        e.getCompound("tag").putInt("backup", 30);
        CompoundTag tag = ItemStackNbt.getTag(read(e));
        assertEquals(0, tag.getInt("ammo"));
        assertEquals(30, tag.getInt("backup"));
        e.getCompound("tag").remove("backup");
        assertFalse(ItemStackNbt.getTag(read(e)).contains("backup"));
        e.remove("tag");
        assertFalse(ItemStackNbt.hasTag(read(e)));
    }

    @Test
    void theOtherForms() {
        CompoundTag modernOnly = entry();
        modernOnly.remove("Count");
        modernOnly.remove("tag");
        modernOnly.remove(ItemStackNbt.WRITTEN);
        assertTrue(ItemStack.matches(stack(), read(modernOnly)));
        CompoundTag earlierBuild = entry();
        earlierBuild.remove(ItemStackNbt.WRITTEN);
        earlierBuild.remove("tag");
        assertTrue(ItemStack.matches(stack(), read(earlierBuild)));
    }
}
