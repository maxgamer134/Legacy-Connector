package org.kylebeep.legacyconnector.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import java.io.IOException;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;
import org.kylebeep.legacyconnector.compat.IrisFixedState;
import org.kylebeep.legacyconnector.compat.IrisState;
import org.kylebeep.legacyconnector.util.LegacyCallers;

/**
 * Particles of old mods weaker than a tenth. Until 1.16.5 the game drew its particles with the alpha test at {@link #LIMIT} (one step of 255), so smoke of
 * 8% strength showed and a fading particle went out softly; since 1.17 the particle program discards all below 0.1. Read in the originals: 1.4.7 to 1.13.2
 * set it in the particle engine for every layer but the one whose particles draw themselves (that one keeps 0.1); 1.14.4, 1.15.2 and 1.16.5 set it in
 * {@code PARTICLE_SHEET_TRANSLUCENT} alone. Beta 1.7.3 and 1.2.5 did not set it.
 *
 * <p>1.7.10 and 1.12.2 particles are drawn by the layer's own passes, which set the limit as those engines did. This class is for the versions whose
 * particles are in the game's engine: a mod's particle on one of the game's sheets goes to a sheet of the same look with the old limit
 * ({@link #sheet}). Under a shader pack the pack's program draws it and is handed the limit ({@link IrisFixedState}). A 1.14 to 1.16 mod's own
 * particle type sets its limit itself (the state of {@code AlphaTest1165}); under a pack that one is handed on too ({@link #ownType}).
 */
public final class FaintParticles {
    private FaintParticles() {}

    /** The reference 1.4.7 to 1.16.5 gave {@code GL_GREATER} for particles. */
    public static final float LIMIT = 0.003921569F;

    private static volatile ShaderInstance program;

    private static final ClassValue<Sheets> SHEETS = new ClassValue<>() {
        @Override
        protected Sheets computeValue(Class<?> type) {
            String version = LegacyCallers.sourceVersion(type);
            return new Sheets(sheet(version, ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT), sheet(version, ParticleRenderType.TERRAIN_SHEET));
        }
    };

    /** What the particles of a class are drawn as, worked out once: it is asked for every particle that is made. */
    record Sheets(ParticleRenderType translucent, ParticleRenderType blocks) {}

    static Sheets sheets(Class<?> particle) {
        return SHEETS.get(particle);
    }

    private static final IrisFixedState.Source FOR_PACK = state -> {
        state.alphaFunc = IrisFixedState.GL_GREATER;
        state.alphaRef = LIMIT;
        state.keepFog = true;
    };

    /** The limit of the mod's own type being drawn, negative for no test; render thread only, as the engine's drawing. */
    private static float ownLimit;
    private static boolean engineDraws;
    private static final IrisFixedState.Source OWN_FOR_PACK = state -> {
        state.alphaFunc = ownLimit < 0.0F ? IrisFixedState.GL_ALWAYS : IrisFixedState.GL_GREATER;
        state.alphaRef = Math.max(0.0F, ownLimit);
        state.keepFog = true;
    };

    private static final ParticleRenderType SHEET = faint(ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT);
    private static final ParticleRenderType BLOCKS = faint(ParticleRenderType.TERRAIN_SHEET);

    public static void register(IEventBus modBus) {
        modBus.addListener(FaintParticles::load);
    }

    private static void load(RegisterShadersEvent event) {
        program = null; // a resource reload closes the previous one
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), ResourceLocation.fromNamespaceAndPath("legacyconnector", "particle_alpha"),
                    DefaultVertexFormat.PARTICLE), loaded -> program = loaded);
        } catch (IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Render").warn("Could not load the particle_alpha shader: faint particles of old mods stay unseen", e);
        }
    }

    /** The type the engine keeps {@code particle} under: {@code type}, or its double with the limit of the version the particle's mod was written for. */
    public static ParticleRenderType typeOf(Particle particle, ParticleRenderType type) {
        if (type == ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT) return sheets(particle.getClass()).translucent();
        return type == ParticleRenderType.TERRAIN_SHEET ? sheets(particle.getClass()).blocks() : type;
    }

    static ParticleRenderType sheet(String version, ParticleRenderType type) {
        if (type == ParticleRenderType.PARTICLE_SHEET_TRANSLUCENT) return version.matches("1\\.1[3-6](\\..*)?") ? SHEET : type;
        if (type == ParticleRenderType.TERRAIN_SHEET) return version.matches("1\\.13(\\..*)?") ? BLOCKS : type;
        return type;
    }

    private static ParticleRenderType faint(ParticleRenderType type) {
        return new ParticleRenderType() {
            @Override
            public BufferBuilder begin(Tesselator tesselator, TextureManager textures) {
                BufferBuilder builder = type.begin(tesselator, textures);
                begun();
                return builder;
            }

            @Override
            public boolean isTranslucent() {
                return type.isTranslucent();
            }

            @Override
            public String toString() {
                return type + "_FAINT";
            }
        };
    }

    /** A sheet with the old limit has begun: the engine draws it with the program set now, before it begins the next one or resets ({@link #ended}). */
    public static void begun() {
        if (IrisState.overridingShaders()) {
            IrisFixedState.arm(FOR_PACK);
            return;
        }
        ShaderInstance limited = program(LIMIT);
        if (limited != null) RenderSystem.setShader(() -> limited);
    }

    /** The engine is about to begin a type: what was handed on for the one before it is over. */
    public static void next() {
        ended();
        engineDraws = true;
    }

    /** The engine drew what {@link #begun} or {@link #ownType} was for. */
    public static void ended() {
        IrisFixedState.disarm(FOR_PACK);
        IrisFixedState.disarm(OWN_FOR_PACK);
        engineDraws = false;
    }

    /**
     * Under a shader pack, a mod's own particle type begins with {@code limit} (negative: no test): the pack's program is handed it until the engine's
     * next type. Outside the engine's drawing nothing says when the draw is over, so there the program keeps its own limit.
     */
    public static void ownType(float limit) {
        if (!engineDraws) return;
        ownLimit = limit;
        IrisFixedState.arm(OWN_FOR_PACK);
    }

    /** The game's particle program dropping alpha of {@code limit} and less (negative: nothing), or null while it is not loaded. */
    public static ShaderInstance program(float limit) {
        ShaderInstance loaded = program;
        if (loaded != null) loaded.safeGetUniform("AlphaLimit").set(limit);
        return loaded;
    }
}
