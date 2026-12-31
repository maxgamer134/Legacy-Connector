package org.kylebeep.legacyconnector.v1_14_4.migrate;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodType;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Camera;
import net.minecraft.util.Mth;
import org.kylebeep.legacyconnector.v1_20_1.migrate.CompatBufferBuilder;
import org.kylebeep.legacyconnector.v1_20_1.migrate.SuperCalls;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 1.14's {@code Particle.render(builder, camera, partialTicks, rotationX, rotationZ, rotationYZ, rotationXY, rotationXZ)}: five numbers of the camera's
 * rotation, which 1.15 replaced by the camera's quaternion. The numbers are computed as 1.14's particle engine did; the builder is the engine's own.
 */
public final class Particles1144 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.14.4");
    private static final Set<String> FAILED = ConcurrentHashMap.newKeySet();

    private Particles1144() {}

    /** A 1.14.4 particle class with its own {@code render}. */
    public interface OldParticle {
        void render(CompatBufferBuilder builder, Camera camera, float partialTicks, float rotationX, float rotationZ, float rotationYZ, float rotationXY, float rotationXZ);
    }

    private record Pass(CompatBufferBuilder wrapper, VertexConsumer consumer) {}

    private static final ThreadLocal<Pass> PASS = new ThreadLocal<>();

    public static void render(Object particle, VertexConsumer consumer, Camera camera, float partialTicks) {
        if (!(particle instanceof OldParticle old)) return;
        Pass outer = PASS.get();
        Pass pass = outer != null && outer.consumer() == consumer ? outer : new Pass(wrap(consumer), consumer);
        PASS.set(pass);
        float yaw = camera.getYRot() * Mth.DEG_TO_RAD, pitch = camera.getXRot() * Mth.DEG_TO_RAD;
        float x = Mth.cos(yaw), z = Mth.sin(yaw);
        try {
            old.render(pass.wrapper(), camera, partialTicks, x, Mth.cos(pitch), z, -z * Mth.sin(pitch), x * Mth.sin(pitch));
        } catch (RuntimeException | LinkageError e) {
            if (FAILED.add(particle.getClass().getName())) LOG.error("1.14.4 particle {} failed to draw (logged once)", particle.getClass().getName(), e);
        } finally {
            PASS.set(outer);
        }
    }

    /** The engine's builder in 1.14's shape; a consumer that is no builder (another mod's) stays out of reach: the particle gets the tesselator's builder. */
    public static CompatBufferBuilder wrap(VertexConsumer consumer) {
        if (consumer instanceof CompatBufferBuilder already) return already;
        CompatBufferBuilder engines = org.kylebeep.legacyconnector.v1_20_1.ParticleBatches.handed();
        if (engines != null) return engines;
        if (!(consumer instanceof BufferBuilder builder)) return CompatBufferBuilder.of(com.mojang.blaze3d.vertex.Tesselator.getInstance());
        CompatBufferBuilder wrapper = CompatBufferBuilder.over(null);
        wrapper.adopt(builder);
        return wrapper;
    }

    /** Where the parent's {@code render} writes: the builder the mod hands it, which may be a batch of its own, or the engine's when that one is not open. */
    public static VertexConsumer target(CompatBufferBuilder builder, VertexConsumer engines) {
        return builder != null && builder.isBuilding() ? builder : engines;
    }

    /** {@code super.render(...)} of a 1.14.4 particle: the parent's 1.21.1 {@code render} into the builder the mod hands on. */
    public static void superRender(Object particle, CompatBufferBuilder builder, Camera camera, float partialTicks, float rotationX, float rotationZ,
            float rotationYZ, float rotationXY, float rotationXZ) {
        Pass pass = PASS.get();
        if (pass == null) return;
        Class<?> caller = particle.getClass();
        while (caller.getSuperclass() != null && !caller.getSuperclass().getName().startsWith("net.minecraft.")) caller = caller.getSuperclass();
        try {
            MethodHandle h = SuperCalls.superMethod(particle, caller.getName().replace('.', '/'), "render",
                    MethodType.methodType(void.class, VertexConsumer.class, Camera.class, float.class));
            if (h != null) h.invoke(target(builder, pass.consumer()), camera, partialTicks);
        } catch (Throwable t) {
            if (FAILED.add(caller.getName() + ".super")) LOG.error("1.14.4 particle {}: super.render failed (logged once)", caller.getName(), t);
        }
    }
}
