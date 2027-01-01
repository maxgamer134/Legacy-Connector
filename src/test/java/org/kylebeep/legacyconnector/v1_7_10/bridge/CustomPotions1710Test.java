package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_7_10.net.minecraft.init.Items;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.world.item.alchemy.PotionContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;

/** Potions a 1.7.10 mod makes from a damage value and gives {@code CustomPotionEffects} (Roguelike Dungeons' mixtures, #124). */
class CustomPotions1710Test {
    /** The potions Roguelike Dungeons starts from: regeneration, swiftness, fire resistance, poison, healing, weakness, strength, slowness, harming. */
    private static final int[] BOTTLES = {1, 2, 3, 4, 5, 8, 9, 10, 12};
    private static final int[] KINDS = {8192, 8192 | 32, 8192 | 64, 16384, 16384 | 32, 16384 | 64};

    @BeforeAll
    static void bootstrap() throws Exception {
        EnchantmentRules1710Test.bootstrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    @BeforeEach
    void enterWorld() {
        new EnchantmentWorld("minecraft:mending").join();
    }

    @AfterEach
    void leaveWorld() {
        EnchantmentWorld.leave();
    }

    /** Ender Zoo's withering dust: no {@code setPotionEffect}, only the method, and its witch brews with what says it is an ingredient. */
    private static final class Dust extends legacyconnector.v1_7_10.net.minecraft.item.Item {
        @Override
        public String getPotionEffect(ItemStack stack) {
            return "+0+1-2+3&4-4+13";
        }
    }

    @Test
    void anItemThatAnswersWithAnEffectIsAnIngredient() {
        var dust = new Dust();
        assertTrue(dust.isPotionIngredient(null));
        assertFalse(new legacyconnector.v1_7_10.net.minecraft.item.Item().isPotionIngredient(null));
        assertTrue(Items.spider_eye.isPotionIngredient(new ItemStack(Items.spider_eye)));
        int wither = legacyconnector.v1_7_10.net.minecraft.potion.Potion.wither.getId();
        PotionHelper.potionRequirements.put(wither, "0 & 1 & !2 & 3 & 0+6");
        try {
            int splash = PotionHelper.applyIngredient(PotionHelper.applyIngredient(16, dust.getPotionEffect(null)), PotionHelper.gunpowderEffect);
            List<?> effects = PotionHelper.getPotionEffects(splash, false);
            assertEquals(1, effects.size());
            assertEquals(wither, ((PotionEffect) effects.get(0)).getPotionID());
        } finally {
            PotionHelper.potionRequirements.remove(wither);
        }
    }

    /** As Roguelike Dungeons does it. */
    private static void add(ItemStack potion, int id, int amplifier, int duration) {
        NBTTagCompound tag = potion.getTagCompound();
        if (tag == null) potion.setTagCompound(tag = new NBTTagCompound());
        NBTTagList effects = tag.getTagList("CustomPotionEffects", 10);
        NBTTagCompound effect = new NBTTagCompound();
        effect.setByte("Id", (byte) id);
        effect.setByte("Amplifier", (byte) amplifier);
        effect.setInteger("Duration", duration);
        effect.setBoolean("Ambient", true);
        effects.appendTag(effect);
        tag.setTag("CustomPotionEffects", effects);
        potion.setTagCompound(tag);
    }

    private static List<String> drunk(ItemStack potion) {
        List<String> out = new ArrayList<>();
        for (var e : contents(potion).getAllEffects()) out.add(PotionBridge.idOf(e.getEffect()) + ":" + e.getAmplifier() + ":" + e.getDuration());
        return out;
    }

    private static PotionContents contents(ItemStack potion) {
        return potion.mcc$modern().get(DataComponents.POTION_CONTENTS);
    }

    private static String name(ItemStack potion) {
        var name = (TranslatableContents) potion.mcc$modern().getHoverName().getContents();
        return name.getArgs().length == 0 ? name.getKey() : name.getKey() + " " + name.getArgs()[0];
    }

    @Test
    void ownEffectsReplaceTheBottles() {
        for (int bottle : BOTTLES) {
            for (int kind : KINDS) {
                int damage = bottle | kind;
                ItemStack potion = new ItemStack(Items.potionitem, 1, damage), plain = potion.copy();
                add(potion, 10, 2, 200);
                add(potion, 4, 1, 300);
                assertEquals(List.of("10:2:200", "4:1:300"), drunk(potion), "damage " + damage);
                assertEquals(plain.getItemDamage(), potion.getItemDamage()); // the same number as without effects of its own
                assertEquals(0xFF000000 | PotionHelper.func_77915_a(damage, false), contents(potion).getColor(), "the liquid of damage " + damage);
                assertEquals((damage & 16384) != 0 ? "item.minecraft.splash_potion.effect.regeneration" : "item.minecraft.potion.effect.regeneration", name(potion));

                NBTTagCompound saved = potion.writeToNBT(new NBTTagCompound());
                assertFalse(saved.toString().contains("legacyconnector"), saved.toString());
                ItemStack loaded = ItemStack.loadItemStackFromNBT(saved);
                assertTrue(ItemStack.areItemStacksEqual(potion, loaded), "damage " + damage);
                assertEquals(drunk(potion), drunk(loaded));

                potion.setTagCompound(null);
                assertEquals(plain.getItemDamage(), potion.getItemDamage());
                assertEquals(plain.mcc$modern().getComponents(), potion.mcc$modern().getComponents(), "damage " + damage);
            }
        }
    }

    /** brewPotions of 1.7.10 only sets the damage: the tag, and with it the effects and the name a player gave, stays. */
    @Test
    void gunpowderKeepsTheEffects() {
        var gunpowder = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GUNPOWDER);
        for (int bottle : BOTTLES) {
            for (int kind : new int[] {8192, 8192 | 32, 8192 | 64}) {
                int damage = bottle | kind;
                ItemStack potion = new ItemStack(Items.potionitem, 1, damage);
                add(potion, 10, 2, 200);
                potion.setStackDisplayName("Mixture");
                var before = potion.mcc$modern().copy();
                var thrown = Brewing1710.brew(potion.mcc$modern(), gunpowder);
                assertTrue(thrown.is(net.minecraft.world.item.Items.SPLASH_POTION), "damage " + damage + " gives " + thrown);
                ItemStack splash = ItemStack.mcc$wrap(thrown);
                assertEquals(List.of("10:2:200"), drunk(splash), "damage " + damage);
                assertEquals("Mixture", splash.getDisplayName());
                assertEquals(potion.getTagCompound(), splash.getTagCompound(), "damage " + damage);
                assertEquals(new ItemStack(Items.potionitem, 1, damage & ~8192 | 16384).getItemDamage(), splash.getItemDamage(), "damage " + damage);
                assertTrue(net.minecraft.world.item.ItemStack.matches(before, potion.mcc$modern()), "the bottle in the stand is not changed by asking");
            }
        }
    }

