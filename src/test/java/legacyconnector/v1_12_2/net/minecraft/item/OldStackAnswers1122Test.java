package legacyconnector.v1_12_2.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;

/** What Minecraft 1.12.2's own ItemStack and PotionUtils answered to the same calls. */
class OldStackAnswers1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static NBTTagCompound tag(String key, String value) {
        NBTTagCompound tag = new NBTTagCompound();
        tag.setString(key, value);
        return tag;
    }

    private static ItemStack enchanted(Item item) {
        ItemStack stack = new ItemStack(item);
        NBTTagList list = new NBTTagList();
        NBTTagCompound one = new NBTTagCompound();
        one.setShort("id", (short) 16);
        one.setShort("lvl", (short) 1);
        list.appendTag(one);
        stack.setTagInfo("ench", list);
        return stack;
    }

    @Test
    void anEnchantedCommonItemIsRare() {
        assertEquals(EnumRarity.RARE, enchanted(new Item()).getRarity());
        assertEquals(EnumRarity.RARE, enchanted(Items.STICK).getRarity());
        assertEquals(EnumRarity.COMMON, new ItemStack(Items.STICK).getRarity());
    }

    /** An item that answers everything differently from air. */
    private static final class Loud extends Item {
        boolean asked;

        Loud() {
            setMaxStackSize(3);
            setHasSubtypes(true);
        }

        @Override public EnumRarity getRarity(ItemStack stack) { return EnumRarity.EPIC; }
        @Override public boolean hasEffect(ItemStack stack) { return true; }
        @Override public int getMaxItemUseDuration(ItemStack stack) { return 55; }
        @Override public EnumAction getItemUseAction(ItemStack stack) { return EnumAction.BOW; }
        @Override public String getItemStackDisplayName(ItemStack stack) { return "Loud"; }
        @Override public int getDamage(ItemStack stack) { return 9; }
        @Override public int getMetadata(ItemStack stack) { return 9; }
        @Override public void setDamage(ItemStack stack, int damage) { asked = true; }
    }

    @Test
    void aUsedUpStackAnswersAsAir() {
        Loud item = new Loud();
        ItemStack stack = new ItemStack(item, 1, 4);
        stack.setTagCompound(tag("k", "v"));
        assertEquals(EnumRarity.EPIC, stack.getRarity());
        assertTrue(stack.hasTagCompound());
        stack.setCount(0);
        assertFalse(stack.hasTagCompound());
        assertEquals("v", stack.getTagCompound().getString("k"), "the tag itself is still there");
        assertEquals(EnumRarity.COMMON, stack.getRarity());
        assertFalse(stack.hasEffect());
        assertEquals(0, stack.getMaxItemUseDuration());
        assertEquals(EnumAction.NONE, stack.getItemUseAction());
        assertFalse(stack.getHasSubtypes());
        assertEquals(64, stack.getMaxStackSize());
        assertEquals(ItemStack.EMPTY.getDisplayName(), stack.getDisplayName());
        assertFalse(stack.getDisplayName().isEmpty());
        assertNotEquals("Loud", stack.getDisplayName());
        assertEquals(stack.mcc$rawDamage(), stack.getMetadata());
        item.asked = false;
        stack.setItemDamage(6);
        assertFalse(item.asked);
        assertEquals(6, stack.getItemDamage());
        stack.setCount(1);
        assertEquals("Loud", stack.getDisplayName(), "with a count it is what it was");
        assertEquals(3, stack.getMaxStackSize());
    }

    @Test
    void savedDataGivesAStackItsTagOnly() {
        ItemStack stack = new ItemStack(Items.STICK, 5, 2);
        ItemStack other = new ItemStack(Items.APPLE, 9, 3);
        other.setTagCompound(tag("k", "v"));
        stack.deserializeNBT(other.serializeNBT());
        assertSame(Items.STICK, stack.getItem());
        assertEquals(5, stack.getCount());
        assertEquals(2, stack.getItemDamage());
        assertEquals("v", stack.getTagCompound().getString("k"));
        stack.deserializeNBT(new ItemStack(Items.APPLE).serializeNBT());
        assertNull(stack.getTagCompound());
    }

    @Test
    void theDataReachesTheGamesStack() {
        var modern = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK);
        ItemStack view = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.fromModern(modern);
        view.mcc$bind(modern);
        ItemStack other = new ItemStack(Items.APPLE);
        other.setTagCompound(tag("k", "v"));
        view.deserializeNBT(other.serializeNBT());
        assertTrue(modern.is(net.minecraft.world.item.Items.STICK));
        assertEquals("v", modern.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA).copyTag().getString("k"));
    }

    @Test
    void aTranslatableNameIsShown() {
        ItemStack stack = new ItemStack(Items.STICK).setTranslatableName("answers.no.such.key");
        assertEquals("answers.no.such.key", stack.getDisplayName());
        stack.setStackDisplayName("Named");
        assertEquals("Named", stack.getDisplayName());
    }

    private static List<String> lines(PotionEffect... effects) {
        ItemStack stack = new ItemStack(Items.POTIONITEM);
        PotionUtils.appendEffects(stack, List.of(effects));
        List<String> lines = new ArrayList<>();
        PotionUtils.addPotionTooltip(stack, lines, 1.0F);
        return lines;
    }

    @Test
    void potionLinesHaveTheirColours() {
        List<String> none = lines();
        assertEquals(1, none.size());
        assertTrue(none.get(0).startsWith("\u00a77"), none.get(0));
        List<String> poison = lines(new PotionEffect(MobEffects.POISON, 200, 1));
        assertEquals(1, poison.size());
        assertTrue(poison.get(0).startsWith("\u00a7c") && poison.get(0).endsWith(" (0:10)"), poison.get(0));
        List<String> speed = lines(new PotionEffect(MobEffects.SPEED, 200, 1));
        assertEquals(4, speed.size(), speed.toString());
        assertTrue(speed.get(0).startsWith("\u00a79"), speed.get(0));
        assertEquals("", speed.get(1));
        assertTrue(speed.get(2).startsWith("\u00a75"), speed.get(2));
        assertTrue(speed.get(3).startsWith("\u00a79") && speed.get(3).contains("40"), speed.get(3));
        assertTrue(lines(new PotionEffect(MobEffects.SLOWNESS, 200, 0)).get(3).startsWith("\u00a7c"));
    }
}
