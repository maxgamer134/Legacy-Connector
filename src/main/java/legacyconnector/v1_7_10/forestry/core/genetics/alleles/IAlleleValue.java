package legacyconnector.v1_7_10.forestry.core.genetics.alleles;

/** One of {@link EnumAllele}'s values. */
public interface IAlleleValue<V> {
    boolean isDominant();
    V getValue();
}
