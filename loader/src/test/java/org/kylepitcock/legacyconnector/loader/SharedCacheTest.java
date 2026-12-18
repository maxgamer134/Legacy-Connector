package org.kylepitcock.legacyconnector.loader;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The shared translation cache: the key, a publish/fetch round trip, a corrupt entry, racing publishers and the copy fallback. */
class SharedCacheTest {
    @TempDir
    Path dir;

    private Map<String, Path> translation(Path where, String name, String body) throws IOException {
        Files.createDirectories(where);
        Path out = where.resolve(name + ".jar");
        Files.writeString(out, body);
        Files.writeString(where.resolve(name + ".jar.synth.txt"), "synth");
        Files.writeString(where.resolve(name + ".jar.links.txt"), "0 unresolved");
        return LegacyModLocator.sharedParts(out);
    }

    private LegacyJar jar(String file, String content) throws Exception {
        Path p = dir.resolve(file);
        Files.write(p, content.getBytes(StandardCharsets.UTF_8));
        return new LegacyJar(p);
    }

    private static String key(LegacyJar jar, byte[] modSet) throws Exception {
        Method m = LegacyModLocator.class.getDeclaredMethod("sharedKey", LegacyJar.class, byte[].class);
        m.setAccessible(true);
        return (String) m.invoke(null, jar, modSet);
    }

    @Test
    void theKeyIsTheFullDigestAndFollowsTheModSet() throws Exception {
        LegacyJar j = jar("mod.jar", "abc");
        String a = key(j, new byte[] {1});
        assertTrue(a.matches("mod-[0-9a-f]{64}"), a);
        assertEquals(a, key(j, new byte[] {1}));
        assertNotEquals(a, key(j, new byte[] {2}));
        assertNotEquals(a, key(jar("mod.jar", "abcd"), new byte[] {1}));
    }

    @Test
    void publishThenFetchRestoresEveryPart() throws Exception {
        SharedCache c = new SharedCache(dir.resolve("shared"));
        Map<String, Path> src = translation(dir.resolve("a"), "m", "translated bytes");
        assertTrue(c.publish("k1", src));
        assertTrue(c.has("k1"));
        Files.createDirectories(dir.resolve("b"));
        Map<String, Path> dst = LegacyModLocator.sharedParts(dir.resolve("b").resolve("m.jar"));
        assertTrue(c.fetch("k1", dst));
        assertEquals("translated bytes", Files.readString(dst.get("jar")));
        assertEquals("synth", Files.readString(dst.get("synth")));
        assertEquals("0 unresolved", Files.readString(dst.get("links")));
        assertFalse(Files.exists(dst.get("risk")), "an absent optional part stays absent");
        assertEquals(1, c.hits.get());
        assertEquals(1, c.published.get());
        assertFalse(c.publish("k1", src), "an entry is never overwritten");
        assertFalse(c.fetch("nope", dst));
        assertEquals(1, c.misses.get());
    }

    @Test
    void publishLaterWritesTheEntryOffTheCallersThread() throws Exception {
        SharedCache c = new SharedCache(dir.resolve("shared"));
        Map<String, Path> src = translation(dir.resolve("a"), "m", "later");
        Thread caller = Thread.currentThread();
        List<Thread> ranOn = new java.util.concurrent.CopyOnWriteArrayList<>();
        c.publishLater("k1", src, () -> ranOn.add(Thread.currentThread()));
        c.publishLater("k2", src, null);
        assertTrue(c.awaitPublished(30_000));
        assertTrue(c.has("k1"));
        assertTrue(c.has("k2"));
        assertEquals(2, c.published.get());
        assertEquals(0, c.queued.get());
        assertEquals(1, ranOn.size());
        assertNotEquals(caller, ranOn.get(0), "the copy runs on the publisher thread");
        assertTrue(ranOn.get(0).isDaemon(), "a pending publish never keeps the game alive");
        c.publishLater("k1", src, () -> ranOn.add(Thread.currentThread()));
        assertTrue(c.awaitPublished(30_000));
        assertEquals(1, ranOn.size(), "an existing entry is not queued again");
        Files.createDirectories(dir.resolve("b"));
        Map<String, Path> dst = LegacyModLocator.sharedParts(dir.resolve("b").resolve("m.jar"));
        assertTrue(c.fetch("k1", dst));
        assertEquals("later", Files.readString(dst.get("jar")));
    }

