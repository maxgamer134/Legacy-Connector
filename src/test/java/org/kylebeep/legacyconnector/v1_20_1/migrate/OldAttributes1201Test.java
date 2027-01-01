package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import net.minecraft.core.Holder;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.horse.SkeletonHorse;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.EnderMan;
import net.minecraft.world.entity.monster.Zombie;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Step height, falls and jump a mob of an old mod had from its game class, over attributes the mod built itself (the numbers are those of 1.20.1's classes). */
class OldAttributes1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    /** Those of {@code LivingEntity.createLivingAttributes()} asked about here (NeoForge's own are registered in the game only). */
    private static AttributeSupplier.Builder living() {
        return AttributeSupplier.builder().add(Attributes.STEP_HEIGHT).add(Attributes.SAFE_FALL_DISTANCE).add(Attributes.FALL_DAMAGE_MULTIPLIER).add(Attributes.JUMP_STRENGTH);
    }

    /** As the constructor does it: the map is made with the defaults the mob gets. */
    private static <T extends LivingEntity> T of(Class<T> type, AttributeSupplier.Builder attributes, String version) throws ReflectiveOperationException {
        T mob = Allocated.of(type);
        Allocated.set(mob, LivingEntity.class, "attributes", new AttributeMap(OldAttributes1201.defaults(mob, attributes.build(), version)));
        return mob;
    }

    private static double inherited(Class<? extends LivingEntity> type, Holder<Attribute> attribute) throws ReflectiveOperationException {
        return of(type, living(), "1.20.1").getAttributeBaseValue(attribute);
    }

    @Test
    void theClassGivesTheStep() throws Exception {
        assertEquals(1.0D, inherited(SkeletonHorse.class, Attributes.STEP_HEIGHT));
        assertEquals(1.0D, inherited(IronGolem.class, Attributes.STEP_HEIGHT));
        assertEquals(1.0D, inherited(EnderMan.class, Attributes.STEP_HEIGHT));
        assertEquals(0.0D, inherited(ArmorStand.class, Attributes.STEP_HEIGHT));
        assertEquals(0.6D, inherited(Zombie.class, Attributes.STEP_HEIGHT));
    }

    @Test
    void nothingOfItIsSavedOrSent() throws Exception {
        for (Class<? extends LivingEntity> type : java.util.List.of(Zombie.class, SkeletonHorse.class, ArmorStand.class)) {
            AttributeMap map = of(type, living(), "1.20.1").getAttributes();
            assertEquals(0, map.save().size());
            // Apothic Attributes of 1.20.1 fails at a change before the constructor's end, when it has not said yet whose map this is
            assertEquals(0, map.getAttributesToUpdate().size());
            assertEquals(0, map.getAttributesToSync().size());
        }
    }

    /** {@code maxUpStep = 0.6F} in a mod's constructor, after the game's. */
    @Test
    void whatTheModSetsAfterwardsCounts() throws Exception {
        LivingEntity horse = of(SkeletonHorse.class, living(), "1.20.1");
        horse.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(0.6D);
        assertEquals(0.6D, horse.getAttributeBaseValue(Attributes.STEP_HEIGHT));
        assertEquals(1.0D, inherited(SkeletonHorse.class, Attributes.STEP_HEIGHT));
    }

    @Test
    void mobsOfOneKindShareTheirDefaults() throws Exception {
        AttributeSupplier type = living().build();
        LivingEntity horse = Allocated.of(SkeletonHorse.class);
        AttributeSupplier made = OldAttributes1201.defaults(horse, type, "1.20.1");
        assertSame(made, OldAttributes1201.defaults(Allocated.of(SkeletonHorse.class), type, "1.20.1"));
        assertEquals(0.0D, OldAttributes1201.defaults(Allocated.of(ArmorStand.class), type, "1.20.1").getBaseValue(Attributes.STEP_HEIGHT));
        assertSame(type, OldAttributes1201.defaults(Allocated.of(Zombie.class), type, "1.20.1"));
        assertEquals(0.6D, type.getBaseValue(Attributes.STEP_HEIGHT), 1e-6);
        assertNull(OldAttributes1201.defaults(horse, null, "1.20.1")); // a type without attributes fails as it always does
    }

    @Test
    void aHorseAndAFoxFallAsTheyDid() throws Exception {
        assertEquals(6.0D, inherited(SkeletonHorse.class, Attributes.SAFE_FALL_DISTANCE));
        assertEquals(0.5D, inherited(SkeletonHorse.class, Attributes.FALL_DAMAGE_MULTIPLIER));
        assertEquals(5.0D, inherited(Fox.class, Attributes.SAFE_FALL_DISTANCE));
        assertEquals(3.0D, inherited(Zombie.class, Attributes.SAFE_FALL_DISTANCE));
    }

    @Test
    void aMobOfThisVersionKeepsItsOwn() throws Exception {
        LivingEntity horse = of(SkeletonHorse.class, living(), null);
        assertEquals(0.6D, horse.getAttributeBaseValue(Attributes.STEP_HEIGHT), 1e-6);
        assertEquals(1.0F, OldAttributes1201.jump(horse, null, 1.0F, 1.0F));
    }

    @Test
    void attributesTheModLeftOutStayOut() throws Exception {
        LivingEntity horse = of(SkeletonHorse.class, AttributeSupplier.builder(), "1.18.2");
        assertFalse(horse.getAttributes().hasAttribute(Attributes.STEP_HEIGHT));
    }

    @Test
    void theHorsesJumpAttributeIsItsRidersOnly() throws Exception {
        LivingEntity horse = of(SkeletonHorse.class, HolderCompat.add(living(), Attributes.JUMP_STRENGTH.value()), "1.20.1");
        assertEquals(0.7D, horse.getAttributeBaseValue(Attributes.JUMP_STRENGTH));
        assertEquals(0.42F, OldAttributes1201.jump(horse, "1.20.1", 0.7F, 1.0F), 1e-6F);
        assertEquals(0.21F, OldAttributes1201.jump(horse, "1.20.1", 0.35F, 0.5F), 1e-6F); // on honey
    }
}
