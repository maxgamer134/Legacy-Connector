package org.kylebeep.legacyconnector.core.save;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import org.kylebeep.legacyconnector.core.UnitWorlds;

/**
 * The copy of a world's data that the {@link SaveStep steps} change: the layer's own parts of {@code level.dat} and its own files. The world itself is not
 * touched. Chunks, players and what mods saved are not here on purpose.
 */
public final class SaveDraft {
    static final String OWN = "legacyconnector";
    /** Lines about skipped data that are written out; the others are counted. */
    static final int TOLD = 20;

    private final Path world;
    private final CompoundTag before, level;
    /** By path below the world's folder; the tags are null for a file that is not there. */
    private final Map<String, CompoundTag> read = new TreeMap<>(), files = new TreeMap<>();
    private final Map<String, Integer> skipped = new LinkedHashMap<>();
    private int more;

    /** {@code root}: the world's {@code level.dat}, or a part of it with everything of the layer. */
    SaveDraft(Path world, CompoundTag root) {
        this.world = world;
        before = own(root).copy();
        level = before.copy();
    }

    /** What the layer keeps in {@code level.dat}, by its own keys ({@code legacyconnector...}), to be changed in place. */
    public CompoundTag level() {
        return level;
    }

    /**
     * One of the layer's files, to be changed in place; null when the world has none. {@code path}: below the world's folder, such as
     * {@code data/legacyconnector_weather.dat}. An exception for a file that cannot be read: a step that can do without it says so with {@link #skip}.
     */
    public CompoundTag file(String path) throws IOException {
        checkPath(path);
        if (files.containsKey(path)) return files.get(path);
        Path file = world.resolve(path);
        CompoundTag tag = Files.isRegularFile(file) ? NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()) : null;
        read.put(path, tag);
        CompoundTag copy = tag == null ? null : tag.copy();
        files.put(path, copy);
        return copy;
    }

    /** Makes a file, or replaces it as a whole. */
    public void file(String path, CompoundTag content) throws IOException {
        if (content == null) throw new IllegalArgumentException("a step cannot delete a file");
        file(path); // what is there now: compared with the world once more before it is written
        files.put(path, content);
    }

    /** Data that did not come over, for the log: what kind it is, no names of players, no folders. */
    public void skip(String what) {
        String line = what.length() > 200 ? what.substring(0, 200) + "..." : what;
        if (skipped.containsKey(line) || skipped.size() < TOLD) skipped.merge(line, 1, Integer::sum);
        else more++;
    }

    /** Also asked about a path in a plan on the disk: a world from elsewhere must not lead out of its folder. */
    static void checkPath(String path) {
        String[] parts = path.split("/", -1);
        String name = parts[parts.length - 1];
        boolean fits = parts.length >= 2 && parts[parts.length - 2].equals("data") && name.startsWith(OWN + "_") && name.endsWith(".dat") && path.indexOf('\\') < 0 && path.indexOf(':') < 0;
        for (String part : parts) fits &= !part.isEmpty() && !part.equals(".") && !part.equals("..");
        if (!fits) throw new IllegalArgumentException("not a file of the layer: " + name);
        // read together with level.dat, before a change of files is written, and with numbers of its own (its eras)
        if (name.equals(UnitWorlds.FILE)) throw new IllegalArgumentException(name + " has numbers of its own");
    }

    // ------------------------------------------------------------------ after the steps

    /** Basic order after each step: only the layer's own things, and the number is not a step's business. */
    void check() {
        for (String key : level.getAllKeys()) if (!key.startsWith(OWN)) throw new IllegalStateException("a part of level.dat that is not the layer's: " + key);
        if (!same(level.get(SaveMark.KEY), before.get(SaveMark.KEY))) throw new IllegalStateException("the number itself was changed");
    }

    CompoundTag before() {
        return before;
    }

    /** The files that are not as they were. */
    Map<String, CompoundTag> changedFiles() {
        Map<String, CompoundTag> out = new TreeMap<>();
        files.forEach((path, tag) -> {
            if (!same(tag, read.get(path))) out.put(path, tag);
        });
        return out;
    }

    boolean changed() {
        return !same(level, before) || !changedFiles().isEmpty();
    }

    /** What a file held when the steps read it, or null. */
    CompoundTag original(String path) {
        return read.get(path);
    }

    List<String> skipped() {
        List<String> out = new ArrayList<>();
        skipped.forEach((what, times) -> out.add(times == 1 ? what : what + " (" + times + " times)"));
        if (more > 0) out.add("and " + more + " more");
        return out;
    }

    // ------------------------------------------------------------------ tags

    /** The layer's parts of a {@code level.dat}; the tags in it are the same objects. */
    static CompoundTag own(CompoundTag root) {
        CompoundTag out = new CompoundTag();
        for (String key : root.getAllKeys()) if (key.startsWith(OWN)) out.put(key, root.get(key));
        return out;
    }

    /** The same content as far as a file can hold it: the game's own comparison finds no two NaN alike. */
    static boolean same(Tag a, Tag b) {
        if (a == b) return true;
        if (a == null || b == null || a.getId() != b.getId()) return false;
        if (a instanceof CompoundTag x) {
            CompoundTag y = (CompoundTag) b;
            if (!x.getAllKeys().equals(y.getAllKeys())) return false;
            for (String key : x.getAllKeys()) if (!same(x.get(key), y.get(key))) return false;
            return true;
        }
        if (a instanceof ListTag x) {
            ListTag y = (ListTag) b;
            if (x.size() != y.size()) return false;
            for (int i = 0; i < x.size(); i++) if (!same(x.get(i), y.get(i))) return false;
            return true;
        }
        if (a instanceof FloatTag x && Float.isNaN(x.getAsFloat())) return Float.isNaN(((FloatTag) b).getAsFloat());
        if (a instanceof DoubleTag x && Double.isNaN(x.getAsDouble())) return Double.isNaN(((DoubleTag) b).getAsDouble());
        return a.equals(b);
    }
}
