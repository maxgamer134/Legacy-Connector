package org.kylebeep.legacyconnector.compat.forestry.genetics;

import forestry.api.IForestryApi;
import forestry.api.apiculture.ForestryActivityTypes;
import forestry.api.apiculture.ForestryBeeEffects;
import forestry.api.apiculture.ForestryBeeSpecies;
import forestry.api.apiculture.genetics.IBeeSpecies;
import forestry.api.apiculture.genetics.IBeeSpeciesType;
import forestry.api.core.ToleranceType;
import forestry.api.core.genetics.ForestrySpeciesTypes;
import forestry.api.core.genetics.IGenome;
import forestry.api.core.genetics.alleles.Allele;
import forestry.api.core.genetics.alleles.AllelePair;
import forestry.api.core.genetics.alleles.BeeChromosomes;
import forestry.api.core.genetics.alleles.IChromosome;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.forestry.api.apiculture.EnumBeeChromosome;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeEffect;
import legacyconnector.v1_7_10.forestry.api.apiculture.IAlleleBeeSpecies;
import legacyconnector.v1_7_10.forestry.api.apiculture.IBee;
import legacyconnector.v1_7_10.forestry.api.genetics.EnumTolerance;
import legacyconnector.v1_7_10.forestry.api.genetics.IAllele;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleArea;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleBoolean;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleFloat;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleFlowers;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleInteger;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleSpecies;
import legacyconnector.v1_7_10.forestry.api.genetics.IAlleleTolerance;
import legacyconnector.v1_7_10.forestry.api.genetics.IChromosomeType;
import legacyconnector.v1_7_10.forestry.api.genetics.IClassification;
import legacyconnector.v1_7_10.forestry.api.genetics.IFlowerProvider;
import legacyconnector.v1_7_10.forestry.api.genetics.IMutation;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.Vec3i;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * Conversions between the legacy Forestry 4.x genetics and modern Forestry's: chromosome by chromosome (value alleles by value, species, effects
 * and flower types by id), whole individuals, and the legacy aliases of modern species and effects ({@code forestry.speciesForest} is
 * {@code forestry:forest}, {@code forestry.effectAggressive} is {@code forestry:bee_effect_aggressive}).
 */
@SuppressWarnings({"rawtypes", "unchecked"})
public final class ModernGenomes {
    private ModernGenomes() {}

    private static final Map<String, IAllele> VALUE_ALLELES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, IAlleleBeeSpecies> ALIAS_SPECIES = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, IAlleleBeeEffect> ALIAS_EFFECTS = new ConcurrentHashMap<>();
    private static volatile Map<ResourceLocation, IAlleleBeeSpecies> legacyById = Map.of();
    private static volatile int legacyByIdSize = -1;

    // ---- chromosomes ----

    /** The modern chromosome a legacy one maps to; null for {@code HUMIDITY} (unused since Forestry 4.x). */
    public static IChromosome<?> modern(EnumBeeChromosome c) {
        return switch (c) {
            case SPECIES -> BeeChromosomes.SPECIES;
            case SPEED -> BeeChromosomes.SPEED;
            case LIFESPAN -> BeeChromosomes.LIFESPAN;
            case FERTILITY -> BeeChromosomes.FERTILITY;
            case TEMPERATURE_TOLERANCE -> BeeChromosomes.TEMPERATURE_TOLERANCE;
            case NOCTURNAL -> BeeChromosomes.ACTIVITY;
            case HUMIDITY -> null;
            case HUMIDITY_TOLERANCE -> BeeChromosomes.HUMIDITY_TOLERANCE;
            case TOLERANT_FLYER -> BeeChromosomes.TOLERATES_RAIN;
            case CAVE_DWELLING -> BeeChromosomes.CAVE_DWELLING;
            case FLOWER_PROVIDER -> BeeChromosomes.FLOWER_TYPE;
            case FLOWERING -> BeeChromosomes.POLLINATION;
            case TERRITORY -> BeeChromosomes.TERRITORY;
            case EFFECT -> BeeChromosomes.EFFECT;
        };
    }

