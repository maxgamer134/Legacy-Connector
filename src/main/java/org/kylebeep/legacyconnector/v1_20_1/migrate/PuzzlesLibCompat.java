package org.kylebeep.legacyconnector.v1_20_1.migrate;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import legacyconnector.v1_20_1.ForgeApi1201;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PotionItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.entity.IEntityWithComplexSpawn;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * PuzzlesLib 8 (1.20.1) APIs that its 1.21.1 build (21.1) no longer has: the v2 registry ({@code init.v2.RegistryManager}, {@code RegistryReference}),
 * {@code PotionBrewingRegistry} and the entity spawn data hook {@code entity.v1.AdditionalAddEntityData}. The loader renames those classes to the
 * nested types here ({@code lib-classes.tsv}); a mod built against PuzzlesLib 8 then registers through NeoForge's own {@code DeferredRegister}, brews
 * through {@link LegacyBrewing} and sends its spawn data as NeoForge's {@code IEntityWithComplexSpawn}. The capability and network v2 APIs are in
 * {@link LegacyPuzzlesCapabilities} and {@link LegacyPuzzlesNetwork}.
 */
public final class PuzzlesLibCompat {
    private PuzzlesLibCompat() {}

    /** The loader a translated mod runs on, as PuzzlesLib names it: a 1.20.1 Forge mod keeps seeing Forge (its {@code whenOn(FORGE)} branches run). */
    static final String CURRENT_LOADER = "FORGE";

    // ---- init.v2 --------------------------------------------------------------------------------------------------------

    /** {@code init.v2.RegistryReference}: a registered (or placeholder) entry. */
    public interface RegistryReference<T> {
        ResourceKey<? extends net.minecraft.core.Registry<? super T>> getRegistryKey();

        ResourceKey<T> getResourceKey();

        ResourceLocation getResourceLocation();

        T get();

        Holder<T> holder();

        boolean isPresent();

        default boolean isEmpty() {
            return !isPresent();
        }

        /** A reference to an entry some other code registers (bound once that registration ran). */
        static <T> RegistryReference<T> placeholder(ResourceKey<? extends net.minecraft.core.Registry<? super T>> registryKey, String namespace, String path) {
            return placeholder(registryKey, ResourceLocation.fromNamespaceAndPath(namespace, path));
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        static <T> RegistryReference<T> placeholder(ResourceKey<? extends net.minecraft.core.Registry<? super T>> registryKey, ResourceLocation id) {
            return new Reference<>((DeferredHolder) DeferredHolder.create((ResourceKey) registryKey, id));
        }
    }

