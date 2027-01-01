package legacyconnector.v1_20_1;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityDispatcher;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;
import net.neoforged.neoforge.fluids.capability.IFluidHandler;
import net.neoforged.neoforge.fluids.capability.IFluidHandlerItem;
import net.neoforged.neoforge.items.IItemHandler;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.capabilities.BaseCapability;
import net.neoforged.neoforge.capabilities.BlockCapability;
import net.neoforged.neoforge.capabilities.EntityCapability;
import net.neoforged.neoforge.capabilities.ItemCapability;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Forge 1.20.1's {@code getCapability(cap, side)} on block entities, entities and stacks, over NeoForge 1.21.1. The translator redirects every such call
 * here ({@code forge-call-rewrites.tsv}):
 * <ul>
 *   <li>a legacy class that declares {@code getCapability} implements the facade {@link ICapabilityProvider} (added by the translator) and answers itself;</li>
 *   <li>providers attached through {@link AttachCapabilitiesEvent} are asked next;</li>
 *   <li>for the capabilities NeoForge has counterparts of (items, fluids, energy) the NeoForge lookup is the last resort, so other mods' handlers are reached.</li>
 * </ul>
 * In the other direction {@code Forge1201Runtime} registers NeoForge providers for every legacy block entity type that call back into the legacy
 * {@code getCapability}, so NeoForge-side code (hoppers, pipes of other mods) sees legacy containers.
 */
public final class Caps1201 {
    private Caps1201() {
    }

    /** The providers attached to an object, with the dispatcher that saves the serializable ones (null without any). */
    private static final class Attached {
        final List<ICapabilityProvider> providers = new java.util.concurrent.CopyOnWriteArrayList<>();
        CapabilityDispatcher saved;
        /** Of a stack: the provider data it was made with (Forge's {@code capNBT}). */
        net.minecraft.nbt.CompoundTag read;
        /** With no provider that saves: what was read for missing mods, written again. */
        net.minecraft.nbt.CompoundTag absent;
        /** A listener of the attach event threw, and the ones after it were not asked. */
        boolean incomplete;
        /** The providers the event's listeners attached, by their names (Forge's dispatcher keys). */
        Map<net.minecraft.resources.ResourceLocation, ICapabilityProvider> byKey = Map.of();
        /** What the event's listeners asked to be told when the object goes ({@code event.addListener(lazy::invalidate)}). */
        List<Runnable> listeners = List.of();
        /** The default item handler of a hosted container block entity, and the sided ones of a furnace (up, down, the sides), as Forge kept them in it. */
        LazyOptional<?> container;
        /** Of a chest: the block entity of the other half its {@link #container} was made with. */
        Object half;
        /** Of a chest: its block state then. */
        Object halfState;
        LazyOptional<?>[] furnace;
        /** What the object handed out for NeoForge's capabilities, by capability and side: Forge's objects kept one handle each and ended it when they went. */
        final Map<HandedKey, Handed> handed = new java.util.HashMap<>();
        /** Handles that a newer one took the place of, while somebody still holds them. By identity: two handles of one handler are equal. */
        final Map<LazyOptional<?>, Boolean> earlier = new com.google.common.collect.MapMaker().weakKeys().makeMap();
        /** Listens for NeoForge's word that the capabilities of the block changed; the level holds it weakly. */
        net.neoforged.neoforge.capabilities.ICapabilityInvalidationListener changes;
        /** What mods read and wrote of Forge's private handler fields of a container. */
        org.kylebeep.legacyconnector.v1_20_1.migrate.ContainerHandlers1201.Fields fields;
    }

    /** Kept with the block entity, so that a handler that refers to it does not keep it in memory. Null when there is none and {@code make} is false. */
    public static org.kylebeep.legacyconnector.v1_20_1.migrate.ContainerHandlers1201.Fields containerFields(BlockEntity container, boolean make) {
        Attached attached = make ? record(container) : state(container);
        if (attached == null) return null;
        if (attached.fields == null && make) attached.fields = new org.kylebeep.legacyconnector.v1_20_1.migrate.ContainerHandlers1201.Fields();
        return attached.fields;
    }

    private record HandedKey(Object cap, Direction side) {}

    /** {@code state}: the block's when it was made. */
    private record Handed(Object instance, LazyOptional<?> handle, Object state) {}

    /**
     * Implemented (by mixins) by entities, block entities, chunks, levels and stacks: they carry their providers themselves. A provider usually refers back to
     * its object, so a map keyed weakly by the object kept every one of them alive for the rest of the session.
     */
    public interface Holder1201 {
        Object legacyconnector$caps();

        void legacyconnector$caps(Object caps);

        /**
         * Whether the object's base constructor is done. Forge gathered the capabilities in its last line, so until then every question was answered
         * with nothing; only entities ask before it (their constructor calls {@code defineSynchedData} and other methods a mod overrides).
         */
        default boolean legacyconnector$built() {
            return true;
        }
    }

    private static boolean unbuilt(Object object) {
        return object instanceof Holder1201 h && !h.legacyconnector$built();
    }

