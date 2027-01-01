package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LegacyFormatPacksTest {
    private static final String SOUNDS = """
            {
              "records.qwertygiy.banjolic": {"category": "record", "sounds": [{"name": "music/dragoncalm_qwertygiy_Banjolic", "stream": true}]},
              "Music.Random": {"category": "music", "sounds": ["music/random_qwertygiy_Onion", "minecraft:music/game/calm1", "OtherMod:Sub/File"]}
            }
            """;

    @Test
    void onlyOldPackFormatsAreAdapted() {
        assertEquals(1, LegacyFormatPacks.legacyFormat(meta("{\"pack\":{\"pack_format\":1,\"description\":\"x\"}}")));
        assertEquals(3, LegacyFormatPacks.legacyFormat(meta("{\"pack\":{\"pack_format\":3,\"description\":\"x\"}}")));
        assertEquals(-1, LegacyFormatPacks.legacyFormat(meta("{\"pack\":{\"pack_format\":4,\"description\":\"x\"}}")));
        assertEquals(-1, LegacyFormatPacks.legacyFormat(meta("{\"pack\":{\"pack_format\":34,\"description\":\"x\"}}")));
        // a modern pack that also names old formats is the game's own business
        assertEquals(-1, LegacyFormatPacks.legacyFormat(meta("{\"pack\":{\"pack_format\":3,\"supported_formats\":[3,34],\"description\":\"x\"}}")));
        assertEquals(-1, LegacyFormatPacks.legacyFormat(meta("{\"pack\":{\"pack_format\":3},\"overlays\":{\"entries\":[]}}")));
        assertEquals(-1, LegacyFormatPacks.legacyFormat(meta("not json")));
    }

    @Test
    void assetPathsAreLowerCasedAndSanitized() {
        assertEquals("assets/hardcoreenderexpansion/sounds/music/dragoncalm_qwertygiy_banjolic.ogg",
                LegacyFormatPacks.modernAssetPath("assets/hardcoreenderexpansion/sounds/music/dragoncalm_qwertygiy_Banjolic.ogg"));
        assertEquals("assets/mymod/textures/blocks/a_b.png", LegacyFormatPacks.modernAssetPath("assets/MyMod/textures/Blocks/A B.png"));
        assertNull(LegacyFormatPacks.modernAssetPath("pack.mcmeta"));
        assertNull(LegacyFormatPacks.modernAssetPath("assets/"));
        assertNull(LegacyFormatPacks.modernAssetPath("assets/ns/"));
    }

    @Test
    void aFileAndTheSoundThatNamesItShareTheirFolder() {
        assertEquals("assets/my.mod/sounds/x.ogg", LegacyFormatPacks.modernAssetPath("assets/My.Mod/sounds/X.ogg"));
        JsonObject out = sounds(LegacyFormatPacks.convertSounds(bytes("{\"a\":{\"sounds\":[\"My.Mod:X\"]}}"), "minecraft", 1));
        assertEquals("my.mod:x", out.getAsJsonObject("a").getAsJsonArray("sounds").get(0).getAsString());
    }

    @Test
    void soundNamesTakeTheFilesNamespaceInFormatOne() {
        JsonObject out = sounds(LegacyFormatPacks.convertSounds(bytes(SOUNDS), "hardcoreenderexpansion", 1));
        JsonObject record = out.getAsJsonObject("records.qwertygiy.banjolic");
        assertEquals("hardcoreenderexpansion:music/dragoncalm_qwertygiy_banjolic", record.getAsJsonArray("sounds").get(0).getAsJsonObject().get("name").getAsString());
        assertTrue(record.getAsJsonArray("sounds").get(0).getAsJsonObject().get("stream").getAsBoolean());
        assertFalse(record.has("category"));
        assertEquals("record", record.get("legacy_category").getAsString());
        var random = out.getAsJsonObject("music.random").getAsJsonArray("sounds");
        assertEquals("hardcoreenderexpansion:music/random_qwertygiy_onion", random.get(0).getAsString());
        assertEquals("minecraft:music/game/calm1", random.get(1).getAsString());
        assertEquals("othermod:sub/file", random.get(2).getAsString());
    }

    @Test
    void soundNamesStayVanillaFromFormatTwo() {
        JsonObject out = sounds(LegacyFormatPacks.convertSounds(bytes(SOUNDS), "hardcoreenderexpansion", 2));
        assertEquals("minecraft:music/random_qwertygiy_onion", out.getAsJsonObject("music.random").getAsJsonArray("sounds").get(0).getAsString());
    }

    @Test
    void malformedSoundsJsonIsKept() {
        byte[] bad = bytes("{ not json");
        assertSame(bad, LegacyFormatPacks.convertSounds(bad, "ns", 1));
    }

    @Test
    void zipPackServesItsFilesUnderModernNames(@TempDir Path dir) throws Exception {
        Path zip = dir.resolve("Legacy Music.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            put(out, "pack.mcmeta", "{\"pack\":{\"pack_format\":1,\"description\":\"old\"}}");
            put(out, "assets/hardcoreenderexpansion/sounds.json", SOUNDS);
            put(out, "assets/hardcoreenderexpansion/sounds/music/dragoncalm_qwertygiy_Banjolic.ogg", "OggS banjolic");
            put(out, "assets/hardcoreenderexpansion/sounds/music/random_qwertygiy_Onion.ogg", "OggS onion");
        }
        Pack.ResourcesSupplier original = new Pack.ResourcesSupplier() {
            @Override public PackResources openPrimary(PackLocationInfo location) { throw new AssertionError("the legacy pack must not use the game's supplier"); }
            @Override public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) { throw new AssertionError(); }
        };
        Pack.ResourcesSupplier adapted = LegacyFormatPacks.adapt(zip, original);
        assertNotSame(original, adapted);
        PackLocationInfo info = new PackLocationInfo("file/Legacy Music.zip", Component.literal("Legacy Music"), PackSource.DEFAULT, Optional.empty());
        try (PackResources pack = adapted.openPrimary(info)) {
            assertNotNull(pack.getRootResource("pack.mcmeta"));
            assertEquals(java.util.Set.of("hardcoreenderexpansion"), pack.getNamespaces(PackType.CLIENT_RESOURCES));
            ResourceLocation file = ResourceLocation.fromNamespaceAndPath("hardcoreenderexpansion", "sounds/music/dragoncalm_qwertygiy_banjolic.ogg");
            assertEquals("OggS banjolic", read(pack.getResource(PackType.CLIENT_RESOURCES, file)));
            assertNull(pack.getResource(PackType.SERVER_DATA, file));
            JsonObject json = sounds(read(pack.getResource(PackType.CLIENT_RESOURCES, ResourceLocation.fromNamespaceAndPath("hardcoreenderexpansion", "sounds.json"))).getBytes(StandardCharsets.UTF_8));
            assertEquals("hardcoreenderexpansion:music/random_qwertygiy_onion", json.getAsJsonObject("music.random").getAsJsonArray("sounds").get(0).getAsString());
            List<ResourceLocation> listed = new ArrayList<>();
            pack.listResources(PackType.CLIENT_RESOURCES, "hardcoreenderexpansion", "sounds", (id, data) -> listed.add(id));
            assertEquals(List.of(
                    ResourceLocation.fromNamespaceAndPath("hardcoreenderexpansion", "sounds/music/dragoncalm_qwertygiy_banjolic.ogg"),
                    ResourceLocation.fromNamespaceAndPath("hardcoreenderexpansion", "sounds/music/random_qwertygiy_onion.ogg")), listed);
        }
    }

    @Test
    void modernPackKeepsTheGamesSupplier(@TempDir Path dir) throws Exception {
        Path folder = dir.resolve("modern");
        Files.createDirectories(folder);
        Files.writeString(folder.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":34,\"description\":\"new\"}}");
        Pack.ResourcesSupplier original = new Pack.ResourcesSupplier() {
            @Override public PackResources openPrimary(PackLocationInfo location) { return null; }
            @Override public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) { return null; }
        };
        assertSame(original, LegacyFormatPacks.adapt(folder, original));
    }

    /** The game finds the data packs of a world through the same detector. */
    @Test
    void aDataPackThatNamesAnOldFormatIsTheGamesOwn(@TempDir Path dir) throws Exception {
        Pack.ResourcesSupplier original = new Pack.ResourcesSupplier() {
            @Override
            public PackResources openPrimary(PackLocationInfo location) {
                throw new AssertionError();
            }

            @Override
            public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) {
                throw new AssertionError();
            }
        };
        Path zip = dir.resolve("data.zip"), folder = Files.createDirectories(dir.resolve("folder"));
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            put(out, "pack.mcmeta", "{\"pack\":{\"pack_format\":1,\"description\":\"x\"}}");
            put(out, "data/mine/recipe/a.json", "{}");
        }
        Files.writeString(folder.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":1,\"description\":\"x\"}}");
        assertNotSame(original, LegacyFormatPacks.adapt(folder, original), "nothing but assets: an old resource pack");
        Files.createDirectories(folder.resolve("data/mine"));
        assertSame(original, LegacyFormatPacks.adapt(zip, original));
        assertSame(original, LegacyFormatPacks.adapt(folder, original));
    }

    private static void put(ZipOutputStream out, String name, String text) throws Exception {
        out.putNextEntry(new ZipEntry(name));
        out.write(bytes(text));
        out.closeEntry();
    }

    private static String read(net.minecraft.server.packs.resources.IoSupplier<InputStream> data) throws Exception {
        assertNotNull(data);
        try (InputStream in = data.get()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static JsonObject sounds(byte[] json) {
        return JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static byte[] meta(String text) {
        return bytes(text);
    }

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** A mod id may hold a dot and its modern name may not: old code asks with one name, the files of the mod name each other with the other. */
    @Test
    void aFolderWithADotIsServedUnderBothNames(@TempDir Path dir) throws Exception {
        Path zip = dir.resolve("dots.zip");
        try (ZipOutputStream out = new ZipOutputStream(Files.newOutputStream(zip))) {
            put(out, "pack.mcmeta", "{\"pack\":{\"pack_format\":1,\"description\":\"old\"}}");
            put(out, "assets/My.Mod/model/Blade.png", "blade");
        }
        PackLocationInfo info = new PackLocationInfo("file/dots.zip", Component.literal("dots"), PackSource.DEFAULT, Optional.empty());
        Pack.ResourcesSupplier original = new Pack.ResourcesSupplier() {
            @Override public PackResources openPrimary(PackLocationInfo location) { throw new AssertionError("the legacy pack must not use the game's supplier"); }
            @Override public PackResources openFull(PackLocationInfo location, Pack.Metadata metadata) { throw new AssertionError(); }
        };
        try (PackResources pack = LegacyFormatPacks.adapt(zip, original).openPrimary(info)) {
            for (String ns : new String[] {"my.mod", "my_mod"}) {
                var data = pack.getResource(PackType.CLIENT_RESOURCES, ResourceLocation.fromNamespaceAndPath(ns, "model/blade.png"));
                assertNotNull(data, ns);
                assertEquals("blade", read(data));
            }
            assertEquals(java.util.Set.of("my.mod", "my_mod"), pack.getNamespaces(PackType.CLIENT_RESOURCES));
        }
    }
}
