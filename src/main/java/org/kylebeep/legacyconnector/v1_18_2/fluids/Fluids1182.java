package org.kylebeep.legacyconnector.v1_18_2.fluids;

import com.mojang.logging.LogUtils;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.BaseFlowingFluid;
import net.neoforged.neoforge.fluids.FluidType;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import net.neoforged.neoforge.registries.RegisterEvent;
import org.slf4j.Logger;

/**
 * Forge 40 fluids on NeoForge 1.21.1. A 1.18.2 fluid described its properties with {@code FluidAttributes}, which Forge 41 replaced with the
 * registered {@code FluidType}:
 * <ul>
 *     <li>{@code new ForgeFlowingFluid.Properties(still, flowing, attributesBuilder)} becomes NeoForge's properties with a fluid type built from the
 *     builder ({@link #properties}); source and flowing fluid share it, as they share the builder. A mod may as well make the properties once for each of
 *     the two: equal ones share the type too, others get one each, for Forge 36 to 40 built the attributes per fluid ({@code builder.build(this)});</li>
 *     <li>a fluid class overriding {@code createAttributes()} reports a type built from its attributes ({@link #fluidType(Object)}, the bridge of
 *     {@code mc-bridges.tsv});</li>
 *     <li>{@code fluid.getAttributes()} answers the attributes behind the fluid's type, or a view over another mod's type ({@link #attributes}).</li>
 * </ul>
 * The types are registered during NeoForge's fluid type registration, which runs after the fluids', under the (source) fluid's id; a second
 * type of the same fluid under the flowing fluid's.
 */
public final class Fluids1182 {
    private static final Logger LOG = LogUtils.getLogger();
    private static final List<Shared> SHARED = new ArrayList<>();
    private static final Map<Object, LegacyFluidType1182> OWN = new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<Fluid, FluidAttributes1182> FOREIGN = new java.util.concurrent.ConcurrentHashMap<>();
    private static final List<LegacyFluidType1182> REGISTERED = new java.util.concurrent.CopyOnWriteArrayList<>();

    private Fluids1182() {}

    /** One builder's type, shared by the source and the flowing fluid of the properties. */
    private static final class Shared implements Supplier<FluidType> {
        final Supplier<? extends Fluid> still;
        final Supplier<? extends Fluid> flowing;
        final FluidAttributes1182.Builder builder;
        /** The source fluid the type was built for; under the lock, like the choice of the type. */
        private Fluid fluid;
        private volatile LegacyFluidType1182 type;
        volatile boolean multiplies;

        Shared(Supplier<? extends Fluid> still, Supplier<? extends Fluid> flowing, FluidAttributes1182.Builder builder) {
            this.still = still;
            this.flowing = flowing;
            this.builder = builder;
        }

        @Override
        public LegacyFluidType1182 get() {
            LegacyFluidType1182 t = type;
            if (t == null) {
                // the mod's code runs outside the lock: it may start a class of the mod that another thread is starting, and that one makes properties too
                Fluid source = still.get();
                FluidAttributes1182 attributes = builder.build(source);
                synchronized (SHARED) {
                    if (type == null) {
                        fluid = source;
                        LegacyFluidType1182 same = same(attributes);
                        if (same == null) {
                            same = new LegacyFluidType1182(attributes);
                            same.multiplies = multiplies;
                        }
                        type = same;
                    }
                    t = type;
                }
            }
            return t;
        }

        /** The type that other properties of the same fluid made from equal attributes, or null. */
        private LegacyFluidType1182 same(FluidAttributes1182 attributes) {
            for (Shared other : SHARED) {
                LegacyFluidType1182 t = other.type;
                if (other != this && t != null && other.fluid == fluid && t.multiplies == multiplies && t.attributes().sameAs(attributes)) return t;
            }
            return null;
        }
    }

    /** {@code new ForgeFlowingFluid.Properties(still, flowing, attributes)}. */
    public static BaseFlowingFluid.Properties properties(Supplier<? extends Fluid> still, Supplier<? extends Fluid> flowing, FluidAttributes1182.Builder builder) {
        Shared shared = new Shared(still, flowing, builder);
        synchronized (SHARED) {
            SHARED.add(shared);
        }
        BaseFlowingFluid.Properties properties = new BaseFlowingFluid.Properties(shared, still, flowing);
        BY_PROPERTIES.put(properties, shared);
        return properties;
    }

    private static final Map<BaseFlowingFluid.Properties, Shared> BY_PROPERTIES = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /**
     * Forge 36 to 40 {@code properties.canMultiply()}: the fluid's sources make new sources (two next to each other fill the block between, as
     * water's), which NeoForge asks the fluid type; the legacy type of these properties answers so. Properties built around another type keep it.
     */
    public static BaseFlowingFluid.Properties canMultiply(BaseFlowingFluid.Properties properties) {
        Shared shared = BY_PROPERTIES.get(properties);
        if (shared != null) {
            shared.multiplies = true;
            LegacyFluidType1182 t = shared.type;
            if (t != null) t.multiplies = true;
        }
        return properties;
    }

    /** {@code getFluidType()} of a fluid class that overrides {@code createAttributes()}: one type per fluid, built on first use. */
    public static FluidType fluidType(Object self) {
        return OWN.computeIfAbsent(self, f -> new LegacyFluidType1182(((AttributesFluid1182) f).createAttributes()));
    }

