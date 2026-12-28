package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;

/** A 1.20.1 mod's writes to a stack's tag and the stack's enchantments: none is lost that the tag held or the game added. */
class EnchantmentNbt1201Test {
    private static final String SHARPNESS = "minecraft:sharpness", MENDING = "minecraft:mending", GONE = "absentmod:gone";
    private EnchantmentWorld world;

    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @BeforeEach
    void enterWorld() {
        world = new EnchantmentWorld(SHARPNESS, MENDING).join();
    }

    @AfterEach
    void leaveWorld() {
        EnchantmentWorld.leave();
    }

    enum Kind {
        SWORD("Enchantments"), BOOK("StoredEnchantments");

        final String key;

        Kind(String key) {
            this.key = key;
        }

        DataComponentType<ItemEnchantments> type() {
            return this == BOOK ? DataComponents.STORED_ENCHANTMENTS : DataComponents.ENCHANTMENTS;
        }

        ItemStack stack() {
            return new ItemStack(this == BOOK ? Items.ENCHANTED_BOOK : Items.DIAMOND_SWORD);
        }

        CompoundTag tag(Object... idsAndLevels) {
            ListTag list = new ListTag();
            for (int i = 0; i < idsAndLevels.length; i += 2) {
                CompoundTag e = new CompoundTag();
                e.putString("id", (String) idsAndLevels[i]);
                e.putShort("lvl", ((Integer) idsAndLevels[i + 1]).shortValue());
                list.add(e);
            }
            CompoundTag tag = new CompoundTag();
            tag.put(key, list);
            return tag;
        }

        Map<String, Integer> read(ItemStack stack) {
            Map<String, Integer> out = new TreeMap<>();
            CompoundTag tag = ItemStackNbt.getTag(stack);
            ListTag list = tag == null ? new ListTag() : org.kylebeep.legacyconnector.core.OldNbt.list(tag, key, 10);
            for (int i = 0; i < list.size(); i++) out.put(list.getCompoundOrEmpty(i).getStringOr("id", ""), (int) list.getCompoundOrEmpty(i).getShortOr("lvl", (short) 0));
            return out;
        }
    }

    private int level(ItemStack stack, Kind kind, String id) {
        return world.level(stack, kind.type(), id);
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aTagWrittenBackKeepsWhatTheGameAdded(Kind kind) {
        ItemStack stack = kind.stack();
        ItemStackNbt.setTag(stack, kind.tag(SHARPNESS, 3));
        world.enchant(stack, kind.type(), MENDING, 1);
        CompoundTag tag = ItemStackNbt.getTag(stack).copy();
        tag.putInt("charge", 7);
        ItemStackNbt.setTag(stack, tag);
        assertEquals(3, level(stack, kind, SHARPNESS));
        assertEquals(1, level(stack, kind, MENDING));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aTagHeldSinceBeforeKeepsWhatTheGameAdded(Kind kind) {
        ItemStack stack = kind.stack();
        ItemStackNbt.setTag(stack, kind.tag(SHARPNESS, 3));
        CompoundTag held = ItemStackNbt.getTag(stack);
        world.enchant(stack, kind.type(), MENDING, 1);
        CompoundTag display = new CompoundTag();
        display.putString("Name", "\"Named\"");
        held.put("display", display);
        assertNotNull(stack.get(DataComponents.CUSTOM_NAME));
        assertEquals(3, level(stack, kind, SHARPNESS));
        assertEquals(1, level(stack, kind, MENDING));
    }

    /** 1.20.1 kept the entry of an enchantment whose mod is gone. */
    @ParameterizedTest
    @EnumSource(Kind.class)
    void anEnchantmentTheWorldDoesNotHaveStaysInTheTag(Kind kind) {
        ItemStack stack = kind.stack();
        ItemStackNbt.setTag(stack, kind.tag(SHARPNESS, 3, GONE, 2));
        assertEquals(3, level(stack, kind, SHARPNESS));
        assertEquals(Map.of(SHARPNESS, 3, GONE, 2), kind.read(stack));
        CompoundTag tag = ItemStackNbt.getTag(stack).copy();
        tag.putInt("charge", 7);
        ItemStackNbt.setTag(stack, tag);
        assertEquals(Map.of(SHARPNESS, 3, GONE, 2), kind.read(stack));
        ItemStackNbt.setTag(stack, null);
        assertEquals(Map.of(), kind.read(stack));
    }

    @ParameterizedTest
    @EnumSource(Kind.class)
    void aTagWrittenBeforeAWorldKeepsItsEnchantments(Kind kind) {
        EnchantmentWorld.leave();
        ItemStack stack = kind.stack();
        ItemStackNbt.setTag(stack, kind.tag(SHARPNESS, 3));
        assertEquals(Map.of(SHARPNESS, 3), kind.read(stack));
        world.join();
        ItemStack copy = stack.copy();
        assertEquals(Map.of(SHARPNESS, 3), kind.read(copy));
        assertEquals(3, level(copy, kind, SHARPNESS));
    }
}
