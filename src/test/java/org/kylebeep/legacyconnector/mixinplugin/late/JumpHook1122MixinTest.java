package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * Jumps and looks for a target through the game's own code with the layer's mixins in it ({@code jumps.Jumps}). A coremod made the jump speed of 1.12.2's
 * {@code EntityLivingBase} 1.0: who jumps with that class's jump goes up with it, a slime (0.42), a magma cube (0.42 and a tenth of its size) and a ridden horse
 * (its strength) keep numbers of their own.
 */
class JumpHook1122MixinTest {
    @Test
    void onlyTheJumpThatAskedTheGetterChanges(@TempDir Path dir) throws Exception {
        Path root = dir.resolve("root"), log = dir.resolve("log.txt"), argFile = dir.resolve("args");
        Path service = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(service.getParent());
        Files.writeString(service, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("layer.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\","
                + "\"mixins\":[\"LivingEntityJumpHook1122Mixin\",\"TargetingHiddenHookMixin\"],\"injectors\":{\"defaultRequire\":1}}");
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx768m\n-Dfixture.run=jumps.Jumps\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        Process p = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, HurtRun.class.getName(), "layer.json")
                .redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(180, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        String out = Files.readString(log, StandardCharsets.UTF_8);
        assertTrue(out.contains("DONE"), out);
        Map<String, String> hits = new TreeMap<>();
        for (Matcher h = Pattern.compile("HIT ([^=]+)=(.*)").matcher(out); h.find();) hits.put(h.group(1), h.group(2).trim());
        Map<String, String> want = new TreeMap<>(Map.of("mob", "1.00", "player", "1.00", "slime", "0.42", "magma", "0.62", "horse", "0.21", "asked", "0.42"));
        want.putAll(Map.of("target goes on", "false asked 1", "target near", "true asked 1", "target far", "false asked 1", "target hidden", "false asked 1"));
        // only a task that attacks takes the hook's yes, and only for somebody its own condition lets through
        want.putAll(Map.of("target wanted", "true asked 1", "target unwanted", "false asked 0", "target followed unseen", "false asked 1", "target followed",
                "true asked 1", "target followed for no food", "false asked 0"));
        // 1.7.10 asked for the bed on the server only
        want.putAll(Map.of("bed gone, server", "true", "bed gone, client", "false", "bed there, server", "false", "bed there, client", "true"));
        assertEquals(want, hits, out);
    }

    /** The mixins of the head hooks whose handlers changed, each on its class. */
    @Test
    void theirMixinsFit(@TempDir Path name, @TempDir Path place, @TempDir Path furnace, @TempDir Path digging) throws Exception {
        for (Object[] m : List.of(new Object[] {name, "LivingEntityRendererNameHookMixin", "net.minecraft.client.renderer.entity.LivingEntityRenderer", "shouldShowName", "NameShown"},
                new Object[] {place, "BlockItemPlaceHook1122Mixin", "net.minecraft.world.item.BlockItem", "canPlace", "MayPlace"},
                new Object[] {furnace, "FurnaceInputHookMixin", "net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity", "canPlaceItem", "FurnaceInput"},
                new Object[] {digging, "MultiPlayerGameModeMixin", "net.minecraft.client.multiplayer.MultiPlayerGameMode", "destroyBlock", "NoBlockBreaking"})) {
            var node = PutBackHooks1165MixinTest.applied((Path) m[0], (String) m[1], (String) m[2]);
            assertTrue(node.methods.stream().filter(x -> x.name.equals(m[3])).flatMap(x -> PutBackHooks1165MixinTest.calls(x).stream())
                    .anyMatch(c -> c.contains("legacyconnector$") && c.contains((String) m[4])), m[1] + " in " + m[3]);
        }
    }
}
