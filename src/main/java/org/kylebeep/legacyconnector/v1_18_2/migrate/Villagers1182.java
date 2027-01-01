package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.common.collect.ImmutableSet;
import java.util.Set;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.npc.VillagerProfession;

/**
 * Minecraft 1.18.2's point of interest types and villager professions (forward stage B): {@code PoiType.BUTCHER} and the others were the
 * types themselves (1.19: keys in {@code PoiTypes}), a type had a name, and a profession named its one job site type (1.19: predicates over
 * holders).
 */
public final class Villagers1182 {
    private Villagers1182() {}

    /** {@code PoiType.X} read as 1.19's {@code PoiTypes.X} key: the registered vanilla type. */
    public static PoiType poiType(ResourceKey<PoiType> key) {
        return BuiltInRegistries.POINT_OF_INTEREST_TYPE.getOrThrow(key);
    }

    /** {@code PoiType.getBlockStates(block)} (private static in 1.18.2, on {@code PoiTypes} from 1.19): every state of the block. */
    public static Set<net.minecraft.world.level.block.state.BlockState> blockStates(net.minecraft.world.level.block.Block block) {
        return com.google.common.collect.ImmutableSet.copyOf(block.getStateDefinition().getPossibleStates());
    }

    /**
     * The 1.16-1.18 predicate a point type was made with ({@code PoiType.getPredicate()}): which point types a villager whose profession works at this
     * type takes and keeps as its job site (1.16's FindJobTask, GatherPOITask and SwitchVillagerJobTask asked the profession's job type for it; 1.19
     * moved it to the profession's job site predicates, {@link #jobSite}). Kept by identity, never by the record's value equality.
     */
    private static final java.util.Map<PoiType, java.util.function.Predicate<PoiType>> PREDICATES = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** The names mods gave their types: {@code getName()} and {@code toString()} answered it before the type was registered, and mods register by it. */
    private static final java.util.Map<PoiType, String> NAMES = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** After a type is made, also by a subclass's {@code super(name, ...)} call (the loader's post hook). */
    public static void keepName(Object type, Object name) {
        if (type instanceof PoiType poi && name instanceof String s) NAMES.put(poi, s);
    }

    /** {@link #keepName} and {@link #keepPredicate} after one {@code super(name, states, maxTickets, predicate, validRange)} call. */
    public static void keepNamed(Object type, Object name, Object predicate) {
        keepName(type, name);
        keepPredicate(type, predicate);
    }

    /** The name a mod gave this type, or null. */
    static String givenName(PoiType type) {
        return NAMES.get(type);
    }

    /**
     * A point type with the name it was made with. Until 1.18.2 the type kept that name and {@code toString()} answered it, and mods register the type under
     * it ({@code new ResourceLocation(type.toString())}); 1.19 made the type a record, which answers its states instead. A class of its own and not only the
     * call row ({@link #name}), so that the text is right where the type goes through {@code String.valueOf} or a string builder too.
     */
    private static final class Named extends PoiType {
        private final String name;

        Named(String name, Set<net.minecraft.world.level.block.state.BlockState> states, int maxTickets, int validRange) {
            super(states, maxTickets, validRange);
            this.name = name;
        }

        @Override
        public String toString() {
            return name;
        }
    }

    /** {@code type.toString()} (1.14 to 1.18.2: its name): a mod's own answer or the name it was made with; for the game's types, the path they are registered under. */
    public static String name(PoiType type) {
        if (type == null) return Members1182.poiName(null);
        if (type.getClass() != PoiType.class) {
            String own = type.toString();
            if (type instanceof Named || !own.startsWith(PoiType.class.getSimpleName() + "[")) return own;
        }
        String given = givenName(type);   // a mod's subclass that answers nothing of its own
        if (given != null) return given;
        net.minecraft.resources.ResourceLocation id = BuiltInRegistries.POINT_OF_INTEREST_TYPE.getKey(type);
        return id == null ? type.toString() : id.getPath();
    }

    /** {@code new PoiType(name, states, maxTickets, validRange)}: the record of the states, tickets and range with its name; the type takes only itself. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static PoiType newPoiType(String name, Set states, int maxTickets, int validRange) {
        PoiType type = new Named(name, states, maxTickets, validRange);
        keepName(type, name);
        return type;
    }

    /** {@code new PoiType(name, states, maxTickets, predicate, validRange)}: the record of the states, tickets and range, its predicate kept beside it. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static PoiType newPoiType(String name, Set states, int maxTickets, java.util.function.Predicate predicate, int validRange) {
        PoiType type = new Named(name, states, maxTickets, validRange);
        keepNamed(type, name, predicate);
        return type;
    }

    /**
     * After a point type subclass's {@code super(name, states, maxTickets, predicate, validRange)} call (the loader's post hook): the predicate it passed,
     * kept against the new object as {@link #newPoiType} keeps a constructed type's. Library types go as {@code Object} (the hook's descriptor).
     */
    @SuppressWarnings("unchecked")
    public static void keepPredicate(Object type, Object predicate) {
        if (type instanceof PoiType poi && predicate != null) PREDICATES.put(poi, (java.util.function.Predicate<PoiType>) predicate);
    }

    /** {@code type.getPredicate()}: a mod subclass's own override ({@link LegacyPoiPredicate}), else the predicate it was made with. */
    public static java.util.function.Predicate<PoiType> predicate(PoiType type) {
        if ((Object) type instanceof LegacyPoiPredicate own) return own.getPredicate();
        return predicateDefault(type);
    }

    /** {@code super.getPredicate()} inside an override: the predicate the type was made with, else the type itself (1.16's four-argument types). */
    public static java.util.function.Predicate<PoiType> predicateDefault(PoiType type) {
        // UNEMPLOYED / NITWIT (null here, PoiTypes1182.none): no job site matches
        if (type == null) return other -> false;
        java.util.function.Predicate<PoiType> made = PREDICATES.get(type);
        return made != null ? made : other -> other == type;
    }

    /**
     * {@code new VillagerProfession(name, jobSite, requestedItems, secondaryPoi, workSound)}: the job site type is matched by the holder's value
     * (the type object the mod registered, or a vanilla one); a profession without a job site ({@code PoiType.UNEMPLOYED}, null here) takes none.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static VillagerProfession newProfession(String name, PoiType jobSite, ImmutableSet requestedItems, ImmutableSet secondaryPoi, SoundEvent workSound) {
        java.util.function.Predicate<Holder<PoiType>> site = jobSite(jobSite);
        return new VillagerProfession(name, site, site, requestedItems, secondaryPoi, workSound);
    }

    /**
     * A 1.16-1.18 profession's one job site type as 1.19's predicate over holders (a mod subclass's super call takes it too): the holders whose type the
     * job site type's own predicate accepts ({@link #predicate}: the type itself unless it was made with another), asked each time as 1.16's tasks
     * asked it; none for null.
     */
    public static java.util.function.Predicate<Holder<PoiType>> jobSite(PoiType jobSite) {
        return jobSite == null ? holder -> false : holder -> predicate(jobSite).test(holder.value());
    }

    /** {@code profession.getJobPoiType()} (1.19: predicates over holders): the first registered type the profession's job site predicate holds, null for none. */
    public static PoiType jobPoiType(VillagerProfession profession) {
        return firstHeld(profession.heldJobSite());
    }

    /**
     * {@code super.getJobPoiType()} inside a mod subclass's override (which answers {@code heldJobSite()} through the bridge): the type the record's own
     * predicate, the one the subclass's super call passed, holds.
     */
    public static PoiType jobPoiTypeDefault(VillagerProfession profession) {
        try {
            @SuppressWarnings("unchecked")
            java.util.function.Predicate<Holder<PoiType>> own = (java.util.function.Predicate<Holder<PoiType>>) HELD_JOB_SITE.invoke(profession);
            return firstHeld(own);
        } catch (Throwable e) {
            throw new IllegalStateException("cannot read a villager profession's job site", e);
        }
    }

    private static PoiType firstHeld(java.util.function.Predicate<Holder<PoiType>> site) {
        return BuiltInRegistries.POINT_OF_INTEREST_TYPE.holders().filter(site).findFirst().map(Holder::value).orElse(null);
    }

    /** The record's {@code heldJobSite} field (its accessor may be a mod subclass's bridge). */
    private static final java.lang.invoke.MethodHandle HELD_JOB_SITE;

    static {
        try {
            HELD_JOB_SITE = java.lang.invoke.MethodHandles.privateLookupIn(VillagerProfession.class, java.lang.invoke.MethodHandles.lookup())
                    .findGetter(VillagerProfession.class, "heldJobSite", java.util.function.Predicate.class);
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }
}
