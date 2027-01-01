package org.kylebeep.legacyconnector.mixinplugin.late;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * NeoForge's two fluid item handlers as the real Mixin makes them from what {@code LegacyMixinPlugin} hands out, asked in a JVM of its own
 * ({@link FluidItemTag1201Run}), and the same questions to NeoForge's own classes.
 */
class FluidItemTag1201MixinTest {
    private static final String TANKS = "net.neoforged.neoforge.fluids.capability.templates.";

    @TempDir
    static Path dir;
    private static List<String> with, without;

    @BeforeAll
    static void apply() throws Exception {
        Path root = FakePlayers1201MixinTest.root(dir);
        without = ask(root, "without");
        Files.writeString(root.resolve("guarded.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"plugin\":\"org.kylebeep.legacyconnector.mixinplugin.LegacyMixinPlugin\","
                + "\"required\":true,\"compatibilityLevel\":\"JAVA_21\",\"mixins\":[],\"injectors\":{\"defaultRequire\":1}}");
        for (String name : List.of("FluidHandlerItemStack", "FluidHandlerItemStackSimple")) {
            Path made = dir.resolve(name + ".class"), target = root.resolve((TANKS + name).replace('.', '/') + ".class");
            FakePlayers1201MixinTest.run(dir, "apply-" + name, root, "-Dmixin.service=" + FixtureMixinService.class.getName(), GameMixinRun.class.getName(),
                    made.toString(), "guarded.json", TANKS + name);
            Files.createDirectories(target.getParent());
            Files.move(made, target);
        }
        with = ask(root, "with");
    }

    private static List<String> ask(Path root, String name) throws Exception {
        return FakePlayers1201MixinTest.run(dir, name, root, "-Dfile.encoding=UTF-8", FluidItemTag1201Run.class.getName()).stream()
                .filter(l -> l.startsWith("FLUID ")).map(l -> l.substring(6)).toList();
    }

    private static String line(List<String> lines, String name) {
        return String.join("\n", lines.stream().filter(l -> l.startsWith(name + ": ")).map(l -> l.substring(name.length() + 2)).toList());
    }

    private static void is(String name, String answer) {
        assertEquals(answer, line(with, name), () -> String.join("\n", with));
    }

    /** The control: NeoForge's own handler does not go together with the tag. */
    private static void onlyWithTheRepair(String name, String answer) {
        is(name, answer);
        assertNotEquals("", line(without, name));
        assertNotEquals(answer, line(without, name));
    }

    /** The meat feeder's tooltip: {@code getTag().getCompound("Fluid").getInt("Amount")}. */
    @Test
    void theTagTellsWhatTheHandlerTookIn() {
        onlyWithTheRepair("filled", "handler water 750 tag minecraft:water 750 handler water 750");
    }

    /** The chemical thrower's and the jerrycan's use: the mod writes or removes the key itself. */
    @Test
    void theHandlerSeesWhatTheModWritesIntoTheTag() {
        onlyWithTheRepair("written", "lava 400, then 150 in the same tag, other handler 150");
        is("removed", "none 0 tag -");
    }

    @Test
    void anEmptiedItemHasNoSuchKeyAndKeepsTheRest() {
        onlyWithTheRepair("emptied", "none 0 key false own 3");
        is("never filled", "none 0 tag null");
    }

    @Test
    void aTagHeldFromBeforeStaysTheOneOfTheItem() {
        onlyWithTheRepair("held", "250 of 750");
    }

    @Test
    void aCopyIsAnItemOfItsOwn() {
        is("copied", "first 750 copy 500");
    }

    @Test
    void theItemIsTheSameAfterItWasSaved() {
        onlyWithTheRepair("saved", "handler water 750 tag minecraft:water 750 mark 5");
        onlyWithTheRepair("old form", "tag minecraft:water 750, read again water 750");
    }

    @Test
    void theOneThatIsFullOrEmptyDoesTheSame() {
        is("simple", "tag minecraft:water 1000 handler none after removal");
    }

    /** An item saved by an earlier build has the component; it is moved when the mod asks for the tag, before any handler is made. */
    @Test
    void whatAnEarlierBuildStoredMovesIntoTheTag() {
        is("earlier", "tag minecraft:lava 200 component false");
    }

    /** A modern mod's handler has a component type of its own. */
    @Test
    void aModernModsHandlerIsLeftAlone() {
        is("modern", "handler water 300 tag - component true");
        assertEquals(List.of(), Stream.concat(with.stream(), without.stream()).filter(l -> l.contains("Exception") || l.contains("Error")).toList());
    }
}
