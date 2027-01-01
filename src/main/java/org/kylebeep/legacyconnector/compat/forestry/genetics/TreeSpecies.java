package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import legacyconnector.v1_7_10.forestry.api.arboriculture.EnumGermlingType;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleTreeSpeciesCustom;
import legacyconnector.v1_7_10.forestry.api.arboriculture.IGermlingIconProvider;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ILeafIconProvider;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeGenerator;
import legacyconnector.v1_7_10.forestry.api.arboriculture.ITreeRoot;
import legacyconnector.v1_7_10.forestry.api.core.EnumHumidity;
import legacyconnector.v1_7_10.forestry.api.core.EnumTemperature;
import legacyconnector.v1_7_10.forestry.api.core.IIconProvider;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpeciesCustom;
import legacyconnector.v1_7_10.forestry.api.genetics.IClassification;
import legacyconnector.v1_7_10.forestry.api.genetics.IFruitFamily;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.net.minecraft.client.renderer.texture.IIconRegister;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.IIcon;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleTreeSpeciesBase;

/**
 * A tree species of the legacy API: one a legacy mod made with {@code TreeManager.treeFactory}, which becomes a species of Forestry CE's ({@link TreeData}), or
 * ({@link Alias}) one that Forestry CE has.
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class TreeSpecies extends IAlleleTreeSpeciesBase implements IAlleleTreeSpeciesCustom {
    private static final int WHITE = 0xffffff;

    final String uid, unlocalizedName, authority, unlocalizedDescription, binomial;
    final boolean dominant;
    final IClassification branch;
    final ILeafIconProvider leaves;
    final IGermlingIconProvider germlings;
    final ITreeGenerator generator;
    private final List<IFruitFamily> fruit = new ArrayList<>();
    private EnumPlantType plantType = EnumPlantType.Plains;
    private EnumTemperature temperature = EnumTemperature.NORMAL;
    private EnumHumidity humidity = EnumHumidity.NORMAL;
    private boolean hasEffect, secret, counted = true;

    public TreeSpecies(String uid, String unlocalizedName, String authority, String unlocalizedDescription, boolean dominant, IClassification branch, String binomial,
            ILeafIconProvider leaves, IGermlingIconProvider germlings, ITreeGenerator generator) {
        this.uid = uid;
        this.unlocalizedName = unlocalizedName;
        this.authority = authority;
        this.unlocalizedDescription = unlocalizedDescription;
        this.dominant = dominant;
        this.branch = branch;
        this.binomial = binomial;
        this.leaves = leaves;
        this.germlings = germlings;
        this.generator = generator;
    }

    // ---- IAllele, IAlleleSpecies ----

    @Override public String getUID() { return uid; }
    @Override public boolean isDominant() { return dominant; }
    @Override public String getUnlocalizedName() { return unlocalizedName; }

    @Override
    public String getName() {
        String n = uid.substring(uid.lastIndexOf('.') + 1);
        for (String prefix : new String[] {"tree", "species"}) if (n.startsWith(prefix) && n.length() > prefix.length()) n = n.substring(prefix.length());
        return unlocalizedName == null ? n : LegacyAlleles.name(unlocalizedName, LegacyAlleles.capitalize(n));
    }

    @Override public ITreeRoot getRoot() { return TreeRoot.INSTANCE; }
    @Override public String getDescription() { return unlocalizedDescription == null ? "" : LegacyAlleles.name(unlocalizedDescription, ""); }
    @Override public String getBinomial() { return binomial; }
    @Override public String getAuthority() { return authority; }
    @Override public IClassification getBranch() { return branch; }
    @Override public EnumTemperature getTemperature() { return temperature; }
    @Override public EnumHumidity getHumidity() { return humidity; }
    @Override public boolean hasEffect() { return hasEffect; }
    @Override public boolean isSecret() { return secret; }
    @Override public boolean isCounted() { return counted; }

    /** One more than the longest way of mutations to it. */
    @Override
    public int getComplexity() {
        return 1 + steps(this, new ArrayList<>());
    }

    private static int steps(legacyconnector.v1_7_10.forestry.api.genetics.IAllele species, List<Object> seen) {
        if (seen.contains(species) || TreeRoot.INSTANCE == null) return 0;
        seen.add(species);
        int most = 0;
        for (Object m : TreeRoot.INSTANCE.getPaths(species, legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome.SPECIES)) {
            var mutation = (legacyconnector.v1_7_10.forestry.api.genetics.IMutation) m;
            most = Math.max(most, 1 + Math.max(steps(mutation.getAllele0(), seen), steps(mutation.getAllele1(), seen)));
        }
        return most;
    }

    /** Forestry 4's for any species: what bees make, another sapling, and the catalysts of the root. */
    @Override
    public float getResearchSuitability(ItemStack stack) {
        if (stack == null) return 0;
        ResourceLocation id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.mcc$modern().getItem());
        if (id.getNamespace().equals("forestry")) {
            if (id.getPath().equals("honey_drop")) return 0.5f;
            if (id.getPath().equals("honeydew")) return 0.7f;
            if (id.getPath().endsWith("_comb") || id.getPath().startsWith("bee_comb_")) return 0.4f;
        }
        if (TreeRoot.INSTANCE.isMember(stack)) return 1;
        for (var e : TreeRoot.INSTANCE.getResearchCatalysts().entrySet())
            if (((java.util.Map.Entry) e).getKey() instanceof ItemStack s && s.getItem() == stack.getItem() && (s.getItemDamage() == 32767 || s.getItemDamage() == stack.getItemDamage())) return ((Number) ((java.util.Map.Entry) e).getValue()).floatValue();
        return 0;
    }

    /** A note on one of its mutations, as Forestry 4 gave for a species that has any. */
    @Override
    public ItemStack[] getResearchBounty(World world, GameProfile researcher, IIndividual individual, int bountyLevel) {
        List all = new ArrayList(TreeRoot.INSTANCE.getCombinations(this));
        if (all.isEmpty() || world.rand.nextFloat() >= 10f / bountyLevel) return new ItemStack[0];
        ItemStack note = TreeMutation.note(researcher, (legacyconnector.v1_7_10.forestry.api.genetics.IMutation) all.get(world.rand.nextInt(all.size())));
        return note == null ? new ItemStack[0] : new ItemStack[] {note};
    }

    // ---- IAlleleTreeSpecies ----

    @Override public EnumPlantType getPlantType() { return plantType; }
    @Override public Collection getSuitableFruit() { return Collections.unmodifiableList(fruit); }
    @Override public ITreeGenerator getGenerator() { return generator; }
    @Override public int getLeafColour(boolean pollinated) { return leaves == null ? WHITE : leaves.getColor(pollinated); }
    @Override public IIcon getLeafIcon(boolean pollinated, boolean fancy) { return leaves == null ? null : leaves.getIcon(pollinated, fancy); }
    @Override public int getIconColour(int pass) { return getLeafColour(false); }
    @Override public int getGermlingColour(EnumGermlingType type, int pass) { return type == EnumGermlingType.SAPLING ? WHITE : getLeafColour(false); }
    @Override public IIcon getGermlingIcon(EnumGermlingType type, int pass) { return germlings == null ? null : germlings.getIcon(type, pass); }

    @Override
    public IIconProvider getIconProvider() {
        return new IIconProvider() {
            @Override public IIcon getIcon(short number) { return null; }
            @Override public void registerIcons(IIconRegister register) { if (germlings != null) germlings.registerIcons(register); }
        };
    }

    // ---- IAlleleSpeciesCustom, IAlleleTreeSpeciesCustom ----

    @Override public IAlleleSpeciesCustom setTemperature(EnumTemperature t) { temperature = t; return this; }
    @Override public IAlleleSpeciesCustom setHumidity(EnumHumidity h) { humidity = h; return this; }
    @Override public IAlleleSpeciesCustom setHasEffect() { hasEffect = true; return this; }
    @Override public IAlleleSpeciesCustom setIsSecret() { secret = true; return this; }
    @Override public IAlleleSpeciesCustom setIsNotCounted() { counted = false; return this; }
    @Override public IAlleleTreeSpeciesCustom setPlantType(EnumPlantType type) { plantType = type; return this; }
    @Override public IAlleleTreeSpeciesCustom addFruitFamily(IFruitFamily family) { if (family != null && !fruit.contains(family)) fruit.add(family); return this; }

    @Override public String toString() { return uid; }

    /** A species of Forestry CE's: what it says of it once its data is there, and what Forestry 4 said before. */
    static final class Alias extends TreeSpecies {
        final ResourceLocation modern;
        private final TreeTable.Row row;

        Alias(String uid, ResourceLocation modern, TreeTable.Row row, IClassification branch) {
            super(uid, row == null ? "allele." + modern.getNamespace() + ".tree_species." + modern.getPath() : "for.trees.species." + row.key(), "Sengir",
                    row == null ? null : "for.description.tree" + row.name(), row != null && row.dominant(), branch, row == null ? modern.getPath() : row.binomial(), null, null, null);
            this.modern = modern;
            this.row = row;
            if (row != null) for (String f : row.families()) addFruitFamily(legacyconnector.v1_7_10.forestry.api.arboriculture.EnumFruitFamily.valueOf(f));
        }

        forestry.api.arboriculture.ITreeSpecies species() {
            var t = ModernTrees.type();
            return t == null ? null : t.getSpeciesSafe(modern);
        }

        @Override public String getName() { var m = species(); return m == null ? super.getName() : m.getDisplayName().getString(); }
        @Override public String getUnlocalizedName() { var m = species(); return m == null ? super.getUnlocalizedName() : m.getTranslationKey(); }
        @Override public boolean isDominant() { var m = species(); return m == null ? super.isDominant() : m.isDominant(); }
        @Override public boolean hasEffect() { var m = species(); return m != null && m.hasGlint(); }
        @Override public boolean isSecret() { var m = species(); return m != null && m.isSecret(); }
        @Override public String getBinomial() { var m = species(); return m == null ? super.getBinomial() : m.getSpeciesName(); }
        @Override public String getAuthority() { var m = species(); return m == null ? super.getAuthority() : m.getAuthority(); }
        @Override public int getComplexity() { var m = species(); return m == null ? super.getComplexity() : m.getComplexity(); }
        @Override public EnumTemperature getTemperature() { var m = species(); return m == null ? super.getTemperature() : EnumTemperature.valueOf(m.getTemperature().name()); }
        @Override public EnumHumidity getHumidity() { var m = species(); return m == null ? super.getHumidity() : EnumHumidity.valueOf(m.getHumidity().name()); }

        /** Forestry 4 kept a family for each; of a species it did not have, that of the fruit it bears. */
        @Override
        public Collection getSuitableFruit() {
            if (row != null) return super.getSuitableFruit();
            return TreeRoot.template(this)[legacyconnector.v1_7_10.forestry.api.arboriculture.EnumTreeChromosome.FRUITS.ordinal()]
                    instanceof legacyconnector.v1_7_10.forestry.api.arboriculture.IAlleleFruit f && f.getProvider().getFamily() != null ? List.of(f.getProvider().getFamily()) : List.of();
        }

        @Override public ITreeGenerator getGenerator() { return new TreeGeneration.Modern(modern); }

        @Override
        public int getLeafColour(boolean pollinated) {
            if (row != null) return pollinated ? row.pollinatedColour() : row.colour();
            var m = species();
            return m == null ? WHITE : m.getEscritoireColor();
        }

        @Override public IIcon getLeafIcon(boolean pollinated, boolean fancy) { return TreeClient.leaf(modern, pollinated, fancy); }
        @Override public IIcon getGermlingIcon(EnumGermlingType type, int pass) { return TreeClient.germling(modern, type, pass); }
    }
}
