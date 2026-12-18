package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;
import org.kylepitcock.legacyconnector.loader.shim.ClassInfo;
import org.kylepitcock.legacyconnector.loader.shim.ShimIndex;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * The Forge names that are both a shim class and a curated rename go to ONE target each, and only VanillaGuiOverlay's leftovers are pointed back at the
 * shim afterwards. A name whose uses split between the shim and the native class (Zeta: a method typed as the enum, a lambda call site typed as
 * VanillaGuiLayers) is a VerifyError at class load.
 */
class Forge1201DualNamesTest implements Opcodes {
    private static final String SHIM = "legacyconnector/v1_20_1/";

    /** The five dual names and the one target each must have. */
    private static final Map<String, String> EXPECTED = new TreeMap<>(Map.of(
            "net/minecraftforge/registries/RegistryBuilder", SHIM + "net/minecraftforge/registries/RegistryBuilder",
            "net/minecraftforge/client/event/RenderGuiOverlayEvent", "net/neoforged/neoforge/client/event/RenderGuiLayerEvent",
            "net/minecraftforge/client/gui/overlay/VanillaGuiOverlay", "net/neoforged/neoforge/client/gui/VanillaGuiLayers",
            "net/minecraftforge/event/entity/living/MobSpawnEvent$AllowDespawn", SHIM + "net/minecraftforge/event/entity/living/MobSpawnEvent$AllowDespawn",
            "cpw/mods/modlauncher/api/INameMappingService", SHIM + "cpw/mods/modlauncher/api/INameMappingService",
            "cpw/mods/modlauncher/api/INameMappingService$Domain", SHIM + "cpw/mods/modlauncher/api/INameMappingService$Domain"));

    private static Map<String, String> curatedRenames() throws Exception {
        Map<String, String> rows = new HashMap<>();
        try (InputStream in = Forge1201DualNamesTest.class.getResourceAsStream("/legacyconnector/forward/1.20.1/forge-curated-renames.tsv");
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = r.readLine()) != null; ) {
                if (line.isBlank() || line.startsWith("#")) continue;
                String[] p = line.split("\t");
                if (p.length >= 2) rows.put(p[0], p[1]);
            }
        }
        return rows;
    }

    @Test
    void everyDualNameHasOneTarget() throws Exception {
        Map<String, String> curated = curatedRenames();
        Map<String, ClassInfo> classes = new HashMap<>();
        for (String name : EXPECTED.keySet()) {
            assertEquals(true, curated.containsKey(name), "still a curated rename: " + name);
            classes.put(SHIM + name, new ClassInfo(SHIM + name, "java/lang/Object", List.of(), 0));
        }
        Forge1201Transformer transformer = new Forge1201Transformer(new ShimIndex(classes));
        for (Map.Entry<String, String> e : EXPECTED.entrySet()) assertEquals(e.getValue(), transformer.mapClass(e.getKey()), e.getKey());
    }

    /** The leftovers pass moves only VanillaGuiLayers back to the shim enum: the other dual names' targets are left as the mapping chose them. */
    @Test
    void onlyTheOverlayEnumIsPointedBack() {
        for (String target : EXPECTED.values()) {
            if (target.endsWith("VanillaGuiLayers")) continue;
            ClassNode node = new ClassNode();
            node.name = "example/Uses";
            node.superName = "java/lang/Object";
            node.fields.add(new FieldNode(ACC_PRIVATE, "value", "L" + target + ";", null, null));
            MethodNode m = new MethodNode(ACC_PUBLIC, "get", "(L" + target + ";)[L" + target + ";", null, null);
            m.instructions.add(new InsnNode(ACONST_NULL));
            m.instructions.add(new InsnNode(ARETURN));
            node.methods.add(m);
            assertEquals(0, VanillaOverlayLeftovers1201.apply(node), target);
            assertEquals("L" + target + ";", node.fields.get(0).desc);
        }
    }
}
