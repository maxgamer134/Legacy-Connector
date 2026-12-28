package org.kylebeep.legacyconnector.v1_7_10.entity;

import org.kylebeep.legacyconnector.core.flags.Flags;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Development check ({@code -Dlegacyconnector.entitySelfTest=true}): spawns one of every legacy entity type in a void level,
 * round-trips it through save/load, and after 100 ticks reports which are alive, gone or failed.
 */
public final class EntitySelfTest {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/EntityTest");
    private static final List<Entity> SPAWNED = new ArrayList<>();
    /** {@link #SPAWNED} by identity: the test spawns, which cannot hurt each other (see {@link #fromAnother}). */
    private static final java.util.Set<Entity> SHIELDED = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    private static final java.util.concurrent.atomic.AtomicInteger BLOCKED = new java.util.concurrent.atomic.AtomicInteger();

    /**
     * Damage to a test spawn that something else dealt while the test runs: another spawn, what it threw or fired, or an explosion (the test area
     * holds nothing else). Which neighbour a mob reaches or an explosive projectile hits differs between identical runs, so the number alive did.
     * Damage without another entity behind it (the entity's own code, falling, suffocating) still counts.
     */
    private static boolean fromAnother(Entity victim, net.minecraft.world.damagesource.DamageSource source) {
        return ticks >= 0 && ticks < 100 && SHIELDED.contains(victim) && dealtByAnother(victim, source);
    }

    /**
     * What falls on an entity is never the entity itself, also when the source names nobody: old mods hurt with the bare falling block source (a
     * meteor that touches a neighbour hurts every living thing within 110 blocks that way).
     */
    static boolean dealtByAnother(Entity victim, net.minecraft.world.damagesource.DamageSource source) {
        return source.is(net.minecraft.tags.DamageTypeTags.IS_EXPLOSION) || source.getEntity() != null && source.getEntity() != victim
                || source.getDirectEntity() != null && source.getDirectEntity() != victim
                || source.is(net.minecraft.world.damagesource.DamageTypes.FALLING_BLOCK) || source.is(net.minecraft.world.damagesource.DamageTypes.FALLING_ANVIL);
    }
    /**
     * An effect of a mod the entity is not from came from another spawn: an entity gives itself its own mod's effects or the game's. An infection
     * that spreads to everything within 800 blocks takes the entities it reaches out of the world, without any damage, and puts its own in their place.
     */
    static boolean ofAnotherMod(net.minecraft.resources.Identifier entity, @org.jetbrains.annotations.Nullable net.minecraft.resources.ResourceKey<net.minecraft.world.effect.MobEffect> effect) {
        if (effect == null) return false;
        String mod = effect.identifier().getNamespace();
        return !mod.equals("minecraft") && !mod.equals(entity.getNamespace());
    }

    /** Where each test entity started: after 100 ticks the distance walked shows mobs that move far too fast. */
    private static final Map<Entity, net.minecraft.world.phys.Vec3> START = new java.util.IdentityHashMap<>();
    private static final Map<String, String> RESULT = new TreeMap<>();
    private static final Map<Entity, String> DEATH = new java.util.IdentityHashMap<>();
    private static int ticks = -1;

    private EntitySelfTest() {}

