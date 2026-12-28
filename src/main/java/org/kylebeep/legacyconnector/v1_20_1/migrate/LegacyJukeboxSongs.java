package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import net.minecraft.world.item.EitherHolder;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxPlayable;
import net.minecraft.world.item.JukeboxSong;
import net.neoforged.neoforge.event.ModifyDefaultComponentsEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Music discs of translated 1.20.1 mods. 1.20.1 played a {@code RecordItem} through the item class; 1.21.1 plays any item that carries the
 * {@code jukebox_playable} component, naming a {@code jukebox_song} entry of a data pack. Both halves are produced the way a native mod provides them: a
 * generated data pack file per {@link LegacyRecordItem} ({@code data/<ns>/jukebox_song/<item>.json}: sound, description, length, comparator output) and the
 * default component of the item ({@link ModifyDefaultComponentsEvent}), so vanilla's jukebox, comparators and the "now playing" overlay work for the disc.
 * The song is named after the item.
 */
public final class LegacyJukeboxSongs {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Jukebox1201");

    private LegacyJukeboxSongs() {}

    /** The legacy disc whose song this is (the song is named after the item), or null. */
    public static LegacyRecordItem discOf(net.minecraft.core.Holder<JukeboxSong> song) {
        if (song == null) return null;
        return song.unwrapKey().map(k -> BuiltInRegistries.ITEM.getValue(k.identifier()) instanceof LegacyRecordItem disc ? disc : null).orElse(null);
    }

    /** Mod bus listener of the runtime: the default {@code jukebox_playable} component of every legacy disc. */
    public static void onModifyDefaultComponents(ModifyDefaultComponentsEvent event) {
        for (Item item : event.getAllItems().toList()) {
            if (!(item instanceof LegacyRecordItem)) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            ResourceKey<JukeboxSong> song = ResourceKey.create(Registries.JUKEBOX_SONG, id);
            event.modify(item, builder -> builder.set(DataComponents.JUKEBOX_PLAYABLE, new JukeboxPlayable(new EitherHolder<>(song), true)));
        }
    }

    /** {@code GeneratedPack.Contributor}: the song entry of every registered legacy disc. */
    public static void contribute(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        for (Item item : BuiltInRegistries.ITEM) {
            if (!(item instanceof LegacyRecordItem disc)) continue;
            Identifier id = BuiltInRegistries.ITEM.getKey(item);
            try {
                byte[] json = song(id, disc).toString().getBytes(StandardCharsets.UTF_8);
                out.put("data/" + id.getNamespace() + "/jukebox_song/" + id.getPath() + ".json", () -> json);
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("disc {} could not be converted to a jukebox song: {}", id, ex.toString());
            }
        }
    }

    /** The {@code jukebox_song} JSON of a disc: sound event id, description line, length in seconds, comparator output (0 to 15). */
    static JsonObject song(Identifier id, LegacyRecordItem disc) {
        net.minecraft.sounds.SoundEvent event = disc.getSound();
        if (event == null) throw new IllegalStateException("disc " + id + " has no sound event");
        Identifier registered = BuiltInRegistries.SOUND_EVENT.getKey(event);
        // up to 1.20.1 a disc played its SoundEvent object by its location, registered or not (a mod may only construct it); 1.21.1's song names the
        // event by id or holds it inline, as an unregistered one has to be
        Identifier sound = registered != null ? registered : event.location();
        int length = disc.getLengthInTicks();
        if (!disc.isLengthGiven()) {
            // 1.16 to 1.18 discs had no length: the jukebox played until the sound ended, so the song lasts as long as its sound file
            int fromFile = soundLengthTicks(sound);
            if (fromFile > 0) length = fromFile;
            else LOG.info("disc {}: the length of sound {} could not be read, {} s stands in", id, sound, length / 20);
        }
        JsonObject json = song(sound, disc.getDescriptionId() + ".desc", length, disc.getAnalogOutput());
        if (registered == null) json.add("sound_event", inlineSoundEvent(sound));
        return json;
    }

    /** A sound event written inline ({@code SoundEvent.DIRECT_CODEC}): the event of that location with the default range. */
    static JsonObject inlineSoundEvent(Identifier location) {
        JsonObject inline = new JsonObject();
        inline.addProperty("sound_id", location.toString());
        return inline;
    }

