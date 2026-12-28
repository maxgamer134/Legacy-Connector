package org.kylebeep.legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;
import legacyconnector.v1_20_1.ForgeApi1201;
import legacyconnector.v1_20_1.ForgeApiTail1201;
import legacyconnector.v1_20_1.net.minecraftforge.event.entity.player.SleepingTimeCheckEvent;
import legacyconnector.v1_20_1.net.minecraftforge.event.level.SaplingGrowTreeEvent;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player.BedSleepingProblem;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.neoforged.bus.api.Event;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.minecraft.util.TriState;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What a mod's {@code setResult} does in Forge 1.16.5 to 1.20.1 (read in Forge 47.4's hooks and patches) reaches NeoForge's own events. */
class EventResults1201Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        if (dist.get(null) == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        }
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        NeoForge.EVENT_BUS.start();
    }

    private static boolean critical(boolean vanilla, Event$Result answer) {
        var event = new CriticalHitEvent(null, null, 1.5F, vanilla);
        if (answer != null) ForgeApi1201.eventSetResult(event, answer);
        NativeResults1201.apply(event);
        return event.isCriticalHit();
    }

    @Test
    void criticalHits() {
        for (boolean vanilla : new boolean[]{false, true}) {
            assertEquals(vanilla, critical(vanilla, null));
            assertEquals(vanilla, critical(vanilla, Event$Result.DEFAULT));
            assertTrue(critical(vanilla, Event$Result.ALLOW));
            assertFalse(critical(vanilla, Event$Result.DENY));
        }
        // the answer of a native handler, as a legacy one reads it
        var event = new CriticalHitEvent(null, null, 1.5F, false);
        assertEquals(Event$Result.DEFAULT, ForgeApi1201.eventGetResult(event));
        event.setCriticalHit(true);
        assertEquals(Event$Result.ALLOW, ForgeApi1201.eventGetResult(event));
    }

    private static TriState nameTag(Event$Result answer) {
        var event = new RenderNameTagEvent(null, null, null, null, null, 0, 0);
        if (answer != null) ForgeApi1201.eventSetResult(event, answer);
        Forge1201Client.onNameTag(event);
        return event.canRender();
    }

    @Test
    void nameTags() {
        assertEquals(TriState.DEFAULT, nameTag(null));
        assertEquals(TriState.DEFAULT, nameTag(Event$Result.DEFAULT));
        assertEquals(TriState.TRUE, nameTag(Event$Result.ALLOW));
        assertEquals(TriState.FALSE, nameTag(Event$Result.DENY));
        var event = new RenderNameTagEvent(null, null, null, null, null, 0, 0);
        event.setCanRender(TriState.FALSE);
        assertEquals(Event$Result.DENY, Forge1201Client.readResult(event));
    }

    private static <T extends Event> void with(Class<T> type, Consumer<T> handler, Runnable test) {
        NeoForge.EVENT_BUS.addListener(type, handler);
        try {
            test.run();
        } finally {
            NeoForge.EVENT_BUS.unregister(handler);
        }
    }

    private static Holder<ConfiguredFeature<?, ?>> feature() {
        return Holder.direct(new ConfiguredFeature<>(Feature.NO_OP, FeatureConfiguration.NONE));
    }

    @Test
    void growthAsksTheLegacyHandlers() {
        var asked = feature();
        var other = feature();
        var random = RandomSource.create(1);
        var pos = new BlockPos(1, 2, 3);
        var plain = new BlockGrowFeatureEvent(null, random, pos, asked);
        with(SaplingGrowTreeEvent.class, e -> {
            assertSame(random, e.getRandomSource());
            assertEquals(pos, e.getPos());
            assertSame(asked, e.getFeature());
        }, () -> Forge1201Events.onGrowFeature(plain));
        assertFalse(plain.isCanceled());
        assertSame(asked, plain.getFeature());
        var changed = new BlockGrowFeatureEvent(null, random, pos, asked);
        with(SaplingGrowTreeEvent.class, e -> e.setFeature(other), () -> Forge1201Events.onGrowFeature(changed));
        assertSame(other, changed.getFeature());
        assertFalse(changed.isCanceled());
        var denied = new BlockGrowFeatureEvent(null, random, pos, asked);
        with(SaplingGrowTreeEvent.class, e -> ForgeApi1201.eventSetResult(e, Event$Result.DENY), () -> Forge1201Events.onGrowFeature(denied));
        assertTrue(denied.isCanceled());
    }

    @Test
    void theTimeToSleep() {
        // the answer a translated handler stores is the one the event gives (it was kept beside the event and nobody looked there)
        for (Event$Result answer : new Event$Result[]{Event$Result.ALLOW, Event$Result.DENY}) {
            with(SleepingTimeCheckEvent.class, e -> ForgeApi1201.eventSetResult(e, answer),
                    () -> assertEquals(answer == Event$Result.ALLOW, ForgeApiTail1201.fireSleepingTimeCheck(null, Optional.of(BlockPos.ZERO))));
        }
        assertNull(Forge1201Events.afterTimeRule(BedSleepingProblem.NOT_POSSIBLE_NOW, Event$Result.ALLOW, () -> false));
        assertEquals(BedSleepingProblem.NOT_SAFE, Forge1201Events.afterTimeRule(BedSleepingProblem.NOT_POSSIBLE_NOW, Event$Result.ALLOW, () -> true));
        assertEquals(BedSleepingProblem.NOT_SAFE, Forge1201Events.afterTimeRule(BedSleepingProblem.NOT_SAFE, Event$Result.ALLOW, () -> true));
        assertEquals(BedSleepingProblem.NOT_POSSIBLE_NOW, Forge1201Events.afterTimeRule(null, Event$Result.DENY, () -> false));
        assertEquals(BedSleepingProblem.NOT_POSSIBLE_NOW, Forge1201Events.afterTimeRule(BedSleepingProblem.NOT_SAFE, Event$Result.DENY, () -> true));
        assertEquals(BedSleepingProblem.NOT_POSSIBLE_NOW, Forge1201Events.afterTimeRule(BedSleepingProblem.NOT_POSSIBLE_NOW, Event$Result.DEFAULT, () -> false));
        assertNull(Forge1201Events.afterTimeRule(null, Event$Result.DEFAULT, () -> true));
        for (BedSleepingProblem before : new BedSleepingProblem[]{BedSleepingProblem.NOT_POSSIBLE_HERE, BedSleepingProblem.TOO_FAR_AWAY,
                BedSleepingProblem.OBSTRUCTED, BedSleepingProblem.OTHER_PROBLEM}) {
            assertFalse(Forge1201Events.reachesTimeRule(before));
        }
    }
}