    /** The modern value of a legacy allele on this chromosome, or null if it has none. */
    public static Object modernValue(EnumBeeChromosome c, IAllele a) {
        if (a == null) return null;
        return switch (c) {
            case SPECIES -> a instanceof IAlleleBeeSpecies ? speciesId(a) : null;
            case SPEED -> a instanceof IAlleleFloat f ? f.getValue() : null;
            case LIFESPAN, FERTILITY, FLOWERING -> a instanceof IAlleleInteger i ? i.getValue() : null;
            case TEMPERATURE_TOLERANCE, HUMIDITY_TOLERANCE -> a instanceof IAlleleTolerance t ? tolerance(t.getValue()) : null;
            // Forestry 4.x: the nocturnal gene lets a bee work at night as well as by day
            case NOCTURNAL -> a instanceof IAlleleBoolean b ? (b.getValue() ? ForestryActivityTypes.CATHEMERAL : ForestryActivityTypes.DIURNAL) : null;
            case TOLERANT_FLYER, CAVE_DWELLING -> a instanceof IAlleleBoolean b ? b.getValue() : null;
            case FLOWER_PROVIDER -> a instanceof IAlleleFlowers f ? flowerTypeId(f.getProvider()) : null;
            case TERRITORY -> a instanceof IAlleleArea t && t.getValue().length >= 3 ? territory(t.getValue()[0], t.getValue()[1], t.getValue()[2]) : null;
            case EFFECT -> a instanceof IAlleleBeeEffect ? effectId(a) : null;
            case HUMIDITY -> null;
        };
    }

    /**
     * A territory in which bees can find a flower. Forestry 4 looked for flowers in three times the territory, Forestry CE looks in the territory itself, and in
     * one of a single block it looks at nothing but the housing: those bees would never work.
     */
    public static Vec3i territory(int x, int y, int z) {
        return new Vec3i(x > 0 ? Math.max(3, x) : x, y > 0 ? Math.max(3, y) : y, z > 0 ? Math.max(3, z) : z);
    }

    public static ToleranceType tolerance(EnumTolerance t) {
        try {
            return ToleranceType.valueOf(t.name());
        } catch (RuntimeException e) {
            return ToleranceType.NONE;
        }
    }

    /** The legacy allele for a modern allele on this chromosome: a registered one with the same value (and dominance), else a new one. */
    public static IAllele legacy(EnumBeeChromosome c, Allele<?> a) {
        if (a == null) return null;
        Object v = a.value();
        switch (c) {
            case SPECIES:
                return speciesFor((ResourceLocation) v);
            case EFFECT:
                return effectFor((ResourceLocation) v);
            case FLOWER_PROVIDER:
                return flowersFor((ResourceLocation) v, a.dominant());
            case NOCTURNAL: {
                ResourceLocation id = (ResourceLocation) v;
                boolean always = !ForestryActivityTypes.DIURNAL.equals(id) && !ForestryActivityTypes.NOCTURNAL.equals(id)
                        && !ForestryActivityTypes.CREPUSCULAR.equals(id);
                return valueAllele(c, always, a.dominant());
            }
            case TEMPERATURE_TOLERANCE:
            case HUMIDITY_TOLERANCE:
                return valueAllele(c, v, a.dominant());
            default:
                return valueAllele(c, v, a.dominant());
        }
    }

    private static IAllele valueAllele(EnumBeeChromosome c, Object modernValue, boolean dominant) {
        String key = c.name() + '|' + modernValue + '|' + dominant;
        IAllele cached = VALUE_ALLELES.get(key);
        if (cached != null) return cached;
        AlleleRegistry reg = LegacyAlleles.registry();
        Object want = modernValue;
        IAllele found = reg.find(c, x -> matches(c, x, want) && x.isDominant() == dominant);
        if (found == null) found = reg.find(c, x -> matches(c, x, want));
        if (found == null) found = create(c, modernValue, dominant);
        if (found != null) VALUE_ALLELES.put(key, found);
        return found;
    }

    private static boolean matches(EnumBeeChromosome c, IAllele x, Object want) {
        if (c == EnumBeeChromosome.NOCTURNAL) return x instanceof IAlleleBoolean b && Boolean.valueOf(b.getValue()).equals(want);
        Object have = modernValue(c, x);
        if (have instanceof Float f && want instanceof Float g) return Math.abs(f - g) < 1.0e-4f;
        return have != null && have.equals(want);
    }

