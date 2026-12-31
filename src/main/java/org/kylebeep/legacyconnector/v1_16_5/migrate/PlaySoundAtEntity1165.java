package org.kylebeep.legacyconnector.v1_16_5.migrate;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.neoforged.bus.api.ICancellableEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import net.neoforged.neoforge.event.entity.EntityEvent;

/**
 * Forge 36's {@code PlaySoundAtEntityEvent} (NeoForge: {@code PlayLevelSoundEvent.AtEntity}): posted on the game bus from NeoForge's event; the sound,
 * category, volume and pitch a mod sets are written back, and cancelling it cancels the sound.
 */
public class PlaySoundAtEntity1165 extends EntityEvent implements ICancellableEvent {
    private static boolean installed;

    private SoundEvent sound;
    private SoundSource category;
    private final float volume;
    private final float pitch;
    private float newVolume;
    private float newPitch;

    public static synchronized void install() {
        if (installed) return;
        installed = true;
        NeoForge.EVENT_BUS.addListener((PlayLevelSoundEvent.AtEntity event) -> ask(event.getEntity(), event));
        // Forge 36 and 40: a sound at a place too, with the player who is left out as the entity (often null)
        org.kylebeep.legacyconnector.core.EntitySounds.add((from, except, event) -> ask(except, event));
    }

    public PlaySoundAtEntity1165(Entity entity, SoundEvent sound, SoundSource category, float volume, float pitch) {
        super(entity);
        this.sound = sound;
        this.category = category;
        this.volume = volume;
        this.pitch = pitch;
        this.newVolume = volume;
        this.newPitch = pitch;
    }

    private static <E extends PlayLevelSoundEvent & ICancellableEvent> void ask(Entity entity, E event) {
        if (event.isCanceled() || event.getSound() == null) return;
        SoundEvent before = event.getSound().value();
        PlaySoundAtEntity1165 legacy = new PlaySoundAtEntity1165(entity, before, event.getSource(), event.getNewVolume(), event.getNewPitch());
        NeoForge.EVENT_BUS.post(legacy);
        if (legacy.isCanceled()) {
            event.setCanceled(true);
            return;
        }
        if (legacy.sound != before) event.setSound(legacy.sound == null ? null : BuiltInRegistries.SOUND_EVENT.wrapAsHolder(legacy.sound));
        event.setSource(legacy.category);
        event.setNewVolume(legacy.newVolume);
        event.setNewPitch(legacy.newPitch);
    }

    public SoundEvent getSound() {
        return sound;
    }

    public SoundSource getCategory() {
        return category;
    }

    public float getDefaultVolume() {
        return volume;
    }

    public float getDefaultPitch() {
        return pitch;
    }

    public float getVolume() {
        return newVolume;
    }

    public float getPitch() {
        return newPitch;
    }

    public void setSound(SoundEvent value) {
        this.sound = value;
    }

    public void setCategory(SoundSource category) {
        this.category = category;
    }

    public void setVolume(float value) {
        this.newVolume = value;
    }

    public void setPitch(float value) {
        this.newPitch = value;
    }

    public boolean isCancelable() {
        return true;
    }
}