    /**
     * Providers of an object of a mod's own that asked for them ({@link #gather}), by identity. Forge kept nothing: the object holds the dispatcher it
     * got, and with it these, so the map holds them weakly.
     */
    private static final Map<Object, Attached> ATTACHED = new com.google.common.collect.MapMaker().weakKeys().weakValues().makeMap();
    /** The game's own objects where the layer's mixins are absent (unit tests). */
    private static final Map<Object, Attached> WITHOUT_MIXIN = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private static Attached state(Object object) {
        return object instanceof Holder1201 h ? (Attached) h.legacyconnector$caps() : (gameObject(object) ? WITHOUT_MIXIN : ATTACHED).get(object);
    }

    private static boolean gameObject(Object o) {
        return o instanceof ItemStack || o instanceof Entity || o instanceof BlockEntity || o instanceof net.minecraft.world.level.Level
                || o instanceof net.minecraft.world.level.chunk.LevelChunk;
    }

    /** {@code obj.getCapability(cap, side)}. */
    public static <T> LazyOptional<T> getCapability(Object recv, Capability<T> cap, Direction side) {
        if (recv instanceof ICapabilityProvider p) return p.getCapability(cap, side);
        return nativeGet(recv, cap, side, true);
    }

    /**
     * {@code obj.getCapability(cap)}. A provider is asked through its own one-argument method: a mod may put its logic there and make the sided form
     * delegate to it (Iron's Spells {@code PlayerMagicProvider}); going through the sided form from here recursed until the stack overflowed.
     */
    public static <T> LazyOptional<T> getCapability(Object recv, Capability<T> cap) {
        if (recv instanceof ICapabilityProvider p) return p.getCapability(cap);
        return nativeGet(recv, cap, null, true);
    }

    /**
     * {@code getCapability(cap, side)} of a game object (entity, block entity, stack, chunk) that its class does not override: what is attached to it,
     * then NeoForge's capabilities. Forge 1.20.1's game objects were providers themselves; the layer's mixins make them implement the facade again with
     * this as the body, so a mod that hands one around as a provider keeps the object itself (a later cast back to the entity works).
     */
    public static <T> LazyOptional<T> objectGetCapability(Object recv, Capability<T> cap, Direction side) {
        return nativeGet(recv, cap, side, true);
    }

    /** {@code super.getCapability(cap, side)} of a legacy class whose parent is a Minecraft class: what the base object offers by itself. */
    public static <T> LazyOptional<T> superGetCapability(Object recv, Capability<T> cap, Direction side) {
        LazyOptional<T> found = nativeGet(recv, cap, side, false);
        if (!found.isPresent() && selfProvidingTemplate(recv)) return new HandlerProvider(recv).getCapability(cap, side);
        return found;
    }

    /**
     * Forge's fluid handler templates for item stacks ({@code FluidHandlerItemStack}, {@code ...Simple}, {@code FluidBucketWrapper}) were capability
     * providers of themselves: {@code initCapabilities} returned such a handler and its {@code getCapability} answered {@code FLUID_HANDLER_ITEM} with it.
     * NeoForge's templates are no providers, so a legacy subclass that passes other capabilities to {@code super.getCapability} still answers itself.
     */
    private static boolean selfProvidingTemplate(Object recv) {
        return recv instanceof net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStack
                || recv instanceof net.neoforged.neoforge.fluids.capability.templates.FluidHandlerItemStackSimple
                || recv instanceof net.neoforged.neoforge.fluids.capability.wrappers.FluidBucketWrapper;
    }

    public static <T> LazyOptional<T> superGetCapability(Object recv, Capability<T> cap) {
        return superGetCapability(recv, cap, null);
    }

    /** {@code blockEntity.getCapability(cap, side)} written against {@code BlockEntity} itself: what any receiver answers (see {@link #getCapability}). */
    public static <T> LazyOptional<T> blockEntityGetCapability(BlockEntity recv, Capability<T> cap, Direction side) {
        return getCapability(recv, cap, side);
    }

    /**
     * {@code super.getCapability(cap, side)} naming {@code BlockEntity} itself: Forge's {@code BlockEntity.getCapability}, the attached capabilities only.
     * {@code BaseContainerBlockEntity}'s default item handler ({@link #defaultContainerHandler}) was the override below it, so a mixin into
     * {@code BaseContainerBlockEntity.getCapability} that answers {@code super.getCapability} for a container of its own (sided, through its faces) skips it,
     * as on Forge; a super call naming {@code BaseContainerBlockEntity} or a mod class below it still gets it.
     */
    public static <T> LazyOptional<T> superBlockEntityGetCapability(BlockEntity recv, Capability<T> cap, Direction side) {
        return nativeGet(recv, cap, side, false, false);
    }

