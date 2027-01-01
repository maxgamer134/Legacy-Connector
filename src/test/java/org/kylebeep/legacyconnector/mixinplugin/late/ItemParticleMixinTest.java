package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Item crumbs of an empty stack are made and sent, with the class as the real Mixin makes it, and refused without the layer's mixin ({@link ItemParticleRun}). */
class ItemParticleMixinTest {
    private static final String TARGET = "net.minecraft.core.particles.ItemParticleOption";

    @TempDir
    static Path dir;
    private static List<String> with, without;

    @BeforeAll
    static void run() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        without = FakePlayers1201MixinTest.run(dir, "without", root, "-Dfile.encoding=UTF-8", ItemParticleRun.class.getName());
        Files.writeString(root.resolve("plain.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"required\":true,\"compatibilityLevel\":\"JAVA_21\","
                + "\"injectors\":{\"defaultRequire\":1},\"mixins\":[\"ItemParticleEmptyStack1201Mixin\"]}");
        FakePlayers1201MixinTest.run(dir, "apply", root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                dir.resolve(TARGET).toString(), "plain.json", TARGET, root.toString());
        Path made = root.resolve(TARGET.replace('.', '/') + ".class");
        Files.createDirectories(made.getParent());
        Files.move(dir.resolve(TARGET), made);
        with = FakePlayers1201MixinTest.run(dir, "with", root, "-Dfile.encoding=UTF-8", ItemParticleRun.class.getName());
    }

    private static String line(List<String> out, String name) {
        return out.stream().filter(l -> l.startsWith(name + " ")).findFirst().orElseThrow(() -> new AssertionError(name + " expected in " + String.join(" | ", out)));
    }

    @Test
    void crumbsOfNothing() {
        assertEquals("empty true left 0 bytes 0", line(with, "empty"));
        assertTrue(line(without, "empty").contains("IllegalArgumentException"), line(without, "empty"));
    }

    @Test
    void crumbsOfAnItemAreSentAsBefore() {
        assertTrue(line(without, "apple").startsWith("apple true left 0 bytes 3 "), line(without, "apple"));
        assertEquals(line(without, "apple"), line(with, "apple"));
    }

    @Test
    void itIsInTheListOfMixins() throws Exception {
        try (var in = ItemParticleMixinTest.class.getResourceAsStream("/legacyconnector.mixins.json")) {
            assertTrue(new String(in.readAllBytes(), StandardCharsets.UTF_8).contains("\"ItemParticleEmptyStack1201Mixin\""));
        }
    }
}
