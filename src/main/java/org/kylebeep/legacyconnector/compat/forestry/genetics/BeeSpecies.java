package org.kylebeep.legacyconnector.compat.forestry.genetics;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_7_10.forestry.api.apiculture.BeeManager;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeSpeciesCustom;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeGenome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousing;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeIconColourProvider;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeIconProvider;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeRoot;
import legacyconnector.v1_7_10.forestry.api.apiculture.IJubilanceProvider;
import legacyconnector.v1_7_10.forestry.api.core.EnumHumidity;
import legacyconnector.v1_7_10.forestry.api.core.EnumTemperature;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpeciesCustom;
import legacyconnector.v1_7_10.forestry.api.genetics.IClassification;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleBeeSpeciesCustomBase;

/**
 * A bee species of the legacy API: one a legacy mod made with {@code BeeManager.beeFactory.createSpecies} (it becomes a modern Forestry species
 * through the generated {@code bee_species} data, {@link SpeciesData}), or an alias of a species modern Forestry or a modern addon defines
 * ({@code forestry.speciesForest} is {@code forestry:forest}; {@link #modernId} set, nothing generated for it).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public class BeeSpecies extends IAlleleBeeSpeciesCustomBase {
    final String uid, authority, unlocalizedName, unlocalizedDescription, binomial;
    final boolean dominant;
    final IClassification branch;
    final int primaryColour, secondaryColour;
    EnumTemperature temperature = EnumTemperature.NORMAL;
    EnumHumidity humidity = EnumHumidity.NORMAL;
    boolean hasEffect, secret, counted = true, nocturnal;
    int complexity;
    final Map<ItemStack, Float> products = new LinkedHashMap<>();
    final Map<ItemStack, Float> specialties = new LinkedHashMap<>();
    IJubilanceProvider jubilance;
    /** Set for an alias of a modern species; null for a species a legacy mod created. */
    net.minecraft.resources.Identifier modernId;
    /** For an alias: the display name the modern data gives (lang key resolved by the client). */
    String aliasName;

    public BeeSpecies(String uid, boolean dominant, String authority, String unlocalizedName, String unlocalizedDescription, IClassification branch,
            String binomial, int primaryColour, int secondaryColour) {
        this.uid = uid;
        this.dominant = dominant;
        this.authority = authority;
        this.unlocalizedName = unlocalizedName;
        this.unlocalizedDescription = unlocalizedDescription;
        this.branch = branch;
        this.binomial = binomial;
        this.primaryColour = primaryColour;
        this.secondaryColour = secondaryColour;
        this.complexity = 1 + mutationDepth();
    }

    private int mutationDepth() {
        return 0;
    }

    // ---- IAllele ----
    @Override public String getUID() { return uid; }
    @Override public boolean isDominant() { return dominant; }
    @Override public String getUnlocalizedName() { return unlocalizedName; }

    @Override
    public String getName() {
        if (aliasName != null) return aliasName;
        String s = StatCollector.translateToLocal(unlocalizedName);
        return s == null || s.equals(unlocalizedName) ? fallbackName() : s;
    }

    private String fallbackName() {
        String n = uid.substring(uid.lastIndexOf('.') + 1);
        if (n.startsWith("species") && n.length() > 7) n = n.substring(7);
        return LegacyAlleles.capitalize(n);
    }

    // ---- IAlleleSpecies ----
    @Override public IBeeRoot getRoot() { return BeeManager.beeRoot; }

    @Override
    public String getDescription() {
        if (unlocalizedDescription == null) return "";
        String s = StatCollector.translateToLocal(unlocalizedDescription);
        return s == null || s.equals(unlocalizedDescription) ? "" : s;
    }

    @Override public String getBinomial() { return binomial; }
    @Override public String getAuthority() { return authority; }
    @Override public IClassification getBranch() { return branch; }
    @Override public int getComplexity() { return complexity; }
    @Override public EnumTemperature getTemperature() { return temperature; }
    @Override public EnumHumidity getHumidity() { return humidity; }
    @Override public boolean hasEffect() { return hasEffect; }
    @Override public boolean isSecret() { return secret; }
    @Override public boolean isCounted() { return counted; }
    @Override public int getIconColour(int pass) { return pass == 0 ? primaryColour : pass == 1 ? secondaryColour : 0xffffff; }

    @Override
    public float getResearchSuitability(ItemStack stack) {
        if (stack == null) return 0;
        for (ItemStack p : products.keySet()) if (p.isItemEqual(stack)) return 1.0f;
        for (ItemStack p : specialties.keySet()) if (p.isItemEqual(stack)) return 1.0f;
        Float catalyst = (Float) getRoot().getResearchCatalysts().get(stack);
        return catalyst == null ? 0 : catalyst;
    }

    // ---- IAlleleBeeSpecies ----
    @Override public boolean isNocturnal() { return nocturnal; }
    @Override public Map getProductChances() { return Collections.unmodifiableMap(products); }
    @Override public Map getSpecialtyChances() { return Collections.unmodifiableMap(specialties); }

    @Override
    public boolean isJubilant(IBeeGenome genome, IBeeHousing housing) {
        IJubilanceProvider j = jubilance == null ? BeeManager.jubilanceFactory.getDefault() : jubilance;
        return j.isJubilant(this, genome, housing);
    }

    // ---- IAlleleSpeciesCustom / IAlleleBeeSpeciesCustom ----
    @Override public IAlleleSpeciesCustom setTemperature(EnumTemperature t) { temperature = t; return this; }
    @Override public IAlleleSpeciesCustom setHumidity(EnumHumidity h) { humidity = h; return this; }
    @Override public IAlleleSpeciesCustom setHasEffect() { hasEffect = true; return this; }
    @Override public IAlleleSpeciesCustom setIsSecret() { secret = true; return this; }
    @Override public IAlleleSpeciesCustom setIsNotCounted() { counted = false; return this; }

    @Override
    public IAlleleBeeSpeciesCustom addProduct(ItemStack stack, Float chance) {
        if (stack != null && chance != null) products.put(stack.copy(), chance);
        return this;
    }

    @Override
    public IAlleleBeeSpeciesCustom addSpecialty(ItemStack stack, Float chance) {
        if (stack != null && chance != null) specialties.put(stack.copy(), chance);
        return this;
    }

    @Override public IAlleleBeeSpeciesCustom setJubilanceProvider(IJubilanceProvider p) { jubilance = p; return this; }
    @Override public IJubilanceProvider getJubilanceProvider() { return jubilance; }
    @Override public IAlleleBeeSpeciesCustom setNocturnal() { nocturnal = true; return this; }
    @Override public IAlleleBeeSpeciesCustom setCustomBeeIconProvider(IBeeIconProvider p) { return this; }
    @Override public IAlleleBeeSpeciesCustom setCustomBeeIconColourProvider(IBeeIconColourProvider p) { return this; }

    /** The modern species id: the alias's, or the one {@link SpeciesData} generates for a species a legacy mod made. */
    public net.minecraft.resources.Identifier modernId() {
        return modernId != null ? modernId : SpeciesData.idFor(uid, "");
    }

    public boolean isAlias() {
        return modernId != null;
    }

    @Override
    public String toString() {
        return uid;
    }
}
