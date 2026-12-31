package legacyconnector.v1_7_10.forestry.core.genetics.alleles;

import java.util.Locale;
import legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager;
import legacyconnector.v1_7_10.forestry.api.genetics.EnumTolerance;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleFlowers;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerProvider;

/** Forestry 4's built-in allele values; {@link AlleleHelper} finds the allele of each. */
public class EnumAllele {
    public enum Fertility implements IAlleleValue<Integer> {
        LOW(1, true), NORMAL(2, true), HIGH(3, false), MAXIMUM(4, false);

        private final Integer value;
        private final boolean dominant;

        Fertility(Integer value, boolean dominant) {
            this.value = value;
            this.dominant = dominant;
        }

        @Override public Integer getValue() { return value; }
        @Override public boolean isDominant() { return dominant; }
    }

    public enum Flowering implements IAlleleValue<Integer> {
        SLOWEST(5, true), SLOWER(10, false), SLOW(15, false), AVERAGE(20, false), FAST(25, false), FASTER(30, false), FASTEST(35, false), MAXIMUM(99, true);

        private final Integer value;
        private final boolean dominant;

        Flowering(Integer value, boolean dominant) {
            this.value = value;
            this.dominant = dominant;
        }

        @Override public Integer getValue() { return value; }
        @Override public boolean isDominant() { return dominant; }
    }

    public enum Height implements IAlleleValue<Float> {
        SMALLEST(0.25F, false), SMALLER(0.5F, false), SMALL(0.75F, false), AVERAGE(1.0F, false), LARGE(1.25F, false), LARGER(1.5F, false), LARGEST(1.75F, false), GIGANTIC(2.0F, false);

        private final Float value;
        private final boolean dominant;

        Height(Float value, boolean dominant) {
            this.value = value;
            this.dominant = dominant;
        }

        @Override public Float getValue() { return value; }
        @Override public boolean isDominant() { return dominant; }
    }

    public enum Lifespan implements IAlleleValue<Integer> {
        SHORTEST(10, false), SHORTER(20, true), SHORT(30, true), SHORTENED(35, true), NORMAL(40, false), ELONGATED(45, true), LONG(50, false), LONGER(60, false), LONGEST(70, false);

        private final Integer value;
        private final boolean dominant;

        Lifespan(Integer value, boolean dominant) {
            this.value = value;
            this.dominant = dominant;
        }

        @Override public Integer getValue() { return value; }
        @Override public boolean isDominant() { return dominant; }
    }

    public enum Maturation implements IAlleleValue<Integer> {
        SLOWEST(10, true), SLOWER(7, false), SLOW(5, true), AVERAGE(4, false), FAST(3, false), FASTER(2, false), FASTEST(1, false);

        private final Integer value;
        private final boolean dominant;

        Maturation(Integer value, boolean dominant) {
            this.value = value;
            this.dominant = dominant;
        }

        @Override public Integer getValue() { return value; }
        @Override public boolean isDominant() { return dominant; }
    }

    public enum Saplings implements IAlleleValue<Float> {
        LOWEST(0.01F, true), LOWER(0.025F, true), LOW(0.035F, true), AVERAGE(0.05F, true), HIGH(0.1F, true), HIGHER(0.2F, true), HIGHEST(0.3F, true);

        private final Float value;
        private final boolean dominant;

        Saplings(Float value, boolean dominant) {
            this.value = value;
            this.dominant = dominant;
        }

        @Override public Float getValue() { return value; }
        @Override public boolean isDominant() { return dominant; }
    }

    public enum Sappiness implements IAlleleValue<Float> {
        LOWEST(0.1F, true), LOWER(0.2F, true), LOW(0.3F, true), AVERAGE(0.4F, true), HIGH(0.6F, true), HIGHER(0.8F, false), HIGHEST(1.0F, false);

        private final Float value;
        private final boolean dominant;

        Sappiness(Float value, boolean dominant) {
            this.value = value;
            this.dominant = dominant;
        }

        @Override public Float getValue() { return value; }
        @Override public boolean isDominant() { return dominant; }
    }

    public enum Size implements IAlleleValue<Float> {
        SMALLEST(0.3F, false), SMALLER(0.4F, false), SMALL(0.5F, false), AVERAGE(0.6F, false), LARGE(0.75F, false), LARGER(0.9F, false), LARGEST(1.0F, false);

        private final Float value;
        private final boolean dominant;

        Size(Float value, boolean dominant) {
            this.value = value;
            this.dominant = dominant;
        }

        @Override public Float getValue() { return value; }
        @Override public boolean isDominant() { return dominant; }
    }

    public enum Speed implements IAlleleValue<Float> {
        SLOWEST(0.3F, true), SLOWER(0.6F, true), SLOW(0.8F, true), NORMAL(1.0F, false), FAST(1.2F, true), FASTER(1.4F, false), FASTEST(1.7F, false);

        private final Float value;
        private final boolean dominant;

        Speed(Float value, boolean dominant) {
            this.value = value;
            this.dominant = dominant;
        }

        @Override public Float getValue() { return value; }
        @Override public boolean isDominant() { return dominant; }
    }

    public enum Yield implements IAlleleValue<Float> {
        LOWEST(0.025F, true), LOWER(0.05F, true), LOW(0.1F, true), AVERAGE(0.2F, true), HIGH(0.3F, false), HIGHER(0.35F, false), HIGHEST(0.4F, false);

        private final Float value;
        private final boolean dominant;

        Yield(Float value, boolean dominant) {
            this.value = value;
            this.dominant = dominant;
        }

        @Override public Float getValue() { return value; }
        @Override public boolean isDominant() { return dominant; }
    }

    public enum Fireproof implements IAlleleValue<Boolean> {
        TRUE, FALSE;

        @Override public Boolean getValue() { return this == TRUE; }
        @Override public boolean isDominant() { return false; }
    }

    /** The value is the flower provider of the registered allele. */
    public enum Flowers implements IAlleleValue<IFlowerProvider> {
        VANILLA(true), NETHER(false), CACTI(false), MUSHROOMS(false), END(false), JUNGLE(false), SNOW(true), WHEAT(true), GOURD(true);

        private final boolean dominant;

        Flowers(boolean dominant) { this.dominant = dominant; }

        @Override
        public IFlowerProvider getValue() {
            return AlleleManager.alleleRegistry.getAllele("forestry.flowers" + name().charAt(0) + name().substring(1).toLowerCase(Locale.ENGLISH)) instanceof IAlleleFlowers flowers ? flowers.getProvider() : null;
        }

        @Override public boolean isDominant() { return dominant; }
    }

    /** The value is the area: width, height, depth. */
    public enum Territory implements IAlleleValue<int[]> {
        AVERAGE(9, 6, 9), LARGE(11, 8, 11), LARGER(13, 12, 13), LARGEST(15, 13, 15);

        private final int[] area;

        Territory(int... area) { this.area = area; }

        @Override public int[] getValue() { return area.clone(); }
        @Override public boolean isDominant() { return false; }
    }

    public enum Tolerance implements IAlleleValue<EnumTolerance> {
        NONE, BOTH_1, BOTH_2, BOTH_3, BOTH_4, BOTH_5, UP_1, UP_2, UP_3, UP_4, UP_5, DOWN_1, DOWN_2, DOWN_3, DOWN_4, DOWN_5;

        @Override public String toString() { return name().replace("_", ""); }
        @Override public EnumTolerance getValue() { return EnumTolerance.values()[ordinal()]; }
        @Override public boolean isDominant() { return name().endsWith("_1"); }
    }
}
