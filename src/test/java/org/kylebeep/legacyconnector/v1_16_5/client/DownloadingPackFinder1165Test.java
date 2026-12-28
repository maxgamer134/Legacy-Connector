package org.kylebeep.legacyconnector.v1_16_5.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Set;

import net.minecraft.SharedConstants;
import net.minecraft.resources.Identifier;
import net.minecraft.server.Bootstrap;
import net.minecraft.server.packs.repository.PackRepository;
import net.minecraft.server.packs.repository.RepositorySource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A 1.16 mod's swap of the server pack finder (read {@code Minecraft.clientPackSource} and its {@code assetIndex}, build its own finder, put it in the
 * field and the repository's sources): the swap succeeds, the new finder answers the field, the repository keeps its real sources; the asset index
 * reads the launcher's index as 1.16 did.
 */
class DownloadingPackFinder1165Test {
    private static Object savedDist;

    @BeforeAll
    static void bootstrap() throws Exception {
        Field dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        savedDist = dist.get(null);
        if (savedDist == null) dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        if (net.neoforged.fml.loading.LoadingModList.get() == null) {
            net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        }
        SharedConstants.tryDetectVersion();
        Bootstrap.bootStrap();
    }

    @AfterAll
    static void restore() throws Exception {
        Field dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, savedDist);
    }

    @AfterEach
    void forget() {
        ClientPackSource1165.setClientPackSource(null, null);
    }

    @Test
    void aFinderAddedToTheSourcesBecomesTheGameFinderAndTheRepositoryKeepsItsOwn() throws Exception {
        RepositorySource own = consumer -> {};
        PackRepository repository = new PackRepository(own);
        DownloadingPackFinder1165 game = ClientPackSource1165.getClientPackSource(null);
        assertNotNull(game);

        // what the mod does, by reflection: read the field and the finder's index, make its own finder, write the field, swap it in the sources
        Field indexField = DownloadingPackFinder1165.class.getDeclaredField("assetIndex");
        indexField.setAccessible(true);
        AssetIndex1165 index = (AssetIndex1165) indexField.get(game);
        assertNotNull(index);
        DownloadingPackFinder1165 mine = new DownloadingPackFinder1165(new File("server-resource-packs"), index) {};
        ClientPackSource1165.setClientPackSource(null, mine);
        assertSame(mine, ClientPackSource1165.getClientPackSource(null));
        ClientPackSource1165.setClientPackSource(null, null);

        @SuppressWarnings("unchecked")
        Set<Object> sources = (Set<Object>) org.kylebeep.legacyconnector.v1_20_1.migrate.ReflectiveFields1201.getPrivateValue(PackRepository.class,
                repository, "sources");
        // the mod's predicate takes the old shape: every element must be one
        sources.removeIf(s -> (org.kylebeep.legacyconnector.v1_19_2.migrate.RepositorySource1192) s == game);
        assertTrue(game instanceof org.kylebeep.legacyconnector.v1_19_2.migrate.RepositorySource1192);
        assertTrue(sources.add(mine));
        assertSame(mine, ClientPackSource1165.getClientPackSource(null));
        Set<RepositorySource> real = realSources(repository);
        assertEquals(Set.of(own), real);

        // another source of the 1.21.1 shape is added as addPackFinder adds it
        RepositorySource other = consumer -> {};
        assertTrue(sources.add(other));
        assertTrue(realSources(repository).contains(other));
        assertFalse(sources.add(other));
    }

    @Test
    void theAssetIndexAnswersTheLauncherIndexAsIn116(@TempDir Path assets) throws Exception {
        String hash = "0123456789abcdef0123456789abcdef01234567";
        String rootHash = "fedcba9876543210fedcba9876543210fedcba98";
        Files.createDirectories(assets.resolve("indexes"));
        Files.writeString(assets.resolve("indexes/7.json"), "{\"objects\":{\"minecraft/sounds/ambient/cave1.ogg\":{\"hash\":\"" + hash
                + "\",\"size\":1},\"pack.mcmeta\":{\"hash\":\"" + rootHash + "\",\"size\":1}}}", StandardCharsets.UTF_8);
        Path object = Files.createDirectories(assets.resolve("objects/01")).resolve(hash);
        Files.writeString(object, "x");
        Path rootObject = Files.createDirectories(assets.resolve("objects/fe")).resolve(rootHash);
        Files.writeString(rootObject, "{}");

        AssetIndex1165 index = new AssetIndex1165(assets.toFile(), "7");
        File file = index.getFile(Identifier.withDefaultNamespace("sounds/ambient/cave1.ogg"));
        assertNotNull(file);
        assertEquals(object.toFile().getCanonicalFile(), file.getCanonicalFile());
        assertEquals(rootObject.toFile().getCanonicalFile(), index.getRootFile("pack.mcmeta").getCanonicalFile());
        assertNull(index.getFile(Identifier.withDefaultNamespace("sounds/none.ogg")));
        Collection<Identifier> sounds = index.getFiles("sounds", "minecraft", Integer.MAX_VALUE, p -> p.endsWith(".ogg"));
        assertEquals(java.util.List.of(Identifier.withDefaultNamespace("sounds/ambient/cave1.ogg")), java.util.List.copyOf(sounds));
        assertNull(new AssetIndex1165(assets.toFile(), "missing").getFile(Identifier.withDefaultNamespace("sounds/ambient/cave1.ogg")));
    }

    /** A mod finder with its own download: the queue's downloader hands it each request; the file it selects is the result, a failure fails it. */
    @Test
    void aModsOwnDownloadIsTheQueuesDownload() throws Exception {
        File file = new File("pack.zip");
        DownloadingPackFinder1165 mine = new DownloadingPackFinder1165(new File("server-resource-packs"), new AssetIndex1165()) {
            @Override
            public java.util.concurrent.CompletableFuture<?> downloadAndSelectResourcePack(String url, String hash) {
                clearServerPack();
                return java.util.concurrent.CompletableFuture.supplyAsync(() -> url).thenCompose(u -> u.endsWith("/ok") ? setServerPack(file, null)
                        : java.util.concurrent.CompletableFuture.failedFuture(new java.io.IOException("404")));
            }
        };
        java.util.List<String> game = new java.util.ArrayList<>();
        net.minecraft.client.resources.server.PackDownloader original = (requests, callback) -> game.add("game");
        java.util.concurrent.atomic.AtomicReference<net.minecraft.server.packs.DownloadQueue.BatchResult> result = new java.util.concurrent.atomic.AtomicReference<>();
        java.util.UUID ok = java.util.UUID.randomUUID(), bad = java.util.UUID.randomUUID();
        new ServerPackDownloads1165.Routed(original, () -> mine, Runnable::run, Runnable::run).download(java.util.Map.of(
                ok, new net.minecraft.server.packs.DownloadQueue.DownloadRequest(java.net.URI.create("http://example.invalid/ok").toURL(), null),
                bad, new net.minecraft.server.packs.DownloadQueue.DownloadRequest(java.net.URI.create("http://example.invalid/bad").toURL(), null)), result::set);
        assertEquals(java.util.Map.of(ok, file.toPath()), result.get().downloaded());
        assertEquals(Set.of(bad), result.get().failed());
        assertTrue(game.isEmpty());
        assertFalse(new DownloadingPackFinder1165(new File("x"), new AssetIndex1165()).ownDownload());
        // the game's own finder: the game's downloader
        new ServerPackDownloads1165.Routed(original, () -> new DownloadingPackFinder1165(new File("x"), new AssetIndex1165()), Runnable::run, Runnable::run)
                .download(java.util.Map.of(), r -> {});
        assertEquals(java.util.List.of("game"), game);
    }

    @SuppressWarnings("unchecked")
    private static Set<RepositorySource> realSources(PackRepository repository) throws Exception {
        Field f = PackRepository.class.getDeclaredField("sources");
        f.setAccessible(true);
        return (Set<RepositorySource>) f.get(repository);
    }
}