    private static IAllele create(EnumBeeChromosome c, Object v, boolean dominant) {
        String name = String.valueOf(v).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_");
        IAllele a = switch (c) {
            case SPEED -> new LegacyAlleles.FloatAllele("legacyconnector", c.getName(), name, (Float) v, dominant);
            case LIFESPAN, FERTILITY, FLOWERING -> new LegacyAlleles.IntAllele("legacyconnector", c.getName(), name, (Integer) v, dominant);
            case TOLERANT_FLYER, CAVE_DWELLING, NOCTURNAL -> new LegacyAlleles.BoolAllele("legacyconnector", c.getName() + (dominant ? "D" : ""), (Boolean) v, dominant);
            case TEMPERATURE_TOLERANCE, HUMIDITY_TOLERANCE -> new LegacyAlleles.ToleranceAllele("legacyconnector", "tolerance" + (dominant ? "D" : ""), name,
                    EnumTolerance.valueOf(((ToleranceType) v).name()), dominant);
            case TERRITORY -> {
                Vec3i t = (Vec3i) v;
                yield new LegacyAlleles.AreaAllele("legacyconnector", "territory", t.getX() + "x" + t.getY() + "x" + t.getZ() + (dominant ? "d" : ""),
                        new int[] {t.getX(), t.getY(), t.getZ()}, dominant);
            }
            default -> null;
        };
        if (a != null) LegacyAlleles.registry().registerAllele(a, new IChromosomeType[] {c});
        return a;
    }

    // ---- species ----

    /** The modern species id of a legacy species allele (an alias's own id, or the id its generated data uses). */
    public static ResourceLocation speciesId(IAllele a) {
        if (a instanceof BeeSpecies b) return b.modernId();
        return SpeciesData.idFor(a.getUID(), "");
    }

    /** The legacy species for a modern species id: the legacy species that generated it, else an alias of the modern one. */
    public static IAlleleBeeSpecies speciesFor(ResourceLocation id) {
        if (id == null) return null;
        IAlleleBeeSpecies alias = ALIAS_SPECIES.get(id);
        if (alias != null) return alias;
        Map<ResourceLocation, IAlleleBeeSpecies> byId = legacyById();
        IAlleleBeeSpecies own = byId.get(id);
        return own != null ? own : aliasSpecies(id, legacyUid(id, "species"));
    }

    private static Map<ResourceLocation, IAlleleBeeSpecies> legacyById() {
        AlleleRegistry reg = LegacyAlleles.registry();
        java.util.Collection<IAllele> all = reg.getRegisteredAlleles(EnumBeeChromosome.SPECIES);
        if (all.size() == legacyByIdSize) return legacyById;
        Map<ResourceLocation, IAlleleBeeSpecies> m = new HashMap<>();
        for (IAllele a : all) {
            if (a instanceof IAlleleBeeSpecies s && !(a instanceof BeeSpecies b && b.isAlias())) m.putIfAbsent(speciesId(a), s);
        }
        legacyById = m;
        legacyByIdSize = all.size();
        return m;
    }

    /** {@code forestry:forest} becomes {@code forestry.speciesForest}; other namespaces keep theirs ({@code magicbees.speciesMystical}). */
    static String legacyUid(ResourceLocation id, String category) {
        StringBuilder sb = new StringBuilder();
        for (String part : id.getPath().split("_")) sb.append(LegacyAlleles.capitalize(part));
        return id.getNamespace() + "." + category + sb;
    }

    static synchronized IAlleleBeeSpecies aliasSpecies(ResourceLocation id, String uid) {
        IAlleleBeeSpecies known = ALIAS_SPECIES.get(id);
        if (known != null) return known;
        IAllele registered = LegacyAlleles.registry().getRegisteredAlleles().get(uid) instanceof IAllele a ? a : null;
        if (registered instanceof IAlleleBeeSpecies s) {
            ALIAS_SPECIES.put(id, s);
            return s;
        }
        AliasSpecies alias = new AliasSpecies(uid, id);
        ALIAS_SPECIES.put(id, alias);
        LegacyAlleles.registry().registerAllele(alias, new IChromosomeType[] {EnumBeeChromosome.SPECIES});
        return alias;
    }

    /** Legacy alias of a modern species: what modern data says about it once loaded, Forestry 4.x defaults before. */
    static final class AliasSpecies extends BeeSpecies {
        AliasSpecies(String uid, ResourceLocation id) {
            super(uid, true, "Sengir", "for.bees.species." + id.getPath(), null, null, id.getPath(), 0xffdc16, 0xffffff);
            this.modernId = id;
        }

