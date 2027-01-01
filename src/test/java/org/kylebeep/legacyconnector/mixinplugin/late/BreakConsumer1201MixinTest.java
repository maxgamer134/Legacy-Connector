package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * A Forge item's {@code damageItem} may tell the break callback the entity: the game's {@code ItemStack} with the layer's mixin applied by the real Mixin,
 * used in a JVM of its own.
 */
class BreakConsumer1201MixinTest {
    @Test
    void theBreakCallbackTakesTheEntity(@TempDir Path dir) throws Exception {
        String target = "net.minecraft.world.item.ItemStack";
        PutBackHooks1165MixinTest.applied(dir, "ItemStackBreakConsumer1201Mixin", target);
        Path mixed = dir.resolve("mixed"), to = mixed.resolve(target.replace('.', '/') + ".class");
        Files.createDirectories(to.getParent());
        Files.copy(dir.resolve("out.class"), to);
        Path argFile = dir.resolve("args"), log = dir.resolve("log.txt");
        String cp = (mixed + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx1g\n--add-opens\njava.base/java.lang.invoke=ALL-UNNAMED\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, BreakConsumer1201Run.class.getName())
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(200, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        String out = Files.readString(log);
        assertEquals(0, p.exitValue(), out);
        assertTrue(out.contains("wear=told the item"), out);
        assertTrue(out.contains("emptied true told 1 its item"), out);
    }
}
