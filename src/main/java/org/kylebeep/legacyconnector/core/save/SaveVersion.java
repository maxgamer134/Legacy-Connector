package org.kylebeep.legacyconnector.core.save;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.kylebeep.legacyconnector.core.WorldQuestion;
import org.kylebeep.legacyconnector.core.WorldStateReset;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The number of the form in which the layer saves its own data, in {@code level.dat} ({@link SaveMark}), and what happens when a world with another number is
 * opened.
 *
 * <p>While {@code level.dat} is read, the {@link SaveStep steps} from the world's number to {@link #CURRENT} run on a copy ({@link SaveDraft}). When nothing
 * comes out changed the world just gets the number with the first save of its running server. Otherwise a client asks and a dedicated server goes on by
 * itself; either way a backup is made ({@link WorldQuestion}), and then the change is written as a whole ({@link SaveCommit}). A step that fails, or a
 * change that could not be written, keeps the world closed.</p>
 *
 * <p>The game writes {@code level.dat} from an empty compound, also of worlds it has not opened ("Optimize World", {@link #optimizing}): those keep all the
 * layer has in them, and the mark they have. That of a newer world says that this build wrote it.</p>
 */
public final class SaveVersion {
    /** Raised by one with every change of the form, together with a step in {@link #STEPS}. */
    public static final int CURRENT = 1;
    static final List<SaveStep> STEPS = List.of(
            new SaveStep(0, 1, "first-number", draft -> {})); // worlds from before the number: the form is the same

    /** What a dedicated server does with a world that a newer build saved, or whose number cannot be read. It never waits for an answer. */
    enum NewerOnServer {
        /** Stops before anything is written. Nothing is lost, but the server is down until the newer build is back or its owner starts it with {@link Flags#OPEN_NEWER_WORLD}. */
        REFUSE,
        /**
         * The server comes up. What the newer build saved in a form this one does not know may be read wrongly or be lost from the world; the backup has it,
         * and what is played from then on is not in the backup.
         */
        BACK_UP_AND_GO_ON
    }

    /** The one line that decides. */
    static final NewerOnServer NEWER_ON_SERVER = NewerOnServer.REFUSE;

    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/SaveVersion");
    /** Parts of {@code level.dat} this build writes or leaves out itself; others in a newer world are kept as they are. */
    private static final Set<String> KNOWN = Set.of("legacyconnector_numbers", "legacyconnector_names", "legacyconnector_world", "legacyconnector_units", "legacyconnector_original",
            "legacyconnector_absent_blocks", SaveMark.KEY);

    /** The part of {@code WorldNotes}. */
    private static final String NOTES = "legacyconnector_world";

    /** The original game's numbers ({@code OriginalIds}): taken from the loader's table in the world's file, which the game does not write again. */
    private static final String ORIGINAL = "legacyconnector_original";

    static SaveChain chain = new SaveChain(CURRENT, STEPS);

    enum Kind {
        /** Being read. */
        UNREAD(false),
        /** Made now. */
        NEW(false),
        CURRENT(false),
        /** An older number, and nothing to change. */
        UNCHANGED(false),
        /** A newer world that this build has written before: asked about then. */
        KNOWN_NEWER(false),
        CONVERT(true), NEWER(true), DAMAGED(true), FAILED(true);

        /** Nothing is written into such a world before a yes. */
        final boolean asks;

        Kind(boolean asks) {
            this.asks = asks;
        }
    }

    /** The world that was read last, or a new one. */
    private static final class Open {
        final Path world;
        final boolean fallback;
        /** Written with the mark: marks that could not be read, and parts only a newer build knows. */
        final CompoundTag also = new CompoundTag();
        Kind kind = Kind.UNREAD;
        SaveMark mark;
        /** What the file says from now on. */
        CompoundTag next;
        SaveDraft draft;
        Component failure;
        boolean asked, agreed, told;

        Open(Path world, boolean fallback) {
            this.world = world;
            this.fallback = fallback;
        }

        void fail(Component why) {
            kind = Kind.FAILED;
            failure = why;
            draft = null;
        }
    }

    private static Open open;
    private static final List<String> REPORT = new ArrayList<>();
    private static final int REPORTED = 200;

    static {
        WorldStateReset.onServerStopped(SaveVersion::closed); // not at the client's logout: the world is saved after that
    }

    private SaveVersion() {}

    /** At the game's start: steps that do not fit together would close every older world. */
    public static void check() {
        for (String problem : chain.problems()) LOG.error("The steps for older worlds do not fit together, worlds that need them stay closed: {}", problem);
    }

    // ------------------------------------------------------------------ reading

    /** Before {@code level.dat} is read ({@code fallback}: {@code level.dat_old}); a change that was cut short is finished here. */
    public static synchronized void beforeRead(Path world, boolean fallback) {
        open = new Open(normal(world), fallback);
        try {
            if (SaveCommit.resume(open.world, fallback)) say("A change of this world's saved data that was cut short is finished now");
        } catch (Throwable t) {
            failed(open, t, "The change of this world's saved data that was begun earlier could not be finished ({})", unfinished(t));
        }
    }

    /**
     * "Optimize World" is about to write a world, its land too, that nobody reads for the layer. A change that was cut short is finished here. What is to be
     * asked about first, or null; the world of an older build is not changed by the steps and needs no answer.
     */
    public static synchronized Ask optimizing(Path world) {
        open = null; // one that was read before and not started counts for nothing
        Open now = new Open(normal(world), false);
        try {
            if (SaveCommit.resume(now.world, false)) say("A change of this world's saved data that was cut short is finished now");
        } catch (Throwable t) {
            failed(now, t, "The change of this world's saved data that was begun earlier could not be finished ({})", unfinished(t));
            return new Ask(now, true);
        }
        try {
            SaveMark mark = now.mark = SaveMark.read(NbtIo.readCompressed(now.world.resolve("level.dat"), NbtAccounter.unlimitedHeap()));
            if (!mark.damaged() && mark.number() <= chain.target) return null;
            say("A world with " + (mark.damaged() ? "a number that cannot be read" : "number " + mark.number()) + " is to be optimized; this build writes number " + chain.target);
            if (mark.writtenBy().contains(chain.target)) return null; // asked about when it was written the first time
            now.kind = mark.damaged() ? Kind.DAMAGED : Kind.NEWER;
        } catch (Throwable t) {
            failed(now, t, "The form of this world's saved data could not be told ({})", unread(t));
        }
        return new Ask(now, true);
    }

    /** {@code level.dat} as the other parts of the layer are to read it: with today's form of their data. {@code root} is not changed. */
    public static synchronized CompoundTag onLevelRead(CompoundTag root) {
        Open now = open;
        if (now == null || now.kind != Kind.UNREAD) return root;
        try {
            return read(now, root);
        } catch (Throwable t) {
            // the game would log it and open the world all the same
            failed(now, t, "The form of this world's saved data could not be told ({})", unread(t));
            return root;
        }
    }

    private static CompoundTag read(Open now, CompoundTag root) {
        SaveMark mark = now.mark = SaveMark.read(root);
        for (String key : root.getAllKeys()) if (key.startsWith(SaveMark.UNREADABLE) || key.startsWith(NOTES + "_unreadable")) now.also.put(key, root.get(key).copy());
        if (mark.damaged()) keep(now, SaveMark.UNREADABLE, mark.tag());
        Tag notes = damagedNotes(root.get(NOTES));
        if (notes != null) {
            keep(now, NOTES + "_unreadable", notes);
            warn("A part of " + NOTES + " in level.dat cannot be read. It stays there as " + NOTES + "_unreadable");
        }
        int target = chain.target;
        String found = mark.damaged() ? "a number that cannot be read" : mark.missing() ? "no number (saved before there was one, or never with this layer)" : "number " + mark.number();
        if (!mark.writtenBy().isEmpty()) found += ", since then also saved by builds with number " + mark.writtenBy();
        say("Saved data of this world: " + found + "; this build writes number " + target);

        if (mark.number() > target) {
            for (String key : root.getAllKeys()) {
                if (key.startsWith(SaveDraft.OWN) && !KNOWN.contains(key.replaceFirst("_(unreadable\\d*|earlier)$", ""))) now.also.put(key, root.get(key).copy());
            }
            now.next = mark.alsoWrittenBy(target);
            now.kind = mark.writtenBy().contains(target) ? Kind.KNOWN_NEWER : Kind.NEWER;
            now.agreed = now.kind == Kind.KNOWN_NEWER;
            if (now.agreed) warn("A newer Legacy Connector saved this world, and it was opened with this one before. What only the newer one knows may be missing");
            return root;
        }
        List<SaveStep> path = chain.path(mark.start());
        now.next = mark.raised(target, path);
        if (path.isEmpty()) {
            now.kind = Kind.CURRENT;
            return root;
        }
        SaveDraft draft = new SaveDraft(now.world, root);
        long all = System.nanoTime();
        boolean changed = false;
        for (SaveStep step : path) {
            long start = System.nanoTime();
            try {
                step.work().run(draft);
                draft.check();
                changed = draft.changed();
            } catch (Throwable t) {
                tellSkipped(draft);
                failed(now, t, "Step " + step.id() + " (" + step.from() + " -> " + step.to() + ") failed ({}), the world stays closed and as it was", text("failed.step",
                        "This world was saved by an older Legacy Connector. Bringing its data to today's form failed in step %s (%s). Nothing in the world was changed. Open it with the version it was last played with, and please report this with the log.",
                        step.id(), name(t)));
                return root;
            }
            say("Step " + step.id() + " (" + step.from() + " -> " + step.to() + "): " + ms(start) + " ms");
        }
        tellSkipped(draft);
        say(path.size() + " step(s) in " + ms(all) + " ms, " + (changed ? "to be written after a backup" : "nothing to change in this world"));
        now.kind = mark.damaged() ? Kind.DAMAGED : changed ? Kind.CONVERT : Kind.UNCHANGED;
        if (!changed) return root;
        now.draft = draft;
        CompoundTag out = new CompoundTag();
        for (String key : root.getAllKeys()) if (!key.startsWith(SaveDraft.OWN)) out.put(key, root.get(key));
        CompoundTag level = draft.level().copy(); // the readers may keep parts of it
        for (String key : level.getAllKeys()) out.put(key, level.get(key));
        return out;
    }

    /** Beside what was kept earlier; the same thing once. */
    private static void keep(Open now, String as, Tag tag) {
        String key = as;
        for (int n = 2; now.also.contains(key); n++) {
            if (tag.equals(now.also.get(key))) return;
            key = as + n;
        }
        now.also.put(key, tag.copy());
    }

    /** What {@code WorldNotes} cannot read of its part and writes anew with the next save; null when there is nothing. */
    static Tag damagedNotes(Tag notes) {
        if (notes == null) return null;
        if (!(notes instanceof CompoundTag all)) return notes;
        CompoundTag out = new CompoundTag();
        for (String part : new String[] {"GameRules", "DimensionData", "UsedDimensions", "ModernDimensions"}) {
            Tag tag = all.get(part);
            if (tag == null) continue;
            boolean good = tag instanceof CompoundTag;
            if (good && part.equals("UsedDimensions")) for (String version : ((CompoundTag) tag).getAllKeys()) good &= ((CompoundTag) tag).get(version) instanceof IntArrayTag;
            if (!good) out.put(part, tag);
        }
        return out.isEmpty() ? null : out;
    }

    private static void tellSkipped(SaveDraft draft) {
        for (String what : draft.skipped()) warn("Not brought over: " + what);
    }

    // ------------------------------------------------------------------ the question

    /** What {@link WorldQuestion} asks first about the world just read. */
    public static final class Ask {
        private final Kind kind;
        private final Component failure;
        private final int number;
        /** The world is not to be opened but to be optimized. */
        private final boolean optimize;

        private Ask(Open open, boolean optimize) {
            this.optimize = optimize;
            kind = open.kind;
            failure = open.failure;
            number = open.mark == null ? 0 : open.mark.number();
        }

        /** Nothing to choose: the world stays closed. */
        public boolean refusal() {
            return kind == Kind.FAILED;
        }

        public Component title() {
            return switch (kind) {
                case NEWER -> text("newer.title", "World from a newer Legacy Connector");
                case DAMAGED -> text("damaged.title", "World with unclear data");
                case FAILED -> text("failed.title", "This world cannot be opened");
                default -> text("older.title", "World from an older Legacy Connector");
            };
        }

        public Component message() {
            if (optimize && kind == Kind.NEWER) return text("newer.optimize", "This world was saved by a newer Legacy Connector (save number %s, this one writes %s). Optimizing writes the world's land again with this version, and what the newer one saved in another form can be lost from it. It is safer to cancel and to optimize the world with the newer version.",
                    number, chain.target);
            if (optimize && kind == Kind.DAMAGED) return text("damaged.optimize", "The save number that Legacy Connector keeps in this world cannot be read, so it may come from a newer version. Optimizing writes the world's land again with this version, and what a newer one saved in another form can be lost from it.");
            return switch (kind) {
                case NEWER -> text("newer", "This world was saved by a newer Legacy Connector (save number %s, this one writes %s). What the newer one saved in another form can be read wrongly here and be lost from the world. It is safer to cancel and to use the newer version again.",
                        number, chain.target);
                case DAMAGED -> text("damaged", "The save number that Legacy Connector keeps in this world cannot be read, so it may come from an older or a newer version. If you continue, it is treated as one from before there was a number.");
                case FAILED -> failure;
                default -> text("older", "This world was saved by an older Legacy Connector. Some of what it keeps in the world is brought to today's form. The older version cannot read that part afterwards.");
            };
        }

        /** The answer given on the command line, or null. That to another question does not open a newer world. */
        public WorldQuestion.Answer preset() {
            if (refusal()) return null;
            String value = System.getProperty("fml.queryResult");
            if (value != null && value.trim().equalsIgnoreCase("cancel")) return WorldQuestion.Answer.CANCEL;
            boolean yes = kind == Kind.CONVERT ? value != null && value.trim().equalsIgnoreCase("confirm") : Flags.OPEN_NEWER_WORLD.on();
            return yes ? WorldQuestion.Answer.CONFIRM : null;
        }

        /** The answer of a dedicated server nobody has given one: it does not wait. */
        public WorldQuestion.Answer server() {
            return server(NEWER_ON_SERVER);
        }

        WorldQuestion.Answer server(NewerOnServer newer) {
            if (kind == Kind.CONVERT) {
                LOG.warn("{} A backup is made first.", message().getString());
                return WorldQuestion.Answer.CONFIRM;
            }
            if (newer == NewerOnServer.BACK_UP_AND_GO_ON) {
                LOG.warn("{} The server goes on after a backup.", message().getString());
                return WorldQuestion.Answer.CONFIRM;
            }
            LOG.error("{} The server does not open it. Install the newer version again, or start once with -D{}=true to open the world with this one after a backup.",
                    message().getString(), Flags.OPEN_NEWER_WORLD.property());
            return WorldQuestion.Answer.CANCEL;
        }
    }

    /** What is to be asked about the world just read, or null; asked once. */
    public static synchronized Ask takeAsk() {
        if (open == null || open.asked || !open.kind.asks) return null;
        open.asked = true;
        return new Ask(open, false);
    }

    /** All questions have a yes and the backup is made: the change is written. Null when the world may open, otherwise why it stays closed. */
    public static synchronized Component agreed() {
        Open now = open;
        if (now == null || !now.kind.asks || now.agreed) return null;
        if (now.kind == Kind.FAILED) return now.failure;
        if (now.draft != null) {
            long start = System.nanoTime();
            CompoundTag marks = now.also.copy();
            marks.put(SaveMark.KEY, now.next);
            try {
                SaveCommit.write(now.world, now.fallback, now.draft, marks);
            } catch (Throwable t) {
                boolean begun = SaveCommit.begun(now.world);
                failed(now, t, begun ? "The world's saved data was changed only in part ({}); the change goes on when the world is opened again"
                        : "The changed data could not be written ({}), the world is as it was", begun ? unfinished(t)
                        : text("failed.write", "The changed data could not be written (%s). Nothing in the world was changed. Is there space on the disk?", name(t)));
                return now.failure;
            }
            say("The changed data is written, the world has number " + chain.target + " now: " + ms(start) + " ms");
            now.draft = null;
        }
        now.agreed = true;
        return null;
    }

    private static Component unread(Throwable t) {
        return text("failed.read", "Legacy Connector could not tell in which form this world's data is saved (%s). Nothing in it was changed.", name(t));
    }

    private static Component unfinished(Throwable t) {
        return text("failed.unfinished",
                "The data Legacy Connector keeps in this world was brought to a newer form, and that was cut short (%s). The world stays closed, because it is changed only in part. Make sure there is space on the disk and open it again: the change then goes on. If it stays closed, use the backup that was made before the change.",
                t instanceof SaveCommit.Unfinished ? t.getMessage() : name(t));
    }

    // ------------------------------------------------------------------ writing

    /**
     * The game writes a world's file: the running one's, a new one's, or one nobody opened. {@code anew}: made from what the game knows of the world;
     * otherwise what was read, with another name for the world. Called when every other part of the layer has added its own.
     */
    public static void onLevelWrite(CompoundTag root, Path world, boolean anew) {
        var server = ServerLifecycleHooks.getCurrentServer();
        onLevelWrite(root, world, server == null ? null : server.getWorldPath(LevelResource.ROOT), anew);
    }

    /** {@code running}: the world of the running server, or null. */
    static synchronized void onLevelWrite(CompoundTag root, Path folder, Path running, boolean anew) {
        if (!root.contains("Data")) return;
        Path world = normal(folder);
        if (!anew) {
            CompoundTag before = file(world);
            if (before != null) keepParts(root, before, false);
            return;
        }
        boolean runs = running != null && world.equals(normal(running)), there = Files.exists(world.resolve("level.dat")) || Files.exists(world.resolve("level.dat_old"));
        Open now = open;
        if (now != null && (!now.world.equals(world) || now.kind != Kind.NEW && !runs && !there)) now = null; // deleted since: a new one of the same name
        if (now != null && (now.agreed || !now.kind.asks && now.kind != Kind.UNREAD && (runs || now.kind == Kind.NEW))) {
            root.put(SaveMark.KEY, now.next.copy());
            putAlso(root, now);
            return;
        }
        if (now != null && runs && !now.told) {
            now.told = true;
            LOG.error("This world was opened without an answer about the form of its saved data; its number stays as it was");
        }
        if (there) {
            CompoundTag before = file(world);
            // read and not started: the first save, just before its server starts. It is not the number's turn yet
            boolean read = now != null && !now.kind.asks && now.kind != Kind.UNREAD;
            if (before == null) root.put(SaveMark.KEY, SaveMark.unknown()); // none at all would say that the world is from before the numbers
            else if (runs || read) {
                for (String key : before.getAllKeys()) if (key.startsWith(SaveMark.KEY)) root.put(key, before.get(key));
            } else keepParts(root, before, true); // what this build has made is not about this world, and can be of an older form than the number says
            if (now != null && (runs || read)) putAlso(root, now);
            SaveMark mark = SaveMark.read(root);
            // the plan of a change that is not finished fits only what is there now
            if (!mark.damaged() && mark.number() > chain.target && !SaveCommit.begun(world)) root.put(SaveMark.KEY, mark.alsoWrittenBy(chain.target));
            return;
        }
        Open made = new Open(world, false);
        made.kind = Kind.NEW;
        // a new level.dat for land that is there already (somebody deleted the old one): its files can be of any age
        made.next = SaveMark.of(holds(world.resolve("region")) || holds(world.resolve("data")) ? 0 : chain.target);
        root.put(SaveMark.KEY, made.next.copy());
        if (running == null || runs) open = made;
    }

    /** What is written with the mark, beside what the other parts have written. */
    private static void putAlso(CompoundTag root, Open now) {
        for (String key : now.also.getAllKeys()) if (!root.contains(key)) root.put(key, now.also.get(key));
    }

    /** All that the layer has in {@code root} becomes what the world's file has: also what only a newer build knows. */
    private static void keepParts(CompoundTag root, CompoundTag before, boolean anew) {
        Tag original = anew ? root.get(ORIGINAL) : null; // made from this file by its part, and without it nobody could read the world's blocks any more
        for (String key : List.copyOf(root.getAllKeys())) if (key.startsWith(SaveDraft.OWN)) root.remove(key);
        if (original != null) root.put(ORIGINAL, original);
        for (String key : before.getAllKeys()) if (key.startsWith(SaveDraft.OWN)) root.put(key, before.get(key));
    }

    /** The world's file as it is on the disk, as the game the older one when the newer cannot be read; or null. */
    private static CompoundTag file(Path world) {
        for (String name : new String[] {"level.dat", "level.dat_old"}) {
            Path file = world.resolve(name);
            if (!Files.isRegularFile(file)) continue;
            try {
                return NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap());
            } catch (IOException | RuntimeException e) {
                LOG.error("The save number of a world that is written without being opened cannot be read from its {} ({})", name, name(e));
            }
        }
        return null;
    }

    private static boolean holds(Path folder) {
        if (!Files.isDirectory(folder)) return false;
        try (var list = Files.list(folder)) {
            return list.findAny().isPresent();
        } catch (IOException e) {
            return true;
        }
    }

    /** The world is left, or stays closed. */
    public static synchronized void closed() {
        open = null;
    }

    // ------------------------------------------------------------------ telling

    /** For {@code logs/legacyconnector-report.txt}: what was said in this session. */
    public static List<String> reportLines() {
        synchronized (REPORT) {
            return List.copyOf(REPORT);
        }
    }

    private static void say(String line) {
        LOG.info(line);
        report(line);
    }

    private static void warn(String line) {
        LOG.warn(line);
        report("! " + line);
    }

    /** {@code line} has a place for the kind of failure. The message of an exception can name folders, so it stays out. */
    private static void failed(Open now, Throwable t, String line, Component why) {
        String told = line.replace("{}", t instanceof SaveCommit.Unfinished ? t.getMessage() : name(t));
        if (Flags.SAVE_VERBOSE.on()) LOG.error(told, t);
        else LOG.error("{}. -D{}=true logs more", told, Flags.SAVE_VERBOSE.property());
        report("! " + told);
        now.fail(why);
    }

    private static void report(String line) {
        synchronized (REPORT) {
            if (REPORT.size() >= REPORTED) REPORT.remove(0);
            REPORT.add(line);
        }
    }

    private static String name(Throwable t) {
        return t.getClass().getSimpleName();
    }

    private static long ms(long since) {
        return (System.nanoTime() - since) / 1_000_000;
    }

    private static Component text(String key, String english, Object... args) {
        return Component.translatableWithFallback("legacyconnector.save." + key, english, args);
    }

    private static Path normal(Path world) {
        return world.toAbsolutePath().normalize();
    }

    /** For tests. */
    static synchronized void resetForTest() {
        open = null;
        chain = new SaveChain(CURRENT, STEPS);
        SaveCommit.disk = new SaveCommit.Disk();
        synchronized (REPORT) {
            REPORT.clear();
        }
    }
}
