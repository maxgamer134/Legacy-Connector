package legacyconnector.v1_20_1.net.minecraftforge.common;

import java.util.function.Supplier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Tier;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;

/**
 * Forge 1.20.1's {@code ForgeTier}. 1.21.1 tiers list the blocks they cannot mine ({@code getIncorrectBlocksForDrops}) instead of a harvest level and a
 * place in {@link TierSortingRegistry}: a tag of the tier's own, filled from that place or, for a tier outside the order, from its level.
 */
public class ForgeTier implements Tier {
    private final int level;
    private final int uses;
    private final float speed;
    private final float damage;
    private final int enchantmentValue;
    private final TagKey<Block> tag;
    private final Supplier<Ingredient> repairIngredient;

    public ForgeTier(int level, int uses, float speed, float damage, int enchantmentValue, TagKey<Block> tag, Supplier<Ingredient> repairIngredient) {
        this.level = level;
        this.uses = uses;
        this.speed = speed;
        this.damage = damage;
        this.enchantmentValue = enchantmentValue;
        this.tag = tag;
        this.repairIngredient = repairIngredient;
    }

    /** Forge 37 (1.17.1): the tag was a {@code Tag}; a named one is the tag key of its name. */
    public ForgeTier(int level, int uses, float speed, float damage, int enchantmentValue, org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171<Block> tag,
            Supplier<Ingredient> repairIngredient) {
        this(level, uses, speed, damage, enchantmentValue, tag instanceof org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171.Named<Block> named
                ? TagKey.create(net.minecraft.core.registries.Registries.BLOCK, named.getName()) : null, repairIngredient);
    }

    @Override
    public int getUses() {
        return uses;
    }

    @Override
    public float getSpeed() {
        return speed;
    }

    @Override
    public float getAttackDamageBonus() {
        return damage;
    }

    @Override
    public TagKey<Block> getIncorrectBlocksForDrops() {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.TierTags1201.incorrectFor(this, getLevel());
    }

    @Override
    public int getEnchantmentValue() {
        return enchantmentValue;
    }

    @Override
    public Ingredient getRepairIngredient() {
        return repairIngredient.get();
    }

    public int getLevel() {
        return level;
    }

    public TagKey<Block> getTag() {
        return tag;
    }

    @Override
    public String toString() {
        return "ForgeTier[level=" + level + ", uses=" + uses + ", speed=" + speed + ", attackDamageBonus=" + damage + ", enchantmentValue=" + enchantmentValue
                + ", tag=" + tag + ", repairIngredient=" + repairIngredient + ']';
    }
}
