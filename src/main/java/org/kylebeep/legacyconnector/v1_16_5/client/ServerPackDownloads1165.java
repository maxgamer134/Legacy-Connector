package org.kylebeep.legacyconnector.v1_16_5.client;

import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.Supplier;

import net.minecraft.util.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.server.DownloadedPackSource;
import net.minecraft.client.resources.server.PackDownloader;
import net.minecraft.client.resources.server.ServerPackManager;
import net.minecraft.server.packs.DownloadQueue;

/**
 * The server pack download of a 1.16 mod's own pack finder: 1.16 asked the client pack finder to download the server's pack
 * ({@code downloadAndSelectResourcePack}), and a mod overriding it (its own headers, folder, checks) did the download. 1.21.1's queue downloads
 * through one {@link PackDownloader} ({@code ServerPackManager.downloader}); while the game's finder ({@link ClientPackSource1165}) is a mod's
 * finder with its own download, that downloader hands each request to the mod's override, and the file the override selects
 * ({@code setServerPack}) is the download's result, which the queue then checks and applies as its own. Otherwise the game's downloader runs.
 */
public final class ServerPackDownloads1165 {
    private static final long TIMEOUT_SECONDS = 600;

    private ServerPackDownloads1165() {
    }

    /** Puts the routing downloader in front of the game's (once). */
    static synchronized void install(Minecraft minecraft) {
        if (minecraft == null) return;
        try {
            DownloadedPackSource packs = minecraft.getDownloadedPackSource();
            if (packs == null) return;
            Field managerField = DownloadedPackSource.class.getDeclaredField("manager");
            managerField.setAccessible(true);
            ServerPackManager manager = (ServerPackManager) managerField.get(packs);
            Field downloaderField = ServerPackManager.class.getDeclaredField("downloader");
            downloaderField.setAccessible(true);
            PackDownloader current = (PackDownloader) downloaderField.get(manager);
            if (current instanceof Routed) return;
            downloaderField.set(manager, new Routed(current, ClientPackSource1165::current, Util.nonCriticalIoPool(), minecraft));
        } catch (ReflectiveOperationException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Packs").warn("A 1.16 mod's own server pack download cannot be routed; the game downloads: {}",
                    e.toString());
        }
    }

    /** The game's downloader, or each request through the current finder's own download. */
    record Routed(PackDownloader original, Supplier<DownloadingPackFinder1165> finder, Executor io, Executor main) implements PackDownloader {
        @Override
        public void download(Map<UUID, DownloadQueue.DownloadRequest> requests, Consumer<DownloadQueue.BatchResult> callback) {
            DownloadingPackFinder1165 f = finder.get();
            if (f == null || !f.ownDownload()) {
                original.download(requests, callback);
                return;
            }
            io.execute(() -> {
                Map<UUID, Path> downloaded = new HashMap<>();
                Set<UUID> failed = new HashSet<>();
                requests.forEach((id, request) -> {
                    Path file = f.downloadThroughOverride(request.url().toString(), request.hash() == null ? "" : request.hash().toString(), TIMEOUT_SECONDS);
                    if (file != null) downloaded.put(id, file);
                    else failed.add(id);
                });
                DownloadQueue.BatchResult result = new DownloadQueue.BatchResult(downloaded, failed);
                main.execute(() -> callback.accept(result));
            });
        }
    }
}
