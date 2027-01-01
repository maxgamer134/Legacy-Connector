package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 1.7.10 set a tool's damage, read it again and broke the tool when that was past its maximum; the modern game breaks it by the sum it worked out before. The
 * game's {@code ItemStack} with {@code ItemStackOwnWear1710Mixin}, applied by the real Mixin, is hit with in a JVM of its own ({@link OwnWear1710Run}).
 */
class OwnWear1710MixinTest {
    private static final String STACK = "net.minecraft.world.item.ItemStack";

    @TempDir
    Path dir;

    @Test
    void aToolThatKeepsItsDamageItselfBreaksByWhatItSaysAfterwards() throws Exception {
        Path root = dir.resolve("root"), stack = root.resolve(STACK.replace('.', '/') + ".class");
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.createDirectories(stack.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("wear.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"ItemStackItemAccess\",\"ItemStackOwnWear1710Mixin\"],\"injectors\":{\"defaultRequire\":1}}");
        Path made = dir.resolve("ItemStack.class");
        run("apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(), "wear.json", STACK);
        Files.move(made, stack);
        List<String> out = run("wear", root, "-Dfile.encoding=UTF-8", OwnWear1710Run.class.getName());

        // controls: a maximum of 100 is 101 hits, as in 1.7.10
        has(out, "plain hits=101 broken=1 left=0 damage=-");
        has(out, "tagged hits=101 broken=1 left=0 damage=-");
        has(out, "vanilla hits=59 broken=1 left=0 damage=-");
        // never past the maximum: never gone
        has(out, "stopping hits=300 broken=0 left=1 damage=100");
        has(out, "modest hits=300 broken=0 left=1 damage=100");
        has(out, "block hits=300 broken=0 left=1 damage=100");
        has(out, "empty hits=300 broken=0 left=1 damage=100");
        has(out, "empty asked=300");
        has(out, "charged hits=300 broken=0 left=1 damage=100");
        has(out, "charged energy=0");
        // a maximum only the stack knows, with and without subtypes
        has(out, "perStack hits=101 broken=1 left=0 damage=-");
        has(out, "perStackKinds hits=101 broken=1 left=0 damage=-");
        has(out, "taggedKinds hits=101 broken=1 left=0 damage=-");
        has(out, "kinds hits=300 broken=0 left=1 damage=0");
        has(out, "turning left=1 turned=true");
        has(out, "huge Tool left=0");
        has(out, "huge Stopping left=1");
        has(out, "huge Tagged left=0");
        has(out, "two left=1 damage=0");
        // the whole hit, and Unbreaking's share of it
        has(out, "level 255 left=0");
        has(out, "wrapped left=0");
        for (int amount : new int[] {5000, 20_000, Integer.MAX_VALUE}) {
            has(out, "paid " + amount + " at 0=" + amount);
            has(out, "paid " + amount + " at 3=5/20");
        }
    }

    private static void has(List<String> out, String line) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out));
    }

    private List<String> run(String name, Path root, String option, String... main) throws Exception {
        Path log = dir.resolve(name + ".txt"), argFile = dir.resolve(name + ".args");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx512m\n" + option + "\n-cp\n\"" + cp + "\"\n");
        var command = new java.util.ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile));
        command.addAll(List.of(main));
        Process p = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(120, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertEquals(0, p.exitValue(), Files.readString(log, StandardCharsets.UTF_8));
        return Files.readAllLines(log);
    }
}
