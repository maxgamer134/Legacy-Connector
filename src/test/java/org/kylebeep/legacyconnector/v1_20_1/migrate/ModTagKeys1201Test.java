package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.Unit;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod's tag key that is a component of its native build now, both ways (the game's own components stand in for the mod's). */
class ModTagKeys1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
        ModTagKeys.add("lctest:sound", "minecraft:note_block_sound", ModTagKeys.Form.SAME);
        ModTagKeys.add("lctest:rarity", "minecraft:rarity", ModTagKeys.Form.UPPER);
        ModTagKeys.add("lctest:flag", "minecraft:fire_resistant", ModTagKeys.Form.FLAG);
        ModTagKeys.addEarlier("LCTest_Tool", "minecraft:tool", "Damage", "damage_per_block");
        ModTagKeys.addEarlier("LCTest_Food", "minecraft:food", "Points", "nutrition");
        ModTagKeys.add("lctest:food", "minecraft:food", ModTagKeys.Form.SAME);
        ModTagKeys.add("lctest:absent", "lctest:no_such_component", ModTagKeys.Form.SAME);
    }

    private static ItemStack stack() {
        return new ItemStack(Items.STICK);
    }

    @Test
    void whatTheModWritesReachesTheComponent() {
        ItemStack stack = stack();
        CompoundTag tag = ItemStackNbt.getOrCreateTag(stack);
        tag.putString("lctest:sound", "a:b");
        tag.putString("lctest:rarity", "EPIC");
        tag.putBoolean("lctest:flag", true);
        assertEquals(Identifier.parse("a:b"), stack.get(DataComponents.NOTE_BLOCK_SOUND));
        assertEquals(Rarity.EPIC, stack.get(DataComponents.RARITY));
        assertEquals(Unit.INSTANCE, stack.get(DataComponents.FIRE_RESISTANT));
        tag.remove("lctest:sound");
        assertNull(stack.get(DataComponents.NOTE_BLOCK_SOUND));
    }

    @Test
    void whatTheNativeModStoredIsInTheTag() {
        ItemStack stack = stack();
        assertFalse(ItemStackNbt.getOrCreateTag(stack).contains("lctest:sound"));
        stack.set(DataComponents.NOTE_BLOCK_SOUND, Identifier.parse("c:d"));
        stack.set(DataComponents.RARITY, Rarity.RARE);
        stack.set(DataComponents.FIRE_RESISTANT, Unit.INSTANCE);
        CompoundTag tag = ItemStackNbt.getOrCreateTag(stack);
        assertEquals("c:d", tag.getStringOr("lctest:sound", ""));
        assertEquals("RARE", tag.getStringOr("lctest:rarity", ""));
        assertTrue(tag.getBooleanOr("lctest:flag", false));
        assertTrue(tag.keySet().contains("lctest:sound"));
    }

    @Test
    void anEarlierNameIsOnlyWritten() throws Exception {
        ItemStack stack = stack();
        ItemStackNbt.setTag(stack, TagParser.parseCompoundFully("{LCTest_Tool:{rules:[],Damage:3},mine:1b}"));
        assertEquals(3, stack.get(DataComponents.TOOL).damagePerBlock());
        CompoundTag tag = ItemStackNbt.getOrCreateTag(stack);
        assertFalse(tag.contains("LCTest_Tool"));
        assertEquals(1, tag.getByteOr("mine", (byte) 0));
    }

    @Test
    void aValueTheComponentCannotTakeAndAKeyWithoutOneStayInTheTag() {
        ItemStack stack = stack();
        CompoundTag tag = ItemStackNbt.getOrCreateTag(stack);
        tag.putString("lctest:sound", "NOT AN ID");
        tag.putInt("lctest:absent", 4);
        assertNull(stack.get(DataComponents.NOTE_BLOCK_SOUND));
        assertEquals("NOT AN ID", tag.getStringOr("lctest:sound", ""));
        assertEquals(4, ItemStackNbt.getOrCreateTag(stack).getIntOr("lctest:absent", 0));
    }

    private static int nutrition(ItemStack stack) {
        return stack.get(DataComponents.FOOD).nutrition();
    }

    /** The current key and an earlier name of it share a component: the first is gone from the tag, the second brings the value. */
    @Test
    void anEarlierNameReplacesTheComponentTheStackHad() throws Exception {
        ItemStack stack = stack();
        ItemStackNbt.setTag(stack, TagParser.parseCompoundFully("{\"lctest:food\":{nutrition:1,saturation:1f}}"));
        assertEquals(1, nutrition(stack));
        ItemStackNbt.setTag(stack, TagParser.parseCompoundFully("{LCTest_Food:{Points:4,saturation:1f}}"));
        assertEquals(4, nutrition(stack));
        assertEquals(4, ItemStackNbt.getOrCreateTag(stack).getCompoundOrEmpty("lctest:food").getIntOr("nutrition", 0));
    }

    @Test
    void theCurrentKeyWinsOverItsEarlierName() throws Exception {
        for (int before : new int[] {0, 2, 7}) { // no component, the very value of the tag, another one
            ItemStack stack = stack();
            if (before != 0) ItemStackNbt.setTag(stack, TagParser.parseCompoundFully("{\"lctest:food\":{nutrition:" + before + ",saturation:1f}}"));
            ItemStackNbt.setTag(stack, TagParser.parseCompoundFully("{LCTest_Food:{Points:4,saturation:1f},\"lctest:food\":{nutrition:2,saturation:1f}}"));
            assertEquals(2, nutrition(stack));
            ItemStackNbt.setTag(stack, ItemStackNbt.getOrCreateTag(stack).copy());
            assertEquals(2, nutrition(stack));
        }
    }

    /** What the component cannot hold stays in the custom data; it must not hide a component the native mod sets afterwards. */
    @Test
    void aFalseFlagOrUnreadableValueDoesNotHideALaterComponent() {
        ItemStack stack = stack();
        CompoundTag tag = ItemStackNbt.getOrCreateTag(stack);
        tag.putBoolean("lctest:flag", false);
        tag.putString("lctest:sound", "NOT AN ID");
        tag.putString("lctest:rarity", "NO RARITY");
        assertFalse(tag.getBooleanOr("lctest:flag", false));
        assertEquals("NO RARITY", tag.getStringOr("lctest:rarity", ""));
        stack.set(DataComponents.FIRE_RESISTANT, Unit.INSTANCE);
        stack.set(DataComponents.NOTE_BLOCK_SOUND, Identifier.parse("c:d"));
        stack.set(DataComponents.RARITY, Rarity.RARE);
        for (CompoundTag read : new CompoundTag[] {tag, ItemStackNbt.getOrCreateTag(stack), ItemStackNbt.getOrCreateTag(stack).copy()}) {
            assertTrue(read.getBooleanOr("lctest:flag", false));
            assertEquals("c:d", read.getStringOr("lctest:sound", ""));
            assertEquals("RARE", read.getStringOr("lctest:rarity", ""));
        }
        tag.putBoolean("lctest:flag", false);
        assertNull(stack.get(DataComponents.FIRE_RESISTANT));
        assertFalse(tag.getBooleanOr("lctest:flag", false));
    }
}
