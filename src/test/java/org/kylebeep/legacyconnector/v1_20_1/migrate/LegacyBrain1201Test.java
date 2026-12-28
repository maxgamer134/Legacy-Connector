package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.common.collect.ImmutableList;
import com.mojang.serialization.Dynamic;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.BrainBuilder;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.living.LivingMakeBrainEvent;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.ai.Brain;
import net.minecraft.world.entity.ai.behavior.BehaviorControl;
import net.minecraft.world.entity.ai.behavior.DoNothing;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;
import net.neoforged.neoforge.common.NeoForge;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;

/** Forge 1.20.1's {@code LivingMakeBrainEvent}. Mixins do not run here: a brain class of the test stands in for one that has the two methods. */
class LegacyBrain1201Test {
    private static final Dynamic<?> NOTHING = new Dynamic<>(NbtOps.INSTANCE, new CompoundTag());
    private static Zombie zombie;

    @BeforeAll
    static void boot() throws ReflectiveOperationException {
        GameForTests.boot();
        NeoForge.EVENT_BUS.start();
        zombie = Allocated.of(Zombie.class);
    }

    private static final class OwnBrain extends Brain<Zombie> implements LegacyBrain<Zombie> {
        private final BrainBuilder<Zombie> made;
        private BrainBuilder<Zombie> copied;

        OwnBrain(BrainBuilder<Zombie> made) {
            super(List.of(), List.of(), ImmutableList.of(), () -> null);
            this.made = made;
        }

        @Override
        public BrainBuilder<Zombie> createBuilder() {
            return made;
        }

        @Override
        public void copyFromBuilder(BrainBuilder<Zombie> builder) {
            copied = builder;
        }
    }

    private static Brain<?> post(OwnBrain brain, Consumer<LivingMakeBrainEvent> listener) {
        NeoForge.EVENT_BUS.addListener(LivingMakeBrainEvent.class, listener);
        try {
            return LegacyBrain.post(zombie, brain, NOTHING);
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
    }

    @Test
    void aBrainNobodyChangedIsKept() {
        OwnBrain brain = new OwnBrain(new BrainBuilder<>(null));
        Set<Object> seen = new HashSet<>();
        assertSame(brain, post(brain, e -> seen.add(e.getTypedBrainBuilder(zombie))));
        assertEquals(Set.of(brain.made), seen);
        assertSame(null, brain.copied);
    }

    @Test
    void whatAListenerAddsReachesTheBrain() {
        OwnBrain brain = new OwnBrain(new BrainBuilder<>(null));
        assertSame(brain, post(brain, e -> e.getTypedBrainBuilder(zombie).addBehaviorToActivityByPriority(3, Activity.IDLE, new DoNothing(1, 2))));
        assertSame(brain.made, brain.copied);
    }

    @Test
    void aModsOwnBuilderMakesItsOwnBrain() {
        Brain<Zombie> other = new Brain<>(List.of(), List.of(), ImmutableList.of(), () -> null);
        OwnBrain brain = new OwnBrain(new BrainBuilder<>(null) {
            @Override
            public Brain<Zombie> makeBrain(Dynamic<?> data) {
                assertSame(NOTHING, data);
                return other;
            }
        });
        assertNotSame(brain, post(brain, e -> {}));
        assertSame(other, post(brain, e -> {}));
    }

    @Test
    void theBuilderStartsAndCopiesAsForgesDid() {
        BrainBuilder<Zombie> builder = new BrainBuilder<>(null);
        assertSame(Schedule.EMPTY, builder.getSchedule());
        assertSame(Activity.IDLE, builder.getDefaultActivity());
        BehaviorControl<? super Zombie> behavior = new DoNothing(1, 2);
        builder.addBehaviorToActivityByPriority(3, Activity.FIGHT, behavior);
        builder.addMemoriesToEraseWhenActivityStopped(Activity.FIGHT, Set.of(MemoryModuleType.ATTACK_TARGET));
        builder.setActiveActivites(Set.of(Activity.FIGHT));
        builder.setActiveActivites(Set.of(Activity.CORE));
        assertEquals(Set.of(Activity.CORE), builder.getActiveActivites());

        BrainBuilder<Zombie> copy = new BrainBuilder<>(null);
        copy.addAvailableBehaviorsByPriorityFrom(builder.getAvailableBehaviorsByPriority());
        builder.addActivityMemoriesToEraseWhenStoppedTo(copy.getActivityMemoriesToEraseWhenStopped());
        copy.setActiveActivites(builder.getActiveActivites());
        assertEquals(builder.mcc$content(), copy.mcc$content());
        copy.getAvailableBehaviorsByPriority().get(3).get(Activity.FIGHT).clear();
        assertTrue(builder.getAvailableBehaviorsByPriority().get(3).get(Activity.FIGHT).contains(behavior));
    }
}
