package org.kylebeep.legacyconnector.core;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.network.protocol.game.ClientboundUpdateMobEffectPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime;

/**
 * The effects of a mob for the players who start to see it. Up to 1.19.4 the entity tracker sent one packet per active effect with the mob (1.7.10
 * {@code EntityTrackerEntry.tryStartWachingThis}, 1.12.2 {@code updatePlayerEntity}, {@code ServerEntity.sendPairingData} after that); 1.20.1 no longer
 * does, so an old mod that asks a mob on the client for its effects (to draw them, or to tint the mob) found none. As in the originals only the start is
 * told: an effect the mob gets, loses or renews while it is watched is not. The packets follow the mob's own and come before the mods' tracking event.
 */
public final class SeenEffects {
    private static volatile Boolean wanted;

    private SeenEffects() {}

    public static void register(IEventBus game) {
        game.addListener(EventPriority.HIGHEST, SeenEffects::onStartTracking);
    }

    private static void onStartTracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer player && player.connection != null && wanted()) {
            for (var packet : packets(e.getTarget())) player.connection.send(packet);
        }
    }

    /** One packet per active effect of a living entity, none for anything else. */
    static List<ClientboundUpdateMobEffectPacket> packets(Entity target) {
        if (!(target instanceof LivingEntity living) || living.getActiveEffects().isEmpty()) return List.of();
        List<ClientboundUpdateMobEffectPacket> out = new ArrayList<>();
        for (MobEffectInstance effect : living.getActiveEffects()) out.add(new ClientboundUpdateMobEffectPacket(living.getId(), effect, false));
        return out;
    }

    /** Whether a loaded mod was written for a game that sent them; the mods are all known before anybody can join a world. */
    private static boolean wanted() {
        Boolean known = wanted;
        if (known == null) {
            wanted = known = LegacyMods.all().stream().anyMatch(m -> sentBy(m.version))
                    || Forge1201Runtime.modIds().stream().anyMatch(id -> sentBy(Forge1201Runtime.sourceVersion(id)));
        }
        return known;
    }

    /** Whether that Minecraft version told a client the effects of other mobs: releases up to 1.19.4 (Beta has no effects). */
    static boolean sentBy(String version) {
        String[] v = version == null ? new String[0] : version.split("[.]");
        if (v.length < 2 || !v[0].equals("1") || !v[1].matches("[0-9]+")) return false;
        return Integer.parseInt(v[1]) <= 19;
    }
}
