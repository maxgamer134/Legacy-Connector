package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import org.kylebeep.legacyconnector.util.Declared;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy views of modern entities, one per entity (weakly cached by identity) so that legacy identity checks ({@code entity == player})
 * and per-entity legacy state (capabilities, AI task lists) keep working. Vanilla mobs are viewed as their 1.12 class (hand-written or
 * synthesized), other modern entities as the closest legacy base class.
 */
public final class EntityBridge1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Entities");
    /**
     * Identity-keyed (Guava weak keys compare by ==): Minecraft's Entity.equals compares ids, and in single player the client and server
     * players share one.
     */
    private static final Map<net.minecraft.world.entity.Entity, Entity> ENTITIES = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    /** The modern entity a legacy constructor running on this thread is to view (views of synthesized vanilla classes). */
    private static final ThreadLocal<net.minecraft.world.entity.Entity> VIEW_BINDING = new ThreadLocal<>();
    /** Where the capabilities of vanilla entities (players) are kept in the modern persistent data. */
    public static final String CAPS_KEY = "LegacyConnector1122Caps";

    static {
        org.kylebeep.legacyconnector.core.ViewSweeper.register("1.12.2 entity", ENTITIES,
                modern -> {
                    if (!org.kylebeep.legacyconnector.core.ViewLiveness.entityGone(modern)) return false;
                    mirror(modern, null);
                    return true;
                });
    }

    private EntityBridge1122() {}

    /** The mod classes among the views of entities that host nothing (see {@link #wanted}). */
    private static final org.kylebeep.legacyconnector.core.EntityViewSearch.OwnViews OWN_VIEWS = new org.kylebeep.legacyconnector.core.EntityViewSearch.OwnViews();

    private static void remember(net.minecraft.world.entity.Entity modern, Entity view) {
        if (!(modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122)) OWN_VIEWS.note(view.getClass());
        // the value of an entry holds its key: a host, which knows its own, is not kept until a sweep when a mod builds a mob and throws it away
        if (own(modern) == view) ENTITIES.remove(modern);
        else ENTITIES.put(modern, view);
        mirror(modern, view);
    }

    /** The legacy entity a host was made for; null for the game's own entities, and while the host is being made. */
    private static Entity own(net.minecraft.world.entity.Entity modern) {
        return modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 host ? host.mcc$legacy() : null;
    }

    /** Keeps a view on its entity too (perf.entityViewCache). The map stays the record of the views of all entities that are no hosts, for saving and sweeping. */
    private static void mirror(net.minecraft.world.entity.Entity modern, Entity view) {
        if (org.kylebeep.legacyconnector.core.perf.Perf.ENTITY_VIEW_CACHE
                && modern instanceof org.kylebeep.legacyconnector.core.perf.LegacyEntitySlots slots) slots.legacyconnector$setSlot1122(view);
    }

    /** The view an entity has, or null: from the entity itself where it is kept there, else from the map or the host. */
    private static Entity known(net.minecraft.world.entity.Entity modern) {
        if (modern instanceof org.kylebeep.legacyconnector.core.perf.LegacyEntitySlots slots && slots.legacyconnector$slot1122() instanceof Entity view) return view;
        Entity recorded = ENTITIES.get(modern);
        return recorded != null ? recorded : own(modern);
    }

    /** Hosts and views for {@link org.kylebeep.legacyconnector.core.EntityViewSearch}. */
    public static final org.kylebeep.legacyconnector.core.EntityViewSearch.Views<net.minecraft.world.entity.Entity, Entity> SEARCH =
            new org.kylebeep.legacyconnector.core.EntityViewSearch.Views<>() {
                @Override
                public Entity hosted(net.minecraft.world.entity.Entity modern) {
                    return modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 h ? h.mcc$legacy() : null;
                }

                @Override
                public Entity view(net.minecraft.world.entity.Entity modern) {
                    return wrap(modern);
                }
            };

    /** Which entities that host nothing can have a view of the legacy class {@code type}. */
    public static org.kylebeep.legacyconnector.core.EntityViewSearch.Wanted wanted(Class<?> type) {
        boolean player = legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer.class.isAssignableFrom(type);
        // a swapped class is only known once its view is made: players always, other entities when a coremod swapped one
        boolean hostsOnly = !player && !org.kylebeep.legacyconnector.core.swap.ClassSwaps.NON_PLAYER && OWN_VIEWS.none(type);
        return new org.kylebeep.legacyconnector.core.EntityViewSearch.Wanted(player ? net.minecraft.world.entity.player.Player.class : modernBase(type), hostsOnly);
    }

    /**
     * The modern class every entity has that is, or whose view is, of the legacy class {@code type}: living entities are hosted by mobs, items by
     * item entities ({@code Hosts1122.kindOf}). The level keeps its entities by class, so a search asks it for these only.
     */
    public static Class<? extends net.minecraft.world.entity.Entity> modernBase(Class<?> type) {
        if (legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase.class.isAssignableFrom(type)) return LivingEntity.class;
        if (legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem.class.isAssignableFrom(type)) return net.minecraft.world.entity.item.ItemEntity.class;
        return net.minecraft.world.entity.Entity.class;
    }

    public static Entity wrap(net.minecraft.world.entity.Entity modern) {
        if (modern == null) return null;
        if (modern instanceof org.kylebeep.legacyconnector.core.host.LegacyPartEntity part && part.legacy() instanceof Entity legacy) return legacy;
        // a host knows its own: the map is asked for the game's entities only (none yet while the host is being made)
        if (modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 host && host.mcc$legacy() instanceof Entity legacy) return legacy;
        Entity view = known(modern);
        if (view != null) return view;
        if (modern instanceof org.kylebeep.legacyconnector.core.LegacyFakePlayers.Made own && own.view instanceof Entity mods) return mods;
        synchronized (ENTITIES) {
            view = ENTITIES.get(modern);
            if (view != null) return view;
            view = create(modern);
            remember(modern, view);
        }
        // legacy fired EntityConstructing and attached capabilities for every entity
        view.mcc$fireConstructing();
        readSaved(view, modern);
        readAttributes(view, modern);
        // a vanilla class that mods' mixins changed: the view gets back what it saved
        org.kylebeep.legacyconnector.v1_12_2.entity.MixedViews1122.restore(view, modern);
        return view;
    }

    /**
     * The 1.12.2 thrown entity of a modern entity: its view when that is one, else (a modern entity that hosts another legacy version's thrown
     * entity, such as 1.7.10 Botania's mana burst, which 1.12.2 add-ons' lenses take as an {@code EntityThrowable}) a thrown-entity view of it,
     * which becomes its view. Null for any other entity.
     */
    public static legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityThrowable throwable(net.minecraft.world.entity.Entity modern) {
        Entity view = wrap(modern);
        if (view instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityThrowable t) return t;
        if (!(view instanceof View)) return null; // a typed view of something that is not thrown
        synchronized (ENTITIES) {
            Entity now = ENTITIES.get(modern);
            if (now instanceof legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityThrowable t) return t;
            HostedThrowableView t = new HostedThrowableView(modern);
            remember(modern, t);
            return t;
        }
    }

    /** Gives a view the extended properties and capabilities kept in the persistent data. */
    public static void readSaved(Entity view, net.minecraft.world.entity.Entity modern) {
        var persistent = modern.getPersistentData();
        boolean stored = persistent.contains(CAPS_KEY, 10);
        var reading = org.kylebeep.legacyconnector.core.EntityLegacyData.Reading.of(modern, CAPS_KEY);
        if (reading == null && !stored && !org.kylebeep.legacyconnector.core.AbsentModData.any(persistent)) return;
        // also without any provider: what a missing mod saved is put aside before the player dies or it is written over
        var all = persistent.getCompound(CAPS_KEY).copy();
        var caps = all.getCompound("ForgeCaps");
        all.remove("ForgeCaps");
        all = org.kylebeep.legacyconnector.core.AbsentModData.extended(persistent, all, view.mcc$extendedIds());
        caps = org.kylebeep.legacyconnector.core.AbsentModData.caps(persistent, caps, view.mcc$capNames(), org.kylebeep.legacyconnector.core.AbsentModData::installed);
        boolean data = stored || !all.isEmpty() || !caps.isEmpty();
        if (!caps.isEmpty()) all.put("ForgeCaps", caps);
        if (!all.isEmpty()) persistent.put(CAPS_KEY, all); // what came back stays, should the data be read again
        if ((view.mcc$hasCaps() || view.mcc$hasExtended()) && (data || reading != null)) {
            var tag = reading == null ? all : reading.take(all);
            if (tag == null) return;
            var saved = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(tag);
            view.mcc$loadExtended(saved);
            view.mcc$readCaps(saved);
        }
    }

    /** The view already made for a modern entity, or null (no view is created). */
    public static Entity existing(net.minecraft.world.entity.Entity modern) {
        if (modern instanceof org.kylebeep.legacyconnector.core.LegacyFakePlayers.Made own && own.view instanceof Entity mods) return mods;
        return modern == null ? null : known(modern);
    }

    /**
     * Runs a legacy constructor of a mod class that extends a shim view class (the class swap): the shim's base constructor adopts {@code modern} instead of
     * making a stand-in. Returns what the constructor made.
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

    /** Called by the legacy constructors: the modern entity to view, if a view is being made on this thread (read once). */
    public static net.minecraft.world.entity.Entity takeViewBinding() {
        var m = VIEW_BINDING.get();
        if (m != null) VIEW_BINDING.remove();
        return m;
    }

    private static Entity create(net.minecraft.world.entity.Entity modern) {
        if (modern instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 h && h.mcc$legacy() != null) return h.mcc$legacy();
        if (modern instanceof net.neoforged.neoforge.common.util.FakePlayer fp) return new legacyconnector.v1_12_2.net.minecraftforge.common.util.FakePlayer(fp);
        {
            // a coremod made the game construct a mod subclass of this class (a player's, or any entity's): the legacy view is an instance of it
            Entity swapped = PlayerSwaps1122.view(modern);
            if (swapped != null) return swapped;
        }
        if (modern instanceof ServerPlayer sp) return new legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayerMP(sp);
        if (modern instanceof net.minecraft.world.entity.player.Player p) {
            if (!p.level().isClientSide()) return new PlayerView(p);
            // the local player is a LocalPlayer (client class); compared by name to keep this class server-safe
            boolean local = false;
            for (Class<?> c = p.getClass(); c != null && !local; c = c.getSuperclass()) local = c.getName().equals("net.minecraft.client.player.LocalPlayer");
            return local ? new legacyconnector.v1_12_2.net.minecraft.client.entity.EntityPlayerSP(p)
                    : new legacyconnector.v1_12_2.net.minecraft.client.entity.EntityOtherPlayerMP(p);
        }
        if (modern instanceof net.minecraft.world.entity.item.ItemEntity item) return new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem(item);
        if (modern instanceof net.minecraft.world.entity.ExperienceOrb orb) return new legacyconnector.v1_12_2.net.minecraft.entity.item.EntityXPOrb(orb);
        if (modern instanceof net.minecraft.world.entity.LightningBolt bolt) return new legacyconnector.v1_12_2.net.minecraft.entity.effect.EntityLightningBolt(bolt);
        // its 1.12.2 class has no constructor with only a world
        if (modern instanceof net.minecraft.world.entity.projectile.FishingHook hook) return new legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFishHook(hook);
        if (modern instanceof net.minecraft.world.entity.boss.EnderDragonPart part && wrap(part.parentMob) instanceof legacyconnector.v1_12_2.net.minecraft.entity.boss.EntityDragon dragon) {
            var known = dragon.mcc$part(part);
            if (known != null) return known;
        }
        Entity typed = vanillaView(modern);
        if (typed != null) return typed;
        return baseView(modern);
    }

    /** A view of the vanilla legacy class of the modern type, constructed with the view binding set (null when there is none). */
    private static Entity vanillaView(net.minecraft.world.entity.Entity modern) {
        String name = org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122.mcc$legacyNameOf(modern.getType());
        Class<?> cls = name == null ? null : org.kylebeep.legacyconnector.v1_12_2.entity.VanillaEntities1122.mcc$legacyClass(name);
        if (cls == null) return null;
        var previous = VIEW_BINDING.get();
        VIEW_BINDING.set(modern);
        try {
            java.lang.reflect.Constructor<?> ctor;
            Object made;
            try {
                ctor = Declared.constructor(cls, World.class);
                ctor.setAccessible(true);
                made = ctor.newInstance(WorldBridge1122.wrap(modern.level()));
            } catch (NoSuchMethodException e) {
                ctor = Declared.constructor(cls);
                ctor.setAccessible(true);
                made = ctor.newInstance();
            }
            Entity view = (Entity) made;
            if (view.mcc$entity != modern) view.mcc$entity = modern;
            return view;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.debug("No {} view for {}: {}", cls.getName(), modern.getType(), e.toString());
            return null;
        } finally {
            if (previous != null) VIEW_BINDING.set(previous);
            else VIEW_BINDING.remove();
        }
    }

    /** The closest legacy base class of a modern entity without a vanilla legacy class. */
    private static Entity baseView(net.minecraft.world.entity.Entity modern) {
        // the game's enemies are IMob whatever they extend (a phantom flies, a hoglin is an animal): mods find what to fight by that interface
        boolean enemy = modern instanceof net.minecraft.world.entity.monster.Enemy;
        if (modern instanceof net.minecraft.world.entity.TamableAnimal a) return new TameableView(a);
        if (modern instanceof net.minecraft.world.entity.animal.Animal a) return enemy ? new HostileAnimalView(a) : new AnimalView(a);
        if (modern instanceof net.minecraft.world.entity.AgeableMob a) return new AgeableView(a);
        if (enemy && modern instanceof net.minecraft.world.entity.PathfinderMob m) return new MonsterView(m);
        if (modern instanceof net.minecraft.world.entity.animal.WaterAnimal w) return new WaterMobView(w);
        if (modern instanceof net.minecraft.world.entity.animal.AbstractGolem g) return new GolemView(g);
        if (modern instanceof net.minecraft.world.entity.PathfinderMob m) return new CreatureView(m);
        if (modern instanceof net.minecraft.world.entity.ambient.AmbientCreature a) return new AmbientView(a);
        if (modern instanceof net.minecraft.world.entity.FlyingMob f) return enemy ? new HostileFlyingView(f) : new FlyingView(f);
        if (modern instanceof net.minecraft.world.entity.Mob m) return enemy ? new HostileLivingView(m) : new LivingView(m);
        if (modern instanceof LivingEntity l) return new LivingBaseView(l);
        if (modern instanceof net.minecraft.world.entity.projectile.AbstractArrow a) return new ArrowView(a);
        if (modern instanceof net.minecraft.world.entity.projectile.ThrowableProjectile t) return new ThrowableView(t);
        if (modern instanceof net.minecraft.world.entity.projectile.AbstractHurtingProjectile f) return new FireballView(f);
        return new View(modern);
    }

    /** Registers a legacy object as the view of a modern entity (a host's legacy object, or a vanilla class a mod constructed). */
    public static void bind(Entity legacy, net.minecraft.world.entity.Entity modern) {
        legacy.mcc$entity = modern;
        if (modern instanceof org.kylebeep.legacyconnector.core.LegacyFakePlayers.Made made) {
            made.calls(org.kylebeep.legacyconnector.v1_12_2.entity.PlayerCalls1122.of(legacy));
        }
        if (modern instanceof org.kylebeep.legacyconnector.core.LegacyFakePlayers.Made own && own.single()) own.view = legacy;
        else remember(modern, legacy);
    }

    /**
     * The modern entity of a legacy entity about to be spawned: its own (a view or a hosted mod entity), or a new host for a mod entity
     * constructed without a world; null when none can be made. (Area W's {@code WorldBridge1122.hostEntity} should call this.)
     */
    public static net.minecraft.world.entity.Entity host(World world, Entity entity) {
        if (entity == null) return null;
        if (entity.mcc$entity == null && world != null && world.mcc$level() != null) {
            var host = org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.adopt(entity, world);
            if (host == null) return null;
            entity.mcc$entity = host.mcc$self();
            entity.mcc$markHosted();
        }
        if (entity.mcc$entity != null) remember(entity.mcc$entity, entity);
        return entity.mcc$entity;
    }

    /** {@code World.spawnEntity}: adds a legacy entity's modern entity to the level (hosting a mod entity that has none yet). */
    public static boolean spawn(World world, Entity entity) {
        if (world == null || entity == null) return false;
        Level level = world.mcc$level();
        if (level == null) return false;
        if (entity.mcc$entity == null) {
            var host = org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.adopt(entity, world);
            if (host == null) {
                LOG.debug("1.12.2 entity {} could not be given a modern host", entity.getClass().getName());
                return false;
            }
            entity.mcc$entity = host.mcc$self();
            entity.mcc$markHosted();
        }
        var modern = entity.mcc$entity;
        remember(modern, entity);
        org.kylebeep.legacyconnector.core.EntityKinds.spawning(modern);
        // 1.12 added a dead entity and dropped it on the next tick; the modern level refuses it (and logs every attempt)
        if (modern.isRemoved()) return false;
        if (level instanceof ServerLevel sl && sl.getEntity(modern.getUUID()) == modern) return true;
        return world.mcc$access().addFreshEntity(modern); // the region while a chunk generates
    }

    /** {@link WorldBridge1122#dimensionId(Level)}, 0 without a level. */
    public static int dimensionId(Level level) {
        return level == null ? 0 : WorldBridge1122.dimensionId(level);
    }

    /** The modern level of a 1.12 dimension id on the server, or null. */
    public static ServerLevel level(net.minecraft.server.MinecraftServer server, int dimension) {
        return WorldBridge1122.levelOf(server, dimension);
    }

    /** Where the End's provider puts who comes from another world ({@code getSpawnCoordinate}); null for any other journey. */
    public static net.minecraft.core.BlockPos endEntrance(Level from, Level target) {
        if (!org.kylebeep.legacyconnector.core.LegacyTravel.entersEnd(from, target)) return null;
        var provider = legacyconnector.v1_12_2.net.minecraft.world.World.mcc$get$provider(WorldBridge1122.wrap(target));
        var place = provider == null ? null : provider.getSpawnCoordinate();
        return place == null ? null : place.mcc$modern();
    }

    /** The old {@code transferEntityToWorld} moved the mod's object itself: it is the entity that arrived, in that world. */
    public static net.minecraft.world.entity.Entity followed(Entity legacy, net.minecraft.world.entity.Entity arrived) {
        if (arrived == null) return null;
        if (legacy.mcc$entity != arrived) bind(legacy, arrived);
        Entity.mcc$set$world(legacy, WorldBridge1122.wrap(arrived.level()));
        return arrived;
    }

    /** Entity.changeDimension: the position by the two worlds' movement factors (the End has an entrance); returns the entity there (null when it could not travel). */
    public static Entity changeDimension(Entity entity, int dimension) {
        var m = entity.mcc$entity;
        if (m == null || !(m.level() instanceof ServerLevel current)) return null;
        ServerLevel target = level(current.getServer(), dimension);
        if (target == null) org.kylebeep.legacyconnector.core.LegacyTravel.failed(m, dimension, "there is no such dimension");
        if (target == null || target == current) return target == current ? entity : null;
        var entrance = endEntrance(current, target);
        var at = entrance == null ? legacyconnector.v1_12_2.net.minecraft.server.management.PlayerList.mcc$arrival(current, target, m.position())
                : entrance.getBottomCenter();
        if (m instanceof ServerPlayer sp) {
            if (org.kylebeep.legacyconnector.core.LegacyTravel.move(sp, target, at.x, at.y, at.z) != null && entrance != null) {
                org.kylebeep.legacyconnector.core.LegacyTravel.onEndPlatform(target, sp, entrance);
            }
            return entity;
        }
        var moved = org.kylebeep.legacyconnector.core.LegacyTravel.arrived(m, target, m.changeDimension(new net.minecraft.world.level.portal.DimensionTransition(target, at,
                m.getDeltaMovement(), m.getYRot(), m.getXRot(), net.minecraft.world.level.portal.DimensionTransition.DO_NOTHING)));
        if (moved != null && entrance != null) org.kylebeep.legacyconnector.core.LegacyTravel.onEndPlatform(target, moved, entrance);
        return moved == null ? null : wrap(moved);
    }

    // ------------------------------------------------------------------ capabilities of vanilla entities

    /** Saves the capabilities of every vanilla entity view (world saves, logouts, server stop). */
    public static void registerSaving(net.neoforged.bus.api.IEventBus bus) {
        org.kylebeep.legacyconnector.core.EntityLegacyData.keep(modern -> {
            saveCaps(modern);
            saveAttributes(modern);
            org.kylebeep.legacyconnector.v1_12_2.entity.MixedViews1122.saveExisting(modern);
        }, modern -> {
            // the view was made before the entity's data was read
            Entity view = ENTITIES.get(modern);
            if (view != null && !view.mcc$hosted()) readSaved(view, modern);
            readAttributes(view, modern);
        });
        // only one that a mod knows has anything to take along
        org.kylebeep.legacyconnector.core.EntityLegacyData.keepTravelling((old, copy) -> {
            Entity view = existing(old);
            if (view != null && wrap(copy) instanceof Entity arrived) arrived.mcc$travelledFrom(view);
        });
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedOutEvent e) -> saveCaps(e.getEntity()));
        bus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.SaveToFile e) -> saveCaps(e.getEntity()));
        bus.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> saveAllCaps());
        bus.addListener((net.neoforged.neoforge.event.level.LevelEvent.Save e) -> saveAllCaps());
        bus.addListener((net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e) -> {
            if (!e.getLevel().isClientSide() && !(e.getEntity() instanceof net.minecraft.world.entity.player.Player)) saveCaps(e.getEntity());
        });
    }

    private static void saveAllCaps() {
        java.util.List<net.minecraft.world.entity.Entity> entities;
        synchronized (ENTITIES) {
            entities = new java.util.ArrayList<>(ENTITIES.keySet());
        }
        for (var e : entities) if (!e.level().isClientSide()) saveCaps(e);
    }

    /** Writes the capabilities and extended properties of a vanilla entity's view into its persistent data (before it is saved). */
    public static void saveCaps(net.minecraft.world.entity.Entity modern) {
        Entity view = ENTITIES.get(modern);
        if (view == null || view.mcc$hosted() || !view.mcc$hasCaps() && !view.mcc$hasExtended()) return;
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        view.mcc$saveExtended(tag);
        view.mcc$writeCaps(tag);
        // kept when empty too: a loaded entity asks its extended properties even if they saved nothing
        if (view.mcc$hasExtended() || tag.hasKey("ForgeCaps")) modern.getPersistentData().put(CAPS_KEY, tag.mcc$modern());
    }

    /** Attributes only a mod knows, of the game's mobs and of mods' own: the modern entity does not write them. */
    static void saveAttributes(net.minecraft.world.entity.Entity modern) {
        if (ENTITIES.get(modern) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living) living.mcc$saveOwnAttributes(modern.getPersistentData());
    }

    /** Not on a client. A mob without a world is read as well: what is not read would be written over at the next save. */
    static void readAttributes(Entity view, net.minecraft.world.entity.Entity modern) {
        if (view instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase living && (modern.level() == null || !modern.level().isClientSide())) living.mcc$loadOwnAttributes(modern.getPersistentData());
    }

    /** Client: the local player's view, or null (also on a dedicated server). */
    public static legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer clientPlayer() {
        if (!net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return null;
        return ClientAccess.player();
    }

    /** Isolated so the dedicated server never loads client classes. */
    static final class ClientAccess {
        static legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player() {
            var p = net.minecraft.client.Minecraft.getInstance().player;
            return p == null ? null : (legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer) wrap(p);
        }
    }

    // ------------------------------------------------------------------ base views

    /** A server-side player that is not a ServerPlayer. */
    public static final class PlayerView extends legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer {
        PlayerView(net.minecraft.world.entity.player.Player modern) {
            super(modern);
        }

        @Override
        public boolean isSpectator() {
            return mcc$player().isSpectator();
        }

        @Override
        public boolean isCreative() {
            return mcc$player().isCreative();
        }
    }

    public static final class LivingBaseView extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase {
        LivingBaseView(LivingEntity modern) {
            super(modern);
        }
    }

    /** An enemy of no other kind (modern mods' slimes and bosses). */
    public static final class HostileLivingView extends LivingView implements legacyconnector.v1_12_2.net.minecraft.entity.monster.IMob {
        HostileLivingView(net.minecraft.world.entity.Mob modern) {
            super(modern);
        }
    }

    /** An animal that is an enemy too (the hoglin). */
    public static final class HostileAnimalView extends AnimalView implements legacyconnector.v1_12_2.net.minecraft.entity.monster.IMob {
        HostileAnimalView(net.minecraft.world.entity.animal.Animal modern) {
            super(modern);
        }
    }

    /** A flying enemy (the phantom). */
    public static final class HostileFlyingView extends FlyingView implements legacyconnector.v1_12_2.net.minecraft.entity.monster.IMob {
        HostileFlyingView(net.minecraft.world.entity.FlyingMob modern) {
            super(modern);
        }
    }

    public static class LivingView extends legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving {
        LivingView(net.minecraft.world.entity.Mob modern) {
            super(modern);
        }
    }

    public static final class CreatureView extends legacyconnector.v1_12_2.net.minecraft.entity.EntityCreature {
        CreatureView(net.minecraft.world.entity.PathfinderMob modern) {
            super(modern);
        }
    }

    public static final class AgeableView extends legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable {
        AgeableView(net.minecraft.world.entity.AgeableMob modern) {
            super(modern);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
            return null;
        }
    }

    public static class AnimalView extends legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityAnimal {
        AnimalView(net.minecraft.world.entity.animal.Animal modern) {
            super(modern);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
            return null;
        }
    }

    public static final class TameableView extends legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityTameable {
        TameableView(net.minecraft.world.entity.TamableAnimal modern) {
            super(modern);
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable createChild(legacyconnector.v1_12_2.net.minecraft.entity.EntityAgeable ageable) {
            return null;
        }
    }

    public static final class MonsterView extends legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityMob {
        MonsterView(net.minecraft.world.entity.PathfinderMob modern) {
            super(modern);
        }
    }

    public static final class GolemView extends legacyconnector.v1_12_2.net.minecraft.entity.monster.EntityGolem {
        GolemView(net.minecraft.world.entity.animal.AbstractGolem modern) {
            super(modern);
        }
    }

    public static final class WaterMobView extends legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityWaterMob {
        WaterMobView(net.minecraft.world.entity.animal.WaterAnimal modern) {
            super(modern);
        }
    }

    public static final class AmbientView extends legacyconnector.v1_12_2.net.minecraft.entity.passive.EntityAmbientCreature {
        AmbientView(net.minecraft.world.entity.ambient.AmbientCreature modern) {
            super(modern);
        }
    }

    public static class FlyingView extends legacyconnector.v1_12_2.net.minecraft.entity.EntityFlying {
        FlyingView(net.minecraft.world.entity.FlyingMob modern) {
            super(modern);
        }
    }

    public static final class ArrowView extends legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityArrow {
        ArrowView(net.minecraft.world.entity.projectile.AbstractArrow modern) {
            super(modern);
        }

        @Override
        protected legacyconnector.v1_12_2.net.minecraft.item.ItemStack getArrowStack() {
            return Stacks1122.fromModern(((net.minecraft.world.entity.projectile.AbstractArrow) mcc$entity).getPickupItemStackOrigin());
        }
    }

    public static final class FireballView extends legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityFireball {
        FireballView(net.minecraft.world.entity.projectile.AbstractHurtingProjectile modern) {
            super(modern);
        }

        @Override
        protected void onImpact(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult result) {
        }
    }

    public static final class ThrowableView extends legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityThrowable {
        ThrowableView(net.minecraft.world.entity.projectile.ThrowableProjectile modern) {
            super(modern);
        }

        @Override
        protected void onImpact(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult result) {
        }
    }

    /** A modern entity hosting another legacy version's thrown entity, seen as a 1.12.2 one ({@link #throwable}). */
    public static final class HostedThrowableView extends legacyconnector.v1_12_2.net.minecraft.entity.projectile.EntityThrowable {
        HostedThrowableView(net.minecraft.world.entity.Entity modern) {
            super(modern);
        }

        @Override
        protected void onImpact(legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult result) {
        }
    }

    /** A modern entity with no legacy class of its own. */
    public static final class View extends Entity {
        View(net.minecraft.world.entity.Entity modern) {
            super(modern);
        }
    }
}
