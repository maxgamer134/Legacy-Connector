package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.common.collect.ImmutableList;
import java.util.Collection;
import java.util.List;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.GenericEvent;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import legacyconnector.v1_20_1.net.minecraftforge.registries.MissingMappingsEvent;
import net.minecraft.resources.ResourceLocation;

/**
 * Forge 1.18.2's {@code RegistryEvent.MissingMappings<T>}: "registry entries from an old save are gone". Mods listened on either bus; the layer's
 * bus calls put it on the mod's own bus (an annotated handler through the mod-bus split, {@code addGenericListener} on the game bus moved to the
 * active mod's bus, see {@code ForgeApi1201.busAddGenericListener}).
 *
 * <p>Posted from the world's registry snapshot: {@code MissingMappings1201.apply} builds Forge 1.20.1's {@code MissingMappingsEvent} per registry with
 * names the game lacks and, after the game-bus post, {@link #post} hands the same names to every hosted mod's bus as this event, one mod at a time
 * (1.16.5's {@code getMappings()} takes the mod id from the active container). Each {@link Mapping} acts on the 1.20.1 mapping it wraps, so a
 * {@code remap} here becomes the registry alias {@code apply} makes.</p>
 *
 * <p>The lists are Forge's {@code ImmutableList} (1.16.5 and 1.18.2 both declare it); {@link MissingMappingLists1182} keeps the {@code List} descriptors
 * this class had before as bridge methods, so a jar translated against them still links.</p>
 */
public class MissingMappings1182<T> extends GenericEvent<T> implements net.neoforged.fml.event.IModBusEvent,
        MissingMappingLists1182<MissingMappings1182.Mapping<T>> {
    private final ResourceLocation name;
    private final IForgeRegistry<T> registry;
    private final ImmutableList<Mapping<T>> mappings;

    /** An event for no registry, with nothing missing (the constructor this class had before it was posted). */
    public MissingMappings1182() {
        this.name = null;
        this.registry = null;
        this.mappings = ImmutableList.of();
    }

    public MissingMappings1182(Class<T> type, ResourceLocation name, IForgeRegistry<T> registry, Collection<Mapping<T>> missed) {
        super(type);
        this.name = name;
        this.registry = registry;
        this.mappings = ImmutableList.copyOf(missed);
    }

    /**
     * The 1.18.2 view of {@code event}: one {@link Mapping} per missing name, each acting on the 1.20.1 mapping it wraps. {@code type} is the entry
     * class mods typed their handler with ({@code null}: {@code Object}, which no typed handler takes).
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static MissingMappings1182<?> of(MissingMappingsEvent event, Class<?> type) {
        List<MissingMappingsEvent.Mapping<Object>> all = event.getAllMappings((net.minecraft.resources.ResourceKey) event.getKey());
        IForgeRegistry<Object> registry = (IForgeRegistry<Object>) event.getRegistry();
        ImmutableList.Builder<Mapping<Object>> out = ImmutableList.builder();
        for (MissingMappingsEvent.Mapping<Object> m : all) out.add(new Mapping<>(registry, m));
        ResourceLocation name = event.getKey() == null ? null : event.getKey().location();
        return new MissingMappings1182(type == null ? Object.class : type, name, registry, out.build());
    }

    /** Posts the 1.18.2 view of {@code event} on the bus of each of {@code modIds} (a fresh event object per mod, the same mappings). */
    public static void post(MissingMappingsEvent event, Collection<String> modIds) {
        if (event.getKey() == null || event.getAllMappings((net.minecraft.resources.ResourceKey) event.getKey()).isEmpty()) return;
        Class<?> type = org.kylebeep.legacyconnector.v1_18_2.Registry1182.typeOf(event.getKey());
        MissingMappings1182<?> first = of(event, type);
        org.kylebeep.legacyconnector.v1_18_2.Buses1182.postEach(modIds, () -> first.copy(), "RegistryEvent.MissingMappings<" + first.name + ">");
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private MissingMappings1182<T> copy() {
        return new MissingMappings1182(getGenericType() instanceof Class<?> c ? c : Object.class, name, registry, mappings);
    }

    public ResourceLocation getName() {
        return name;
    }

    public IForgeRegistry<T> getRegistry() {
        return registry;
    }

    private net.neoforged.fml.ModContainer activeMod;

    /** Forge 36: names the mod {@link #getMappings()} answers for. */
    public void setModContainer(net.neoforged.fml.ModContainer mod) {
        this.activeMod = mod;
    }

    /** Forge 36: the mappings of the mod named by {@link #setModContainer}, else of the mod whose listener runs; all of them when there is neither. */
    public ImmutableList<Mapping<T>> getMappings() {
        if (activeMod != null) return getMappings(activeMod.getModId());
        // NeoForge answers the game's own container when no mod is active
        if (net.neoforged.fml.ModList.get() == null) return getAllMappings();
        String active = net.neoforged.fml.ModLoadingContext.get().getActiveContainer().getModId();
        return active.equals("minecraft") ? getAllMappings() : getMappings(active);
    }

    @Override
    public ImmutableList<Mapping<T>> getMappings(String modid) {
        if (modid == null) return ImmutableList.of();
        return mappings.stream().filter(m -> m.key != null && modid.equals(m.key.getNamespace())).collect(ImmutableList.toImmutableList());
    }

    @Override
    public ImmutableList<Mapping<T>> getAllMappings() {
        return mappings;
    }

    /** Forge 1.18.2's {@code MissingMappings.Mapping}: the name and id are public fields. */
    public static class Mapping<T> implements Comparable<Mapping<T>> {
        public final IForgeRegistry<T> registry;
        public final ResourceLocation key;
        public final int id;
        /** The 1.20.1 mapping this one acts on ({@code null}: a mapping a mod built itself, which acts on nothing). */
        private final MissingMappingsEvent.Mapping<T> to;
        private Action action = Action.DEFAULT;
        private T target;

        public Mapping(IForgeRegistry<T> registry, ResourceLocation key, int id) {
            this.registry = registry;
            this.key = key;
            this.id = id;
            this.to = null;
        }

        Mapping(IForgeRegistry<T> registry, MissingMappingsEvent.Mapping<T> to) {
            this.registry = registry;
            this.key = to.getKey();
            this.id = to.getId();
            this.to = to;
        }

        public void ignore() {
            if (to != null) to.ignore();
            action = Action.IGNORE;
        }

        public void warn() {
            if (to != null) to.warn();
            action = Action.WARN;
        }

        public void fail() {
            if (to != null) to.fail();
            action = Action.FAIL;
        }

        /** Forge checked the target against the registry: the 1.20.1 mapping does (an entry the registry lacks throws, as there). */
        public void remap(T target) {
            if (target == null) throw new NullPointerException("Remap target can not be null");
            if (to != null) to.remap(target);
            this.action = Action.REMAP;
            this.target = target;
        }

        public IForgeRegistry<T> getRegistry() {
            return registry;
        }

        public Action getAction() {
            if (to == null) return action;
            return Action.valueOf(to.getAction().name());
        }

        public T getTarget() {
            return to != null ? to.getTarget() : target;
        }

        @Override
        public int compareTo(Mapping<T> o) {
            return Integer.compare(id, o.id);
        }
    }

    public enum Action {
        DEFAULT, IGNORE, WARN, FAIL, REMAP
    }
}
