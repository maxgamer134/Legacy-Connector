package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** An item a mod built and never registered, saved beside five apples: one of a hosted old mod costs its own slot, one of a present mod what it costs in the game alone. */
class UnregisteredItemSavesMixinTest {
    private static final String STACK = "net.minecraft.world.item.ItemStack", IN = "net.minecraft.world.item.component.";
    private static final Map<String, String> MIXINS = new TreeMap<>(Map.of(STACK, "ItemStackUnregisteredMixin", IN + "ItemContainerContents", "ItemContainerContentsUnregisteredMixin",
            IN + "BundleContents", "CarriedStackListsUnregisteredMixin", IN + "ChargedProjectiles", "CarriedStackListsUnregisteredMixin"));

    @Test
    void anOldModsItemCostsOnlyItsOwnSlot(@TempDir Path dir) throws Exception {
        Path root = Files.createDirectory(dir.resolve("game"));
        for (var e : MIXINS.entrySet()) {
            Path own = Files.createDirectory(dir.resolve(e.getKey().substring(e.getKey().lastIndexOf('.') + 1))), type = root.resolve(e.getKey().replace('.', '/') + ".class");
            PutBackHooks1165MixinTest.applied(own, e.getValue(), e.getKey());
            Files.createDirectories(type.getParent());
            Files.copy(own.resolve("out.class"), type);
        }
        String kept = "5 minecraft:apple, none";
        assertEquals(lines(kept, kept, kept, kept, kept, kept, kept, kept, "5 minecraft:apple", "5 minecraft:apple", "none", "{Slot:3b,count:2,id:\"minecraft:air\"}"), run(dir, root, "old"), () -> log(dir));
        // the player's file is the one written before
        String lost = "not saved";
        List<String> game = lines(lost, lost, lost, lost, lost, "1 minecraft:stick, none", lost, lost, lost, lost, lost, lost);
        assertEquals(game, run(dir, root, "present"), () -> log(dir));
        assertEquals(game, run(dir, null, "old"), () -> "without the repair: " + log(dir));
    }

    /** What the last process said: why a place was not saved. */
    private static String log(Path dir) {
        try {
            return Files.readString(dir.resolve("lines.log"));
        } catch (java.io.IOException e) {
            return e.toString();
        }
    }

    private static List<String> lines(String... found) {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < found.length; i++) out.add(UnregisteredItemSavesRun.PLACES.get(i) + ": " + found[i]);
        return out;
    }

    private static List<String> run(Path dir, Path root, String whose) throws Exception {
        Path out = dir.resolve("lines.txt"), log = dir.resolve("lines.log"), argFile = dir.resolve("lines.args"), work = Files.createTempDirectory(dir, "run");
        String cp = ((root == null ? "" : root + File.pathSeparator) + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx1g\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, UnregisteredItemSavesRun.class.getName(),
                out.toString(), whose, work.toString()).directory(work.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(240, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log));
        return Files.readAllLines(out);
    }
}
