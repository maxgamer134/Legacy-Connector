package org.kylebeep.legacyconnector.core.worldgen;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/**
 * The questions about where the old game's plants, torches, fire and snow may stand: every block below, beside and above, in the light and in the dark. Asked in
 * the original classes once and written down (ground-rules-*.txt), and asked in ours by the test. Knows no class of any game.
 */
public final class GroundRules {
    private GroundRules() {}

    /** Places around the one that is asked for: above it, below it, on its four sides, and on the north of the ground. */
    public static final int SPOT = 0, BELOW = 1, ABOVE = 2, NORTH = 3, SOUTH = 4, WEST = 5, EAST = 6, BESIDE_GROUND = 7;

    /** A world with nothing in it but what is set here; a block is its old number times 16 plus its metadata, 0 air. */
    public interface Game {
        /** All blocks this version has. */
        List<Integer> blocks();

        void set(int place, int block);

        void light(int light, boolean sky);

        /** The block's answer to "stay", "place", "on" (the block below as an argument) or "side" (with the side clicked); null if it has no such question. */
        Boolean ask(String question, int plant, int meta, int argument);
    }

    /** Of each plant the grounds it is asked on with something beside or above it: its own and one that never holds it. */
    private static final int[] GROUNDS = {1 << 4, 2 << 4, 12 << 4, 60 << 4, 9 << 4, 88 << 4};

    /**
     * Asks everything. The answers by question: the blocks for which it was yes. {@code plants}: numbers times 16 plus the metadata of the plant itself.
     */
    public static Map<String, TreeSet<Integer>> ask(Game game, int[] plants) {
        Map<String, TreeSet<Integer>> all = new LinkedHashMap<String, TreeSet<Integer>>();
        List<Integer> blocks = game.blocks();
        for (int plant : plants) {
            int id = plant >> 4, meta = plant & 15;
            String of = id + ":" + meta + " ";
            sweep(game, all, of + "on", "on", id, meta, 0, -1, blocks);
            for (String question : new String[] {"stay", "stands", "place"}) {
                boolean stands = question.equals("stands");
                String asks = stands ? "stay" : question;
                game.set(SPOT, stands ? plant : 0);
                for (int light : new int[] {7, 12, 15}) {
                    for (int sky = 0; sky < 2; sky++) {
                        for (int water = 0; water < 2; water++) {
                            game.light(light, sky == 1);
                            game.set(BESIDE_GROUND, water == 1 ? 9 << 4 : 0);
                            sweep(game, all, of + question + " below, light " + light + (sky == 1 ? " sky" : "") + (water == 1 ? " water" : ""), asks, id, meta, 0, BELOW, blocks);
                        }
                    }
                }
                game.light(12, true);
                game.set(BESIDE_GROUND, 0);
                for (int ground : GROUNDS) {
                    game.set(BELOW, ground);
                    for (int place : new int[] {ABOVE, NORTH, SOUTH, WEST, EAST, BESIDE_GROUND}) {
                        sweep(game, all, of + question + " on " + (ground >> 4) + " at " + place, asks, id, meta, 0, place, blocks);
                    }
                }
                game.set(BELOW, 0);
                for (int place : new int[] {ABOVE, NORTH, SOUTH, WEST, EAST}) {
                    sweep(game, all, of + question + " on air at " + place, asks, id, meta, 0, place, blocks);
                }
                // half a double plant with the other half
                if (id == 175) {
                    game.set(ABOVE, id << 4 | 8);
                    sweep(game, all, of + question + " below its other half", asks, id, meta, 0, BELOW, blocks);
                    game.set(ABOVE, 0);
                }
            }
            game.set(SPOT, 0);
            for (int side = 0; side < 6; side++) {
                for (int place : new int[] {BELOW, ABOVE, NORTH, SOUTH, WEST, EAST}) {
                    sweep(game, all, of + "side " + side + " at " + place, "side", id, meta, side, place, blocks);
                }
                // with a block above that a vine may not hang from
                game.set(ABOVE, 20 << 4);
                for (int place : new int[] {NORTH, SOUTH, WEST, EAST}) {
                    sweep(game, all, of + "side " + side + " at " + place + " under glass", "side", id, meta, side, place, blocks);
                }
                game.set(ABOVE, 0);
            }
        }
        return all;
    }

    private static void sweep(Game game, Map<String, TreeSet<Integer>> all, String name, String question, int id, int meta, int argument, int place, List<Integer> blocks) {
        TreeSet<Integer> yes = new TreeSet<Integer>();
        for (int block : blocks) {
            if (place >= 0) game.set(place, block);
            Boolean answer = game.ask(question, id, meta, place < 0 ? block : argument);
            if (answer == null) {
                if (place >= 0) game.set(place, 0);
                return;
            }
            if (answer) yes.add(block);
        }
        if (place >= 0) game.set(place, 0);
        all.put(name, yes);
    }

