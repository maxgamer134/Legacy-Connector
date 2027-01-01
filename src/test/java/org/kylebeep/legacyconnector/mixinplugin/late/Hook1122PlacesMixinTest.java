package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;

/** Places of 1.12.2 coremods in the game's own classes, with the layer's mixins applied by the real Mixin and the methods called. */
class Hook1122PlacesMixinTest {
    @Test
    void aMobSetsItsArmsAfterTheHooksPosedItsModel(@TempDir Path dir) throws Exception {
        var said = run(dir, "mixin", mixins("legacyconnector.mixins.json", "HumanoidModelPose1122Mixin", "VexModelPose1122Mixin"), "poses",
                "net.minecraft.client.model.HumanoidModel,net.minecraft.client.model.VexModel",
                "org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122=" + StandInBodies1122.class.getName());
        assertEquals("0.5 true", said.get("zombie"), "the head keeps the hook's turn, the arms are the zombie's");
        assertEquals("0.5 true", said.get("enderman"));
        assertEquals("0.5 9.0", said.get("vex"), "its model is no humanoid one today");
    }

    @Test
    void anAddressPassesTheHookOnce(@TempDir Path dir) throws Exception {
        var said = run(dir, "mixin", mixins("legacyconnector.mixins.json", "ServerAddressHook1122Mixin"), "addresses",
                "net.minecraft.client.multiplayer.resolver.ServerAddress");
        assertEquals("127.0.0.1 1 1", said.get("typed"));
        assertEquals("127.0.0.1 1 1", said.get("read"), "a mod read it and connects to the host and port");
        assertEquals("127.0.0.1 1 1", said.get("old"), "the same by a 1.7.10 mod");
        assertEquals("no server 1", said.get("ping"), "the pinger reads it twice");
        assertEquals("2", said.get("apart"), "two questions are two");
    }

    @Test
    void theCreativeScreenOpensOnTheTabAModWrote(@TempDir Path dir) throws Exception {
        var said = run(dir, "mixin", mixins("legacyconnector.mixins.json", "CreativeTabRelistMixin"), "creative",
                "net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen");
        assertEquals("combat", said.get("untouched"), "the tab shown last");
        assertEquals("search", said.get("1.12.2"));
        assertEquals("search", said.get("1.7.10"));
        assertEquals("food_and_drinks 7 6", said.get("after"), "the old fields follow what is shown");
        assertEquals("food_and_drinks", said.get("again"), "a choice counts once");
    }

    @Test
    void aPistonAsksTheStateForItsTileEntity(@TempDir Path dir) throws Exception {
        var said = run(dir, "mixin", mixins("legacyconnector.mixins.json", "PistonTileOfStateMixin"), "pushes", "net.minecraft.world.level.block.piston.PistonBaseBlock");
        assertEquals("true false", said.get("1.12.2 with"), "an entity block's state that has one stays");
        assertEquals("true true", said.get("1.12.2 without"), "the same block in a state without one is pushed");
        assertEquals("true false", said.get("1.7.10 with"));
        assertEquals("true true", said.get("1.7.10 without"));
        assertEquals("true false", said.get("1.12.2 failing"), "a block that cannot answer may hold something");
        assertEquals("true false", said.get("1.7.10 failing"));
        assertEquals("true false", said.get("1.12.2 without, one left there"), "what still lies there would be lost");
        assertEquals("true false", said.get("1.7.10 without, one left there"));
        assertEquals("true false", said.get("chest"));
        assertEquals("false true", said.get("stone"));
    }

    @Test
    void sodiumsMesherAsksWhatABlockIsDrawnAs(@TempDir Path dir) throws Exception {
        String sodium = "net/caffeinemc/mods/sodium/client/", own = SodiumStandIns.class.getName().replace('.', '/') + "$";
        Map<String, String> names = Map.of(own + "Context", sodium + "render/chunk/compile/ChunkBuildContext", own + "Token", sodium + "util/task/CancellationToken",
                own + "Output", sodium + "render/chunk/compile/ChunkBuildOutput", own + "Renderer", sodium + "render/chunk/compile/pipeline/BlockRenderer",
                own + "Task", sodium + "render/chunk/compile/tasks/ChunkBuilderMeshingTask");
        named(dir, names);
        var said = run(dir, "mixin.compat", mixins("legacyconnector.compat.mixins.json", "SodiumDrawnAsMixin"), "sodium",
                "net.caffeinemc.mods.sodium.client.render.chunk.compile.tasks.ChunkBuilderMeshingTask");
        assertEquals("gold gold_block stone", said.get("at5"), "model and state are the answer's, the block stays itself");
        assertEquals("stone stone stone", said.get("at6"));
        assertEquals("stone stone stone", said.get("without"));
    }

