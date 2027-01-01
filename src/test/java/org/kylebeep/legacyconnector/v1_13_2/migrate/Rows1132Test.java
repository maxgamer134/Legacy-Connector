package org.kylebeep.legacyconnector.v1_13_2.migrate;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Type;

/**
 * The call rows of forward stage Y0 that name one of the helper classes below name a public static method of the descriptor the loader
 * calls: the row's own, or the call's with the receiver first (without it for a static call).
 */
class Rows1132Test {
    private static final java.util.Set<String> HELPERS = java.util.Set.of("Members1132", "ClientMembers1132", "Saved1132", "Entity1132", "Travel1132", "Villages1132",
            "Loot1132", "Food1132", "BlockQueries1132", "Blocks1132", "SpawnRules1132", "Conditions1132", "Features1132", "Draw1144", "RecipeCompat", "LegacySearchRegistry", "Items1132",
            "Calls1132", "Recipes1132", "Blocks1152", "Biomes1132", "BiomeDefaults1152", "WorldCarver1165", "Carvers1132", "World1132");

    @Test
    void everyMemberHelperExists() throws Exception {
        int checked = 0;
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.13.2/mc-calls.tsv"))) {
            if (l.isBlank() || l.startsWith("#")) continue;
            String[] f = l.split("\t", -1);
            if (!HELPERS.contains(f[3].substring(f[3].lastIndexOf('/') + 1))) continue;
            String desc = f[2].replace("@special", "").replace("@default", "");
            String[] wanted = f.length > 5 && !f[5].equals("-") ? new String[] {f[5]}
                    : new String[] {desc, "(L" + f[0] + ";" + desc.substring(1)};
            Class<?> helper = Class.forName(f[3].replace('/', '.'), false, getClass().getClassLoader());
            assertTrue(Arrays.stream(helper.getDeclaredMethods()).anyMatch(m -> matches(m, f[4], wanted)), "no helper for " + l);
            checked++;
        }
        assertTrue(checked > 20, "rows checked: " + checked);
    }

    private static boolean matches(Method m, String name, String[] wanted) {
        return m.getName().equals(name) && Modifier.isStatic(m.getModifiers()) && Modifier.isPublic(m.getModifiers())
                && Arrays.asList(wanted).contains(Type.getMethodDescriptor(m));
    }

    /** 1.13.2's constructor of a ray's end with the type first, as Minecraft wrote a miss. */
    @Test
    void aRaysEndKeepsTheTypeItIsMadeWith() throws Exception {
        String result = "Lnet/minecraft/world/phys/HitResult";
        assertTrue(Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.13.2/mc-calls.tsv")).stream().anyMatch(l -> l.startsWith(
                "net/minecraft/world/phys/HitResult\t<init>\t(" + result + "$Type;Lnet/minecraft/world/phys/Vec3;Lnet/minecraft/core/Direction;Lnet/minecraft/core/BlockPos;)V\t")));
        for (var type : net.minecraft.world.phys.HitResult.Type.values()) {
            var hit = World1132.typedResult(type, new net.minecraft.world.phys.Vec3(1, 2, 3), net.minecraft.core.Direction.UP, new net.minecraft.core.BlockPos(1, 1, 3));
            assertTrue(hit.getType() == type && World1132.hitSide(hit) == net.minecraft.core.Direction.UP, type.name());
        }
    }

    /** 1.13.2's makeCarver took any feature config; the row for a carver's config is 1.14.4's. */
    @Test
    void aBiomesCarverTakesAnyFeatureConfig() throws Exception {
        var row = Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.13.2/mc-calls.tsv")).stream()
                .filter(l -> l.contains("\tmakeCarver\t")).map(l -> l.split("\t", -1)).findFirst().orElseThrow();
        assertTrue(row[2].contains("/FeatureConfiguration;)"), row[2]);
        var helper = Class.forName(row[3].replace('/', '.'), false, getClass().getClassLoader());
        assertTrue(Arrays.stream(helper.getDeclaredMethods()).anyMatch(m -> matches(m, row[4], new String[] {row[5]})), "no helper");
    }
}
