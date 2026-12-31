package org.kylebeep.legacyconnector.core;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.PlayLevelSoundEvent;

/**
 * The sounds the game plays at a place, asked of old mods' {@code PlaySoundAtEntityEvent}. Forge up to 1.18 posted that event for them: up to 1.7.10
 * with the entity that makes the sound, from 1.9 on with the player who is left out (often null). Today's game plays most sounds of an entity at its
 * place, and the event for a place names neither, so the entity is noted while it plays its sound and the player is taken from the call.
 */
public final class EntitySounds {
    /** What one version's mods make of a sound; the answers go into the event. */
    public interface Lane {
        /**
         * @param from the entity that plays its own sound, or null
         * @param except the player who does not get the sound, or null
         */
        void ask(Entity from, Player except, PlayLevelSoundEvent.AtPosition sound);
    }

    private record Note(Entity from, Lane told) {}

    private static final Lane[] NONE = {};
    private static volatile Lane[] lanes = NONE;
    private static final ThreadLocal<Note> NOTE = new ThreadLocal<>();

    private EntitySounds() {}

    public static synchronized void add(Lane lane) {
        for (Lane l : lanes) if (l == lane) return;
        Lane[] next = java.util.Arrays.copyOf(lanes, lanes.length + 1);
        next[lanes.length] = lane;
        lanes = next;
    }

    static synchronized void remove(Lane lane) {
        lanes = java.util.Arrays.stream(lanes).filter(l -> l != lane).toArray(Lane[]::new);
    }

    static synchronized void clear() {
        lanes = NONE;
    }

    /** Plays a sound of the entity's own. */
    public static void from(Entity entity, Runnable play) {
        if (lanes.length == 0) play.run();
        else noted(new Note(entity, null), play);
    }

    /** Plays a sound the lane's mods were asked about already. */
    public static void told(Lane lane, Runnable play) {
        if (lanes.length == 0) play.run();
        else noted(new Note(null, lane), play);
    }

    /** Runs what may play sounds of its own while an entity's is being played. */
    static void aside(Runnable others) {
        if (NOTE.get() == null) others.run();
        else noted(null, others);
    }

    private static void noted(Note note, Runnable play) {
        Note outer = NOTE.get();
        restore(note);
        try {
            play.run();
        } finally {
            restore(outer);
        }
    }

    private static void restore(Note note) {
        if (note == null) NOTE.remove();
        else NOTE.set(note);
    }

    /** After the game's own event for a sound at a place, in both the server's and the client's level. */
    public static PlayLevelSoundEvent.AtPosition ask(PlayLevelSoundEvent.AtPosition sound, Player except) {
        Lane[] asked = lanes;
        if (asked.length == 0) return sound;
        Note note = NOTE.get();
        NOTE.remove(); // the note is for this sound only: a handler that plays another one is not the entity
        try {
            for (Lane lane : asked) {
                if (sound.isCanceled() || sound.getSound() == null) break;
                if (note == null || note.told != lane) lane.ask(note == null ? null : note.from, except, sound);
            }
        } finally {
            restore(note);
        }
        return sound;
    }
}