    @Test
    void setItemDamageKeepsTheTag() {
        ItemStack potion = new ItemStack(Items.potionitem, 1, 8193);
        add(potion, 4, 0, 200);
        potion.setItemDamage(8201);
        assertEquals(8201, potion.getItemDamage());
        assertEquals(List.of("4:0:200"), drunk(potion));
        ItemStack named = new ItemStack(Items.potionitem, 1, 8193);
        named.setStackDisplayName("Mine");
        named.setItemDamage(16388);
        assertEquals("Mine", named.getDisplayName());
        assertEquals(new ItemStack(Items.potionitem, 1, 16388).getItemDamage(), named.getItemDamage());
    }

    /** TileEntityBrewingStand of 1.7.10: the effects change and stay, or the potion becomes one to throw. */
    @Test
    void whatTheStandBrews() {
        assertTrue(Brewing1710.brews(0, 16), "water to awkward");
        assertTrue(Brewing1710.brews(16, 8193), "awkward to regeneration");
        assertTrue(Brewing1710.brews(8197, 16389), "healing to throw heals as much");
        assertFalse(Brewing1710.brews(8193, 8193));
        assertFalse(Brewing1710.brews(8193, 16), "the effect would go away");
        assertFalse(Brewing1710.brews(16, 32), "awkward to thick: neither has an effect");
    }

    @Test
    void namedAfterTheFirstEffectAsIn1710() {
        ItemStack dull = new ItemStack(Items.potionitem, 1, 8201), decay = new ItemStack(Items.potionitem, 1, 16388);
        add(dull, 4, 0, 200);
        add(decay, 20, 0, 200);
        assertEquals("legacyconnector.potion_of Dullness", name(dull));
        assertEquals("legacyconnector.splash_potion_of Decay", name(decay));
        ItemStack water = new ItemStack(Items.potionitem, 1, 0);
        add(water, 4, 0, 200);
        assertEquals("item.minecraft.potion.effect.water", name(water));
        assertEquals(List.of("4:0:200"), drunk(water));
        assertEquals(0, water.getItemDamage());
    }

    @Test
    void bottleWithoutOwnEffectsHasThoseOfItsDamage() {
        for (int bottle : BOTTLES) {
            for (int kind : KINDS) {
                int damage = bottle | kind;
                List<String> old = new ArrayList<>();
                for (Object o : PotionHelper.getPotionEffects(damage, (damage & 16384) != 0)) {
                    PotionEffect e = (PotionEffect) o;
                    old.add(e.getPotionID() + ":" + e.getAmplifier());
                }
                ItemStack potion = new ItemStack(Items.potionitem, 1, damage);
                // the game's own potion of that kind: its long regeneration is 1:30, in 1.7.10 it was 2:00
                assertEquals(old, drunk(potion).stream().map(e -> e.substring(0, e.lastIndexOf(':'))).toList(), "damage " + damage);
                assertFalse(name(potion).endsWith(".empty"), "damage " + damage + " is an uncraftable potion");
            }
        }
    }

    /** An effect with its id in EndlessIDs' own number, as a pack with it saved the bottle. */
    @Test
    void anEffectWithAWideIdIsThatEffect() {
        ItemStack potion = new ItemStack(Items.potionitem, 1, 8193);
        NBTTagCompound effect = new NBTTagCompound();
        effect.setInteger("IdExtended", legacyconnector.v1_7_10.net.minecraft.potion.Potion.poison.getId());
        effect.setByte("Id", (byte) -1);
        effect.setByte("Amplifier", (byte) 1);
        effect.setInteger("Duration", 300);
        effect.setBoolean("Ambient", false);
        NBTTagList wide = new NBTTagList();
        wide.appendTag(effect);
        NBTTagCompound whole = new NBTTagCompound();
        whole.setTag("CustomPotionEffects", wide);
        potion.setTagCompound(whole);
        assertTrue(drunk(potion).contains("19:1:300"), drunk(potion).toString());
    }
}
