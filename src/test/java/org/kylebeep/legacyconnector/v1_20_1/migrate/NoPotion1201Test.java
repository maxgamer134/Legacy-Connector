package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.AreaEffectCloud;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.alchemy.Potions;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_16_5.migrate.EntityAi1165;

/** Where up to 1.20.1 an absent or unknown potion was the empty one, the layer answers what {@code Potions.EMPTY} is for a legacy mod, never null. */
class NoPotion1201Test {
    private static Potion none;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        none = LegacyPotionUtils.empty();
    }

    @Test
    void aNameNoPotionHas() {
        for (String name : new String[] {"", "empty", "minecraft:empty", "lctest:none", "Not A Name", null}) assertSame(none, MiddleCompat.potionByName(name), String.valueOf(name));
        assertEquals(0, MiddleCompat.potionByName(new CompoundTag().getString("potion")).getEffects().size());
        assertSame(Potions.HEALING.value(), MiddleCompat.potionByName("healing"));
        assertSame(Potions.HEALING.value(), MiddleCompat.potionByName("minecraft:healing"));
    }

    @Test
    void aStackOrTagWithoutOne() {
        assertSame(none, LegacyPotionUtils.getPotion(new ItemStack(Items.POTION)));
        assertSame(none, LegacyPotionUtils.getPotion(new CompoundTag()));
        assertSame(none, LegacyPotionUtils.getPotion((CompoundTag) null));
    }

    @Test
    void noPotionIsNotWater() {
        ItemStack water = PotionContents.createItemStack(Items.POTION, Potions.WATER), stone = new ItemStack(Items.STONE);
        assertSame(Potions.WATER.value(), LegacyPotionUtils.getPotion(water));
        assertNotSame(LegacyPotionUtils.getPotion(stone), LegacyPotionUtils.getPotion(water));
        // given none, a bottle is one without a potion again and can be saved
        LegacyPotionUtils.setPotion(water, none);
        assertSame(none, LegacyPotionUtils.getPotion(water));
        assertSame(none, LegacyPotionUtils.getPotion(ItemStackNbt.of(ItemStackNbt.save(water, new CompoundTag()))));
        assertEquals("item.minecraft.potion.effect.empty", MiddleCompat.potionName(none, "item.minecraft.potion.effect."));
        assertEquals(ResourceLocation.parse("empty"), ((net.minecraft.core.DefaultedRegistry) RoundCompat.defaulted(BuiltInRegistries.POTION)).getKey(none));
        assertSame(Potions.WATER, HolderCompat.holder(none));
    }

    @Test
    void effectsOfItsOwnAreAdded() {
        ItemStack stack = new ItemStack(Items.POTION);
        var speed = new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED, 20);
        var luck = new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.LUCK, 20);
        LegacyPotionUtils.setCustomEffects(stack, java.util.List.of(speed));
        LegacyPotionUtils.setCustomEffects(stack, java.util.List.of(luck));
        LegacyPotionUtils.setCustomEffects(stack, java.util.List.of());
        assertEquals(java.util.List.of(speed, luck), LegacyPotionUtils.getCustomEffects(stack));
    }

    @Test
    void theRegistryInItsOldType() {
        assertSame(none, RoundCompat.defaulted(BuiltInRegistries.POTION).get(ResourceLocation.parse("lctest:none")));
    }

    @Test
    void anArrowAndACloudWithoutOne() throws Exception {
        Arrow arrow = bare(Arrow.class);
        AreaEffectCloud cloud = bare(AreaEffectCloud.class);
        var contents = AreaEffectCloud.class.getDeclaredField("potionContents");
        contents.setAccessible(true);
        contents.set(cloud, PotionContents.EMPTY);
        assertSame(none, GapCompat.cloudGetPotion(cloud));
        contents.set(cloud, new PotionContents(Potions.HEALING));
        assertSame(Potions.HEALING.value(), GapCompat.cloudGetPotion(cloud));
        var pickup = net.minecraft.world.entity.projectile.AbstractArrow.class.getDeclaredField("pickupItemStack");
        pickup.setAccessible(true);
        pickup.set(arrow, new ItemStack(Items.ARROW));
        assertSame(none, EntityAi1165.arrowPotion(arrow));
    }

    /** An entity without a level: only the field the question reads is set. */
    private static <T> T bare(Class<T> type) throws Exception {
        var unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        unsafe.setAccessible(true);
        return type.cast(((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(type));
    }
}
