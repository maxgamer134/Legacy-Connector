package org.kylebeep.legacyconnector.core;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.storage.LevelStorageSource;
import org.kylebeep.legacyconnector.core.save.SaveVersion;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * FML's question about a world whose blocks, items or other entries no mod has any more ({@code StartupQuery}, asked by 1.7.10 to 1.15.2 before the
 * world opened): go on without them, after a backup, or leave the world closed. When a mod refused the world ({@code Action.FAIL}) or the backup
 * failed there was no choice: the world stayed closed. Registries no mod makes any more were asked about first, on their own. Forge 1.16.5 and later only logged both, and so are their mods' names here.
 *
 * <p>{@link MissingContent} and {@code MissingMappings1201} fill it while {@code level.dat} is read, which writes nothing. The client asks on a screen; a
 * dedicated server waits for {@code /fml confirm} or {@code /fml cancel}. {@code -Dfml.queryResult=confirm} (or {@code cancel}) answers beforehand and
 * {@code -Dfml.doNotBackup=true} goes on without a backup, as they did.</p>
 *
 * <p>What {@link SaveVersion} has to ask about the form of the layer's own data comes first.</p>
 */
public final class WorldQuestion {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/MissingMappings");
    private static final int SHOWN = 40;

    /** {@code kind}: that of the entry ({@code block}), or the name of its registry ({@code minecraft:biomes}). */
    private record Gone(String kind, String name) {}

    /** Why nothing has the names of a mod any more, in the order they are told. */
    private enum Why {
        FAILED("failed", "Mods that are there but did not load (do not continue if you want to keep their content):"),
        PARTLY("partly", "Mods that did not load completely (do not continue if you want to keep their content):"),
        REMOVED("removed", "Mods that are not installed:"),
        DROPPED("dropped", "No longer in the installed version of their mod:");

        final String key, text;

        Why(String key, String text) {
            this.key = key;
            this.text = text;
        }
    }

    public enum Answer { CONFIRM, CANCEL }

    private static WorldQuestion pending = new WorldQuestion();
    /** What the layer saved in {@code level.dat} was read for the world being opened. */
    private static boolean read;

    private final Set<Gone> gone = new LinkedHashSet<>(), refused = new LinkedHashSet<>(), registries = new LinkedHashSet<>();
    /** Namespaces of installed mods of this world's question that did not load, where the mod lists cannot tell ({@code MissingMappings1201}). */
    private final Set<String> didNotLoad = new java.util.HashSet<>();
    /** The Minecraft version of a modded world from before 1.20.5 that is about to be upgraded, or null. */
    private String older;
    /** Set for a world the original game wrote: mod id to the number of its blocks and items ({@link OriginalWorld}). */
    private Map<String, Integer> original;
    /** Of that world, what a conversion does not bring over. */
    private List<OriginalWorld.Loss> lost = List.of();
    /** That world's chunks are in a format that cannot be read. */
    private boolean unreadable;
    /** What is asked after a yes to this one, or null. */
    private WorldQuestion next;
    /** Set for the question about the form of the layer's own data; nothing else is in it then. */
    private SaveVersion.Ask save;
    /** The answer to it lets the layer's data be rewritten: there is no going on without a backup. */
    private boolean always;

    private WorldQuestion() {}

    /** A world is about to be read. */
    public static synchronized void begin() {
        pending = new WorldQuestion();
        read = true;
    }

    /** The client starts to open a world. */
    public static synchronized void opening() {
        read = false;
    }

    /** Whether nobody has read the layer's part of {@code level.dat} for the world being opened; answers so once. */
    public static synchronized boolean unread() {
        boolean unread = !read;
        read = true;
        return unread;
    }

    /** Nobody makes this registry any more. */
    public static synchronized void registry(String name) {
        pending.registries.add(new Gone("registry", name));
    }

    static synchronized void gone(String kind, String name) {
        pending.gone.add(new Gone(kind, name));
    }

    static synchronized void refused(String kind, String name) {
        pending.refused.add(new Gone(kind, name));
    }

    /** The namespace's mod is installed and did not load: its names are told under that heading. */
    public static synchronized void didNotLoad(String namespace) {
        pending.didNotLoad.add(namespace);
    }

    /** The world was written by the original game, whose mod content cannot be carried over. */
    static synchronized void original(Map<String, Integer> mods, List<OriginalWorld.Loss> lost, boolean unreadable) {
        pending.original = mods;
        pending.lost = lost;
        pending.unreadable = unreadable;
    }

    /** The world was written with mods by a Minecraft whose worlds today's game upgrades without asking. */
    static synchronized void older(String version) {
        pending.older = version;
    }

    /** For the in-place versions, whose registries are named. */
    public static void add(String kind, String name) {
        gone(kind, name);
    }

