package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityBlaze;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntitySpider;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityWitch;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityBat;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.EntityKinds;

/** What a 1.7.10 mod sets on one of the game's own mobs reaches it, and the getter answers it. */
class VanillaMobSetters1710Test {
    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    /** As a mod's {@code new EntityX(world)} makes it: no level has it yet. */
    private static <T extends net.minecraft.world.entity.Entity> T made(EntityType<T> type) throws ReflectiveOperationException {
        T mob = type.create(BlocksLevel.of(Map.of()).withWorldData());
        EntityKinds.made(mob);
        return mob;
    }

    private static EntityOcelot ocelot() throws ReflectiveOperationException {
        return (EntityOcelot) VanillaMobViews.create(made(EntityType.OCELOT));
    }

    @Test
    void anOcelotWithACatsSkinIsThatCat() throws ReflectiveOperationException {
        var skins = Map.of(1, CatVariant.BLACK, 2, CatVariant.RED, 3, CatVariant.SIAMESE);
        for (var skin : skins.entrySet()) {
            EntityOcelot ocelot = ocelot();
            assertEquals(0, ocelot.getTameSkin());
            ocelot.setTameSkin(skin.getKey());
            assertEquals(skin.getKey(), ocelot.getTameSkin());
            assertTrue(assertInstanceOf(Cat.class, ocelot.mcc$entity).getVariant().is(skin.getValue()));
            var tag = new NBTTagCompound();
            ocelot.writeEntityToNBT(tag);
            assertEquals(skin.getKey(), tag.getInteger("CatType"));
        }
    }

    @Test
    void aTamedOcelotIsACat() throws ReflectiveOperationException {
        String owner = "00000000-0000-0001-0000-000000000002";
        EntityOcelot ocelot = ocelot();
        ocelot.func_152115_b(owner);
        ocelot.setTamed(true);
        assertEquals(0, ocelot.getTameSkin());
        ocelot.setTameSkin(2);
        Cat cat = assertInstanceOf(Cat.class, ocelot.mcc$entity);
        assertTrue(cat.isTame());
        assertEquals(owner, cat.getOwnerUUID().toString());
        assertEquals(2, ocelot.getTameSkin());
        // the game gives it another look later
        cat.setVariant(net.minecraft.core.registries.BuiltInRegistries.CAT_VARIANT.getHolderOrThrow(CatVariant.SIAMESE));
        assertEquals(3, ocelot.getTameSkin());
    }

    /** A skin no cat of the game has is still what the mod set. */
    @Test
    void aNumberWithoutALookIsKept() throws ReflectiveOperationException {
        EntityOcelot ocelot = ocelot();
        ocelot.setTamed(true);
        ocelot.setTameSkin(7);
        assertEquals(7, ocelot.getTameSkin());
        ocelot.setTameSkin(0);
        assertEquals(0, ocelot.getTameSkin());
        assertInstanceOf(Cat.class, ocelot.mcc$entity);
    }

    @Test
    void batsHang() throws ReflectiveOperationException {
        var bat = made(EntityType.BAT);
        var old = (EntityBat) VanillaMobViews.create(bat);
        old.setIsBatHanging(true);
        assertTrue(bat.isResting());
        assertTrue(old.getIsBatHanging());
        bat.setResting(false);
        assertFalse(old.getIsBatHanging());
    }

    @Test
    void blazesBurnSpidersClimbWitchesDrink() throws ReflectiveOperationException {
        var blaze = made(EntityType.BLAZE);
        var oldBlaze = (EntityBlaze) VanillaMobViews.create(blaze);
        oldBlaze.func_70844_e(true);
        assertTrue(blaze.isOnFire());
        assertTrue(oldBlaze.func_70845_n());
        var spider = made(EntityType.SPIDER);
        var oldSpider = (EntitySpider) VanillaMobViews.create(spider);
        oldSpider.setBesideClimbableBlock(true);
        assertTrue(spider.isClimbing());
        assertTrue(oldSpider.isBesideClimbableBlock());
        var witch = made(EntityType.WITCH);
        var oldWitch = (EntityWitch) VanillaMobViews.create(witch);
        oldWitch.setAggressive(true);
        assertTrue(witch.isDrinkingPotion());
        assertTrue(oldWitch.getAggressive());
    }
}
