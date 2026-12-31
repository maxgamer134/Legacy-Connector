package org.kylebeep.legacyconnector.core.save;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;

/**
 * Puts changed data into a world so that a crash at any point leaves it old or new, never something in between.
 *
 * <p>Everything new is first written into a folder of its own in the world ({@link #FOLDER}), read back, and then described in a plan. Up to there the world
 * is untouched, and a folder without a plan counts for nothing. With the plan each file is moved over the old one, {@code level.dat} with the new number
 * last, and the plan goes when all are in place. A plan that is still there when the world is opened is carried to its end first ({@link #resume}). It is
 * dropped when nothing of it was done, and the world stays closed when neither is safe: files were changed by something else in between.</p>
 */
final class SaveCommit {
    static final String FOLDER = "legacyconnector_save_change", PLAN = "plan.dat";

    /** What is done on the disk (the tests stop it half way). */
    static class Disk {
        /** On the disk before anything relies on it. */
        void write(Path file, byte[] content) throws IOException {
            try (var out = FileChannel.open(file, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING, StandardOpenOption.WRITE)) {
                ByteBuffer bytes = ByteBuffer.wrap(content);
                while (bytes.hasRemaining()) out.write(bytes);
                out.force(true);
            }
        }

        /** Within one world, so it is done or it is not. */
        void move(Path from, Path to) throws IOException {
            try {
                Files.move(from, to, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(from, to, StandardCopyOption.REPLACE_EXISTING);
            }
        }

        void delete(Path file) throws IOException {
            Files.deleteIfExists(file);
        }
    }

    /** The world is partly changed and cannot be finished as things are; or it could not even be found out. */
    static final class Unfinished extends IOException {
        Unfinished(String why) {
            super(why);
        }
    }

    static Disk disk = new Disk();

    private SaveCommit() {}

    private static Path folder(Path world) {
        return world.resolve(FOLDER);
    }

    static boolean begun(Path world) {
        return Files.exists(folder(world).resolve(PLAN));
    }

    /**
     * Writes a draft into its world. {@code fallback}: the world was read from {@code level.dat_old}, which the game then puts in the place of the broken
     * file. {@code mark}: the number and what else about it goes into {@code level.dat}, by key. When this throws, {@link #begun} tells whether the world is still as it was.
     */
    static void write(Path world, boolean fallback, SaveDraft draft, CompoundTag mark) throws IOException {
        if (begun(world)) throw new Unfinished("an earlier change is not finished");
        clear(world);
        Files.createDirectories(folder(world));
        CompoundTag plan = new CompoundTag();
        ListTag files = new ListTag();
        int n = 0;
        for (Map.Entry<String, CompoundTag> e : draft.changedFiles().entrySet()) {
            Path file = world.resolve(e.getKey());
            byte[] old = Files.isRegularFile(file) ? Files.readAllBytes(file) : null;
            if (!SaveDraft.same(old == null ? null : tag(old), draft.original(e.getKey()))) throw new IOException("a file of the world was changed meanwhile");
            byte[] now = bytes(e.getValue());
            String part = n++ + ".dat";
            put(folder(world).resolve(part), now, e.getValue());
            CompoundTag line = new CompoundTag();
            line.putString("Path", e.getKey());
            line.putString("Part", part);
            if (old != null) line.putString("Old", hash(old));
            line.putString("New", hash(now));
            files.add(line);
        }
        plan.put("Files", files);
        plan.put("Before", draft.before());
        CompoundTag after = draft.level().copy();
        for (String key : mark.getAllKeys()) after.put(key, mark.get(key));
        plan.put("After", after);
        if (!SaveDraft.same(SaveDraft.own(tag(Files.readAllBytes(level(world, fallback)))), draft.before())) throw new IOException("level.dat was changed meanwhile");
        Path part = folder(world).resolve("plan.part");
        put(part, bytes(plan), plan);
        disk.move(part, folder(world).resolve(PLAN));
        if (!resume(world, fallback)) throw new IOException("the world was changed meanwhile");
    }

