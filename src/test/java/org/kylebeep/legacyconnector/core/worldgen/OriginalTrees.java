package org.kylebeep.legacyconnector.core.worldgen;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Trees recorded from the original generators, and a world to grow them again (resources legacyconnector/original-trees). */
public final class OriginalTrees {
    private OriginalTrees() {}

    public static final BlockPos FOOT = new BlockPos(5, 0, -9);

    /** One recorded call. @param before and @param after blocks by position, as the name and metadata of that version */
    public record Tree(String kind, int minHeight, long seed, BlockPos at, boolean grew, long next, Map<BlockPos, String> before, Map<BlockPos, String> after) {
        /** The world before the call. */
        public Map<BlockPos, BlockState> world(BiFunction<String, Integer, BlockState> modern) {
            Map<BlockPos, BlockState> blocks = new HashMap<>();
            for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) blocks.put(at.offset(x, -1, z), modern.apply("farmland", 7));
            before.forEach((pos, block) -> blocks.put(pos, state(block, modern)));
            return blocks;
        }

        /** The world after the call, as the original left it. */
        public Map<BlockPos, BlockState> grown(BiFunction<String, Integer, BlockState> modern) {
            Map<BlockPos, BlockState> blocks = world(modern);
            after.forEach((pos, block) -> blocks.put(pos, state(block, modern)));
            return comparable(blocks);
        }

        @Override
        public String toString() {
            return kind + " " + seed;
        }
    }

    private static BlockState state(String block, BiFunction<String, Integer, BlockState> modern) {
        int slash = block.indexOf('/');
        return modern.apply(block.substring(0, slash), Integer.parseInt(block.substring(slash + 1)));
    }

    /** Without how far leaves are from a log, which the old versions did not have. */
    public static Map<BlockPos, BlockState> comparable(Map<BlockPos, BlockState> blocks) {
        Map<BlockPos, BlockState> out = new HashMap<>();
        blocks.forEach((pos, state) -> out.put(pos, state.hasProperty(LeavesBlock.DISTANCE) ? state.setValue(LeavesBlock.DISTANCE, 1) : state));
        return out;
    }

    public static List<Tree> of(String version) {
        List<Tree> trees = new ArrayList<>();
        try (var in = OriginalTrees.class.getResourceAsStream("/legacyconnector/original-trees/" + version + ".txt")) {
            for (String line : new String(in.readAllBytes(), StandardCharsets.UTF_8).split("\r?\n")) {
                if (line.startsWith("#") || line.isEmpty()) continue;
                String[] part = line.split("\\|", -1), head = part[0].split(" ");
                BlockPos at = FOOT.atY(Integer.parseInt(head[4]));
                Map<BlockPos, String> before = new HashMap<>(), after = new HashMap<>();
                for (String b : part[1].split(",")) {
                    if (!b.isEmpty()) before.put(offset(at, b.substring(b.indexOf(' ') + 1)), b.substring(0, b.indexOf(' ')));
                }
                for (String group : part[2].split(";")) {
                    if (group.isEmpty()) continue;
                    String block = group.substring(0, group.indexOf(':'));
                    for (String p : group.substring(group.indexOf(':') + 1).split(",")) after.put(offset(at, p), block);
                }
                trees.add(new Tree(head[1], Integer.parseInt(head[2]), Long.parseLong(head[3]), at, Boolean.parseBoolean(head[5]), Long.parseLong(head[6]), before, after));
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return trees;
    }

    private static BlockPos offset(BlockPos at, String xyz) {
        String[] p = xyz.split(" ");
        return at.offset(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2]));
    }

    /** What a generator reads of these blocks. */
    public static LevelAccessor level(Map<BlockPos, BlockState> blocks) {
        return (LevelAccessor) Proxy.newProxyInstance(LevelAccessor.class.getClassLoader(), new Class<?>[] {LevelAccessor.class}, (proxy, method, args) -> switch (method.getName()) {
            case "getBlockState" -> blocks.getOrDefault(args[0], Blocks.AIR.defaultBlockState());
            case "getFluidState" -> blocks.getOrDefault(args[0], Blocks.AIR.defaultBlockState()).getFluidState();
            case "getMaxBuildHeight", "getHeight" -> 256;
            default -> method.getReturnType() == boolean.class ? (Object) false : method.getReturnType() == int.class ? (Object) 0 : null;
        });
    }
}
