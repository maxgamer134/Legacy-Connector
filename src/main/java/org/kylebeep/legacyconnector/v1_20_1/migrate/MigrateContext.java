package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.core.WorldLocal;

/**
 * What 1.20.1 code could reach from anywhere and 1.21.1 hands over as a parameter: the registry access ({@code HolderLookup.Provider}) of
 * {@code load}/{@code save}/{@code getUpdateTag}. Generated bridges call {@link #remember(Object)} with the real provider first.
 * Entity data construction has its own scoped context, shared by translated overrides and injection handlers.
 */
public final class MigrateContext {
    /** The provider remembered on this thread; emptied on every thread when a world is left, whose registries it belongs to (issue 113's class of defect). */
    private static final WorldLocal<HolderLookup.Provider> PROVIDER = new WorldLocal<>();
    /** The random state a bridged chunk generator method was last called with on this thread. */
    private static final WorldLocal<net.minecraft.world.level.levelgen.RandomState> RANDOM_STATE = new WorldLocal<>();
    private static final ThreadLocal<EntityDataScope> ENTITY_DATA = new ThreadLocal<>();
    /** The transition a bridged {@code changeDimension(ServerLevel)} override was entered with (its super call travels with it). */
    private static final WorldLocal<net.minecraft.world.level.portal.DimensionTransition> TRANSITION = new WorldLocal<>();

    /**
     * The transition for a legacy super call {@code super.changeDimension(level)}: the one the bridge was entered with (the portal's own destination,
     * position and rotation), taken once; a call that was not entered through the bridge, or names another level, moves the entity as
     * {@code Round5Compat.changeDimension} does (same position, motion and rotation).
     */
    public static net.minecraft.world.level.portal.DimensionTransition transition(net.minecraft.world.entity.Entity entity,
            net.minecraft.server.level.ServerLevel level) {
        net.minecraft.world.level.portal.DimensionTransition remembered = TRANSITION.get();
        TRANSITION.remove();
        if (remembered != null && remembered.newLevel() == level) return remembered;
        return new net.minecraft.world.level.portal.DimensionTransition(level, entity.position(), entity.getDeltaMovement(), entity.getYRot(),
                entity.getXRot(), net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING);
    }
    private static final class EntityDataScope {
        final Entity entity;
        final SynchedEntityData.Builder builder;
        final EntityDataScope parent;
        SynchedEntityData view;
        boolean legacy;
        /** The view stands in {@code entity.entityData} while the legacy callback runs. */
        boolean installed;

        EntityDataScope(Entity entity, SynchedEntityData.Builder builder, EntityDataScope parent) {
            this.entity = entity;
            this.builder = builder;
            this.parent = parent;
        }
    }
    private static volatile HolderLookup.Provider last;
    /** The last full registry access remembered (a later provider that only wraps registry lookups must not hide it). */
    private static volatile RegistryAccess lastAccess;

    static {
        org.kylebeep.legacyconnector.core.WorldStateReset.onWorldLeft(MigrateContext::reset);
    }

    private MigrateContext() {}

    /** Forgets the registry access of the world that was just left, on every thread (the next world remembers its own). */
    public static synchronized void reset() {
        PROVIDER.dropAll();
        RANDOM_STATE.dropAll();
        TRANSITION.dropAll();
        SERVER_ENTITY.dropAll();
        last = null;
        lastAccess = null;
    }

    private static HolderLookup.Provider current() {
        return PROVIDER.get();
    }

    /** The tracker entry a bridged getAddEntityPacket of this thread was last called with (see {@link #serverEntity}). */
    private static final WorldLocal<net.minecraft.server.level.ServerEntity> SERVER_ENTITY = new WorldLocal<>();

    /**
     * The tracker entry ({@code ServerEntity}) a bridged {@code getAddEntityPacket} of this thread was last called with: 1.21.1 passes it to the method
     * (the spawn packet reads its last sent position and rotation), 1.20.1's took none, so a mod's {@code super.getAddEntityPacket()} in such an override
     * gets it here.
     */
    public static net.minecraft.server.level.ServerEntity serverEntity() {
        return SERVER_ENTITY.get();
    }

