package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.commons.ClassRemapper;
import org.objectweb.asm.commons.SimpleRemapper;
import org.objectweb.asm.tree.ClassNode;

/** Mod code that knew no height below 0: the classes here are compiled as a mod's would be, changed by the pass, loaded and run. */
public class BelowZero1171Test {
    public static class Box {
        public double minY;
    }

    /** The search of Minecraft's boat up to 1.17.1, as mods copied it: the water of each column is given by its height. */
    public static class Ship {
        public double waterLevel;
        public double largest;

        public boolean checkInWater(Box box, double[] water) {
            boolean touches = false;
            this.waterLevel = Double.MIN_VALUE;
            for (double height : water) {
                float f = (float) height;
                this.waterLevel = Math.max((double) f, this.waterLevel);
                touches |= box.minY < (double) f;
            }
            return touches;
        }

        /** A largest value that is no height keeps its start. */
        public double strongest(double[] hits) {
            this.largest = Double.MIN_VALUE;
            for (double hit : hits) this.largest = Math.max(hit, this.largest);
            return this.largest;
        }

        /** The same of a box, but in a local: not the boat's field. */
        public double plain(Box box) {
            this.largest = Double.MIN_VALUE;
            return this.largest + box.minY;
        }
    }

    /** The world the changed code asks here. */
    public static class Limits {
        public static int bottom() { return -64; }
        public static int lastY() { return 319; }
        public static int top() { return 320; }
        public static int top(Object level) { return 320; }
        public static int fromBottom(int y) { return -64 + y; }
    }

    /** A box as Flywheel 0.2 has it. */
    public static class Grid {
        public int minX, minY, minZ, maxX, maxY, maxZ;

        public Grid(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
        }

        public static Grid from(int chunkX, int chunkZ) {
            int x = chunkX << 4;
            int z = chunkZ << 4;
            return new Grid(x, 0, z, x + 16, 256, z + 16);
        }

        public static Grid cube() {
            return new Grid(0, 0, 0, 16, 16, 16);
        }

        public void heights(Consumer<Integer> each) {
            for (int y = Math.max(minY, 0); y < Math.min(maxY, 255); y++) each.accept(y);
        }

        public int colour() {
            return Math.max(minX, 0) + Math.min(maxX, 255);
        }
    }

    /** Cut at the lower end only: no world is meant. */
    public static class Above {
        public int minY, maxY;

        public int cut() {
            return Math.max(minY, 0) + Math.min(maxY, 100);
        }
    }

    /** A contraption as Create 0.3 has it: it cuts the box of the other class. */
    public static class Lighter {
        public Grid volume(Grid box) {
            box.minY = Math.max(box.minY, 0);
            box.maxY = Math.min(box.maxY, 255);
            return box;
        }
    }

    /** A place, as a position of the game answers its height. */
    public static class Place {
        public int y;

        public int getY() {
            return y;
        }
    }

    /** A rope: its box goes from the block that holds it down to the ground. */
    public static class Rope {
        public Grid hangs(Place place, int holder) {
            while (place.y != holder && place.getY() < 256) place.y++;
            Grid box = new Grid(0, 0, 0, 1, place.y, 1);
            box.minY = 1;
            return box;
        }

        public Grid leftAlone(Place place) {
            Grid box = new Grid(0, 5, 0, 1, place.getY(), 1);
            box.minY = 1;
            return box;
        }
    }

    /** Two boxes, each cut at one end only. */
    public static class Halves {
        public int cut(Grid low, Above high) {
            return Math.max(low.minY, 0) + Math.min(high.maxY, 255);
        }
    }

