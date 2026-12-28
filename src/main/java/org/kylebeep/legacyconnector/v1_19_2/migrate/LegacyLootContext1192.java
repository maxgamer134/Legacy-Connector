package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.RegistryAccess;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootParams;

/**
 * A {@code LootContext} with 1.19.2's constructor {@code (random, luck, level, tables, conditions, params, dynamicDrops)} (1.20 split the parameters into
 * {@code LootParams}). A mod's subclass that calls it (a recipe viewer's context with a fresh random, made in a static initializer without a level)
 * extends this class instead (forward stage C swaps the superclass), and {@code new LootContext(...)} of 1.19.2 makes one ({@link Loot1192#newContext}).
 * The table and condition functions are not kept: 1.21.1 resolves both through the registries, taken from the level, else from the running server or
 * the client's connection, else empty.
 */
public class LegacyLootContext1192 extends LootContext {
    @SuppressWarnings({"unchecked", "rawtypes"})
    public LegacyLootContext1192(RandomSource random, float luck, ServerLevel level, Function tables, Function conditions, Map params, Map dynamicDrops) {
        super(new LootParams(level, params == null ? Map.of() : params, dynamicDrops == null ? Map.of() : dynamicDrops, luck),
                random != null ? random : RandomSource.create(), resolver(level));
    }

    static HolderGetter.Provider resolver(ServerLevel level) {
        RegistryAccess access = level != null ? level.registryAccess() : null;
        if (access == null) {
            var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
            if (server != null) access = server.registryAccess();
        }
        if (access == null && net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) access = ClientRegistries.access();
        return access != null ? access.asGetterLookup() : new HolderGetter.Provider() {
            @Override
            public <T> Optional<HolderGetter<T>> lookup(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<? extends T>> key) {
                return Optional.empty();
            }
        };
    }

    /** The client's connection registries; its own class so a server never loads client classes. */
    private static final class ClientRegistries {
        static RegistryAccess access() {
            // a static initializer can run before the client exists (mod construction): no instance, no connection
            var mc = net.minecraft.client.Minecraft.getInstance();
            var connection = mc != null ? mc.getConnection() : null;
            return connection != null ? connection.registryAccess() : null;
        }
    }
}
