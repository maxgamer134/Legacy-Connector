package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.*;

import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.enchantment.Enchantment;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

/**
 * A real mod's enchantments (So Many Enchantments 1.0.10) against the table the reporter of #717 recorded on Forge 1.12.2: 130 enchantments on 15 items,
 * their minimum levels, the damage they add to a hit and which of them the enchanting table can offer. Runs only where the translated jars and the evidence are present (both gitignored; {@code checkLegacyMod} translates).
 */
class ModEnchantmentTableTest {
    private static final Path JARS = Path.of("test-mods-717/keep"), TABLES = Path.of("test-mods-issues/717/ev645/items");

    @Test
    void theModsEnchantmentsAnswerAsOnForge() throws Exception {
        Path mod = JARS.resolve("sme.jar.translated.jar"), grid = TABLES.resolve("646-hooks.csv"), levels = TABLES.resolve("646-min-levels.csv");
        Assumptions.assumeTrue(Files.exists(mod) && Files.exists(grid) && Files.exists(levels), "the mod's jar is not here");
        EnchantmentRules1122Test.bootstrap();
        Path config = Path.of("config"), written = config.resolve("fermiumbooter.cfg"); // the library reads (and creates) its config in the working folder
        boolean hadConfig = Files.exists(config), hadFile = Files.exists(written);
        try {
            compare(grid, levels);
        } finally {
            if (!hadFile) Files.deleteIfExists(written);
            if (!hadConfig) Files.deleteIfExists(config);
        }
    }

    private void compare(Path grid, Path levels) throws Exception {
        List<URL> urls = new ArrayList<>();
        for (Path dir : List.of(JARS, JARS.resolve("synth"))) {
            try (var files = Files.list(dir)) {
                for (Path p : files.filter(f -> f.toString().endsWith(".jar")).toList()) urls.add(p.toUri().toURL());
            }
        }
        try (var loader = new URLClassLoader(urls.toArray(URL[]::new), getClass().getClassLoader())) {
            Class.forName("com.shultrea.rin.config.ConfigProvider", true, loader).getMethod("initCanApply").invoke(null);
            var byName = new java.util.HashMap<String, Enchantment>();
            for (var f : Class.forName("com.shultrea.rin.registry.EnchantmentRegistry", true, loader).getFields()) {
                if (f.get(null) instanceof Enchantment e) byName.put(e.getRegistryName().toString(), e);
            }
            List<String> wrong = new ArrayList<>();
            int pairs = 0;
            for (String line : Files.readAllLines(grid)) {
                String[] c = line.split(",");
                if (c[0].equals("id")) continue;
                Enchantment e = byName.get(c[0]);
                assertNotNull(e, c[0]);
                var item = net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(net.minecraft.resources.Identifier.withDefaultNamespace(c[1]));
                ItemStack stack = Stacks1122.fromModern(new net.minecraft.world.item.ItemStack(item));
                String got = (e.canApply(stack) ? "1" : "0") + (e.canApplyAtEnchantingTable(stack) ? "1" : "0") + (stack.getItem().canApplyAtEnchantingTable(stack, e) ? "1" : "0");
                if (!got.equals(c[2] + c[3] + c[4])) wrong.add(c[0] + " on " + c[1] + ": " + got + ", Forge " + c[2] + c[3] + c[4]);
                pairs++;
            }
            for (String line : Files.readAllLines(levels)) {
                String[] c = line.split(",");
                if (!c[0].equals("id") && byName.get(c[0]).getMinLevel() != Integer.parseInt(c[1])) wrong.add(c[0] + " minimum level");
            }
            assertEquals(1950, pairs);
            for (Enchantment e : byName.values()) Registries1122.ENCHANTMENTS.register(e);
            damage(wrong);
            tablePool(wrong);
            assertEquals(List.of(), wrong, wrong.size() + " of " + pairs + " pairs and the other tables differ");
        }
    }

    /** What a hit with a diamond sword (7 without enchantments) lost the iron golem on Forge. */
    private static void damage(List<String> wrong) throws Exception {
        for (String line : Files.readAllLines(TABLES.resolveSibling("damage/646-callback-vs-hits.csv"))) {
            String[] c = line.split(",");
            if (c[0].equals("enchantment")) continue;
            float hit = 7.0F + Enchantments1122.meleeBonus(EnchantmentRules1122Test.enchanted(c[0], Integer.parseInt(c[1])), null);
            if (Math.abs(hit - Float.parseFloat(c[4])) > 0.01F) wrong.add(c[0] + " " + c[1] + ": hit " + hit + ", Forge " + c[4]);
        }
    }

    /** The mod's enchantments the table can offer at powers 1 to 45, from the generated data pack with 1.21.1's rules. */
    private static void tablePool(List<String> wrong) throws Exception {
        var pack = new java.util.HashMap<String, java.util.function.Supplier<byte[]>>();
        Enchantments1122.contribute(pack);
        var offered = values(json(pack, "minecraft/tags/enchantment/in_enchanting_table"));
        for (String line : Files.readAllLines(TABLES.resolve("table-pool.csv"))) {
            String[] c = line.split(",", -1);
            if (c[0].equals("item")) continue;
            var pool = new java.util.TreeSet<String>();
            for (String id : offered) {
                String path = id.substring(id.indexOf(':') + 1);
                if (!id.startsWith("somanyenchantments:")) continue;
                var e = json(pack, "somanyenchantments/enchantment/" + path);
                String tag = (e.has("primary_items") ? e.get("primary_items") : e.get("supported_items")).getAsString().substring("#somanyenchantments:".length());
                if (!c[0].equals("book") && !values(json(pack, "somanyenchantments/tags/item/" + tag)).contains("minecraft:" + c[0])) continue;
                var effects = e.has("effects") ? e.getAsJsonObject("effects") : new com.google.gson.JsonObject();
                if (c[0].equals("book") && effects.has("legacyconnector:not_on_books")) continue;
                int min = effects.has("legacyconnector:min_level") ? effects.get("legacyconnector:min_level").getAsInt() : 1;
                for (int level = min; level <= e.get("max_level").getAsInt(); level++) {
                    int from = cost(e, "min_cost", level), to = cost(e, "max_cost", level);
                    if (from <= 45 && to >= 1 && from <= to) pool.add(id);
                }
            }
            if (pool.size() != Integer.parseInt(c[1])) wrong.add("table pool of " + c[0] + ": " + pool.size() + ", Forge " + c[1]);
            for (String id : c[3].split(" ")) if (!id.isEmpty() && !pool.contains(id)) wrong.add("table pool of " + c[0] + " lacks " + id);
            for (String id : c[4].split(" ")) if (pool.contains(id)) wrong.add("table pool of " + c[0] + " has " + id);
        }
    }

    private static int cost(com.google.gson.JsonObject enchantment, String key, int level) {
        var cost = enchantment.getAsJsonObject(key);
        return cost.get("base").getAsInt() + cost.get("per_level_above_first").getAsInt() * (level - 1);
    }

    private static com.google.gson.JsonObject json(java.util.Map<String, java.util.function.Supplier<byte[]>> pack, String path) {
        return com.google.gson.JsonParser.parseString(new String(pack.get("data/" + path + ".json").get(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
    }

    private static java.util.Set<String> values(com.google.gson.JsonObject tag) {
        var out = new java.util.TreeSet<String>();
        tag.getAsJsonArray("values").forEach(v -> out.add(v.getAsString()));
        return out;
    }
}
