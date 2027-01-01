package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Calls of 1.12.2's generators that build something (dungeons, fossils, wells, the End's pieces...), each in a fresh land made for it: made in the original
 * classes once and written down (build-generators/1.12.2.txt), and made in ours by the test. Knows no class of any game; a block is its old number times 16
 * plus its metadata.
 */
public final class BuildGenerators {
    private BuildGenerators() {}

    public static final int CALLS = 32, LOW = 40, HIGH = 78, FROM = -16, TO = 32;

    /** One generator in one fresh land. */
    public interface Game {
        boolean generate(Random random, int x, int y, int z);

        /** What is no longer as {@link #land} says: x, y, z and the block. */
        List<int[]> changed();

        /** The chests with their loot table and its seed, the spawners with their mob: "x y z what". */
        List<String> tiles();
    }

    public interface Maker {
        Game make(String name);
    }

    /** What one call left: its answer, how many blocks are changed, a sum over them and what the tiles hold, and the random's next number. */
    public record Call(boolean yes, int blocks, long sum, long next) {}

    public static List<String> names() {
        return new ArrayList<String>(List.of("dungeon", "fossil", "mushroom", "mushroom brown", "mushroom red", "glowstone", "well", "ice spike", "bonus chest", "gateway", "island", "podium", "podium active"));
    }

    private static final int STONE = 1 << 4, GRASS = 2 << 4, DIRT = 3 << 4, SAND = 12 << 4, LEAVES = 18 << 4;

    /** The old block at a place of the land a generator gets. */
    public static int land(String name, int x, int y, int z) {
        if (y < LOW || y >= HIGH) return 0;
        int patch = Math.floorMod(Math.floorDiv(x, 5) * 3 + Math.floorDiv(z, 5) * 7, 11);
        switch (name.split(" ")[0]) {
            case "dungeon":
                // rock with corridors of two, a few old chests in the rock
                if (y >= 62) return y == 62 ? GRASS : 0;
                if ((y == 50 || y == 51) && (Math.floorMod(x, 13) == 6 || Math.floorMod(z, 17) == 5)) return 0;
                return y == 51 && Math.floorMod(x * 7 + z * 3, 41) == 0 ? 54 << 4 | 2 : STONE;
            case "fossil":
                return y < 60 + patch / 3 ? STONE : y == 60 + patch / 3 ? SAND : 0;
            case "mushroom":
                if (y < 62) return DIRT;
                if (y == 62) return patch < 4 ? GRASS : patch < 7 ? DIRT : patch < 10 ? 110 << 4 : SAND;
                return y == 70 && Math.floorMod(x * 5 + z * 3, 7) == 0 ? LEAVES : y == 64 && Math.floorMod(x, 11) == 9 ? STONE : 0;
            case "glowstone":
                return y >= 70 ? patch == 3 ? 88 << 4 : 87 << 4 : y < 50 ? 87 << 4 : 0;
            case "well":
                if (y == 62) return patch == 2 ? SAND | 1 : patch == 5 ? GRASS : SAND;
                return y > 62 || y > 58 && Math.floorMod(x, 19) == 3 && Math.floorMod(z, 13) == 4 ? 0 : 24 << 4;
            case "ice":
                if (y == 62) return patch == 2 ? GRASS : 80 << 4;
                return y > 62 ? 0 : y > 58 ? DIRT : y > 55 ? 79 << 4 : y > 53 && patch < 6 ? 0 : STONE;
            case "bonus":
                if (y < 62) return DIRT;
                if (y == 62) return GRASS;
                return y == 68 ? patch == 4 ? LEAVES : 0 : y == 63 && Math.floorMod(x * 5 + z * 3, 9) == 0 ? STONE : y == 63 && patch == 6 ? 9 << 4 : 0;
            default:
                return y < 55 ? 121 << 4 : 0;
        }
    }

    /** The height a call starts at. */
    private static int height(String name, Random random) {
        switch (name.split(" ")[0]) {
            case "dungeon": return 50 + random.nextInt(8) / 7;
            case "mushroom": return 63 + random.nextInt(10) / 9;
            case "glowstone": return 69 - random.nextInt(8) / 7;
            case "fossil": return 0;
            case "gateway": case "podium": return 54 + random.nextInt(6);
            case "island": return 60 + random.nextInt(6);
            default: return 64 + random.nextInt(10);
        }
    }

    /** The seed of a call. */
    public static long seed(int call) {
        return call * 7919L + 11;
    }

    public static Map<String, List<Call>> run(Maker maker) {
        var all = new LinkedHashMap<String, List<Call>>();
        for (String name : names()) all.put(name, run(name, maker));
        return all;
    }

    public static List<Call> run(String name, Maker maker) {
        var calls = new ArrayList<Call>();
        for (int i = 0; i < CALLS; i++) {
            var random = new Random(seed(i));
            int x = random.nextInt(16), z = random.nextInt(16), y = height(name, random);
            // the fossils' own random is the chunk's: another chunk of the nine for every call
            if (name.equals("fossil")) {
                x = i % 3 * 16 - 16;
                z = i / 3 % 3 * 16 - 16;
            }
            Game game = maker.make(name);
            boolean yes = game.generate(random, x, y, z);
            long sum = 0;
            var changed = game.changed();
            for (int[] c : changed) {
                // a source is a source, and the stem of a red mushroom is the brown one's today
                int block = c[3] == 8 << 4 ? 9 << 4 : c[3] == (100 << 4 | 10) ? 99 << 4 | 10 : c[3];
                sum += ((c[0] * 31L + c[1]) * 31 + c[2]) * 0x9E3779B97F4A7C15L * (block + 1);
            }
            for (String tile : game.tiles()) for (int k = 0, h = 7; k < tile.length(); k++) sum += (h = h * 31 + tile.charAt(k)) * 0x9E3779B97F4A7C15L;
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
