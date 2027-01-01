package org.kylebeep.legacyconnector.compat.forestry.genetics;

import java.util.EnumSet;
import java.util.Locale;
import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeChromosome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome;
import legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager;
import legacyconnector.v1_7_10.forestry.api.genetics.EnumTolerance;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerProvider;
import legacyconnector.v1_7_10.forestry.api.lepidopterology.EnumButterflyChromosome;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleAreaBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleBooleanBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleFloatBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleFlowersBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleIntegerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IAllelePlantTypeBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleToleranceBase;

/**
 * The value alleles of the Forestry 4.x genetics API (float, integer, boolean, area, tolerance, flowers, plant types) and the built-in set
 * Forestry 1.7.10 registered, with its UIDs ({@code forestry.speedSlowest}, {@code forestry.toleranceBoth1}, {@code forestry.boolTrue}, ...)
 * and values. A value allele maps onto modern Forestry by value ({@code Allele.of(value, dominant)}, see {@link ModernGenomes}).
 */
public final class LegacyAlleles {
    private LegacyAlleles() {}

    /** {@code modId.category + Capitalized(valueName)}, the UID rule of Forestry 4.x's AlleleCategorized. */
    public static String uid(String modId, String category, String valueName) {
        return modId + '.' + category + capitalize(valueName);
    }

    static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** Forestry 4.x's name lookup: {@code modId.allele.category.valueName} when translated, else {@code modId.allele.valueName}. */
    static String unlocalized(String modId, String category, String valueName) {
        String custom = modId + ".allele." + category + '.' + valueName;
        return StatCollector.canTranslate(custom) ? custom : modId + ".allele." + valueName;
    }

    /** Common part: UID, dominance and name. */
    interface Named {
        String uid();
    }

    static String name(String unlocalized, String fallback) {
        String s = StatCollector.translateToLocal(unlocalized);
        return s == null || s.equals(unlocalized) ? fallback : s;
    }

    public static final class FloatAllele extends IAlleleFloatBase {
        final String uid, unloc, valueName;
        final boolean dominant;
        final float value;

        public FloatAllele(String modId, String category, String valueName, float value, boolean dominant) {
            this.uid = uid(modId, category, valueName);
            this.unloc = unlocalized(modId, category, valueName);
            this.valueName = valueName;
            this.value = value;
            this.dominant = dominant;
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { return dominant; }
        @Override public String getUnlocalizedName() { return unloc; }
        @Override public String getName() { return name(unloc, capitalize(valueName)); }
        @Override public float getValue() { return value; }
        @Override public String toString() { return uid; }
    }

    public static final class IntAllele extends IAlleleIntegerBase {
        final String uid, unloc, valueName;
        final boolean dominant;
        final int value;

        public IntAllele(String modId, String category, String valueName, int value, boolean dominant) {
            this.uid = uid(modId, category, valueName);
            this.unloc = unlocalized(modId, category, valueName);
            this.valueName = valueName;
            this.value = value;
            this.dominant = dominant;
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { return dominant; }
        @Override public String getUnlocalizedName() { return unloc; }
        @Override public String getName() { return name(unloc, capitalize(valueName)); }
        @Override public int getValue() { return value; }
        @Override public String toString() { return uid; }
    }

    public static final class BoolAllele extends IAlleleBooleanBase {
        final String uid, unloc;
        final boolean dominant, value;

        public BoolAllele(String modId, String category, boolean value, boolean dominant) {
            String valueName = Boolean.toString(value);
            this.uid = uid(modId, category, valueName);
            this.unloc = unlocalized(modId, category, valueName);
            this.value = value;
            this.dominant = dominant;
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { return dominant; }
        @Override public String getUnlocalizedName() { return unloc; }
        @Override public String getName() { return name(unloc, value ? "True" : "False"); }
        @Override public boolean getValue() { return value; }
        @Override public String toString() { return uid; }
    }

    public static final class AreaAllele extends IAlleleAreaBase {
        final String uid, unloc, valueName;
        final boolean dominant;
        final int[] value;

