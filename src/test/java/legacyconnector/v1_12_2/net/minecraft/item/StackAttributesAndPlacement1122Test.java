package legacyconnector.v1_12_2.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.entity.ai.attributes.AttributeModifier;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.inventory.EntityEquipmentSlot;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagString;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What 1.12.2 keeps in a stack's tag: attribute modifiers and the blocks it may be placed on. */
class StackAttributesAndPlacement1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void anAttributeModifierIsAppendedToTheTag() {
        var stack = new ItemStack(Items.APPLE);
        var id = new UUID(7, 8);
        stack.addAttributeModifier("generic.attackDamage", new AttributeModifier(id, "bite", 2.5D, 1), EntityEquipmentSlot.MAINHAND);
        stack.addAttributeModifier("generic.armor", new AttributeModifier(id, "shell", 1.0D, 0), null);

        var list = stack.getTagCompound().getTagList("AttributeModifiers", 10);
        assertEquals(2, list.tagCount());
        var first = list.getCompoundTagAt(0);
        assertEquals("bite", first.getString("Name"));
        assertEquals(2.5D, first.getDouble("Amount"));
        assertEquals(1, first.getInteger("Operation"));
        assertEquals(7L, first.getLong("UUIDMost"));
        assertEquals(8L, first.getLong("UUIDLeast"));
        assertEquals("generic.attackDamage", first.getString("AttributeName"));
        assertEquals("mainhand", first.getString("Slot"));
        assertEquals("generic.armor", list.getCompoundTagAt(1).getString("AttributeName"));
        assertFalse(list.getCompoundTagAt(1).hasKey("Slot"));
    }

    @Test
    void canPlaceOnReadsTheNamedBlocks() {
        var stack = new ItemStack(Items.APPLE);
        assertFalse(stack.canPlaceOn(Blocks.STONE));
        var names = new NBTTagList();
        names.appendTag(new NBTTagString("minecraft:dirt"));
        names.appendTag(new NBTTagString("minecraft:stone"));
        var tag = new NBTTagCompound();
        tag.setTag("CanPlaceOn", names);
        stack.setTagCompound(tag);
        assertFalse(stack.canPlaceOn(Blocks.STONE), "the last answer is kept for the same block, whatever the tag says now");
        assertTrue(stack.canPlaceOn(Blocks.DIRT));
        assertTrue(stack.canPlaceOn(Blocks.STONE));
        assertFalse(stack.canPlaceOn(Blocks.SAND));
        stack.setTagCompound(null);
        assertFalse(stack.canPlaceOn(Blocks.SAND));
        assertFalse(stack.canPlaceOn(Blocks.STONE));
    }
}
