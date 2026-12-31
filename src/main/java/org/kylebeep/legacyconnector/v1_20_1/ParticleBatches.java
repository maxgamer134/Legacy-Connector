package org.kylebeep.legacyconnector.v1_20_1;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.MeshData;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.function.Consumer;
import java.util.function.Function;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.ShaderInstance;
import org.kylebeep.legacyconnector.util.LegacyCallers;
import org.kylebeep.legacyconnector.v1_14_4.migrate.Buffer1144;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;

/**
 * The batch a particle of a 1.13.2 to 1.20.1 mod is drawn into. In those versions the particle engine drew with the tesselator's one builder:
 * <ul>
 * <li>for particles that draw themselves (1.13.2's layer 3, later {@code ParticleRenderType.CUSTOM}) the engine began nothing, each particle begins, ends
 * and draws. Today's engine begins a batch for them too, and a particle that was handed it failed at its own {@code begin} with "Already building!";</li>
 * <li>on a sheet the engine's batch was the tesselator's: a particle could end it with {@code Tesselator.end()}, draw something of its own and begin it
 * again for the next particle. Today the engine keeps the builder it began, and that one is over then.</li>
 * </ul>
 * Read in 1.13.2's {@code ParticleManager} ({@code renderLitParticles}, {@code renderParticles}) and in 1.14.4's {@code CUSTOM} type. Render thread only.
 */
public final class ParticleBatches {
    private ParticleBatches() {}

    /** The batch the engine holds and the one that took its place, until the engine builds it. */
    private static BufferBuilder engines, instead;
    /** The tesselator's builder in the old shape while an old mod's particle draws, else null. */
    private static CompatBufferBuilder handed;

    /** The engine's call of {@code particle.render}. */
    public static void render(Particle particle, VertexConsumer consumer, Consumer<VertexConsumer> render) {
        String version = LegacyCallers.writtenFor(particle.getClass());
        if (version.isEmpty()) {
            render.accept(current(consumer));
            return;
        }
        boolean keepsNoFinished = version.startsWith("1.13") || version.startsWith("1.14");
        draw(Tesselator.getInstance(), consumer, particle.getRenderType() == ParticleRenderType.CUSTOM, keepsNoFinished, render);
    }

    /**
     * @param drawsItself the particle begins and draws its own batch
     * @param keepsNoFinished up to 1.14.4 a batch that was finished and never drawn was gone with the next {@code begin}
     */
    static void draw(Tesselator tesselator, VertexConsumer consumer, boolean drawsItself, boolean keepsNoFinished, Consumer<VertexConsumer> render) {
        VertexConsumer to = current(consumer);
        CompatBufferBuilder shared = CompatBufferBuilder.of(tesselator), outer = handed;
        // only the engine's plain builder is the tesselator's: a mod's own type may begin none, and another mod may draw into something else
        BufferBuilder batch = !drawsItself && to != null && to.getClass() == BufferBuilder.class && !shared.isBuilding() ? (BufferBuilder) to : null;
        handed = drawsItself || batch != null ? shared : null;
        boolean live = batch != null && RenderSystem.isOnRenderThread();
        int texture = live ? RenderSystem.getShaderTexture(0) : 0;
        ShaderInstance shader = live ? RenderSystem.getShader() : null;
        if (batch != null) shared.adopt(batch);
        try {
            render.accept(to);
        } finally {
            handed = outer;
            if (batch != null) {
                BufferBuilder left = shared.letGo();
                if (left != batch) {
                    engines = (BufferBuilder) consumer;
                    // ended and not begun again: the next particle of the sheet needs one
                    instead = left != null ? left : tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.PARTICLE);
                    if (live) { // the engine draws it with what it set: the mod binds 1.13.2's sheet for that (textures/particle/particles.png), which is an atlas today
                        RenderSystem.setShaderTexture(0, texture);
                        RenderSystem.setShader(() -> shader);
                    }
                }
            } else if (drawsItself && keepsNoFinished) {
                Buffer1144.dropFinished(shared);
            }
        }
    }

    /** The builder the old engine handed to the particle that draws now; null outside such a particle. */
    public static CompatBufferBuilder handed() {
        return handed;
    }

    /** The engine builds its batch. */
    public static MeshData build(BufferBuilder batch, Function<BufferBuilder, MeshData> build) {
        BufferBuilder now = (BufferBuilder) current(batch);
        engines = null;
        instead = null;
        return build.apply(now);
    }

    private static VertexConsumer current(VertexConsumer consumer) {
        return consumer != null && consumer == engines ? instead : consumer;
    }
}