    private static ClassNode read(Class<?> type) throws Exception {
        try (InputStream in = type.getResourceAsStream("/" + type.getName().replace('.', '/') + ".class")) {
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, 0);
            return node;
        }
    }

    private static Class<?> load(ClassNode node) {
        ClassWriter out = new ClassWriter(0);
        node.accept(new ClassRemapper(out, new SimpleRemapper(WorldCutBoxes1171.HELPER, Limits.class.getName().replace('.', '/'))));
        byte[] code = out.toByteArray();
        return new ClassLoader(BelowZero1171Test.class.getClassLoader()) {
            Class<?> define() {
                return defineClass(node.name.replace('/', '.'), code, 0, code.length);
            }
        }.define();
    }

    private static double waterLevel(Class<?> ship, double boxMinY, double... water) throws Exception {
        Object s = ship.getConstructor().newInstance();
        Box box = new Box();
        box.minY = boxMinY;
        ship.getMethod("checkInWater", Box.class, double[].class).invoke(s, box, water);
        return ship.getField("waterLevel").getDouble(s);
    }

    @Test
    void aBoatKnowsTheWaterBelowZero() throws Exception {
        assertEquals(Double.MIN_VALUE, waterLevel(Ship.class, -61.2, -61.5, -60.5), "the old search, water below 0");
        ClassNode node = read(Ship.class);
        assertEquals(1, WaterLevelStart.apply(node));
        Class<?> ship = load(node);
        assertEquals(-60.5, waterLevel(ship, -61.2, -61.5, -60.5));
        assertEquals(62.5, waterLevel(Ship.class, 62, 61.5, 62.5));
        assertEquals(62.5, waterLevel(ship, 62, 61.5, 62.5), "above 0 nothing changes");
    }

    @Test
    void aLargestValueThatIsNoHeightKeepsItsStart() throws Exception {
        ClassNode node = read(Ship.class);
        WaterLevelStart.apply(node);
        Class<?> ship = load(node);
        Object s = ship.getConstructor().newInstance();
        assertEquals(Double.MIN_VALUE, ship.getMethod("strongest", double[].class).invoke(s, (Object) new double[] {-3}));
        assertEquals(Double.MIN_VALUE, ship.getMethod("plain", Box.class).invoke(s, new Box()));
    }

    @Test
    void theOldFamiliesAreCoveredAndOthersAreNot() throws Exception {
        assertEquals(1, WaterLevelStart.applyOld(read(Ship.class), LegacyVersion.V1_7_10));
        assertEquals(1, WaterLevelStart.applyOld(read(Ship.class), LegacyVersion.V1_12_2));
        assertEquals(0, WaterLevelStart.applyOld(read(Ship.class), LegacyVersion.V1_20_1));
    }

    @SuppressWarnings("unchecked")
    private static List<Integer> heights(Object grid) throws Exception {
        List<Integer> out = new ArrayList<>();
        grid.getClass().getMethod("heights", Consumer.class).invoke(grid, (Consumer<Integer>) out::add);
        return out;
    }

    @Test
    void aBoxReachesTheWorldsRealLimits() throws Exception {
        assertEquals(List.of(), heights(new Grid(0, -60, 0, 1, -57, 1)));
        ClassNode node = read(Grid.class);
        assertEquals(4, WorldCutBoxes1171.apply(node));
        Class<?> grid = load(node);
        var make = grid.getConstructor(int.class, int.class, int.class, int.class, int.class, int.class);
        assertEquals(List.of(-60, -59, -58), heights(make.newInstance(0, -60, 0, 1, -57, 1)));
        assertEquals(List.of(300, 301), heights(make.newInstance(0, 300, 0, 1, 302, 1)));
        assertEquals(List.of(-64, -63), heights(make.newInstance(0, -90, 0, 1, -62, 1)), "nothing under the world");
        assertEquals(List.of(317, 318), heights(make.newInstance(0, 317, 0, 1, 400, 1)), "the last height is left out as before");
    }

    @Test
    void aChunksBoxIsAsHighAsTheWorld() throws Exception {
        ClassNode node = read(Grid.class);
        WorldCutBoxes1171.apply(node);
        Class<?> grid = load(node);
        Object column = grid.getMethod("from", int.class, int.class).invoke(null, 2, -1);
        assertEquals(List.of(32, -64, -16, 48, 320, 0), numbers(column));
        assertEquals(List.of(0, 0, 0, 16, 16, 16), numbers(grid.getMethod("cube").invoke(null)));
        Object wide = grid.getConstructor(int.class, int.class, int.class, int.class, int.class, int.class).newInstance(-5, 0, 0, 999, 0, 0);
        assertEquals(255, grid.getMethod("colour").invoke(wide), "other numbers keep 0 and 255");
    }

    private static List<Integer> numbers(Object grid) throws Exception {
        List<Integer> out = new ArrayList<>();
        for (String name : new String[] {"minX", "minY", "minZ", "maxX", "maxY", "maxZ"}) out.add(grid.getClass().getField(name).getInt(grid));
        return out;
    }

    @Test
    void aBoxCutByAnotherClassReachesTheWorldsLimits() throws Exception {
        assertEquals(List.of(0, 0, 0, 1, -50, 1), numbers(new Lighter().volume(new Grid(0, -60, 0, 1, -50, 1))), "the old cut: nothing left of it");
        ClassNode node = read(Lighter.class);
        assertEquals(2, WorldCutBoxes1171.apply(node));
        Class<?> type = load(node);
        Object lighter = type.getConstructor().newInstance();
        var volume = type.getMethod("volume", Grid.class);
        assertEquals(List.of(0, -60, 0, 1, -50, 1), numbers(volume.invoke(lighter, new Grid(0, -60, 0, 1, -50, 1))));
        assertEquals(List.of(0, 258, 0, 1, 264, 1), numbers(volume.invoke(lighter, new Grid(0, 258, 0, 1, 264, 1))));
        assertEquals(List.of(0, -64, 0, 1, 319, 1), numbers(volume.invoke(lighter, new Grid(0, -99, 0, 1, 999, 1))), "no further than the world");
        assertEquals(0, WorldCutBoxes1171.apply(read(Halves.class)));
    }

    @Test
    void aBoxLetDownToTheGroundReachesTheRealOne() throws Exception {
        Place at = new Place();
        at.y = -40;
        assertEquals(List.of(0, 1, 0, 1, -30, 1), numbers(new Rope().hangs(at, -30)), "the old box: nothing below 0");
        ClassNode node = read(Rope.class);
        assertEquals(1, WorldCutBoxes1171.apply(node));
        Class<?> type = load(node);
        Object rope = type.getConstructor().newInstance();
        at.y = -40;
        assertEquals(List.of(0, -63, 0, 1, -30, 1), numbers(type.getMethod("hangs", Place.class, int.class).invoke(rope, at, -30)));
        assertEquals(List.of(0, 1, 0, 1, -30, 1), numbers(type.getMethod("leftAlone", Place.class).invoke(rope, at)), "no search to the top: another box");
    }

    @Test
    void aBoxThatIsNotCutToTheWorldStays() throws Exception {
        assertEquals(0, WorldCutBoxes1171.apply(read(Above.class)));
        assertEquals(0, WorldCutBoxes1171.apply(read(Box.class)));
    }
}
