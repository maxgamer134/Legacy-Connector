package org.kylebeep.legacyconnector.v1_16_5.world;

import net.minecraft.core.RegistryAccess;
import net.minecraft.world.level.storage.WorldData;

/**
 * What a 1.16.5 to 1.18.1 mod sees of {@code MinecraftServer} when it registers dimensions at the head of {@code loadLevel()}: the world's data and the
 * registries. Those versions could still add a dimension type and a dimension there; 1.21.1 has read and frozen both by then, and takes them as data
 * files. So a mixin that only does this moves here as a whole (loader {@code ServerStartMixins}), and {@link ServerStartDimensions1165} calls {@link
 * #loadLevel()} when the data pack is written and again for each world's seed.
 */
public class ServerStart1165 implements ServerStartDimensions1165.OldRegistries {
    private final WorldData worldData;
    private final RegistryAccess.Frozen registries;

    public ServerStart1165(WorldData worldData, RegistryAccess.Frozen registries) {
        this.worldData = worldData;
        this.registries = registries;
    }

    /** Does nothing itself: the mods' handlers are at its head. */
    public void loadLevel() {
    }

    public WorldData getWorldData() {
        return worldData;
    }

    /** 1.18's return type; the compiler adds 1.16's ({@code RegistryAccess}) beside it for {@link ServerStartDimensions1165.OldRegistries}. */
    @Override
    public RegistryAccess.Frozen registryAccess() {
        return registries;
    }
}