    /** Objects whose legacy capabilities a NeoForge provider of the layer is asking on this thread (see {@link #bridged}). */
    private static final ThreadLocal<java.util.Set<Object>> BRIDGING = ThreadLocal.withInitial(() -> java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /**
     * The NeoForge capability providers the layer registers for legacy block entities, entities and items ask the object's Forge {@code getCapability}.
     * An object whose class does not override it answers with {@link #objectGetCapability}, which ends by asking NeoForge, which asks the same provider
     * again: the server overflowed its stack ticking such an entity (a mob of a pack mod looked up an item handler). While a provider asks an object, the
     * object's own body does not ask NeoForge again (its attached providers still answer), and a nested ask for the same object answers nothing.
     */
    public static <T> T bridged(Object object, java.util.function.Supplier<T> ask) {
        java.util.Set<Object> busy = BRIDGING.get();
        if (!busy.add(object)) return null;
        try {
            return ask.get();
        } finally {
            busy.remove(object);
        }
    }

    private static <T> LazyOptional<T> nativeGet(Object recv, Capability<T> cap, Direction side, boolean askNeoForge) {
        return nativeGet(recv, cap, side, askNeoForge, true);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static <T> LazyOptional<T> nativeGet(Object recv, Capability<T> cap, Direction side, boolean askNeoForge, boolean containerDefault) {
        if (unbuilt(recv)) return LazyOptional.empty();
        LazyOptional<T> container = containerDefault ? defaultContainerHandler(recv, cap, side) : null;
        if (container != null) return container;
        List<ICapabilityProvider> attached = attached(recv);
        if (attached != null) {
            for (ICapabilityProvider p : attached) {
                // a handler may attach the object itself (it is its own provider, as on Forge): asking it again would not end
                if (p == recv) continue;
                LazyOptional<T> lo = p.getCapability(cap, side);
                if (lo.isPresent()) return lo;
            }
        }
        // a capability field a mod never filled (Forge compared it by identity, so its providers answered nothing): no NeoForge capability to ask
        if (!askNeoForge || cap == null || BRIDGING.get().contains(recv)) return LazyOptional.empty();
        if (recv instanceof BlockEntity be && cap.mcc$block != null && be.getLevel() != null) {
            BlockCapability c = cap.mcc$block;
            boolean game = ofTheGame(net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()));
            // Forge's containers answered nothing once they were removed, also to a listener that asks again when its handle ends
            if (game && be.isRemoved()) return LazyOptional.empty();
            return (LazyOptional<T>) handed(be, cap, side, game && cap.mcc$view == null, () -> c.getCapability(be.getLevel(), be.getBlockPos(), be.getBlockState(), be, context(c, side)));
        } else if (recv instanceof Entity e && cap.mcc$entity != null) {
            EntityCapability c = cap.mcc$entity;
            // (a horse gets another inventory with a chest)
            boolean game = cap.mcc$view == null && !(e instanceof net.minecraft.world.entity.animal.horse.AbstractHorse)
                    && ofTheGame(net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()));
            return (LazyOptional<T>) handed(e, cap, side, game, () -> c.getCapability(e, context(c, side)));
        } else if (recv instanceof ItemStack stack && cap.mcc$item != null) {
            ItemCapability c = cap.mcc$item;
            return LazyOptional.ofNullable((T) seen(cap, c.getCapability(stack, context(c, side))));
        }
        return LazyOptional.empty();
    }

    /** What a mod sees of a handler: the handler, or for one of several types a library merged into one the view of that type (null: nothing of the kind). */
    private static Object seen(Object cap, Object instance) {
        return instance != null && cap instanceof Capability<?> c && c.mcc$view != null ? c.mcc$view.apply(instance) : instance;
    }

    private static boolean ofTheGame(net.minecraft.resources.ResourceLocation type) {
        return type != null && "minecraft".equals(type.getNamespace());
    }

    /**
     * The handle of a NeoForge capability of an object. Forge's containers handed out the same {@code LazyOptional} until they were removed or their chunk
     * went, and ended it then: a pipe or proxy that keeps a neighbour's handle learns from that alone that the neighbour is gone. An object of the game
     * ({@code game}) is asked once; one of another mod, or for a type a library merged into another (the handler is the library's, not the game's), every time,
     * as its answer may change, and gets the same handle for the same answer. All of them end with
     * {@link #invalidate}, and a block's also when NeoForge is told that its capabilities changed (the other half of a chest came or went).
     */
    static LazyOptional<?> handed(Object object, Object cap, Direction side, boolean game, java.util.function.Supplier<Object> ask) {
        Attached held = record(object);
        HandedKey key = new HandedKey(cap, side);
        Object state = object instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest ? chest.getBlockState() : null;
        Handed last;
        synchronized (held) {
            last = held.handed.get(key);
            // a client's level is not told of a chest's change
            if (game && last != null && last.handle.isPresent() && (held.changes != null || last.state == state)) return last.handle;
        }
        Object instance = ask.get();
        // the same handler keeps its handle: a view of it is made anew each time
        Object seen = seen(cap, instance);
        LazyOptional<?> made = LazyOptional.ofNullable(seen);
        synchronized (held) {
            last = held.handed.get(key);
            if (last != null && last.handle.isPresent() && instance == last.instance && seen != null) return last.handle;
            if (seen == null) held.handed.remove(key);
            else {
                held.handed.put(key, new Handed(instance, made, state));
                if (held.changes == null && object instanceof BlockEntity be && be.getLevel() instanceof net.minecraft.server.level.ServerLevel level
                        && level.getServer().isSameThread()) {
                    held.changes = () -> {
                        endHanded(held);
                        return true;
                    };
                    level.registerCapabilityListener(be.getBlockPos(), held.changes);
                }
            }
            if (last != null && !game && seen != null) {
                // still good, only no longer the one handed out
                held.earlier.put(last.handle, true);
                last = null;
            }
        }
        if (last != null) last.handle.invalidate();
        return made;
    }

