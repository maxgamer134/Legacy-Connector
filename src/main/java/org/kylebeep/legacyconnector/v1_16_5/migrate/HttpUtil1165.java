package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.URI;
import java.net.URLConnection;
import java.nio.file.Files;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

import net.minecraft.util.Util;
import net.minecraft.network.chat.Component;
import net.minecraft.util.ProgressListener;

/**
 * 1.16's {@code HttpUtil.downloadTo(File, String url, Map headers, int maxSize, ProgressListener, Proxy)}: an asynchronous download of a URL to a file
 * with request headers and a size limit, reporting progress (mods fetched server lists and packs with it). 1.20.3 replaced it by a synchronous
 * {@code downloadFile} into a hash-named cache. 1.16's behaviour: an existing file within the limit is kept without a request; a response larger than
 * the limit fails; a failed download leaves no partial file; the future completes with null, or exceptionally.
 */
public final class HttpUtil1165 {
    private HttpUtil1165() {
    }

    public static CompletableFuture<?> downloadTo(File file, String url, Map<String, String> headers, int maxSize, ProgressListener progress, Proxy proxy) {
        return downloadTo(file, url, headers, maxSize, progress, proxy, Util.nonCriticalIoPool());
    }

    /** 1.16's {@code Util.failedFuture(Throwable)} (the download code's failure path; the JDK has it since 9). */
    public static <T> CompletableFuture<T> failedFuture(Throwable failure) {
        return CompletableFuture.failedFuture(failure);
    }

    static CompletableFuture<?> downloadTo(File file, String url, Map<String, String> headers, int maxSize, ProgressListener progress, Proxy proxy,
            Executor executor) {
        return CompletableFuture.supplyAsync(() -> {
            if (progress != null) {
                progress.progressStart(Component.translatable("resourcepack.downloading"));
                progress.progressStage(Component.translatable("resourcepack.requesting"));
            }
            try {
                if (file.isFile() && file.length() <= maxSize) {
                    if (progress != null) progress.stop();
                    return null;
                }
                if (file.exists()) Files.deleteIfExists(file.toPath());
                URLConnection connection = URI.create(url).toURL().openConnection(proxy == null ? Proxy.NO_PROXY : proxy);
                if (connection instanceof HttpURLConnection http) http.setInstanceFollowRedirects(true);
                if (headers != null) headers.forEach(connection::setRequestProperty);
                long length = connection.getContentLengthLong();
                if (length > maxSize) throw new IOException("Filesize is bigger than maximum allowed (file is " + length + ", limit is " + maxSize + ")");
                File parent = file.getAbsoluteFile().getParentFile();
                if (parent != null) parent.mkdirs();
                try (InputStream in = connection.getInputStream(); OutputStream out = Files.newOutputStream(file.toPath())) {
                    byte[] buffer = new byte[4096];
                    long total = 0;
                    for (int n; (n = in.read(buffer)) >= 0; ) {
                        total += n;
                        if (total > maxSize) throw new IOException("Filesize was bigger than maximum allowed (got >= " + total + ", limit was " + maxSize + ")");
                        out.write(buffer, 0, n);
                        if (progress != null && length > 0) progress.progressStagePercentage((int) (total * 100 / length));
                    }
                }
                if (progress != null) progress.stop();
                return null;
            } catch (IOException | RuntimeException e) {
                try {
                    Files.deleteIfExists(file.toPath());
                } catch (IOException ignored) {
                    // the failure is reported either way
                }
                if (progress != null) progress.stop();
                throw new CompletionException(e);
            }
        }, executor);
    }
}
