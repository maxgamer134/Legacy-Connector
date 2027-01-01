package org.kylebeep.legacyconnector.v1_7_10.bridge;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import legacyconnector.v1_7_10.net.minecraft.entity.Entity;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerClient;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.fml.loading.FMLEnvironment;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy views of modern entities. One view per modern entity (weakly cached) so that legacy identity checks
 * ({@code entity == player}) and per-entity legacy state keep working.
 */
public final class EntityBridge {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Entities");
    /**
     * Identity-keyed (Guava weak keys compare by ==): Minecraft's Entity.equals compares ids, and in singleplayer the
     * client and server players share one, which handed the client the server player's view (and vice versa).
     */
    private static final Map<net.minecraft.world.entity.Entity, Entity> VIEWS = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    static {
        org.kylebeep.legacyconnector.core.ViewSweeper.register("1.7.10 entity", VIEWS,
                org.kylebeep.legacyconnector.core.ViewLiveness::entityGone);
    }
    private static final java.util.Set<Class<?>> WARNED_HOSTLESS = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private static final java.util.concurrent.atomic.AtomicInteger CLIENT_ENTITY_IDS = new java.util.concurrent.atomic.AtomicInteger(-1000);

    /** Where extended properties of vanilla entities (players) are kept in the modern persistent data. */
    public static final String EXTENDED_KEY = "LegacyConnectorExtended";

    private EntityBridge() {}