    @Test
    void pruneDropsOldEntriesThenTheLeastRecentlyUsedPastTheCap() throws Exception {
        SharedCache c = new SharedCache(dir.resolve("shared"));
        long day = 86_400_000L, now = System.currentTimeMillis();
        for (String k : List.of("old", "mid", "new", "fresh")) assertTrue(c.publish(k, translation(dir.resolve(k), "m", "x".repeat(1000))));
        java.util.function.BiConsumer<String, Long> usedAt = (k, t) -> {
            try {
                Files.setLastModifiedTime(dir.resolve("shared").resolve(k).resolve(SharedCache.MANIFEST), java.nio.file.attribute.FileTime.fromMillis(t));
            } catch (IOException e) {
                throw new RuntimeException(e);
            }
        };
        usedAt.accept("old", now - 30 * day);
        usedAt.accept("mid", now - 5 * day);
        usedAt.accept("new", now - 2 * day);
        Path tmp = Files.createDirectories(dir.resolve("shared").resolve(".tmp-left"));
        Files.setLastModifiedTime(tmp, java.nio.file.attribute.FileTime.fromMillis(now - 3 * day));
        long[] r = c.prune(14 * day, 0, now);
        assertEquals(1, r[0], "only the entry unused for 30 days is past 14 days");
        assertFalse(c.has("old"));
        assertFalse(Files.exists(tmp), "a day-old leftover .tmp- folder goes");
        long entry = r[3] / 3;
        r = c.prune(0, entry * 2, now); // cap of two entries: 90% of it holds one, the fresh one is never removed
        assertEquals(2, r[0]);
        assertFalse(c.has("mid"));
        assertFalse(c.has("new"));
        assertTrue(c.has("fresh"), "an entry used in the last hour stays even past the cap");
        Files.createDirectories(dir.resolve("b"));
        assertTrue(c.fetch("fresh", LegacyModLocator.sharedParts(dir.resolve("b").resolve("m.jar"))));
    }

    @Test
    void aCorruptEntryIsIgnored() throws Exception {
        SharedCache c = new SharedCache(dir.resolve("shared"));
        assertTrue(c.publish("k1", translation(dir.resolve("a"), "m", "good")));
        Files.writeString(dir.resolve("shared").resolve("k1").resolve("jar"), "evil"); // same size, other content
        Files.createDirectories(dir.resolve("b"));
        Map<String, Path> dst = LegacyModLocator.sharedParts(dir.resolve("b").resolve("m.jar"));
        assertFalse(c.fetch("k1", dst));
        assertEquals(1, c.corrupt.get());
        assertFalse(Files.exists(dst.get("jar")));
        Files.writeString(dir.resolve("shared").resolve("k1").resolve("jar"), "goo"); // other size
        assertFalse(c.fetch("k1", dst));
        assertEquals(2, c.corrupt.get());
    }

    @Test
    void racingPublishersLeaveOneCompleteEntry() throws Exception {
        SharedCache c = new SharedCache(dir.resolve("shared"));
        int n = 8;
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger wins = new AtomicInteger();
        List<Thread> ts = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Map<String, Path> src = translation(dir.resolve("w" + i), "m", "bytes of worker " + i);
            Thread t = new Thread(() -> {
                try {
                    go.await();
                } catch (InterruptedException ignored) {
                }
                if (new SharedCache(dir.resolve("shared")).publish("k", src)) wins.incrementAndGet();
            });
            ts.add(t);
            t.start();
        }
        go.countDown();
        for (Thread t : ts) t.join();
        assertEquals(1, wins.get());
        Files.createDirectories(dir.resolve("b"));
        Map<String, Path> dst = LegacyModLocator.sharedParts(dir.resolve("b").resolve("m.jar"));
        assertTrue(c.fetch("k", dst));
        assertTrue(Files.readString(dst.get("jar")).startsWith("bytes of worker "));
        try (var s = Files.list(dir.resolve("shared"))) {
            assertEquals(List.of("k"), s.map(p -> p.getFileName().toString()).toList(), "no temporary directory is left behind");
        }
    }

    @Test
    void fallsBackToCopyWhenLinkingFails() throws Exception {
        AtomicInteger tried = new AtomicInteger();
        SharedCache c = new SharedCache(dir.resolve("shared"), (link, existing) -> {
            tried.incrementAndGet();
            throw new IOException("cross-device");
        });
        assertTrue(c.publish("k", translation(dir.resolve("a"), "m", "x")));
        Files.createDirectories(dir.resolve("b"));
        Map<String, Path> dst = LegacyModLocator.sharedParts(dir.resolve("b").resolve("m.jar"));
        assertTrue(c.fetch("k", dst));
        assertTrue(tried.get() > 0);
        assertEquals("x", Files.readString(dst.get("jar")));
        try (var s = Files.list(dir.resolve("b"))) {
            assertEquals(3, s.count(), "no temporary file is left behind");
        }
    }

    /** A fetched entry without a dependency file must not inherit a stale local one: it would vouch for a translation it does not describe. */
    @Test
    void aPartTheEntryLacksIsRemovedLocally() throws Exception {
        SharedCache c = new SharedCache(dir.resolve("shared"));
        assertTrue(c.publish("k", translation(dir.resolve("a"), "m", "new")));
        Map<String, Path> dst = translation(dir.resolve("b"), "m", "old");
        Files.writeString(dst.get("deps"), "stale");
        assertTrue(c.fetch("k", dst));
        assertEquals("new", Files.readString(dst.get("jar")));
        assertFalse(Files.exists(dst.get("deps")));
        assertFalse(Files.exists(dst.get("risk")));
    }
}
