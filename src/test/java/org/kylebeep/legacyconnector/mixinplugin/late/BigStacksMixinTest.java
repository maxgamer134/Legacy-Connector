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

/** An item that stacks to 8192 in the game's own inventories, with the layer's mixins in them ({@code bigstacks.Counts}). */
class BigStacksMixinTest {
    private static final String HOPPER = "\"HopperBigStackMixin\"", ALL = HOPPER + ",\"ContainerStackLimit1122Mixin\",\"ItemHandlerStackLimit1122Mixin\","
            + "\"ItemEntityBigStackMixin\",\"ContainersBigStackMixin\"";
    private static final List<String> RAISED = List.of("entity/player/InventoryPlayer", "inventory/InventoryBasic", "inventory/InventoryCraftResult",
            "inventory/InventoryCrafting", "inventory/InventoryMerchant", "tileentity/TileEntityDispenser", "tileentity/TileEntityFurnace",
            "tileentity/TileEntityHopper", "tileentity/TileEntityShulkerBox");

    private static Map<String, String> run(Path dir, String mixins, List<String> raised, boolean handler) throws Exception {
        Path root = Files.createDirectories(dir.resolve("root")), log = dir.resolve("log.txt"), argFile = dir.resolve("args"), hooks = dir.resolve("coremod-hooks-1.12.2.txt");
        Path service = root.resolve("META-INF/services/org.spongepowered.asm.service.IGlobalPropertyService");
        Files.createDirectories(service.getParent());
        Files.writeString(service, FixtureMixinService.Properties.class.getName());
        Files.writeString(root.resolve("layer.json"), "{\"package\":\"org.kylebeep.legacyconnector.mixin\",\"compatibilityLevel\":\"JAVA_21\",\"mixins\":["
                + mixins + "],\"injectors\":{\"defaultRequire\":1}}");
        StringBuilder listed = new StringBuilder();
        String call = "\torg/kylebeep/legacyconnector/mixinplugin/late/bigstacks/Hooks\tmost\t()I\n";
        for (String owner : raised) listed.append("net/minecraft/").append(owner).append(".func_70297_j_()I#const:64").append(call);
        if (handler) listed.append("net/minecraftforge/items/ItemStackHandler.getSlotLimit(I)I#const:64").append(call);
        Files.writeString(hooks, listed);
        String cp = (root + File.pathSeparator + System.getProperty("java.class.path")).replace('\\', '/');
        Files.writeString(argFile, "-Xmx768m\n-Dfixture.run=bigstacks.Counts\n\"-Dlegacyconnector.coremodHooks=" + hooks.toString().replace('\\', '/') + "\"\n-Dmixin.service="
                + FixtureMixinService.class.getName() + "\n-cp\n\"" + cp + "\"\n");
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
        return hits;
    }

    /** A script alone raised the item: the inventories stay as they are, and what a hopper cannot take stays on the ground. */
    @Test
    void withoutSuchACoremodNothingIsRaisedAndNothingLost(@TempDir Path dir) throws Exception {
        assertEquals(new TreeMap<>(Map.ofEntries(Map.entry("simple", "99"), Map.entry("player", "99"), Map.entry("hopper", "99"), Map.entry("barrel", "99"),
                Map.entry("shelf", "16"), Map.entry("set", "99"), Map.entry("handler", "99 left 4901"), Map.entry("taken up", "495 left 1505"),
                Map.entry("taken up more", "495 left 49505"), Map.entry("taken up usual", "64 left 0"), Map.entry("pearls", "16 of 16"))), run(dir, ALL, List.of(), false));
    }

    @Test
    void aCoremodThatRaisedTheOldInventoriesRaisesTodays(@TempDir Path dir) throws Exception {
        assertEquals(new TreeMap<>(Map.ofEntries(Map.entry("simple", "8192"), Map.entry("player", "8192"), Map.entry("hopper", "8192"), Map.entry("barrel", "8192"),
                Map.entry("shelf", "16"), Map.entry("set", "5000"), Map.entry("handler", "8192 left 0"), Map.entry("taken up", "2000 left 0"),
                Map.entry("taken up more", "40960 left 9040"), Map.entry("taken up usual", "64 left 0"), Map.entry("pearls", "16 of 16"))), run(dir, ALL, RAISED, true));
    }

    /** One that changed the hopper only: each inventory follows its own class, and one 1.12.2 had not stays as it is. */
    @Test
    void eachInventoryFollowsItsOwnClass(@TempDir Path dir) throws Exception {
        Map<String, String> hits = run(dir, ALL, List.of("tileentity/TileEntityHopper"), false);
        assertEquals("8192", hits.get("hopper"));
        for (String other : List.of("simple", "player", "barrel")) assertEquals("99", hits.get(other), other);
        assertEquals("99 left 4901", hits.get("handler"));
    }

    /** The control: the game alone cuts the stack a hopper takes up and throws the rest away. */
    @Test
    void theGameAloneLosesTheRest(@TempDir Path dir) throws Exception {
        assertEquals("99 left 0", run(dir, "", List.of(), false).get("taken up"));
    }
}
