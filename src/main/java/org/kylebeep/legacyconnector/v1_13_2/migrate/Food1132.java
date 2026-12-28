package org.kylebeep.legacyconnector.v1_13_2.migrate;

import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * 1.13's {@code ItemFood}, a class mods extend; 1.14 made food a property of any item. Its methods keep their 1.13 ids (no later name exists) and are asked for
 * each stack, as 1.13 did.
 */
public class Food1132 extends Item {
    private final int healAmount;
    private final float saturation;
    private final boolean meat;
    private boolean alwaysEdible;
    private MobEffectInstance effect;
    private float effectProbability;

    public Food1132(int healAmount, float saturation, boolean meat, Item.Properties properties) {
        super(properties.food(flagged(new FoodProperties.Builder().nutrition(healAmount).saturationModifier(saturation), meat)));
        this.healAmount = healAmount;
        this.saturation = saturation;
        this.meat = meat;
    }

    private static FoodProperties flagged(FoodProperties.Builder food, boolean meat) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.FoodMeat1201.build(
                meat ? org.kylebeep.legacyconnector.v1_20_1.migrate.FoodMeat1201.meat(food) : food);
    }

    /** {@code getHealAmount(stack)}. */
    public int func_150905_g(ItemStack stack) {
        return healAmount;
    }

    /** {@code getSaturationModifier(stack)}. */
    public float func_150906_h(ItemStack stack) {
        return saturation;
    }

    /** {@code isMeat()}. */
    public boolean func_77845_h() {
        return meat;
    }

    /** {@code setAlwaysEdible()}. */
    public Food1132 func_77848_i() {
        alwaysEdible = true;
        return this;
    }

    /** {@code setPotionEffect(effect, probability)}. */
    public Food1132 func_185070_a(MobEffectInstance effect, float probability) {
        this.effect = effect;
        this.effectProbability = probability;
        return this;
    }

    /** {@code onFoodEaten(stack, world, player)}. */
    protected void func_77849_c(ItemStack stack, Level level, Player player) {
        if (!level.isClientSide() && effect != null && level.getRandom().nextFloat() < effectProbability) player.addEffect(new MobEffectInstance(effect));
    }

    @Override
    public FoodProperties getFoodProperties(ItemStack stack, LivingEntity entity) {
        FoodProperties.Builder food = new FoodProperties.Builder().nutrition(func_150905_g(stack)).saturationModifier(func_150906_h(stack));
        return flagged(alwaysEdible ? food.alwaysEdible() : food, meat);
    }

    @Override
    public ItemStack finishUsingItem(ItemStack stack, Level level, LivingEntity entity) {
        if (entity instanceof Player player) func_77849_c(stack, level, player);
        return super.finishUsingItem(stack, level, entity);
    }

    /** {@code foodStats.addStats(food, stack)}. */
    public static void addStats(net.minecraft.world.food.FoodData stats, Food1132 food, ItemStack stack) {
        stats.eat(food.func_150905_g(stack), food.func_150906_h(stack));
    }
}