    /** What is to be asked about the world just read, or null; asked once. */
    public static synchronized WorldQuestion take() {
        SaveVersion.Ask ask = SaveVersion.takeAsk();
        WorldQuestion content = content();
        if (ask == null || !ask.refusal() && content != null && content.isRefusal()) return content;
        WorldQuestion first = new WorldQuestion();
        first.save = ask;
        first.always = true;
        if (!ask.refusal()) first.next = content;
        for (WorldQuestion q = first.next; q != null; q = q.next) q.always = true;
        return first;
    }

    /** The question about a world that is written without being opened, or null when there is none. */
    public static WorldQuestion unopened(SaveVersion.Ask ask) {
        if (ask == null) return null;
        WorldQuestion q = new WorldQuestion();
        q.save = ask;
        q.always = true;
        return q;
    }

    private static WorldQuestion content() {
        WorldQuestion q = pending;
        pending = new WorldQuestion();
        if (q.original != null) return q; // nothing else read from such a world means anything
        if (q.older != null) {
            WorldQuestion upgrade = new WorldQuestion();
            upgrade.older = q.older;
            q.older = null;
            pending = q;
            upgrade.next = content(); // what else there is to ask about it follows
            return upgrade;
        }
        boolean entries = !q.gone.isEmpty() || !q.refused.isEmpty();
        if (q.registries.isEmpty() || q.isRefusal()) return entries ? q : null; // a refused world stays closed whatever the answer to another question
        WorldQuestion first = new WorldQuestion();
        first.registries.addAll(q.registries);
        first.didNotLoad.addAll(q.didNotLoad);
        q.registries.clear();
        first.next = entries ? q : null;
        return first;
    }

    /** The question that follows a yes, or null: then the backup is made and the world opens. */
    public WorldQuestion next() {
        return next;
    }

    /** The world stays closed: what was read from it must not reach the next one. */
    public static void closed() {
        SaveVersion.closed();
        backedUp = null; // a backup of that world is none of the next one's
        org.kylebeep.legacyconnector.core.original.OriginalIds.forget();
        MissingContent.onServerStopped();
        org.kylebeep.legacyconnector.core.numbers.SavedNumbers.onServerStopped();
    }

    /** A mod refused the world, or it cannot be read: nothing to choose. */
    public boolean isRefusal() {
        return !refused.isEmpty() || unreadable || save != null && save.refusal();
    }

    // ------------------------------------------------------------------ text

    private static Component text(String key, String english, Object... args) {
        return Component.translatableWithFallback("legacyconnector.missing." + key, english, args);
    }

    public Component title() {
        if (save != null) return save.title();
        if (unreadable) return text("refused.title", "This world cannot be opened");
        if (original != null) return text("original.title", "World from the original game");
        if (older != null) return text("older.title", "World from an older Minecraft");
        return isRefusal() ? text("refused.title", "This world cannot be opened") : text("title", "Missing content");
    }

    public Component message(boolean backup) {
        var out = Component.empty();
        if (save != null) {
            out.append(save.message());
            if (backup && next == null && !isRefusal()) out.append("\n").append(text("backup", "A backup of the world is made first."));
            return out;
        }
        if (original != null) return original(out, backup);
        if (older != null) {
            out.append(text("older", "This world was saved by Minecraft %s with mods. Opened here, it is upgraded to Minecraft 1.21.1 as it loads, and the older game cannot open it again. Not everything that mods saved comes over.", older));
            if (backup) out.append("\n").append(text("backup", "A backup of the world is made first."));
            return out;
        }
        if (isRefusal()) {
            out.append(text("refused", "%s of this world's blocks, items and other entries are gone, and their mods refuse to open it without them. You will not be able to open it until they are present again.",
                    refused.size()));
            return list(out.append("\n"), refused);
        }
        if (!registries.isEmpty()) out.append(text("registries", "This world was saved with %s registries that no installed mod makes any more. Each holds a whole kind of content of a mod.", registries.size()));
        else out.append(text("gone", "This world was saved with %s blocks, items and other entries that no installed mod has any more.", gone.size()));
        out.append("\n").append(text("consequence", "If you continue, they are removed from the world."));
        if (backup && next == null) out.append("\n").append(text("backup", "A backup of the world is made first."));
        return list(out.append("\n"), registries.isEmpty() ? gone : registries);
    }