        IBeeSpecies modern() {
            IBeeSpeciesType t = type();
            return t == null ? null : t.getSpeciesSafe(modernId);
        }

        @Override
        public String getName() {
            IBeeSpecies m = modern();
            return m != null ? m.getDisplayName().getString() : super.getName();
        }

        @Override public boolean isDominant() { IBeeSpecies m = modern(); return m == null ? super.isDominant() : m.isDominant(); }
        @Override public boolean hasEffect() { IBeeSpecies m = modern(); return m != null && m.hasGlint(); }
        @Override public boolean isSecret() { IBeeSpecies m = modern(); return m != null && m.isSecret(); }
        @Override public String getBinomial() { IBeeSpecies m = modern(); return m == null ? super.getBinomial() : m.getBinomial(); }
        @Override public String getAuthority() { IBeeSpecies m = modern(); return m == null ? super.getAuthority() : m.getAuthority(); }
        @Override public int getComplexity() { IBeeSpecies m = modern(); return m == null ? super.getComplexity() : m.getComplexity(); }

        @Override
        public legacyconnector.v1_7_10.forestry.api.core.EnumTemperature getTemperature() {
            IBeeSpecies m = modern();
            return m == null ? super.getTemperature() : legacyconnector.v1_7_10.forestry.api.core.EnumTemperature.valueOf(m.getTemperature().name());
        }

        @Override
        public legacyconnector.v1_7_10.forestry.api.core.EnumHumidity getHumidity() {
            IBeeSpecies m = modern();
            return m == null ? super.getHumidity() : legacyconnector.v1_7_10.forestry.api.core.EnumHumidity.valueOf(m.getHumidity().name());
        }

        @Override
        public int getIconColour(int pass) {
            IBeeSpecies m = modern();
            if (m == null) return super.getIconColour(pass);
            return pass == 0 ? m.getOutline() : pass == 1 ? m.getBody() : m.getStripes();
        }

        @Override
        public Map getProductChances() {
            IBeeSpecies m = modern();
            return m == null ? super.getProductChances() : products(m.getProducts());
        }

        @Override
        public Map getSpecialtyChances() {
            IBeeSpecies m = modern();
            return m == null ? super.getSpecialtyChances() : products(m.getSpecialties());
        }

        @Override
        public IClassification getBranch() {
            IBeeSpecies m = modern();
            return m == null ? null : genus(m.getGenusName());
        }
    }

    static Map<ItemStack, Float> products(List<forestry.api.core.IProduct> list) {
        Map<ItemStack, Float> out = new LinkedHashMap<>();
        for (forestry.api.core.IProduct p : list) {
            ItemStack s = ItemStack.mcc$wrap(p.createStack());
            if (s != null) out.put(s, p.chance());
        }
        return out;
    }

    /** The legacy classification of a modern genus ({@code genus.apis}), made the first time it is asked for. */
    static synchronized IClassification genus(String name) {
        if (name == null) return null;
        AlleleRegistry reg = LegacyAlleles.registry();
        IClassification c = reg.getClassification("genus." + name);
        if (c != null) return c;
        c = reg.createAndRegisterClassification(IClassification.EnumClassLevel.GENUS, name, LegacyAlleles.capitalize(name));
        IClassification family = reg.getClassification("family.apidae");
        if (family != null) family.addMemberGroup(c);
        return c;
    }

    // ---- effects ----

    public static ResourceLocation effectId(IAllele a) {
        if (a instanceof Effects.Alias alias) return alias.modern;
        return SpeciesData.effectId(a.getUID());
    }

