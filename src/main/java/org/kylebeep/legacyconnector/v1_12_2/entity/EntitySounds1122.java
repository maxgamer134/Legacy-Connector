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
 * left out as its entity: null for a mob's sound and for most others. That is the server's; a client posted it for its player's own {@code playSound} only.
 */
public final class EntitySounds1122 implements EntitySounds.Lane {
    public static final EntitySounds1122 LANE = new EntitySounds1122();

    private EntitySounds1122() {}

    /** Whether a mod for 1.8 is there, whose client asked and told as its server did. Looked up at the first sound of a client, long after loading. */
    private static Boolean before19;

    /** Whether 1.12.2 posted no event and told no listener of a sound at a place: its client's world had a {@code playSound} of its own. */
    public static boolean quiet(net.minecraft.world.level.Level level) {
        if (level == null || !level.isClientSide()) return false;
        if (before19 == null) {
            before19 = org.kylebeep.legacyconnector.core.LegacyMods.all().stream().anyMatch(m -> m.minecraftVersion().startsWith("1.8"));
        }
        return !before19;
    }

    /** The event after the mods' handlers, or null when one wants no sound. */
    public static PlaySoundAtEntityEvent asked(Entity entity, SoundEvent sound, SoundCategory category, float volume, float pitch) {
        var event = new PlaySoundAtEntityEvent(entity, sound, category, volume, pitch);
        if (!MinecraftForge.EVENT_BUS.mcc$hasListeners(PlaySoundAtEntityEvent.class)) return event;
        return ForgeEvents1122.post(event) || event.getSound() == null ? null : event;
    }

    static void ask(Entity entity, PlayLevelSoundEvent sound) {
        if (quiet(sound.getLevel()) && !(sound instanceof PlayLevelSoundEvent.AtEntity at && at.getEntity() instanceof Player own && own.isLocalPlayer())) return;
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
