package org.kylebeep.legacyconnector.v1_12_2.entity;

import legacyconnector.v1_12_2.net.minecraft.util.SoundEvent;

/** Legacy sound events as modern ones (null stays silent). */
public final class Sounds1122 {
    private Sounds1122() {}

    public static net.minecraft.sounds.SoundEvent modern(SoundEvent sound) {
        return sound == null ? null : sound.mcc$event();
    }

    public static SoundEvent legacy(net.minecraft.sounds.SoundEvent sound) {
        if (sound == null) return null;
        // the name mods compare with (and the identity of the constant in SoundEvents): entity.endermen.teleport, not entity.enderman.teleport
        var id = org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122.legacySoundId(sound.location());
        var found = SoundEvent.REGISTRY.getObject(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.getNamespace(), id.getPath()));
        if (found == null) found = SoundEvent.mcc$named(sound.location());
        if (found != null) return found;
        SoundEvent made = new SoundEvent(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id.getNamespace(), id.getPath()));
        made.mcc$modern = sound;
        return made;
    }
}
