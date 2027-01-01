package legacyconnector.v1_12_2.net.minecraft.item;

import legacyconnector.v1_12_2.net.minecraft.client.util.ITooltipFlag;
import legacyconnector.v1_12_2.net.minecraft.creativetab.CreativeTabs;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.util.NonNullList;
import legacyconnector.v1_12_2.net.minecraft.world.World;

/** 1.12.2 enchanted book: the static helpers mods use to read and write the {@code StoredEnchantments} list. */
public class ItemEnchantedBook extends Item {
    /** The stack limit of one is set where the game's own book is made, as 1.12.2 set it at registration: a mod's book has its own. */
    public ItemEnchantedBook() {
    }

    @Override
    public boolean hasEffect(ItemStack stack) {
        return true;
    }

    @Override
    public boolean isEnchantable(ItemStack stack) {
        return false;
    }

    @Override
    public EnumRarity getRarity(ItemStack stack) {
        return getEnchantments(stack).tagCount() == 0 ? super.getRarity(stack) : EnumRarity.UNCOMMON;
    }

    /** One line for each enchantment in it. */
    @Override
    public void addInformation(ItemStack stack, World worldIn, java.util.List<String> tooltip, ITooltipFlag flagIn) {
        super.addInformation(stack, worldIn, tooltip, flagIn);
        NBTTagList stored = getEnchantments(stack);
        for (int i = 0; i < stored.tagCount(); i++) {
            NBTTagCompound e = stored.getCompoundTagAt(i);
            Enchantment enchantment = Enchantment.getEnchantmentByID(e.getShort("id"));
            if (enchantment != null) tooltip.add(enchantment.getTranslatedName(e.getShort("lvl")));
        }
    }

    /** The game's books, not this item: every level in the search tab, else the highest level of the enchantments the tab is for. */
    @Override
    public void getSubItems(CreativeTabs tab, NonNullList<ItemStack> items) {
        Enchantment.getEnchantmentByID(0); // the game's enchantments enter the registry on first asking
        if (tab == CreativeTabs.SEARCH) {
            for (Enchantment enchantment : Enchantment.REGISTRY) {
                if (enchantment.type == null) continue;
                for (int level = enchantment.getMinLevel(); level <= enchantment.getMaxLevel(); level++) {
                    items.add(getEnchantedItemStack(new EnchantmentData(enchantment, level)));
                }
            }
        } else if (tab.getRelevantEnchantmentTypes().length != 0) {
            for (Enchantment enchantment : Enchantment.REGISTRY) {
                if (tab.hasRelevantEnchantmentType(enchantment.type)) {
                    items.add(getEnchantedItemStack(new EnchantmentData(enchantment, enchantment.getMaxLevel())));
                }
            }
        }
    }

    /** The stored enchantments list (compounds of {@code id} and {@code lvl}); empty when the stack has none. */
    public static NBTTagList getEnchantments(ItemStack stack) {
        NBTTagCompound tag = stack.getTagCompound();
        return tag != null ? tag.getTagList("StoredEnchantments", 10) : new NBTTagList();
    }

    /** Stores the enchantment on the book; the same enchantment already stored is raised to the higher level. */
    public static void addEnchantment(ItemStack book, EnchantmentData data) {
        NBTTagList list = getEnchantments(book);
        int id = Enchantment.getEnchantmentID(data.enchantment);
        for (int i = 0; i < list.tagCount(); i++) {
            NBTTagCompound e = list.getCompoundTagAt(i);
            if (e.getShort("id") == id) {
                if (e.getShort("lvl") < data.enchantmentLevel) e.setShort("lvl", (short) data.enchantmentLevel);
                book.setTagInfo("StoredEnchantments", list);
                return;
            }
        }
        NBTTagCompound e = new NBTTagCompound();
        e.setShort("id", (short) id);
        e.setShort("lvl", (short) data.enchantmentLevel);
        list.appendTag(e);
        book.setTagInfo("StoredEnchantments", list);
    }

    /** 1.8, client only: adds a book for every level of the enchantment. */
    public void getAll(Enchantment enchantment, java.util.List<ItemStack> list) {
        for (int level = enchantment.getMinLevel(); level <= enchantment.getMaxLevel(); level++) {
            list.add(getEnchantedItemStack(new EnchantmentData(enchantment, level)));
        }
    }

    /** A book storing the enchantment. */
    public static ItemStack getEnchantedItemStack(EnchantmentData data) {
        return legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentHelper.mcc$enchantedBook(data);
    }
}