    private Component original(net.minecraft.network.chat.MutableComponent out, boolean backup) {
        if (unreadable) return out.append(text("original.unreadable", "This world stores its blocks in a way that cannot be read, as some mods that extend the block numbers do: converted, its land would be empty. It cannot be opened. Nothing in it was changed."));
        boolean converts = converts();
        if (converts) out.append(text("original.converts", "This world was saved by the original Minecraft (1.12.2 or older) with Forge. Legacy Connector converts it: the blocks, block entities (chests, machines), creatures and other entities and items of the mods installed here come over, also the items players carry. Land nobody has visited yet is made by today's game, so it need not fit the old land at its edges."));
        else out.append(text("original.lost", "This world was saved by the original Minecraft with Forge, 1.6.4 or older. It does not say which number meant which block, so the content of its mods cannot be carried over: their blocks and items are lost from it."));
        if (converts && !lost.isEmpty()) {
            out.append("\n").append(text("original.not", "Not converted, so it will be missing in the game:"));
            lost.forEach(l -> out.append("\n- ").append(text("original.not." + l.kind().key, l.kind().text, l.detail())));
        }
        if (backup) {
            out.append("\n").append(converts ? text("original.backup", "A backup is made first, the whole world as a zip file beside it, which needs about as much free space as the world takes. Then the world itself is converted, piece by piece as it is loaded.")
                    : text("backup", "A backup of the world is made first."));
        }
        // with a conversion the others come over, so only what is not here is named
        List<String> mods = original.keySet().stream().filter(mod -> !converts || why(mod) == Why.REMOVED || why(mod) == Why.FAILED).toList();
        if (!mods.isEmpty()) {
            out.append("\n").append(converts ? text("original.missing", "Mods of this world that are not installed. Their blocks and entities are set aside and their items stay as placeholders until the mods are installed:")
                    : text("original.mods", "Mods with content in this world:"));
            mods.forEach(mod -> out.append("\n- " + mod));
        }
        return out;
    }

    /** Whether this is a world of the original game whose content is converted. */
    private boolean converts() {
        return original != null && org.kylebeep.legacyconnector.core.original.OriginalIds.current() != null;
    }

    private Component list(net.minecraft.network.chat.MutableComponent out, Set<Gone> names) {
        Map<Why, Map<String, List<String>>> groups = new java.util.EnumMap<>(Why.class);
        for (Gone g : names) {
            String mod = g.name.substring(0, Math.max(0, g.name.indexOf(':')));
            String line = g.kind.indexOf(':') < 0 ? mod : mod + " (" + (g.kind.startsWith("minecraft:") ? g.kind.substring("minecraft:".length()) : g.kind) + ")";
            groups.computeIfAbsent(didNotLoad.contains(mod) ? Why.FAILED : why(mod), k -> new LinkedHashMap<>()).computeIfAbsent(line, k -> new ArrayList<>()).add(g.name.substring(g.name.indexOf(':') + 1));
        }
        groups.forEach((why, mods) -> {
            out.append("\n").append(text(why.key, why.text));
            mods.forEach((mod, all) -> {
                List<String> distinct = all.stream().distinct().toList(); // a block and its item have one name
                out.append("\n- " + mod + ": " + String.join(", ", distinct.subList(0, Math.min(SHOWN, distinct.size()))));
                if (distinct.size() > SHOWN) out.append(" ").append(text("more", "and %s more", distinct.size() - SHOWN));
            });
        });
        return out;
    }

    /** Whether a mod is there and may lack names because it did not load, or not all of it. */
    static boolean failed(String mod) {
        Why why = why(mod);
        return why == Why.FAILED || why == Why.PARTLY;
    }

    private static Why why(String mod) {
        for (LegacyModRecord m : LegacyLifecycle.failures().keySet()) if (is(m, mod) && !LegacyLifecycle.isPartlyLoaded(m)) return Why.FAILED;
        if (!mod.isEmpty()) for (LegacyPlatform p : LegacyMods.platforms()) if (LegacyMods.byLegacyId(mod, p.version()) == null && LegacyMods.presentOnDisk(mod, p.version())) return Why.FAILED;
        for (LegacyModRecord m : LegacyLifecycle.failures().keySet()) if (is(m, mod)) return Why.PARTLY;
        for (LegacyModRecord m : LegacyMods.all()) if (is(m, mod) && LegacyLifecycle.isIncomplete(m)) return Why.PARTLY;
        for (LegacyModRecord m : LegacyMods.ordered()) if (is(m, mod)) return Why.DROPPED;
        var list = net.neoforged.fml.ModList.get();
        return list != null && list.isLoaded(mod.toLowerCase(Locale.ROOT)) ? Why.DROPPED : Why.REMOVED;
    }

    private static boolean is(LegacyModRecord m, String mod) {
        return mod.equalsIgnoreCase(m.legacyId) || mod.equalsIgnoreCase(m.modernId);
    }

    // ------------------------------------------------------------------ the answer

    /** The answer given on the command line, or null. */
    public Answer preset() {
        if (save != null) return save.preset();
        String value = System.getProperty("fml.queryResult");
        if (value == null || isRefusal()) return null;
        LOG.info("Using fml.queryResult {} to answer the following query:\n{}", value, message(backs()).getString());
        for (Answer a : Answer.values()) if (a.name().equalsIgnoreCase(value.trim())) return a;
        LOG.warn("Invalid value for fml.queryResult: {}, expected confirm or cancel", value);
        return null;
    }

