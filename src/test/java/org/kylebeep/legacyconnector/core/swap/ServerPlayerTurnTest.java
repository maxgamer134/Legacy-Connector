package org.kylebeep.legacyconnector.core.swap;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import net.minecraft.server.level.ServerPlayer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.perf.LegacyEntitySlots;
import org.kylebeep.legacyconnector.v1_12_2.bridge.PlayerSwaps1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.PlayerSwaps1710;
import testmod1122.TurnPlayer1122;
import testmod1710.TurnPlayer1710;

/**
 * A server player has two turns: the light one ({@code EntityPlayerMP.onUpdate}) and the living one ({@code onUpdateEntity}: effects, hunger, air). A mod that
 * overrides {@code onUpdate} has it run in the light one only. The stand-in player asks what the two mixins ask (no mixin is applied in a unit test).
 */
class ServerPlayerTurnTest {
    private static final List<String> LOG = new ArrayList<>();
    private static final List<Runnable> BACK = new ArrayList<>();

    @BeforeAll
    static void swapsListed() throws ReflectiveOperationException {
        GameForTests.boot();
        GameForTests.living();
        boolean active = ClassSwaps.ACTIVE;
        BACK.add(() -> ClassSwaps.ACTIVE = active);
        emptied(ClassSwaps.class, "IN_PLACE");
        emptied(ClassSwaps.class, "LISTED");
        emptied(ClassSwaps.class, "ALL");
        emptied(PlayerSwapRuntime.class, "ADAPTERS");
        ClassSwaps.read("1.12.2", List.of("inplace\tnet/minecraft/entity/player/EntityPlayerMP\t-\tnothing/9\t-"));
        ClassSwaps.read("1.7.10", List.of("inplace\tnet/minecraft/entity/player/EntityPlayerMP\t-\tnothing/9\t-"));
        ClassSwaps.activate();
        TurnPlayer1122.log = LOG;
        TurnPlayer1710.log = LOG;
        for (Class<?> swaps : new Class<?>[] {PlayerSwaps1122.class, PlayerSwaps1710.class}) {
            var instance = swaps.getDeclaredField("INSTANCE");
            instance.setAccessible(true);
            PlayerSwapRuntime.register((SwapAdapter) instance.get(null));
        }
    }

    /** What the game holds in a static map or collection is gone for this class and there again after it. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void emptied(Class<?> owner, String field) throws ReflectiveOperationException {
        var f = owner.getDeclaredField(field);
        f.setAccessible(true);
        if (f.get(null) instanceof Map map) {
            Map before = new java.util.HashMap(map);
            BACK.add(() -> {
                map.clear();
                map.putAll(before);
            });
            map.clear();
        } else {
            Collection all = (Collection) f.get(null);
            List before = new ArrayList(all);
            BACK.add(() -> {
                all.clear();
                all.addAll(before);
            });
            all.clear();
        }
    }

    @AfterAll
    static void asItWas() {
        BACK.forEach(Runnable::run);
        BACK.clear();
    }

    static final class Modern extends ServerPlayer implements LegacyEntitySlots {
        private Object view1710, view1122;

        private Modern() {
            super(null, null, null, null);
        }

        /** PlayerSwapServerPlayerMixin asks at the start of {@code ServerPlayer.tick}. */
        @Override
        public void tick() {
            if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wants(this, SwapSlot.TICK)
                    || PlayerSwapRuntime.call(this, SwapSlot.TICK, null, null, null) == PlayerSwapRuntime.NOT_HANDLED) LOG.add("game light turn");
        }

        /** {@code ServerPlayer.doTick} calls {@code Player.tick}, where PlayerSwapPlayerMixin asks. */
        @Override
        public void doTick() {
            if (!ClassSwaps.ACTIVE || !PlayerSwapRuntime.wantsPlayerTick(this)
                    || PlayerSwapRuntime.call(this, SwapSlot.TICK, null, null, null) == PlayerSwapRuntime.NOT_HANDLED) LOG.add("game living turn");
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

    private static void bothTurns(Modern player) {
        LOG.clear();
        player.tick();
        player.doTick();
        assertEquals(List.of("mod onUpdate", "game light turn", "game living turn"), LOG);
    }

    @Test
    void theOverrideOf1710LeavesTheLivingTurnToTheGame() throws ReflectiveOperationException {
        var player = Allocated.of(Modern.class);
        var view = Allocated.of(TurnPlayer1710.class);
        view.mcc$entity = player;
        player.legacyconnector$setSlot1710(view);
        bothTurns(player);
    }

    @Test
    void theOverrideOf1122LeavesTheLivingTurnToTheGame() throws ReflectiveOperationException {
        var player = Allocated.of(Modern.class);
        var view = Allocated.of(TurnPlayer1122.class);
        view.mcc$entity = player;
        player.legacyconnector$setSlot1122(view);
        bothTurns(player);
    }
}
