package org.kylebeep.legacyconnector.v1_12_2.bridge;

import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import legacyconnector.v1_12_2.net.minecraft.item.ItemRecord;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.JukeboxSong;

/** 1.12.2 mod music discs: a generated native jukebox song per disc, and the item's {@code jukebox_playable} component pointing at it. */
public final class Records1122 {
    private Records1122() {}

    /** The songs by disc: a disc keeps the one its item was registered with, whatever its sound answers later. */
    private static final Map<ItemRecord, ResourceLocation> KEYS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** 1.12.2's jukebox took every {@code ItemRecord}. Null for the game's own discs, which have their songs. */
    private static ResourceLocation key(ItemRecord disc) {
        if (disc.mcc$vanillaModern != null) return null;
        ResourceLocation key = KEYS.get(disc);
        if (key == null && (key = find(disc)) != null) KEYS.put(disc, key);
        return key;
    }

    private static net.minecraft.sounds.SoundEvent event(ItemRecord disc) {
        var sound = disc.getSound();
        return sound == null ? null : sound.mcc$event();
    }

    private static ResourceLocation find(ItemRecord disc) {
        var event = event(disc);
        var loc = event == null ? null : event.getLocation();
        if (loc == null || loc.getNamespace().equals("minecraft")) {
            // a mod's disc with a sound of the game (any sound, not only another disc's) or with none, which was silent: a song of its own by the item's name.
            // One that has code of its own for the click may start its music itself; the modern jukebox would take it before that runs.
            var name = disc.getRegistryName();
            return name == null || usesOwnPlayback(disc) ? null : ResourceLocation.fromNamespaceAndPath("legacyconnector",
                    "records1122/item/" + org.kylebeep.legacyconnector.core.Ids.normalizePath(name.getNamespace() + "/" + name.getPath()));
        }
        return ResourceLocation.fromNamespaceAndPath("legacyconnector", "records1122/" + loc.getNamespace() + "/" + loc.getPath());
    }

    private static boolean usesOwnPlayback(ItemRecord disc) {
        for (Class<?> c = disc.getClass(); c != null && c != ItemRecord.class; c = c.getSuperclass()) {
            if (org.kylebeep.legacyconnector.util.OwnMethods.declaresAny(c, m -> m.name().equals("onItemUse") && m.count() == 8)) return true;
        }
        return false;
    }

    public static ResourceKey<JukeboxSong> songKey(Object item) {
        if (!(item instanceof ItemRecord disc)) return null;
        var id = key(disc);
        return id == null ? null : ResourceKey.create(Registries.JUKEBOX_SONG, id);
    }

    /** What the disc of a song calls itself now; null when the song is of no 1.12.2 disc. Of discs with one sound the last, as {@code getBySound} answers. */
    public static String nameNow(ResourceLocation song) {
        ItemRecord found = null;
        if (song.getPath().startsWith("records1122/")) for (ItemRecord disc : ItemRecord.mcc$all()) if (song.equals(key(disc))) found = disc;
        return found == null ? null : found.getRecordNameLocal();
    }

    /** The item id of the disc with this song, or 0. */
    public static int discOf(net.minecraft.world.level.Level level, int song) {
        for (ItemRecord disc : ItemRecord.mcc$all()) {
            int id = legacyconnector.v1_12_2.net.minecraft.item.Item.getIdFromItem(disc);
            if (id != 0 && songId(level, id) == song) return id;
        }
        return 0;
    }

    /**
     * The registry id of the song of a 1.12 disc item id (the data of its record level event), or -1 when the item is no disc or the
     * level does not know its song. Vanilla discs resolve to their own songs, mod discs to the generated ones.
     */
    public static int songId(net.minecraft.world.level.LevelAccessor level, int legacyItemId) {
        if (level == null) return -1;
        try {
            var item = legacyconnector.v1_12_2.net.minecraft.item.Item.getItemById(legacyItemId);
            if (!(item instanceof ItemRecord)) return -1;
            var stack = Stacks1122.toModern(new legacyconnector.v1_12_2.net.minecraft.item.ItemStack(item));
            var song = JukeboxSong.fromStack(level.registryAccess(), stack);
            return song.isPresent() ? level.registryAccess().registryOrThrow(Registries.JUKEBOX_SONG).getId(song.get().value()) : -1;
        } catch (RuntimeException | LinkageError e) {
            return -1;
        }
    }

    /**
     * The song's description: the language key the disc's {@code getRecordNameLocal} translates (mods override it with their own key, e.g.
     * {@code item.<modid>.record.<name>.desc}), so each client shows its own language, with the text it returned as the fallback.
     */
    private static JsonObject description(ItemRecord disc) {
        String key = disc.mcc$descriptionKey();
        String text = null;
        try {
            String[] used = new String[1];
            text = legacyconnector.v1_12_2.net.minecraft.util.text.translation.I18n.mcc$firstKey(used, disc::getRecordNameLocal);
            if (used[0] != null) key = used[0];
        } catch (RuntimeException | LinkageError e) {
            // a client-only override: the default key
        }
        JsonObject description = new JsonObject();
        description.addProperty("translate", key);
        if (text != null && !text.isEmpty() && !text.equals(key)) description.addProperty("fallback", text);
        return description;
    }

    public static void contribute(Map<String, Supplier<byte[]>> out) {
        for (ItemRecord disc : ItemRecord.mcc$all()) {
            try {
                ResourceLocation id = key(disc);
                if (id == null) continue;
                JsonObject json = new JsonObject();
                JsonObject event = new JsonObject();
                var sound = event(disc);
                event.addProperty("sound_id", (sound == null ? net.minecraft.sounds.SoundEvents.EMPTY : sound).getLocation().toString());
                json.add("sound_event", event);
                json.add("description", description(disc));
                json.addProperty("length_in_seconds", 100000000F);
                json.addProperty("comparator_output", 1);
                byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
                out.put("data/" + id.getNamespace() + "/jukebox_song/" + id.getPath() + ".json", () -> bytes);
            } catch (RuntimeException | LinkageError e) {
                // a disc whose sound cannot be named has no song
            }
        }
    }
}
