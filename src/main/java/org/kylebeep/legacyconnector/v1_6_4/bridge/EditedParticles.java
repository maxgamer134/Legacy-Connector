package org.kylebeep.legacyconnector.v1_6_4.bridge;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import legacyconnector.v1_7_10.net.minecraft.client.Minecraft;
import legacyconnector.v1_7_10.net.minecraft.client.particle.EntityFX;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import org.kylebeep.legacyconnector.core.degraded.Ledgers;

/** The particle names a jar mod wrote into its copy of the game's {@code RenderGlobal} (loader {@code EditedParticles}), by name. */
public final class EditedParticles {
    private static final Map<String, Method> MADE = new ConcurrentHashMap<>();

    private EditedParticles() {}

    /** Called by the class the translation made for a jar: {@code method} of {@code holder} makes the particle of {@code name}. */
    public static void register(String name, Class<?> holder, String method) {
        for (Method m : holder.getMethods()) {
            if (m.getName().equals(method)) MADE.put(name, m);
        }
    }

    /** Whether {@code name} is a jar's particle; on the client it is made and shown, within the distance and setting the game's own are. */
    public static boolean spawn(String name, World world, double x, double y, double z, double vx, double vy, double vz) {
        Method make = name == null || MADE.isEmpty() ? null : MADE.get(name);
        if (make == null) return false;
        show(make, world, x, y, z, vx, vy, vz);
        return true;
    }

    private static void show(Method make, World world, double x, double y, double z, double vx, double vy, double vz) {
        var modern = net.minecraft.client.Minecraft.getInstance();
        var mc = Minecraft.getMinecraft();
        var viewer = modern.getCameraEntity();
        if (viewer == null || mc.effectRenderer == null || modern.options.particles().get().getId() > 1 || viewer.distanceToSqr(x, y, z) > 256.0D) return;
        try {
            if (make.invoke(null, world, x, y, z, vx, vy, vz) instanceof EntityFX fx) mc.effectRenderer.addEffect(fx);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            Ledgers.swallowed("a jar's particle", make.getDeclaringClass(), e);
        }
    }
}
