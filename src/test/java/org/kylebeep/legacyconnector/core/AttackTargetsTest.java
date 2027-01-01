package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Map;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** What a handler of old Forge's target event reads from the mob, and what its own choice of a target does. */
class AttackTargetsTest {
    private static Mob zombie, prey, other;

    @BeforeAll
    static void mobs() throws ReflectiveOperationException {
        GameForTests.living();
        var level = BlocksLevel.of(Map.of()).withWorldData();
        zombie = EntityType.ZOMBIE.create(level);
        prey = EntityType.PIG.create(level);
        other = EntityType.COW.create(level);
    }

    private static LivingEntity after(LivingEntity before, LivingEntity asked, Runnable handler) {
        zombie.target = before;
        var event = new LivingChangeTargetEvent(zombie, asked, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        AttackTargets.tell(event, handler);
        return event.getNewAboutToBeSetTarget();
    }

    @Test
    void aRefusedTargetStaysRefused() {
        assertNull(after(null, prey, () -> zombie.setTarget(null)), "the mob had no target before");
        assertNull(after(other, prey, () -> zombie.setTarget(null)));
        assertSame(other, after(other, prey, () -> zombie.setTarget(other)), "the target it had before");
    }

    @Test
    void theHandlerSeesTheNewTargetAtTheMob() {
        assertSame(prey, after(null, prey, () -> assertSame(prey, zombie.getTarget())));
        assertNull(after(prey, null, () -> assertNull(zombie.getTarget())));
    }

    @Test
    void aLaterListenerThatCancelsKeepsTheOldTarget() {
        after(other, prey, () -> {});
        assertSame(other, zombie.target, "the game does not write a cancelled change, so the old target has to be there");
        after(null, prey, () -> {});
        assertNull(zombie.target);
    }

    @Test
    void theSecondHandlerSeesWhatTheFirstLeft() {
        zombie.target = other;
        var event = new LivingChangeTargetEvent(zombie, prey, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
        AttackTargets.tell(event, () -> zombie.setTarget(null));
        AttackTargets.tell(event, () -> assertNull(zombie.getTarget()));
        assertNull(event.getNewAboutToBeSetTarget());
        assertSame(other, zombie.target);
    }
}
