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

    /** {@code new PoiType(name, states, maxTickets, validRange)}: the name comes from the registry entry since 1.19; the type takes only itself. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static PoiType newPoiType(String name, Set states, int maxTickets, int validRange) {
        return new PoiType(states, maxTickets, validRange);
    }

    /** {@code new PoiType(name, states, maxTickets, predicate, validRange)}: the record of the states, tickets and range, its predicate kept beside it. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static PoiType newPoiType(String name, Set states, int maxTickets, java.util.function.Predicate predicate, int validRange) {
        PoiType type = new PoiType(states, maxTickets, validRange);
        if (predicate != null) PREDICATES.put(type, predicate);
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
     * The game's own {@code PoiType.register(id, states, maxTickets, validRange)} (private; Fabric mods open it), gone with the 1.19 records: the type
     * under that id, its block states mapped by NeoForge's registry callback.
     */
    @SuppressWarnings("rawtypes")
    public static PoiType registerPoiType(String id, Set states, int maxTickets, int validRange) {
        return net.minecraft.core.Registry.register(BuiltInRegistries.POINT_OF_INTEREST_TYPE, net.minecraft.resources.ResourceLocation.parse(id),
                newPoiType(id, states, maxTickets, validRange));
    }

    /** {@code VillagerProfession.register(id, jobSite, workSound)}: a profession that asks for no items and has no secondary job site. */
    public static VillagerProfession registerProfession(String id, PoiType jobSite, SoundEvent workSound) {
        return net.minecraft.core.Registry.register(BuiltInRegistries.VILLAGER_PROFESSION, net.minecraft.resources.ResourceLocation.parse(id),
                newProfession(id, jobSite, ImmutableSet.of(), ImmutableSet.of(), workSound));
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
