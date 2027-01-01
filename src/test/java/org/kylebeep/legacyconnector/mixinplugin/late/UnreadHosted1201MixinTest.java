package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The game's readers of chunks, structure pieces, entities and a player's vehicle with the layer's mixins in them, run in a JVM of its own ({@link UnreadHosted1201Run}). */
class UnreadHosted1201MixinTest {
    private static final List<String> EXTRAS = List.of("ChunkReadListenersMixin", "EntityLinkage1201Mixin", "UnreadPiece1201Mixin", "UnreadVehicleMixin");
    private static final String[] TARGETS = {"net.minecraft.world.entity.EntityType", "net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer",
            "net.minecraft.world.level.chunk.storage.ChunkSerializer", "net.minecraft.server.players.PlayerList"};

    @TempDir
    static Path dir;
    private static List<String> out;

    /** Every injector must find its place ({@code defaultRequire}), also those in the two classes the run does not call. */
    @BeforeAll
    static void apply() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        String start = "{\"package\":\"org.kylebeep.legacyconnector.mixin", rest = "\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\",\"injectors\":{\"defaultRequire\":1},\"mixins\":[";
        Files.writeString(root.resolve("unread.json"), start + rest + "\"EntityTypeUnreadMixin\"]}");
        Files.writeString(root.resolve("extras.json"), start + ".mixinextras" + rest + "\"" + String.join("\",\"", EXTRAS) + "\"]}");
        for (String target : TARGETS) {
            Path made = dir.resolve("made.class"), to = root.resolve(target.replace('.', '/') + ".class");
            FakePlayers1201MixinTest.run(dir, "apply-" + target, root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(), made.toString(),
                    "unread.json,extras.json", target, root.toString());
            Files.createDirectories(to.getParent());
            Files.move(made, to);
        }
        out = FakePlayers1201MixinTest.run(dir, "read", root, "-Dlegacyconnector.forge1201.mods=oldmod", UnreadHosted1201Run.class.getName());
    }

    private static void has(String line) {
        assertTrue(out.contains(line), () -> line + " expected in " + String.join(" | ", out));
    }

    @Test
    void aHostedModsPieceIsSavedAsItWasRead() {
        has("piece oldmod:throwing true");
        has("piece oldmod:unlinked true");
        has("piece newmod:throwing false");
        has("piece newmod:unlinked NoSuchMethodError");
    }

    /** The marker keeps the cargo, and the next entity of the chunk is there. */
    @Test
    void anEntityWhoseClassDoesNotLinkFailsAlone() {
        has("entity oldmod:unlinked 8@4,0@4");
        has("entity newmod:unlinked NoSuchMethodError");
    }

    @Test
    void whatAPlayerRodeStaysInTheWorld() {
        has("vehicle oldmod:unlinked null added=1");
        has("vehicle newmod:unlinked NoSuchMethodError");
    }

    @Test
    void theyAreInTheList() throws Exception {
        try (var in = UnreadHosted1201MixinTest.class.getResourceAsStream("/legacyconnector.mixinextras.mixins.json")) {
            String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            for (String mixin : EXTRAS) assertTrue(json.contains("\"" + mixin + "\""), mixin);
        }
    }
}