    public static void register() {
        if (!org.kylebeep.legacyconnector.core.flags.SelfTests.on("entities")) return;
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> start(e.getServer()));
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (SelfTestClock.ran()) tick();
        });
        // asked first by every vanilla hurt path (legacy code reaches it through its super call); the second event catches hosts that skip the check
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityInvulnerabilityCheckEvent e) -> {
            if (!e.isInvulnerable() && fromAnother(e.getEntity(), e.getSource())) {
                e.setInvulnerable(true);
                BLOCKED.incrementAndGet();
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent e) -> {
            if (fromAnother(e.getEntity(), e.getSource())) {
                e.setCanceled(true);
                BLOCKED.incrementAndGet();
            }
        });
        // last, so mods' own listeners have seen the effect
        NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.LOWEST, (net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable e) -> {
            if (ticks < 0 || ticks >= 100 || e.getEffectInstance() == null || !SHIELDED.contains(e.getEntity())) return;
            if (!ofAnotherMod(EntityType.getKey(e.getEntity().getType()), e.getEffectInstance().getEffect().unwrapKey().orElse(null))) return;
            e.setResult(net.neoforged.neoforge.event.entity.living.MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
            BLOCKED.incrementAndGet();
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.living.LivingDeathEvent e) -> {
            if (ticks >= 0 && SPAWNED.contains(e.getEntity())) DEATH.put(e.getEntity(), e.getSource().getMsgId());
        });
        // The self tests spawn every entity type and place and activate every block, the mods' explosives too (LOTR's orc bombs, AbyssalCraft's
        // ODBs): legacy explosions break blocks whatever mobGriefing says. Runs left craters into the deepslate under the test areas and 10,000 to
        // 20,000 dropped blocks whose collisions stalled the server for minutes. As with mobGriefing (pinned off above), the blast still happens
        // (damage, knockback, the mods' own effects) but leaves the blocks; what exploded where is counted for the report.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.level.ExplosionEvent.Detonate e) -> {
            if (!e.getAffectedBlocks().isEmpty()) {
                var source = e.getExplosion().getDirectSourceEntity();
                var c = e.getExplosion().center();
                String key = (source == null ? "no entity" : EntityType.getKey(source.getType()).toString()) + " in " + e.getLevel().dimension().identifier()
                        + " near chunk " + ((int) Math.floor(c.x) >> 4) + "," + ((int) Math.floor(c.z) >> 4);
                synchronized (EXPLOSIONS) {
                    EXPLOSIONS.merge(key, 1, Integer::sum);
                }
            }
            e.getAffectedBlocks().clear();
            if (ticks >= 0 && ticks < 100 && e.getAffectedEntities().removeIf(SHIELDED::contains)) BLOCKED.incrementAndGet();
        });
        // Mods' bosses act on the world far from where the test spawns them: Alfheim's Flugel clears its arena around its summoning
        // point every tick and spawns the blocks as items itself (no gamerule stops that); spawned bare, the point is 0,0,0, under spawn.
        // While the test runs, new item entities outside its area and outside the block test grid above spawn are kept out and counted.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityJoinLevelEvent e) -> {
            Area a = area;
            if (ticks < 0 || ticks >= 100 || a == null || e.loadedFromDisk() || !(e.getEntity() instanceof net.minecraft.world.entity.item.ItemEntity)
                    || e.getLevel() != a.level() || a.box().contains(e.getEntity().position())
                    || e.getEntity().getY() >= (e.getLevel().getMaxY() + 1) - 100) return;
            e.setCanceled(true);
            KEPT_OUT.incrementAndGet();
        });
        // Other dev fixtures may stop the server early: report what there is.
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.server.ServerStoppingEvent e) -> {
            if (ticks >= 0 && ticks < 100) {
                ticks = 99;
                SelfTestClock.end(e.getServer(), "entity");
                tick();
            }
        });
    }

    /** Where the test spawns its entities, with a margin for what they throw or carry. */
    private record Area(ServerLevel level, net.minecraft.world.phys.AABB box) {
        boolean contains(net.minecraft.world.phys.Vec3 pos) {
            return box.contains(pos);
        }
    }

    private static volatile Area area;

    /** Explosions that would have broken blocks during the run, by source and place. */
    private static final Map<String, Integer> EXPLOSIONS = new TreeMap<>();
    private static final java.util.concurrent.atomic.AtomicInteger KEPT_OUT = new java.util.concurrent.atomic.AtomicInteger();

    private static final java.util.Set<Long> FORCED = new java.util.HashSet<>();
    private static int TYPES;

    /** The legacy object a host runs (1.7.10 or 1.12.2), or null. */
    private static Object legacyOf(Entity e) {
        if (e instanceof LegacyHost h) return h.mcc$legacy();
        if (e instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122 h) return h.mcc$legacy();
        return null;
    }

    private static void start(MinecraftServer server) {
        // The entities spawn in a void level on a walled stone floor, not in the real world: mods' explosives and bosses read and clear
        // blocks far around them (a Shadow World asteroid's impact, Alfheim's Flugel arena), which made the server generate every chunk
        // they touched, with all the pack's decoration, one at a time on the server thread. Void chunks cost nothing. The overworld is
        // the fallback when the void level cannot be made.
        ServerLevel overworld = server.overworld();
        ServerLevel made = org.kylebeep.legacyconnector.v1_7_10.dimension.RuntimeDimensions.createVoid(server, "selftest_void");
        ServerLevel level = made != null ? made : overworld;
        boolean voidLevel = made != null;
        BlockPos spawn = voidLevel ? new BlockPos(0, 64, 0) : overworld.getRespawnData().pos();
        // Comparable runs: the count of survivors varied by 8% between identical runs because of the world clock (undead burn in daylight,
        // which comes and goes with the time the test happens to start), mob griefing and weather. Pin night, stop the clock, weather and
        // griefing; the AI still runs, so an entity that dies from its own code still counts as removed.
        var rules = server.getGameRules();
        rules.getRule(net.minecraft.world.level.gamerules.GameRules.ADVANCE_TIME).set(false, server);
        rules.getRule(net.minecraft.world.level.gamerules.GameRules.ADVANCE_WEATHER).set(false, server);
        rules.getRule(net.minecraft.world.level.gamerules.GameRules.MOB_GRIEFING).set(false, server);
        // Loot of the mobs that die and drops of the blocks mods' own explosions break (they skip ExplosionEvent): thousands of item
        // entities piled up and their collisions stalled the server for minutes. Nothing in the self tests counts drops.
        rules.getRule(net.minecraft.world.level.gamerules.GameRules.MOB_DROPS).set(false, server);
        rules.getRule(net.minecraft.world.level.gamerules.GameRules.BLOCK_DROPS).set(false, server);
        rules.getRule(net.minecraft.world.level.gamerules.GameRules.ENTITY_DROPS).set(false, server);
        overworld.setDayTime(18000L); // other levels take their time from the overworld
        int i = 0;
        java.util.Map<String, EntityType<?>> types = new java.util.LinkedHashMap<>();
        for (LegacyHosts.Info info : LegacyHosts.all()) types.put(info.id().toString(), info.type());
        for (var info : org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.all()) types.put(info.id().toString(), info.type());
        TYPES = types.size();
        int rows = (TYPES + 15) / 16;
        area = new Area(level, new net.minecraft.world.phys.AABB(spawn.getX() + 1000 - 24 - 64, level.getMinY(), spawn.getZ() - 24 - 64,
                spawn.getX() + 1000 - 24 + 48 + 64, (level.getMaxY() + 1), spawn.getZ() - 24 + rows * 3 + 64));
        // x 1000 also in the void level: a boss spawned without its altar acts around 0,0,0 (Alfheim's Flugel clears its arena there)
        if (voidLevel) floor(level, spawn.getX() + 1000 - 24 - 16, spawn.getZ() - 24 - 16, spawn.getX() + 1000 - 24 + 48 + 16,
                spawn.getZ() - 24 + rows * 3 + 16, spawn.getY() - 1);
        for (var entry : types.entrySet()) {
            String name = entry.getKey();
            EntityType<?> type = entry.getValue();
            try {
                // away from the block self test, which runs at the same time around spawn (mobs broke its blocks)
                int x = spawn.getX() + 1000 + (i % 16) * 3 - 24;
                int z = spawn.getZ() + (i / 16) * 3 - 24;
                i++;
                // forced for the test: an unticketed chunk unloads whenever the server lags, and its entities counted as removed
                if (FORCED.add(net.minecraft.world.level.ChunkPos.pack(x >> 4, z >> 4))) level.setChunkForced(x >> 4, z >> 4, true);
                level.getChunk(x >> 4, z >> 4);
                int y = voidLevel ? spawn.getY() : level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                Entity e = type.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
                if (e == null) {
                    RESULT.put(name, "create returned null");
                    continue;
                }
                if (legacyOf(e) == null) {
                    RESULT.put(name, "no legacy object (construction failed)");
                    continue;
                }
                e.snapTo(x + 0.5, y, z + 0.5, 0, 0);
                if (e instanceof net.minecraft.world.entity.Mob mob) {
                    mob.finalizeSpawn(level, level.getCurrentDifficultyAt(e.blockPosition()), EntitySpawnReason.COMMAND, null);
                }
                // a mod's 1.12.2 item entity without a stack is dead once loaded, as in 1.12.2: the test drops one that holds something
                if (legacyOf(e) instanceof legacyconnector.v1_12_2.net.minecraft.entity.item.EntityItem item && item.getItem().isEmpty()) {
                    item.setItem(org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(
                            new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STONE)));
                }
                // Save and load into a fresh entity.
                CompoundTag tag = new CompoundTag();
                e.saveWithoutId(tag);
                Entity copy = type.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
                if (copy == null) {
                    RESULT.put(name, "second create returned null");
                    continue;
                }
                copy.load(tag);
                if (!level.addFreshEntity(copy)) {
                    RESULT.put(name, "addFreshEntity refused (removal reason " + copy.getRemovalReason() + ", y " + copy.getY() + ")");
                    continue;
                }
                SPAWNED.add(copy);
                SHIELDED.add(copy);
                START.put(copy, copy.position());
                RESULT.put(name, "spawned");
            } catch (RuntimeException | LinkageError ex) {
                RESULT.put(name, "spawn threw " + describe(ex));
            }
        }
        ticks = 0;
        SelfTestClock.begin(server, "entity", 100);
        LOG.info("Spawned {} legacy entities for the self test", SPAWNED.size());
    }

    /**
     * The stone floor (at {@code y}) the entities stand on in the void level, walled with barriers three high so walking mobs stay on it
     * (a mob that walked off would fall out of the world and count as removed). Its chunks stay forced for the test.
     */
    private static void floor(ServerLevel level, int x0, int z0, int x1, int z1, int y) {
        for (int cx = x0 >> 4; cx <= x1 >> 4; cx++) {
            for (int cz = z0 >> 4; cz <= z1 >> 4; cz++) {
                if (FORCED.add(net.minecraft.world.level.ChunkPos.pack(cx, cz))) level.setChunkForced(cx, cz, true);
                level.getChunk(cx, cz);
            }
        }
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var barrier = net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState();
        var pos = new BlockPos.MutableBlockPos();
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                level.setBlock(pos.set(x, y, z), stone, 2 | 16);
                if (x == x0 || x == x1 || z == z0 || z == z1) {
                    for (int h = 1; h <= 3; h++) level.setBlock(pos.set(x, y + h, z), barrier, 2 | 16);
                }
            }
        }
    }

    /** Root cause plus the first frame outside Minecraft and the JDK (where the legacy code failed). */
    private static String describe(Throwable t) {
        Throwable root = t;
        while (root.getCause() != null && root.getCause() != root) root = root.getCause();
        String where = "";
        for (StackTraceElement e : root.getStackTrace()) {
            String c = e.getClassName();
            if (c.startsWith("net.minecraft.") || c.startsWith("java.") || c.startsWith("jdk.") || c.startsWith("com.mojang.")) continue;
            where = " at " + c + "." + e.getMethodName() + ":" + e.getLineNumber();
            break;
        }
        return root + where;
    }

    private static void tick() {
        if (ticks < 0 || ++ticks != 100) return;
        int alive = 0, gone = 0, failed = 0;
        for (Entity e : SPAWNED) {
            String name = EntityType.getKey(e.getType()).toString();
            Object legacy = legacyOf(e);
            if (legacy == null || LegacyHosts.hadServerTickFailure(legacy.getClass())
                    || org.kylebeep.legacyconnector.v1_12_2.entity.Hosts1122.hasFailed(legacy.getClass())) {
                failed++;
                RESULT.put(name, "FAILED (see log)");
                org.kylebeep.legacyconnector.core.report.ProbeCommand.selfTestEntity("entity-" + name, e,
                        legacy == null ? "no legacy entity behind the host" : "failed while ticking on the server (see the log)");
            } else if (e.isAlive()) {
                alive++;
                RESULT.put(name, "alive at " + e.blockPosition().toShortString());
            } else {
                gone++;
                RESULT.put(name, "removed (" + e.getRemovalReason() + (DEATH.containsKey(e) ? ", damage " + DEATH.get(e) : "") + ")");
            }
        }
        java.util.List<String> fast = new ArrayList<>();
        for (Entity e : SPAWNED) {
            var from = START.get(e);
            if (from == null || !e.isAlive() || !(e instanceof net.minecraft.world.entity.Mob)) continue;
            double moved = Math.hypot(e.getX() - from.x, e.getZ() - from.z);
            fast.add(String.format(java.util.Locale.ROOT, "%08.2f %s", moved, EntityType.getKey(e.getType())));
        }
        java.util.Collections.sort(fast, java.util.Collections.reverseOrder());
        LOG.info("Mob walking distance in 100 ticks (blocks), fastest first: {}", fast.subList(0, Math.min(12, fast.size())));
        StringBuilder sb = new StringBuilder();
        RESULT.forEach((k, v) -> sb.append("\n  ").append(k).append(": ").append(v));
        // what is no entity now was never spawned: on a line of its own, since a shortened log keeps only the first line of the list below
        List<String> notSpawned = new ArrayList<>();
        java.util.Set<String> spawned = new java.util.HashSet<>();
        for (Entity e : SPAWNED) spawned.add(EntityType.getKey(e.getType()).toString());
        RESULT.forEach((k, v) -> {
            if (!spawned.contains(k)) notSpawned.add(k + " (" + v.lines().findFirst().orElse("") + ")");
        });
        if (!notSpawned.isEmpty()) LOG.info("ENTITY SELF TEST NOT SPAWNED: {}", String.join("; ", notSpawned));
        if (!SPAWNED.isEmpty()) {
            var level = SPAWNED.get(0).level();
            if (level instanceof ServerLevel server) {
                for (long c : FORCED) server.setChunkForced(net.minecraft.world.level.ChunkPos.getX(c), net.minecraft.world.level.ChunkPos.getZ(c), false);
            }
        }
        FORCED.clear();
        // what the entities dropped (loot, thrown items): the later tests share the server tick
        Area a = area;
        if (a != null) {
            var drops = a.level().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, a.box());
            drops.forEach(Entity::discard);
            if (!drops.isEmpty()) LOG.info("Cleared {} dropped item(s) in the entity test area", drops.size());
        }
        synchronized (EXPLOSIONS) {
            if (!EXPLOSIONS.isEmpty()) LOG.info("Explosions during the self test (blocks kept): {}", EXPLOSIONS);
            if (KEPT_OUT.get() > 0) LOG.info("Kept {} item entit(ies) spawned outside the test areas out of the world (a boss's arena clearing)", KEPT_OUT.get());
        }
        LOG.info("ENTITY SELF TEST SHIELD: {} hits between test spawns blocked", BLOCKED.get());
        LOG.info("ENTITY SELF TEST: {} alive, {} removed, {} failed, {} not spawned of {} types{}", alive, gone, failed,
                TYPES - SPAWNED.size(), TYPES, sb);
        lifecycleProbe(a);
    }

    /**
     * One living entity hurt and then killed on every run, so mods' handlers of hurt, death and drop events see each run alike: those events
     * were posted only when a test mob happened to die, and the regression suites' never-posted ledger changed between identical runs.
     */
    private static void lifecycleProbe(Area a) {
        if (a == null) return;
        try {
            var level = a.level();
            var pig = net.minecraft.world.entity.EntityType.PIG.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
            if (pig == null) return;
            // at the world spawn, whose chunks stay loaded (the test area's are released above)
            var spawn = level.getRespawnData().pos();
            int y = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, spawn.getX(), spawn.getZ());
            pig.snapTo(spawn.getX() + 0.5, y, spawn.getZ() + 0.5, 0.0F, 0.0F);
            if (!level.addFreshEntity(pig)) return;
            pig.hurtOrSimulate(level.damageSources().generic(), 1.0F);
            pig.hurtOrSimulate(level.damageSources().generic(), Float.MAX_VALUE);
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, pig.getBoundingBox().inflate(3.0)).forEach(Entity::discard);
            pig.discard();
            LOG.info("Lifecycle probe: a pig hurt and killed (hurt, death and drop events posted)");
        } catch (RuntimeException e) {
            LOG.warn("Lifecycle probe failed: {}", e.toString());
        }
    }
}