    /** Called first thing by a generated bridge method with the new parameter that carries context. */
    public static void remember(Object o) {
        if (o instanceof HolderLookup.Provider p) {
            long started = PROVIDER.generation();
            boolean known = p == lastAccess; // looked through already: what registries an access has does not change
            // the empty access of a call before any registries existed must not hide the real one remembered earlier
            if (!known && p instanceof RegistryAccess empty && empty.registries().findAny().isEmpty()) return;
            // nor may an access of no world (the built-in registries only: this class's own fallback before any world, which translated code then hands
            // back to a bridged method): remembered on the render thread before the first world, it hid the client's registries in that world, and a
            // mod's data-driven enchantment then had "no registry yet" (a client recipe-sync handler that builds an entry per enchantment)
            if (!known && p instanceof RegistryAccess ra && worldless(ra)) return;
            synchronized (MigrateContext.class) {
                if (started != PROVIDER.generation()) return;
                PROVIDER.setIfCurrent(started, p);
                last = p;
                if (p instanceof RegistryAccess ra) lastAccess = ra;
            }
        } else if (o instanceof net.minecraft.world.level.portal.DimensionTransition transition) {
            TRANSITION.set(transition);
        } else if (o instanceof net.minecraft.world.level.levelgen.RandomState state) {
            RANDOM_STATE.set(state);
        } else if (o instanceof net.minecraft.world.level.chunk.ChunkGeneratorStructureState state) {
            RANDOM_STATE.setIfCurrent(RANDOM_STATE.generation(), state.randomState());
        } else if (o instanceof net.minecraft.server.level.ServerEntity serverEntity) {
            SERVER_ENTITY.set(serverEntity);
        } else if (o instanceof SynchedEntityData.Builder builder) {
            EntityDataScope scope = ENTITY_DATA.get();
            if (scope != null && scope.builder == builder) {
                scope.legacy = true;
                // 1.20.1 and older built the entity's data holder before defineSynchedData: vanilla code a legacy override calls there (a 1.19.2 Foxhound's
                // setCollarColor, Wolf code reading this.entityData) finds the view over the builder in the field, as it found the holder; build() replaces it
                if (!scope.installed && scope.entity instanceof EntityDataSlot slot && slot.legacyconnector$entityData() == null) {
                    if (scope.view == null) scope.view = ((OverridableBuilder) scope.builder).legacyconnector$view();
                    slot.legacyconnector$setEntityData(scope.view);
                    scope.installed = true;
                }
            }
        }
    }

    /**
     * The random state a bridged chunk generator method of this thread was last called with (1.19 moved the seeded noise out of the generator into
     * it), or null. A generator that hands the work to another one (a wrapper and its delegate) passes the delegate no state: the delegate's
     * calls in the old form find the one the world gave the wrapper here.
     */
    public static net.minecraft.world.level.levelgen.RandomState randomState() {
        return RANDOM_STATE.get();
    }

    /** The registry access to use for NBT and component conversion. Never null once a server or a client level exists; a vanilla-only empty one before. */
    public static HolderLookup.Provider provider() {
        RegistryAccess first = firstLoad();
        if (first != null) return LootTableRegistries.tagAdding(first); // tags are bound after the loot
        HolderLookup.Provider p = current();
        if (p != null) return p;
        return registries();
    }

    /**
     * A registry-aware view of a plain buffer, for a call the loader reconnected automatically where 1.21.1 takes a {@code RegistryFriendlyByteBuf}
     * ({@code CallAdapter1201}): the same bytes (indices shared), with the current registries; one that already is registry-aware passes through.
     */
    public static net.minecraft.network.RegistryFriendlyByteBuf registryBuf(net.minecraft.network.FriendlyByteBuf buf) {
        if (buf == null || buf instanceof net.minecraft.network.RegistryFriendlyByteBuf) return (net.minecraft.network.RegistryFriendlyByteBuf) buf;
        return new net.minecraft.network.RegistryFriendlyByteBuf(buf, registries());
    }

