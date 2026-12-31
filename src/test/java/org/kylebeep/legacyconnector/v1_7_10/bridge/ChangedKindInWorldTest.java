package org.kylebeep.legacyconnector.v1_7_10.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import java.util.Queue;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityOcelot;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Cat;
import net.minecraft.world.entity.animal.CatVariant;
import net.minecraft.world.entity.animal.Ocelot;
import net.minecraft.world.entity.item.ItemEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** An animal of the world whose kind a mod changes stayed the same animal in 1.7.10: {@code setTamed} and {@code setTameSkin} wrote its data watcher. */
class ChangedKindInWorldTest {
    private BlocksLevel level;

    @BeforeAll
    static void game() {
        GameForTests.living();
    }

    @BeforeEach
    void level() throws ReflectiveOperationException {
        level = BlocksLevel.of(Map.of()).withWorldData().withServer();
    }

    private <T extends Mob> T inWorld(EntityType<T> type) {
        T mob = type.create(level);
        level.addFreshEntity(mob);
        mob.onAddedToLevel();
        return mob;
    }

    private static EntityOcelot view(Ocelot ocelot) {
        return (EntityOcelot) VanillaMobViews.create(ocelot);
    }

    @Test
    void theCatIsStillOnTheLead() {
        Ocelot ocelot = inWorld(EntityType.OCELOT);
        var holder = inWorld(EntityType.PIG);
        ocelot.setLeashedTo(holder, false);
        EntityOcelot view = view(ocelot);
        view.setTamed(true);
        Cat cat = assertInstanceOf(Cat.class, view.mcc$entity);
        assertTrue(level.added.contains(cat) && ocelot.isRemoved());
        assertSame(holder, cat.getLeashHolder());
        assertNull(ocelot.getLeashHolder());
        assertTrue(level.added.stream().noneMatch(e -> e instanceof ItemEntity), "no lead lies there");
    }

    @Test
    void itHasWhatWasSavedWithTheOcelot() {
        Ocelot ocelot = inWorld(EntityType.OCELOT);
        ocelot.getPersistentData().putInt("a_mods_number", 5);
        ocelot.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 200, 1));
        ocelot.getAttribute(Attributes.MAX_HEALTH).addPermanentModifier(new AttributeModifier(ResourceLocation.fromNamespaceAndPath("test", "tough"), 6, AttributeModifier.Operation.ADD_VALUE));
        ocelot.setHealth(13);
        var speed = ocelot.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers();
        assertEquals(1, speed.size());
        var uuid = ocelot.getUUID();
        EntityOcelot view = view(ocelot);
        view.setTameSkin(3);
        Cat cat = assertInstanceOf(Cat.class, view.mcc$entity);
        assertEquals(5, cat.getPersistentData().getInt("a_mods_number"));
        assertEquals(1, cat.getEffect(MobEffects.MOVEMENT_SPEED).getAmplifier());
        assertEquals(speed, cat.getAttribute(Attributes.MOVEMENT_SPEED).getModifiers());
        assertEquals(16, cat.getMaxHealth());
        assertEquals(13, cat.getHealth());
        assertEquals(uuid, cat.getUUID());
        assertEquals(3, view.getTameSkin());
    }

    @Test
    void itCarriesAndRidesOn() {
        Ocelot ocelot = inWorld(EntityType.OCELOT);
        Mob rider = inWorld(EntityType.CHICKEN), mount = inWorld(EntityType.PIG);
        assertTrue(ocelot.startRiding(mount, true) && rider.startRiding(ocelot, true));
        EntityOcelot view = view(ocelot);
        view.setTamed(true);
        assertSame(view.mcc$entity, rider.getVehicle());
        assertSame(mount, view.mcc$entity.getVehicle());
    }

    /** Runs what waits for the end of the tick; the level has the animal by then. */
    private void tickEnds(Mob mob) throws ReflectiveOperationException {
        mob.onAddedToLevel();
        var field = net.minecraft.util.thread.BlockableEventLoop.class.getDeclaredField("pendingRunnables");
        field.setAccessible(true);
        var tasks = (Queue<?>) field.get(level.getServer());
        assertFalse(tasks.isEmpty());
        for (Object task; (task = tasks.poll()) != null; ) ((Runnable) task).run();
    }

    /** What a mod sets on an animal as it joins the world, one after the other. */
    @Test
    void allThatWasSetWhileItJoinedCounts() throws ReflectiveOperationException {
        String owner = "00000000-0000-0001-0000-000000000002";
        Ocelot ocelot = EntityType.OCELOT.create(level);
        EntityOcelot view = view(ocelot);
        view.setTamed(true);
        view.setTameSkin(2);
        view.func_152115_b(owner);
        view.setSitting(true);
        assertSame(ocelot, view.mcc$entity);
        tickEnds(ocelot);
        Cat cat = assertInstanceOf(Cat.class, view.mcc$entity);
        assertTrue(cat.isTame(), "tamed");
        assertTrue(cat.getVariant().is(CatVariant.RED));
        assertEquals(owner, String.valueOf(cat.getOwnerUUID()));
        assertTrue(cat.isOrderedToSit(), "sits");
        assertTrue(view.isTamed() && view.getTameSkin() == 2);
    }

    /** The other way round, and with an answer before the change is done. */
    @Test
    void theOrderDoesNotMatter() throws ReflectiveOperationException {
        Ocelot ocelot = EntityType.OCELOT.create(level);
        EntityOcelot view = view(ocelot);
        view.setTameSkin(1);
        view.setTamed(true);
        assertTrue(view.isTamed(), "at once, as from the data watcher");
        assertEquals(1, view.getTameSkin());
        tickEnds(ocelot);
        assertTrue(assertInstanceOf(Cat.class, view.mcc$entity).isTame());
        assertEquals(1, view.getTameSkin());
    }

    @Test
    void takenBackItStaysAnOcelot() throws ReflectiveOperationException {
        Ocelot ocelot = EntityType.OCELOT.create(level);
        EntityOcelot view = view(ocelot);
        view.setTamed(true);
        view.setTameSkin(2);
        view.setTamed(false);
        view.setTameSkin(0);
        tickEnds(ocelot);
        assertSame(ocelot, view.mcc$entity);
        assertFalse(ocelot.isRemoved() || view.isTamed());
        assertEquals(0, view.getTameSkin());
    }
}
