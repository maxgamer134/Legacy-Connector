package org.kylebeep.legacyconnector.v1_16_5.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.FileNotFoundException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PackConstructor1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.RepositorySource1192;

/** 1.16's pack members ({@link PackRepositories1165}) and folder pack source ({@link FolderRepositorySource1165}). */
class PackRepositories1165Test {
    @BeforeAll
    static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), java.util.Map.of());
        SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    @Test
    void packVersionIsTheResourcePackFormat() {
        var version = SharedConstants.getCurrentVersion();
        assertEquals(version.getPackVersion(PackType.CLIENT_RESOURCES), PackRepositories1165.getPackVersion(version));
    }

    @Test
    void decoratingNamesTheSourceAfterThePack() {
        PackSource source = PackRepositories1165.decorating("pack.source.test");
        Component shown = source.decorate(Component.literal("Pack"));
        var contents = (TranslatableContents) shown.getContents();
        assertEquals("pack.nameAndSource", contents.getKey());
        assertEquals("Pack", ((Component) contents.getArgs()[0]).getString());
        assertTrue(source.shouldAddAutomatically());
    }

    @Test
    void folderSourceFindsZipAndFolderPacksWithTheConstructorGiven(@TempDir Path dir) throws Exception {
        Path folderPack = dir.resolve("packs/mypack");
        Files.createDirectories(folderPack);
        Files.writeString(folderPack.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":6,\"description\":\"test\"}}");
        Files.createDirectories(dir.resolve("packs/not-a-pack"));

        List<String> made = new ArrayList<>();
        PackConstructor1192 constructor = (id, title, required, resources, metadata, position, source, hidden) -> {
            made.add(id + (required ? " required" : "") + " " + position);
            return PackConstructor1192.DEFAULT.create(id, title, required, resources, metadata, position, source, hidden);
        };
        RepositorySource1192 source = new FolderRepositorySource1165(dir.resolve("packs").toFile(), PackSource.DEFAULT);
        var repository = PackRepositories1165.newPackRepository(constructor, new RepositorySource1192[] {source});
        repository.reload();
        assertEquals(List.of("file/mypack TOP"), made);
        assertTrue(repository.getAvailableIds().contains("file/mypack"));
        PackRepositories1165.close(repository);

        RepositorySource1192 missing = new FolderRepositorySource1165(dir.resolve("created").toFile(), PackSource.DEFAULT);
        missing.loadPacks(p -> {}, constructor);
        assertTrue(Files.isDirectory(dir.resolve("created")), "1.16 created a missing folder");
    }

    @Test
    void rootResourcesOfAPack(@TempDir Path dir) throws Exception {
        Files.writeString(dir.resolve("pack.mcmeta"), "{}");
        var pack = new FolderPackResources1165(dir.toFile());
        try (InputStream in = PackRepositories1165.getRootResource(pack, "pack.mcmeta")) {
            assertEquals("{}", new String(in.readAllBytes(), StandardCharsets.UTF_8));
        }
        assertThrows(FileNotFoundException.class, () -> PackRepositories1165.getRootResource(pack, "pack.png"));
    }

    @Test
    void consumerSkipsPacksTheConstructorLeftOut() {
        List<Pack> seen = new ArrayList<>();
        RepositorySource1192 source = (consumer, constructor) -> consumer.accept(null);
        var repository = PackRepositories1165.newPackRepository(PackConstructor1192.DEFAULT, new RepositorySource1192[] {source});
        repository.reload();
        assertTrue(repository.getAvailableIds().isEmpty());
        assertTrue(seen.isEmpty());
    }

    /** A source added after the list was made is handed the list's own constructor too, at every reload; the game's list hands out the default one. */
    @Test
    void aSourceAddedLaterGetsTheListsConstructor() {
        PackConstructor1192 own = (id, title, required, resources, metadata, position, source, hidden) -> null;
        List<PackConstructor1192> handed = new ArrayList<>();
        RepositorySource1192 later = (consumer, constructor) -> handed.add(constructor);
        for (var repository : List.of(PackRepositories1165.newPackRepository(own, new RepositorySource1192[0]),
                org.kylebeep.legacyconnector.v1_15_2.migrate.Packs1152.newPackRepository(own),
                new net.minecraft.server.packs.repository.PackRepository())) {
            org.kylebeep.legacyconnector.v1_19_2.migrate.Packs1192.addPackFinder(repository, later);
            repository.reload();
            repository.reload();
        }
        assertEquals(List.of(own, own, own, own, PackConstructor1192.DEFAULT, PackConstructor1192.DEFAULT), handed);
    }
}
