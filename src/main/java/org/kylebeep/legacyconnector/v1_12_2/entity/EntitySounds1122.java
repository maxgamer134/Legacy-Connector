package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.util.SoundCategory;
import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;
import legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_12_2.net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.kylebeep.legacyconnector.core.EntitySounds;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/**
 * {@code PlaySoundAtEntityEvent} of 1.12.2. {@code World.playSound(player, x, y, z, ...)} posted it for every sound at a place, with the player who is
 * left out as its entity: null for a mob's sound and for most others.
 */
public final class EntitySounds1122 implements EntitySounds.Lane {
    public static final EntitySounds1122 LANE = new EntitySounds1122();

    private EntitySounds1122() {}

    /** The event after the mods' handlers, or null when one wants no sound. */
    public static PlaySoundAtEntityEvent asked(Entity entity, SoundEvent sound, SoundCategory category, float volume, float pitch) {
        var event = new PlaySoundAtEntityEvent(entity, sound, category, volume, pitch);
        if (!MinecraftForge.EVENT_BUS.mcc$hasListeners(PlaySoundAtEntityEvent.class)) return event;
        return ForgeEvents1122.post(event) || event.getSound() == null ? null : event;
    }

    static void ask(Entity entity, PlayLevelSoundEvent sound) {
        if (sound.getSound() == null || !MinecraftForge.EVENT_BUS.mcc$hasListeners(PlaySoundAtEntityEvent.class)) return;
        SoundEvent legacy = Sounds1122.legacy(sound.getSound().value());
        if (legacy == null) return;
        var category = SoundCategory.mcc$of(sound.getSource());
        var event = asked(entity, legacy, category, sound.getNewVolume(), sound.getNewPitch());
        if (event == null) {
            ((net.neoforged.bus.api.ICancellableEvent) sound).setCanceled(true);
            return;
        }
        if (event.getSound() != legacy) {
            var modern = event.getSound().mcc$event();
            if (modern != null) sound.setSound(Holder.direct(modern));
        }
        if (event.getCategory() != null && event.getCategory() != category) sound.setSource(event.getCategory().mcc$modern());
        sound.setNewVolume(event.getVolume());
        sound.setNewPitch(event.getPitch());
    }

    @Override
    public void ask(net.minecraft.world.entity.Entity from, Player except, PlayLevelSoundEvent.AtPosition sound) {
        ask(except == null ? null : EntityBridge1122.wrap(except), sound);
    }
}
