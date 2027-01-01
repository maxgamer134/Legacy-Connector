package legacyconnector.v1_7_10.forestry.core.genetics.alleles;

import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;

public interface IAlleleHelper {
    <T extends Enum<T> & IChromosomeType> void set(IAllele[] alleles, T chromosome, IAllele allele);
    <T extends Enum<T> & IChromosomeType> void set(IAllele[] alleles, T chromosome, IAlleleValue value);
    <T extends Enum<T> & IChromosomeType> void set(IAllele[] alleles, T chromosome, boolean value);
    <T extends Enum<T> & IChromosomeType> void set(IAllele[] alleles, T chromosome, int value);
}