    /**
     * The registries of a world that is being loaded for the first time, while its loot tables are read, or null. There is no server yet, and what is
     * remembered is another world's or none's: a bonus or a condition a mod builds in code then (a LootTableLoadEvent handler, its own tables) would hold an
     * enchantment that is on no tool of this world, so Fortune and Silk Touch did nothing until the next /reload. (The registries a LootTableLoadEvent
     * brings are no RegistryAccess, so {@link #registries()} did not see them.)
     */
    private static RegistryAccess firstLoad() {
        RegistryAccess loading = LootTableRegistries.building();
        return loading != null && ServerLifecycleHooks.getCurrentServer() == null ? loading : null;
    }

    public static RegistryAccess registries() {
        RegistryAccess first = firstLoad();
        if (first != null) return first;
        HolderLookup.Provider p = current();
        if (p instanceof RegistryAccess ra && !worldless(ra)) return ra;
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        // The client's own registries on a client thread: holders of the integrated server's (another instance with the same keys)
        // made client stacks no packet could encode ("Can't find id for ... minecraft:sharpness" when a creative slot was sent)
        if ((FMLEnvironment.dist != null && FMLEnvironment.dist.isClient()) && Client.onRenderThread()) {
            RegistryAccess ra = Client.registries();
            if (ra != null) return ra;
        }
        if (server != null) return server.registryAccess();
        if ((FMLEnvironment.dist != null && FMLEnvironment.dist.isClient())) {
            RegistryAccess ra = Client.registries();
            if (ra != null) return ra;
        }
        if (last instanceof RegistryAccess ra) return ra;
        RegistryAccess remembered = lastAccess;
        // no world yet (a mod parsing JSON while it loads): the built-in registries (items, blocks, entity types...), which exist from the start
        return remembered != null ? remembered : STATIC;
    }

    /** The data-driven registry of the world this client has joined, or null: no client, no world, or the server does not send it. */
    public static <T> net.minecraft.core.Registry<T> joinedRegistry(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<T>> key) {
        if (FMLEnvironment.dist == null || !FMLEnvironment.dist.isClient()) return null;
        RegistryAccess ra = Client.registries();
        return ra == null ? null : ra.registry(key).orElse(null);
    }