        public AreaAllele(String modId, String category, String valueName, int[] value, boolean dominant) {
            this.uid = uid(modId, category, valueName);
            this.unloc = unlocalized(modId, category, valueName);
            this.valueName = valueName;
            this.value = value.clone();
            this.dominant = dominant;
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { return dominant; }
        @Override public String getUnlocalizedName() { return unloc; }
        @Override public String getName() { return name(unloc, value[0] + "x" + value[1] + "x" + value[2]); }
        @Override public int[] getValue() { return value.clone(); }
        @Override public String toString() { return uid; }
    }

    public static final class ToleranceAllele extends IAlleleToleranceBase {
        final String uid, unloc, valueName;
        final boolean dominant;
        final EnumTolerance value;

        public ToleranceAllele(String modId, String category, String valueName, EnumTolerance value, boolean dominant) {
            this.uid = uid(modId, category, valueName);
            this.unloc = unlocalized(modId, category, valueName);
            this.valueName = valueName;
            this.value = value;
            this.dominant = dominant;
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { return dominant; }
        @Override public String getUnlocalizedName() { return unloc; }
        @Override public String getName() { return name(unloc, value.name()); }
        @Override public EnumTolerance getValue() { return value; }
        @Override public String toString() { return uid; }
    }

    public static final class FlowersAllele extends IAlleleFlowersBase {
        final String uid, unloc, valueName;
        final boolean dominant;
        final IFlowerProvider provider;

        public FlowersAllele(String modId, String category, String valueName, IFlowerProvider provider, boolean dominant) {
            this.uid = uid(modId, category, valueName);
            this.unloc = unlocalized(modId, category, valueName);
            this.valueName = valueName;
            this.provider = provider;
            this.dominant = dominant;
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { return dominant; }
        @Override public String getUnlocalizedName() { return unloc; }
        @Override public String getName() { return name(unloc, provider == null ? capitalize(valueName) : provider.getDescription()); }
        @Override public IFlowerProvider getProvider() { return provider; }
        @Override public String toString() { return uid; }
    }

    public static final class PlantTypeAllele extends IAllelePlantTypeBase {
        final String uid;
        final EnumSet types;

        @SuppressWarnings({"rawtypes", "unchecked"})
        public PlantTypeAllele(String uid, EnumSet types) {
            this.uid = uid;
            this.types = types;
        }

        @Override public String getUID() { return uid; }
        @Override public boolean isDominant() { return true; }
        @Override public String getUnlocalizedName() { return uid; }
        @Override public String getName() { return uid; }
        @Override public java.util.EnumSet getPlantTypes() { return types; }
        @Override public String toString() { return uid; }
    }

    // ---- the built-in Forestry 4.x allele set (forestry.core.genetics.alleles.EnumAllele + AlleleHelper) ----

