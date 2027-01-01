package org.kylebeep.legacyconnector.compat.forestry.genetics;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumLeafType;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import net.minecraft.resources.ResourceLocation;

/**
 * Forestry 4's own tree species as its classes define them: names, colours, the alleles each has, and which were bred from which. Forestry CE's data says most of
 * it about its trees, but not the plant type, growth and territory, and nothing before a world has loaded.
 */
final class TreeTable {
    /** A mutation: the other two species by Forestry 4's names, and the chance in percent. */
    record Cross(String first, String second, int chance) { }

    record Row(String name, ResourceLocation modern, String scientificGenus, String genus, List<String[]> taxa, String key, String binomial, boolean dominant,
            EnumLeafType leaves, int colour, int pollinatedColour, String wood, List<String> families, Map<EnumTreeChromosome, String> alleles, List<Cross> crosses) {
        String uid() {
            return "forestry.tree" + name;
        }
    }

    /** What every branch of Forestry 4's trees starts with. */
    static final Map<EnumTreeChromosome, String> DEFAULTS = new EnumMap<>(EnumTreeChromosome.class);

    static {
        DEFAULTS.put(EnumTreeChromosome.FRUITS, "forestry.fruitNone");
        DEFAULTS.put(EnumTreeChromosome.GROWTH, "forestry.growthLightlevel");
        DEFAULTS.put(EnumTreeChromosome.HEIGHT, "forestry.heightSmall");
        DEFAULTS.put(EnumTreeChromosome.FERTILITY, "forestry.saplingsLower");
        DEFAULTS.put(EnumTreeChromosome.YIELD, "forestry.yieldLowest");
        DEFAULTS.put(EnumTreeChromosome.PLANT, "forestry.plantTypeNone");
        DEFAULTS.put(EnumTreeChromosome.SAPPINESS, "forestry.sappinessLowest");
        DEFAULTS.put(EnumTreeChromosome.TERRITORY, "forestry.territoryAverage");
        DEFAULTS.put(EnumTreeChromosome.EFFECT, "forestry.leavesNone");
        DEFAULTS.put(EnumTreeChromosome.MATURATION, "forestry.maturationAverage");
        DEFAULTS.put(EnumTreeChromosome.GIRTH, "forestry.i1d");
        DEFAULTS.put(EnumTreeChromosome.FIREPROOF, "forestry.fireproofFalse");
    }

    static final Map<String, Row> BY_NAME = new LinkedHashMap<>();
    static final Map<ResourceLocation, Row> BY_MODERN = new LinkedHashMap<>();

    static {
        try (var in = TreeTable.class.getResourceAsStream("/legacyconnector/forestry/trees-1710.tsv");
                var lines = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
            for (String line; (line = lines.readLine()) != null;) {
                if (line.startsWith("#") || line.isBlank()) continue;
                Row row = row(line.split("\t", -1));
                BY_NAME.put(row.name, row);
                BY_MODERN.put(row.modern, row);
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private TreeTable() {}

    private static Row row(String[] c) {
        List<String[]> taxa = new ArrayList<>();
        for (String t : words(c[4])) taxa.add(t.split(":"));
        Map<EnumTreeChromosome, String> alleles = new EnumMap<>(DEFAULTS);
        for (String a : words(c[13])) alleles.put(EnumTreeChromosome.valueOf(a.substring(0, a.indexOf('='))), a.substring(a.indexOf('=') + 1));
        alleles.put(EnumTreeChromosome.SPECIES, "forestry.tree" + c[0]);
        List<Cross> crosses = new ArrayList<>();
        for (String m : words(c[14])) {
            String[] p = m.split("[+=]");
            crosses.add(new Cross(p[0], p[1], Integer.parseInt(p[2])));
        }
        return new Row(c[0], ResourceLocation.fromNamespaceAndPath("forestry", c[1]), c[2], c[3], taxa, c[5], c[6], c[7].equals("1"), EnumLeafType.valueOf(c[8]),
                Integer.parseInt(c[9]), Integer.parseInt(c[10]), c[11], words(c[12]), alleles, crosses);
    }

    private static List<String> words(String s) {
        return s.isEmpty() ? List.of() : List.of(s.split(" "));
    }

    /** The allele a species has in Forestry 4 when nothing says otherwise; for a species Forestry 4 did not have, what all of its trees started with. */
    static String allele(ResourceLocation species, EnumTreeChromosome c) {
        Row row = BY_MODERN.get(species);
        return row == null ? DEFAULTS.get(c) : row.alleles.get(c);
    }
}
