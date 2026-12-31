package org.kylebeep.legacyconnector.v1_7_10.bridge;

import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.event.entity.PlaySoundAtEntityEvent;
import net.minecraft.core.Holder;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;
import org.kylebeep.legacyconnector.core.EntitySounds;

/**
 * {@code PlaySoundAtEntityEvent} of 1.4.7 to 1.7.10. Forge posted it in {@code World.playSoundAtEntity}, {@code World.playSoundToNearExcept} and
 * {@code EntityPlayerSP.playSound}, on both sides, and took only the name from it: the new volume and pitch were never read.
 */
public final class EntitySounds1710 implements EntitySounds.Lane {
    public static final EntitySounds1710 LANE = new EntitySounds1710();

    private EntitySounds1710() {}

    /** The name to play after the mods' handlers, or null for no sound. */
    public static String asked(Entity entity, String name, float volume, float pitch) {
        if (!MinecraftForge.EVENT_BUS.mcc$hasListeners(PlaySoundAtEntityEvent.class)) return name;
        var event = new PlaySoundAtEntityEvent(entity, name, volume, pitch);
        return MinecraftForge.EVENT_BUS.post(event) ? null : event.name;
    }

    /** Whether a handler's mod was written for a game before 1.7, which had other names for some sounds. */
    static java.util.function.Predicate<Class<?>> before17 = handler -> before17(org.kylebeep.legacyconnector.util.LegacyCallers.writtenFor(handler));

    static boolean before17(String version) {
        return version.matches("1\\.[0-6](\\..*)?");
    }

    /** The event for the handlers of one side of 1.7 only. */
    @legacyconnector.v1_7_10.cpw.mods.fml.common.eventhandler.Cancelable
    private static final class Told extends PlaySoundAtEntityEvent implements org.kylebeep.legacyconnector.core.event.SomeListeners {
        private final boolean old;

        Told(Entity entity, String name, float volume, float pitch, boolean old) {
            super(entity, name, volume, pitch);
            this.old = old;
        }

        @Override
        public boolean mcc$reaches(Class<?> listener) {
            return before17.test(listener) == old;
        }
    }

    /** As {@link #asked(Entity, String, float, float)} for a sound that had another name before 1.7: those mods are asked first, by that name. */
    static String asked(Entity entity, String oldName, String name, float volume, float pitch) {
        if (oldName.equals(name)) return asked(entity, name, volume, pitch);
        var first = new Told(entity, oldName, volume, pitch, true);
        if (MinecraftForge.EVENT_BUS.post(first) || first.name == null) return null;
        var second = new Told(entity, first.name.equals(oldName) ? name : first.name, volume, pitch, false);
        return MinecraftForge.EVENT_BUS.post(second) ? null : second.name;
    }

    /** A sound of today's game: the handlers hear its old name. */
    static void ask(net.minecraft.world.entity.Entity from, PlayLevelSoundEvent sound) {
        if (from == null || sound.getSound() == null || !MinecraftForge.EVENT_BUS.mcc$hasListeners(PlaySoundAtEntityEvent.class)) return;
        Entity entity = EntityBridge.wrap(from);
        if (entity == null) return;
        var key = sound.getSound().value().getLocation();
        String name = key.getNamespace().equals("minecraft") ? SoundNames1710.of(key) : key.toString();
        String oldName = key.getNamespace().equals("minecraft") ? SoundNames1710.before17(key) : name;
        String answer = asked(entity, oldName, name, sound.getOriginalVolume(), sound.getOriginalPitch());
        if (answer == null || answer.isEmpty()) {
            ((net.neoforged.bus.api.ICancellableEvent) sound).setCanceled(true);
        } else if (!answer.equals(name)) {
            var replaced = SoundBridge.soundOrSilence(answer);
            if (replaced != null) sound.setSound(Holder.direct(replaced));
        }
    }

    @Override
    public void ask(net.minecraft.world.entity.Entity from, Player except, PlayLevelSoundEvent.AtPosition sound) {
        ask(from, sound);
    }
}
