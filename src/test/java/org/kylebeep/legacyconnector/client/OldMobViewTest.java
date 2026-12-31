package org.kylebeep.legacyconnector.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.monster.Zombie;
import net.neoforged.neoforge.client.event.ViewportEvent;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.entity.MobHost1122;

/** EntityRenderer.orientCamera's look and height from another entity than the player (1.7.10, 1.12.2). */
class OldMobViewTest {
    private static final double HALF = 0.5;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static <T extends LivingEntity> T mob(Class<T> type) throws ReflectiveOperationException {
        T mob = Allocated.of(type);
        mob.yRotO = 10;
        mob.setYRot(30);
        mob.yHeadRotO = 70;
        mob.yHeadRot = 90;
        return mob;
    }

    private static ViewportEvent.ComputeCameraAngles look(Entity from) throws ReflectiveOperationException {
        Camera camera = Allocated.of(Camera.class);
        Allocated.set(camera, Camera.class, "entity", from);
        camera.eyeHeight = camera.eyeHeightOld = 0.7F;
        var e = Allocated.of(ViewportEvent.ComputeCameraAngles.class); // its constructor asks the running game for the renderer
        Allocated.set(e, ViewportEvent.class, "camera", camera);
        var partial = ViewportEvent.class.getDeclaredField("partialTick");
        partial.setAccessible(true);
        partial.setDouble(e, HALF);
        e.setYaw(80);
        e.setPitch(5);
        OldMobView.onAngles(e);
        return e;
    }

    @AfterEach
    void thePlayerAgain() throws ReflectiveOperationException {
        OldMobView.from1122(null);
        look(mob(Zombie.class));
    }

    @Test
    void in1710AlongTheBodyFromAFixedHeight() throws ReflectiveOperationException {
        for (var type : java.util.List.of(Zombie.class, Cow.class)) {
            var mob = mob(type);
            OldMobView.from1710(mob, OldMobView.EYES_1710);
            var e = look(mob);
            assertEquals(20, e.getYaw(), 1.0E-4F);
            assertEquals(5, e.getPitch(), 0);
            assertEquals(1.62F, e.getCamera().eyeHeight);
            assertEquals(1.62F, e.getCamera().eyeHeightOld, "not reached slowly");
        }
    }

    @Test
    void in1122AnAnimalLooksAlongItsHeadAndFromItsEyes() throws ReflectiveOperationException {
        var zombie = mob(Zombie.class);
        OldMobView.from1122(zombie);
        var e = look(zombie);
        assertEquals(20, e.getYaw(), 1.0E-4F);
        assertEquals(zombie.getEyeHeight(), e.getCamera().eyeHeightOld);
        var cow = mob(Cow.class);
        OldMobView.from1122(cow);
        assertEquals(80, look(cow).getYaw(), 1.0E-4F);
    }

    @Test
    void in1122AModsOwnAnimalLooksAlongItsHeadToo() throws ReflectiveOperationException {
        var animal = mob(MobHost1122.class);
        Allocated.set(animal, MobHost1122.class, "legacy", Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityCow.class));
        OldMobView.from1122(animal);
        assertEquals(80, look(animal).getYaw(), 1.0E-4F);
        var monster = mob(MobHost1122.class);
        Allocated.set(monster, MobHost1122.class, "legacy", Allocated.of(legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityZombie.class));
        OldMobView.from1122(monster);
        assertEquals(20, look(monster).getYaw(), 1.0E-4F);
    }

    /** 1.7.10's updateEntityActionState copied the keys whatever the view entity was; 1.12.2's asked for it, as the game does. */
    @Test
    void aRiderSteersWhileA1710ModLooksFromElsewhere() throws ReflectiveOperationException {
        var rider = mob(Zombie.class);
        Allocated.set(rider, Entity.class, "vehicle", mob(Cow.class));
        var camera = mob(Cow.class);
        OldMobView.from1710(camera, OldMobView.EYES_1710);
        assertEquals(true, OldMobView.ridersKeysCount(rider, camera));
        assertEquals(false, OldMobView.ridersKeysCount(mob(Zombie.class), camera), "on foot");
        assertEquals(false, OldMobView.ridersKeysCount(rider, mob(Cow.class)), "a view the game chose");
        OldMobView.from1122(camera);
        assertEquals(false, OldMobView.ridersKeysCount(rider, camera));
    }

    @Test
    void aViewTheGameChoseStaysAsItIs() throws ReflectiveOperationException {
        OldMobView.from1710(mob(Cow.class), OldMobView.EYES_1710);
        var e = look(mob(Zombie.class));
        assertEquals(80, e.getYaw(), 0);
        assertEquals(0.7F, e.getCamera().eyeHeight);
    }
}