    /** One line for all questions with the same answer: the answer, then the questions. A block with all its metadata is its number alone. */
    public static List<String> write(Map<String, TreeSet<Integer>> all, List<Integer> blocks) {
        Map<String, List<String>> by = new LinkedHashMap<String, List<String>>();
        for (Map.Entry<String, TreeSet<Integer>> e : all.entrySet()) {
            TreeSet<Integer> no = new TreeSet<Integer>(blocks);
            no.removeAll(e.getValue());
            int space = e.getKey().indexOf(' ');
            String plant = e.getKey().substring(0, space);
            String line = plant + "\t" + (no.size() < e.getValue().size() ? "all but " + list(no, blocks) : list(e.getValue(), blocks));
            List<String> names = by.get(line);
            if (names == null) by.put(line, names = new ArrayList<String>());
            names.add(e.getKey().substring(space + 1));
        }
        List<String> lines = new ArrayList<String>();
        lines.add("blocks\t" + list(new TreeSet<Integer>(blocks), java.util.Collections.<Integer>emptyList()));
        for (Map.Entry<String, List<String>> e : by.entrySet()) {
            StringBuilder s = new StringBuilder(e.getKey());
            for (String name : e.getValue()) s.append('\t').append(name);
            lines.add(s.toString());
        }
        return lines;
    }

    /** The blocks the answers were asked for. */
    public static List<Integer> blocks(List<String> lines) {
        List<Integer> blocks = new ArrayList<Integer>();
        for (String line : lines) {
            if (!line.startsWith("blocks\t")) continue;
            for (String one : line.substring(7).split(" ")) {
                int slash = one.indexOf('/'), metas = Integer.parseInt(one.substring(slash + 1), 16);
                for (int meta = 0; meta < 16; meta++) if ((metas >> meta & 1) != 0) blocks.add(Integer.parseInt(one.substring(0, slash)) << 4 | meta);
            }
        }
        return blocks;
    }

    /** The blocks by number, with the metadata as a hexadecimal mask where it is not all of {@code blocks}. */
    public static String list(TreeSet<Integer> set, List<Integer> blocks) {
        Map<Integer, Integer> has = new LinkedHashMap<Integer, Integer>();
        for (int b : blocks) has.put(b >> 4, (has.containsKey(b >> 4) ? has.get(b >> 4) : 0) | 1 << (b & 15));
        Map<Integer, Integer> mine = new LinkedHashMap<Integer, Integer>();
        for (int b : set) mine.put(b >> 4, (mine.containsKey(b >> 4) ? mine.get(b >> 4) : 0) | 1 << (b & 15));
        StringBuilder s = new StringBuilder();
        for (Map.Entry<Integer, Integer> e : mine.entrySet()) {
            if (s.length() > 0) s.append(' ');
            s.append(e.getKey());
            if (!e.getValue().equals(has.get(e.getKey()))) s.append('/').append(Integer.toHexString(e.getValue()));
        }
        return s.length() == 0 ? "none" : s.toString();
    }

    /** What {@link #write} wrote. */
    public static Map<String, TreeSet<Integer>> read(List<String> lines, List<Integer> blocks) {
        Map<String, TreeSet<Integer>> all = new LinkedHashMap<String, TreeSet<Integer>>();
        for (String line : lines) {
            if (line.isEmpty() || line.startsWith("#") || line.startsWith("blocks\t")) continue;
            String[] part = line.split("\t");
            boolean but = part[1].startsWith("all but ");
            String text = but ? part[1].substring(8) : part[1];
            TreeSet<Integer> set = new TreeSet<Integer>();
            if (!text.equals("none")) {
                for (String one : text.split(" ")) {
                    int slash = one.indexOf('/');
                    int id = Integer.parseInt(slash < 0 ? one : one.substring(0, slash)), metas = slash < 0 ? 0xFFFF : Integer.parseInt(one.substring(slash + 1), 16);
                    for (int b : blocks) if (b >> 4 == id && (metas >> (b & 15) & 1) != 0) set.add(b);
                }
            }
            if (but) {
                TreeSet<Integer> rest = new TreeSet<Integer>(blocks);
                rest.removeAll(set);
                set = rest;
            }
            for (int i = 2; i < part.length; i++) all.put(part[0] + " " + part[i], set);
        }
        return all;
    }
}
