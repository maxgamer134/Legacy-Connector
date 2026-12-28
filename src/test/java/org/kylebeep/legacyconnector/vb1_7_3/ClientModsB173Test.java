package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.ByteBuffer;
import java.util.Random;

import legacyconnector.vb1_7_3.net.minecraft.client.Minecraft;
import legacyconnector.vb1_7_3.net.minecraft.world.chunk.Chunk;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What Beta client mods read: the Minecraft instance by its obfuscated field, their own GL textures in captured frames, chunk queries. */
class ClientModsB173Test {
    @BeforeAll static void bootstrap() throws Exception {
        var dist = net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");
        dist.setAccessible(true);
        dist.set(null, net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
    }

    private static final class Scoped extends Minecraft {}

    @Test void theSharedCameraDoesNotKeepThePreviousSession() {
        var shared = Minecraft.mcc$shared();
        var camera = new legacyconnector.vb1_7_3.net.minecraft.entity.LivingEntity(null) {};
        try {
            Minecraft.mcc$clientThreadCheck(() -> false);
            Minecraft.mcc$set$camera(shared, camera);
            Minecraft.mcc$clientThreadCheck(() -> true);
            Minecraft.mcc$set$camera(shared, camera);
            org.kylebeep.legacyconnector.core.WorldStateReset.clientLoggedOut();
            assertNotSame(camera, Minecraft.mcc$get$camera(shared));
            Minecraft.mcc$clientThreadCheck(() -> false);
            assertSame(camera, Minecraft.mcc$get$camera(shared), "logout does not clear the server side");
            org.kylebeep.legacyconnector.core.WorldStateReset.serverStopped();
            assertNotSame(camera, Minecraft.mcc$get$camera(shared));
        } finally {
            Minecraft.mcc$clientThreadCheck(() -> true);
            Minecraft.mcc$set$camera(shared, null);
            Minecraft.mcc$clientThreadCheck(() -> false);
            Minecraft.mcc$set$camera(shared, null);
            Minecraft.mcc$clientThreadCheck(null);
        }
    }

    /** {@code Minecraft.class.getDeclaredField("a").get(null)} (an item list mod's way to the game) answers the instance of the running hook. */
    @Test void theObfuscatedInstanceFieldAnswersTheScopedInstance() throws Exception {
        var field = org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.getDeclaredField(Minecraft.class, "a");
        field.setAccessible(true);
        var get = (java.util.function.Supplier<Object>) () -> {
            try { return org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.get(field, null); } catch (IllegalAccessException e) { throw new AssertionError(e); }
        };
        Object base = get.get();
        assertSame(Minecraft.mcc$instance(), base);
        var scoped = new Scoped();
        Object[] seen = new Object[2];
        Minecraft.mcc$scope(scoped, () -> {
            seen[0] = get.get();
            // another thread (the client's screens while a hook runs on the server thread) still reads the base instance
            var other = new Thread(() -> seen[1] = get.get());
            other.start();
            try { other.join(); } catch (InterruptedException e) { throw new AssertionError(e); }
        });
        assertSame(scoped, seen[0]);
        assertSame(base, seen[1], "a scope is per thread");
        assertSame(base, get.get(), "the base instance again once the hook returned");
        // the readable name resolves too, and a name Beta's Minecraft never had still fails
        assertNotNull(org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.getDeclaredField(Minecraft.class, "INSTANCE"));
        assertThrows(NoSuchFieldException.class, () -> org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.getDeclaredField(Minecraft.class, "zzz"));
    }

    /** A texture the mod filled itself (a minimap image) is drawn in a captured frame by location, with an immutable pixel snapshot. */
    @Test void aRawTextureBoundInACaptureCarriesItsPixels() {
        int name = RawGlB173.genTexture();
        try (var scope = RendererContextB173.open(path -> null, (draw, texture) -> {})) {
            RawGlB173.bind(name);
            ByteBuffer pixels = ByteBuffer.allocateDirect(8);
            pixels.put(new byte[]{(byte) 255, 0, 0, (byte) 255, 0, (byte) 255, 0, (byte) 128}).flip();
            RawGlB173.texImage(0, 2, 1, 6408, pixels, null);
            RawGlB173.bind(name);
            var location = RendererContextB173.texture();
            assertTrue(RawGlB173.isRaw(location));
            var first = RawGlB173.snapshot(location);
            assertNotNull(first);
            assertEquals(2, first.width());
            assertArrayEquals(new int[]{0xFFFF0000, 0x8000FF00}, first.argb());

            ByteBuffer blue = ByteBuffer.allocateDirect(4);
            blue.put(new byte[]{0, 0, (byte) 255, (byte) 255}).flip();
            RawGlB173.texSubImage(0, 0, 0, 1, 1, 6408, blue, null);
            RawGlB173.bind(name);
            var second = RawGlB173.snapshot(location);
            assertTrue(second.version() > first.version());
            assertEquals(0xFF0000FF, second.argb()[0]);
            assertEquals(0xFFFF0000, first.argb()[0], "a snapshot already captured keeps its pixels");
        } finally {
            RawGlB173.deleteTexture(name);
        }
        assertNull(RawGlB173.snapshot(net.minecraft.resources.Identifier.fromNamespaceAndPath("legacyconnector",
                "b173_raw/" + (name - 0x40000000))));
    }

    /** Beta's slime-chunk random, seeded from the chunk position as Beta seeded it (minimaps mark slime chunks with it). */
    @Test void theSlimeRandomIsSeededAsInBeta() {
        var chunk = new Chunk(null, 3, -2);
        long expected = (long) (3 * 3 * 4987142) + (long) (3 * 5947611) + (long) (-2 * -2) * 4392871L + (long) (-2 * 389711) ^ 987234911L;
        assertEquals(new Random(expected).nextInt(10), chunk.getSlimeRandom(987234911L).nextInt(10));
        assertEquals(new Random(expected).nextLong(), chunk.getSlimeRandom(987234911L).nextLong());
    }

    /**
     * The shared instance ({@code ModLoader.getMinecraftInstance()}) keeps one {@code theWorld} per side: a world the server thread sets for a
     * callback is not what a client screen reads, directly or by reflection on Beta's name {@code f}. A scope answers for its own instance.
     */
    @Test void aServerThreadWorldIsNotSeenOnTheClientThread() throws Exception {
        Thread client = Thread.currentThread();
        var shared = Minecraft.mcc$instance();
        var clientWorld = new legacyconnector.vb1_7_3.net.minecraft.world.World() {};
        var serverWorld = new legacyconnector.vb1_7_3.net.minecraft.world.World() {};
        var scopedWorld = new legacyconnector.vb1_7_3.net.minecraft.world.World() {};
        var field = org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.getDeclaredField(Minecraft.class, "f");
        field.setAccessible(true);
        Minecraft.mcc$clientThreadCheck(() -> Thread.currentThread() == client);
        try {
            Minecraft.mcc$set$world(shared, clientWorld);
            Object[] seen = new Object[3];
            var server = new Thread(() -> {
                Minecraft.mcc$set$world(shared, serverWorld);
                seen[0] = Minecraft.mcc$get$world(shared);
                try { seen[1] = org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.get(field, shared); } catch (IllegalAccessException e) { throw new AssertionError(e); }
                var scoped = new Scoped();
                Minecraft.mcc$set$world(scoped, scopedWorld);
                Minecraft.mcc$scope(scoped, () -> seen[2] = Minecraft.mcc$get$world(shared));
            });
            server.start();
            server.join();
            assertSame(serverWorld, seen[0], "the server thread reads what it set");
            assertSame(serverWorld, seen[1], "by reflection too");
            assertSame(scopedWorld, seen[2], "inside a scope the shared instance answers for the scoped one");
            assertSame(clientWorld, Minecraft.mcc$get$world(shared), "the client thread never sees the server thread's world");
            assertSame(clientWorld, org.kylebeep.legacyconnector.compat.jdk.ReflectionCompat.get(field, shared));
            assertFalse(shared.isWorldRemote());
            // unset on the client side: still never the server thread's world (the client's own level answers there, none in a unit test)
            Minecraft.mcc$set$world(shared, null);
            assertNotSame(serverWorld, Minecraft.mcc$get$world(shared));
        } finally {
            Minecraft.mcc$set$world(shared, null);
            Minecraft.mcc$clientThreadCheck(null);
        }
    }
}
