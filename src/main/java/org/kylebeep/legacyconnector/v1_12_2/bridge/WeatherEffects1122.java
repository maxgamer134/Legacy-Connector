package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.WeakHashMap;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * {@code World.weatherEffects} of 1.12.2 forgets what has died, as the world's own tick did ({@code World.updateEntities}). The game ticks the bolts
 * themselves; without this every bolt of a session stayed in the list, and a mod that looks through it each tick found lightning that was long over.
 * A mod's own kind of bolt is ticked from the list, as in 1.12.2.
 */
public final class WeatherEffects1122 {
    private static final Set<World> WORLDS = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<net.minecraft.world.entity.Entity> PICTURES = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));
    private static boolean listening;

    private WeatherEffects1122() {}

    /** The level's world has something in its list from now on. A generation region's view of the world is gone after the step: it is not kept. */
    public static synchronized void track(World world, net.minecraft.world.level.Level level) {
        if (level == null || WorldBridge1122.wrap(level) != world) return;
        if (!listening) {
            listening = true;
            // before the mods' own end of the world tick
            NeoForge.EVENT_BUS.addListener(EventPriority.HIGHEST, (LevelTickEvent.Post e) -> tick(e.getLevel()));
            NeoForge.EVENT_BUS.addListener((ServerStoppedEvent e) -> clear());
        }
        WORLDS.add(world);
    }

    /** The list of one world. Mods put lightning into it directly too: the world ticked whatever was in it. */
    public static final class Effects extends java.util.ArrayList<Entity> {
        private final transient World world;

        public Effects(World world) {
            this.world = world;
        }

        @Override
        public boolean add(Entity entity) {
            // the game's bolt strikes in its level
            if (entity != null && !entity.mcc$hosted() && entity.mcc$modern() instanceof net.minecraft.world.entity.LightningBolt bolt && !bolt.isAddedToLevel()) world.spawnEntity(entity);
            return keep(entity);
        }

        /** Adds one that is in the level already. */
        public boolean keep(Entity entity) {
            track(world, world.mcc$liveLevel());
            return super.add(entity);
        }
    }

    private static synchronized void clear() {
        for (World w : WORLDS) w.weatherEffects.clear();
        WORLDS.clear();
    }

    private static synchronized void tick(net.minecraft.world.level.Level level) {
        if (WORLDS.isEmpty()) return;
        World world = WorldBridge1122.wrap(level);
        if (!WORLDS.contains(world)) return;
        update(world.weatherEffects);
        if (prune(world.weatherEffects)) WORLDS.remove(world);
    }

    /** World.updateEntities: the effects tick from the list. The game's own bolts are in its level and tick there. */
    static void update(List<Entity> effects) {
        for (Entity e : List.copyOf(effects)) {
            if (!e.mcc$hosted() || e.mcc$modern().isAddedToLevel() || Entity.mcc$get$isDead(e)) continue;
            try {
                Entity.mcc$set$ticksExisted(e, Entity.mcc$get$ticksExisted(e) + 1);
                e.onUpdate();
            } catch (RuntimeException | LinkageError failure) {
                effects.remove(e);
                org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("weather effect onUpdate", e, failure, null);
            }
        }
    }

    /** What the players see and hear of a mod's own kind of bolt: a plain one that lights and hurts nothing. */
    public static void draw(net.minecraft.world.level.Level level, Entity entity) {
        var bolt = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
        if (bolt == null) return;
        bolt.snapTo(Entity.mcc$get$posX(entity), Entity.mcc$get$posY(entity), Entity.mcc$get$posZ(entity));
        bolt.setVisualOnly(true);
        PICTURES.add(bolt);
        if (level.isClientSide()) WorldClient1122.spawnClientEntity(level, bolt);
        else level.addFreshEntity(bolt);
    }

    /** Whether the bolt only shows a mod's own, whose join event was posted already. */
    static boolean picture(net.minecraft.world.entity.Entity entity) {
        return entity instanceof net.minecraft.world.entity.LightningBolt && PICTURES.contains(entity);
    }

    /** Takes out what is dead; whether nothing is left. */
    static boolean prune(List<Entity> effects) {
        effects.removeIf(e -> e == null || Entity.mcc$get$isDead(e));
        return effects.isEmpty();
    }
}
