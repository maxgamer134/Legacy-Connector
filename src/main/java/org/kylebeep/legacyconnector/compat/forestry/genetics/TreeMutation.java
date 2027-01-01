package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpecies;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenome;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeMutationCustom;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeRoot;
import legacyconnector.v1_7_10.forestry.api.core.EnumHumidity;
import legacyconnector.v1_7_10.forestry.api.core.EnumTemperature;
import legacyconnector.v1_7_10.forestry.api.core.IClimateProvider;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutationCondition;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutationCustom;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeDictionary;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.compat.forestry.PlaceClimate;
import org.kylebeep.legacyconnector.compat.forestry.base.IMutationCustomBase;

/** A tree mutation of the legacy API: Forestry 4's TreeMutation, two species, what comes of them, a chance in percent and conditions. */
@SuppressWarnings({"rawtypes", "unchecked"})
public class TreeMutation extends IMutationCustomBase implements ITreeMutationCustom, OwnCondition.Conditions {
    private final IAlleleSpecies first, second;
    private final IAllele[] template;
    private final float chance;
    private final List<IMutationCondition> conditions = new ArrayList<>();
    private final List<String> special = new ArrayList<>();
    private boolean secret;

    public TreeMutation(IAlleleSpecies first, IAlleleSpecies second, IAllele[] template, float chance) {
        this.first = first;
        this.second = second;
        this.template = template;
        this.chance = chance;
    }

    @Override public ITreeRoot getRoot() { return TreeRoot.INSTANCE; }
    @Override public IAlleleSpecies getAllele0() { return first; }
    @Override public IAlleleSpecies getAllele1() { return second; }
    @Override public IAllele[] getTemplate() { return template; }
    @Override public float getBaseChance() { return chance; }
    @Override public Collection getSpecialConditions() { return special; }
    @Override public boolean isSecret() { return secret; }
    @Override public List<IMutationCondition> conditions() { return conditions; }

    @Override
    public boolean isPartner(IAllele allele) {
        return allele != null && (first.getUID().equals(allele.getUID()) || second.getUID().equals(allele.getUID()));
    }

    @Override public IAllele getPartner(IAllele allele) { return first.getUID().equals(allele.getUID()) ? second : first; }

    /** In percent, with the treekeeping mode of the world in it. */
    @Override
    public float getChance(World world, int x, int y, int z, IAlleleTreeSpecies a0, IAlleleTreeSpecies a1, ITreeGenome g0, ITreeGenome g1) {
        float out = chance;
        IClimateProvider climate = conditions.isEmpty() ? null : PlaceClimate.of(world, x, y, z);
        for (IMutationCondition c : conditions) {
            out *= c.getChance(world, x, y, z, a0, a1, g0, g1, climate);
            if (out <= 0) return 0;
        }
        return out * TreeRoot.INSTANCE.getTreekeepingMode(world).getMutationModifier(g0, g1, 1);
    }

    @Override public IMutationCustom setIsSecret() { secret = true; return this; }
    @Override public IMutationCustom restrictTemperature(EnumTemperature t) { return addMutationCondition(new Mutations.Temperature(t, t)); }
    @Override public IMutationCustom restrictTemperature(EnumTemperature a, EnumTemperature b) { return addMutationCondition(new Mutations.Temperature(a, b)); }
    @Override public IMutationCustom restrictHumidity(EnumHumidity h) { return addMutationCondition(new Mutations.Humidity(h, h)); }
    @Override public IMutationCustom restrictHumidity(EnumHumidity a, EnumHumidity b) { return addMutationCondition(new Mutations.Humidity(a, b)); }
    @Override public IMutationCustom restrictBiomeType(BiomeDictionary.Type[] types) { return addMutationCondition(new Mutations.Biome(types)); }
    @Override public IMutationCustom restrictDateRange(int sm, int sd, int em, int ed) { return addMutationCondition(new Mutations.Dates(sm, sd, em, ed)); }
    @Override public IMutationCustom requireDay() { return addMutationCondition(new Mutations.Daytime(true)); }
    @Override public IMutationCustom requireNight() { return addMutationCondition(new Mutations.Daytime(false)); }
    @Override public IMutationCustom requireResource(Block block, int meta) { return addMutationCondition(new Mutations.Resource(block, meta)); }
    @Override public IMutationCustom requireResource(String ore) { return addMutationCondition(new Mutations.OreResource(ore)); }

    @Override
    public IMutationCustom addMutationCondition(IMutationCondition condition) {
        if (condition != null) {
            conditions.add(condition);
            special.add(condition.getDescription());
        }
        return this;
    }

    @Override public String toString() { return first + " + " + second + " -> " + (template.length > 0 ? template[0] : "?"); }

    /** Forestry CE's own mutation, for the mods that ask what is bred from what. */
    static final class Modern extends TreeMutation {
        private final forestry.api.core.genetics.IMutation<forestry.api.arboriculture.ITreeSpecies> modern;

        Modern(forestry.api.core.genetics.IMutation<forestry.api.arboriculture.ITreeSpecies> modern) {
            super(ModernTrees.speciesFor(modern.getFirstParent().id()), ModernTrees.speciesFor(modern.getSecondParent().id()),
                    TreeRoot.template(ModernTrees.speciesFor(modern.getResult().id())), modern.getChance() * 100);
            this.modern = modern;
        }

        @Override public boolean isSecret() { return modern.isSecret(); }

        @Override
        public Collection getSpecialConditions() {
            List<String> out = new ArrayList<>();
            for (Component c : modern.getSpecialConditions()) out.add(c.getString());
            return out;
        }

        @Override
        public float getChance(World world, int x, int y, int z, IAlleleTreeSpecies a0, IAlleleTreeSpecies a1, ITreeGenome g0, ITreeGenome g1) {
            float out = modern.getChance();
            var level = world.mcc$levelObject();
            if (level == null) return 0;
            BlockPos pos = new BlockPos(x, y, z);
            var climate = forestry.api.IForestryApi.INSTANCE.getClimateManager().getDefaultClimate(level, pos);
            for (var c : modern.getConditions()) {
                out = c.modifyChance(level, pos, modern, ModernTrees.toModernGenome(g0), ModernTrees.toModernGenome(g1), climate, out);
                if (out <= 0) return 0;
            }
            return out * 100 * TreeRoot.INSTANCE.getTreekeepingMode(world).getMutationModifier(g0, g1, 1);
        }
    }

    static ItemStack note(GameProfile researcher, IMutation mutation) {
        var m = ModernTrees.mutation(mutation);
        return m == null ? null : ItemStack.mcc$wrap(m.getMutationNote(researcher));
    }
}
