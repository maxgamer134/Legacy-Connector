package org.kylebeep.legacyconnector.compat.forestry.genetics;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mojang.authlib.GameProfile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Supplier;
import legacyconnector.v1_7_10.forestry.api.apiculture.BeeManager;
import legacyconnector.v1_7_10.forestry.api.apiculture.DefaultBeeModifier;
import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeChromosome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeSpecies;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeSpeciesCustom;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBee;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeGenome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeHousing;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeModifier;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeMutationCustom;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBeeRoot;
import legacyconnector.v1_7_10.forestry.api.apiculture.IJubilanceProvider;
import legacyconnector.v1_7_10.forestry.api.core.EnumHumidity;
import legacyconnector.v1_7_10.forestry.api.core.EnumTemperature;
import legacyconnector.v1_7_10.forestry.api.core.ForestryEvent;
import legacyconnector.v1_7_10.forestry.api.core.IClimateProvider;
import legacyconnector.v1_7_10.forestry.api.genetics.EnumTolerance;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleArea;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleBoolean;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleFloat;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleFlowers;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleInteger;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IClassification;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerProvider;
import legacyconnector.v1_7_10.forestry.api.genetics.IGenome;
import legacyconnector.v1_7_10.forestry.api.genetics.IIndividual;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutationCondition;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutationCustom;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_7_10.net.minecraft.util.ChunkCoordinates;
import legacyconnector.v1_7_10.net.minecraft.util.StatCollector;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.biome.BiomeGenBase;
import legacyconnector.v1_7_10.net.minecraftforge.common.BiomeDictionary;
import legacyconnector.v1_7_10.net.minecraftforge.common.MinecraftForge;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.OreDictionary;
import org.kylebeep.legacyconnector.compat.forestry.base.IAlleleFactoryBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IApiaristTrackerBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeeFactoryBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeeMutationCustomBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeeMutationFactoryBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IBeekeepingModeBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IClimateHelperBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IJubilanceFactoryBase;
import org.kylebeep.legacyconnector.compat.forestry.base.IJubilanceProviderBase;

