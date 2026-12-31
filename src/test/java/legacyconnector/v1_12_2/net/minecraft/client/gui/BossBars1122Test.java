package legacyconnector.v1_12_2.net.minecraft.client.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.gui.components.LerpingBossEvent;
import net.minecraft.world.BossEvent;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** A mod takes the boss bars out of {@code mapBossInfos} and puts them back after its own screen. */
class BossBars1122Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void takenOutAndPutBack() {
        var id = UUID.randomUUID();
        var bar = new LerpingBossEvent(id, net.minecraft.network.chat.Component.literal("boss"), 0.5F, BossEvent.BossBarColor.RED,
                BossEvent.BossBarOverlay.PROGRESS, false, false, false);
        Map<UUID, LerpingBossEvent> events = new LinkedHashMap<>(Map.of(id, bar));
        var bars = GuiBossOverlay.mcc$barsOver(() -> events);
        var taken = new LinkedHashMap<UUID, BossInfoClient>();
        for (var it = bars.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            taken.put(e.getKey(), e.getValue());
            it.remove();
        }
        assertEquals(Map.of(), events);
        bars.putAll(taken);
        assertEquals(Map.of(id, bar), events);
    }
}
