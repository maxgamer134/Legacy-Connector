package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.LockCode;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.*;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.PotDecorations;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;

/** Whether a stack has a 1.20.1 tag is told by its components: none is converted to NBT for the question alone. */
class HasTagConvertsNothing1201Test {
    @BeforeAll static void boot() { org.kylebeep.legacyconnector.GameForTests.boot(); }

    private static <T> ItemStack with(Item item, DataComponentType<T> type, T value) {
        ItemStack s = new ItemStack(item);
        s.set(type, value);
        return s;
    }

    private static CustomData data(String key) {
        CompoundTag t = new CompoundTag();
        t.putString(key, "minecraft:pig");
        return CustomData.of(t);
    }

    private static List<ItemStack> stacks() {
        return List.of(
                with(Items.STICK, DataComponents.CUSTOM_NAME, Component.literal("x")),
                with(Items.STICK, DataComponents.LORE, new ItemLore(List.of(Component.literal("l")))),
                with(Items.STICK, DataComponents.DYED_COLOR, new DyedItemColor(1, true)),
                with(Items.STICK, DataComponents.ITEM_NAME, Component.translatable("a.b")),
                with(Items.FILLED_MAP, DataComponents.MAP_COLOR, new MapItemColor(2)),
                with(Items.PIG_SPAWN_EGG, DataComponents.ENTITY_DATA, data("id")),
                with(Items.CHEST, DataComponents.BLOCK_ENTITY_DATA, data("id")),
                with(Items.SHULKER_BOX, DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(new ItemStack(Items.APPLE)))),
                with(Items.CHEST, DataComponents.LOCK, new LockCode("k")),
                with(Items.SHIELD, DataComponents.BASE_COLOR, DyeColor.RED),
                with(Items.WHITE_BANNER, DataComponents.BANNER_PATTERNS, new BannerPatternLayers(List.of(new BannerPatternLayers.Layer(
                        net.minecraft.core.Holder.direct(new BannerPattern(ResourceLocation.withDefaultNamespace("creeper"), "x")), DyeColor.RED)))),
                with(Items.BEEHIVE, DataComponents.BEES, List.of(new BeehiveBlockEntity.Occupant(data("id"), 5, 600))),
                with(Items.DECORATED_POT, DataComponents.POT_DECORATIONS, new PotDecorations(java.util.Optional.of(Items.ANGLER_POTTERY_SHERD),
                        java.util.Optional.empty(), java.util.Optional.empty(), java.util.Optional.empty())),
                with(Items.DIAMOND_SWORD, DataComponents.ATTRIBUTE_MODIFIERS, new ItemAttributeModifiers(List.of(), false)));
    }

    /** Stacks whose component is there but makes no key. */
    private static List<ItemStack> without() {
        return List.of(
                with(Items.STICK, DataComponents.LORE, new ItemLore(List.of())),
                with(Items.STICK, DataComponents.ITEM_NAME, Component.literal("plain")),
                with(Items.STICK, DataComponents.MAP_COLOR, new MapItemColor(2)),
                with(Items.PIG_SPAWN_EGG, DataComponents.ENTITY_DATA, CustomData.EMPTY),
                with(Items.SHULKER_BOX, DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(ItemStack.EMPTY))),
                with(Items.CHEST, DataComponents.LOCK, new LockCode("")),
                with(Items.SHIELD, DataComponents.BANNER_PATTERNS, BannerPatternLayers.EMPTY),
                with(Items.BEEHIVE, DataComponents.BEES, List.of()));
    }

    @Test
    void askingForATagConvertsNothing() throws Exception {
        var seen = LiveItemTag.class.getDeclaredField("seen");
        seen.setAccessible(true);
        for (ItemStack stack : stacks()) {
            CompoundTag tag = ItemStackNbt.getTag(stack); // getTag asks isEmpty itself
            assertNotNull(tag, stack.toString());
            assertNull(seen.get(tag), stack.toString());
        }
    }

    @Test
    void whatTheComponentsTellIsWhatConvertingTells() {
        var provider = MigrateContext.provider();
        for (ItemStack stack : Stream.concat(stacks().stream(), without().stream()).toList()) {
            for (ItemTagKeys.Key key : ItemTagKeys.all()) {
                if (!key.present(stack) || !key.on(stack)) continue;
                Boolean told = key.bare(stack);
                if (told != null) assertEquals(key.value(stack, Map.of(), provider) != null, told, key.name + " on " + stack);
            }
        }
    }

    @Test
    void enchantmentsAreToldByTheComponentToo() {
        new EnchantmentWorld("minecraft:sharpness").join();
        try {
            CompoundTag entry = new CompoundTag();
            entry.putString("id", "minecraft:sharpness");
            entry.putShort("lvl", (short) 2);
            for (String name : List.of("Enchantments", "StoredEnchantments")) {
                ItemStack stack = new ItemStack(name.equals("Enchantments") ? Items.STICK : Items.ENCHANTED_BOOK);
                ItemTagKeys.Key key = ItemTagKeys.key(name);
                assertFalse(key.bare(stack));
                ListTag list = new ListTag();
                list.add(entry.copy());
                CompoundTag tag = new CompoundTag();
                tag.put(name, list);
                ItemStackNbt.setTag(stack, tag);
                assertFalse(stack.has(DataComponents.CUSTOM_DATA));
                assertTrue(key.bare(stack));
                assertEquals(list, ItemStackNbt.getTag(stack).get(name));
            }
        } finally {
            EnchantmentWorld.leave();
        }
    }
}