    /** Saves the extended properties of every vanilla entity view (world saves, logouts, server stop). */
    public static void registerSaving() {
        org.kylebeep.legacyconnector.core.EntityLegacyData.keep(modern -> {
            saveExtended(modern);
            saveAttributes(modern);
        }, modern -> {
            // the view was made before the entity's data was read
            Entity view = VIEWS.get(modern);
            if (view != null && !view.mcc$hosted()) readSaved(view, modern);
            readAttributes(view, modern);
        });
        // only one that a mod knows has anything to take along
        org.kylebeep.legacyconnector.core.EntityLegacyData.keepTravelling((old, copy) -> {
            Entity view = existing(old);
            if (view != null && wrap(copy) instanceof Entity arrived) arrived.mcc$travelledFrom(view);
        });
        var bus = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> saveExtended(e.getEntity()));
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> saveAllExtended());
        bus.addListener((net.neoforged.neoforge.event.level.LevelEvent.Save e) -> saveAllExtended());
    }

    private static void saveAllExtended() {
        java.util.List<net.minecraft.world.entity.Entity> entities;
        synchronized (VIEWS) {
            entities = new java.util.ArrayList<>(VIEWS.keySet());
        }
        for (var e : entities) saveExtended(e);
    }

    /** Writes the extended properties of a vanilla entity's view into its persistent data (before it is saved). */
    public static void saveExtended(net.minecraft.world.entity.Entity modern) {
        Entity view = VIEWS.get(modern);
        if (view == null || view.mcc$hosted() || !view.mcc$hasExtended()) return;
        var tag = new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound();
        view.mcc$saveExtended(tag);
        modern.getPersistentData().put(EXTENDED_KEY, tag.mcc$modern());
    }

    /** Attributes only a mod knows, of the game's mobs and of mods' own: the modern entity does not write them. */
    static void saveAttributes(net.minecraft.world.entity.Entity modern) {
        if (VIEWS.get(modern) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase living) living.mcc$saveOwnAttributes(modern.getPersistentData());
    }

    /** Not on a client. A mob without a world is read as well: what is not read would be written over at the next save. */
    static void readAttributes(Entity view, net.minecraft.world.entity.Entity modern) {
        if (view instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase living && (modern.level() == null || !modern.level().isClientSide())) living.mcc$loadOwnAttributes(modern.getPersistentData());
    }

    /** The legacy view of a modern entity if one exists already (never creates one). */
    public static Entity knownView(net.minecraft.world.entity.Entity modern) {
        if (modern == null) return null;
        if (org.kylebeep.legacyconnector.core.perf.Perf.ENTITY_VIEW_CACHE && modern instanceof org.kylebeep.legacyconnector.core.perf.LegacySlot slot
                && slot.legacyconnector$slot1710() instanceof Entity known) {
            return known;
        }
        return recorded(modern);
    }

    /** The modern player a mod subclass of the player class (a coremod's class swap) is being constructed as a view of, on this thread. */
    private static final ThreadLocal<net.minecraft.world.entity.Entity> VIEW_BINDING = new ThreadLocal<>();

    /**
     * Runs a legacy constructor of a mod class that extends a shim player class (the class swap): the shim's base constructors adopt {@code modern}
     * instead of making a stand-in fake player. Returns what the constructor made.
     */
    public static Object construct(net.minecraft.world.entity.Entity modern, java.util.concurrent.Callable<?> constructor) throws ReflectiveOperationException {
        var previous = VIEW_BINDING.get();
        VIEW_BINDING.set(modern);
        try {
            return constructor.call();
        } catch (ReflectiveOperationException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ReflectiveOperationException(e);
        } finally {
            if (previous != null) VIEW_BINDING.set(previous);
            else VIEW_BINDING.remove();
        }
    }

    /** Called by the shim player constructors: the modern player being viewed by the class a swap constructs (read once), or null. */
    public static net.minecraft.world.entity.Entity takeViewBinding() {
        var m = VIEW_BINDING.get();
        if (m != null) VIEW_BINDING.remove();
        return m;
    }

    /** The views being constructed, by thread. */
    private static final org.kylebeep.legacyconnector.core.FirstView<net.minecraft.world.entity.Entity, Entity> MAKING =
            new org.kylebeep.legacyconnector.core.FirstView<>(VIEWS);

    /** The mod classes among the views of entities that host nothing (see {@link #wanted}). */
    private static final org.kylebeep.legacyconnector.core.EntityViewSearch.OwnViews OWN_VIEWS = new org.kylebeep.legacyconnector.core.EntityViewSearch.OwnViews();

    private static void noteClass(net.minecraft.world.entity.Entity modern, Entity view) {
        if (!(modern instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost)) OWN_VIEWS.note(view.getClass());
    }

    /** Hosts and views for {@link org.kylebeep.legacyconnector.core.EntityViewSearch}. */
    public static final org.kylebeep.legacyconnector.core.EntityViewSearch.Views<net.minecraft.world.entity.Entity, Entity> SEARCH =
            new org.kylebeep.legacyconnector.core.EntityViewSearch.Views<>() {
                @Override
                public Entity hosted(net.minecraft.world.entity.Entity modern) {
                    return modern instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost h ? h.mcc$legacy() : null;
                }

                @Override
                public Entity view(net.minecraft.world.entity.Entity modern) {
                    return wrap(modern);
                }
            };

    /** Which entities that host nothing can have a view of the legacy class {@code type}. */
    public static org.kylebeep.legacyconnector.core.EntityViewSearch.Wanted wanted(Class<?> type) {
        boolean player = legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class.isAssignableFrom(type);
        // a swapped class is only known once its view is made: players always, other entities when a coremod swapped one
        boolean hostsOnly = !player && !org.kylebeep.legacyconnector.core.swap.ClassSwaps.NON_PLAYER && OWN_VIEWS.none(type);
        return new org.kylebeep.legacyconnector.core.EntityViewSearch.Wanted(player ? Player.class : modernBase(type), hostsOnly);
    }

    /** The modern class every entity has that is, or whose view is, of the legacy class {@code type} (living entities are hosted by mobs). */
    public static Class<? extends net.minecraft.world.entity.Entity> modernBase(Class<?> type) {
        return legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase.class.isAssignableFrom(type) ? LivingEntity.class : net.minecraft.world.entity.Entity.class;
    }

    public static Entity wrap(net.minecraft.world.entity.Entity modern) {
        if (modern == null) return null;
        if (modern instanceof org.kylebeep.legacyconnector.core.host.LegacyPartEntity part && part.legacy() instanceof Entity legacy) return legacy;
        // perf.entityViewCache: the view kept on the entity (wrapped for every legacy event and callback of every entity each tick);
        // VIEWS stays the record of the views of all entities that are no hosts (saving, sweeping), the field only mirrors it
        if (org.kylebeep.legacyconnector.core.perf.Perf.ENTITY_VIEW_CACHE && modern instanceof org.kylebeep.legacyconnector.core.perf.LegacySlot slot
                && slot.legacyconnector$slot1710() instanceof Entity known) {
            return known;
        }
        if (modern instanceof org.kylebeep.legacyconnector.core.LegacyFakePlayers.Made own && own.view instanceof Entity mods) return mods;
        Entity view = recorded(modern);
        if (view != null) {
            remember(modern, view);
            return view;
        }
        // while its view is being constructed the entity has none yet: 1.7.10 code run by the constructor (a coremod's constructor insertion,
        // CoremodConstructorTails) saw the object only as `this`, never through the game (Minecraft.thePlayer was set after the player was
        // constructed; Smart Moving resets its options when it is still null), and a lookup here would construct another view, endlessly
        if (!MAKING.begin(modern)) return null;
        try {
            view = create(modern);
        } catch (Throwable t) {
            MAKING.failed(modern);
            throw t;
        }
        noteClass(modern, view);
        Entity counts = MAKING.settle(modern, view);
        remember(modern, counts);
        if (counts != view) return counts; // another thread was faster: its view has the properties
        // Legacy fired EntityConstructing for every entity; mods attach attributes and extended properties here.
        view.mcc$fireConstructing();
        readSaved(view, modern);
        readAttributes(view, modern);
        return view;
    }

    /** Gives a view the extended properties kept in the persistent data; asked also when they saved nothing (mods set their defaults there). */
    public static void readSaved(Entity view, net.minecraft.world.entity.Entity modern) {
        var persistent = modern.getPersistentData();
        boolean stored = persistent.contains(EXTENDED_KEY, 10);
        var reading = org.kylebeep.legacyconnector.core.EntityLegacyData.Reading.of(modern, EXTENDED_KEY);
        if (reading == null && !stored && !org.kylebeep.legacyconnector.core.AbsentModData.any(persistent)) return;
        // also without any property: what a missing mod saved is put aside before the player dies or it is written over
        var saved = org.kylebeep.legacyconnector.core.AbsentModData.extended(persistent, persistent.getCompound(EXTENDED_KEY), view.mcc$extendedIds());
        if (!saved.isEmpty()) persistent.put(EXTENDED_KEY, saved); // what came back stays, should the data be read again
        if (reading != null) {
            var tag = view.mcc$hasExtended() ? reading.take(saved) : null;
            if (tag != null) view.mcc$loadExtended(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(tag));
        } else if (view.mcc$hasExtended() && (stored || !saved.isEmpty())) view.mcc$loadExtended(new legacyconnector.v1_7_10.net.minecraft.nbt.NBTTagCompound(saved));
    }

    /** The view already made for a modern entity, or null (no view is created). */
    public static Entity existing(net.minecraft.world.entity.Entity modern) {
        if (modern instanceof org.kylebeep.legacyconnector.core.LegacyFakePlayers.Made own && own.view instanceof Entity mods) return mods;
        return knownView(modern);
    }

    private static Entity create(net.minecraft.world.entity.Entity modern) {
        if (modern instanceof net.neoforged.neoforge.common.util.FakePlayer fp) return new legacyconnector.v1_7_10.net.minecraftforge.common.util.FakePlayer(fp);
        if (modern instanceof Player swappedPlayer) {
            // a coremod made the game construct a mod subclass of the player class: the legacy view is an instance of it
            Entity swapped = PlayerSwaps1710.view(swappedPlayer);
            if (swapped != null) return swapped;
        }
        if (modern instanceof ServerPlayer sp) return new EntityPlayerMP(sp);
        if (modern instanceof Player p) {
            if (!p.level().isClientSide()) return new EntityPlayerClient(p);
            // The local player is a LocalPlayer (client class); compare by name to keep this class server-safe.
            boolean local = false;
            for (Class<?> c = p.getClass(); c != null && !local; c = c.getSuperclass()) {
                local = c.getName().equals("net.minecraft.client.player.LocalPlayer");
            }
            return local ? new legacyconnector.v1_7_10.net.minecraft.client.entity.EntityClientPlayerMP(p)
                    : new legacyconnector.v1_7_10.net.minecraft.client.entity.EntityOtherPlayerMP(p);
        }
        if (org.kylebeep.legacyconnector.core.swap.ClassSwaps.NON_PLAYER) {
            // a coremod made the game construct a mod subclass of this entity's class (dormant unless a swap names a class other than a player's)
            Entity swapped = PlayerSwaps1710.view(modern);
            if (swapped != null) return swapped;
        }
        if (modern instanceof ItemEntity item) return new EntityItem(item);
        if (modern instanceof net.minecraft.world.entity.ExperienceOrb orb) return new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityXPOrb(orb);
        if (modern instanceof net.minecraft.world.entity.npc.Villager villager) return new VillagerView(villager);
        if (modern instanceof net.minecraft.world.entity.vehicle.AbstractMinecartContainer cart) return new MinecartContainerView(cart);
        if (modern instanceof net.minecraft.world.entity.vehicle.AbstractMinecart cart) return new MinecartView(cart);
        if (modern instanceof net.minecraft.world.entity.vehicle.Boat boat) return new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityBoat(boat);
        if (modern instanceof net.minecraft.world.entity.decoration.ItemFrame frame) return new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItemFrame(frame);
        if (modern instanceof net.minecraft.world.entity.decoration.Painting painting) return new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityPainting(painting);
        if (modern instanceof net.minecraft.world.entity.decoration.LeashFenceKnotEntity knot) return new legacyconnector.v1_7_10.net.minecraft.entity.EntityLeashKnot(knot);
        if (modern instanceof net.minecraft.world.entity.item.FallingBlockEntity falling) return new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityFallingBlock(falling);
        if (modern instanceof net.minecraft.world.entity.boss.enderdragon.EndCrystal crystal) return new legacyconnector.v1_7_10.net.minecraft.entity.item.EntityEnderCrystal(crystal);
        if (modern instanceof net.minecraft.world.entity.LightningBolt bolt) return new legacyconnector.v1_7_10.net.minecraft.entity.effect.EntityLightningBolt(bolt);
        if (modern instanceof net.minecraft.world.entity.projectile.AbstractArrow arrow && !(modern instanceof net.minecraft.world.entity.projectile.ThrownTrident)) {
            return new legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow(arrow);
        }
        if (modern instanceof net.minecraft.world.entity.projectile.FishingHook hook) return new legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityFishHook(hook);
        if (modern instanceof LivingEntity living) {
            Entity typed = VanillaMobViews.create(living);
            return typed != null ? typed : new LivingView(living);
        }
        if (modern instanceof net.minecraft.world.entity.boss.EnderDragonPart part && wrap(part.parentMob) instanceof legacyconnector.v1_7_10.net.minecraft.entity.boss.EntityDragon dragon) {
            var known = dragon.mcc$part(part);
            if (known != null) return known;
        }
        Entity thing = org.kylebeep.legacyconnector.v1_7_10.entity.VanillaThings1710.create(modern);
        return thing != null ? thing : new View(modern);
    }

    /** Registers an existing legacy object as the view of a freshly created modern entity. */
    public static void bind(Entity legacy, net.minecraft.world.entity.Entity modern) {
        legacy.mcc$entity = modern;
        noteClass(modern, legacy);
        if (modern instanceof org.kylebeep.legacyconnector.core.LegacyFakePlayers.Made made) {
            made.calls(org.kylebeep.legacyconnector.v1_7_10.entity.PlayerCalls1710.of(legacy));
        }
        if (modern instanceof org.kylebeep.legacyconnector.core.LegacyFakePlayers.Made own && own.single()) own.view = legacy;
        else record(modern, legacy);
    }

    /** {@code arrived} is the entity in another level that {@code legacy} went there as: the object stands for it from here on. Null when it did not go. */
    public static net.minecraft.world.entity.Entity followed(Entity legacy, net.minecraft.world.entity.Entity arrived) {
        if (arrived == null) return null;
        if (legacy.mcc$entity != arrived) bind(legacy, arrived);
        Entity.mcc$set$worldObj(legacy, World.mcc$wrap(arrived.level())); // not a stand-in for the world it left
        return arrived;
    }

    /** The legacy entity a host was made for; null for the game's own entities, and while the host is being made. */
    private static Entity own(net.minecraft.world.entity.Entity modern) {
        return modern instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost host ? host.mcc$legacy() : null;
    }

    /** The view an entity has, or null: from the map, else the host's own. */
    private static Entity recorded(net.minecraft.world.entity.Entity modern) {
        Entity view = VIEWS.get(modern);
        return view != null ? view : own(modern);
    }

    /**
     * Records a view. The value of an entry holds its key, so a host, which knows its own, gets none: a mob that a mod builds and throws away would be
     * kept until a sweep. What was recorded while the host was being made goes.
     */
    private static void record(net.minecraft.world.entity.Entity modern, Entity view) {
        if (own(modern) == view) {
            VIEWS.remove(modern);
            remember(modern, view);
        } else if (MAKING.bind(modern, view)) {
            remember(modern, view);
        }
    }

    /** Mirrors the recorded view into the entity's own field (perf.entityViewCache). */
    private static void remember(net.minecraft.world.entity.Entity modern, Entity view) {
        if (org.kylebeep.legacyconnector.core.perf.Perf.ENTITY_VIEW_CACHE && modern instanceof org.kylebeep.legacyconnector.core.perf.LegacySlot slot) slot.legacyconnector$setSlot1710(view);
    }

    public static boolean spawn(World world, Entity entity) {
        return spawn(world, entity, true);
    }

    /** {@code event}: whether a server level posts the join event for it ({@code Chunk.addEntity} had none, {@code spawnEntityInWorld} posted it). */
    public static boolean spawn(World world, Entity entity, boolean event) {
        // the level object only (entity lookup, host creation); the entity is added through world.mcc$level(), the generation region while generating
        Level level = world.mcc$levelObject();
        if (level == null) return false;
        // a mod's own plain arrow entity is shot as a vanilla arrow (ModArrows1710)
        if (org.kylebeep.legacyconnector.v1_7_10.entity.ModArrows1710.replace(entity, level)) return true;
        if (!given(world, entity)) return false;
        org.kylebeep.legacyconnector.core.LevelMoves.arrive(level, entity.mcc$entity);
        // 1.7.10 added a dead entity and dropped it on the next tick; the modern level refuses it (and logs every attempt).
        if (entity.mcc$entity.isRemoved()) return false;
        if (level instanceof net.minecraft.server.level.ServerLevel sl && sl.getEntity(entity.mcc$entity.getUUID()) == entity.mcc$entity) return true;
        // A player a mod moves to another world by hand (Mystcraft's linking: respawn packet, removed from the old world's
        // lists, position set, then spawned into the new world): the modern player changes level here, at that position.
        if (entity.mcc$entity instanceof ServerPlayer sp && level instanceof ServerLevel target && sp.level() != target) {
            sp.teleportTo(target, sp.getX(), sp.getY(), sp.getZ(), sp.getYRot(), sp.getXRot());
            return true;
        }
        if (entity.mcc$hosted() && !level.isClientSide()) {
            ((org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) entity.mcc$entity).mcc$syncWatcher(entity.mcc$dataWatcher().mcc$toTag());
        }
        // a client world refuses addFreshEntity (the server sends entities); 1.6.4 mods spawn client-side helpers themselves (Crafting
        // Dead's hit boxes around every mob, the targets of its client-side bullet ray trace)
        if (level.isClientSide() && addOnClient(level, entity.mcc$entity)) return true;
        var target = world.mcc$level();
        if (org.kylebeep.legacyconnector.core.worldgen.RegionChunks.spawnedInPreview(target, entity.mcc$entity)) return true;
        // one the region's step may not write: its chunk may be finished, and the stand-in the game hands out for it drops entities
        if (DeferredGenWrites.beyond(target, entity.mcc$entity)) {
            var region = (net.minecraft.server.level.WorldGenRegion) target;
            var modern = entity.mcc$entity;
            if (level instanceof ServerLevel sl && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, modern.getBlockX() >> 4, modern.getBlockZ() >> 4)
                    && GeneratedEntities1710.spawnedFar(sl, entity)) return true; // the generator looked for one there first
            org.kylebeep.legacyconnector.core.worldgen.GenerationTraders.deferTrades(target, modern);
            boolean kept = DeferredGenWrites.entity(region, modern);
            if (kept) GeneratedEntities1710.spawned(region.getLevel(), entity);
            return kept;
        }
        // A generator that spawns outside the chunks of its generation region (CandyCraft's underground village places its villagers
        // across a chunk border): 1.7.10 loaded that chunk; the region throws "Requested chunk unavailable". The entity joins the real
        // level on the server thread instead, where its chunk loads as any other entity's would.
        if (target instanceof net.minecraft.world.level.WorldGenLevel region && !(target instanceof ServerLevel) && level instanceof ServerLevel sl
                && !org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, net.minecraft.core.SectionPos.blockToSectionCoord(entity.mcc$entity.getBlockX()),
                        net.minecraft.core.SectionPos.blockToSectionCoord(entity.mcc$entity.getBlockZ()))) {
            if (GeneratedEntities1710.spawnedFar(sl, entity)) return true; // the generator looked for one there first
            var e = entity.mcc$entity;
            sl.getServer().execute(() -> {
                if (!e.isRemoved() && sl.getEntity(e.getUUID()) == null) sl.addFreshEntity(e);
            });
            return true;
        }
        // 1.7.10 took a second entity with a UUID already in the world (a copy rebuilt from saved NBT next to its original: captured,
        // cloned or moved mobs); the modern level refuses it and the entity is lost. The copy gets a UUID of its own, as spawn eggs do.
        if (target instanceof ServerLevel sl) {
            var same = sl.getEntity(entity.mcc$entity.getUUID());
            if (same != null && same != entity.mcc$entity && !same.isRemoved()) entity.mcc$entity.setUUID(java.util.UUID.randomUUID());
        }
        org.kylebeep.legacyconnector.core.worldgen.GenerationTraders.deferTrades(target, entity.mcc$entity);
        boolean added = event || !(target instanceof ServerLevel server) ? target.addFreshEntity(entity.mcc$entity) : addWithoutEvent(server, entity.mcc$entity);
        if (added && target instanceof ServerLevel server) {
            // riders the mob got while it was not in the level yet (EntityLiving.mcc$addRider) come with it, as with the game's own spawning
            for (var rider : java.util.List.copyOf(entity.mcc$entity.getPassengers())) if (!rider.isAddedToLevel() && !rider.isRemoved()) server.addFreshEntityWithPassengers(rider);
        }
        if (added && target instanceof net.minecraft.world.level.WorldGenLevel region && !(target instanceof ServerLevel)) {
            DeferredGenWrites.entityAdded(region, entity.mcc$entity);
            GeneratedEntities1710.spawned(region.getLevel(), entity);
        }
        return added;
    }

    /** Gives the entity the game's entity that stands for it, if it has none yet, and notes the pair. False: there is none for it. */
    private static boolean given(World world, Entity entity) {
        if (entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.projectile.EntityArrow arrow) arrow.mcc$beforeSpawn();
        if (entity.mcc$entity == null) {
            // Constructed without a world (or before the world was known): give it a host now.
            var host = org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.adopt(entity, world);
            if (host == null) {
                if (WARNED_HOSTLESS.add(entity.getClass())) {
                    LOG.warn("Legacy entity {} could not be given a modern host", entity.getClass().getName());
                }
                return false;
            }
            entity.mcc$hosted(host.mcc$self());
        }
        noteClass(entity.mcc$entity, entity);
        record(entity.mcc$entity, entity);
        org.kylebeep.legacyconnector.core.EntityKinds.spawning(entity.mcc$entity);
        return true;
    }

    /**
     * The entities a generator put into the chunk it made ({@code Chunk.addEntity}) go into the game's chunk: 1.7.10 let them join the world, with the join
     * event, when that chunk was loaded. As with every entity made during generation, the chunk keeps what the entity saves and the world makes it from that.
     */
    public static void intoChunk(net.minecraft.world.level.chunk.ProtoChunk chunk, legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk made) {
        var hosts = new java.util.LinkedHashSet<net.minecraft.world.entity.Entity>();
        for (var section : legacyconnector.v1_7_10.net.minecraft.world.chunk.Chunk.mcc$get$entityLists(made)) {
            if (section == null) continue;
            for (Object o : java.util.List.copyOf(section)) {
                if (!(o instanceof Entity entity)) continue;
                World own = Entity.mcc$get$worldObj(entity), world = own != null && own.mcc$levelObject() != null ? own : made.worldObj;
                try {
                    if (world == null || world.mcc$levelObject() == null || !given(world, entity)) continue;
                    if (entity.mcc$hosted()) ((org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) entity.mcc$entity).mcc$syncWatcher(entity.mcc$dataWatcher().mcc$toTag());
                    hosts.add(entity.mcc$entity);
                } catch (RuntimeException | LinkageError e) {
                    org.kylebeep.legacyconnector.core.worldgen.GenerationFailures.report(LOG, "an entity its generator placed", entity, chunk.getPos().toString(), e);
                }
            }
        }
        org.kylebeep.legacyconnector.core.worldgen.GeneratedEntities.keep(chunk, hosts, (entity, e) -> org.kylebeep.legacyconnector.core.worldgen.GenerationFailures
                .report(LOG, "an entity its generator placed", entity, chunk.getPos().toString(), e));
    }

    private static boolean addWithoutEvent(ServerLevel level, net.minecraft.world.entity.Entity modern) {
        if (!level.entityManager.addNewEntityWithoutEvent(modern)) return false;
        modern.onAddedToLevel();
        // what the layer itself does on the join event
        DimensionPhysics1710.joined(modern, level);
        CoremodSitesMobs.joined(modern);
        return true;
    }

    /** Where the End's provider puts who comes from another world ({@code getEntrancePortalLocation}); null for any other journey. */
    public static net.minecraft.core.BlockPos endEntrance(net.minecraft.world.level.Level from, net.minecraft.world.level.Level target) {
        if (!org.kylebeep.legacyconnector.core.LegacyTravel.entersEnd(from, target)) return null;
        var provider = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$get$provider(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(target));
        var place = provider == null ? null : provider.getEntrancePortalLocation();
        return place == null ? null : new net.minecraft.core.BlockPos(place.posX, place.posY, place.posZ);
    }

    /** {@code Entity.travelToDimension}: the target world's own teleporter places the traveller, at a nether portal it finds or builds. */
    public static void travelToDimension(Entity entity, int dimension) {
        if (org.kylebeep.legacyconnector.v1_7_10.entity.PortalTravel1710.onward(entity, dimension)) return;
        if (entity.mcc$entity == null || !(entity.mcc$entity.level() instanceof ServerLevel current)) return;
        var target = DimensionBridge.level(current.getServer(), dimension);
        if (target == null || target == current || current.dimension() == net.minecraft.world.level.Level.END || target.dimension() == net.minecraft.world.level.Level.END
                || !(legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(target) instanceof legacyconnector.v1_7_10.net.minecraft.world.WorldServer world)) {
            moveToDimension(entity, dimension);
            return;
        }
        var travel = legacyconnector.v1_7_10.net.minecraft.server.MinecraftServer.mcc$wrap(current.getServer()).getConfigurationManager();
        if (entity.mcc$entity instanceof ServerPlayer player && entity instanceof legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP legacy) {
            travel.transferPlayerToDimension(legacy, dimension, world.getDefaultTeleporter());
            // no portal could be built (outside the world's border): not left in the rock
            if (player.serverLevel() == target && !target.noCollision(player)) {
                var spot = safeSpot(target, player.blockPosition());
                player.teleportTo(target, spot.getX() + 0.5D, spot.getY(), spot.getZ() + 0.5D, player.getYRot(), player.getXRot());
            }
        } else {
            travel.mcc$transfer(entity, world, world.getDefaultTeleporter(), false);
        }
    }

    /** The journey without a nether portal: to the End's entrance, else to the same place in the other world, a player out of the rock. */
    public static void moveToDimension(Entity entity, int dimension) {
        if (entity.mcc$entity == null || !(entity.mcc$entity.level() instanceof ServerLevel current)) return;
        ServerLevel target = DimensionBridge.level(current.getServer(), dimension);
        var m = entity.mcc$entity;
        if (target == null) {
            org.kylebeep.legacyconnector.core.LegacyTravel.failed(m, dimension, "there is no such dimension");
            return;
        }
        var entrance = endEntrance(current, target);
        if (entrance != null) {
            var at = entrance.getBottomCenter();
            var there = m instanceof ServerPlayer sp ? org.kylebeep.legacyconnector.core.LegacyTravel.move(sp, target, at.x, at.y, at.z)
                    : m.changeDimension(new net.minecraft.world.level.portal.DimensionTransition(target, at, m.getDeltaMovement(), m.getYRot(),
                            m.getXRot(), net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING));
            if (there != null) org.kylebeep.legacyconnector.core.LegacyTravel.onEndPlatform(target, there, entrance);
            return;
        }
        // by the two worlds' movement factors, as every transfer of 1.7.10
        var at = legacyconnector.v1_7_10.net.minecraft.server.management.ServerConfigurationManager.mcc$arrival(current, target, m.position());
        if (m instanceof ServerPlayer sp) {
            net.minecraft.core.BlockPos safe = safeSpot(target, net.minecraft.core.BlockPos.containing(at));
            org.kylebeep.legacyconnector.core.LegacyTravel.move(sp, target, safe.getX() + 0.5D, safe.getY(), safe.getZ() + 0.5D);
        } else {
            m.changeDimension(new net.minecraft.world.level.portal.DimensionTransition(target, at, m.getDeltaMovement(), m.getYRot(),
                    m.getXRot(), net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING));
        }
    }

    static int nextClientEntityId() {
        return CLIENT_ENTITY_IDS.decrementAndGet();
    }

    /** Puts an entity of its own into a client's world; false when the level is none. */
    public static boolean addOnClient(Level level, net.minecraft.world.entity.Entity modern) {
        if (!(level instanceof net.minecraft.client.multiplayer.ClientLevel client)) return false;
        assignClientOnlyId(modern);
        client.addEntity(modern);
        return true;
    }

    /** Client-only entities must use negative IDs so they never collide with server-assigned positive entity IDs. */
    static void assignClientOnlyId(net.minecraft.world.entity.Entity modern) {
        if (modern != null && modern.getId() >= 0) {
            modern.setId(nextClientEntityId());
        }
    }

    /**
     * {@code pos} if a player fits there, else the nearest place in its column with two free blocks over solid ground
     * (above first, then below), else the top of the column.
     */
    public static net.minecraft.core.BlockPos safeSpot(ServerLevel level, net.minecraft.core.BlockPos pos) {
        level.getChunk(pos);
        if (fits(level, pos)) return pos;
        for (int y = pos.getY() + 1; y < level.getMaxBuildHeight() - 1; y++) {
            var p = pos.atY(y);
            if (fits(level, p)) return p;
        }
        for (int y = pos.getY() - 1; y > level.getMinBuildHeight(); y--) {
            var p = pos.atY(y);
            if (fits(level, p)) return p;
        }
        return level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, pos);
    }

    private static boolean fits(ServerLevel level, net.minecraft.core.BlockPos p) {
        return level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p.above()).getCollisionShape(level, p.above()).isEmpty()
                && !level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty();
    }

    public static String legacyName(Entity entity) {
        if (entity.mcc$entity == null) return entity.getClass().getSimpleName();
        var key = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(entity.mcc$entity.getType());
        return key.getPath();
    }

    public static EntityPlayer clientPlayer() {
        if (!FMLEnvironment.dist.isClient()) return null;
        return ClientAccess.player();
    }

    /** Isolated so the dedicated server never loads client classes. */
    static final class ClientAccess {
        static EntityPlayer player() {
            var p = net.minecraft.client.Minecraft.getInstance().player;
            return p == null ? null : (EntityPlayer) wrap(p);
        }
    }

    /** View for modern living entities without a dedicated legacy class. */
    public static final class LivingView extends EntityLivingBase {
        LivingView(LivingEntity modern) {
            super(modern);
        }
    }

    /** View for modern villagers. */
    public static final class VillagerView extends legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityVillager {
        VillagerView(net.minecraft.world.entity.npc.Villager modern) {
            super(modern);
        }
    }

    /** View for modern minecarts; the legacy cart types are numbered like the modern ones. */
    public static final class MinecartView extends legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecart {
        MinecartView(net.minecraft.world.entity.vehicle.AbstractMinecart modern) {
            super(modern);
        }

        @Override
        public int getMinecartType() {
            return ((net.minecraft.world.entity.vehicle.AbstractMinecart) mcc$entity).getMinecartType().ordinal();
        }
    }

    /** View for modern chest and hopper carts. */
    public static final class MinecartContainerView extends legacyconnector.v1_7_10.net.minecraft.entity.item.EntityMinecartContainer {
        MinecartContainerView(net.minecraft.world.entity.vehicle.AbstractMinecartContainer modern) {
            super(modern);
        }

        @Override
        public int getMinecartType() {
            return ((net.minecraft.world.entity.vehicle.AbstractMinecart) mcc$entity).getMinecartType().ordinal();
        }

        @Override
        public int getSizeInventory() {
            return ((net.minecraft.world.entity.vehicle.AbstractMinecartContainer) mcc$entity).getContainerSize();
        }
    }

    /** View for any other modern entity. */
    public static final class View extends Entity {
        View(net.minecraft.world.entity.Entity modern) {
            super(modern);
        }
    }
}