    /** Ticks of the first sound file of a sound event (its {@code sounds.json} entry in a mod's assets, an Ogg Vorbis file), rounded up; 0 when unknown. */
    static int soundLengthTicks(Identifier event) {
        try {
            java.nio.file.Path file = soundFile(event, 0);
            if (file == null) return 0;
            double seconds = oggVorbisSeconds(java.nio.file.Files.readAllBytes(file));
            return seconds > 0 ? (int) Math.ceil(seconds * 20) : 0;
        } catch (java.io.IOException | RuntimeException e) {
            LOG.debug("sound length of {}: {}", event, e.toString());
            return 0;
        }
    }

    private static java.nio.file.Path soundFile(Identifier event, int depth) throws java.io.IOException {
        if (depth > 3) return null;
        java.nio.file.Path soundsJson = modAsset(event.getNamespace(), "sounds.json");
        if (soundsJson == null) return null;
        JsonObject all = com.google.gson.JsonParser.parseString(java.nio.file.Files.readString(soundsJson)).getAsJsonObject();
        JsonObject entry = all.has(event.getPath()) ? all.getAsJsonObject(event.getPath()) : null;
        if (entry == null || !entry.has("sounds") || entry.getAsJsonArray("sounds").isEmpty()) return null;
        com.google.gson.JsonElement first = entry.getAsJsonArray("sounds").get(0);
        String name;
        boolean isEvent = false;
        if (first.isJsonObject()) {
            name = first.getAsJsonObject().get("name").getAsString();
            isEvent = first.getAsJsonObject().has("type") && "event".equals(first.getAsJsonObject().get("type").getAsString());
        } else {
            name = first.getAsString();
        }
        Identifier target = name.contains(":") ? Identifier.parse(name) : Identifier.fromNamespaceAndPath(event.getNamespace(), name);
        if (isEvent) return soundFile(target, depth + 1);
        return modAsset(target.getNamespace(), "sounds/" + target.getPath() + ".ogg");
    }

    /** A file under {@code assets/<namespace>/} of any loaded mod file (data packs on a server do not hold assets). */
    private static java.nio.file.Path modAsset(String namespace, String path) {
        String[] parts = ("assets/" + namespace + "/" + path).split("/");
        for (var info : net.neoforged.fml.ModList.get().getModFiles()) {
            java.nio.file.Path p = info.getFile().findResource(parts);
            if (p != null && java.nio.file.Files.isRegularFile(p)) return p;
        }
        return null;
    }

    /**
     * Length in seconds of an Ogg Vorbis stream: the granule position (samples) of its last page over the sample rate of its identification header;
     * 0 when the bytes are no Ogg Vorbis stream.
     */
    static double oggVorbisSeconds(byte[] data) {
        if (data.length < 58 || !isPage(data, 0)) return 0;
        int segments = data[26] & 0xFF;
        int packet = 27 + segments;
        if (packet + 16 > data.length || data[packet] != 1 || !"vorbis".equals(new String(data, packet + 1, 6, StandardCharsets.US_ASCII))) return 0;
        long rate = le(data, packet + 12, 4);
        if (rate <= 0) return 0;
        for (int i = data.length - 27; i >= 0; i--) {
            if (!isPage(data, i)) continue;
            long granule = le(data, i + 6, 8);
            if (granule > 0) return granule / (double) rate;
        }
        return 0;
    }

    private static boolean isPage(byte[] d, int i) {
        return i + 27 <= d.length && d[i] == 'O' && d[i + 1] == 'g' && d[i + 2] == 'g' && d[i + 3] == 'S' && d[i + 4] == 0;
    }

    private static long le(byte[] d, int at, int n) {
        long v = 0;
        for (int k = n - 1; k >= 0; k--) v = (v << 8) | (d[at + k] & 0xFF);
        return v;
    }

    /** Pure form of {@link #song(Identifier, LegacyRecordItem)} (unit tests). */
    static JsonObject song(Identifier sound, String descriptionKey, int lengthInTicks, int analogOutput) {
        JsonObject json = new JsonObject();
        json.addProperty("sound_event", sound.toString());
        JsonObject description = new JsonObject();
        description.addProperty("translate", descriptionKey);
        json.add("description", description);
        json.addProperty("length_in_seconds", Math.max(1, lengthInTicks) / 20.0f);
        json.addProperty("comparator_output", Math.max(0, Math.min(15, analogOutput)));
        return json;
    }
}