/** Mutations, the bee/mutation/allele factories, jubilance, climate helper, breeding tracker and beekeeping modes of the legacy API. */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class Mutations {
    private Mutations() {}

    // ---- conditions (Forestry 4.x MutationCondition*), each also written as a modern mutation condition when it has one ----

    /** A legacy condition modern Forestry has a data equivalent of; null when it has none for these values. */
    public interface DataCondition extends IMutationCondition {
        JsonObject modernJson();
    }

    static String temperatureName(EnumTemperature t) {
        return (t == EnumTemperature.NONE ? EnumTemperature.NORMAL : t).name().toLowerCase(Locale.ROOT);
    }

    static final class Temperature implements DataCondition {
        final EnumTemperature min, max;

        Temperature(EnumTemperature min, EnumTemperature max) {
            this.min = min;
            this.max = max;
        }

        @Override
        public float getChance(World w, int x, int y, int z, IAllele a0, IAllele a1, IGenome g0, IGenome g1, IClimateProvider climate) {
            EnumTemperature t = climate.getTemperature();
            return t.ordinal() < min.ordinal() || t.ordinal() > max.ordinal() ? 0 : 1;
        }

        @Override
        public String getDescription() {
            return min == max ? "Temperature: " + min.getName() : "Temperature: " + min.getName() + " to " + max.getName();
        }

        @Override
        public JsonObject modernJson() {
            JsonObject o = new JsonObject();
            o.addProperty("type", "forestry:temperature");
            o.addProperty("min", temperatureName(min));
            o.addProperty("max", temperatureName(max));
            return o;
        }
    }

    static final class Humidity implements DataCondition {
        final EnumHumidity min, max;

        Humidity(EnumHumidity min, EnumHumidity max) {
            this.min = min;
            this.max = max;
        }

        @Override
        public float getChance(World w, int x, int y, int z, IAllele a0, IAllele a1, IGenome g0, IGenome g1, IClimateProvider climate) {
            EnumHumidity h = climate.getHumidity();
            return h.ordinal() < min.ordinal() || h.ordinal() > max.ordinal() ? 0 : 1;
        }

        @Override
        public String getDescription() {
            return min == max ? "Humidity: " + min.getName() : "Humidity: " + min.getName() + " to " + max.getName();
        }

        @Override
        public JsonObject modernJson() {
            JsonObject o = new JsonObject();
            o.addProperty("type", "forestry:humidity");
            o.addProperty("min", min.name().toLowerCase(Locale.ROOT));
            o.addProperty("max", max.name().toLowerCase(Locale.ROOT));
            return o;
        }
    }

    static final class Biome implements DataCondition {
        final List<BiomeDictionary.Type> types;

        Biome(BiomeDictionary.Type[] types) {
            this.types = Arrays.asList(types);
        }

        @Override
        public float getChance(World w, int x, int y, int z, IAllele a0, IAllele a1, IGenome g0, IGenome g1, IClimateProvider climate) {
            BiomeGenBase biome = climate.getBiome();
            if (biome == null) return 0;
            for (BiomeDictionary.Type t : types) if (BiomeDictionary.isBiomeOfType(biome, t)) return 1;
            return 0;
        }

        @Override
        public String getDescription() {
            return "Biome: " + types.toString().toLowerCase(Locale.ENGLISH);
        }

        /** Modern Forestry's condition takes one biome tag; a choice of several is asked here. */
        @Override
        public JsonObject modernJson() {
            if (types.size() != 1) return null;
            JsonObject o = new JsonObject();
            o.addProperty("type", "forestry:biome");
            o.addProperty("biome", "c:is_" + types.get(0).name().toLowerCase(Locale.ROOT));
            return o;
        }
    }

    static final class Daytime implements DataCondition {
        final boolean day;

        Daytime(boolean day) {
            this.day = day;
        }

        @Override
        public float getChance(World w, int x, int y, int z, IAllele a0, IAllele a1, IGenome g0, IGenome g1, IClimateProvider climate) {
            return w != null && w.isDaytime() == day ? 1 : 0;
        }

        @Override public String getDescription() { return day ? "Required: daytime" : "Required: night"; }

        @Override
        public JsonObject modernJson() {
            JsonObject o = new JsonObject();
            o.addProperty("type", "forestry:daytime");
            o.addProperty("day", day);
            return o;
        }
    }

    static final class Dates implements DataCondition {
        final int startMonth, startDay, endMonth, endDay;

        Dates(int startMonth, int startDay, int endMonth, int endDay) {
            this.startMonth = startMonth;
            this.startDay = startDay;
            this.endMonth = endMonth;
            this.endDay = endDay;
        }

        @Override
        public float getChance(World w, int x, int y, int z, IAllele a0, IAllele a1, IGenome g0, IGenome g1, IClimateProvider climate) {
            Calendar c = Calendar.getInstance();
            int now = (c.get(Calendar.MONTH) + 1) * 100 + c.get(Calendar.DAY_OF_MONTH);
            int s = startMonth * 100 + startDay, e = endMonth * 100 + endDay;
            boolean in = s <= e ? now >= s && now <= e : now >= s || now <= e;
            return in ? 1 : 0;
        }

        @Override public String getDescription() { return "Between " + startDay + "." + startMonth + " and " + endDay + "." + endMonth; }

        @Override
        public JsonObject modernJson() {
            JsonObject o = new JsonObject();
            o.addProperty("type", "forestry:time_range");
            o.addProperty("start_month", startMonth);
            o.addProperty("start_day", startDay);
            o.addProperty("end_month", endMonth);
            o.addProperty("end_day", endDay);
            return o;
        }
    }

    /** The block under the housing (housings stacked under it skipped, like Forestry 4.x's BlockUtil.getItemStackFromBlockBelow). */
    static ItemStack blockBelow(World world, int x, int y, int z) {
        if (world == null) return null;
        int yy = y - 1;
        while (yy > 0 && world.getTileEntity(x, yy, z) instanceof IBeeHousing) yy--;
        Block b = world.getBlock(x, yy, z);
        if (b == null) return null;
        return new ItemStack(b, 1, world.getBlockMetadata(x, yy, z));
    }

    static final class Resource implements DataCondition {
        final Block block;
        final int meta;

        Resource(Block block, int meta) {
            this.block = block;
            this.meta = meta;
        }

        @Override
        public float getChance(World w, int x, int y, int z, IAllele a0, IAllele a1, IGenome g0, IGenome g1, IClimateProvider climate) {
            ItemStack below = blockBelow(w, x, y, z);
            return below != null && below.isItemEqual(new ItemStack(block, 1, meta)) ? 1 : 0;
        }

        @Override public String getDescription() { return "Requires " + new ItemStack(block, 1, meta).getDisplayName() + " below"; }

        @Override
        public JsonObject modernJson() {
            var state = org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(block, meta);
            // modern Forestry wants the very state; a block that turns or connects is asked here, where only its kind counts
            if (state.isAir() || !state.getProperties().isEmpty()) return null;
            JsonObject o = new JsonObject();
            o.addProperty("type", "forestry:requires_resource");
            JsonArray blocks = new JsonArray();
            JsonObject s = new JsonObject();
            s.addProperty("Name", net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).toString());
            blocks.add(s);
            o.add("blocks", blocks);
            return o;
        }
    }

    static final class OreResource implements IMutationCondition {
        final String ore;

        OreResource(String ore) {
            this.ore = ore;
        }

        @Override
        public float getChance(World w, int x, int y, int z, IAllele a0, IAllele a1, IGenome g0, IGenome g1, IClimateProvider climate) {
            ItemStack below = blockBelow(w, x, y, z);
            if (below == null) return 0;
            int id = OreDictionary.getOreID(ore);
            for (int i : OreDictionary.getOreIDs(below)) if (i == id) return 1;
            return 0;
        }

        @Override public String getDescription() { return "Requires " + ore + " below"; }
    }

    // ---- the mutation ----

    /** Forestry 4.x BeeMutation: two parent species, a result template, a base chance in percent and conditions. */
    public static final class BeeMutation extends IBeeMutationCustomBase {
        final IAlleleSpecies species0, species1;
        final IAllele[] template;
        final int chance;
        final List<IMutationCondition> conditions = new ArrayList<>();
        final List<String> special = new ArrayList<>();
        boolean secret;

        public BeeMutation(IAlleleSpecies species0, IAlleleSpecies species1, IAllele[] template, int chance) {
            this.species0 = species0;
            this.species1 = species1;
            this.template = template;
            this.chance = chance;
        }

        @Override public IBeeRoot getRoot() { return BeeManager.beeRoot; }
        @Override public IAlleleSpecies getAllele0() { return species0; }
        @Override public IAlleleSpecies getAllele1() { return species1; }
        @Override public IAllele[] getTemplate() { return template; }
        @Override public float getBaseChance() { return chance; }
        @Override public Collection getSpecialConditions() { return special; }
        @Override public boolean isSecret() { return secret; }
        public List<IMutationCondition> conditions() { return conditions; }

        @Override
        public boolean isPartner(IAllele allele) {
            return allele != null && (species0.getUID().equals(allele.getUID()) || species1.getUID().equals(allele.getUID()));
        }

        @Override
        public IAllele getPartner(IAllele allele) {
            return species0.getUID().equals(allele.getUID()) ? species1 : species0;
        }

        @Override
        public float getChance(IBeeHousing housing, IAlleleBeeSpecies a0, IAlleleBeeSpecies a1, IBeeGenome g0, IBeeGenome g1) {
            World world = housing.getWorld();
            ChunkCoordinates c = housing.getCoordinates();
            float processed = chance;
            for (IMutationCondition cond : conditions) {
                processed *= cond.getChance(world, c.posX, c.posY, c.posZ, a0, a1, g0, g1, housing);
                if (processed == 0) return 0;
            }
            if (processed <= 0) return 0;
            IBeeModifier housingModifier = BeeManager.beeRoot.createBeeHousingModifier(housing);
            IBeeModifier modeModifier = BeeManager.beeRoot.getBeekeepingMode(world).getBeeModifier();
            processed *= housingModifier.getMutationModifier(g0, g1, 1.0f);
            return processed * modeModifier.getMutationModifier(g0, g1, 1.0f);
        }

        @Override public IMutationCustom setIsSecret() { secret = true; return this; }
        @Override public IMutationCustom restrictTemperature(EnumTemperature t) { return addMutationCondition(new Temperature(t, t)); }
        @Override public IMutationCustom restrictTemperature(EnumTemperature a, EnumTemperature b) { return addMutationCondition(new Temperature(a, b)); }
        @Override public IMutationCustom restrictHumidity(EnumHumidity h) { return addMutationCondition(new Humidity(h, h)); }
        @Override public IMutationCustom restrictHumidity(EnumHumidity a, EnumHumidity b) { return addMutationCondition(new Humidity(a, b)); }
        @Override public IMutationCustom restrictBiomeType(BiomeDictionary.Type[] types) { return addMutationCondition(new Biome(types)); }
        @Override public IMutationCustom restrictDateRange(int sm, int sd, int em, int ed) { return addMutationCondition(new Dates(sm, sd, em, ed)); }
        @Override public IMutationCustom requireDay() { return addMutationCondition(new Daytime(true)); }
        @Override public IMutationCustom requireNight() { return addMutationCondition(new Daytime(false)); }
        @Override public IMutationCustom requireResource(Block block, int meta) { return addMutationCondition(new Resource(block, meta)); }
        @Override public IMutationCustom requireResource(String ore) { return addMutationCondition(new OreResource(ore)); }

        @Override
        public IMutationCustom addMutationCondition(IMutationCondition condition) {
            if (condition != null) {
                conditions.add(condition);
                special.add(condition.getDescription());
            }
            return this;
        }

        @Override
        public String toString() {
            return species0 + " + " + species1 + " -> " + (template.length > 0 ? template[0] : "?");
        }
    }

    // ---- factories ----

    public static final class BeeFactory extends IBeeFactoryBase {
        @Override
        public IAlleleBeeSpeciesCustom createSpecies(String uid, boolean dominant, String authority, String unlocalizedName, String unlocalizedDescription,
                IClassification branch, String binomial, int primaryColour, int secondaryColour) {
            BeeSpecies s = new BeeSpecies(uid, dominant, authority, unlocalizedName, unlocalizedDescription, branch, binomial, primaryColour, secondaryColour);
            LegacyAlleles.registry().registerAllele(s, new IChromosomeType[] {EnumBeeChromosome.SPECIES});
            return s;
        }

        @Override
        public IClassification createBranch(String uid, String scientific) {
            AlleleRegistry reg = LegacyAlleles.registry();
            // Forestry 4's BranchBees: "genus.bees.<uid>", known to the registry from then on
            IClassification known = reg.getClassification("genus.bees." + uid);
            return known != null ? known : reg.createAndRegisterClassification(IClassification.EnumClassLevel.GENUS, "bees." + uid, scientific);
        }
    }

    public static final class MutationFactory extends IBeeMutationFactoryBase {
        @Override
        public IBeeMutationCustom createMutation(IAlleleBeeSpecies parent0, IAlleleBeeSpecies parent1, IAllele[] result, int chance) {
            BeeMutation m = new BeeMutation(parent0, parent1, result, chance);
            BeeManager.beeRoot.registerMutation(m);
            return m;
        }
    }

    /** Forestry 4.x AlleleFactory: value alleles registered for the chromosome types given. */
    public static final class AlleleFactory extends IAlleleFactoryBase {
        private static <T extends IAllele> T reg(T a, IChromosomeType[] types) {
            LegacyAlleles.registry().registerAllele(a, types == null ? new IChromosomeType[0] : types);
            return (T) LegacyAlleles.registry().getAllele(a.getUID());
        }

        @Override
        public IAlleleFloat createFloat(String mod, String cat, String name, float v, boolean dom, IChromosomeType[] types) {
            return reg(new LegacyAlleles.FloatAllele(mod, cat, name, v, dom), types);
        }

        @Override
        public IAlleleArea createArea(String mod, String cat, String name, int x, int y, int z, boolean dom, IChromosomeType[] types) {
            return reg(new LegacyAlleles.AreaAllele(mod, cat, name, new int[] {x, y, z}, dom), types);
        }

        @Override
        public IAlleleInteger createInteger(String mod, String cat, String name, int v, boolean dom, IChromosomeType[] types) {
            return reg(new LegacyAlleles.IntAllele(mod, cat, name, v, dom), types);
        }

        @Override
        public IAlleleBoolean createBoolean(String mod, String cat, boolean v, boolean dom, IChromosomeType[] types) {
            return reg(new LegacyAlleles.BoolAllele(mod, cat, v, dom), types);
        }

        @Override
        public IAlleleFlowers createFlowers(String mod, String cat, String name, IFlowerProvider p, boolean dom, IChromosomeType[] types) {
            return reg(new LegacyAlleles.FlowersAllele(mod, cat, name, p, dom), types);
        }

        @Override public IAlleleFloat createFloat(String mod, String cat, String name, float v, boolean dom) { return createFloat(mod, cat, name, v, dom, null); }
        @Override public IAlleleArea createArea(String mod, String cat, String name, int x, int y, int z, boolean dom) { return createArea(mod, cat, name, x, y, z, dom, null); }
        @Override public IAlleleInteger createInteger(String mod, String cat, String name, int v, boolean dom) { return createInteger(mod, cat, name, v, dom, null); }
        @Override public IAlleleBoolean createBoolean(String mod, String cat, boolean v, boolean dom) { return createBoolean(mod, cat, v, dom, null); }
        @Override public IAlleleFlowers createFlowers(String mod, String cat, String name, IFlowerProvider p, boolean dom) { return createFlowers(mod, cat, name, p, dom, null); }
    }

    // ---- jubilance ----

    /** Forestry 4.x JubilanceDefault: jubilant when the housing's climate is the species' own. */
    static final class DefaultJubilance extends IJubilanceProviderBase {
        @Override
        public boolean isJubilant(IAlleleBeeSpecies species, IBeeGenome genome, IBeeHousing housing) {
            return housing.getTemperature() == species.getTemperature() && housing.getHumidity() == species.getHumidity();
        }

        @Override public String getDescription() { return StatCollector.translateToLocal("jubilance.climate"); }
    }

    /** Forestry 4.x JubilanceRequiresResource: jubilant over the given block. */
    static final class ResourceJubilance extends IJubilanceProviderBase {
        final Block block;
        final int meta;

        ResourceJubilance(Block block, int meta) {
            this.block = block;
            this.meta = meta;
        }

        @Override
        public boolean isJubilant(IAlleleBeeSpecies species, IBeeGenome genome, IBeeHousing housing) {
            ChunkCoordinates c = housing.getCoordinates();
            ItemStack below = blockBelow(housing.getWorld(), c.posX, c.posY, c.posZ);
            return below != null && below.isItemEqual(new ItemStack(block, 1, meta));
        }

        @Override public String getDescription() { return "Requires " + new ItemStack(block, 1, meta).getDisplayName(); }
    }

    public static final class JubilanceFactory extends IJubilanceFactoryBase {
        static final DefaultJubilance DEFAULT = new DefaultJubilance();

        @Override public IJubilanceProvider getDefault() { return DEFAULT; }
        @Override public IJubilanceProvider getRequiresResource(Block block, int meta) { return new ResourceJubilance(block, meta); }
    }

    // ---- climate (Forestry 4.x ClimateUtil) ----

    public static final class ClimateHelper extends IClimateHelperBase {
        @Override
        public boolean isWithinLimits(EnumTemperature temp, EnumHumidity hum, EnumTemperature baseTemp, EnumTolerance tolTemp, EnumHumidity baseHum,
                EnumTolerance tolHum) {
            return isWithinLimits(temp, baseTemp, tolTemp) && isWithinLimits(hum, baseHum, tolHum);
        }

        @Override
        public boolean isWithinLimits(EnumTemperature temp, EnumTemperature base, EnumTolerance tol) {
            return getToleratedTemperature(base, tol).contains(temp);
        }

        @Override
        public boolean isWithinLimits(EnumHumidity hum, EnumHumidity base, EnumTolerance tol) {
            return getToleratedHumidity(base, tol).contains(hum);
        }

        static int[] range(int base, EnumTolerance tol, int lo, int hi) {
            String n = tol == null ? "NONE" : tol.name();
            int step = n.equals("NONE") ? 0 : Integer.parseInt(n.substring(n.indexOf('_') + 1));
            int min = base, max = base;
            if (n.startsWith("BOTH")) {
                min = base - step;
                max = base + step;
            } else if (n.startsWith("UP")) {
                max = base + step;
            } else if (n.startsWith("DOWN")) {
                min = base - step;
            }
            return new int[] {Math.max(lo, min), Math.min(hi, max)};
        }

        @Override
        public Collection getToleratedTemperature(EnumTemperature base, EnumTolerance tol) {
            List<EnumTemperature> out = new ArrayList<>();
            if (base == null || base == EnumTemperature.NONE) {
                out.add(EnumTemperature.NONE);
                return out;
            }
            int[] r = range(base.ordinal(), tol, EnumTemperature.ICY.ordinal(), EnumTemperature.HELLISH.ordinal());
            for (int i = r[0]; i <= r[1]; i++) out.add(EnumTemperature.VALUES[i]);
            return out;
        }

        @Override
        public Collection getToleratedHumidity(EnumHumidity base, EnumTolerance tol) {
            List<EnumHumidity> out = new ArrayList<>();
            if (base == null) return out;
            int[] r = range(base.ordinal(), tol, 0, EnumHumidity.values().length - 1);
            for (int i = r[0]; i <= r[1]; i++) out.add(EnumHumidity.values()[i]);
            return out;
        }

        @Override public String toDisplay(EnumTemperature t) { return LegacyAlleles.name("for.gui." + t.name().toLowerCase(Locale.ENGLISH), t.getName()); }
        @Override public String toDisplay(EnumHumidity h) { return LegacyAlleles.name("for.gui." + h.name().toLowerCase(Locale.ENGLISH), h.getName()); }
    }

    // ---- breeding tracker ----

    /** Forestry's BreedingTracker and ApiaristTracker, with their names in the file. */
    public static final class Tracker extends IApiaristTrackerBase {
        private final Set<String> species = new LinkedHashSet<>(), mutations = new LinkedHashSet<>(), researched = new LinkedHashSet<>();
        private final Runnable changed;
        private volatile int queens, princesses, drones;
        private String modeName;
        /** Whose it is, for the events. */
        volatile GameProfile player;

        /** What modern Forestry's own housings have told of the same player's bees; its answers count as this one's. */
        private final Supplier<ModernTracker> modern;

        Tracker(Runnable changed, Supplier<ModernTracker> modern) {
            this.changed = changed;
            this.modern = modern;
        }

        private ModernTracker modern() {
            ModernTracker m = modern.get();
            return m == null ? ModernTracker.NONE : m;
        }

        static String key(IMutation m) {
            IAllele[] t = m.getTemplate();
            return m.getAllele0().getUID() + "-" + m.getAllele1().getUID() + "=" + (t != null && t.length > 0 && t[0] != null ? t[0].getUID() : "?");
        }

        @Override public synchronized String getModeName() { return modeName; }

        @Override
        public synchronized void setModeName(String n) {
            modeName = n;
            changed.run();
        }

        @Override
        public int getSpeciesBred() {
            Set<String> all = new LinkedHashSet<>(modern().species());
            synchronized (this) {
                all.addAll(species);
            }
            return all.size();
        }

        @Override
        public void registerBirth(IIndividual ind) {
            if (ind == null || ind.getGenome() == null) return;
            registerSpecies(ind.getGenome().getPrimary());
            registerSpecies(ind.getGenome().getSecondary());
        }

        /** Only a pure bee of a species that nothing is bred from tells its finder something. */
        @Override
        public void registerPickup(IIndividual ind) {
            if (ind == null || ind.getGenome() == null) return;
            IAlleleSpecies primary = ind.getGenome().getPrimary();
            if (primary == null || primary.getRoot() == null || !BeeRoot.UID.equals(primary.getRoot().getUID())) return;
            if (!ind.isPureBred(EnumBeeChromosome.SPECIES) || !primary.getRoot().getCombinations(primary).isEmpty()) return;
            registerSpecies(primary);
        }

        /** Whether it was new. */
        private boolean add(Set<String> to, String id) {
            synchronized (this) {
                if (!to.add(id)) return false;
            }
            changed.run();
            return true;
        }

        @Override
        public void registerSpecies(IAlleleSpecies s) {
            if (s == null) return;
            boolean known = modern().knows(s);
            if (!add(species, s.getUID()) || known) return;
            modern().learn(s);
            MinecraftForge.EVENT_BUS.post(new ForestryEvent.SpeciesDiscovered(BeeManager.beeRoot, player, s, this));
        }

        @Override
        public void registerMutation(IMutation m) {
            if (m == null) return;
            boolean known = modern().knows(m);
            if (!add(mutations, key(m)) || known) return;
            modern().learn(m);
            MinecraftForge.EVENT_BUS.post(new ForestryEvent.MutationDiscovered(BeeManager.beeRoot, player, m, this));
        }

        @Override
        public boolean isDiscovered(IMutation m) {
            return m != null && (knowsItself(m) || modern().knows(m));
        }

        @Override public boolean isDiscovered(IAlleleSpecies s) { return s != null && (knowsItself(s) || modern().knows(s)); }

        synchronized boolean knowsItself(IMutation m) { return mutations.contains(key(m)) || researched.contains(key(m)); }
        synchronized boolean knowsItself(IAlleleSpecies s) { return species.contains(s.getUID()); }

        @Override
        public void researchMutation(IMutation m) {
            if (m == null || !add(researched, key(m))) return;
            registerMutation(m);
            modern().research(m);
        }

        @Override
        public boolean isResearched(IMutation m) {
            if (m == null) return false;
            synchronized (this) {
                if (researched.contains(key(m))) return true;
            }
            return modern().researched(m);
        }
        @Override public void synchToPlayer(EntityPlayer p) { }
        @Override public synchronized void registerQueen(IIndividual i) { queens++; }
        @Override public int getQueenCount() { return queens + modern().queens(); }

        @Override
        public void registerPrincess(IIndividual i) {
            synchronized (this) {
                princesses++;
            }
            registerBirth(i);
        }

        @Override public int getPrincessCount() { return princesses + modern().princesses(); }

        @Override
        public void registerDrone(IIndividual i) {
            synchronized (this) {
                drones++;
            }
            registerBirth(i);
        }

        @Override public int getDroneCount() { return drones + modern().drones(); }

        @Override
        public synchronized void encodeToNBT(NBTTagCompound nbt) {
            nbt.setInteger("QueensTotal", queens);
            nbt.setInteger("PrincessesTotal", princesses);
            nbt.setInteger("DronesTotal", drones);
            if (modeName != null && !modeName.isEmpty()) nbt.setString("BMS", modeName);
            nbt.setString("TYPE", BeeRoot.UID);
            write(nbt, species, "SpeciesCount", "SD");
            write(nbt, mutations, "MutationsCount", "MD");
            write(nbt, researched, "ResearchedCount", "RD");
        }

        @Override
        public synchronized void decodeFromNBT(NBTTagCompound nbt) {
            queens = nbt.getInteger("QueensTotal");
            princesses = nbt.getInteger("PrincessesTotal");
            drones = nbt.getInteger("DronesTotal");
            if (nbt.hasKey("BMS")) modeName = nbt.getString("BMS");
            read(nbt, species, "SpeciesCount", "SD");
            read(nbt, mutations, "MutationsCount", "MD");
            read(nbt, researched, "ResearchedCount", "RD");
        }

        private static void write(NBTTagCompound nbt, Set<String> ids, String count, String key) {
            nbt.setInteger(count, ids.size());
            int i = 0;
            for (String id : ids) nbt.setString(key + i++, id);
        }

        private static void read(NBTTagCompound nbt, Set<String> into, String count, String key) {
            for (int i = 0, n = nbt.getInteger(count); i < n; i++) {
                String id = nbt.getString(key + i);
                if (!id.isEmpty()) into.add(id);
            }
        }
    }

    // ---- beekeeping modes (Forestry 4.x BeekeepingMode presets; modern Forestry does the real work) ----

    public static final class Mode extends IBeekeepingModeBase {
        static final String[][] FORESTRY_MODES = {{"EASY"}, {"NORMAL"}, {"HARD"}, {"HARDCORE"}, {"INSANE"}};
        private static final IBeeModifier NEUTRAL = new DefaultBeeModifier();
        final String name;

        Mode(String name) {
            this.name = name;
        }

        @Override public String getName() { return name; }
        @Override public ArrayList getDescription() { return new ArrayList(List.of("beemode." + name.toLowerCase(Locale.ENGLISH) + ".desc")); }
        @Override public float getWearModifier() { return 1.0f; }
        @Override public int getFinalFertility(IBee queen, World world, int x, int y, int z) { return queen.getGenome().getFertility(); }
        @Override public boolean isFatigued(IBee queen, IBeeHousing housing) { return false; }
        @Override public boolean isOverworked(IBee queen, IBeeHousing housing) { return false; }
        @Override public boolean isDegenerating(IBee queen, IBee offspring, IBeeHousing housing) { return false; }
        @Override public boolean isNaturalOffspring(IBee princess) { return princess.isNatural(); }
        @Override public boolean mayMultiplyPrincess(IBee princess) { return false; }
        @Override public IBeeModifier getBeeModifier() { return NEUTRAL; }
    }
}
