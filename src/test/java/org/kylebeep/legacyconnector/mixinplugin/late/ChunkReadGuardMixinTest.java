package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The game's own reading of a chunk with the layer's mixin in it, alone and beside one that puts the event off as C2ME does ({@link ChunkReadGuardRun}). */
class ChunkReadGuardMixinTest {
    private static final String SERIALIZER = "net.minecraft.world.level.chunk.storage.ChunkSerializer", EVENT = "net.neoforged.neoforge.event.level.ChunkDataEvent";

    @TempDir
    Path all;
    private int runs;

    private List<String> read(String configs, String mod) throws Exception {
        Path dir = Files.createDirectories(all.resolve("run" + runs++));
        Path root = FakePlayers1201MixinTest.root(dir);
        String rest = "\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\",\"injectors\":{\"defaultRequire\":1},\"mixins\":[\"";
        Files.writeString(root.resolve("layer.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin.mixinextras" + rest + "ChunkReadListenersMixin\"]}");
        Files.writeString(root.resolve("turn.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin" + rest + "ChunkDataTurnMixin\"]}");
        Files.writeString(root.resolve("later.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixinplugin.late.laterpost" + rest + "LaterPostMixin\"]}");
        String[][] targets = {{configs, SERIALIZER}, {"turn.json", EVENT}};
        for (String[] target : targets) {
            Path made = dir.resolve("made.class"), to = root.resolve(target[1].replace('.', '/') + ".class");
            FakePlayers1201MixinTest.run(dir, "apply-" + target[1], root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(),
                    target[0], target[1], root.toString());
            Files.createDirectories(to.getParent());
            Files.move(made, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        }
        return FakePlayers1201MixinTest.run(dir, "read", root, "-Dlegacyconnector.forge1201.mods=oldmod", ChunkReadGuardRun.class.getName(), mod);
    }

    private static void has(String line, List<String> out) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out));
    }

    @Test
    void theLandAndTheDataStay() throws Exception {
        has("read later=0 next=1 land=true pipes=5", read("layer.json", "oldmod"));
    }

    @Test
    void alsoWhenAnotherModPostsTheEventLater() throws Exception {
        has("read later=1 next=1 land=true pipes=5", read("later.json,layer.json", "oldmod"));
        has("read later=1 next=1 land=true pipes=5", read("layer.json,later.json", "oldmod"));
    }

    @Test
    void aModernModsExceptionDoesNotCostItEither() throws Exception {
        has("read later=0 next=1 land=true pipes=5", read("layer.json", "newmod"));
    }

    @Test
    void theyAreInTheLists() throws Exception {
        assertTrue(config("legacyconnector.mixins.json").contains("\"ChunkDataTurnMixin\""));
        assertTrue(config("legacyconnector.mixinextras.mixins.json").contains("\"ChunkReadListenersMixin\""));
    }

    private static String config(String name) throws Exception {
        try (var in = ChunkReadGuardMixinTest.class.getResourceAsStream("/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
