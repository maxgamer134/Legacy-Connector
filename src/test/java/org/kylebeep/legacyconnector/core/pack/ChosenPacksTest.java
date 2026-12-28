package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChosenPacksTest {
    private static final Identifier SHEET = Identifier.fromNamespaceAndPath("testmod", "textures/connected/border.png");
    @TempDir
    Path dir;

    @BeforeAll
    static void boot() throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
    }

    @AfterEach
    void none() {
        ChosenPacks.replace(List.of());
    }

    private PackResources pack(String name, String... files) throws IOException {
        Path root = Files.createDirectories(dir.resolve(name));
        for (int i = 0; i < files.length; i += 2) {
            Path file = root.resolve("assets").resolve(files[i]);
            Files.createDirectories(file.getParent());
            Files.writeString(file, files[i + 1]);
        }
        return new PathPackResources(new PackLocationInfo("file/" + name, Component.literal(name), PackSource.DEFAULT, Optional.empty()), root);
    }

    @Test
    void onlyThePlayersPacksCount() {
        assertTrue(ChosenPacks.chosen("file/faithful.zip"));
        assertTrue(ChosenPacks.chosen("server/0"));
        assertTrue(ChosenPacks.chosen("programmer_art"));
        assertTrue(ChosenPacks.chosen("mod/somemod:resourcepacks/dark"));
        for (String id : List.of("vanilla", "mod_resources", "mod/somemod", "legacyconnector_legacy_assets", "legacyconnector_runtime_packs_1122")) {
            assertFalse(ChosenPacks.chosen(id), id);
        }
    }

    @Test
    void theTopmostPackAnswersWithItsOwnMetadata() throws IOException {
        String file = "testmod/textures/connected/border.png";
        ChosenPacks.replace(List.of(pack("top", file, "top"), pack("low", file, "low", file + ".mcmeta", "{}")));
        var found = ChosenPacks.find(SHEET);
        assertEquals("file/top", found.pack());
        assertArrayEquals("top".getBytes(), found.bytes());
        assertNull(found.mcmeta(), "the metadata of a lower pack belongs to another picture");
        assertEquals(List.of("file/low", "file/top"), ChosenPacks.all(SHEET).stream().map(ChosenPacks.Found::pack).toList());
        assertNull(ChosenPacks.find(SHEET.withPath("textures/connected/other.png")));
        assertNull(ChosenPacks.find(null));
    }

    @Test
    void aPackTakenOutNoLongerAnswers() throws IOException {
        ChosenPacks.replace(List.of(pack("once", "testmod/textures/connected/border.png", "x")));
        ChosenPacks.replace(List.of());
        assertNull(ChosenPacks.find(SHEET));
    }

    @Test
    void oldMods1122ReadTheChosenPackFirst() throws Exception {
        org.junit.jupiter.api.Assumptions.assumeTrue(net.neoforged.fml.loading.FMLEnvironment.getDist().isClient(), "a client reads resource packs");
        ChosenPacks.replace(List.of(pack("red", "testmod/textures/connected/border.png", "red", "minecraft/textures/block/gravel.png", "today")));
        var manager = new legacyconnector.v1_12_2.net.minecraft.client.resources.SimpleReloadableResourceManager();
        try (var in = manager.getResource(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("testmod:textures/connected/border.png")).getInputStream()) {
            assertArrayEquals("red".getBytes(), in.readAllBytes());
        }
        // a vanilla texture asked for by its 1.12 name, in a pack that has today's
        try (var in = manager.getResource(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:textures/blocks/gravel.png")).getInputStream()) {
            assertArrayEquals("today".getBytes(), in.readAllBytes());
        }
    }
}