    /** The handle a chest gave for its items and would give again, or null when nobody asked since it stands as it does (Forge's private {@code chestHandler}). */
    public static LazyOptional<?> chestHandle(net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
        Attached held = state(chest);
        if (held == null) return null;
        Object state = chest.getBlockState();
        synchronized (held) {
            if (held.container != null && held.container.isPresent() && held.halfState == state) return held.container;
            for (Direction side : CHEST_SIDES) {
                Handed h = held.handed.get(new HandedKey(legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, side));
                if (h != null && h.handle.isPresent() && h.state == state) return h.handle;
            }
        }
        return null;
    }

    /** Forge's chest answered every side with the one handler; the question without a side comes first. */
    private static final Direction[] CHEST_SIDES = {null, Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    /** A mod wrote {@link #chestHandle}'s field: the next question gets a new handle. The one before stays good for who holds it, until the chest goes. */
    public static void forgetChestHandle(net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
        Attached held = state(chest);
        if (held == null) return;
        synchronized (held) {
            if (held.container != null) held.earlier.put(held.container, true);
            held.container = null;
            for (Direction side : CHEST_SIDES) {
                Handed h = held.handed.remove(new HandedKey(legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER, side));
                if (h != null) held.earlier.put(h.handle, true);
            }
        }
    }

    private static void endHanded(Attached held) {
        List<LazyOptional<?>> gone = new ArrayList<>();
        synchronized (held) {
            for (Handed h : held.handed.values()) gone.add(h.handle);
            gone.addAll(held.earlier.keySet());
            held.handed.clear();
            held.earlier.clear();
        }
        // outside the lock: their listeners ask for the next one
        gone.forEach(LazyOptional::invalidate);
    }

    /**
     * Forge 1.19.2/1.20.1's {@code BaseContainerBlockEntity.getCapability}: {@code ITEM_HANDLER} answered by what the container's
     * {@code createUnSidedHandler} makes ({@link #OWN_HANDLER a mod's own}, else {@link #defaultUnSidedHandler}), made once and kept (until the block
     * entity is removed), ahead of attached providers. A chest answers for both halves. A mod's container block entity that does not answer the capability
     * itself was seen by item pipes through it. A furnace subclass answered a side with Forge's {@code AbstractFurnaceBlockEntity} sided wrappers
     * (up, down, the sides as north). Block entity types of Minecraft itself keep NeoForge's handlers (chests, furnaces: sided ones).
     * Null when this does not apply.
     */
    @SuppressWarnings("unchecked")
    private static <T> LazyOptional<T> defaultContainerHandler(Object recv, Capability<T> cap, Direction side) {
        if (cap != (Object) legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities.ITEM_HANDLER
                || !(recv instanceof net.minecraft.world.level.block.entity.BaseContainerBlockEntity be) || be.isRemoved()) return null;
        LazyOptional<?> given = org.kylebeep.legacyconnector.v1_20_1.migrate.ContainerHandlers1201.given(be, side);
        if (given != null) return given.cast();
        net.minecraft.resources.ResourceLocation type = net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType());
        if (type == null || "minecraft".equals(type.getNamespace())) return null;
        Attached held = record(be);
        if (side != null && be instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity furnace) {
            synchronized (held) {
                if (held.furnace == null) held.furnace = new LazyOptional<?>[] {
                        LazyOptional.ofNullable(new net.neoforged.neoforge.items.wrapper.SidedInvWrapper(furnace, Direction.UP)),
                        LazyOptional.ofNullable(new net.neoforged.neoforge.items.wrapper.SidedInvWrapper(furnace, Direction.DOWN)),
                        LazyOptional.ofNullable(new net.neoforged.neoforge.items.wrapper.SidedInvWrapper(furnace, Direction.NORTH))};
                return (LazyOptional<T>) held.furnace[side == Direction.UP ? 0 : side == Direction.DOWN ? 1 : 2];
            }
        }
        if (be instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest && be.getLevel() != null
                && be.getBlockState().getBlock() instanceof net.minecraft.world.level.block.ChestBlock block) {
            var state = be.getBlockState();
            Object half = state.getValue(net.minecraft.world.level.block.ChestBlock.TYPE) == net.minecraft.world.level.block.state.properties.ChestType.SINGLE ? null
                    : be.getLevel().getBlockEntity(be.getBlockPos().relative(net.minecraft.world.level.block.ChestBlock.getConnectedDirection(state)));
            LazyOptional<?> before = null;
            LazyOptional<T> now;
            synchronized (held) {
                if (held.container != null && held.half != half) {
                    before = held.container; // the other half came or went
                    held.container = null;
                }
                if (held.container == null) {
                    var both = net.minecraft.world.level.block.ChestBlock.getContainer(block, state, be.getLevel(), be.getBlockPos(), true);
                    held.container = LazyOptional.ofNullable(new net.neoforged.neoforge.items.wrapper.InvWrapper(both == null ? chest : both));
                    held.half = half;
                    held.halfState = state;
                }
                now = (LazyOptional<T>) held.container;
            }
            if (before != null) before.invalidate();
            return now;
        }
        return (LazyOptional<T>) containerHandle(be);
    }