    /** Whether a backup is made before the world opens: always before a conversion, which rewrites the world. */
    public boolean backs() {
        return always || converts() || !"true".equals(System.getProperty("fml.doNotBackup"));
    }

    /** Whether a dedicated server may open the world it has read. Waits for the console, as long as it takes. */
    public static boolean askServer(LevelStorageSource.LevelStorageAccess world) {
        WorldQuestion q = take();
        if (q != null && !q.askServer(System.in, () -> zip(world.getLevelDirectory().path(), world.parent().getBaseDir()))) return false;
        Component closed = SaveVersion.agreed();
        if (closed != null) LOG.error("{}", closed.getString());
        return closed == null;
    }

    interface Backup {
        Path make() throws IOException;
    }

    boolean askServer(InputStream console, Backup backup) {
        if (isRefusal()) {
            LOG.error("{}", message(false).getString());
            return false;
        }
        Answer answer = preset();
        if (answer == null && save != null) answer = save.server(); // that one never waits
        if (answer == null) {
            LOG.warn("{}\n\nRun the command /fml confirm or /fml cancel to proceed.\nAlternatively start the server with -Dfml.queryResult=confirm or "
                    + "-Dfml.queryResult=cancel to preselect the answer.", message(backs()).getString());
            answer = await(console);
        }
        if (answer == Answer.CANCEL) return false;
        if (next != null) return next.askServer(console, backup);
        if (!backs()) {
            LOG.error("Opening the world without a backup (fml.doNotBackup)");
            return true;
        }
        try {
            LOG.info("World backup created at {}", backup.make());
            return true;
        } catch (IOException | RuntimeException e) {
            LOG.error("The world backup couldn't be created, the world stays closed", e);
            return false;
        }
    }

    private static Answer await(InputStream console) {
        try {
            for (String line; (line = line(console)) != null; ) {
                String command = line.trim().toLowerCase(Locale.ROOT);
                if (command.startsWith("/")) command = command.substring(1);
                switch (command) {
                    case "fml confirm" -> {
                        LOG.info("confirmed");
                        return Answer.CONFIRM;
                    }
                    case "fml cancel", "stop" -> {
                        LOG.info("cancelled");
                        return Answer.CANCEL;
                    }
                    case "" -> {}
                    default -> LOG.warn("The world is not open yet: /fml confirm or /fml cancel");
                }
            }
            LOG.warn("There is no console to answer on: stop the server and start it with -Dfml.queryResult=confirm or -Dfml.queryResult=cancel");
            while (true) Thread.sleep(60_000L);
        } catch (InterruptedException | IOException e) {
            LOG.warn("query interrupted", e);
            return Answer.CANCEL;
        }
    }

    /** Byte by byte: what follows the answer is the running server's to read. */
    private static String line(InputStream in) throws IOException {
        var out = new java.io.ByteArrayOutputStream();
        int c;
        while ((c = in.read()) >= 0 && c != '\n') out.write(c);
        return c < 0 && out.size() == 0 ? null : out.toString(java.nio.charset.StandardCharsets.UTF_8);
    }

    private static volatile Path backedUp;

    /** The backup made since this was last asked, or null. */
    public static Path takeBackup() {
        Path made = backedUp;
        backedUp = null;
        return made;
    }

    /** {@code <world>-yyyyMMdd-HHmmss.zip} beside the world, as FML's {@code ZipperUtil.backupWorld} made it. */
    static Path zip(Path world, Path into) throws IOException {
        String folder = world.toAbsolutePath().normalize().getFileName().toString();
        Path file = into.resolve(folder + "-" + DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now()) + ".zip");
        try (var out = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(file, java.nio.file.StandardOpenOption.CREATE_NEW)))) {
            Files.walkFileTree(world, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult visitFile(Path f, BasicFileAttributes attributes) throws IOException {
                    if (f.endsWith("session.lock")) return FileVisitResult.CONTINUE; // held by this process
                    out.putNextEntry(new ZipEntry(folder + "/" + world.relativize(f).toString().replace('\\', '/')));
                    Files.copy(f, out);
                    out.closeEntry();
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException | RuntimeException e) {
            Files.deleteIfExists(file); // half a backup is none
            throw e;
        }
        return backedUp = file.toAbsolutePath().normalize();
    }

    /** For tests: the names by their mods' answer. */
    synchronized void each(Consumer<String> left, Consumer<String> refusing) {
        registries.forEach(g -> left.accept(g.kind + " " + g.name));
        gone.forEach(g -> left.accept(g.kind + " " + g.name));
        refused.forEach(g -> refusing.accept(g.kind + " " + g.name));
    }
}
