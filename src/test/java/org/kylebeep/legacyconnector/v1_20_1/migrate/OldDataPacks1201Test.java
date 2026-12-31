package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.google.gson.JsonParser;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.TreeSet;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.GameForTests;

/** A data pack folder in 1.20.1's spelling, asked as 1.21.1 asks it. */
class OldDataPacks1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    private static PackResources pack(Path dir, String formats) throws Exception {
        put(dir, "pack.mcmeta", "{\"pack\":{\"description\":\"x\"," + formats + "}}");
        put(dir, "data/mod/tags/items/gems.json", "{\"values\":[\"minecraft:diamond\"]}");
        put(dir, "data/mod/recipes/ladder.json", "{\"type\":\"minecraft:crafting_shapeless\",\"ingredients\":[{\"item\":\"minecraft:stick\"}],\"result\":{\"item\":\"minecraft:ladder\"}}");
        return new PathPackResources(new PackLocationInfo("file/x", Component.literal("x"), PackSource.WORLD, Optional.empty()), dir);
    }

    private static void put(Path dir, String name, String text) throws Exception {
        Path file = dir.resolve(name);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private static TreeSet<String> listed(PackResources pack, String folder) {
        TreeSet<String> out = new TreeSet<>();
        pack.listResources(PackType.SERVER_DATA, "mod", folder, (at, in) -> out.add(at.toString()));
        return out;
    }

    @Test
    void anOldPacksFilesAreFoundUnderTodaysNames(@TempDir Path dir) throws Exception {
        PackResources pack = OldDataPacks1201.read(pack(dir, "\"pack_format\":15"));
        assertEquals("[mod:tags/item/gems.json]", listed(pack, "tags/item").toString());
        assertEquals("[mod:recipe/ladder.json]", listed(pack, "recipe").toString());
        assertNotNull(pack.getResource(PackType.SERVER_DATA, ResourceLocation.parse("mod:tags/item/gems.json")));
        try (InputStream in = pack.getResource(PackType.SERVER_DATA, ResourceLocation.parse("mod:recipe/ladder.json")).get()) {
            var recipe = JsonParser.parseString(new String(in.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
            assertEquals("minecraft:ladder", recipe.getAsJsonObject("result").get("id").getAsString(), recipe.toString());
        }
        assertEquals("[mod]", pack.getNamespaces(PackType.SERVER_DATA).toString());
        assertEquals("file/x", pack.packId());
    }

    @Test
    void aPackForNewerVersionsIsLeftAlone(@TempDir Path dir) throws Exception {
        PackResources newer = pack(dir, "\"pack_format\":48");
        assertSame(newer, OldDataPacks1201.read(newer));
        assertNull(newer.getResource(PackType.SERVER_DATA, ResourceLocation.parse("mod:tags/item/gems.json")));
        PackResources both = pack(dir, "\"pack_format\":15,\"supported_formats\":[15,48]");
        assertSame(both, OldDataPacks1201.read(both));
    }
}
