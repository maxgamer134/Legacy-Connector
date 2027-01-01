package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** An item a mod built and never registered, sent to a player or asked about: one of a hosted old mod is no reason to close the connection or to stop, one of a present mod is what it is in the game alone. */
class UnregisteredItemSentMixinTest {
    private static final String ITEM = "net.minecraft.world.item.";
    private static final Map<String, String> MIXINS = new TreeMap<>(Map.of("net.minecraft.core.Holder$Reference", "HolderUnregisteredItemMixin", ITEM + "ItemStack$2", "ItemStackShownUnregisteredMixin",
            ITEM + "component.BundleContents", "CarriedStackListsUnregisteredMixin", ITEM + "component.ChargedProjectiles", "CarriedStackListsUnregisteredMixin",
            "net.minecraft.network.chat.HoverEvent$ItemStackInfo", "HoverItemUnregisteredMixin"));

    @Test
    void anOldModsItemClosesNoConnection(@TempDir Path dir) throws Exception {
        Path root = Files.createDirectory(dir.resolve("game"));
        for (var e : MIXINS.entrySet()) {
            Path own = Files.createDirectory(dir.resolve(e.getKey().substring(e.getKey().lastIndexOf('.') + 1))), type = root.resolve(e.getKey().replace('.', '/') + ".class");
            PutBackHooks1165MixinTest.applied(own, e.getValue(), e.getKey());
            Files.createDirectories(type.getParent());
            Files.copy(own.resolve("out.class"), type);
        }
        String apples = "5 minecraft:apple";
        assertEquals(List.of("an apple: " + apples + " in 20", "asked: an apple true, this false, fuel null, in a set true false", "window: " + apples + ", none, " + apples + "; carried none; the server's own stays", "where an item must be: 1 minecraft:barrier",
                "shulker box: " + apples + ", none, " + apples, "bundle: " + apples, "crossbow: " + apples, "cooldown: minecraft:air 20", "statistics: air 3, apple 4",
                "trade: costs none, gives 1 minecraft:barrier, 7 times", "message: by a sword, shows 1 minecraft:barrier"), run(dir, root, "old"), () -> log(dir));
        List<String> game = List.of("an apple: " + apples + " in 20", "asked: refused", "window: " + apples + ", none, " + apples + "; carried none; the server's own stays", "where an item must be: refused", "shulker box: " + apples + ", none, " + apples, "bundle: refused", "crossbow: refused", "cooldown: minecraft:air 20",
                "statistics: air 3, apple 4", "trade: refused", "message: refused");
        assertEquals(game, run(dir, root, "present"), () -> log(dir));
        assertEquals(game, run(dir, null, "old"), () -> "without the repair: " + log(dir));
    }

    private static String log(Path dir) {
        try {
            return Files.readString(dir.resolve("lines.log"));
        } catch (java.io.IOException e) {
            return e.toString();
        }
    }

    private static List<String> run(Path dir, Path root, String whose) throws Exception {
        Path out = dir.resolve("lines.txt"), log = dir.resolve("lines.log"), argFile = dir.resolve("lines.args"), work = Files.createTempDirectory(dir, "run");
        // the class path is longer than a Windows command line takes
        String cp = ((root == null ? "" : root + File.pathSeparator) + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx1g\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, UnregisteredItemSentRun.class.getName(),
                out.toString(), whose).directory(work.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(240, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), () -> log(dir));
        return Files.readAllLines(out);
    }
}
