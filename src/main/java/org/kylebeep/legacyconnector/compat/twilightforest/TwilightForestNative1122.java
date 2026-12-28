package org.kylebeep.legacyconnector.compat.twilightforest;

import java.util.Locale;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;

/**
 * MOD-SPECIFIC (Twilight Forest 1.12.2's API library answered by the native Twilight Forest 1.21.1; loader
 * {@code transform/compat/TwilightForestApi1122} calls these from the library's proxy and config). Easy to remove.
 */
public final class TwilightForestNative1122 {
    private static final String NS = "twilightforest";
    private static final ResourceKey<net.minecraft.world.level.Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(NS, "twilight_forest"));

    private TwilightForestNative1122() {}

    /** {@code TFCommonProxy.spawnParticle}: the native particle of the type's name, on the client. */
    public static void particle(Object type, double x, double y, double z, double vx, double vy, double vz) {
        if (!(type instanceof Enum<?> e)) return;
        if (!net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) return;
        try {
            Client.spawn(e.name().toLowerCase(Locale.ROOT), x, y, z, vx, vy, vz);
        } catch (RuntimeException | LinkageError ignored) {
            // a particle that needs options of its own (a colour) the old call cannot give: nothing is drawn
        }
    }

    /** {@code TFConfig.dimension.dimensionID}: the 1.12 id 1.12.2 code sees for the native Twilight Forest dimension. */
    public static int dimensionId() {
        try {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.dimensionId(DIMENSION);
        } catch (RuntimeException | LinkageError e) {
            return 7;
        }
    }

    /** Client classes stay out of the dedicated server. */
    private static final class Client {
        static void spawn(String name, double x, double y, double z, double vx, double vy, double vz) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) return;
            var type = BuiltInRegistries.PARTICLE_TYPE.getValue(Identifier.fromNamespaceAndPath(NS, name));
            if (type instanceof net.minecraft.core.particles.SimpleParticleType simple) level.addParticle(simple, x, y, z, vx, vy, vz);
        }
    }
}
