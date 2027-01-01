package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.data.loot.BlockLootSubProvider;
import net.minecraft.data.loot.packs.VanillaBlockLoot;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * 1.20.1's block loot helpers in a running game: a mod keeps a {@code new VanillaBlockLoot()} in a static field and builds the tables of its own blocks with
 * it at each loot load. 1.21.1's takes the registries, because silk touch and fortune are data now, and what was static or a constant asks them.
 */
public final class BlockLoot1201 {
    private BlockLoot1201() {}

    /**
     * The registries to build a loot table with, asked at each lookup, because the object holding them outlives a world: those of the loot load that is
     * running (the first one of a world runs before there is a server), else the running server's, else the vanilla ones. An enchantment of any other
     * registry is not the one on the player's tool, and the condition would never hold.
     */
    public static HolderLookup.Provider registries() {
        return Now.REGISTRIES;
    }

    private static final class Now {
        static final HolderLookup.Provider REGISTRIES = new HolderLookup.Provider() {
            @Override
            public Stream<ResourceKey<? extends Registry<?>>> listRegistries() {
                return now().listRegistries();
            }

            @Override
            public <T> Optional<HolderLookup.RegistryLookup<T>> lookup(ResourceKey<? extends Registry<? extends T>> key) {
                return now().lookup(key);
            }

            /** The vanilla ones write their entries only with their own. */
            @Override
            public <V> net.minecraft.resources.RegistryOps<V> createSerializationContext(com.mojang.serialization.DynamicOps<V> ops) {
                return now().createSerializationContext(ops);
            }
        };
    }

    private static final class Vanilla {
        static final HolderLookup.Provider LOOKUP = net.minecraft.data.registries.VanillaRegistries.createLookup();
    }

    static HolderLookup.Provider now() {
        RegistryAccess loading = LootTableRegistries.building();
        if (loading != null) return loading;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null ? server.registryAccess() : Vanilla.LOOKUP;
    }

    /** {@code new VanillaBlockLoot()}. */
    public static VanillaBlockLoot newVanilla() {
        return new VanillaBlockLoot(registries());
    }

    /** Lends the conditions, which are protected. */
    private static final class Conditions extends BlockLootSubProvider {
        static final Conditions ASK = new Conditions();

        Conditions() {
            super(Set.of(), FeatureFlags.REGISTRY.allFlags(), registries());
        }

        @Override
        protected void generate() {}

        LootItemCondition.Builder silkTouch() {
            return hasSilkTouch();
        }

        static LootItemCondition.Builder shears() {
            return HAS_SHEARS;
        }
    }

    /** {@code HAS_SILK_TOUCH}. */
    public static LootItemCondition.Builder hasSilkTouch() {
        return Conditions.ASK.silkTouch();
    }

    /** {@code HAS_NO_SILK_TOUCH}. */
    public static LootItemCondition.Builder hasNoSilkTouch() {
        return hasSilkTouch().invert();
    }

    /** {@code HAS_SHEARS_OR_SILK_TOUCH}. */
    public static LootItemCondition.Builder hasShearsOrSilkTouch() {
        return Conditions.shears().or(hasSilkTouch());
    }

    /** {@code HAS_NO_SHEARS_OR_SILK_TOUCH}. */
    public static LootItemCondition.Builder hasNoShearsOrSilkTouch() {
        return hasShearsOrSilkTouch().invert();
    }
}
