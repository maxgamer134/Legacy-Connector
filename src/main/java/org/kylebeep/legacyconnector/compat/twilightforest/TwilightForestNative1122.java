package org.kylebeep.legacyconnector.compat.twilightforest;

import java.util.Locale;
import legacyconnector.v1_12_2.net.minecraftforge.common.DimensionManager;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.LoggerFactory;

/**
 * MOD-SPECIFIC (Twilight Forest 1.12.2's API library answered by the native Twilight Forest 1.21.1; loader
 * {@code transform/compat/TwilightForestApi1122} calls these from the library's proxy and config). Easy to remove.
 */
public final class TwilightForestNative1122 {
    private static final String NS = "twilightforest";
    private static final ResourceKey<net.minecraft.world.level.Level> DIMENSION =
            ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(NS, "twilight_forest"));

    private TwilightForestNative1122() {}

    /** {@code TFCommonProxy.spawnParticle}: the native particle of the type's name, on the client. */
    public static void particle(Object type, double x, double y, double z, double vx, double vy, double vz) {
        if (!(type instanceof Enum<?> e)) return;
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return;
        try {
            Client.spawn(e.name().toLowerCase(Locale.ROOT), x, y, z, vx, vy, vz);
        } catch (RuntimeException | LinkageError ignored) {
            // a particle that needs options of its own (a colour) the old call cannot give: nothing is drawn
        }
    }

    /** {@code TFConfig.dimension}, whose {@code dimensionID} add-ons read. */
    private static volatile Object config;
    private static final java.util.function.Consumer<Boolean> REFRESH = TwilightForestNative1122::refresh;

    /** The config has been made, at startup: its number is that of the world being played, set again whenever that changes. */
    public static void config(Object dimension) {
        config = dimension;
        DimensionManager.mcc$onNumbers(REFRESH);
        refresh(true);
    }

    /** Without a world the server is not asked: one that is stopping would still answer, and number its dimensions again. */
    private static void refresh(boolean world) {
        Object made = config;
        if (made == null) return;
        try {
            Declared.publicField(made.getClass(), "dimensionID").setInt(made, world ? dimensionId() : formerId());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LoggerFactory.getLogger("LegacyConnector/1.12.2").warn("The Twilight Forest config's dimension id could not be set", e);
        }
    }

    /**
     * {@code TFConfig.dimension.dimensionID}: the number events and entities give the native Twilight Forest dimension in this world. Outside a world the one
     * made of its name, which leads there in every world ({@code WorldBridge1122.levelOf}).
     */
    public static int dimensionId() {
        try {
            Integer number = DimensionManager.mcc$worldsNumber(DIMENSION);
            return number != null ? number : formerId();
        } catch (RuntimeException | LinkageError e) {
            return 7;
        }
    }

    private static int formerId() {
        return org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.formerId(DIMENSION);
    }

    /** Client classes stay out of the dedicated server. */
    private static final class Client {
        static void spawn(String name, double x, double y, double z, double vx, double vy, double vz) {
            var level = net.minecraft.client.Minecraft.getInstance().level;
            if (level == null) return;
            var type = BuiltInRegistries.PARTICLE_TYPE.get(ResourceLocation.fromNamespaceAndPath(NS, name));
            if (type instanceof net.minecraft.core.particles.SimpleParticleType simple) level.addParticle(simple, x, y, z, vx, vy, vz);
        }
    }
}