    public static IAlleleBeeEffect effectFor(ResourceLocation id) {
        if (id == null) return null;
        IAlleleBeeEffect alias = ALIAS_EFFECTS.get(id);
        if (alias != null) return alias;
        for (IAllele a : (java.util.Collection<IAllele>) LegacyAlleles.registry().getRegisteredAlleles(EnumBeeChromosome.EFFECT)) {
            if (a instanceof IAlleleBeeEffect e && !(a instanceof Effects.Alias) && id.equals(SpeciesData.effectId(a.getUID()))) return e;
        }
        String path = id.getPath().startsWith("bee_effect_") ? id.getPath().substring("bee_effect_".length()) : id.getPath();
        return aliasEffect(id, legacyUid(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path), "effect"));
    }

    static synchronized IAlleleBeeEffect aliasEffect(ResourceLocation id, String uid) {
        IAlleleBeeEffect known = ALIAS_EFFECTS.get(id);
        if (known != null) return known;
        Effects.Alias alias = new Effects.Alias(uid, id);
        ALIAS_EFFECTS.put(id, alias);
        LegacyAlleles.registry().registerAllele(alias, new IChromosomeType[] {EnumBeeChromosome.EFFECT});
        return alias;
    }

    // ---- flowers ----

    public static ResourceLocation flowerTypeId(IFlowerProvider p) {
        if (p == null) return forestry.api.apiculture.ForestryFlowerTypes.VANILLA;
        String type = p.getFlowerType();
        String builtin = type == null ? null : FlowerProviders.BUILTIN_TYPES.get(type);
        return builtin != null ? ResourceLocation.parse(builtin) : SpeciesData.flowerTypeId(type);
    }

    private static IAllele flowersFor(ResourceLocation id, boolean dominant) {
        AlleleRegistry reg = LegacyAlleles.registry();
        IAllele found = reg.find(EnumBeeChromosome.FLOWER_PROVIDER, x -> x instanceof IAlleleFlowers f && id.equals(flowerTypeId(f.getProvider())) && x.isDominant() == dominant);
        if (found == null) found = reg.find(EnumBeeChromosome.FLOWER_PROVIDER, x -> x instanceof IAlleleFlowers f && id.equals(flowerTypeId(f.getProvider())));
        if (found != null) return found;
        // a modern flower type the legacy registry has never seen: an allele whose provider asks the modern type
        String name = id.getNamespace() + ":" + id.getPath();
        IAllele a = new LegacyAlleles.FlowersAllele("legacyconnector", "flowers", id.getNamespace() + "_" + id.getPath(),
                new FlowerProviders.Builtin(name, "for.flowers." + id.getPath()), dominant);
        reg.registerAllele(a, new IChromosomeType[] {EnumBeeChromosome.FLOWER_PROVIDER});
        return a;
    }

    public static boolean modernFlowerAccepts(String modernType, World world, int x, int y, int z) {
        var type = IForestryApi.INSTANCE.getFlowerTypeManager().getFlowerTypeSafe(ResourceLocation.tryParse(modernType));
        Level level = world == null ? null : world.mcc$levelObject();
        return type != null && level != null && type.isAcceptableFlower(level, new BlockPos(x, y, z));
    }

    public static boolean modernFlowerPlant(String modernType, World world, int x, int y, int z) {
        var type = IForestryApi.INSTANCE.getFlowerTypeManager().getFlowerTypeSafe(ResourceLocation.tryParse(modernType));
        Level level = world == null ? null : world.mcc$levelObject();
        return type != null && level != null && type.plantRandomFlower(level, new BlockPos(x, y, z), List.of());
    }

    // ---- individuals ----

    public static IBeeSpeciesType type() {
        try {
            return IForestryApi.INSTANCE.getGeneticManager().getSpeciesType(ForestrySpeciesTypes.BEE, IBeeSpeciesType.class);
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The modern allele pairs of a legacy genome, completed with the modern species' defaults for chromosomes the legacy one leaves out. */
    public static Map<IChromosome<?>, AllelePair<?>> pairs(legacyconnector.v1_7_10.forestry.api.genetics.IGenome genome, IBeeSpecies species) {
        Map<IChromosome<?>, AllelePair<?>> out = new LinkedHashMap<>(species.getDefaultGenome().getChromosomes());
        for (EnumBeeChromosome c : EnumBeeChromosome.VALUES) {
            IChromosome<?> mc = modern(c);
            if (mc == null || c == EnumBeeChromosome.SPECIES) continue;
            Object a = modernValue(c, genome.getActiveAllele(c)), b = modernValue(c, genome.getInactiveAllele(c));
            if (a == null) continue;
            if (b == null) b = a;
            IAllele la = genome.getActiveAllele(c), lb = genome.getInactiveAllele(c);
            out.put(mc, AllelePair.create(Allele.of(a, la.isDominant()), Allele.of(b, lb == null ? la.isDominant() : lb.isDominant())));
        }
        IAllele active = genome.getActiveAllele(EnumBeeChromosome.SPECIES), inactive = genome.getInactiveAllele(EnumBeeChromosome.SPECIES);
        ResourceLocation second = inactive == null ? species.id() : speciesId(inactive);
        IBeeSpeciesType t = species.getType();
        if (t.getSpeciesSafe(second) == null) second = species.id();
        out.put(BeeChromosomes.SPECIES, AllelePair.create(Allele.of(species.id(), active != null && active.isDominant()),
                Allele.of(second, inactive != null && inactive.isDominant())));
        return out;
    }

    private static IBeeSpecies speciesOf(legacyconnector.v1_7_10.forestry.api.genetics.IGenome genome, IBeeSpeciesType t) {
        IAllele active = genome == null ? null : genome.getActiveAllele(EnumBeeChromosome.SPECIES);
        IBeeSpecies s = active == null ? null : t.getSpeciesSafe(speciesId(active));
        return s != null ? s : t.getDefaultSpecies();
    }

    public static IGenome toModernGenome(legacyconnector.v1_7_10.forestry.api.genetics.IGenome genome) {
        IBeeSpeciesType t = type();
        IBeeSpecies s = speciesOf(genome, t);
        return s.createIndividualFromPairs(pairs(genome, s)).getGenome();
    }

    public static forestry.api.apiculture.genetics.IBee toModern(IBee legacy) {
        IBeeSpeciesType t = type();
        IBeeSpecies s = speciesOf(legacy.getGenome(), t);
        forestry.api.apiculture.genetics.IBee bee = s.createIndividualFromPairs(pairs(legacy.getGenome(), s));
        if (legacy.getMate() != null) bee.setMate(toModernGenome(legacy.getMate()));
        bee.setHealth(Math.max(0, Math.min(legacy.getHealth(), bee.getMaxHealth())));
        if (legacy.isAnalyzed()) bee.analyze();
        bee.setPristine(legacy.isNatural());
        return bee;
    }

    public static Genome toLegacyGenome(IGenome g) {
        legacyconnector.v1_7_10.forestry.api.genetics.IChromosome[] out = new legacyconnector.v1_7_10.forestry.api.genetics.IChromosome[EnumBeeChromosome.VALUES.length];
        for (EnumBeeChromosome c : EnumBeeChromosome.VALUES) {
            IChromosome<?> mc = modern(c);
            if (mc == null || !g.getKaryotype().contains(mc)) continue;
            AllelePair<?> p = g.getAllelePair(mc);
            IAllele a = legacy(c, p.active()), b = legacy(c, p.inactive());
            if (a != null) out[c.ordinal()] = new Genome.Chromosome(a, b);
        }
        return new Genome(out);
    }

    public static Bee toLegacy(forestry.api.apiculture.genetics.IBee m) {
        Bee b = new Bee(toLegacyGenome(m.getGenome()), m.getMateOptional().map(ModernGenomes::toLegacyGenome).orElse(null));
        b.health = m.getHealth();
        b.maxHealth = m.getMaxHealth();
        b.generation = m.getGeneration();
        b.natural = m.isPristine();
        b.analyzed = m.isAnalyzed();
        return b;
    }

    /** The legacy bee in a modern bee stack, or null if the stack holds none. */
    public static Bee fromStack(ItemStack stack) {
        if (stack == null) return null;
        var modern = forestry.api.core.genetics.capability.IIndividualHandlerItem.getIndividual(stack.mcc$modern());
        return modern instanceof forestry.api.apiculture.genetics.IBee bee ? toLegacy(bee) : null;
    }

    public static List suitableBiomes(IBee bee) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) return new ArrayList<>();
        Registry<Biome> biomes = server.registryAccess().registryOrThrow(Registries.BIOME);
        List out = new ArrayList<>();
        for (Holder.Reference<Biome> h : toModern(bee).getSuitableBiomes(biomes)) {
            var legacy = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyBiomes.byModernId(h.key().location());
            if (legacy != null) out.add(legacy);
        }
        return out;
    }

    // ---- research notes (modern Forestry has them for mutations only) ----

    static ItemStack mutationNote(com.mojang.authlib.GameProfile researcher, IMutation mutation) {
        return Notes.of(researcher, mutation);
    }

    /** Apart from the rest: checking this code loads Forestry's species classes, and {@link #speciesId} is used at starts without that mod. */
    private static final class Notes {
        static ItemStack of(com.mojang.authlib.GameProfile researcher, IMutation mutation) {
            IBeeSpeciesType t = type();
            if (t == null || mutation == null || mutation.getTemplate() == null || mutation.getTemplate().length == 0) return null;
            IBeeSpecies first = species(t, mutation.getAllele0()), second = species(t, mutation.getAllele1()), result = species(t, mutation.getTemplate()[0]);
            if (first == null || second == null || result == null) return null;
            for (var m : t.getMutations().getCombinations(first, second)) {
                if (m.getResult() == result) return ItemStack.mcc$wrap(m.getMutationNote(researcher));
            }
            return null;
        }

        private static IBeeSpecies species(IBeeSpeciesType t, IAllele a) {
            return a instanceof IAlleleBeeSpecies ? t.getSpeciesSafe(speciesId(a)) : null;
        }
    }

    static ItemStack speciesNote(com.mojang.authlib.GameProfile researcher, IAlleleSpecies species) {
        return null;
    }

    // ---- aliases ----

    /** A uid the registry does not know: an alias of a modern species or effect if the uid names one. */
    static IAllele aliasAllele(String uid) {
        int dot = uid.indexOf('.');
        if (dot <= 0) return null;
        String ns = uid.substring(0, dot).toLowerCase(Locale.ROOT), rest = uid.substring(dot + 1);
        if (rest.startsWith("species") && rest.length() > 7) {
            ResourceLocation id = ResourceLocation.tryBuild(ns, snake(rest.substring(7)));
            return id != null && MODERN_SPECIES.containsKey(id) ? aliasSpecies(id, uid) : null;
        }
        if (rest.startsWith("effect") && rest.length() > 6) {
            String name = snake(rest.substring(6));
            ResourceLocation id = EFFECT_RENAMES.containsKey(name) ? EFFECT_RENAMES.get(name) : ResourceLocation.tryBuild(ns, "bee_effect_" + name);
            return id != null && MODERN_EFFECTS.containsKey(id) ? aliasEffect(id, uid) : null;
        }
        return null;
    }

    /** {@code effectFestiveEaster} is modern {@code bee_effect_easter}. */
    private static final Map<String, ResourceLocation> EFFECT_RENAMES = Map.of("festive_easter", ForestryBeeEffects.EASTER);

    static final Map<ResourceLocation, String> MODERN_SPECIES = constants(ForestryBeeSpecies.class);
    static final Map<ResourceLocation, String> MODERN_EFFECTS = constants(ForestryBeeEffects.class);

    private static Map<ResourceLocation, String> constants(Class<?> holder) {
        Map<ResourceLocation, String> out = new LinkedHashMap<>();
        for (Field f : holder.getFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || f.getType() != ResourceLocation.class) continue;
            try {
                out.put((ResourceLocation) f.get(null), f.getName());
            } catch (IllegalAccessException ignored) {
                // public constants only
            }
        }
        return out;
    }

    /** Registers the legacy aliases of every species and effect modern Forestry defines, so legacy code that lists alleles sees them. */
    public static void registerAliases() {
        for (ResourceLocation id : MODERN_SPECIES.keySet()) aliasSpecies(id, legacyUid(id, "species"));
        for (ResourceLocation id : MODERN_EFFECTS.keySet()) {
            String path = id.getPath().startsWith("bee_effect_") ? id.getPath().substring(11) : id.getPath();
            aliasEffect(id, legacyUid(ResourceLocation.fromNamespaceAndPath(id.getNamespace(), path), "effect"));
        }
        LegacyAlleles.registry().registerDeprecatedAlleleReplacement("forestry.effectFestiveEaster", aliasEffect(ForestryBeeEffects.EASTER, "forestry.effectEaster"));
    }

    static String snake(String camel) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < camel.length(); i++) {
            char ch = camel.charAt(i);
            if (Character.isUpperCase(ch) && i > 0 && camel.charAt(i - 1) != '_') sb.append('_');
            sb.append(Character.toLowerCase(ch));
        }
        return sb.toString().replaceAll("[^a-z0-9_./-]", "_");
    }
}
