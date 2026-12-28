package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ColorParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleType;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.AreaEffectCloud;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * {@code ParticleTypes.ENTITY_EFFECT} and {@code AMBIENT_ENTITY_EFFECT} as they were from 1.13 to 1.20.4: simple types whose three speeds are the red, green
 * and blue of the swirl ({@code SpellParticle.MobProvider}), the ambient one starting at alpha 0.15. 1.20.5 gave the first a colour option and dropped the
 * second. A mod hands them to {@code addParticle}, {@code sendParticles}, its own packets and fields typed {@code SimpleParticleType}, so the colour cannot be
 * moved into an option where it is used; the layer registers two simple types of its own instead, drawn by {@link LegacySpellParticle}'s providers with the
 * game's effect sprites. Registered under the same switch as the rest of the 1.20.1 pipeline, so a client and a server agree on the synced registry.
 */
public final class EffectParticles1201 {
    private EffectParticles1201() {}

    /** Made when first asked, before the registry event: a mod reads the constants while it constructs. */
    private static final class Types {
        static final SimpleParticleType ENTITY = named("entity_effect"), AMBIENT = named("ambient_entity_effect"), AMBIENT_1165 = named("ambient_entity_effect");

        /**
         * Not exempt from the particle limit, as in every version up to 1.20.1. Named at once, as the game had named them before any mod: mods read a particle
         * type's name while they construct, and make names of their own and language keys from it.
         */
        private static SimpleParticleType named(String path) {
            SimpleParticleType type = new SimpleParticleType(false);
            org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182.setRegistryName(type, Identifier.withDefaultNamespace(path));
            return type;
        }
    }

    private static final Identifier ENTITY_NAME = Identifier.withDefaultNamespace("entity_effect"),
            AMBIENT_NAME = Identifier.withDefaultNamespace("ambient_entity_effect");
    private static volatile boolean registered;

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath("legacyconnector", path);
    }

    public static void register(IEventBus modBus) {
        registered = true;
        modBus.addListener((RegisterEvent e) -> e.register(Registries.PARTICLE_TYPE, helper -> {
            helper.register(id("entity_effect"), Types.ENTITY);
            helper.register(id("ambient_entity_effect"), Types.AMBIENT);
            helper.register(id("ambient_entity_effect_1165"), Types.AMBIENT_1165);
        }));
    }

    /**
     * The name the old game's registry gave one of these types ({@code minecraft:entity_effect}), before and after the layer registers it under its own; null for
     * every other value. The Forge registry's facade answers with it.
     */
    public static Identifier oldName(Object type) {
        if (!registered || !(type instanceof SimpleParticleType)) return null;
        if (type == Types.ENTITY) return ENTITY_NAME;
        if (type == Types.AMBIENT || type == Types.AMBIENT_1165) return AMBIENT_NAME;
        // up to 1.17.1's barrier: under the layer's name, which worlds may hold by now (a mod's own ids made of it), but before the registry event too
        return type == org.kylebeep.legacyconnector.v1_17_1.world.BarrierParticle1171.TYPE ? org.kylebeep.legacyconnector.v1_17_1.world.BarrierParticle1171.ID : null;
    }

    /**
     * What the old game's registry held under such a name, null for every other one. A lookup by name does not say whose it is: a mod up to 1.16.5 gets the
     * ambient swirl that fades in.
     */
    public static SimpleParticleType byOldName(Identifier name) {
        if (!registered || name == null) return null;
        return name.equals(ENTITY_NAME) ? Types.ENTITY : name.equals(AMBIENT_NAME) ? Types.AMBIENT : null;
    }

    /**
     * The particle types as the old game listed them: its ambient swirl first, {@code entity_effect} as the simple type, the layer's stand-ins only in these
     * places. The same before the registry event and after it.
     */
    public static java.util.Collection<ParticleType<?>> listed() {
        java.util.List<ParticleType<?>> out = new java.util.ArrayList<>();
        if (registered) out.add(Types.AMBIENT);
        for (ParticleType<?> type : BuiltInRegistries.PARTICLE_TYPE) {
            if (registered && type == ParticleTypes.ENTITY_EFFECT) out.add(Types.ENTITY);
            else if (!registered || type != Types.ENTITY && type != Types.AMBIENT && type != Types.AMBIENT_1165) out.add(type);
        }
        return java.util.Collections.unmodifiableList(out);
    }

    /** The name the game's own registry has a type under: the layer's for these types, null before they are registered. */
    public static ResourceKey<ParticleType<?>> realKey(ParticleType<?> type) {
        return BuiltInRegistries.PARTICLE_TYPE.getResourceKey(type).orElse(null);
    }

    // ---- the same questions asked of the game's registry (BuiltInRegistries.PARTICLE_TYPE, Registry.PARTICLE_TYPE up to 1.19.2) by a mod ----

    /** {@code registry.getKey(value)}. */
    public static Identifier registryKey(Registry<Object> registry, Object value) {
        Identifier old = (Object) registry == BuiltInRegistries.PARTICLE_TYPE ? oldName(value) : StandInNames.of(registry, value);
        return old != null ? old : registry.getKey(value);
    }

    /** {@code registry.getResourceKey(value)}. */
    public static Optional<ResourceKey<Object>> registryResourceKey(Registry<Object> registry, Object value) {
        Identifier old = (Object) registry == BuiltInRegistries.PARTICLE_TYPE ? oldName(value) : StandInNames.of(registry, value);
        return old != null ? Optional.of(ResourceKey.create(registry.key(), old)) : registry.getResourceKey(value);
    }

    /** {@code registry.getOptional(name)}. */
    public static Optional<Object> registryGetOptional(Registry<Object> registry, Identifier name) {
        Object old = inRegistry(registry, name);
        return old != null ? Optional.of(old) : registry.getOptional(name);
    }

    /** What the old game's particle registry held under one of the two names, null for every other name and registry. */
    static Object inRegistry(Registry<?> registry, Identifier name) {
        return (Object) registry == BuiltInRegistries.PARTICLE_TYPE ? byOldName(name) : null;
    }

    /** {@code ParticleTypes.ENTITY_EFFECT}; the witch's swirl when the layer's types are switched off. */
    public static SimpleParticleType entityEffect() {
        return registered ? Types.ENTITY : ParticleTypes.WITCH;
    }

    /** {@code ParticleTypes.AMBIENT_ENTITY_EFFECT}. */
    public static SimpleParticleType ambientEntityEffect() {
        return registered ? Types.AMBIENT : ParticleTypes.WITCH;
    }

    /** The one mods up to 1.16.5 read, when the swirl did not fade in: a type of its own, as a particle does not say whose it is. */
    public static SimpleParticleType ambientEntityEffect1165() {
        return registered ? Types.AMBIENT_1165 : ParticleTypes.WITCH;
    }

    /**
     * {@code cloud.setParticle(options)}: 1.20.1's cloud drew {@code ENTITY_EFFECT} in the colour it kept beside the particle; 1.21.1 keeps that colour in the
     * particle, so the old type becomes the game's coloured one with the cloud's colour (black without a potion, as before).
     */
    public static void setCloudParticle(AreaEffectCloud cloud, ParticleOptions options) {
        cloud.setParticle(registered && options == Types.ENTITY
                ? ColorParticleOption.create(ParticleTypes.ENTITY_EFFECT, 0xFF000000 | Members1201Compat.cloudColor(cloud)) : options);
    }
}
