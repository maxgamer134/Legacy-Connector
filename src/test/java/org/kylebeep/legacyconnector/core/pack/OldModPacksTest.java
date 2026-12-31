package org.kylebeep.legacyconnector.core.pack;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackLocationInfo;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A data/ folder in a jar older than data packs is the mod's own business; its assets are served as before. */
class OldModPacksTest {
    private static void write(Path file, String text) throws Exception {
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private static boolean old(Path root, String version) throws Exception {
        write(root.resolve("META-INF/legacyconnector/provenance.json"), "{\"legacyVersion\":\"" + version + "\"}");
        return OldModPacks.beforeDataPacks(root);
    }

    @Test
    void onlyTranslatedJarsBefore113HaveNoData(@TempDir Path root) throws Exception {
        assertFalse(OldModPacks.beforeDataPacks(root), "a native mod");
        for (String version : List.of("b1.7.3", "1.4.7", "1.6.4", "1.7.10", "1.12.2")) assertTrue(old(root, version), version);
        assertFalse(old(root, "1.20.1"));
    }

    @Test
    void theGameSeesTheAssetsButNotTheData(@TempDir Path root) throws Exception {
        write(root.resolve("data/minecraft/tags/item/logs.json"), "{\"values\":[\"minecraft:log\"]}");
        write(root.resolve("assets/old/lang/en_us.json"), "{}");
        var where = new PackLocationInfo("mod/old", Component.literal("old"), PackSource.BUILT_IN, Optional.empty());
        try (var pack = new OldModPacks.WithoutData(where, root)) {
            assertEquals(Set.of(), pack.getNamespaces(PackType.SERVER_DATA));
            assertNull(pack.getResource(PackType.SERVER_DATA, ResourceLocation.withDefaultNamespace("tags/item/logs.json")));
            List<ResourceLocation> listed = new ArrayList<>();
            pack.listResources(PackType.SERVER_DATA, "minecraft", "tags", (id, in) -> listed.add(id));
            assertEquals(List.of(), listed);
            assertEquals(Set.of("old"), pack.getNamespaces(PackType.CLIENT_RESOURCES));
            assertNotNull(pack.getResource(PackType.CLIENT_RESOURCES, ResourceLocation.fromNamespaceAndPath("old", "lang/en_us.json")));
        }
        assertTrue(Files.exists(root.resolve("data/minecraft/tags/item/logs.json")), "the mod still finds its file");
    }

    /** {@code "normal"} is no state of today's oak planks: the game would draw the missing model. What the file says comes from the generated pack. */
    @Test
    void theGameDoesNotReadOldBlockStatesOfItsOwnBlocks(@TempDir Path root) throws Exception {
        org.kylebeep.legacyconnector.GameForTests.boot();
        for (String path : List.of("minecraft/blockstates/stone.json", "minecraft/blockstates/oldblock.json", "old/blockstates/stone.json", "minecraft/models/block/stone.json"))
            write(root.resolve("assets").resolve(path), "{}");
        var where = new PackLocationInfo("mod/old", Component.literal("old"), PackSource.BUILT_IN, Optional.empty());
        try (var pack = new OldModPacks.WithoutData(where, root)) {
            assertNull(pack.getResource(PackType.CLIENT_RESOURCES, ResourceLocation.withDefaultNamespace("blockstates/stone.json")));
            assertNotNull(pack.getResource(PackType.CLIENT_RESOURCES, ResourceLocation.withDefaultNamespace("models/block/stone.json")));
            assertNotNull(pack.getResource(PackType.CLIENT_RESOURCES, ResourceLocation.fromNamespaceAndPath("old", "blockstates/stone.json")));
            List<ResourceLocation> listed = new ArrayList<>();
            pack.listResources(PackType.CLIENT_RESOURCES, "minecraft", "blockstates", (id, in) -> listed.add(id));
            assertEquals(List.of(ResourceLocation.withDefaultNamespace("blockstates/oldblock.json")), listed, "a block of that name is no block of the game");
        }
    }

    @Test
    void theGameFindsTheCopiedStructureFiles(@TempDir Path root) throws Exception {
        write(root.resolve("data/old/structure/ruins/well.nbt"), "x");
        write(root.resolve("data/old/structure/ruins/notes.txt"), "x");
        write(root.resolve("data/old/tags/block/logs.json"), "{}");
        write(root.resolve("data/minecraft/tags/item/logs.json"), "{}");
        var where = new PackLocationInfo("mod/old", Component.literal("old"), PackSource.BUILT_IN, Optional.empty());
        var well = ResourceLocation.fromNamespaceAndPath("old", "structure/ruins/well.nbt");
        try (var pack = new OldModPacks.WithoutData(where, root)) {
            assertEquals(Set.of("old"), pack.getNamespaces(PackType.SERVER_DATA));
            assertNotNull(pack.getResource(PackType.SERVER_DATA, well));
            assertNull(pack.getResource(PackType.SERVER_DATA, ResourceLocation.fromNamespaceAndPath("old", "tags/block/logs.json")));
            for (String path : List.of("structure", "structure/ruins", "tags/block")) {
                List<ResourceLocation> listed = new ArrayList<>();
                pack.listResources(PackType.SERVER_DATA, "old", path, (id, in) -> listed.add(id));
                assertEquals(path.startsWith("structure") ? List.of(well) : List.of(), listed, path);
            }
        }
    }
}
