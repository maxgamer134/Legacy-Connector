package org.kylebeep.legacyconnector.core.swap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AClientLevel;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.EmptiedForTest;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.perf.LegacyEntitySlots;
import org.kylebeep.legacyconnector.mixin.LivingEntityServerAiStepInvoker;
import org.kylebeep.legacyconnector.mixin.LivingEntityTickEffectsInvoker;
import org.kylebeep.legacyconnector.mixin.LocalPlayerPushOutInvoker;
import org.kylebeep.legacyconnector.v1_12_2.bridge.PlayerSwaps1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerSwaps1710;
import testmod1122.SwappedPlayers1122;
import testmod1710.SwappedPlayers1710;

/**
 * The game calls a method of its player: a mod's override of the old method runs in its place, and its {@code super} call is the game's own code, once. The
 * stand-in players ask at the start of each method what the {@code PlayerSwap*Mixin}s ask there (no mixin is applied in a unit test). The mods' player classes are in
 * packages of their own: a view class of the layer's package is never taken for a mod's.
 */
class PlayerSlotDispatchTest {
    private static final List<String> LOG = new ArrayList<>();
    private static EmptiedForTest before;
    private static boolean active;

    @BeforeAll
    static void swapsListed() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        before = new EmptiedForTest().and(ClassSwaps.class, "IN_PLACE").and(ClassSwaps.class, "LISTED").and(ClassSwaps.class, "ALL").and(PlayerSwapRuntime.class, "ADAPTERS");
        active = ClassSwaps.ACTIVE;
        ClassSwaps.read("1.12.2", List.of("inplace\tnet/minecraft/entity/player/EntityPlayerMP\t-\tnothing/9\t-"));
        ClassSwaps.read("1.7.10", List.of("inplace\tnet/minecraft/entity/player/EntityPlayerMP\t-\tnothing/9\t-"));
        ClassSwaps.activate();
        SwappedPlayers1122.log = LOG;
        SwappedPlayers1710.log = LOG;
        for (Class<?> swaps : new Class<?>[] {PlayerSwaps1122.class, PlayerSwaps1710.class}) {
            var instance = swaps.getDeclaredField("INSTANCE");
            instance.setAccessible(true);
            PlayerSwapRuntime.register((SwapAdapter) instance.get(null));
        }
    }

    @AfterAll
    static void asItWas() {
        ClassSwaps.ACTIVE = active;
        before.close();
    }

    @BeforeEach
    void empty() {
        LOG.clear();
    }

    private static boolean taken(Object self, SwapSlot slot, Object a, Object b, Object c) {
        return ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(self, slot) && PlayerSwapRuntime.call(self, slot, a, b, c) != PlayerSwapRuntime.NOT_HANDLED;
    }

    private static boolean answer(Object self, SwapSlot slot, boolean game) {
        if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(self, slot)) {
            Object result = PlayerSwapRuntime.call(self, slot, null, null, null);
            if (result != PlayerSwapRuntime.NOT_HANDLED) return (Boolean) result;
        }
        LOG.add("game " + slot);
        return game;
    }

    /** The game's server player. */
    static final class Modern extends ServerPlayer implements LegacyEntitySlots, LivingEntityServerAiStepInvoker, LivingEntityTickEffectsInvoker {
        private Object view1710, view1122;

        private Modern() {
            super(null, null, null, null);
        }

        /** The light turn: {@code EntityPlayerMP.onUpdate}. */
        @Override
        public void tick() {
            if (!taken(this, SwapSlot.TICK, null, null, null)) LOG.add("game light tick");
        }

        /** The living turn: {@code EntityPlayerMP.onUpdateEntity}. The game calls {@code Player.tick} here, which asks at its start as its mixin does. */
        @Override
        public void doTick() {
            if (ClassSwaps.ACTIVE && PlayerSwapRuntime.wantsPlayerTick(this)
                    && PlayerSwapRuntime.call(this, SwapSlot.TICK, null, null, null) != PlayerSwapRuntime.NOT_HANDLED) return;
            LOG.add("game living tick");
        }

        @Override
        public void travel(Vec3 input) {
            if (!taken(this, SwapSlot.TRAVEL, input, null, null)) LOG.add("game travel " + input.x + " " + input.y + " " + input.z);
        }

        @Override
        public void jumpFromGround() {
            if (!taken(this, SwapSlot.JUMP, null, null, null)) LOG.add("game jump");
        }

        @Override
        protected void serverAiStep() {
            if (!taken(this, SwapSlot.ACTION_STATE, null, null, null)) LOG.add("game action");
        }

        @Override
        public void legacyconnector$serverAiStep() {
            serverAiStep();
        }

        @Override
        protected void tickEffects() {
            if (!taken(this, SwapSlot.EFFECTS, null, null, null)) LOG.add("game effects");
        }

        @Override
        public void legacyconnector$tickEffects() {
            tickEffects();
        }

        @Override
        public int getSleepTimer() {
            if (PlayerSwapRuntime.wants(this, SwapSlot.SLEEP_TIMER)) return (Integer) PlayerSwapRuntime.call(this, SwapSlot.SLEEP_TIMER, null, null, null);
            LOG.add("game sleep");
            return 40;
        }

        @Override
        public boolean isEffectiveAi() {
            return true;
        }

        @Override
        public void causeFoodExhaustion(float amount) {
            if (!taken(this, SwapSlot.EXHAUSTION, amount, null, null)) LOG.add("game exhaustion " + amount);
        }

        @Override
        public void checkMovementStatistics(double x, double y, double z) {
            if (!taken(this, SwapSlot.MOVEMENT_STAT, x, y, z)) LOG.add("game moved " + x + " " + y + " " + z);
        }

        @Override
        public boolean onClimbable() {
            return answer(this, SwapSlot.LADDER, true);
        }

        @Override
        public boolean isSprinting() {
            return answer(this, SwapSlot.SPRINTING, true);
        }

        @Override
        protected MovementEmission getMovementEmission() {
            return ClassSwaps.ACTIVE && PlayerSwapRuntime.wants(this, SwapSlot.WALKING)
                    && Boolean.FALSE.equals(PlayerSwapRuntime.call(this, SwapSlot.WALKING, null, null, null)) ? MovementEmission.NONE : MovementEmission.ALL;
        }

        void gameCallsAll() {
            travel(new Vec3(0.5, 0.25, -1.0));
            jumpFromGround();
            serverAiStep();
            causeFoodExhaustion(0.5F);
            checkMovementStatistics(1.0, 2.0, 3.0);
            tickEffects();
            assertEquals(41, getSleepTimer(), "the override's answer");
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view1710;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view1710 = value;
        }

        @Override
        public Object legacyconnector$slot1122() {
            return view1122;
        }

        @Override
        public void legacyconnector$setSlot1122(Object value) {
            view1122 = value;
        }
    }

    /** The game's client player, whose push out of a block is private. */
    static final class Local extends LocalPlayer implements LegacyEntitySlots, LocalPlayerPushOutInvoker {
        private Object view1710, view1122;

        private Local() {
            super(null, null, null, null, null, false, false);
        }

        @Override
        public void legacyconnector$pushOut(double x, double z) {
            if (!taken(this, SwapSlot.PUSH_OUT, x, z, null)) LOG.add("game push " + x + " " + z);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view1710;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view1710 = value;
        }

        @Override
        public Object legacyconnector$slot1122() {
            return view1122;
        }

        @Override
        public void legacyconnector$setSlot1122(Object value) {
            view1122 = value;
        }
    }

    private static final List<String> EACH_ONCE = List.of("mod travel", "game travel 0.5 0.25 -1.0", "mod jump", "game jump", "mod action", "game action",
            "mod exhaustion", "game exhaustion 0.5", "mod moved", "game moved 1.0 2.0 3.0", "mod effects", "game effects", "mod sleep, drawing false", "game sleep");

    private static void answersOfTheMod(Modern player) {
        LOG.clear();
        assertFalse(player.onClimbable());
        assertFalse(player.isSprinting());
        assertEquals(List.of("game LADDER", "game SPRINTING"), LOG, "the mod asked the game once for each");
        assertSame(net.minecraft.world.entity.Entity.MovementEmission.NONE, player.getMovementEmission());
    }

    @Test
    void anOverrideOf1122RunsInTheGamesPlaceAndItsSuperCallIsTheGame() throws ReflectiveOperationException {
        var player = Allocated.of(Modern.class);
        var view = Allocated.of(SwappedPlayers1122.Mod1122.class);
        view.mcc$entity = player;
        player.legacyconnector$setSlot1122(view);
        player.gameCallsAll();
        assertEquals(EACH_ONCE, LOG);
        answersOfTheMod(player);
    }

    @Test
    void anOverrideOf1710RunsInTheGamesPlaceAndItsSuperCallIsTheGame() throws ReflectiveOperationException {
        var player = Allocated.of(Modern.class);
        var view = Allocated.of(SwappedPlayers1710.Mod1710.class);
        view.mcc$entity = player;
        player.legacyconnector$setSlot1710(view);
        player.gameCallsAll();
        assertEquals(EACH_ONCE, LOG);
        answersOfTheMod(player);
    }

    /** A mod that overrides {@code onUpdate} has it run in the light turn only; the living turn (effects, hunger, air) stays the game's. */
    @Test
    void theLivingTurnOfAServerPlayerIsNotReplacedByTheLightOne() throws ReflectiveOperationException {
        var old = Allocated.of(Modern.class);
        var view1710 = Allocated.of(SwappedPlayers1710.Mod1710.class);
        view1710.mcc$entity = old;
        old.legacyconnector$setSlot1710(view1710);
        var newer = Allocated.of(Modern.class);
        var view1122 = Allocated.of(SwappedPlayers1122.Mod1122.class);
        view1122.mcc$entity = newer;
        newer.legacyconnector$setSlot1122(view1122);
        for (Modern player : List.of(old, newer)) {
            LOG.clear();
            player.tick();
            player.doTick();
            assertEquals(List.of("mod tick", "game light tick", "game living tick"), LOG);
        }
    }

    /** Old code that calls the method itself gets the override once as well, not once more from the game's side. */
    @Test
    void aCallFromOldCodeRunsTheOverrideOnce() throws ReflectiveOperationException {
        var player = Allocated.of(Modern.class);
        var view = Allocated.of(SwappedPlayers1122.Mod1122.class);
        view.mcc$entity = player;
        player.legacyconnector$setSlot1122(view);
        view.travel(1.0F, 0.0F, 2.0F);
        view.mcc$jump();
        view.addExhaustion(1.0F);
        assertEquals(List.of("mod travel", "game travel 1.0 0.0 2.0", "mod jump", "game jump", "mod exhaustion", "game exhaustion 1.0"), LOG);
    }

    @Test
    void thePushOutOfABlockAsksTheMod() throws ReflectiveOperationException {
        for (boolean old : new boolean[] {true, false}) {
            LOG.clear();
            var player = Allocated.of(Local.class);
            Allocated.set(player, net.minecraft.world.entity.Entity.class, "level", AClientLevel.of());
            player.setBoundingBox(new AABB(0, 64, 0, 1, 66, 1));
            if (old) {
                var view = Allocated.of(SwappedPlayers1710.Push1710.class);
                view.mcc$entity = player;
                player.legacyconnector$setSlot1710(view);
            } else {
                var view = Allocated.of(SwappedPlayers1122.Push1122.class);
                view.mcc$entity = player;
                player.legacyconnector$setSlot1122(view);
            }
            player.legacyconnector$pushOut(0.25, 0.75);
            assertEquals(List.of("mod push 0.25 64.5 0.75", "game push 0.25 0.75"), LOG, old ? "1.7.10" : "1.12.2");
        }
    }
}
