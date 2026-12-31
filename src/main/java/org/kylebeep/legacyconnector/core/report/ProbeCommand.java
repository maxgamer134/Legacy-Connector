package org.kylebeep.legacyconnector.core.report;

import com.mojang.brigadier.context.CommandContext;
import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import org.kylebeep.legacyconnector.core.degraded.Degraded;
import org.kylebeep.legacyconnector.core.degraded.DegradedOwners;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * {@code /legacyconnector probe}: writes {@code logs/legacyconnector-probe-<n>.txt} about what the player looks at (block, tile entity,
 * entity) and holds, with the legacy classes, mod and version behind it, and the diagnostics-ledger entries that grew in the last minute or
 * so. For "X looks or behaves wrong" reports: the file says what the layer thinks the thing is. The bundle command includes the probe files.
 * Same permission as the report command (single player owner, or an operator).
 */
public final class ProbeCommand {
    private static final int NBT_CHARS = 3000;
    private static final double REACH = 16.0;
    /** Ledger snapshots taken every 30 s by a daemon thread; the window compares the newest with the oldest (about a minute back). */
    private static final ArrayDeque<Map<String, Long>> WINDOW = new ArrayDeque<>();
    private static boolean sampler;

    private ProbeCommand() {}

    public static void register() {
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent e) -> e.getDispatcher().register(Commands.literal("legacyconnector")
                .then(Commands.literal("probe").requires(ProbeCommand::allowed).executes(ProbeCommand::run))));
        startSampler();
    }

    private static boolean allowed(CommandSourceStack src) {
        if (src.hasPermission(2)) return true;
        if (src.getServer().isDedicatedServer()) return false;
        return src.getEntity() instanceof ServerPlayer p && src.getServer().isSingleplayerOwner(p.getGameProfile());
    }

    private static synchronized void startSampler() {
        if (sampler) return;
        sampler = true;
        Thread t = new Thread(() -> {
            while (true) {
                try {
                    Thread.sleep(30_000L);
                    Map<String, Long> now = Degraded.snapshotCounts();
                    synchronized (WINDOW) {
                        WINDOW.addLast(now);
                        while (WINDOW.size() > 3) WINDOW.removeFirst();
                    }
                } catch (InterruptedException e) {
                    return;
                } catch (RuntimeException e) {
                    // a failed snapshot only shortens the window
                }
            }
        }, "LegacyConnector-probe-window");
        t.setDaemon(true);
        t.start();
    }

    private static int run(CommandContext<CommandSourceStack> ctx) {
        CommandSourceStack src = ctx.getSource();
        try {
            if (!(src.getEntity() instanceof ServerPlayer player)) {
                src.sendFailure(Component.literal("Run /legacyconnector probe as a player."));
                return 0;
            }
            Path logs = FMLPaths.GAMEDIR.get().resolve("logs");
            Files.createDirectories(logs);
            int n = 1;
            while (Files.exists(logs.resolve("legacyconnector-probe-" + n + ".txt"))) n++;
            Path file = logs.resolve("legacyconnector-probe-" + n + ".txt");
            Files.writeString(file, build(player), StandardCharsets.UTF_8);
            src.sendSuccess(() -> Component.literal("Probe written: logs/" + file.getFileName() + " (attach it, with the bundle from /legacyconnector report)"), false);
            return 1;
        } catch (IOException | RuntimeException ex) {
            src.sendFailure(Component.literal("Probe failed: " + ex));
            return 0;
        }
    }

    static String build(ServerPlayer player) {
        StringBuilder b = new StringBuilder();
        b.append("Legacy Connector probe, ").append(LocalDateTime.now().withNano(0)).append('\n');
        b.append("Dimension: ").append(player.level().dimension().location()).append('\n');
        Vec3 eye = player.getEyePosition();
        Vec3 view = player.getViewVector(1.0F);
        Vec3 end = eye.add(view.scale(REACH));
        HitResult hit = player.pick(REACH, 1.0F, false);
        EntityHitResult eh = ProjectileUtil.getEntityHitResult(player, eye, end, player.getBoundingBox().expandTowards(view.scale(REACH)).inflate(1.0),
                e -> !e.isSpectator() && e.isPickable(), REACH * REACH);
        double blockDist = hit.getType() == HitResult.Type.BLOCK ? hit.getLocation().distanceToSqr(eye) : Double.MAX_VALUE;
        b.append('\n').append("== Looking at ==\n");
        try {
            if (eh != null && eh.getLocation().distanceToSqr(eye) < blockDist) entity(b, eh.getEntity());
            else if (hit instanceof BlockHitResult bh && hit.getType() == HitResult.Type.BLOCK) block(b, player.level(), bh.getBlockPos());
            else b.append("nothing within ").append((int) REACH).append(" blocks\n");
        } catch (RuntimeException | LinkageError e) {
            b.append("probe of the target failed: ").append(e).append('\n');
        }
        b.append('\n').append("== Holding ==\n");
        try {
            stack(b, player, player.getMainHandItem());
        } catch (RuntimeException | LinkageError e) {
            b.append("probe of the held item failed: ").append(e).append('\n');
        }
        b.append('\n').append("== Ledger entries that grew in the last minute or so ==\n");
        List<String> grown;
        synchronized (WINDOW) {
            grown = WINDOW.isEmpty() ? List.of() : ProbeText.grown(WINDOW.getFirst(), Degraded.snapshotCounts(), 60);
        }
        if (grown.isEmpty()) b.append("(none, or the window has no 30 s snapshot yet; the full ledgers are in logs/legacyconnector-degraded.txt)\n");
        for (String g : grown) b.append(g).append('\n');
        return b.toString();
    }

    // ------------------------------------------------------------------ block

    private static void block(StringBuilder b, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        var block = state.getBlock();
        b.append("Block at ").append(pos.toShortString()).append(": ").append(BuiltInRegistries.BLOCK.getKey(block)).append('\n');
        b.append("State: ").append(state).append('\n');
        b.append("Modern class: ").append(ProbeText.classChain(block.getClass())).append('\n');
        legacy(b, "Legacy block", block);
        b.append("Legacy metadata (1.7.10 bridge): ").append(call("org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge", "legacyMeta", BlockState.class, state)).append('\n');
        b.append("Light emitted: ").append(state.getLightEmission()).append(", hardness ").append(state.getDestroySpeed(level, pos))
                .append(", render shape ").append(state.getRenderShape()).append(", solid render ").append(state.isSolidRender(level, pos)).append('\n');
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            b.append("Tile entity: none\n");
        } else {
            b.append("Tile entity: ").append(BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType())).append(", ").append(ProbeText.classChain(be.getClass())).append('\n');
            legacy(b, "Legacy tile entity", be);
            try {
                CompoundTag tag = be.saveWithFullMetadata(level.registryAccess());
                b.append("Tile entity NBT: ").append(ProbeText.truncate(tag.toString(), NBT_CHARS)).append('\n');
            } catch (RuntimeException | LinkageError e) {
                b.append("Tile entity NBT: failed: ").append(e).append('\n');
            }
        }
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            try {
                ProbeClient.block(b, pos, state);
            } catch (RuntimeException | LinkageError e) {
                b.append("Model: not read (").append(e).append(")\n");
            }
        }
    }

    // ------------------------------------------------------------------ entity

    private static void entity(StringBuilder b, Entity e) {
        b.append("Entity: ").append(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType())).append(" (id ").append(e.getId()).append(")\n");
        b.append("Modern class: ").append(ProbeText.classChain(e.getClass())).append('\n');
        Object view = call("org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge", "wrap", Entity.class, e);
        if (!(view instanceof Class<?>) && view != null && !view.toString().startsWith("(")) legacyObject(b, "Legacy entity view (1.7.10)", view);
        else {
            Object v12 = call("org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122", "wrap", Entity.class, e);
            if (v12 != null && !v12.toString().startsWith("(")) legacyObject(b, "Legacy entity view (1.12.2)", v12);
            else legacy(b, "Legacy entity", e);
        }
        b.append("Position: ").append(String.format("%.1f %.1f %.1f", e.getX(), e.getY(), e.getZ())).append(", health ")
                .append(e instanceof LivingEntity l ? l.getHealth() + "/" + l.getMaxHealth() : "n/a").append(", age ").append(e.tickCount).append('\n');
        if (e instanceof LivingEntity le) {
            b.append("Attributes:");
            for (var inst : le.getAttributes().getSyncableAttributes()) {
                b.append(' ').append(inst.getAttribute().getRegisteredName()).append('=').append(inst.getValue());
            }
            b.append('\n');
        }
        if (e instanceof Mob mob) {
            goals(b, "AI goals", mob, "goalSelector");
            goals(b, "Target goals", mob, "targetSelector");
            b.append("Navigation: ").append(mob.getNavigation().getClass().getName()).append(", target ").append(mob.getTarget()).append('\n');
        }
        try {
            CompoundTag tag = new CompoundTag();
            e.saveWithoutId(tag);
            b.append("NBT: ").append(ProbeText.truncate(tag.toString(), NBT_CHARS)).append('\n');
        } catch (RuntimeException | LinkageError ex) {
            b.append("NBT: failed: ").append(ex).append('\n');
        }
        try {
            var data = e.getEntityData().getNonDefaultValues();
            b.append("Synched data (non-default): ").append(data == null ? "none" : ProbeText.truncate(String.valueOf(data), 1200)).append('\n');
        } catch (RuntimeException | LinkageError ex) {
            b.append("Synched data: failed: ").append(ex).append('\n');
        }
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            try {
                ProbeClient.entity(b, e);
            } catch (RuntimeException | LinkageError ex) {
                b.append("Renderer: not read (").append(ex).append(")\n");
            }
        }
    }

    private static void goals(StringBuilder b, String label, Mob mob, String field) {
        try {
            var f = Mob.class.getDeclaredField(field);
            f.setAccessible(true);
            var sel = (net.minecraft.world.entity.ai.goal.GoalSelector) f.get(mob);
            b.append(label).append(':');
            List<String> parts = new ArrayList<>();
            for (var w : sel.getAvailableGoals()) parts.add(w.getPriority() + ":" + w.getGoal().getClass().getName() + (w.isRunning() ? "(running)" : ""));
            parts.sort(null);
            for (String p : parts) b.append("\n  ").append(p);
            b.append(parts.isEmpty() ? " none\n" : "\n");
        } catch (ReflectiveOperationException | RuntimeException ex) {
            b.append(label).append(": not readable (").append(ex).append(")\n");
        }
    }

    // ------------------------------------------------------------------ item

    private static void stack(StringBuilder b, ServerPlayer player, ItemStack s) {
        if (s.isEmpty()) {
            b.append("empty hand\n");
            return;
        }
        var item = s.getItem();
        b.append("Item: ").append(BuiltInRegistries.ITEM.getKey(item)).append(" x").append(s.getCount()).append('\n');
        b.append("Modern class: ").append(ProbeText.classChain(item.getClass())).append('\n');
        legacy(b, "Legacy item", item);
        b.append("Damage: ").append(s.getDamageValue()).append('/').append(s.getMaxDamage()).append(", max stack ").append(s.getMaxStackSize()).append('\n');
        try {
            b.append("Components: ").append(ProbeText.truncate(String.valueOf(s.getComponents()), NBT_CHARS)).append('\n');
        } catch (RuntimeException | LinkageError e) {
            b.append("Components: failed: ").append(e).append('\n');
        }
        try {
            var lines = s.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(player.level()), player, net.minecraft.world.item.TooltipFlag.ADVANCED);
            b.append("Tooltip:\n");
            for (var l : lines) b.append("  ").append(l.getString()).append('\n');
        } catch (RuntimeException | LinkageError e) {
            b.append("Tooltip: failed: ").append(e).append('\n');
        }
    }

    // ------------------------------------------------------------------ legacy side

    /** The object behind a modern adapter (its public {@code legacy()}), described; or "not a legacy object". */
    private static void legacy(StringBuilder b, String label, Object modern) {
        Object legacy = null;
        try {
            Method m = Declared.publicMethod(modern.getClass(), "legacy");
            legacy = m.invoke(modern);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            // not an adapter
        }
        if (legacy == null) {
            String mod = DegradedOwners.ofMod(modern.getClass());
            b.append(label).append(": none (not a hosted legacy object").append(mod == null ? "" : "; class from legacy mod " + mod).append(")\n");
            return;
        }
        legacyObject(b, label, legacy);
    }

    private static void legacyObject(StringBuilder b, String label, Object legacy) {
        Class<?> c = legacy.getClass();
        String version = ProbeText.legacyVersionOf(c);
        b.append(label).append(": ").append(ProbeText.classChain(c)).append('\n');
        b.append("  legacy mod: ").append(DegradedOwners.of(c)).append(version.isEmpty() ? "" : ", API version " + version).append('\n');
    }

    private static Object call(String cls, String method, Class<?> param, Object arg) {
        try {
            Method m = Class.forName(cls).getMethod(method, param);
            Object r = m.invoke(null, arg);
            return r == null ? "(none)" : r;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return "(n/a)";
        }
    }

    // ------------------------------------------------------------------ self tests

    /** Most probe files one server run writes for the self tests (a mod with hundreds of failing blocks should not flood the folder). */
    static final int SELF_TEST_MAX = 40;
    private static final java.util.concurrent.atomic.AtomicInteger SELF_TEST_WRITTEN = new java.util.concurrent.atomic.AtomicInteger();
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Probe");

    /**
     * The probe of a block a self test found a problem with, written to {@code logs/legacyconnector-probe-selftest/<label>.txt} (the same
     * sections as {@code /legacyconnector probe} looking at it, without a player): a failing test comes with the state the probe reads.
     */
    public static void selfTestBlock(String label, net.minecraft.world.level.Level level, net.minecraft.core.BlockPos pos, String problem) {
        selfTest(label, problem, b -> block(b, level, pos));
    }

    /** As {@link #selfTestBlock} for an entity the entity self test saw fail or vanish. */
    public static void selfTestEntity(String label, Entity e, String problem) {
        selfTest(label, problem, b -> entity(b, e));
    }

    private static void selfTest(String label, String problem, java.util.function.Consumer<StringBuilder> target) {
        try {
            if (SELF_TEST_WRITTEN.get() >= SELF_TEST_MAX) return;
            StringBuilder b = new StringBuilder();
            b.append("Legacy Connector self-test probe: ").append(label).append('\n').append("Problem: ").append(problem).append('\n').append('\n');
            try {
                target.accept(b);
            } catch (RuntimeException | LinkageError e) {
                b.append("probe of the target failed: ").append(e).append('\n');
            }
            Path dir = FMLPaths.GAMEDIR.get().resolve("logs").resolve("legacyconnector-probe-selftest");
            Files.createDirectories(dir);
            if (SELF_TEST_WRITTEN.incrementAndGet() > SELF_TEST_MAX) return;
            Files.writeString(dir.resolve(ProbeText.fileName(label) + ".txt"), b.toString(), StandardCharsets.UTF_8);
            if (SELF_TEST_WRITTEN.get() == SELF_TEST_MAX) LOG.info("Self-test probes: {} written, the rest are not", SELF_TEST_MAX);
        } catch (IOException | RuntimeException e) {
            // a probe never breaks the self test
        }
    }

    /** Self-test probe files written in this run (the self test logs the count; tools/dev/verify reads it). */
    public static int selfTestProbes() {
        return Math.min(SELF_TEST_WRITTEN.get(), SELF_TEST_MAX);
    }

    /** Test hook. */
    static AtomicReference<String> lastForTests = new AtomicReference<>();
}