    /** The one handle of a container that is no chest: its answer to a question for its items, and what a read of Forge's private {@code itemHandler} gets. */
    public static LazyOptional<?> containerHandle(net.minecraft.world.level.block.entity.BaseContainerBlockEntity be) {
        Attached held = record(be);
        synchronized (held) {
            if (held.container == null) held.container = LazyOptional.ofNullable(unSidedHandler(be));
            return held.container;
        }
    }

    /**
     * Per class, the {@code createUnSidedHandler()} a mod's container (or a mixin into one of the game's) declares. A container may keep its items in that
     * handler and nowhere else (Quark's crate): with another one in its place everything put in was gone at the next question.
     */
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> OWN_HANDLER = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            var own = org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.nearest(type, c -> true, "createUnSidedHandler", IItemHandler.class);
            return own == null ? java.util.Optional.empty() : java.util.Optional.of(own.handle());
        }
    };

    /** {@code container.createUnSidedHandler()}: the container's own handler, else Forge's. */
    public static IItemHandler unSidedHandler(net.minecraft.world.level.block.entity.BaseContainerBlockEntity container) {
        var own = OWN_HANDLER.get(container.getClass());
        return own.isPresent() ? (IItemHandler) org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.invoke(own.get(), container)
                : defaultUnSidedHandler(container);
    }

    /** Forge's own {@code createUnSidedHandler()} bodies: a shulker box from above, a hopper with its cooldown, every other container as it is. */
    public static IItemHandler defaultUnSidedHandler(Object container) {
        if (container instanceof net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity box) {
            return new net.neoforged.neoforge.items.wrapper.SidedInvWrapper(box, Direction.UP);
        }
        if (container instanceof net.minecraft.world.level.block.entity.HopperBlockEntity hopper) {
            return new net.neoforged.neoforge.items.VanillaHopperItemHandler(hopper);
        }
        return new net.neoforged.neoforge.items.wrapper.InvWrapper((net.minecraft.world.Container) container);
    }

    private static Object context(BaseCapability<?, ?> c, Direction side) {
        return c.contextClass() == Direction.class ? side : null;
    }

    // ---- attaching --------------------------------------------------------------------------------------------------------

    /**
     * Forge's {@code ForgeEventFactory.gatherCapabilities(type, object[, parent])}, which an object that holds capabilities itself calls when it is
     * made (a mod's own level or chunk class): the providers {@code AttachCapabilitiesEvent} listeners attach to it (the event fires once per
     * object, as for the layer's own holders), in a dispatcher with the parent; null when nothing was attached and there is no parent, as Forge
     * answered.
     */
    public static CapabilityDispatcher gather(Object object, ICapabilityProvider parent) {
        Map<net.minecraft.resources.ResourceLocation, ICapabilityProvider> caps = Map.of();
        List<Runnable> listeners = List.of();
        Attached a = record(object);
        if (a != null) {
            caps = a.byKey;
            listeners = a.listeners;
        }
        return caps.isEmpty() && parent == null ? null : new CapabilityDispatcher(caps, listeners, parent).keeping(a);
    }

    /**
     * Forge's {@code invalidateCaps()} of an object: the invalidation listeners that came with its attached providers run, and the handles it gave out end. An
     * object nobody asked for a capability has neither.
     */
    public static void invalidate(Object object) {
        Attached a = state(object);
        if (a == null) return;
        a.listeners.forEach(Runnable::run);
        List<LazyOptional<?>> own = new ArrayList<>();
        synchronized (a) {
            if (a.container != null) own.add(a.container);
            if (a.furnace != null) own.addAll(List.of(a.furnace));
            if (a.fields != null) a.fields.end(own);
            a.container = null;
            a.furnace = null;
        }
        own.forEach(LazyOptional::invalidate);
        endHanded(a);
    }

    /** The providers of an object, attaching them on the first query (Forge did it when the object was created; stacks and block entities are too many to hook). */
    private static List<ICapabilityProvider> attached(Object recv) {
        Attached a = record(recv);
        return a == null ? null : a.providers;
    }

    /** The record, made on the first query. The caller must hold it: for a mod's own object the map does not ({@link #ATTACHED}). */
    private static Attached record(Object recv) {
        if (recv == null || recv instanceof ItemStack stack && stack.isEmpty() || unbuilt(recv)) return null;
        Attached a = state(recv);
        return a == null ? attachNow(recv) : a;
    }

    /**
     * Fires Forge's {@code AttachCapabilitiesEvent} for an object once and remembers the providers the listeners added. For a stack the item's own
     * {@code initCapabilities} comes first. Handlers that declare their object type (the generic argument of the event) only see matching objects: the
     * translator puts an {@code instanceof} guard at the head of such handlers, {@code ForgeApi1201.busAddGenericListener} filters the rest.
     */
    public static <T> void attach(T object) {
        if (state(object) == null && !unbuilt(object)) attachNow(object);
    }

    /** Drops what was attached to the object: the next question gathers its capabilities again. */
    public static void forget(Object object) {
        if (object instanceof Holder1201 h) h.legacyconnector$caps(null);
        else (gameObject(object) ? WITHOUT_MIXIN : ATTACHED).remove(object);
    }

    private static <T> Attached attachNow(T object) {
        Attached attached = new Attached();
        List<ICapabilityProvider> providers = attached.providers;
        // before the event: a handler asking for a capability of the object must not attach again
        if (object instanceof Holder1201 h) h.legacyconnector$caps(attached);
        else (gameObject(object) ? WITHOUT_MIXIN : ATTACHED).put(object, attached);
        // a stack's saved provider data (Forge's capNBT): given to initCapabilities and restored once the providers are attached, as Forge did
        net.minecraft.nbt.CompoundTag savedCaps = object instanceof ItemStack stack ? stack.get(org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get()) : null;
        attached.read = savedCaps;
        ICapabilityProvider parent = null;
        if (object instanceof ItemStack stack && stack.getItem() instanceof InitCapabilities1201 init) {
            Object made = init.initCapabilities(stack, savedCaps == null ? null : savedCaps.copy()); // typed Object: no cast, see asProvider
            if (made != null) providers.add(parent = asProvider(made));
        }
        AttachCapabilitiesEvent<T> event = new AttachCapabilitiesEvent<>(baseClass(object), object);
        try {
            NeoForge.EVENT_BUS.post(event);
        } catch (RuntimeException | LinkageError e) {
            attached.incomplete = true;
            CapsSave1201.warn("attach", object, e);
        }
        providers.addAll(event.getCapabilities().values());
        attached.byKey = new java.util.LinkedHashMap<>(event.getCapabilities());
        attached.listeners = List.copyOf(event.getListeners());
        CapabilityDispatcher saved = new CapabilityDispatcher(event.getCapabilities(), List.of(), parent).mcc$incomplete(attached.incomplete);
        if (saved.hasWriters()) {
            attached.saved = saved;
            if (savedCaps != null) {
                try {
                    Throwable failed = saved.mcc$load(savedCaps.copy());
                    if (failed != null) CapsSave1201.warn("load", object, failed);
                } catch (RuntimeException | LinkageError e) {
                    CapsSave1201.warn("load", object, e);
                }
            }
        }
        return attached;
    }

    /**
     * What the event is for, as Forge typed it (28 to 47): each game class that held capabilities named itself to {@code CapabilityProvider}, so a player's
     * event is one of {@code Entity} and mods compare {@code getGenericType()} with that. An object of a mod's own is typed with
     * the class it names there, or with its class.
     */
    static Class<?> baseClass(Object object) {
        return object instanceof net.minecraft.world.entity.Entity ? net.minecraft.world.entity.Entity.class
                : object instanceof ItemStack ? ItemStack.class
                : object instanceof net.minecraft.world.level.block.entity.BlockEntity ? net.minecraft.world.level.block.entity.BlockEntity.class
                : object instanceof net.minecraft.world.level.Level ? net.minecraft.world.level.Level.class
                : object instanceof net.minecraft.world.level.chunk.LevelChunk ? net.minecraft.world.level.chunk.LevelChunk.class
                : object instanceof legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityProvider<?> own ? own.mcc$baseClass()
                : object.getClass();
    }

    private record HandlerProvider(Object made) implements ICapabilityProvider {
        @Override
        @SuppressWarnings("unchecked")
        public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
            boolean answers = cap == (Object) ForgeCapabilities.FLUID_HANDLER && made instanceof IFluidHandler
                    || cap == (Object) ForgeCapabilities.FLUID_HANDLER_ITEM && made instanceof IFluidHandlerItem
                    || cap == (Object) ForgeCapabilities.ITEM_HANDLER && made instanceof IItemHandler
                    || cap == (Object) ForgeCapabilities.ENERGY && made instanceof IEnergyStorage;
            return answers ? LazyOptional.of(() -> (T) made) : LazyOptional.empty();
        }
    }

    /**
     * Writes the saved data of a stack's attached legacy providers into its {@code legacyconnector:forge_caps} component (Forge's {@code ForgeCaps}),
     * before the stack is copied, saved or sent: Forge serialized the providers at those points, which are where the data leaves the stack. A stack
     * whose providers were never attached has nothing newer than its component.
     */
    public static void writeBack(ItemStack stack) {
        Attached a = stack == null || stack.isEmpty() ? null : state(stack);
        if (a == null || a.saved == null) return;
        try {
            net.minecraft.nbt.CompoundTag caps = a.saved.serializeNBT();
            net.minecraft.core.component.DataComponentType<net.minecraft.nbt.CompoundTag> type = org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get();
            if (caps.isEmpty()) {
                if (stack.has(type)) stack.remove(type);
            } else if (!caps.equals(stack.get(type))) {
                stack.set(type, caps);
            }
        } catch (RuntimeException | LinkageError e) {
            CapsSave1201.warn("save", stack, e);
        }
    }

    /** Gives what the stack's {@code forge_caps} component holds to the providers attached to it already (those attached later read it then). */
    public static void readAgain(ItemStack stack) {
        Attached a = stack == null || stack.isEmpty() ? null : state(stack);
        net.minecraft.nbt.CompoundTag caps = a == null || a.saved == null ? null : stack.get(org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get());
        if (caps == null) return;
        try {
            Throwable failed = a.saved.mcc$load(caps.copy());
            if (failed != null) CapsSave1201.warn("load", stack, failed);
        } catch (RuntimeException | LinkageError e) {
            CapsSave1201.warn("load", stack, e);
        }
    }

    /**
     * Whether two stacks of one item are the same as Forge 1.16.5 to 1.20.1 saw it ({@code isSameItemSameTags}, {@code ItemEntity.areMergable}): the same
     * data, and attached providers that would save the same now. The {@code forge_caps} component only holds what was last written, so two stacks whose
     * providers changed since then looked alike, merged, and one's data was gone. Null when neither stack has such data: the game's own answer stands.
     */
    public static Boolean sameStack(ItemStack a, ItemStack b) {
        if (a == b || a.isEmpty() || b.isEmpty() || !org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.isBound()) return null;
        var type = org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get();
        if (!hasSaved(a, type) && !hasSaved(b, type)) return null;
        return a.getComponentsPatch().forget(t -> t == type).equals(b.getComponentsPatch().forget(t -> t == type)) && capsCompatible(a, b);
    }

    /**
     * Forge's private {@code ItemStack.capNBT}, which mods read to tell stacks apart: the provider data the stack was made with (read from a file, or its
     * original's when it was copied), null for a new one. What its providers hold now is not in it, as in Forge: once they are attached it is what the
     * component held then.
     */
    public static net.minecraft.nbt.CompoundTag capNbt(ItemStack stack) {
        if (stack == null || stack.isEmpty() || !org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.isBound()) return null;
        Attached a = state(stack);
        net.minecraft.nbt.CompoundTag caps = a != null ? a.read : stack.get(org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get());
        return caps == null ? null : caps.copy();
    }

    /** A write of {@code ItemStack.capNBT}: the data the stack's providers get when they are attached. */
    public static void capNbt(ItemStack stack, net.minecraft.nbt.CompoundTag data) {
        if (stack == null || stack.isEmpty() || !org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.isBound()) return;
        Attached a = state(stack);
        if (a != null) {
            a.read = data == null ? null : data.copy();
            return;
        }
        var type = org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get();
        if (data == null || data.isEmpty()) stack.remove(type);
        else stack.set(type, data.copy());
    }

    /**
     * Forge's {@code serializeCaps()} of a game object: what its providers would save now, null when it has none. Mods that keep a stack as item, tag and
     * capability data (a storage network's keys) make the stack again with it. Data of a mod that is not installed is handed out as it was read.
     */
    public static net.minecraft.nbt.CompoundTag serializeCaps(Object object) {
        Attached a = record(object);
        if (a == null) return null;
        if (a.saved != null) return a.saved.serializeNBT();
        net.minecraft.nbt.CompoundTag kept = object instanceof ItemStack stack ? capNbt(stack) : a.absent == null ? null : a.absent.copy();
        return kept != null || a.providers.isEmpty() ? kept : new net.minecraft.nbt.CompoundTag();
    }

    /** Forge's {@code deserializeCaps(tag)} of a game object: its providers take the data. */
    public static void deserializeCaps(Object object, net.minecraft.nbt.CompoundTag data) {
        Attached a = record(object);
        if (a == null || a.saved == null || data == null) return;
        Throwable failed = a.saved.mcc$load(data.copy());
        if (failed != null) CapsSave1201.warn("load", object, failed);
    }

    /** Forge's {@code areCapsCompatible} of a game object with another one, or with another one's dispatcher. */
    public static boolean areCapsCompatible(Object object, Object other) {
        if (object instanceof ItemStack a && other instanceof ItemStack b) return capsCompatible(a, b);
        CapabilityDispatcher first = gather(object, null), second = other instanceof CapabilityDispatcher d ? d : other == null ? null : gather(other, null);
        return first != null ? first.areCompatible(second) : second == null || second.areCompatible(null);
    }

    private static boolean hasSaved(ItemStack stack, net.minecraft.core.component.DataComponentType<?> type) {
        Attached a = state(stack);
        return a != null && a.saved != null || stack.has(type);
    }

    /** Forge's {@code areCapsCompatible} of two stacks. A stack nobody asked for a capability yet gets its providers now: Forge attached them when it was made. */
    public static boolean capsCompatible(ItemStack a, ItemStack b) {
        if (a == b) return true;
        attached(a);
        attached(b);
        CapabilityDispatcher first = saved(a), second = saved(b);
        if (first != null && second != null) {
            try {
                return first.areCompatible(second);
            } catch (RuntimeException | LinkageError e) {
                CapsSave1201.warn("compare", a, e);
                return false; // two stacks too many are better than one item's data lost
            }
        }
        if (first != null || second != null) return false;
        // data of a mod that is not installed: kept in the component, and kept apart
        var type = org.kylebeep.legacyconnector.core.data.CompatComponents.FORGE_CAPS.get();
        return java.util.Objects.equals(a.get(type), b.get(type));
    }

    /** Whether the providers of the object are not all there: a listener of the attach event threw. */
    static boolean incomplete(Object object) {
        Attached a = state(object);
        return a != null && a.incomplete;
    }

    static net.minecraft.nbt.CompoundTag absent(Object object) {
        Attached a = state(object);
        return a == null ? null : a.absent;
    }

    static void absent(Object object, net.minecraft.nbt.CompoundTag data) {
        Attached a = state(object);
        if (a != null) a.absent = data.isEmpty() ? null : data;
    }

    /** The serializable providers attached to an object, by their ids (what Forge saved as {@code ForgeCaps}), or null. */
    static CapabilityDispatcher saved(Object object) {
        Attached a = state(object);
        return a == null ? null : a.saved;
    }

    private static final ThreadLocal<Boolean> DELEGATING = new ThreadLocal<>();

    /**
     * The object a mod handed over as a capability provider, as one. Forge 1.20.1's fluid container templates ({@code FluidHandlerItemStack},
     * {@code FluidHandlerItemStackSimple}, {@code FluidBucketWrapper}) were providers themselves, answering {@code FLUID_HANDLER_ITEM} with
     * the handler; the translator renames them to NeoForge's templates, which are only handlers, so a mod's {@code initCapabilities} returning
     * one reached the layer as a non-provider (a ClassCastException when a stack was asked for a capability). Such a handler answers that
     * capability again. Forge 1.20.1 also made the game objects providers (stacks, entities, block entities, levels, chunks): handed over
     * as one, such an object answers through the layer's own lookup. Anything else answers nothing.
     */
    /** {@code o instanceof ICapabilityProvider} as Forge 1.20.1 answered it: a provider, or a game object Forge made one (see {@link #asProvider}). */
    public static boolean isProvider(Object o) {
        return o instanceof ICapabilityProvider || gameObject(o);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ICapabilityProvider asProvider(Object o) {
        if (o == null || o instanceof ICapabilityProvider) return (ICapabilityProvider) o;
        if (gameObject(o)) {
            return new ICapabilityProvider() {
                @Override
                public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                    // a provider standing for the object it is attached to would ask itself again
                    if (DELEGATING.get() == Boolean.TRUE) return LazyOptional.empty();
                    DELEGATING.set(Boolean.TRUE);
                    try {
                        return Caps1201.getCapability(o, cap, side);
                    } finally {
                        DELEGATING.remove();
                    }
                }
            };
        }
        // a handler the mod returned (Forge's handler templates were providers of themselves): it answers the capabilities of its type
        return new HandlerProvider(o);
    }

    /** Implemented (by the translator) by every item class that declares Forge's {@code initCapabilities(stack, nbt)}. */
    public interface InitCapabilities1201 {
        ICapabilityProvider initCapabilities(ItemStack stack, net.minecraft.nbt.CompoundTag nbt);
    }

    /** The provider an item's {@code initCapabilities} made for a stack (for the NeoForge-side bridge), or null. */
    public static ICapabilityProvider itemProvider(ItemStack stack) {
        List<ICapabilityProvider> list = attached(stack);
        if (list == null || list.isEmpty()) return null;
        return new ICapabilityProvider() {
            @Override
            public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                for (ICapabilityProvider p : list) {
                    LazyOptional<T> lo = p.getCapability(cap, side);
                    if (lo.isPresent()) return lo;
                }
                return LazyOptional.empty();
            }
        };
    }

    /** Forge's protected {@code getCapabilities()} of a mod's own block entity: the providers attached to it, null when there are none. */
    public static CapabilityDispatcher blockEntityCapabilities(BlockEntity blockEntity) {
        return gather(blockEntity, null);
    }

    /** Forge's protected {@code serializeCaps()} of a mod's own block entity: what its attached providers save, null when there are none. */
    public static net.minecraft.nbt.CompoundTag blockEntitySerializeCaps(BlockEntity blockEntity) {
        CapabilityDispatcher caps = gather(blockEntity, null);
        return caps == null ? null : caps.serializeNBT();
    }
}
