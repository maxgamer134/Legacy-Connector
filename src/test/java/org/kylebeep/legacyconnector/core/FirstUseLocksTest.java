package org.kylebeep.legacyconnector.core;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Vanilla1122;

/**
 * Two threads that are the first to ask for the old game's blocks and items. Each case is a Java of its own: what is made once stays made, so in one
 * that has run another test nobody is the first.
 */
class FirstUseLocksTest {
    private static final String DONE = "both are done";
    @TempDir
    Path folder;

    @ParameterizedTest
    @ValueSource(strings = {"classes1122", "wrapped1122", "looked1122", "classes1710", "numbered1710", "named1710", "placed1710", "carried1710", "placed1122"})
    void neitherWaitsForGood(String which) throws Exception {
        Path arguments = folder.resolve("arguments"), said = folder.resolve("said");
        Files.write(arguments, List.of("-cp", '"' + System.getProperty("java.class.path").replace("\\", "\\\\") + '"'));
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "-Xmx1G",
                "--add-opens", "java.base/java.lang.invoke=ALL-UNNAMED", "@" + arguments, FirstUseLocksTest.class.getName(), which));
        Process java = new ProcessBuilder(command).directory(folder.toFile()).redirectErrorStream(true).redirectOutput(said.toFile()).start();
        try {
            assertTrue(java.waitFor(150, TimeUnit.SECONDS), "it neither ended nor gave up");
            String all = Files.readString(said);
            assertTrue(all.contains(DONE), all.substring(Math.max(0, all.length() - 6000)));
            assertEquals(0, java.exitValue());
        } finally {
            java.destroyForcibly().waitFor();
        }
    }

    private interface Asks {
        Object get() throws Exception;
    }

    private static Object made(String name) throws Exception {
        return Class.forName("legacyconnector." + name, true, FirstUseLocksTest.class.getClassLoader());
    }

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        String later = "v1_12_2.net.minecraft.init.", older = "v1_7_10.net.minecraft.init.";
        List<Asks> both = switch (args[0]) {
            case "classes1122" -> List.of(() -> made(later + "Items"), () -> made(later + "Blocks"));
            case "wrapped1122" -> List.of(() -> Vanilla1122.itemForModern(net.minecraft.world.item.Items.WHITE_BANNER), () -> made(later + "Blocks"));
            case "looked1122" -> List.of(() -> org.kylebeep.legacyconnector.v1_12_2.bridge.Registries1122.ITEMS.getValue(
                    new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation("minecraft:reeds")), () -> made(later + "Items"));
            case "classes1710" -> List.of(() -> made(older + "Items"), () -> made(older + "Blocks"));
            case "numbered1710" -> List.of(() -> org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.byId(260), () -> made(older + "Items"));
            case "named1710" -> List.of(() -> org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.registeredById(1), () -> made(older + "Blocks"));
            case "placed1710" -> List.of(() -> org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.rawLegacyBlock(
                    net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()), () -> made(older + "Blocks"));
            case "carried1710" -> List.of(() -> org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.legacyItemOf(
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.APPLE)), () -> made(older + "Items"));
            case "placed1122" -> List.of(() -> {
                var stone = Vanilla1122.blockForModern(net.minecraft.world.level.block.Blocks.STONE);
                return stone == legacyconnector.v1_12_2.net.minecraft.init.Blocks.STONE ? stone : null;
            }, () -> made(later + "Blocks"));
            default -> throw new IllegalArgumentException(args[0]);
        };
        var start = new CyclicBarrier(both.size());
        var threads = new ArrayList<Thread>();
        var answers = new Object[both.size()];
        for (int i = 0; i < both.size(); i++) {
            int place = i;
            Thread t = new Thread(() -> {
                try {
                    start.await();
                    answers[place] = both.get(place).get();
                } catch (Throwable e) {
                    e.printStackTrace();
                }
            });
            t.setDaemon(true);
            threads.add(t);
            t.start();
        }
        long until = System.nanoTime() + TimeUnit.SECONDS.toNanos(40);
        for (Thread t : threads) t.join(Math.max(1, TimeUnit.NANOSECONDS.toMillis(until - System.nanoTime())));
        boolean done = answers[0] != null && answers[1] != null;
        if (!done) for (Thread t : threads) {
            System.out.println(t.getState());
            for (var at : t.getStackTrace()) System.out.println("  " + at);
        }
        System.out.println(done ? DONE : "one waits for the other, or got nothing");
        System.out.flush();
        Runtime.getRuntime().halt(done ? 0 : 1);
    }
}
