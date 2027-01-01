package legacyconnector.v1_7_10.net.minecraft.util;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.net.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HttpUtil1710Test {
    private static final class Progress implements IProgressUpdate {
        final CountDownLatch done = new CountDownLatch(1);
        volatile int percent;

        @Override
        public void displayProgressMessage(String message) {}

        @Override
        public void resetProgressAndMessage(String message) {}

        @Override
        public void resetProgresAndWorkingMessage(String message) {}

        @Override
        public void setLoadingProgress(int value) {
            percent = value;
        }

        @Override
        public void setDoneWorking() {
            done.countDown();
        }
    }

    /** The file is there, its listener has heard of it and the screen that waits for it is let go. */
    @Test
    void aDownloadEndsWithItsFile(@TempDir Path dir) throws Exception {
        byte[] content = new byte[10000];
        for (int i = 0; i < content.length; i++) content[i] = (byte) i;
        Path from = Files.write(dir.resolve("from"), content), to = dir.resolve("packs/to");
        Progress progress = new Progress();
        File[] heard = new File[1];
        HttpUtil.downloadResourcePack(to.toFile(), from.toUri().toURL().toString(), f -> heard[0] = f, Map.of(), 50000, progress, Proxy.NO_PROXY);
        assertTrue(progress.done.await(20, TimeUnit.SECONDS));
        assertEquals(to.toFile(), heard[0]);
        assertEquals(100, progress.percent);
        assertArrayEquals(content, Files.readAllBytes(to));
    }

    @Test
    void oneOverTheLimitIsNotHandedOver(@TempDir Path dir) throws Exception {
        Path from = Files.write(dir.resolve("from"), new byte[100]);
        Progress progress = new Progress();
        File[] heard = new File[1];
        HttpUtil.downloadResourcePack(dir.resolve("to").toFile(), from.toUri().toURL().toString(), f -> heard[0] = f, Map.of(), 50, progress, Proxy.NO_PROXY);
        assertTrue(progress.done.await(20, TimeUnit.SECONDS));
        assertEquals(null, heard[0]);
    }
}