    /** {@code fluid.getAttributes()}, through the put-back method, so a hook of it answers mods' calls too. */
    public static FluidAttributes1182 attributes(Fluid fluid) {
        return (Object) fluid instanceof FluidAttributesHolder1182 holder ? holder.getAttributes() : ownAttributes(fluid);
    }

    /** {@code fluid.getAttributes()}. */
    public static FluidAttributes1182 ownAttributes(Fluid fluid) {
        FluidType type;
        try {
            type = fluid.getFluidType();
        } catch (NullPointerException unbound) {
            // NeoForge binds the vanilla fluids' types at the fluid type event, after blocks; Forge 40 had their attributes at block construction
            // (Mekanism's light level of a block state reads the empty fluid's luminosity there). Not cached: later calls get the real type.
            // Any other fluid read then (a light level function over fluid states) gets the defaults, which is what Forge 36's empty fluid answered.
            FluidType early = earlyVanillaType(fluid);
            return new FluidAttributes1182.Foreign(fluid, early != null ? early : Unbound.TYPE);
        }
        if (type instanceof LegacyFluidType1182 own) return own.attributes();
        return FOREIGN.computeIfAbsent(fluid, FluidAttributes1182.Foreign::new);
    }

    private static final Map<Fluid, FluidType> EARLY = new java.util.concurrent.ConcurrentHashMap<>();

    /** A type with the values of NeoForge's type of a vanilla fluid (NeoForgeMod's EMPTY/WATER/LAVA types), for use before those are bound. */
    static FluidType earlyVanillaType(Fluid fluid) {
        FluidType.Properties props;
        if (fluid == Fluids.EMPTY) props = FluidType.Properties.create().descriptionId("block.minecraft.air").density(0).temperature(0).viscosity(0);
        else if (fluid == Fluids.WATER || fluid == Fluids.FLOWING_WATER) props = FluidType.Properties.create().descriptionId("block.minecraft.water");
        else if (fluid == Fluids.LAVA || fluid == Fluids.FLOWING_LAVA) props = FluidType.Properties.create().descriptionId("block.minecraft.lava")
                .lightLevel(15).density(3000).viscosity(6000).temperature(1300);
        else return null;
        return EARLY.computeIfAbsent(fluid, f -> new FluidType(props));
    }

    /** A fluid type of default values, for reads before the fluid types are bound. */
    private static final class Unbound {
        static final FluidType TYPE = new FluidType(FluidType.Properties.create());
    }

    /** The registered types of the hosted mods' fluids (client extensions, atlas sprites). */
    public static Collection<LegacyFluidType1182> types() {
        return REGISTERED;
    }

    public static void register(RegisterEvent e) {
        if (!e.getRegistryKey().equals(NeoForgeRegistries.Keys.FLUID_TYPES)) return;
        List<Shared> shared;
        synchronized (SHARED) {
            shared = new ArrayList<>(SHARED);
        }
        for (Shared s : shared) {
            try {
                register(e, s.still.get(), s.flowing, s.get());
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("1.18.2 fluid attributes: no fluid type for a fluid of {}: {}", s.builder.getClass().getName(), ex.toString());
            }
        }
        for (Fluid f : BuiltInRegistries.FLUID) {
            if (!(f instanceof AttributesFluid1182)) continue;
            try {
                if (f.getFluidType() instanceof LegacyFluidType1182 t) register(e, f, () -> f, t);
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("1.18.2 fluid attributes: no fluid type for {}: {}", BuiltInRegistries.FLUID.getKey(f), ex.toString());
            }
        }
        LOG.info("1.18.2 fluid attributes: {} fluid types registered", REGISTERED.size());
    }

    private static void register(RegisterEvent e, Fluid fluid, Supplier<? extends Fluid> flowing, LegacyFluidType1182 type) {
        if (REGISTERED.contains(type)) return;
        // the fluid's own key: the defaulted registry answers getKey of a fluid that was never registered (its mod failed) with minecraft:empty
        ResourceLocation still = id(fluid);
        if (still == null || fluid == Fluids.EMPTY) return;
        ResourceLocation id = freeId(still, () -> id(flowing.get()), NeoForgeRegistries.FLUID_TYPES::containsKey);
        e.register(NeoForgeRegistries.Keys.FLUID_TYPES, id, () -> type);
        REGISTERED.add(type);
    }

    private static ResourceLocation id(Fluid fluid) {
        return BuiltInRegistries.FLUID.getResourceKey(fluid).map(net.minecraft.resources.ResourceKey::location).orElse(null);
    }

    /**
     * The id a type is registered under: the fluid's, the flowing fluid's when that is taken, else the fluid's with a number. A type that a fluid answers
     * is never left out: without its client extension it has no texture, and drawing the fluid would stop the game.
     */
    static ResourceLocation freeId(ResourceLocation still, Supplier<ResourceLocation> flowing, java.util.function.Predicate<ResourceLocation> taken) {
        if (!taken.test(still)) return still;
        ResourceLocation other = null;
        try {
            other = flowing.get();
        } catch (RuntimeException e) {
            // a flowing fluid that was never registered
        }
        if (other != null && !taken.test(other)) return other;
        for (int n = 2; ; n++) {
            ResourceLocation numbered = still.withSuffix("_" + n);
            if (!taken.test(numbered)) return numbered;
        }
    }
}