    /** A reference backed by a NeoForge {@link DeferredHolder}. */
    record Reference<T>(DeferredHolder<? super T, T> deferred) implements RegistryReference<T> {
        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public ResourceKey<? extends net.minecraft.core.Registry<? super T>> getRegistryKey() {
            return (ResourceKey) deferred.getKey().registryKey();
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public ResourceKey<T> getResourceKey() {
            return (ResourceKey) deferred.getKey();
        }

        @Override
        public ResourceLocation getResourceLocation() {
            return deferred.getId();
        }

        @Override
        public T get() {
            return deferred.get();
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public Holder<T> holder() {
            return (Holder) deferred;
        }

        @Override
        public boolean isPresent() {
            return deferred.isBound();
        }
    }

    /**
     * {@code init.v2.RegistryManager}. Like PuzzlesLib 8 on Forge, one deferred register per registry and mod, added to the mod's event bus when it is
     * created; {@code whenOn}/{@code whenNotOn} (rows in {@code lib-calls.tsv}, they name PuzzlesLib's {@code ModLoader}) filter the next registration only.
     */
    public interface RegistryManager {
        static RegistryManager instant(String modId) {
            return new Manager(modId);
        }

        ResourceLocation makeKey(String path);

        <T> RegistryReference<T> register(ResourceKey<? extends net.minecraft.core.Registry<? super T>> registryKey, String path, Supplier<T> supplier);

        default <T> RegistryReference<T> placeholder(ResourceKey<? extends net.minecraft.core.Registry<? super T>> registryKey, String path) {
            return RegistryReference.placeholder(registryKey, makeKey(path));
        }

        default RegistryReference<Block> registerBlock(String path, Supplier<Block> supplier) {
            return register(Registries.BLOCK, path, supplier);
        }

        default RegistryReference<Item> registerItem(String path, Supplier<Item> supplier) {
            return register(Registries.ITEM, path, supplier);
        }

        default RegistryReference<Item> registerBlockItem(RegistryReference<Block> block) {
            return registerItem(block.getResourceLocation().getPath(), () -> new BlockItem(block.get(), new Item.Properties()));
        }

        default RegistryReference<Item> registerSpawnEggItem(RegistryReference<? extends EntityType<? extends net.minecraft.world.entity.Mob>> entityType,
                int backgroundColor, int highlightColor) {
            return registerSpawnEggItem(entityType, backgroundColor, highlightColor, new Item.Properties());
        }

        default RegistryReference<Item> registerSpawnEggItem(RegistryReference<? extends EntityType<? extends net.minecraft.world.entity.Mob>> entityType,
                int backgroundColor, int highlightColor, Item.Properties properties) {
            return registerItem(entityType.getResourceLocation().getPath() + "_spawn_egg",
                    () -> new DeferredSpawnEggItem(entityType::get, backgroundColor, highlightColor, properties));
        }

        default RegistryReference<MobEffect> registerMobEffect(String path, Supplier<MobEffect> supplier) {
            return register(Registries.MOB_EFFECT, path, supplier);
        }

        default RegistryReference<SoundEvent> registerSoundEvent(String path) {
            return register(Registries.SOUND_EVENT, path, () -> SoundEvent.createVariableRangeEvent(makeKey(path)));
        }

        default RegistryReference<Potion> registerPotion(String path, Supplier<Potion> supplier) {
            return register(Registries.POTION, path, supplier);
        }

        default <T extends Entity> RegistryReference<EntityType<T>> registerEntityType(String path, Supplier<EntityType.Builder<T>> supplier) {
            return register(Registries.ENTITY_TYPE, path, () -> supplier.get().build(path));
        }

        default <T extends net.minecraft.world.level.block.entity.BlockEntity> RegistryReference<BlockEntityType<T>> registerBlockEntityType(String path,
                Supplier<BlockEntityType.Builder<T>> supplier) {
            return register(Registries.BLOCK_ENTITY_TYPE, path, () -> supplier.get().build(null));
        }

        default TagKey<Block> registerBlockTag(String path) {
            return TagKey.create(Registries.BLOCK, makeKey(path));
        }

        default TagKey<Item> registerItemTag(String path) {
            return TagKey.create(Registries.ITEM, makeKey(path));
        }

        default TagKey<EntityType<?>> registerEntityTypeTag(String path) {
            return TagKey.create(Registries.ENTITY_TYPE, makeKey(path));
        }

        default TagKey<DamageType> registerDamageTypeTag(String path) {
            return TagKey.create(Registries.DAMAGE_TYPE, makeKey(path));
        }

        default ResourceKey<DamageType> registerDamageType(String path) {
            return ResourceKey.create(Registries.DAMAGE_TYPE, makeKey(path));
        }
    }

    static final class Manager implements RegistryManager {
        private final String modId;
        private final Map<ResourceKey<?>, DeferredRegister<?>> registers = new ConcurrentHashMap<>();
        /** Set by {@code whenOn}/{@code whenNotOn}: whether the next registration happens (PuzzlesLib 8 resets the filter after each one). */
        private volatile boolean skipNext;

        Manager(String modId) {
            this.modId = modId;
        }

        @Override
        public ResourceLocation makeKey(String path) {
            if (path == null || path.isEmpty()) throw new IllegalArgumentException("path is invalid");
            return ResourceLocation.fromNamespaceAndPath(modId, path);
        }

        @Override
        @SuppressWarnings({"unchecked", "rawtypes"})
        public <T> RegistryReference<T> register(ResourceKey<? extends net.minecraft.core.Registry<? super T>> registryKey, String path, Supplier<T> supplier) {
            boolean skip = skipNext;
            skipNext = false;
            if (skip) return placeholder(registryKey, path);
            makeKey(path);
            DeferredRegister register = registers.computeIfAbsent(registryKey, key -> {
                DeferredRegister created = DeferredRegister.create((ResourceKey) key, modId);
                IEventBus bus = modBus(modId);
                if (bus == null) throw new IllegalStateException("No event bus for mod " + modId + " to register " + key.location() + " entries on");
                created.register(bus);
                return created;
            });
            return new Reference<>((DeferredHolder) ForgeApi1201.drRegister(register, path, supplier));
        }

        void filterNext(boolean run) {
            skipNext = !run;
        }
    }

    /** The mod's own event bus (the active container's while a mod is constructed, else the container found by id). */
    static IEventBus modBus(String modId) {
        try {
            var container = net.neoforged.fml.ModList.get().getModContainerById(modId);
            if (container.isPresent() && container.get().getEventBus() != null) return container.get().getEventBus();
            var active = legacyconnector.v1_20_1.net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.activeContainer(net.neoforged.fml.ModLoadingContext.get());
            return active == null ? null : active.getEventBus();
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** {@code RegistryManager.whenOn(ModLoader...)}: the next registration runs only on one of these loaders. */
    public static Object whenOn(Object manager, Object[] loaders) {
        ((Manager) manager).filterNext(names(loaders).contains(CURRENT_LOADER));
        return manager;
    }

    /** {@code RegistryManager.whenNotOn(ModLoader...)}: the next registration runs only on the other loaders. */
    public static Object whenNotOn(Object manager, Object[] loaders) {
        ((Manager) manager).filterNext(!names(loaders).contains(CURRENT_LOADER));
        return manager;
    }

    /**
     * {@code ModLoaderEnvironment.getModLoader()}: PuzzlesLib's {@code FORGE} constant for a translated 1.20.1 mod. Its 21.1 build answers {@code NEOFORGE},
     * so a mod's {@code isForge()} branch did not run and its other-loader branch did as well (attributes put twice, "Duplicate DefaultAttributes entry").
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object modLoader(Object environment) {
        Object actual;
        try {
            actual = Declared.publicMethod(environment.getClass(), "getModLoader").invoke(environment);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("PuzzlesLib's mod loader environment has no getModLoader()", e);
        }
        if (!(actual instanceof Enum<?> loader)) return actual;
        try {
            return Enum.valueOf((Class) loader.getDeclaringClass(), CURRENT_LOADER);
        } catch (IllegalArgumentException e) {
            return actual;   // a PuzzlesLib without a FORGE constant: its own answer
        }
    }

    private static java.util.Set<String> names(Object[] loaders) {
        java.util.Set<String> names = new java.util.HashSet<>();
        if (loaders != null) for (Object l : loaders) if (l != null) names.add(l instanceof Enum<?> e ? e.name() : l.toString());
        return names;
    }

    /** {@code init.v2.PotionBrewingRegistry}: brewing recipes go to {@link LegacyBrewing}, which replays them into every brewing registry build. */
    public interface PotionBrewingRegistry {
        PotionBrewingRegistry INSTANCE = new PotionBrewingRegistry() {};

        default void registerPotionContainer(PotionItem container) {
            LegacyBrewing.addContainer(container);
        }

        default void registerContainerRecipe(PotionItem from, Item ingredient, PotionItem to) {
            LegacyBrewing.addContainerMix(from, ingredient, to);
        }

        default void registerContainerRecipe(PotionItem from, Ingredient ingredient, PotionItem to) {
            LegacyBrewing.addContainerMix(from, ingredient, to);
        }

        default void registerPotionRecipe(Potion from, Item ingredient, Potion to) {
            LegacyBrewing.addPotionMix(from, ingredient, to);
        }

        default void registerPotionRecipe(Potion from, Ingredient ingredient, Potion to) {
            LegacyBrewing.addPotionMix(from, ingredient, to);
        }
    }

    // ---- entity.v1 ------------------------------------------------------------------------------------------------------

    /** {@code entity.v1.AdditionalAddEntityData}: extra spawn data, carried by NeoForge's own spawn data hook. */
    public interface AdditionalAddEntityData extends IEntityWithComplexSpawn {
        /** The packet that spawns the entity on the clients; its extra data is written by NeoForge through {@link #writeSpawnData}. */
        static Packet<ClientGamePacketListener> getPacket(Entity entity) {
            return legacyconnector.v1_20_1.net.minecraftforge.network.NetworkHooks.getEntitySpawningPacket(entity);
        }

        void writeAdditionalAddEntityData(FriendlyByteBuf buf);

        void readAdditionalAddEntityData(FriendlyByteBuf buf);

        @Override
        default void writeSpawnData(RegistryFriendlyByteBuf buf) {
            writeAdditionalAddEntityData(buf);
        }

        @Override
        default void readSpawnData(RegistryFriendlyByteBuf buf) {
            readAdditionalAddEntityData(buf);
        }
    }
}