    /**
     * Carries a plan that is there to its end. False when there is none, or when nothing of it was done and the world has changed since, so that it was
     * dropped.
     */
    static boolean resume(Path world, boolean fallback) throws IOException {
        Path folder = folder(world);
        if (!Files.isDirectory(folder)) return false;
        if (!begun(world)) {
            clear(world);
            return false;
        }
        CompoundTag plan;
        try {
            plan = tag(Files.readAllBytes(folder.resolve(PLAN)));
        } catch (IOException | RuntimeException e) {
            throw new Unfinished("the plan of the change cannot be read");
        }
        CompoundTag before = plan.getCompound("Before"), after = plan.getCompound("After");
        ListTag files = plan.getList("Files", Tag.TAG_COMPOUND);
        Path main = level(world, fallback);
        CompoundTag root;
        try {
            root = tag(Files.readAllBytes(main));
        } catch (IOException | RuntimeException e) {
            throw new Unfinished("level.dat cannot be read");
        }
        CompoundTag own = SaveDraft.own(root);
        boolean levelDone = SaveDraft.same(own, after), fits = levelDone || SaveDraft.same(own, before), some = false;
        for (int i = 0; i < files.size(); i++) {
            CompoundTag line = files.getCompound(i);
            try {
                SaveDraft.checkPath(line.getString("Path"));
            } catch (IllegalArgumentException e) {
                throw new Unfinished("the plan of the change is not one of this layer");
            }
            if (!line.getString("Part").matches("\\d+\\.dat")) throw new Unfinished("the plan of the change is not one of this layer");
            if (levelDone) continue; // the last file that is moved: the others were in place then, and may have been saved again
            String now = hashOf(world.resolve(line.getString("Path")));
            if (now.equals(line.getString("New"))) some = true;
            else fits &= now.equals(line.getString("Old")) && hashOf(folder.resolve(line.getString("Part"))).equals(line.getString("New"));
        }
        if (!fits) {
            if (some) throw new Unfinished("files of the world were changed by something else before the change was finished");
            clear(world);
            return false;
        }
        for (int i = 0; i < files.size(); i++) {
            CompoundTag line = files.getCompound(i);
            Path file = world.resolve(line.getString("Path"));
            if (levelDone || hashOf(file).equals(line.getString("New"))) continue;
            Files.createDirectories(file.getParent());
            disk.move(folder.resolve(line.getString("Part")), file);
        }
        if (!levelDone) {
            // everything else in the file stays as it is, also what changed there since the plan was made (the world's name)
            for (String key : own.getAllKeys()) root.remove(key);
            for (String key : after.getAllKeys()) root.put(key, after.get(key));
            put(folder.resolve("level.part"), bytes(root), root);
            disk.move(folder.resolve("level.part"), main);
        }
        // the game goes back to this one when level.dat is broken: with the old number the steps would run on changed files
        Path old = world.resolve("level.dat_old");
        if (!fallback && Files.exists(old)) {
            put(folder.resolve("old.part"), bytes(root), root);
            disk.move(folder.resolve("old.part"), old);
        }
        clear(world);
        return true;
    }

    private static Path level(Path world, boolean fallback) {
        return world.resolve(fallback ? "level.dat_old" : "level.dat");
    }

    /** The plan first: without it the rest means nothing. */
    private static void clear(Path world) throws IOException {
        Path folder = folder(world);
        if (!Files.isDirectory(folder)) return;
        disk.delete(folder.resolve(PLAN));
        try {
            List<Path> parts;
            try (var list = Files.list(folder)) {
                parts = list.filter(p -> p.getFileName().toString().matches("\\d+\\.dat|[a-z]+\\.part")).toList();
            }
            for (Path part : parts) disk.delete(part);
            disk.delete(folder);
        } catch (IOException e) {
            // it means nothing any more, and the next start tries again
        }
    }

    /** Writes and reads back. */
    private static void put(Path file, byte[] content, CompoundTag tag) throws IOException {
        disk.write(file, content);
        if (!SaveDraft.same(tag(Files.readAllBytes(file)), tag)) throw new IOException("what was written does not read back the same");
    }

    private static byte[] bytes(CompoundTag tag) throws IOException {
        var out = new ByteArrayOutputStream();
        NbtIo.writeCompressed(tag, out);
        return out.toByteArray();
    }

    private static CompoundTag tag(byte[] content) throws IOException {
        return NbtIo.readCompressed(new ByteArrayInputStream(content), NbtAccounter.unlimitedHeap());
    }

    /** The empty string for a file that is not there. */
    private static String hashOf(Path file) throws IOException {
        return Files.isRegularFile(file) ? hash(Files.readAllBytes(file)) : "";
    }

    private static String hash(byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e); // every Java has it
        }
    }
}
