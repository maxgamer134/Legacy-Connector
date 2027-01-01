package org.kylebeep.legacyconnector.v1_7_10.bridge;

import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.net.minecraft.item.ItemRecord;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.level.LevelAccessor;
import org.kylebeep.legacyconnector.core.Ids;

/**
 * Legacy music discs in the native jukebox song registry. 1.7.10 played a record by the item id of the disc (world effect 1005, stopped with 0);
 * the modern level event takes the registry id of a {@link JukeboxSong}. A vanilla disc has its song already; a mod's disc ({@link ItemRecord}
 * subclasses, whose sound is {@code getRecordResource("records." + name)}) gets one generated into the data pack, so a machine that plays and
 * stops records through the world effect (an automatic jukebox) starts and stops the real streaming sound.
 */
public final class Records1710 {
    private Records1710() {}

    private static ResourceLocation key(ItemRecord disc) {
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "records/" + Ids.normalizePath(disc.recordName));
    }

    /** The song key of a mod disc, for the item's {@code jukebox_playable} component (null for vanilla discs, which have their own). */
    public static net.minecraft.resources.ResourceKey<JukeboxSong> songKey(Object item) {
        if (!(item instanceof ItemRecord disc) || disc.mcc$vanilla != null) return null;
        // A disc with its own onItemUse starts its music itself (it picks the track by metadata and tells the clients); jukebox_playable would
        // make the modern jukebox take the disc first, with a song that does not exist, and the mod's code would never run.
        // Without a name (one item for several songs) there is no song to look for either.
        if (nameless(disc) || usesOwnPlayback(disc)) return null;
        return net.minecraft.resources.ResourceKey.create(Registries.JUKEBOX_SONG, key(disc));
    }

    private static boolean nameless(ItemRecord disc) {
        return disc.recordName == null || disc.recordName.isEmpty();
    }

    private static boolean usesOwnPlayback(ItemRecord disc) {
        for (Class<?> c = disc.getClass(); c != null && c != ItemRecord.class; c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(c, m -> m.name().equals("onItemUse") && m.count() == 10)) return true;
        }
        return false;
    }

    /** What the disc of a song calls itself now; null when the song is of no 1.7.10 disc. Of discs with one name the last, as {@code getRecord} answers. */
    public static String nameNow(ResourceLocation song) {
        ItemRecord found = null;
        if (song.getPath().startsWith("records/")) {
            for (ItemRecord disc : ItemRecord.mcc$all()) if (disc.mcc$vanilla == null && !nameless(disc) && song.equals(key(disc))) found = disc;
        }
        return found == null ? null : found.getRecordNameLocal();
    }

    /** The item id of the disc with this song, or 0. */
    public static int discOf(net.minecraft.world.level.Level level, int song) {
        for (ItemRecord disc : ItemRecord.mcc$all()) {
            int id = legacyconnector.v1_7_10.net.minecraft.item.Item.getIdFromItem(disc);
            if (id != 0 && songId(level, id) == song) return id;
        }
        return 0;
    }

    /** The registry id of the song of a legacy disc item id, or -1 when the item is no disc or the level does not know its song. */
    public static int songId(LevelAccessor level, int legacyItemId) {
        if (level == null) return -1;
        try {
            var item = ItemBridge.byId(legacyItemId);
            if (!(item instanceof ItemRecord disc)) return -1;
            var registry = level.registryAccess().registryOrThrow(Registries.JUKEBOX_SONG);
            if (disc.mcc$vanilla != null) {
                var stack = ItemBridge.toModern(item, 1, 0);
                var song = JukeboxSong.fromStack(level.registryAccess(), stack);
                return song.isPresent() ? registry.getId(song.get().value()) : -1;
            }
            var holder = registry.getHolder(key(disc));
            return holder.isPresent() ? registry.getId(holder.get().value()) : -1;
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }

    /** Data pack: one song per mod disc. */
    public static void contribute(Map<String, Supplier<byte[]>> out) {
        for (ItemRecord disc : ItemRecord.mcc$all()) {
            if (disc.mcc$vanilla != null || nameless(disc) || usesOwnPlayback(disc)) continue;
            try {
                String sound = SoundBridge.soundOrSilence(disc.getRecordResource("records." + disc.recordName).toString()).getLocation().toString();
                JsonObject json = new JsonObject();
                JsonObject event = new JsonObject();
                event.addProperty("sound_id", sound);
                json.add("sound_event", event);
                JsonObject description = new JsonObject();
                String key = "item.record." + disc.recordName + ".desc", text = null;
                try {
                    text = disc.getRecordNameLocal(); // what the old game showed when it began to play; mods answer with a text of their own
                } catch (RuntimeException | LinkageError e) {
                    // a client-only override
                }
                description.addProperty("translate", key);
                if (text != null && !text.isEmpty() && !text.equals(key)) description.addProperty("fallback", text);
                json.add("description", description);
                // A legacy jukebox never timed out a disc (the machine stops it itself); the stream ends at its end of file.
                json.addProperty("length_in_seconds", 100000000F);
                json.addProperty("comparator_output", 1);
                byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
                ResourceLocation id = key(disc);
                out.put("data/" + id.getNamespace() + "/jukebox_song/" + id.getPath() + ".json", () -> bytes);
            } catch (RuntimeException | LinkageError e) {
                // a disc whose sound cannot be named has no song
            }
        }
    }
}
