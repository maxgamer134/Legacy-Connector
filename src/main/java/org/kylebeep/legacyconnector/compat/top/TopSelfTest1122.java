package org.kylebeep.legacyconnector.compat.top;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.kylebeep.legacyconnector.core.flags.SelfTests;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Development check ({@code -Dlegacyconnector.entitySelfTest=true -Dlegacyconnector.selfTestParts=probe}): a fake player looks at every block of the
 * 1.12.2 mods (placed in a void level) and at every hosted entity, the server half of the The One Probe -> Jade bridge builds the probe info and the
 * lines it produced are logged per mod: "1.12.2 The One Probe: ...". Before the bridge a pack without TOP showed none of these lines.
 */
public final class TopSelfTest1122 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/TopTest");
    private static int ticks = -1;

    private TopSelfTest1122() {}

    public static void register() {
        if (!SelfTests.on("probe")) return;
        NeoForge.EVENT_BUS.addListener((ServerStartedEvent e) -> ticks = 0);
        NeoForge.EVENT_BUS.addListener((ServerTickEvent.Post e) -> {
            if (ticks < 0 || ticks > 40) return;
            if (++ticks == 40) {
                try {
                    ServerLevel made = org.kylebeep.legacyconnector.v1_7_10.dimension.RuntimeDimensions.createVoid(e.getServer(), "selftest_probe");
                    run(made != null ? made : e.getServer().overworld());
                } catch (RuntimeException | LinkageError ex) {
                    LOG.warn("1.12.2 The One Probe test failed", ex);
                }
            }
        });
    }

    private record Tally(int[] counts, List<String> examples) {}

    private static void run(ServerLevel level) {
        var player = FakePlayerFactory.getMinecraft(level);
        BlockPos pos = new BlockPos(0, 100, 0);
        var stacks = new TopServer1122.Stacks(level.registryAccess());
        StringBuilder providers = new StringBuilder();
        TopBridge1122.providersPerMod().forEach((mod, n) -> providers.append(' ').append(mod).append('=').append(n[0]).append('+').append(n[1]));
        LOG.info("1.12.2 The One Probe providers per mod (block+entity):{}", providers.length() == 0 ? " none" : providers);

        // counts: hosted blocks, with a block entity, with lines (normal), with more lines while sneaking
        Map<String, Tally> perMod = new TreeMap<>();
        int blocks = 0;
        int withLines = 0;
        int exceptions0 = TopBridge1122.failureCount();
        for (var block : BuiltInRegistries.BLOCK) {
            var id = BuiltInRegistries.BLOCK.getKey(block);
            if ("minecraft".equals(id.getNamespace())) continue;
            var state = block.defaultBlockState();
            if (org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.legacyBlock(state) == null) continue;
            blocks++;
            Tally t = perMod.computeIfAbsent(id.getNamespace(), k -> new Tally(new int[4], new ArrayList<>()));
            t.counts()[0]++;
            try {
                level.setBlock(pos, state, 2);
                if (level.getBlockEntity(pos) != null) t.counts()[1]++;
                state = level.getBlockState(pos);
                player.setShiftKeyDown(false);
                var tag = TopServer1122.blockData(player, level, pos, state, Direction.UP, Vec3.atCenterOf(pos), net.minecraft.world.item.ItemStack.EMPTY);
                List<String> lines = lines(tag, stacks);
                player.setShiftKeyDown(true);
                var tagExt = TopServer1122.blockData(player, level, pos, state, Direction.UP, Vec3.atCenterOf(pos), net.minecraft.world.item.ItemStack.EMPTY);
                List<String> ext = lines(tagExt, stacks);
                if (!lines.isEmpty()) {
                    t.counts()[2]++;
                    withLines++;
                }
                if (ext.size() > lines.size()) t.counts()[3]++;
                if ((!lines.isEmpty() || !ext.isEmpty()) && t.examples().size() < 4) {
                    t.examples().add(id + (level.getBlockEntity(pos) != null ? " (tile)" : "") + " " + lines + (ext.size() > lines.size() ? " sneaking: " + ext : ""));
                }
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("1.12.2 The One Probe test: {} threw {}", id, ex.toString());
            } finally {
                player.setShiftKeyDown(false);
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                for (var leftover : level.getEntities((net.minecraft.world.entity.Entity) null, new net.minecraft.world.phys.AABB(pos).inflate(6),
                        e -> !(e instanceof net.minecraft.world.entity.player.Player))) leftover.discard();
            }
        }
        LOG.info("1.12.2 The One Probe: {} hosted blocks looked at, {} produced lines, {} provider failure(s)", blocks, withLines, TopBridge1122.failureCount() - exceptions0);
        perMod.forEach((mod, t) -> {
            if (t.counts()[2] == 0 && t.counts()[3] == 0) return;
            LOG.info("1.12.2 The One Probe, {}: {} blocks, {} with a tile entity, {} with lines, {} with more lines while sneaking", mod, t.counts()[0], t.counts()[1],
                    t.counts()[2], t.counts()[3]);
            for (String example : t.examples()) LOG.info("1.12.2 The One Probe, {} example: {}", mod, example);
        });

        // entities: every hosted entity type, created (not added) and looked at
        int entities = 0;
        int entityLines = 0;
        List<String> entityExamples = new ArrayList<>();
        for (var type : BuiltInRegistries.ENTITY_TYPE) {
            var id = BuiltInRegistries.ENTITY_TYPE.getKey(type);
            if ("minecraft".equals(id.getNamespace())) continue;
            net.minecraft.world.entity.Entity entity = null;
            try {
                entity = type.create(level, net.minecraft.world.entity.EntitySpawnReason.LOAD);
                if (!(entity instanceof org.kylebeep.legacyconnector.v1_12_2.entity.Host1122)) continue;
                entities++;
                entity.setPos(0.5, 100, 0.5);
                var tag = TopServer1122.entityData(player, level, entity, entity.position());
                List<String> lines = lines(tag, stacks);
                if (!lines.isEmpty()) {
                    entityLines++;
                    if (entityExamples.size() < 6) entityExamples.add(id + " " + lines);
                }
            } catch (RuntimeException | LinkageError ex) {
                LOG.warn("1.12.2 The One Probe test: entity {} threw {}", id, ex.toString());
            } finally {
                if (entity != null) entity.discard();
            }
        }
        LOG.info("1.12.2 The One Probe: {} hosted entity types looked at, {} produced lines, {} provider failure(s) in total", entities, entityLines,
                TopBridge1122.failureCount());
        for (String example : entityExamples) LOG.info("1.12.2 The One Probe, entity example: {}", example);
    }

    private static List<String> lines(net.minecraft.nbt.CompoundTag tag, TopBridge1122.StackEncoder stacks) {
        if (tag == null) return List.of();
        TopNode node = TopNode.decode(tag);
        return node == null ? List.of() : TopBridge1122.describe(node, stacks);
    }
}
