package org.kylebeep.legacyconnector.v1_15_2.migrate;

/** {@link Probed1152} members that name a client class, which a dedicated server does not have. */
public final class Probed1152Client {
    private Probed1152Client() {}

    /** The integrated server's player data storage, for a mod's own player list. */
    public static net.minecraft.world.level.storage.PlayerDataStorage playerData(net.minecraft.client.server.IntegratedServer server) {
        return Probed1152.storage(server);
    }

    /** The render type of an entity model, for a 1.14 {@code Model} made without one (the model binds its own texture). */
    public static java.util.function.Function<net.minecraft.resources.ResourceLocation, net.minecraft.client.renderer.RenderType> modelRenderType() {
        return net.minecraft.client.renderer.RenderType::entityCutoutNoCull;
    }
}