    /** Registers Forestry 1.7.10's built-in value alleles (and its deprecated replacements) in the legacy allele registry. */
    public static void registerBuiltins(AlleleRegistry reg) {
        IChromosomeType[] fertility = {EnumBeeChromosome.FERTILITY};
        reg(reg, new IntAllele("forestry", "fertility", "low", 1, true), fertility);
        reg(reg, new IntAllele("forestry", "fertility", "normal", 2, true), fertility);
        reg(reg, new IntAllele("forestry", "fertility", "high", 3, false), fertility);
        reg(reg, new IntAllele("forestry", "fertility", "maximum", 4, false), fertility);

        IChromosomeType[] flowering = {EnumBeeChromosome.FLOWERING};
        Object[][] flow = {{"slowest", 5, true}, {"slower", 10, false}, {"slow", 15, false}, {"average", 20, false}, {"fast", 25, false},
                {"faster", 30, false}, {"fastest", 35, false}, {"maximum", 99, true}};
        for (Object[] f : flow) reg(reg, new IntAllele("forestry", "flowering", (String) f[0], (Integer) f[1], (Boolean) f[2]), flowering);

        IChromosomeType[] territory = {EnumBeeChromosome.TERRITORY, EnumTreeChromosome.TERRITORY};
        reg(reg, new AreaAllele("forestry", "territory", "average", new int[] {9, 6, 9}, false), territory);
        reg(reg, new AreaAllele("forestry", "territory", "large", new int[] {11, 8, 11}, false), territory);
        reg(reg, new AreaAllele("forestry", "territory", "larger", new int[] {13, 12, 13}, false), territory);
        reg(reg, new AreaAllele("forestry", "territory", "largest", new int[] {15, 13, 15}, false), territory);
        reg.registerDeprecatedAlleleReplacement("forestry.territoryDefault", reg.getAllele("forestry.territoryAverage"));

        IChromosomeType[] speed = {EnumBeeChromosome.SPEED, EnumButterflyChromosome.SPEED};
        Object[][] sp = {{"slowest", 0.3f, true}, {"slower", 0.6f, true}, {"slow", 0.8f, true}, {"normal", 1.0f, false}, {"fast", 1.2f, true},
                {"faster", 1.4f, false}, {"fastest", 1.7f, false}};
        for (Object[] f : sp) reg(reg, new FloatAllele("forestry", "speed", (String) f[0], (Float) f[1], (Boolean) f[2]), speed);
        reg.registerDeprecatedAlleleReplacement("forestry.speedNorm", reg.getAllele("forestry.speedNormal"));

        IChromosomeType[] lifespan = {EnumBeeChromosome.LIFESPAN, EnumButterflyChromosome.LIFESPAN};
        Object[][] life = {{"shortest", 10, false}, {"shorter", 20, true}, {"short", 30, true}, {"shortened", 35, true}, {"normal", 40, false},
                {"elongated", 45, true}, {"long", 50, false}, {"longer", 60, false}, {"longest", 70, false}};
        for (Object[] f : life) reg(reg, new IntAllele("forestry", "lifespan", (String) f[0], (Integer) f[1], (Boolean) f[2]), lifespan);

        IChromosomeType[] tolerance = {EnumBeeChromosome.TEMPERATURE_TOLERANCE, EnumBeeChromosome.HUMIDITY_TOLERANCE,
                EnumButterflyChromosome.TEMPERATURE_TOLERANCE, EnumButterflyChromosome.HUMIDITY_TOLERANCE};
        for (EnumTolerance t : EnumTolerance.values()) {
            // EnumAllele.Tolerance: NONE and the *_1 values are dominant; the name drops the underscore (forestry.toleranceBoth1)
            boolean dominant = t == EnumTolerance.NONE || t.name().endsWith("_1");
            reg(reg, new ToleranceAllele("forestry", "tolerance", t.name().replace("_", "").toLowerCase(Locale.ENGLISH), t, dominant), tolerance);
        }

        IChromosomeType[] flowers = {EnumBeeChromosome.FLOWER_PROVIDER, EnumButterflyChromosome.FLOWER_PROVIDER};
        Object[][] fl = {{"vanilla", "flowersVanilla", true}, {"nether", "flowersNether", false}, {"cacti", "flowersCacti", false},
                {"mushrooms", "flowersMushrooms", false}, {"end", "flowersEnd", false}, {"jungle", "flowersJungle", false},
                {"snow", "flowersSnow", true}, {"wheat", "flowersWheat", true}, {"gourd", "flowersGourd", true}};
        for (Object[] f : fl) {
            String valueName = (String) f[0];
            reg(reg, new FlowersAllele("forestry", "flowers", valueName, new FlowerProviders.Builtin((String) f[1], "for.flowers." + valueName),
                    (Boolean) f[2]), flowers);
        }

        IChromosomeType[] height = {EnumTreeChromosome.HEIGHT};
        Object[][] h = {{"smallest", 0.25f}, {"smaller", 0.5f}, {"small", 0.75f}, {"average", 1.0f}, {"large", 1.25f}, {"larger", 1.5f},
                {"largest", 1.75f}, {"gigantic", 2.0f}};
        for (Object[] f : h) reg(reg, new FloatAllele("forestry", "height", (String) f[0], (Float) f[1], false), height);
        reg.registerDeprecatedAlleleReplacement("forestry.heightMax10", reg.getAllele("forestry.heightAverage"));

        floats(reg, "saplings", new Object[][] {{"lowest", 0.01f, true}, {"lower", 0.025f, true}, {"low", 0.035f, true}, {"average", 0.05f, true},
                {"high", 0.1f, true}, {"higher", 0.2f, true}, {"highest", 0.3f, true}}, EnumTreeChromosome.FERTILITY);
        reg.registerDeprecatedAlleleReplacement("forestry.saplingsDefault", reg.getAllele("forestry.saplingsAverage"));
        reg.registerDeprecatedAlleleReplacement("forestry.saplingsDouble", reg.getAllele("forestry.saplingsHigh"));
        reg.registerDeprecatedAlleleReplacement("forestry.saplingsTriple", reg.getAllele("forestry.saplingsHigher"));
        floats(reg, "yield", new Object[][] {{"lowest", 0.025f, true}, {"lower", 0.05f, true}, {"low", 0.1f, true}, {"average", 0.2f, true},
                {"high", 0.3f, false}, {"higher", 0.35f, false}, {"highest", 0.4f, false}}, EnumTreeChromosome.YIELD);
        reg.registerDeprecatedAlleleReplacement("forestry.yieldDefault", reg.getAllele("forestry.yieldAverage"));
        floats(reg, "sappiness", new Object[][] {{"lowest", 0.1f, true}, {"lower", 0.2f, true}, {"low", 0.3f, true}, {"average", 0.4f, true},
                {"high", 0.6f, true}, {"higher", 0.8f, false}, {"highest", 1.0f, false}}, EnumTreeChromosome.SAPPINESS);
        Object[][] mat = {{"slowest", 10, true}, {"slower", 7, false}, {"slow", 5, true}, {"average", 4, false}, {"fast", 3, false},
                {"faster", 2, false}, {"fastest", 1, false}};
        for (Object[] f : mat) {
            reg(reg, new IntAllele("forestry", "maturation", (String) f[0], (Integer) f[1], (Boolean) f[2]), new IChromosomeType[] {EnumTreeChromosome.MATURATION});
            reg.registerDeprecatedAlleleReplacement("forestry.maturity" + capitalize((String) f[0]), reg.getAllele("forestry.maturation" + capitalize((String) f[0])));
        }
        floats(reg, "size", new Object[][] {{"smallest", 0.3f, false}, {"smaller", 0.4f, false}, {"small", 0.5f, false}, {"average", 0.6f, false},
                {"large", 0.75f, false}, {"larger", 0.9f, false}, {"largest", 1.0f, false}}, EnumButterflyChromosome.SIZE);

        // integers 1..10 (girth, metabolism, butterfly fertility): forestry.i1d .. forestry.i10d
        for (int i = 1; i <= 10; i++) {
            reg(reg, new IntAllele("forestry", "i", i + "d", i, true),
                    new IChromosomeType[] {EnumTreeChromosome.GIRTH, EnumButterflyChromosome.METABOLISM, EnumButterflyChromosome.FERTILITY});
        }
        IChromosomeType[] bools = {EnumBeeChromosome.NOCTURNAL, EnumBeeChromosome.TOLERANT_FLYER, EnumBeeChromosome.CAVE_DWELLING,
                EnumButterflyChromosome.NOCTURNAL, EnumButterflyChromosome.TOLERANT_FLYER, EnumButterflyChromosome.FIRE_RESIST};
        reg(reg, new BoolAllele("forestry", "bool", true, false), bools);
        reg(reg, new BoolAllele("forestry", "bool", false, false), bools);
        // a tree's has names of its own, by which original worlds saved it
        for (boolean value : new boolean[] {true, false}) {
            reg(reg, new BoolAllele("forestry", "fireproof", value, false), new IChromosomeType[] {EnumTreeChromosome.FIREPROOF});
        }
    }

    private static void floats(AlleleRegistry reg, String category, Object[][] values, IChromosomeType type) {
        for (Object[] f : values) reg(reg, new FloatAllele("forestry", category, (String) f[0], (Float) f[1], (Boolean) f[2]), new IChromosomeType[] {type});
    }

    private static void reg(AlleleRegistry reg, IAllele allele, IChromosomeType[] types) {
        reg.registerAllele(allele, types);
    }

    /** The allele registry, typed (for callers in this package). */
    public static AlleleRegistry registry() {
        return (AlleleRegistry) AlleleManager.alleleRegistry;
    }
}
