package org.kylebeep.legacyconnector.v1_17_1.world;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.SimpleParticleType;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * 1.16's and 1.17's {@code ParticleTypes.BARRIER}, a simple particle type showing the barrier icon. 1.18 dropped it: the game draws barriers as
 * {@code BLOCK_MARKER} with the barrier block's state, an option with a block state that a field typed {@code SimpleParticleType} cannot hold. The
 * layer registers a simple type of its own ({@code legacyconnector:barrier}, not exempt from the particle limit, as 1.16's) whose client provider
 * makes that block marker ({@code client.BarrierParticle1171Client}). The instance exists before registration, so a mod's static read during
 * construction gets it. Registered under the same switch as the rest of the 1.20.1 pipeline, so a client and a server agree on the synced registry.
 */
public final class BarrierParticle1171 {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("legacyconnector", "barrier");
    public static final SimpleParticleType TYPE = new SimpleParticleType(false);
    private static volatile boolean registered;

    private BarrierParticle1171() {
    }

    public static void register(IEventBus modBus) {
        registered = true;
        // named before it is registered: mods read the names of particle types while they construct (Integrated Dynamics builds an aspect per
        // particle from getType().getRegistryName(); a null name failed its construction and left its manual out, which stopped the server)
        org.kylebeep.legacyconnector.v1_18_2.migrate.RegistryNames1182.setRegistryName(TYPE, ID);
        modBus.addListener((RegisterEvent e) -> e.register(Registries.PARTICLE_TYPE, helper -> helper.register(ID, TYPE)));
    }

    /** What a read of 1.16's {@code ParticleTypes.BARRIER} answers: the layer's barrier type, or smoke when the type is not registered. */
    public static SimpleParticleType barrier() {
        return registered ? TYPE : ParticleTypes.SMOKE;
    }
}
