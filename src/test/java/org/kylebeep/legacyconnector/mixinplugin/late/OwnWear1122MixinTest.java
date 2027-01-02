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
 * 1.12.2 set a tool's damage, read it again and broke the tool when that was past its maximum; the modern game breaks it by the sum it worked out before. The
 * game's {@code ItemStack} with {@code ItemStackOwnWear1122Mixin}, applied by the real Mixin, is hit with in a JVM of its own ({@link OwnWear1122Run}).
 */
class OwnWear1122MixinTest {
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
                + "\"mixins\":[\"ItemStackItemAccess\",\"ItemStackOwnWear1122Mixin\"],\"injectors\":{\"defaultRequire\":1}}");
        Path made = dir.resolve("ItemStack.class");
        run("apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(), "wear.json", STACK);
        Files.move(made, stack);
        List<String> out = run("wear", root, "-Dfile.encoding=UTF-8", OwnWear1122Run.class.getName());

        // controls: a maximum of 100 is 101 hits, as in 1.12.2
        has(out, "plain hits=101 broken=1 left=0 damage=-");
        has(out, "tagged hits=101 broken=1 left=0 damage=-");
        // never past the maximum: never gone
        has(out, "stopping hits=300 broken=0 left=1 damage=100");
        has(out, "block hits=300 broken=0 left=1 damage=100");
        has(out, "empty hits=300 broken=0 left=1 damage=100");
        has(out, "empty asked=300");
        has(out, "charged hits=300 broken=0 left=1 damage=100");
        has(out, "charged energy=0");
        // a maximum only the stack knows is not one higher in the modern game
        has(out, "perStackStopping hits=300 broken=0 left=1 damage=100");
        has(out, "perStackWearing hits=101 broken=1 left=0 damage=-");
        has(out, "perStackPlain hits=101 broken=1 left=0 damage=-");
        has(out, "perStackBlock hits=101 broken=1 left=0 damage=-");
        has(out, "unbreakable left=1 damage=0");
        has(out, "huge Tool left=0");
        has(out, "huge Stopping left=1");
        has(out, "huge Tagged left=0");

        // the legacy stack's damageItem
        for (String how : List.of("held ", "stored ")) {
            has(out, how + "perStack hits=101 told=" + (how.equals("held ") ? 1 : 0));
            has(out, how + "five left=4 damage=0");
            has(out, how + "past left=0 damage=-");
            has(out, how + "repaired left=1 damage=30");
            has(out, how + "tagged left=1 damage=500");
            // an item that pays with energy pays for the whole hit
            has(out, how + "paid=5000");
            has(out, how + "paid all=2147483647");
            // unbreaking spares three points of four, however large the hit
            has(out, how + "level 255 left=0 damage=-");
            has(out, how + "share=5/20");
            has(out, how + "share of all=5/20");
            has(out, how + "wrapped left=0 damage=-");
        }
        // and of armour's points three tenths: 1.12.2 let it spare only four of ten
        has(out, "stored armor share=14/20");
        has(out, "game's left=0 damage=-");

        // a worn tool whose maximum only its tag tells, kept by a 1.7.10 mod: saved, sent, as number, damage and tag, its tag filled afterwards
        for (String how : List.of("saved", "sent", "sent by FML", "recorded", "filled", "turned")) has(out, "wear " + how + " 37+null max=100");
        has(out, "wear repaired 5+null max=100");
        has(out, "wear any 0+32767 max=100");
        // without the tag it is no tool: the number stays what it is
        has(out, "wear untagged 0+37 max=0");
        // what earlier versions stored: healed once, and a tool used since keeps its later damage
        has(out, "wear healed 37+null max=100");
        has(out, "wear used since 41+null max=100");
        // a durability of the stack's own on an item without one
        has(out, "wear own saved 7+null max=50");
        has(out, "wear own new 0+null max=50");
        has(out, "wear own repaired 0+null max=50");
        has(out, "wear own saved by earlier versions 7+null max=50");
        has(out, "wear own in 1.12.2 7+null max=50");

        // the number of a stack is the same through every view of it
        has(out, "number on first=1/1 second=1 copy=1 saved=1 equal=true air+1 x1");
        has(out, "number off first=0/0 second=0 copy=0 saved=0 equal=true air+null x1");
        has(out, "number any first=0/0 second=32767 copy=0 saved=0 equal=false air+null x1");
        has(out, "number wool first=14/14 second=14 copy=14 saved=14 equal=true red_wool+null x5");
        has(out, "number wool name=named");
        has(out, "number wool any first=14/14 second=32767 copy=14 saved=14 equal=false red_wool+null x5");
        has(out, "number log first=0/0 second=4 copy=0 saved=0 equal=false oak_log+null x1");
        has(out, "number birch first=2/2 second=2 copy=2 saved=2 equal=true birch_log+null x1");
        has(out, "number map first=7/7 second=7 copy=7 saved=7 equal=true filled_map+null x1");
        has(out, "number map id=7");
        has(out, "number hoe first=3/3 second=3 copy=3 saved=3 equal=true iron_hoe+null x1");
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
