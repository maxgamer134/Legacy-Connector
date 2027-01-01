package legacyconnector.v1_7_10.forestry.api.genetics;

import legacyconnector.v1_7_10.forestry.api.core.IClimateProvider;
import legacyconnector.v1_7_10.net.minecraft.world.World;

/**
 * A condition of a mutation. Up to Forestry 4.2 it is asked without a climate (it looks at the place itself), later with one: a mod's condition has the
 * method of the version it was built against, and each of the two leads to the other.
 */
public interface IMutationCondition {
    default float getChance(World world, int x, int y, int z, IAllele allele0, IAllele allele1, IGenome genome0, IGenome genome1) {
        return getChance(world, x, y, z, allele0, allele1, genome0, genome1, org.kylebeep.legacyconnector.compat.forestry.PlaceClimate.of(world, x, y, z));
    }

    default float getChance(World world, int x, int y, int z, IAllele allele0, IAllele allele1, IGenome genome0, IGenome genome1, IClimateProvider climate) {
        return getChance(world, x, y, z, allele0, allele1, genome0, genome1);
    }

    String getDescription();
}
