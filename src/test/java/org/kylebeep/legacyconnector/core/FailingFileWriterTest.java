package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.time.Duration;
import org.junit.jupiter.api.Test;

/** A queued file writer that throws an error is dropped; the ones behind it are written, and waiting for all of them ends. */
class FailingFileWriterTest {
    @Test
    void of1710() {
        var io = legacyconnector.v1_7_10.net.minecraft.world.storage.ThreadedFileIOBase.threadedIOInstance;
        io.queueIO(() -> {
            throw new AssertionError("a writer's own");
        });
        io.queueIO(() -> false);
        assertTimeoutPreemptively(Duration.ofSeconds(20), io::waitForFinish);
    }

    @Test
    void of1122() {
        var io = legacyconnector.v1_12_2.net.minecraft.world.storage.ThreadedFileIOBase.getThreadedIOInstance();
        io.queueIO(() -> {
            throw new AssertionError("a writer's own");
        });
        io.queueIO(() -> false);
        assertTimeoutPreemptively(Duration.ofSeconds(20), io::waitForFinish);
    }
}