    @Test
    void embeddiumsMesherAsksItToo(@TempDir Path dir) throws Exception {
        String embeddium = "org/embeddedt/embeddium/", own = EmbeddiumStandIns.class.getName().replace('.', '/') + "$";
        named(dir, Map.of(own + "Context", embeddium + "impl/render/chunk/compile/ChunkBuildContext", own + "Token", embeddium + "impl/util/task/CancellationToken",
                own + "Output", embeddium + "impl/render/chunk/compile/ChunkBuildOutput", own + "Place", embeddium + "api/render/chunk/BlockRenderContext",
                own + "Task", embeddium + "impl/render/chunk/compile/tasks/ChunkBuilderMeshingTask"));
        var said = run(dir, "mixin.embeddium", mixins("legacyconnector.embeddium.mixins.json", "EmbeddiumDrawnAsMixin"), "embeddium",
                "org.embeddedt.embeddium.impl.render.chunk.compile.tasks.ChunkBuilderMeshingTask");
        assertEquals("gold gold_block stone gold_block", said.get("at5"), "model, state and layers are the answer's, the block stays itself");
        assertEquals("stone stone stone stone", said.get("at6"));
        assertEquals("stone stone stone stone", said.get("without"));
    }

    /** Writes the stand-ins' classes under the names of the mod they stand in for. */
    private void named(Path dir, Map<String, String> names) throws Exception {
        for (var e : names.entrySet()) {
            Path file = dir.resolve("root").resolve(e.getValue() + ".class");
            Files.createDirectories(file.getParent());
            ClassWriter w = new ClassWriter(0);
            ClassVisitor alone = new ClassVisitor(Opcodes.ASM9, w) { // no nest: each is a class of its own there
                @Override public void visitNestHost(String host) {}
                @Override public void visitInnerClass(String name, String outer, String inner, int access) {}
            };
            try (InputStream in = getClass().getClassLoader().getResourceAsStream(e.getKey() + ".class")) {
                new ClassReader(in.readAllBytes()).accept(new ClassRemapper(alone, new SimpleRemapper(names)), 0);
            }
            Files.write(file, w.toByteArray());
        }
    }

    /** Those of the mixins the layer's own config names: one that is not there is not applied in the game either. */
    private static List<String> mixins(String config, String... wanted) throws Exception {
        String text;
        try (InputStream in = Hook1122PlacesMixinTest.class.getClassLoader().getResourceAsStream(config)) {
            text = new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
        List<String> there = new ArrayList<>();
        for (String one : wanted) if (text.contains('"' + one + '"')) there.add(one);
        return there;
    }

    private static Map<String, String> run(Path dir, String folder, List<String> mixins, String check, String targets, String... standIns) throws Exception {
        Path root = dir.resolve("root"), log = dir.resolve("log.txt"), argFile = dir.resolve("args.txt");
        Path services = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(services.getParent());
        Files.writeString(services, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("places.json"), "{\"required\":true,\"package\":\"org.kylebeep.legacyconnector." + folder
                + "\",\"compatibilityLevel\":\"JAVA_21\",\"mixins\":[" + (mixins.isEmpty() ? "" : '"' + String.join("\",\"", mixins) + '"') + "]}");
        // the class path is longer than a Windows command line takes
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx1g\n--add-opens\njava.base/java.lang.invoke=ALL-UNNAMED\n-Dmixin.service=" + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
        var command = new ArrayList<>(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "@" + argFile, GamePlacesRun.class.getName(), "places.json",
                check, targets));
        command.addAll(List.of(standIns));
        Process p = new ProcessBuilder(command).directory(dir.toFile()).redirectErrorStream(true).redirectOutput(log.toFile()).start();
        if (!p.waitFor(300, TimeUnit.SECONDS)) {
            p.destroyForcibly();
            throw new AssertionError("timed out: " + Files.readString(log));
        }
        String out = Files.readString(log, StandardCharsets.UTF_8);
        assertTrue(out.contains("DONE"), out);
        Map<String, String> said = new LinkedHashMap<>();
        for (var m = Pattern.compile("RUN ([^=]+)=(.*)").matcher(out); m.find();) said.put(m.group(1), m.group(2).trim());
        return said;
    }
}
