package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Calls of the old game's plant generators in a small land with every ground they care about: made in the original classes once and written down
 * (plant-generators-*.txt), and made in ours by the test. Knows no class of any game; a block is its old number times 16 plus its metadata.
 */
public final class PlantGenerators {
    private PlantGenerators() {}

    public static final int CALLS = 48, LOW = 50, HIGH = 78, FROM = -16, TO = 32;

    /** One generator in a land of its own, which its calls fill one after the other. */
    public interface Game {
        boolean generate(Random random, int x, int y, int z);

        /** What is no longer as {@link #land} says: x, y, z and the block. */
        List<int[]> changed();
    }

    /** What one call left: its answer, how many blocks are changed so far, a sum over them, and the random's next number. */
    public record Call(boolean yes, int blocks, long sum, long next) {}

    /** Grass, dirt, coarse dirt, podzol, sand, red sand, hardened and stained clay, farmland, mycelium, stone, gravel, soul sand, clay, snow, water. */
    private static final int[] GROUNDS = {2 << 4, 3 << 4, 3 << 4 | 1, 3 << 4 | 2, 12 << 4, 12 << 4 | 1, 172 << 4, 159 << 4 | 1, 60 << 4, 110 << 4, 1 << 4, 13 << 4, 88 << 4, 82 << 4, 80 << 4, 9 << 4,
            9 << 4, 12 << 4, 9 << 4, 2 << 4, 12 << 4, 172 << 4, 9 << 4};
    /** Stone, jungle wood, leaves, glass, wool, sandstone, planks. */
    private static final int[] WALLS = {1 << 4, 17 << 4 | 3, 18 << 4, 20 << 4, 35 << 4, 24 << 4, 5 << 4};

    /** Patches of three by three, some posts in them, leaves above. */
    public static int land(int x, int y, int z) {
        int px = Math.floorDiv(x, 3), pz = Math.floorDiv(z, 3), patch = Math.floorMod(px * 7 + pz * 11 + px * pz, GROUNDS.length);
        int top = 62 + Math.floorMod(Math.floorDiv(x, 12) + Math.floorDiv(z, 12), 3);
        if (y < LOW) return 0;
        if (y < top - 2) return 1 << 4;
        if (y < top) return 3 << 4;
        // a water hole in the middle of a patch: reeds stand beside it
        if (y == top && Math.floorMod(x, 3) == 1 && Math.floorMod(z, 3) == 1 && patch % 2 == 0) return 9 << 4;
        if (y == top) return GROUNDS[patch];
        if (Math.floorMod(x, 9) == 4 && Math.floorMod(z, 9) == 4 && y < top + 9) return WALLS[Math.floorMod(px + pz * 3, WALLS.length)];
        return y == top + 6 && Math.floorMod(x * 5 + z * 3, 11) == 0 ? 18 << 4 : 0;
    }

    /** The generators by what they place: number and metadata. */
    public static List<String> names() {
        var names = new ArrayList<String>(List.of("flowers 37:0", "flowers 38:3", "mushrooms 39:0", "mushrooms 40:0", "grass 31:1", "ferns 31:2", "shrubs 31:0", "dead bushes 32:0", "lily pads 111:0",
                "reeds 83:0", "cactus 81:0", "pumpkins 86:0", "melons 103:0", "vines 106:0"));
        for (int type = 0; type < 6; type++) names.add("tall plants 175:" + type);
        return names;
    }

    public static int id(String name) {
        return Integer.parseInt(name.substring(name.lastIndexOf(' ') + 1, name.indexOf(':')));
    }

    public static int meta(String name) {
        return Integer.parseInt(name.substring(name.indexOf(':') + 1));
    }

    /** The seed of a call. */
    public static long seed(int call) {
        return call * 7919L + 11;
    }

    public static List<Call> run(Game game) {
        var calls = new ArrayList<Call>();
        for (int i = 0; i < CALLS; i++) {
            var random = new Random(seed(i));
            int x = random.nextInt(16), z = random.nextInt(16), y = 58 + random.nextInt(12);
            boolean yes = game.generate(random, x, y, z);
            long sum = 0;
            var changed = game.changed();
            for (int[] c : changed) {
                int block = c[3];
                // where a pumpkin looks is WorldGenPumpkin1122Test's, and the way the upper half of a tall plant looks says nothing about where it stands
                if (block >> 4 == 86) block &= ~15;
                if (block >> 4 == 175 && (block & 8) != 0) block = 175 << 4 | 8;
                sum += ((c[0] * 31L + c[1]) * 31 + c[2]) * 0x9E3779B97F4A7C15L * (block + 1);
            }
            calls.add(new Call(yes, changed.size(), sum, random.nextLong()));
        }
        return calls;
    }

    public static List<String> write(Map<String, List<Call>> all) {
        var lines = new ArrayList<String>();
        all.forEach((name, calls) -> {
            var line = new StringBuilder(name);
            for (var c : calls) line.append('\t').append(c.yes ? '+' : '-').append(c.blocks).append(' ').append(Long.toHexString(c.sum)).append(' ').append(Long.toHexString(c.next));
            lines.add(line.toString());
        });
        return lines;
    }

    public static Map<String, List<Call>> read(List<String> lines) {
        var all = new LinkedHashMap<String, List<Call>>();
        for (String line : lines) {
            String[] part = line.split("\t");
            var calls = new ArrayList<Call>();
            for (int i = 1; i < part.length; i++) {
                String[] c = part[i].split(" ");
                calls.add(new Call(c[0].charAt(0) == '+', Integer.parseInt(c[0].substring(1)), Long.parseUnsignedLong(c[1], 16), Long.parseUnsignedLong(c[2], 16)));
            }
            all.put(part[0], calls);
        }
        return all;
    }
}
