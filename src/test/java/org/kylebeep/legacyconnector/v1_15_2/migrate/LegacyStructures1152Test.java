package org.kylebeep.legacyconnector.v1_15_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.serialization.Lifecycle;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat;

/**
 * A mod that registers a block while the game creates its own (a mixin in {@code Blocks}) goes through the layer's registration before any block exists:
 * nothing on that path may start a class that needs one.
 */
class LegacyStructures1152Test {
    /** The game classes whose static state needs the blocks or the items (or is them). */
    private static final Pattern NEEDS_BLOCKS = Pattern.compile("net/minecraft/world/level/block/Blocks?|net/minecraft/world/item/Items?"
            + "|net/minecraft/world/level/levelgen/feature/Feature|net/minecraft/core/registries/BuiltInRegistries"
            + "|org/kylebeep/legacyconnector/v1_15_2/migrate/LegacyStructureEntry1152");
    private static final Pattern STARTED = Pattern.compile("Initializing '([^']+)'");

    /** In a JVM of its own, without the game's bootstrap. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void main(String[] args) {
        for (ResourceKey key : List.<ResourceKey>of(Registries.BLOCK, Registries.ITEM, Registries.FEATURE)) {
            MappedRegistry<Object> registry = new MappedRegistry<>(key, Lifecycle.stable());
            Object value = new Object();
            Identifier id = Identifier.fromNamespaceAndPath("test", "early");
            if (MiscCompat.registerLate(registry, id, value) != value || registry.getValue(id) != value) System.exit(3);
        }
        if (LegacyStructures1152.unwrap("held") != "held") System.exit(4);
        System.out.println("registered");
    }

    @Test
    void aRegistrationBeforeTheGamesBlocksStartsNoClassThatNeedsThem(@TempDir Path dir) throws Exception {
        Path args = dir.resolve("args");
        Files.writeString(args, "-cp \"" + System.getProperty("java.class.path").replace('\\', '/') + "\"\n" + LegacyStructures1152Test.class.getName() + "\n");
        Path out = dir.resolve("out");
        Process p = new ProcessBuilder(System.getProperty("java.home") + File.separator + "bin" + File.separator + "java", "-Xmx256m", "-Xlog:class+init=info", "@" + args)
                .redirectErrorStream(true).redirectOutput(out.toFile()).start();
        int code = p.waitFor();
        List<String> lines = Files.readAllLines(out);
        Set<String> started = new java.util.TreeSet<>();
        for (String l : lines) {
            var m = STARTED.matcher(l);
            if (m.find()) started.add(m.group(1).replace('.', '/'));
        }
        assertEquals(0, code, () -> String.join("\n", lines.stream().filter(l -> !l.contains("[class,init]")).toList()));
        assertTrue(started.contains("org/kylebeep/legacyconnector/v1_20_1/migrate/MiscCompat") && started.contains("legacyconnector/v1_20_1/ForgeApi1201"),
                "the log names the classes: " + started.size());
        assertEquals(List.of(), started.stream().filter(NEEDS_BLOCKS.asMatchPredicate()).toList());
    }
}
