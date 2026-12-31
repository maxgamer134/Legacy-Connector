package legacyconnector.v1_12_2.net.minecraft.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.init.Enchantments;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.world.level.LevelAccessor;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import testmod1122.VanillaSubclasses1122;

/** A mod's fish, dye and enchanted book answer what ItemFishFood, ItemDye and ItemEnchantedBook of 1.12.2 answer. */
class VanillaSubclassItems1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static final class Air extends World {
        Air() {
            super((LevelAccessor) null);
        }
    }

    private static final class Eater extends EntityPlayer {
        List<PotionEffect> effects;

        Eater() {
            super(null, null);
        }

        @Override
        public void addPotionEffect(PotionEffect effect) {
            effects.add(effect);
        }
    }

    private static List<PotionEffect> eat(ItemFood fish, int meta) {
        Eater eater = new Eater();
        eater.effects = new ArrayList<>();
        fish.mcc$onFoodEaten(new ItemStack(fish, 1, meta), new Air(), eater);
        return eater.effects;
    }

    private static NonNullList<ItemStack> listed(Item item, CreativeTabs tab) {
        NonNullList<ItemStack> list = NonNullList.create();
        item.getSubItems(tab, list);
        return list;
    }

    @Test
    void aPufferfishOfAModPoisonsAsVanillasDoes() {
        ItemFishFood fish = new VanillaSubclasses1122.Fish(false);
        List<PotionEffect> effects = eat(fish, 3);
        assertEquals(3, effects.size());
        assertSame(MobEffects.POISON, effects.get(0).getPotion());
        assertEquals(1200, effects.get(0).getDuration());
        assertEquals(3, effects.get(0).getAmplifier());
        assertSame(MobEffects.HUNGER, effects.get(1).getPotion());
        assertEquals(300, effects.get(1).getDuration());
        assertEquals(2, effects.get(1).getAmplifier());
        assertSame(MobEffects.NAUSEA, effects.get(2).getPotion());
        assertEquals(300, effects.get(2).getDuration());
        assertEquals(1, effects.get(2).getAmplifier());
        assertTrue(eat(fish, 0).isEmpty());
    }

    @Test
    void aModsFishListsAndNamesItsKinds() {
        ItemFishFood raw = new VanillaSubclasses1122.Fish(false);
        ItemFishFood cooked = new VanillaSubclasses1122.Fish(true);
        assertEquals(4, listed(raw, CreativeTabs.FOOD).size());
        assertEquals(2, listed(cooked, CreativeTabs.FOOD).size());
        assertEquals("item.trout.pufferfish.raw", raw.getTranslationKey(new ItemStack(raw, 1, 3)));
        assertEquals("item.trout.salmon.cooked", cooked.getTranslationKey(new ItemStack(cooked, 1, 1)));
        assertEquals("item.trout.clownfish.raw", cooked.getTranslationKey(new ItemStack(cooked, 1, 2)));
        assertEquals("item.fish.pufferfish.raw", Items.FISH.getTranslationKey(new ItemStack(Items.FISH, 1, 3)));
    }

    @Test
    void aModsDyeListsAndNamesTheSixteenColours() {
        ItemDye dye = new VanillaSubclasses1122.Dye();
        assertEquals(16, listed(dye, CreativeTabs.MATERIALS).size());
        assertEquals("item.tint.black", dye.getTranslationKey(new ItemStack(dye, 1, 0)));
        assertEquals("item.tint.silver", dye.getTranslationKey(new ItemStack(dye, 1, 7)));
    }

    private static ItemStack sharpened(Item book) {
        ItemStack stack = new ItemStack(book);
        ItemEnchantedBook.addEnchantment(stack, new EnchantmentData(Enchantments.SHARPNESS, 5));
        return stack;
    }

    @Test
    void aModsBookBehavesAsABook() {
        Item book = new VanillaSubclasses1122.Book();
        ItemStack stack = sharpened(book);
        assertTrue(book.hasEffect(stack));
        assertFalse(book.isEnchantable(stack));
        assertSame(EnumRarity.UNCOMMON, book.getRarity(stack));
        assertSame(EnumRarity.COMMON, book.getRarity(new ItemStack(book)));
        // the stack limit of one was the game's own book's alone
        assertEquals(64, new ItemStack(book).getMaxStackSize());
        assertEquals(1, new ItemStack(Items.ENCHANTED_BOOK).getMaxStackSize());
    }

    @Test
    void aBooksTooltipNamesEachStoredEnchantmentOnce() {
        for (Item book : new Item[] {new VanillaSubclasses1122.Book(), Items.ENCHANTED_BOOK}) {
            List<String> lines = sharpened(book).getTooltip(null, ITooltipFlag.TooltipFlags.NORMAL);
            assertEquals(2, lines.size(), lines.toString());
            assertEquals(Enchantments.SHARPNESS.getTranslatedName(5), lines.get(1));
        }
    }

    private static List<Integer> levels(List<ItemStack> books, Enchantment enchantment) {
        List<Integer> levels = new ArrayList<>();
        for (ItemStack book : books) {
            assertSame(Items.ENCHANTED_BOOK, book.getItem());
            var stored = ItemEnchantedBook.getEnchantments(book).getCompoundTagAt(0);
            if (stored.getShort("id") == Enchantment.getEnchantmentID(enchantment)) levels.add((int) stored.getShort("lvl"));
        }
        return levels;
    }

    @Test
    void aModsBookListsTheGamesBooks() {
        Item book = new VanillaSubclasses1122.Book();
        assertEquals(List.of(1, 2, 3, 4, 5), levels(listed(book, CreativeTabs.SEARCH), Enchantments.SHARPNESS));
        assertEquals(List.of(5), levels(listed(book, CreativeTabs.TOOLS), Enchantments.EFFICIENCY));
        assertTrue(listed(book, CreativeTabs.MATERIALS).isEmpty());
    }
}