    /**
     * {@code value} as NBT, written with the registries it belongs to. In single player both sides run in one game, each with its own holders of the data-driven
     * registries (enchantments), and a thread that is neither side's (a chunk mesh being built) handles stacks of either: the other side's registries are
     * asked when {@link #registries()} do not know a holder. The text is the same for both.
     */
    public static <T> com.mojang.serialization.DataResult<net.minecraft.nbt.Tag> encode(com.mojang.serialization.Codec<T> codec, T value) {
        java.util.Set<HolderLookup.Provider> sides = new java.util.LinkedHashSet<>();
        sides.add(registries());
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) sides.add(server.registryAccess());
        if (FMLEnvironment.dist != null && FMLEnvironment.dist.isClient()) {
            RegistryAccess client = Client.registries();
            if (client != null) sides.add(client);
        }
        return encode(codec, value, sides);
    }

    static <T> com.mojang.serialization.DataResult<net.minecraft.nbt.Tag> encode(com.mojang.serialization.Codec<T> codec, T value, Iterable<HolderLookup.Provider> sides) {
        com.mojang.serialization.DataResult<net.minecraft.nbt.Tag> first = null;
        for (HolderLookup.Provider side : sides) {
            var out = codec.encodeStart(side.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE), value);
            if (out.result().isPresent()) return out;
            if (first == null) first = out;
        }
        return first;
    }

    /**
     * An access of no world: only the built-in registries, none of the data-driven ones every world has (dimension types are in the server's access and
     * in the registries a client receives). Such an access never stands for a world's.
     */
    static boolean worldless(RegistryAccess access) {
        return access == STATIC || access.registry(net.minecraft.core.registries.Registries.DIMENSION_TYPE).isEmpty();
    }

    private static final RegistryAccess STATIC = RegistryAccess.fromRegistryOfRegistries(net.minecraft.core.registries.BuiltInRegistries.REGISTRY);

    /**
     * The registry of {@code key}: the current one ({@link #registries()}), or, for a data registry read before any world exists (a static registry in
     * 1.20.1, such as painting variants, that mods read while loading), a frozen copy of vanilla's built-in entries of it.
     */
    @SuppressWarnings("unchecked")
    public static <T> net.minecraft.core.Registry<T> registryOrVanilla(net.minecraft.resources.ResourceKey<? extends net.minecraft.core.Registry<? extends T>> key) {
        java.util.Optional<? extends net.minecraft.core.Registry<? extends T>> live = registries().registry(key);
        if (live.isPresent()) return (net.minecraft.core.Registry<T>) live.get();
        return (net.minecraft.core.Registry<T>) VANILLA_DATA.computeIfAbsent(key, MigrateContext::vanillaData);
    }

    private static final java.util.Map<net.minecraft.resources.ResourceKey<?>, net.minecraft.core.Registry<?>> VANILLA_DATA = new java.util.concurrent.ConcurrentHashMap<>();

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static net.minecraft.core.Registry<?> vanillaData(net.minecraft.resources.ResourceKey<?> key) {
        net.minecraft.resources.ResourceKey<net.minecraft.core.Registry<Object>> k = (net.minecraft.resources.ResourceKey) key;
        HolderLookup.RegistryLookup<Object> lookup = net.minecraft.data.registries.VanillaRegistries.createLookup().lookup(k)
                .orElseThrow(() -> new IllegalStateException("Missing registry: " + key));
        net.minecraft.core.MappedRegistry<Object> copy = new net.minecraft.core.MappedRegistry<>(k, com.mojang.serialization.Lifecycle.stable());
        lookup.listElements().forEach(ref -> copy.register(ref.key(), OneObjectPerEntry1201.of(ref.key().location(), ref.value()), net.minecraft.core.RegistrationInfo.BUILT_IN));
        copy.freeze();
        return copy;
    }

    public static void withEntityData(Entity entity, SynchedEntityData.Builder builder, Runnable callback) {
        EntityDataScope previous = ENTITY_DATA.get();
        EntityDataScope scope = new EntityDataScope(entity, builder, previous);
        ENTITY_DATA.set(scope);
        try {
            callback.run();
        } finally {
            if (scope.installed && entity instanceof EntityDataSlot slot && slot.legacyconnector$entityData() == scope.view) slot.legacyconnector$setEntityData(null);
            if (previous == null) ENTITY_DATA.remove();
            else ENTITY_DATA.set(previous);
        }
    }

    /** A live view over the slots already defined by this entity's builder. */
    public static SynchedEntityData getEntityData(Entity entity) {
        return entityData(entity, entity.getEntityData());
    }

    public static SynchedEntityData entityData(Entity entity, SynchedEntityData data) {
        if (data != null || entity == null) return data;
        for (EntityDataScope scope = ENTITY_DATA.get(); scope != null; scope = scope.parent) {
            if (scope.entity != entity || !scope.legacy) continue;
            if (scope.view == null) scope.view = ((OverridableBuilder) scope.builder).legacyconnector$view();
            return scope.view;
        }
        return null;
    }

    static SynchedEntityData.Builder builderForView(SynchedEntityData view) {
        for (EntityDataScope scope = ENTITY_DATA.get(); scope != null; scope = scope.parent) {
            if (scope.view == view) return scope.builder;
        }
        return null;
    }

    public static SynchedEntityData.Builder currentBuilder(Entity entity) {
        for (EntityDataScope scope = ENTITY_DATA.get(); scope != null; scope = scope.parent) {
            if (scope.entity == entity && scope.legacy) return scope.builder;
        }
        return null;
    }

    /** The builder of the innermost {@code defineSynchedData} call on this thread. */
    public static SynchedEntityData.Builder builder() {
        EntityDataScope scope = ENTITY_DATA.get();
        if (scope == null || !scope.legacy) throw new IllegalStateException("No active legacy defineSynchedData callback");
        return scope.builder;
    }

    /** Client-only classes stay out of this class's linkage. */
    private static final class Client {
        static boolean onRenderThread() {
            return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
        }

        static RegistryAccess registries() {
            var mc = net.minecraft.client.Minecraft.getInstance();
            if (mc == null) return null; // unit tests and early loading: no client instance yet
            return mc.level != null ? mc.level.registryAccess() : (mc.getConnection() != null ? mc.getConnection().registryAccess() : null);
        }
    }
}
