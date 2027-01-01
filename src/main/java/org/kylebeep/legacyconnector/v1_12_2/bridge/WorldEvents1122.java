package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.List;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.BlockEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkDataEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.ChunkEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.ExplosionEvent;
import legacyconnector.v1_12_2.net.minecraftforge.event.world.WorldEvent;
import legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.Event;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Posts Forge 1.12.2's world events to the legacy bus from their NeoForge counterparts: chunk load/unload
 * and chunk data, block place/neighbour notify/farmland trample, explosions (world load/unload/save, block break and drops come from
 * {@link EventBridge1122}). Nothing is built when no 1.12 mod listens;
 * cancelling a legacy event cancels the modern one; a failing handler is logged (throttled) and does not stop the game.
 */
public final class WorldEvents1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.12.2");
    private static int failures;

    private WorldEvents1122() {}

    private static legacyconnector.v1_12_2.net.minecraftforge.fml.common.eventhandler.EventBus bus() {
        return legacyconnector.v1_12_2.net.minecraftforge.common.MinecraftForge.EVENT_BUS;
    }

    /** Whether a 1.12.2 mod decides which fluids become sources. */
    public static boolean asksForSources() {
        return listens(BlockEvent.CreateFluidSourceEvent.class);
    }

    /** A chunk was read from the disk: the mods get what they saved with it. */
    static void chunkRead(net.neoforged.neoforge.event.level.ChunkDataEvent.Load e) {
        Level l = org.kylebeep.legacyconnector.core.UnfinishedChunks.level(e);
        if (l == null || !madeIn1122(l, e)) return;
        EARLY.forget(l, e.getChunk().getPos().toLong());
        if (!listens(ChunkDataEvent.Load.class)) return;
        EARLY.know(l, e.getChunk().getPos().toLong());
        org.kylebeep.legacyconnector.core.ArrivingChunks.reading(l, e.getChunk(), () -> org.kylebeep.legacyconnector.core.ChunkLevelTag.during(e.getData(),
                data -> ChunkCapabilities1122.during(data, () -> post(new ChunkDataEvent.Load(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(world(l), e.getChunk()),
                        new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(data))))));
    }

    /**
     * A chunk was made into data: the mods add theirs. AnvilChunkLoader.saveChunk posted this for every chunk that had its land, whether it was populated or
     * not. One without land was in no world: a mod that drops what it keeps for a saved chunk would lose it.
     */
    static void chunkSaved(net.neoforged.neoforge.event.level.ChunkDataEvent.Save e) {
        if (!listens(ChunkDataEvent.Save.class) || !(e.getLevel() instanceof Level l) || !org.kylebeep.legacyconnector.core.UnfinishedChunks.made(e.getChunk(), modsLand(l))) return;
        org.kylebeep.legacyconnector.core.UnchangedChunkSaves.saving(e.getChunk(), () -> org.kylebeep.legacyconnector.core.UnloadingChunk.during(l, e.getChunk(), true,
                () -> org.kylebeep.legacyconnector.core.ChunkLevelTag.during(e.getData(),
                        data -> ChunkCapabilities1122.during(data, () -> post(new ChunkDataEvent.Save(legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(world(l), e.getChunk()),
                                new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound(data)))))));
        org.kylebeep.legacyconnector.core.UnfinishedChunks.told(e, "1.12.2");
    }

    /**
     * Whether the mods had this chunk when it was saved. Before that was noted in the save every unfinished chunk went to them; of those come back the ones that
     * are decorated, those whose land a mod's generator made, and those of the game's land in which something was written: the next save would write the chunk
     * without it. One with nothing in it was saved without the mods and is still to be decorated.
     */
    private static boolean madeIn1122(Level l, net.neoforged.neoforge.event.level.ChunkDataEvent.Load e) {
        return e.getChunk() instanceof net.minecraft.world.level.chunk.LevelChunk || org.kylebeep.legacyconnector.core.UnfinishedChunks.wasTold(e, "1.12.2")
                || e.getChunk().getPersistedStatus().isOrAfter(net.minecraft.world.level.chunk.status.ChunkStatus.FEATURES)
                || org.kylebeep.legacyconnector.core.UnfinishedChunks.made(e.getChunk(), modsLand(l)) && (modsLand(l) || org.kylebeep.legacyconnector.core.UnfinishedChunks.hasMore(e));
    }

    /**
     * A chunk goes that had no unload event, because it was never in the world: the mods that know it, from its load event ({@link #earlyLoad}) or their saved data, get its
     * unload event. ChunkProviderServer.tick posted it for every chunk, before it was saved.
     */
    static void chunkLeft(net.minecraft.server.level.ServerLevel level, net.minecraft.world.level.chunk.ChunkAccess access) {
        if (!EARLY.gone(level, access.getPos().toLong()) || !listens(ChunkEvent.Unload.class)) return;
        var chunk = legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(world(level), access);
        org.kylebeep.legacyconnector.core.UnloadingChunk.during(level, access, false, () -> org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.withModLocks(false, () -> post(new ChunkEvent.Unload(chunk))));
    }

    /** Whether a 1.12.2 mod's generator makes this level's land. */
    private static boolean modsLand(Level l) {
        return l instanceof net.minecraft.server.level.ServerLevel server && org.kylebeep.legacyconnector.v1_12_2.dimension.LegacyChunkGenerator1122.of(server) != null;
    }

    private static boolean listens(Class<? extends Event> type) {
        return bus().mcc$hasListeners(type);
    }

    /** Posts the event; true when it was cancelled. */
    private static boolean post(Event event) {
        try {
            return bus().post(event);
        } catch (RuntimeException | LinkageError e) {
            if (failures++ < 5 || failures % 500 == 0) LOG.warn("A 1.12.2 handler of {} failed ({} so far): {}", event.getClass().getSimpleName(), failures, e.toString());
            return false;
        }
    }

    private static java.util.List<legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot> snapshots(
            net.neoforged.neoforge.event.level.BlockEvent.EntityMultiPlaceEvent parts) {
        var snapshots = new ArrayList<legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot>();
        for (var snapshot : parts.getReplacedBlockSnapshots()) snapshots.add(legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot.mcc$of(snapshot));
        return snapshots;
    }

    private static boolean listensToImpacts() {
        return listens(legacyconnector.v1_12_2.net.minecraftforge.event.entity.ProjectileImpactEvent.class)
                || listens(legacyconnector.v1_12_2.net.minecraftforge.event.entity.ProjectileImpactEvent.Arrow.class)
                || listens(legacyconnector.v1_12_2.net.minecraftforge.event.entity.ProjectileImpactEvent.Throwable.class)
                || listens(legacyconnector.v1_12_2.net.minecraftforge.event.entity.ProjectileImpactEvent.Fireball.class)
                || listens(legacyconnector.v1_12_2.net.minecraftforge.event.entity.ThrowableImpactEvent.class);
    }

    private static World world(net.minecraft.world.level.LevelAccessor level) {
        return level == null ? null : WorldBridge1122.wrap(level);
    }

    private static BlockPos pos(net.minecraft.core.BlockPos p) {
        return BlockPos.mcc$of(p);
    }

    private static legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState state(net.minecraft.world.level.block.state.BlockState s) {
        var legacy = StatesBridge1122.toLegacy(s);
        return legacy != null ? legacy : Vanilla1122.airState();
    }

    private static legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player(net.minecraft.world.entity.Entity e) {
        return e instanceof net.minecraft.world.entity.player.Player p && EntityBridge1122.wrap(p) instanceof legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer l
                ? l : null;
    }

    /** Chunks whose legacy ChunkEvent.Load went out before the modern one. */
    private static final org.kylebeep.legacyconnector.core.worldgen.EarlyChunkLoads EARLY = new org.kylebeep.legacyconnector.core.worldgen.EarlyChunkLoads();

    /** A generator of this level was told that the chunk is not loaded. */
    public static void refused(Level level, int x, int z) {
        EARLY.refused(level, net.minecraft.world.level.ChunkPos.asLong(x, z));
    }

    /**
     * 1.12 populated a chunk after it was loaded: ChunkEvent.Load (a mod links the chunk into its own world storage there) preceded the
     * decoration of the chunk and of its neighbours. The modern game posts it when the chunk is promoted to a full chunk, after its
     * features. So before a chunk of a generation region is decorated, the legacy Load goes out for it and for every neighbour of the
     * region that is still being generated; the modern event of those chunks is then not forwarded a second time. Runs on the generation
     * thread and only hands the handlers views of the region's chunks (the handlers read blocks through the region).
     */
    public static void earlyLoad(net.minecraft.world.level.WorldGenLevel region, int cx, int cz) {
        if (org.kylebeep.legacyconnector.core.worldgen.RegionChunks.preview(region)) return; // no chunk of the level is loaded by it
        if ("false".equals(org.kylebeep.legacyconnector.core.flags.Flags.EARLY_CHUNK_LOAD.get())
                || !(listens(ChunkEvent.Load.class) || listens(ChunkEvent.Unload.class) || ChunkCapabilities1122.listened())) return;
        Level level = region.getLevel();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                int x = cx + dx, z = cz + dz;
                net.minecraft.world.level.chunk.ChunkAccess access;
                try {
                    if (!org.kylebeep.legacyconnector.core.worldgen.RegionChunks.readable(region, x, z)) continue;
                    access = region.getChunk(x, z, net.minecraft.world.level.chunk.status.ChunkStatus.EMPTY, false);
                } catch (RuntimeException e) {
                    continue;
                }
                if (access == null || access instanceof net.minecraft.world.level.chunk.LevelChunk) continue;
                if (!EARLY.post(level, net.minecraft.world.level.ChunkPos.asLong(x, z))) continue;
                var world = world(level);
                legacyconnector.v1_12_2.net.minecraft.world.World.mcc$inChunkLoad.set(Boolean.TRUE);
                try {
                    var chunk = legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(world, access);
                    ChunkCapabilities1122.attach(chunk);
                    if (listens(ChunkEvent.Load.class)) TerrainEvents1122.exclusive(() -> post(new ChunkEvent.Load(chunk)));
                } finally {
                    legacyconnector.v1_12_2.net.minecraft.world.World.mcc$inChunkLoad.remove();
                }
            }
        }
    }

    /** A chunk is in the world. */
    static void chunkLoaded(net.neoforged.neoforge.event.level.ChunkEvent.Load e) {
        if (!(e.getLevel() instanceof Level l) || !(listens(ChunkEvent.Load.class) || ChunkCapabilities1122.listened())) return;
        // 1.12 posted ChunkEvent.Load with only the chunk itself in hand: a handler's setBlockState that notifies neighbours must not make the
        // modern game load the neighbouring chunks from inside this one's promotion (RTG's lighting fix hung the server thread that way)
        legacyconnector.v1_12_2.net.minecraft.world.World.mcc$inChunkLoad.set(Boolean.TRUE);
        try {
            var chunk = legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(world(l), e.getChunk());
            org.kylebeep.legacyconnector.core.NeighbourUpdates.arriving(l, () -> ChunkCapabilities1122.attach(chunk)); // mods' code as well
            // posted early, before this chunk's decoration (see earlyLoad): not twice
            if (listens(ChunkEvent.Load.class) && !EARLY.consume(l, e.getChunk().getPos().toLong()))
                org.kylebeep.legacyconnector.core.NeighbourUpdates.arriving(l, () -> org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.withModLocks(l.isClientSide(), () -> post(new ChunkEvent.Load(chunk))));
        } finally {
            legacyconnector.v1_12_2.net.minecraft.world.World.mcc$inChunkLoad.remove();
        }
    }

    /** A chunk that was in the world goes. */
    static void chunkUnloaded(net.neoforged.neoforge.event.level.ChunkEvent.Unload e) {
        if (e.getLevel() instanceof Level ul) EARLY.consume(ul, e.getChunk().getPos().toLong());
        if (!listens(ChunkEvent.Unload.class) || !(e.getLevel() instanceof Level l)) return;
        var chunk = legacyconnector.v1_12_2.net.minecraft.world.chunk.Chunk.mcc$of(world(l), e.getChunk());
        org.kylebeep.legacyconnector.core.UnloadingChunk.during(l, e.getChunk(), false,
                () -> org.kylebeep.legacyconnector.core.event.ReflectiveEventBus.withModLocks(l.isClientSide(), () -> post(new ChunkEvent.Unload(chunk))));
    }

    public static void register() {
        var b = net.neoforged.neoforge.common.NeoForge.EVENT_BUS;
        b.addListener(net.neoforged.bus.api.EventPriority.LOWEST, net.neoforged.neoforge.event.level.LevelEvent.Unload.class, e -> {
            if (e.getLevel() instanceof Level l && l.isClientSide()) org.kylebeep.legacyconnector.core.LoadedChunks.ended(l);
        });
        b.addListener((net.neoforged.neoforge.event.level.LevelEvent.Unload e) -> {
            if (!(e.getLevel() instanceof Level l)) return;
            World w = world(l);
            // WorldEvent.Load/Unload/Save, BlockEvent.BreakEvent and HarvestDropsEvent are posted by EventBridge1122
            legacyconnector.v1_12_2.net.minecraftforge.common.ForgeChunkManager.mcc$unloadWorld(w);
        });
        b.addListener(net.neoforged.neoforge.event.level.ChunkEvent.Load.class, WorldEvents1122::chunkLoaded);
        org.kylebeep.legacyconnector.core.UnfinishedChunks.whenLeft(WorldEvents1122::chunkLeft);
        b.addListener(net.neoforged.neoforge.event.level.ChunkEvent.Unload.class, WorldEvents1122::chunkUnloaded);
        // the colours of biomes: a lookup asks the legacy mods only once one of them listens
        bus().mcc$whenListened(legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.BiomeEvent.GetGrassColor.class,
                () -> org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.add(org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.Kind.GRASS, BiomeColors1122.LANE));
        bus().mcc$whenListened(legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.BiomeEvent.GetFoliageColor.class,
                () -> org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.add(org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.Kind.FOLIAGE, BiomeColors1122.LANE));
        bus().mcc$whenListened(legacyconnector.v1_12_2.net.minecraftforge.event.terraingen.BiomeEvent.GetWaterColor.class,
                () -> org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.add(org.kylebeep.legacyconnector.core.worldgen.LegacyBiomeColors.Kind.WATER, BiomeColors1122.LANE));
        // like Save: a modern ChunkDataEvent listener is a hook other mods see (ByePregen and C2ME check for one), so hook it once a 1.12.2 mod listens
        bus().mcc$whenListened(ChunkDataEvent.Load.class, () -> b.addListener(net.neoforged.neoforge.event.level.ChunkDataEvent.Load.class, WorldEvents1122::chunkRead));
        // a modern ChunkDataEvent.Save listener makes C2ME turn off optimizations: only hook it once a 1.12.2 mod listens
        bus().mcc$whenListened(ChunkDataEvent.Save.class, org.kylebeep.legacyconnector.core.UnchangedChunkSaves::listen);
        bus().mcc$whenListened(ChunkDataEvent.Save.class, () -> b.addListener(net.neoforged.neoforge.event.level.ChunkDataEvent.Save.class, WorldEvents1122::chunkSaved));
        // which hand a placement comes from (the second hand's click follows the first's in the same tick)
        b.addListener((net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock e) -> org.kylebeep.legacyconnector.core.ClickHand.clicked(
                e.getEntity(), e.getLevel().getGameTime(), e.getHand() == net.minecraft.world.InteractionHand.OFF_HAND));
        b.addListener((net.neoforged.neoforge.event.level.BlockEvent.EntityPlaceEvent e) -> {
            if (!(e.getLevel() instanceof Level l)) return;
            if (!(e.getEntity() instanceof net.minecraft.world.entity.player.Player)) {
                // placed by a mob, a dispenser-like machine or nothing: only the entity form of the event
                var several = e instanceof net.neoforged.neoforge.event.level.BlockEvent.EntityMultiPlaceEvent parts ? parts : null;
                if (!listens(BlockEvent.EntityPlaceEvent.class) && !(several != null && listens(BlockEvent.EntityMultiPlaceEvent.class))) return;
                var entity = e.getEntity() == null ? null : EntityBridge1122.wrap(e.getEntity());
                var legacy = several != null ? new BlockEvent.EntityMultiPlaceEvent(snapshots(several), state(e.getPlacedAgainst()), entity)
                        : new BlockEvent.EntityPlaceEvent(world(l), pos(e.getPos()), state(e.getPlacedBlock()),
                        legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot.mcc$of(e.getBlockSnapshot()), state(e.getPlacedAgainst()), entity);
                if (post(legacy)) e.setCanceled(true);
                return;
            }
            boolean multi = e instanceof net.neoforged.neoforge.event.level.BlockEvent.EntityMultiPlaceEvent;
            if (!listens(BlockEvent.PlaceEvent.class) && !(multi && listens(BlockEvent.MultiPlaceEvent.class))) return;
            boolean usedOff = e.getEntity() instanceof net.minecraft.world.entity.LivingEntity living && living.getUsedItemHand() == net.minecraft.world.InteractionHand.OFF_HAND;
            var hand = org.kylebeep.legacyconnector.core.ClickHand.offHand(e.getEntity(), l.getGameTime(), usedOff)
                    ? legacyconnector.v1_12_2.net.minecraft.util.EnumHand.OFF_HAND : legacyconnector.v1_12_2.net.minecraft.util.EnumHand.MAIN_HAND;
            BlockEvent.PlaceEvent legacy;
            if (e instanceof net.neoforged.neoforge.event.level.BlockEvent.EntityMultiPlaceEvent parts) {
                // beds, doors, tall plants: Forge 1.12.2 posted one event with every replaced block
                legacy = new BlockEvent.MultiPlaceEvent(snapshots(parts), state(e.getPlacedAgainst()), player(e.getEntity()), hand);
            } else {
                legacy = new BlockEvent.PlaceEvent(world(l), pos(e.getPos()), state(e.getPlacedBlock()),
                        legacyconnector.v1_12_2.net.minecraftforge.common.util.BlockSnapshot.mcc$of(e.getBlockSnapshot()), state(e.getPlacedAgainst()),
                        player(e.getEntity()), hand);
            }
            if (post(legacy)) e.setCanceled(true);
        });
        b.addListener((net.neoforged.neoforge.event.level.BlockEvent.NeighborNotifyEvent e) -> {
            if (!listens(BlockEvent.NeighborNotifyEvent.class) || !(e.getLevel() instanceof Level l)) return;
            var sides = java.util.EnumSet.noneOf(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.class);
            for (var d : e.getNotifiedSides()) sides.add(legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(d));
            var legacy = new BlockEvent.NeighborNotifyEvent(world(l), pos(e.getPos()), state(e.getState()), sides, NeighbourNotices1122.observers(e));
            boolean cancelled = post(legacy);
            NeighbourNotices1122.heard(e, cancelled);
            if (cancelled) {
                e.setCanceled(true);
                org.kylebeep.legacyconnector.core.NeighborRefusals.refuse(e);
            }
        });
        b.addListener((net.neoforged.neoforge.event.level.BlockEvent.FarmlandTrampleEvent e) -> {
            if (!listens(BlockEvent.FarmlandTrampleEvent.class) || !(e.getLevel() instanceof Level l)) return;
            var entity = e.getEntity() == null ? null : EntityBridge1122.wrap(e.getEntity());
            if (post(new BlockEvent.FarmlandTrampleEvent(world(l), pos(e.getPos()), state(e.getState()), e.getFallDistance(), entity))) e.setCanceled(true);
        });
        // water (or a fluid with that rule) turning into a source: ALLOW and DENY of a 1.12.2 handler decide it
        b.addListener((net.neoforged.neoforge.event.level.block.CreateFluidSourceEvent e) -> {
            if (!listens(BlockEvent.CreateFluidSourceEvent.class)) return;
            // 1.12.2 asked once, about the place that would become a source; the modern game asks about each source beside it
            Boolean answer = org.kylebeep.legacyconnector.core.FluidGaps.answer(e.getLevel(), e.getPos(), e.getState(), (gap, state) -> {
                var legacy = new BlockEvent.CreateFluidSourceEvent(world(e.getLevel()), pos(gap), state(state));
                post(legacy);
                return legacy.getResult() == Event.Result.DEFAULT ? null : legacy.getResult() == Event.Result.ALLOW;
            });
            if (answer != null) e.setCanConvert(answer);
        });
        b.addListener((net.neoforged.neoforge.event.level.BlockEvent.PortalSpawnEvent e) -> {
            if (!listens(BlockEvent.PortalSpawnEvent.class) || !(e.getLevel() instanceof Level l)) return;
            World w = world(l);
            var at = pos(e.getPos());
            var size = new legacyconnector.v1_12_2.net.minecraft.block.BlockPortal.Size(w, at, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.Axis.X);
            if (!size.isValid()) size = new legacyconnector.v1_12_2.net.minecraft.block.BlockPortal.Size(w, at, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.Axis.Z);
            if (post(new BlockEvent.PortalSpawnEvent(w, at, state(e.getState()), size))) e.setCanceled(true);
        });
        // impacts of the game's own projectiles (arrows, fireballs, thrown items); the legacy ones post theirs as they fly
        b.addListener((net.neoforged.neoforge.event.entity.ProjectileImpactEvent e) -> {
            if (e.getProjectile() instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 || !listensToImpacts()) return;
            var projectile = EntityBridge1122.wrap(e.getProjectile());
            var hit = legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.mcc$of(e.getRayTraceResult());
            if (projectile != null && hit != null && org.kylebeep.legacyconnector.v1_12_2.entity.ProjectileEvents1122.impact(projectile, hit)) e.setCanceled(true);
        });
        b.addListener((net.neoforged.neoforge.event.level.ExplosionEvent.Start e) -> {
            if (!listens(ExplosionEvent.Start.class)) return;
            World w = world(e.getLevel());
            var explosion = legacyconnector.v1_12_2.net.minecraft.world.Explosion.mcc$of(w, null, e.getExplosion());
            if (post(new ExplosionEvent.Start(w, explosion))) e.setCanceled(true);
        });
        b.addListener((net.neoforged.neoforge.event.level.ExplosionEvent.Detonate e) -> {
            if (!listens(ExplosionEvent.Detonate.class)) return;
            World w = world(e.getLevel());
            var explosion = legacyconnector.v1_12_2.net.minecraft.world.Explosion.mcc$of(w, null, e.getExplosion());
            detonate(w, explosion, e.getAffectedEntities());
        });
    }

    /** Handlers change what the explosion destroys and hits. */
    static void detonate(World world, legacyconnector.v1_12_2.net.minecraft.world.Explosion explosion, List<net.minecraft.world.entity.Entity> hit) {
        explosion.mcc$takeBlocks();
        List<legacyconnector.v1_12_2.net.minecraft.entity.Entity> entities = new ArrayList<>();
        for (var m : hit) entities.add(EntityBridge1122.wrap(m));
        List<legacyconnector.v1_12_2.net.minecraft.entity.Entity> before = new ArrayList<>(entities);
        post(new ExplosionEvent.Detonate(world, explosion, entities));
        explosion.mcc$giveBlocks();
        org.kylebeep.legacyconnector.core.ExplosionViews.entities(hit, before, entities, legacyconnector.v1_12_2.net.minecraft.entity.Entity::mcc$modern);
    }
}
