package legacyconnector.v1_7_10.forestry.core.genetics.alleles;

import java.util.Locale;
import legacyconnector.v1_7_10.forestry.api.genetics.AlleleManager;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;

/** Forestry 4's helper for filling species templates; the alleles are the registry's, by the names Forestry gave them ({@code forestry.speedSlowest}). */
public class AlleleHelper implements IAlleleHelper {
    public static AlleleHelper instance = new AlleleHelper();

    private static IAllele named(String name, Object value) {
        IAllele allele = AlleleManager.alleleRegistry == null ? null : AlleleManager.alleleRegistry.getAllele(name);
        if (allele == null) throw new IllegalArgumentException("There is no IAllele for: " + value.getClass() + ' ' + value);
        return allele;
    }

    @Override
    public <T extends Enum<T> & IChromosomeType> void set(IAllele[] alleles, T chromosome, IAllele allele) {
        if (allele == null) throw new NullPointerException("Allele must not be null");
        if (!chromosome.getAlleleClass().isInstance(allele)) throw new IllegalArgumentException("Allele is the wrong type. Expected: " + chromosome + " Got: " + allele);
        alleles[chromosome.ordinal()] = allele;
    }

    @Override
    public <T extends Enum<T> & IChromosomeType> void set(IAllele[] alleles, T chromosome, IAlleleValue value) {
        String category = ((Enum<?>) value).getDeclaringClass().getSimpleName().toLowerCase(Locale.ENGLISH), name = value.toString();
        String uid = value instanceof EnumAllele.Fireproof flag ? "bool" + (flag.getValue() ? "True" : "False")
                : category + name.charAt(0) + name.substring(1).toLowerCase(Locale.ENGLISH);
        set(alleles, chromosome, named("forestry." + uid, value));
    }

    @Override
    public <T extends Enum<T> & IChromosomeType> void set(IAllele[] alleles, T chromosome, boolean value) {
        set(alleles, chromosome, named(value ? "forestry.boolTrue" : "forestry.boolFalse", value));
    }

    @Override
    public <T extends Enum<T> & IChromosomeType> void set(IAllele[] alleles, T chromosome, int value) {
        set(alleles, chromosome, named("forestry.i" + value + "d", value));
    }
}
