package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** The mixins of the places in {@code CoremodEnds1122} and the profiler's end find their methods in the game's classes. */
class CoremodEnds1122MixinTest {
    @Test
    void thePlacesAreInTheGamesMethods(@TempDir Path dir) throws Exception {
        everyReturn(dir, "KeyMappingDownHook1122Mixin", "net.minecraft.client.KeyMapping", "isDown", "coremodKeyDown");
        everyReturn(dir, "KeyMappingDownHook1122Mixin", "net.minecraft.client.ToggleKeyMapping", "isDown", "coremodKeyDown"); // sneak, sprint
        everyReturn(dir, "BiomeRainHook1122Mixin", "net.minecraft.world.level.biome.Biome", "getPrecipitationAt", "coremodRains");
        assertEquals(1, calls(dir, "FunctionManagerTickHook1122Mixin", "net.minecraft.server.ServerFunctionManager", "tick", "coremodTickStart")[0]);
        everyReturn(dir, "FunctionManagerTickHook1122Mixin", "net.minecraft.server.ServerFunctionManager", "tick", "coremodTickEnd");
        everyReturn(dir, "ActiveProfilerGame1122Mixin", "net.minecraft.util.profiling.ActiveProfiler", "popPush", "coremodProfilerSwitched");
    }

    @Test
    void theLoomsMenuAndItsScreenAskForTheLayers(@TempDir Path dir) throws Exception {
        assertEquals(1, calls(dir, "LoomLayersHookMixin", "net.minecraft.world.inventory.LoomMenu", "slotsChanged", "coremodBannerLayers")[0]);
        assertEquals(1, calls(dir, "LoomScreenLayersHookMixin", "net.minecraft.client.gui.screens.inventory.LoomScreen", "containerChanged", "coremodBannerLayers")[0]);
    }

    @Test
    void theGameTellsOfChangedBlocksAndEarnedAdvancements(@TempDir Path dir) throws Exception {
        assertEquals(1, calls(dir, "LevelChangedNeighbours1122Mixin", "net.minecraft.world.level.Level", "markAndNotifyBlock", "tellNeighbours")[0]);
        assertEquals(1, calls(dir, "PlayerAdvancementsEarnedMixin", "net.minecraft.server.PlayerAdvancements", "award", "earnedUnseen")[0]);
    }

    /** One call at each way out; how many there are differs between the game as released and as built from its sources. */
    private static void everyReturn(Path dir, String mixin, String target, String method, String handler) throws Exception {
        int[] found = calls(dir, mixin, target, method, handler);
        assertTrue(found[1] > 0, method);
        assertEquals(found[1], found[0], method);
    }

    /** How many calls of the handler, and how many returns, the methods {@code method} of the game's class have with the mixin applied. */
    private static int[] calls(Path dir, String mixin, String target, String method, String handler) throws Exception {
        Path root = dir.resolve(mixin + handler), log = dir.resolve(mixin + ".txt"), argFile = dir.resolve(mixin + ".args"), out = dir.resolve(mixin + ".class");
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("one.json"), "{\"required\":true,\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\",\"mixins\":[\"" + mixin + "\"]}");
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx512m\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, GameMixinRun.class.getName(), out.toString(), "one.json", target)
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(180, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        assertTrue(Files.isRegularFile(out), Files.readString(log, StandardCharsets.UTF_8));
        ClassNode node = new ClassNode();
        new ClassReader(Files.readAllBytes(out)).accept(node, 0);
        int calls = 0, returns = 0;
        for (MethodNode m : node.methods) {
            if (!m.name.equals(method)) continue;
            for (AbstractInsnNode i : m.instructions) {
                if (i.getOpcode() >= Opcodes.IRETURN && i.getOpcode() <= Opcodes.RETURN) returns++;
                if (i instanceof MethodInsnNode c && (c.name.endsWith("$" + handler) || c.name.endsWith("$" + handler + "Supplied"))) calls++;
            }
        }
        return new int[] {calls, returns};
    }
}
