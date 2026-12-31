package legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.brewing;

import legacyconnector.v1_12_2.mezz.jei.api.ISubtypeRegistry;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionUtils;

/** JEI 4 (1.12.2): potions and tipped arrows differ by their potion and its effects. */
public class PotionSubtypeInterpreter implements ISubtypeRegistry.ISubtypeInterpreter {
    public static final PotionSubtypeInterpreter INSTANCE = new PotionSubtypeInterpreter();

    private PotionSubtypeInterpreter() {}

    @Override
    public String apply(ItemStack itemStack) {
        if (!itemStack.hasTagCompound()) return NONE;
        StringBuilder out = new StringBuilder(PotionUtils.getPotionFromItem(itemStack).getNamePrefixed(""));
        for (PotionEffect effect : PotionUtils.getEffectsFromStack(itemStack)) out.append(';').append(effect);
        return out.toString();
    }
}
