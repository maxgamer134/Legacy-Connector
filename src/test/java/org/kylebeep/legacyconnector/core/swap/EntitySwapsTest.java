package org.kylebeep.legacyconnector.core.swap;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.concurrent.Callable;
import net.minecraft.world.entity.Entity;
import org.junit.jupiter.api.Test;

/** The slot machinery is not tied to players: a mod subclass of any shim class forwards the slots it overrides (synthetic classes, no game). */
class EntitySwapsTest {
    /** Stands in for a shim view class (its name starts with the adapter's shim prefix, so its methods are not the mod's). */
    public static class ShimZombie {
        public void onUpdate() {}

        public void move(double x, double y, double z) {}
    }

    /** The mod's subclass the coremod made the game construct. */
    public static class ModZombie extends ShimZombie {
        @Override
        public void onUpdate() {}

        public void helperOfTheMod() {}
    }

    static final class TestSwaps extends AbstractPlayerSwaps {
        @Override
        protected String mc() {
            return "test";
        }

        @Override
        protected String shim() {
            return EntitySwapsTest.class.getName() + "$Shim";
        }

        @Override
        protected String vanillaClass(Entity entity) {
            return null;
        }

        @Override
        protected Object currentView(Entity entity) {
            return null;
        }

        @Override
        protected Object construct(Entity entity, Callable<?> constructor) {
            return null;
        }

        @Override
        protected Object argument(Class<?> type, Entity entity) {
            return null;
        }

        @Override
        protected String methodName(SwapSlot slot) {
            return switch (slot) {
                case TICK -> "onUpdate";
                case MOVE -> "move";
                default -> null;
            };
        }

        @Override
        protected int arity(SwapSlot slot) {
            return slot == SwapSlot.MOVE ? 3 : 0;
        }

        @Override
        public Object invoke(Entity entity, SwapSlot slot, Object a, Object b, Object c) {
            return PlayerSwapRuntime.VOID;
        }
    }

    @Test
    void aModClassForwardsOnlyTheSlotsItOverrides() {
        var swaps = new TestSwaps();
        assertTrue(swaps.overrides(ModZombie.class, SwapSlot.TICK));
        assertFalse(swaps.overrides(ModZombie.class, SwapSlot.MOVE), "move is the shim's, not overridden by the mod");
        assertFalse(swaps.overrides(ModZombie.class, SwapSlot.HURT), "a slot the version has no method for is never forwarded");
        assertFalse(swaps.overrides(ShimZombie.class, SwapSlot.TICK), "the shim class's own method is not an override");
    }

    /** The mod's subclass that takes a method of the same name with other parameters. */
    public static class OtherMove extends ShimZombie {
        public void move(double x) {}
    }

    @Test
    void theAnswerKeptPerClassIsTheOneOfItsMethods() {
        var swaps = new TestSwaps();
        for (int round = 0; round < 2; round++) {
            for (Class<?> c : new Class<?>[] {ModZombie.class, ShimZombie.class, OtherMove.class}) {
                for (SwapSlot slot : SwapSlot.values()) {
                    org.junit.jupiter.api.Assertions.assertEquals(c == ModZombie.class && slot == SwapSlot.TICK, swaps.overrides(c, slot), c.getSimpleName() + " " + slot);
                }
            }
        }
    }
}
