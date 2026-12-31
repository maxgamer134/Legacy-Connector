package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Only Forge's fake player is safe from harm, not a server player a mod constructs. */
class OwnPlayersTest {
    private static <T extends FakePlayer> T player(Class<T> type) throws Exception {
        GameForTests.boot();
        var level = BlocksLevel.of(Map.of()).withWorldData().withServer().withDamage();
        T made = Allocated.of(type);
        Allocated.set(made, net.minecraft.world.entity.Entity.class, "level", level);
        Allocated.set(made, net.minecraft.world.entity.Entity.class, "position", net.minecraft.world.phys.Vec3.ZERO);
        Allocated.set(made, net.minecraft.world.entity.player.Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(made));
        Allocated.set(made, net.minecraft.world.entity.player.Player.class, "abilities", new net.minecraft.world.entity.player.Abilities());
        Allocated.set(made, net.minecraft.server.level.ServerPlayer.class, "server", level.getServer());
        return made;
    }

    @Test
    void itCanBeHurt() throws Exception {
        var own = player(LegacyFakePlayers.Own.class);
        assertFalse(own.isInvulnerableTo(own.level().damageSources().generic()));
        var fake = player(FakePlayer.class);
        assertTrue(fake.isInvulnerableTo(fake.level().damageSources().generic()));
    }

    @Test
    void itDies() throws Exception {
        var own = player(LegacyFakePlayers.Own.class);
        List<Object> died = new ArrayList<>();
        Consumer<LivingDeathEvent> listener = e -> {
            if (e.getEntity() != own) return;
            died.add(e.getEntity());
            e.setCanceled(true); // the rest needs a server
        };
        NeoForge.EVENT_BUS.start(); // it begins shut down
        NeoForge.EVENT_BUS.addListener(LivingDeathEvent.class, listener);
        try {
            own.die(own.level().damageSources().generic());
        } finally {
            NeoForge.EVENT_BUS.unregister(listener);
        }
        assertSame(own, died.get(0));
    }
}
