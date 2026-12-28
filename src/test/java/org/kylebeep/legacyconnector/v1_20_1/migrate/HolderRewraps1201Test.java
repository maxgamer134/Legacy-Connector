package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.crafting.CraftingBookCategory;
import net.minecraft.world.item.crafting.RecipeHolder;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/**
 * The rewrap helpers of the values 1.21.1 passes as holders (row flags rewrap<p> of mixin-targets.tsv): a {@code @ModifyVariable} at the head of a
 * 1.20.1 effect, recipe or enchantment map parameter replaces the holder the call goes on with, and an unchanged value keeps the call's own holder.
 */
class HolderRewraps1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @Test
    void aReplacedEffectGoesOnAsItsRegistryHolder() {
        Holder<MobEffect> speed = MobEffects.MOVEMENT_SPEED;
        assertSame(speed, MixinTargetCompat.withEffect(speed, MixinTargetCompat.effectOf(speed)), "unchanged: the call's holder");
        Holder<MobEffect> slow = MixinTargetCompat.withEffect(speed, MobEffects.MOVEMENT_SLOWDOWN.value());
        assertSame(MobEffects.MOVEMENT_SLOWDOWN.value(), slow.value());
        assertTrue(slow.unwrapKey().isPresent(), "the registered holder, not a direct one");
    }

    @Test
    void aReplacedRecipeKeepsTheCallsIdWhenItCarriesNone() {
        ShapelessRecipe a = new ShapelessRecipe("", CraftingBookCategory.MISC, net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.core.NonNullList.create());
        ShapelessRecipe b = new ShapelessRecipe("", CraftingBookCategory.MISC, net.minecraft.world.item.ItemStack.EMPTY, net.minecraft.core.NonNullList.create());
        RecipeHolder<ShapelessRecipe> holder = new RecipeHolder<>(Identifier.fromNamespaceAndPath("test", "a"), a);
        assertSame(holder, MixinTargetCompat.withRecipe(holder, a), "unchanged: the call's holder");
        RecipeHolder<?> swapped = MixinTargetCompat.withRecipe(holder, b);
        assertSame(b, swapped.value());
        assertEquals(holder.id(), swapped.id());
    }

    @Test
    void anAnsweredEnchantmentMapReplacesTheStacksEnchantments() {
        assertSame(ItemEnchantments.EMPTY, MixinTargetCompat.withEnchantmentMap(ItemEnchantments.EMPTY, null), "no answer: the call's own");
        ItemEnchantments hidden = ItemEnchantments.EMPTY.withTooltip(false);
        ItemEnchantments answered = MixinTargetCompat.withEnchantmentMap(hidden, Map.of());
        assertTrue(answered.isEmpty());
        assertEquals(hidden, answered, "the tooltip flag stays");
    }
}
