package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.stream.Stream;
import net.minecraft.commands.arguments.item.ItemInput;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A command's item as the test of stacks it was until 1.20.1: {@code stack.getItem() == item && NbtUtils.compareNbt(tag, stack.getTag(), true)}. */
class ItemInputTest1201Test {
    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        ImmediateWithBuffers1201Test.boot();
    }

    private static ItemStack stack(Item item, String key, int value) {
        ItemStack stack = new ItemStack(item);
        CompoundTag tag = new CompoundTag();
        tag.putInt(key, value);
        ItemStackNbt.setTag(stack, tag);
        return stack;
    }

    private static ItemInput input(ItemStack like) {
        return new ItemInput(like.getItemHolder(), like.getComponentsPatch());
    }

    @Test
    void anItemWithoutATagTakesEveryStackOfIt() {
        ItemInput sword = new ItemInput(Items.IRON_SWORD.builtInRegistryHolder(), DataComponentPatch.EMPTY);
        ItemStack worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(5);
        assertTrue(Round13Compat.testItemInput(sword, new ItemStack(Items.IRON_SWORD)));
        assertTrue(Round13Compat.testItemInput(sword, worn));
        assertTrue(Round13Compat.testItemInput(sword, stack(Items.IRON_SWORD, "own", 1)));
        assertFalse(Round13Compat.testItemInput(sword, new ItemStack(Items.STICK)));
    }

    @Test
    void whatTheTagSaysMustBeInTheStacks() {
        ItemInput own = input(stack(Items.IRON_SWORD, "own", 1));
        ItemStack more = stack(Items.IRON_SWORD, "own", 1);
        more.setDamageValue(5);
        more.set(DataComponents.CUSTOM_NAME, Component.literal("more"));
        assertTrue(Round13Compat.testItemInput(own, more));
        assertFalse(Round13Compat.testItemInput(own, stack(Items.IRON_SWORD, "own", 2)));
        assertFalse(Round13Compat.testItemInput(own, new ItemStack(Items.IRON_SWORD)));
    }

    @Test
    void aWrittenDamageCounts() {
        ItemStack worn = new ItemStack(Items.IRON_SWORD);
        worn.setDamageValue(5);
        ItemInput five = input(worn), none = new ItemInput(Items.IRON_SWORD.builtInRegistryHolder(), DataComponentPatch.builder().set(DataComponents.DAMAGE, 0).build());
        assertTrue(Round13Compat.testItemInput(five, worn));
        assertFalse(Round13Compat.testItemInput(five, new ItemStack(Items.IRON_SWORD)));
        assertTrue(Round13Compat.testItemInput(none, new ItemStack(Items.IRON_SWORD)));
        assertFalse(Round13Compat.testItemInput(none, worn));
    }

    @Test
    @SuppressWarnings("unchecked")
    void itFiltersAStream() {
        ItemInput stick = new ItemInput(Items.STICK.builtInRegistryHolder(), DataComponentPatch.EMPTY);
        List<ItemStack> in = List.of(new ItemStack(Items.STICK, 3), new ItemStack(Items.DIRT));
        assertEquals(List.of(in.get(0)), Stream.of(in.get(0), in.get(1)).filter(Round13Compat.itemInputPredicate(stick)).toList());
        assertNull(Round13Compat.itemInputPredicate(null));
    }
}
