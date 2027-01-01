package org.kylebeep.legacyconnector.loader.resource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Up to 1.12.2 every file of a mod's archive was found on the class path and through the resource manager under the name it has there. */
class OwnFilesStayTest {
    private static Map<String, byte[]> convert(Map<String, String> files) {
        var converter = new LegacyResourceConverter();
        Map<String, byte[]> out = new LinkedHashMap<>();
        files.forEach((path, text) -> {
            byte[] data = text.getBytes(StandardCharsets.UTF_8);
            if (!converter.accept(path, data)) out.put(path, data);
        });
        out.putAll(converter.finish());
        return out;
    }

    @Test
    void whatIsMovedForTheGameIsStillWhereTheModPutIt() {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("assets/m/recipes/brick.json", "{\"a\":1}");
        files.put("assets/m/recipes/sub/_factories.json", "[ 1, 2 ]");
        files.put("assets/m/sound/mob/boom1.ogg", "old sound");
        var out = convert(files);
        files.forEach((path, text) -> assertArrayEquals(text.getBytes(StandardCharsets.UTF_8), out.get(path), path));
        assertTrue(out.containsKey("legacyconnector_legacy/assets/m/recipes/brick.json"));
        assertTrue(out.containsKey("assets/m/sounds/mob/boom1.ogg"));
    }

    @Test
    void anEmptyBlockStateIsKeptOutsideTheGamesReach() {
        var out = convert(Map.of("assets/m/blockstates/unused.json", " \n"));
        assertFalse(out.containsKey("assets/m/blockstates/unused.json"));
        assertArrayEquals(" \n".getBytes(StandardCharsets.UTF_8), out.get(LegacyResourceConverter.RAW_ROOT + "assets/m/blockstates/unused.json"));
    }

    /** The game reads neither from a mod's jar; the mod's own resource pack does. */
    @Test
    void theJarsPackFilesAreKeptOutsideTheGamesReach() {
        var out = convert(Map.of("pack.mcmeta", "{\"pack\":{\"pack_format\":3}}", "pack.png", "picture"));
        assertFalse(out.containsKey("pack.mcmeta") || out.containsKey("pack.png"));
        assertArrayEquals("picture".getBytes(StandardCharsets.UTF_8), out.get(LegacyResourceConverter.RAW_ROOT + "pack.png"));
        assertTrue(out.containsKey(LegacyResourceConverter.RAW_ROOT + "pack.mcmeta"));
    }

    /** The game's copy of an animation is mended; the mod's own code reads the file as it is in the archive. */
    @Test
    void aChangedAnimationFileIsKeptAsWritten() {
        String loose = "{ // slow\n\"animation\":{\"frames\":[0,1,]}}", strict = "{ \"animation\" : { \"frametime\" : 2 } }";
        var out = convert(Map.of("assets/m/textures/a.png.mcmeta", loose, "assets/m/textures/b.png.mcmeta", strict));
        assertArrayEquals(loose.getBytes(StandardCharsets.UTF_8), out.get(LegacyResourceConverter.WRITTEN_ROOT + "assets/m/textures/a.png.mcmeta"));
        assertTrue(LegacyResourceConverter.strictJson(out.get("assets/m/textures/a.png.mcmeta")));
        assertArrayEquals(strict.getBytes(StandardCharsets.UTF_8), out.get("assets/m/textures/b.png.mcmeta"), "nothing to mend");
        assertFalse(out.containsKey(LegacyResourceConverter.WRITTEN_ROOT + "assets/m/textures/b.png.mcmeta"));
    }

    /** In whatever folder: at its own path, or among the originals the lookups ask first. */
    @Test
    void noFileUnderAssetsIsLost() {
        Map<String, String> files = new LinkedHashMap<>();
        for (String path : List.of("recipes/a.json", "recipes/a.txt", "sound/a.ogg", "sound/a.wav", "sounds/a.ogg", "blockstates/a.json", "blockstates/empty.json",
                "models/item/a.json", "models/data.json", "models/a.obj", "patchouli_books/b/book.json", "lang/en_us.lang", "language/en_us.lang", "textures/blocks/a.txt",
                "textures/blocks/a.png.mcmeta", "advancements/a.json", "loot_tables/a.json", "structures/a.nbt", "shaders/program/a.vsh", "shaders/program/a.json",
                "shaders/post/a.json", "functions/a.mcfunction", "config/a.json", "sounds.json", "a.class", "readme.txt")) {
            files.put("assets/m/" + path, path.endsWith("empty.json") ? "" : path.endsWith("data.json") ? "[1]" : path.contains("json") || path.endsWith("mcmeta") ? "{}" : "text");
        }
        var out = convert(files);
        List<String> lost = new ArrayList<>();
        for (String path : files.keySet()) if (!out.containsKey(path) && !out.containsKey(LegacyResourceConverter.RAW_ROOT + path)) lost.add(path);
        assertTrue(lost.isEmpty(), lost.toString());
    }

    /** Before 1.13 the texts were in .lang files: a .json file there is the mod's own data, for its code byte for byte and not for the game. */
    @Test
    void aJsonFileUnderLangIsTheModsOwnDataBefore113() {
        byte[] own = "{\"a\" : 1,\r\n \"item.m.x.name\":\"Own\" }".getBytes(StandardCharsets.UTF_8);
        byte[] lang = "item.m.x.name=Thing".getBytes(StandardCharsets.UTF_8);
        var old = new LegacyResourceConverter().keepLaterVanilla(false);
        assertTrue(old.accept("assets/m/lang/en_us.json", own));
        assertTrue(old.accept("assets/m/lang/en_us.lang", lang));
        var out = old.finish();
        assertArrayEquals(own, out.get(LegacyResourceConverter.RAW_ROOT + "assets/m/lang/en_us.json"));
        String texts = new String(out.get("assets/m/lang/en_us.json"), StandardCharsets.UTF_8);
        assertTrue(texts.contains("Thing") && !texts.contains("Own"), texts);
    }

}
