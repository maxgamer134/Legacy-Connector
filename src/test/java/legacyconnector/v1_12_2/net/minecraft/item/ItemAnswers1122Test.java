package legacyconnector.v1_12_2.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import legacyconnector.v1_12_2.net.minecraft.entity.passive.HorseArmorType;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks;
import legacyconnector.v1_12_2.net.minecraftforge.common.util.EnumHelper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** Banners, spawn eggs and horse armour, as read from the bytecode of 1.12.2 with Forge's patches. */
class ItemAnswers1122Test {
    @BeforeAll
    static void game() {
        GameForTests.boot();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @Test
    void aBannerHasItsColourAsMetadata() {
        ItemStack red = ItemBanner.makeBanner(EnumDyeColor.RED, null);
        assertSame(Items.BANNER, red.getItem());
        assertEquals(EnumDyeColor.RED.getDyeDamage(), red.getMetadata());
        assertNull(red.getSubCompound("BlockEntityTag"), "a banner without patterns has no tag, so it stacks with the crafted one");
        assertEquals(EnumDyeColor.RED, ItemBanner.getBaseColor(red));
        assertSame(net.minecraft.world.item.Items.RED_BANNER, Stacks1122.toModern(red).getItem());
        assertNull(ItemBanner.makeBanner(EnumDyeColor.RED, new NBTTagList()).getSubCompound("BlockEntityTag"));
    }

    @Test
    void aBannersPatternsAreCopied() {
        var patterns = new NBTTagList();
        var stripe = new NBTTagCompound();
        stripe.setString("Pattern", "bs");
        stripe.setInteger("Color", 4);
        patterns.appendTag(stripe);
        ItemStack banner = ItemBanner.makeBanner(EnumDyeColor.BLUE, patterns);
        patterns.appendTag(stripe.copy());
        NBTTagCompound tag = banner.getSubCompound("BlockEntityTag");
        assertEquals(1, tag.getTagList("Patterns", 10).tagCount());
        assertEquals("bs", tag.getTagList("Patterns", 10).getCompoundTagAt(0).getString("Pattern"));
        assertFalse(tag.hasKey("Base"), "1.12 has no base colour in the tag");
        assertEquals(EnumDyeColor.BLUE, ItemBanner.getBaseColor(banner));
    }

    @Test
    void namingAnEggForgetsTheOldEntity() {
        ItemStack egg = new ItemStack(Items.SPAWN_EGG);
        var old = new NBTTagCompound();
        old.setString("id", "minecraft:sheep");
        old.setInteger("Color", 3);
        var tag = new NBTTagCompound();
        tag.setTag("EntityTag", old);
        tag.setInteger("kept", 1);
        egg.setTagCompound(tag);
        ItemMonsterPlacer.applyEntityIdToItemStack(egg, new ResourceLocation("minecraft", "pig"));
        assertEquals("minecraft:pig", egg.getTagCompound().getCompoundTag("EntityTag").getString("id"));
        assertFalse(egg.getTagCompound().getCompoundTag("EntityTag").hasKey("Color"));
        assertEquals(1, egg.getTagCompound().getInteger("kept"));
        assertEquals(new ResourceLocation("minecraft", "pig"), ItemMonsterPlacer.getNamedIdFrom(egg));
    }

    @Test
    void aShortNameIsWrittenOutWhenRead() {
        ItemStack egg = new ItemStack(Items.SPAWN_EGG);
        var entity = new NBTTagCompound();
        entity.setString("id", "pig");
        var tag = new NBTTagCompound();
        tag.setTag("EntityTag", entity);
        egg.setTagCompound(tag);
        assertEquals(new ResourceLocation("minecraft", "pig"), ItemMonsterPlacer.getNamedIdFrom(egg));
        assertEquals("minecraft:pig", egg.getTagCompound().getCompoundTag("EntityTag").getString("id"));
    }

    @Test
    void onlyAnEntityWithAnEggIsSpawned() {
        // the world is not asked: 1.12 looks the name up among the eggs first
        assertNull(ItemMonsterPlacer.spawnCreature(null, null, 0, 64, 0));
        assertNull(ItemMonsterPlacer.spawnCreature(null, new ResourceLocation("minecraft", "arrow"), 0, 64, 0));
    }

    @Test
    void horseArmour() {
        assertSame(HorseArmorType.IRON, HorseArmorType.getByItem(Items.IRON_HORSE_ARMOR));
        assertSame(HorseArmorType.GOLD, HorseArmorType.getByItemStack(new ItemStack(Items.GOLDEN_HORSE_ARMOR)));
        assertSame(HorseArmorType.DIAMOND, HorseArmorType.getByOrdinal(3));
        assertSame(HorseArmorType.NONE, HorseArmorType.getByItem(Items.APPLE));
        assertTrue(HorseArmorType.isHorseArmor(Items.IRON_HORSE_ARMOR));
        assertFalse(HorseArmorType.isHorseArmor(Items.APPLE));
        assertEquals(5, HorseArmorType.IRON.getProtection());
        assertEquals(7, HorseArmorType.GOLD.getProtection());
        assertEquals(11, HorseArmorType.DIAMOND.getProtection());
        assertEquals("textures/entity/horse/armor/horse_armor_gold.png", HorseArmorType.GOLD.getTextureName());
        assertEquals("goo", HorseArmorType.GOLD.getHash());
        assertNull(HorseArmorType.NONE.getTextureName());
    }

    @Test
    void horseArmourOfAMod() {
        var added = EnumHelper.addHorseArmor("ANSWERS_STEEL", "testmod:textures/steel.png", 9);
        assertEquals("ANSWERS_STEEL", added.name());
        assertEquals("testmod:textures/steel.png", added.getTextureName());
        assertEquals("forge", added.getHash());
        assertEquals(9, added.getProtection());
        assertSame(added, HorseArmorType.getByOrdinal(added.getOrdinal()));
    }

    @Test
    void aStackGoesOnBeingUsedOnlyAsItself() {
        var apple = new ItemStack(Items.APPLE, 2);
        assertTrue(ForgeHooks.canContinueUsing(apple, apple));
        assertFalse(ForgeHooks.canContinueUsing(apple, new ItemStack(Items.APPLE, 2)));
        assertFalse(ForgeHooks.canContinueUsing(ItemStack.EMPTY, apple));
        assertFalse(ForgeHooks.canContinueUsing(apple, ItemStack.EMPTY));
    }
}
