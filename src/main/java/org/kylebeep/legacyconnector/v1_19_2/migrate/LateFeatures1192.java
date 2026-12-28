package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.lang.reflect.Field;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import net.minecraft.core.Holder;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.NetherFungusBlock;
import net.minecraft.world.level.block.MushroomBlock;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.HugeFungusConfiguration;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import org.slf4j.LoggerFactory;

/**
 * The feature suppliers of 1.19.2 mushroom and fungus blocks, asked when a server starts instead of while blocks register. Forge asked them only when
 * the block grew; 1.21.1 wants the feature's key in the constructor, when a mod's feature field is still null (and reading it can fail the static
 * initializer of the mod's feature class for good). The block is built with a placeholder key of its own, replaced here.
 */
public final class LateFeatures1192 {
    private static final Map<ResourceKey<ConfiguredFeature<?, ?>>, Supplier<?>> WAITING = new ConcurrentHashMap<>();
    private static final AtomicInteger NEXT = new AtomicInteger();
    private static boolean hooked;

    private LateFeatures1192() {}

    /** A key nothing is registered under, standing for {@code supplier}. */
    public static ResourceKey<ConfiguredFeature<?, ?>> placeholder(Supplier<?> supplier) {
        ResourceKey<ConfiguredFeature<?, ?>> key = ResourceKey.create(Registries.CONFIGURED_FEATURE,
                Identifier.fromNamespaceAndPath("legacyconnector", "late_feature_" + NEXT.getAndIncrement()));
        if (supplier == null) return key;
        WAITING.put(key, supplier);
        synchronized (LateFeatures1192.class) {
            if (!hooked) {
                hooked = true;
                NeoForge.EVENT_BUS.addListener((ServerAboutToStartEvent event) -> resolve(event.getServer().registryAccess()));
            }
        }
        return key;
    }

    static void resolve(RegistryAccess registries) {
        for (Block block : BuiltInRegistries.BLOCK) {
            if (!(block instanceof MushroomBlock || block instanceof NetherFungusBlock)) continue;
            Class<?> owner = block instanceof MushroomBlock ? MushroomBlock.class : NetherFungusBlock.class;
            try {
                Field field = owner.getDeclaredField("feature");
                field.setAccessible(true);
                Supplier<?> supplier = WAITING.get(field.get(block));
                if (supplier == null || !(supplier.get() instanceof Holder<?> holder)) continue;
                Object key = holder.unwrapKey().orElse(null);
                if (key == null) continue;
                if (block instanceof NetherFungusBlock) setGround(block, (ResourceKey<?>) key, registries);
                field.set(block, key);
            } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                LoggerFactory.getLogger("LegacyConnector/1.19.2").warn("{}: its huge feature could not be found: {}",
                        BuiltInRegistries.BLOCK.getKey(block), e.toString());
            }
        }
    }

    /** The block a huge fungus grows on is the feature's {@code validBaseState}. */
    private static void setGround(Block block, ResourceKey<?> key, RegistryAccess registries) throws ReflectiveOperationException {
        ConfiguredFeature<?, ?> feature = registries.lookupOrThrow(Registries.CONFIGURED_FEATURE).getValue(key.identifier());
        if (feature == null || !(feature.config() instanceof HugeFungusConfiguration fungus)) return;
        Field ground = NetherFungusBlock.class.getDeclaredField("requiredBlock");
        ground.setAccessible(true);
        ground.set(block, fungus.validBaseState.getBlock());
    }
}
