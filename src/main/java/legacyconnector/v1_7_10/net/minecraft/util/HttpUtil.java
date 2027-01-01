package legacyconnector.v1_7_10.net.minecraft.util;

import java.io.BufferedReader;
import java.io.DataOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.Proxy;
import java.net.ServerSocket;
import java.net.URL;
import java.net.URLConnection;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

/** 1.7.10's HTTP helpers. */
public class HttpUtil {
    private static final AtomicInteger downloadThreadsStarted = new AtomicInteger(0);
    private static final Logger logger = LogManager.getLogger();

    /** Hears that a download has ended well. */
    public interface DownloadListener {
        void onDownloadComplete(File file);
    }

    /** The map as an encoded form body. */
    public static String buildPostString(Map data) {
        StringBuilder body = new StringBuilder();
        for (Object o : data.entrySet()) {
            Map.Entry entry = (Map.Entry) o;
            if (body.length() > 0) body.append('&');
            body.append(URLEncoder.encode((String) entry.getKey(), StandardCharsets.UTF_8));
            if (entry.getValue() != null) body.append('=').append(URLEncoder.encode(entry.getValue().toString(), StandardCharsets.UTF_8));
        }
        return body.toString();
    }

    /** Sends the map as a form; the answer, or an empty text when that failed. */
    public static String postMap(URL url, Map data, boolean skipLoggingErrors) {
        String body = buildPostString(data);
        try {
            MinecraftServer server = MinecraftServer.getServer();
            Proxy proxy = server == null ? null : server.getServerProxy();
            HttpURLConnection connection = (HttpURLConnection) url.openConnection(proxy == null ? Proxy.NO_PROXY : proxy);
            connection.setRequestMethod("POST");
            connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded");
            connection.setRequestProperty("Content-Length", "" + body.getBytes().length);
            connection.setRequestProperty("Content-Language", "en-US");
            connection.setUseCaches(false);
            connection.setDoInput(true);
            connection.setDoOutput(true);
            try (DataOutputStream out = new DataOutputStream(connection.getOutputStream())) {
                out.writeBytes(body);
            }
            return answer(connection);
        } catch (Exception e) {
            if (!skipLoggingErrors) logger.error("Could not post to " + url, e);
            return "";
        }
    }

    private static String answer(HttpURLConnection connection) throws IOException {
        StringBuilder answer = new StringBuilder();
        try (BufferedReader in = new BufferedReader(new InputStreamReader(connection.getInputStream()))) {
            String line;
            while ((line = in.readLine()) != null) answer.append(line).append('\r');
        }
        return answer.toString();
    }

    /**
     * Downloads {@code url} to {@code file} on a thread of its own. A file that is there already and is as long as the answer is kept; the listener hears of
     * both. After a failure only the error is printed, and only one over the size limit ends the progress, as in 1.7.10.
     */
    public static void downloadResourcePack(File file, String url, DownloadListener listener, Map requestProperties, int maxSize, IProgressUpdate progress,
            Proxy proxy) {
        Thread thread = new Thread(() -> download(file, url, listener, requestProperties, maxSize, progress, proxy),
                "File Downloader #" + downloadThreadsStarted.incrementAndGet());
        thread.setDaemon(true);
        thread.start();
    }

    private static void download(File file, String url, DownloadListener listener, Map requestProperties, int maxSize, IProgressUpdate progress, Proxy proxy) {
        InputStream in = null;
        OutputStream out = null;
        if (progress != null) {
            progress.resetProgressAndMessage("Downloading Texture Pack");
            progress.resetProgresAndWorkingMessage("Making Request...");
        }
        try {
            byte[] buffer = new byte[4096];
            URLConnection connection = new URL(url).openConnection(proxy);
            float done = 0;
            float size = requestProperties.entrySet().size();
            for (Object o : requestProperties.entrySet()) {
                Map.Entry entry = (Map.Entry) o;
                connection.setRequestProperty((String) entry.getKey(), (String) entry.getValue());
                if (progress != null) progress.setLoadingProgress((int) (++done / size * 100));
            }
            in = connection.getInputStream();
            int length = connection.getContentLength();
            size = length;
            if (progress != null) progress.resetProgresAndWorkingMessage(String.format("Downloading file (%.2f MB)...", size / 1000 / 1000));
            if (file.exists()) {
                long there = file.length();
                if (there == length) {
                    listener.onDownloadComplete(file);
                    if (progress != null) progress.setDoneWorking();
                    return;
                }
                logger.warn("Deleting " + file + " as it does not match what we currently have (" + length + " vs our " + there + ").");
                file.delete();
            } else if (file.getParentFile() != null) {
                file.getParentFile().mkdirs();
            }
            out = new DataOutputStream(new FileOutputStream(file));
            if (maxSize > 0 && size > maxSize) {
                if (progress != null) progress.setDoneWorking();
                throw new IOException("Filesize is bigger than maximum allowed (file is " + done + ", limit is " + maxSize + ")");
            }
            int n;
            while ((n = in.read(buffer)) >= 0) {
                done += n;
                if (progress != null) progress.setLoadingProgress((int) (done / size * 100));
                if (maxSize > 0 && done > maxSize) {
                    if (progress != null) progress.setDoneWorking();
                    throw new IOException("Filesize was bigger than maximum allowed (got >= " + done + ", limit was " + maxSize + ")");
                }
                out.write(buffer, 0, n);
            }
            listener.onDownloadComplete(file);
            if (progress != null) progress.setDoneWorking();
        } catch (Throwable t) {
            t.printStackTrace();
        } finally {
            close(in);
            close(out);
        }
    }

    private static void close(java.io.Closeable stream) {
        try {
            if (stream != null) stream.close();
        } catch (IOException ignored) {
            // as in 1.7.10
        }
    }

    /** A free local port for LAN games. */
    public static int getSuitableLanPort() throws IOException {
        try (ServerSocket socket = new ServerSocket(0)) {
            return socket.getLocalPort();
        }
    }

    /** What a GET request to the address answers. */
    public static String get(URL url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("GET");
        return answer(connection);
    }
}
