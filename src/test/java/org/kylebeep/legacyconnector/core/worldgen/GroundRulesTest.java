package org.kylebeep.legacyconnector.core.worldgen;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.TagsForTests;

/**
 * A mod that asks the game's own dead bush, sapling, flower, mushroom, lily pad, reeds, cactus, crop, vine, cocoa, snow, fire or torch where it may stand gets
 * the old game's answer, not the modern block's. The answers of the original classes are in {@code legacyconnector/ground-rules}.
 */
class GroundRulesTest {
    private static final BlockPos[] PLACES = {new BlockPos(0, 64, 0), new BlockPos(0, 63, 0), new BlockPos(0, 65, 0), new BlockPos(0, 64, -1), new BlockPos(0, 64, 1),
            new BlockPos(-1, 64, 0), new BlockPos(1, 64, 0), new BlockPos(0, 63, -1)};
    private static TagsForTests tags;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        tags = OldGenerators.tags();
    }

    @AfterAll
    static void untag() {
        tags.close();
    }

    /** What both versions' tests have in common: a level with the few blocks in it, and its light. */
    private abstract static class Ours implements GroundRules.Game {
        final BlocksLevel level;
        final List<Integer> blocks = new ArrayList<>();
        final Map<Integer, BlockState> modern = new HashMap<>();
        final Map<String, String> errors = new TreeMap<>();

        Ours() {
            try {
                level = BlocksLevel.of(Map.of()).withServer();
            } catch (ReflectiveOperationException e) {
                throw new AssertionError(e);
            }
            light(15, true);
        }

        abstract BlockState state(int id, int meta);

        abstract boolean reads(int id, int meta);

        abstract Boolean answer(String question, int id, int meta, int argument) throws Exception;

        /** Those of the original's blocks that our world gives back as they were set. */
        String keep(List<Integer> original) {
            var lost = new TreeSet<Integer>();
            for (int block : original) {
                set(GroundRules.SPOT, block);
                if (reads(block >> 4, block & 15)) blocks.add(block);
                else lost.add(block);
            }
            set(GroundRules.SPOT, 0);
            return GroundRules.list(lost, original);
        }

        @Override
        public List<Integer> blocks() {
            return blocks;
        }

        @Override
        public void set(int place, int block) {
            level.put(PLACES[place], block == 0 ? Blocks.AIR.defaultBlockState() : modern.computeIfAbsent(block, b -> state(b >> 4, b & 15)));
        }

        @Override
        public void light(int light, boolean sky) {
            level.light = light;
            level.sky = sky;
        }

        @Override
        public Boolean ask(String question, int id, int meta, int argument) {
            try {
                return answer(question, id, meta, argument);
            } catch (Exception e) {
                var cause = e.getCause() != null ? e.getCause() : e;
                errors.putIfAbsent(id + " " + question + " " + cause, String.valueOf(cause.getStackTrace()[0]));
                return false;
            }
        }
    }

    private static final class Ours1710 extends Ours {
        final legacyconnector.v1_7_10.net.minecraft.world.World world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
        final Method on = method(legacyconnector.v1_7_10.net.minecraft.block.BlockBush.class, "canPlaceBlockOn", legacyconnector.v1_7_10.net.minecraft.block.Block.class);

        static legacyconnector.v1_7_10.net.minecraft.block.Block block(int id) {
            return legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockById(id);
        }

        @Override
        BlockState state(int id, int meta) {
            return org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge.toModern(block(id), meta);
        }

        @Override
        boolean reads(int id, int meta) {
            return world.getBlock(0, 64, 0) == block(id) && world.getBlockMetadata(0, 64, 0) == meta;
        }

        @Override
        Boolean answer(String question, int id, int meta, int argument) throws Exception {
            var b = block(id);
            return switch (question) {
                case "on" -> b instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockBush ? (Boolean) on.invoke(b, block(argument >> 4)) : null;
                case "stay" -> b.canBlockStay(world, 0, 64, 0);
                case "place" -> b.canPlaceBlockAt(world, 0, 64, 0);
                default -> b.canPlaceBlockOnSide(world, 0, 64, 0, argument);
            };
        }
    }

    private static final class Ours1122 extends Ours {
        final legacyconnector.v1_12_2.net.minecraft.world.World world = org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap((net.minecraft.world.level.Level) level);
        final legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos = new legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos(0, 64, 0);
        final Method on = method(legacyconnector.v1_12_2.net.minecraft.block.BlockBush.class, "canSustainBush", legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class);

        static legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState old(int id, int meta) {
            return legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockById(id).getStateFromMeta(meta);
        }

        @Override
        BlockState state(int id, int meta) {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(old(id, meta));
        }

        @Override
        boolean reads(int id, int meta) {
            var state = world.getBlockState(pos);
            return state.getBlock() == legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockById(id) && state.getBlock().getMetaFromState(state) == meta;
        }

        @Override
        Boolean answer(String question, int id, int meta, int argument) throws Exception {
            var b = legacyconnector.v1_12_2.net.minecraft.block.Block.getBlockById(id);
            return switch (question) {
                case "on" -> b instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockBush ? (Boolean) on.invoke(b, old(argument >> 4, argument & 15)) : null;
                case "stay" -> b instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockBush bush ? (Boolean) bush.canBlockStay(world, pos, old(id, meta))
                        : b instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockReed reed ? (Boolean) reed.canBlockStay(world, pos)
                        : b instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockCactus cactus ? (Boolean) cactus.canBlockStay(world, pos)
                        : b instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockCocoa cocoa ? (Boolean) cocoa.canBlockStay(world, pos, old(id, meta)) : null;
                case "place" -> b.canPlaceBlockAt(world, pos);
                default -> b.canPlaceBlockOnSide(world, pos, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.byIndex(argument));
            };
        }
    }

    private static Method method(Class<?> of, String name, Class<?> argument) {
        try {
            var m = of.getDeclaredMethod(name, argument);
            m.setAccessible(true);
            return m;
        } catch (NoSuchMethodException e) {
            throw new AssertionError(e);
        }
    }

    private static void compare(String version, Ours ours) throws IOException {
        List<String> lines;
        try (var in = GroundRulesTest.class.getResourceAsStream("/legacyconnector/ground-rules/" + version + ".txt")) {
            lines = new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().toList();
        }
        var original = GroundRules.blocks(lines);
        String lost = ours.keep(original);
        System.out.println("GROUND " + version + " " + ours.blocks.size() + " of " + original.size() + " blocks; not read back as set: " + lost);
        var plants = new java.util.LinkedHashSet<Integer>();
        for (String line : lines) {
            if (!line.startsWith("blocks")) plants.add(Integer.parseInt(line.substring(0, line.indexOf(':'))) << 4 | Integer.parseInt(line.substring(line.indexOf(':') + 1, line.indexOf('\t'))));
        }
        var then = GroundRules.read(lines, ours.blocks);
        var now = GroundRules.ask(ours, plants.stream().mapToInt(i -> i).toArray());
        var wrong = new LinkedHashMap<String, List<String>>();
        int answers = 0;
        for (var e : then.entrySet()) {
            answers += ours.blocks.size();
            var answer = now.getOrDefault(e.getKey(), new TreeSet<>());
            if (answer.equals(e.getValue())) continue;
            var only = new TreeSet<>(e.getValue());
            only.removeAll(answer);
            var more = new TreeSet<>(answer);
            more.removeAll(e.getValue());
            int space = e.getKey().indexOf(' ');
            wrong.computeIfAbsent(e.getKey().substring(0, space) + " | no longer on " + GroundRules.list(only, ours.blocks) + " | now also on " + GroundRules.list(more, ours.blocks),
                    k -> new ArrayList<>()).add(e.getKey().substring(space + 1));
        }
        System.out.println("GROUND " + version + " " + then.size() + " questions, " + answers + " answers; different in " + wrong.values().stream().mapToInt(List::size).sum());
        wrong.forEach((k, v) -> System.out.println("GROUND " + version + " " + k + " | " + v.size() + ": " + v.get(0) + " ... " + v.get(v.size() - 1)));
        ours.errors.forEach((k, v) -> System.out.println("GROUND " + version + " error " + k + " " + v));
        assertEquals(then.keySet(), now.keySet(), "the same questions");
        // metadata a block never wrote has no state of its own today; but every block can be set with some of it, except what flows and the lit comparator, which are the still and the unlit one
        var missing = new TreeSet<Integer>();
        original.forEach(b -> missing.add(b >> 4));
        ours.blocks.forEach(b -> missing.remove(b >> 4));
        assertEquals(java.util.Set.of(8, 10, 150), missing);
        assertEquals(Map.of(), ours.errors);
        assertEquals("", String.join("\n", wrong.keySet()));
    }

    @Test
    void asTheOriginal1710() throws IOException {
        compare("1.7.10", new Ours1710());
    }

    @Test
    void asTheOriginal1122() throws IOException {
        compare("1.12.2", new Ours1122());
    }
}
