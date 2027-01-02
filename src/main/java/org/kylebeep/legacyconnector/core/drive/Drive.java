package org.kylebeep.legacyconnector.core.drive;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.degraded.GapEvents;
import org.kylebeep.legacyconnector.core.degraded.Gaps;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The automatic driver of a test run ({@code -Dlegacyconnector.drive=true}, never set in a game): uses everything the hosted mods register the way a
 * player does, through the game's own paths, so that the gameplay gap recorder ({@link Gaps}) has something to compare. It writes what threw and
 * what ran to {@code logs/legacyconnector-drive.txt} and the log (docs/wiki/Diagnostics.md, "The driver").
 */
public final class Drive {
    static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Drive");
    public static final String FILE = "legacyconnector-drive.txt";
    private static final int PLACES = DriveStage.SIDE * DriveStage.SIDE;
    private static final int QUIET_TICKS = 40;
    private static final int GIVE_UP_TICKS = 12_000;
    private static final long CHUNK_MILLIS = 120_000;
    private static final long MILLIS_PER_BUDGET_TICK = 60;
    private static final int LEAST_TICKS = 6000, TICKS_PER_SUBJECT = 40;
    private static final long MOST_MILLIS = 600_000;

    private static boolean wanted;
    private static boolean over;
    private static int quiet;
    private static int waited;
    /** Set by the test client's command: the mod, the budget, and that a player (the test client's) is there. */
    private static String only;
    private static int budgetAsked;
    private static boolean listening;
    private static long asked;
    private static long deadline;
    private static DriveStage stage;
    private static DriveEngine engine;
    private static DrivePlan plan;
    private static DriveReport report;
    private static Gaps.Result before;

    private Drive() {}

    public static void register(IEventBus game) {
        if (!Flags.DRIVE.on()) return;
        wanted = true;
        quietRepeats();
        listen(game);
    }

    private static LogOnce repeats;

    private static void quietRepeats() {
        if (repeats != null) return;
        try {
            repeats = LogOnce.install();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("DRIVE: repeated exceptions stay in the log: {}", e.toString());
        }
    }

    private static void listen(IEventBus game) {
        if (listening) return;
        listening = true;
        // before the mods' listeners: one of theirs that throws keeps the bus from the ones after it
        game.addListener(EventPriority.HIGHEST, (ServerTickEvent.Post e) -> {
            if (wanted) tick(e.getServer());
        });
    }

    /** The server part for one mod, asked by the test client's {@code drive} command; on the server's thread. */
    static void command(MinecraftServer server, String mod, int budget) {
        only = mod;
        budgetAsked = budget;
        wanted = true;
        over = false;
        quiet = 0;
        waited = 0;
        report = null;
        quietRepeats();
        listen(net.neoforged.neoforge.common.NeoForge.EVENT_BUS);
    }

    /** Whether the server part has yet to end. */
    static boolean running() {
        return wanted && !over;
    }

    /**
     * True from the start of a run that asked for the driver until the drive ended: what throws in a tick is then reported and the server goes on
     * (the {@code Drive*GuardMixin}s). Before the drive too: the other self tests place and remove the mods' blocks, and their delayed code runs.
     */
    public static boolean guards() {
        return wanted && !over;
    }

    /** Something of a tick threw while a drive ran. */
    public static void crashed(String mod, String object, String step, Throwable t) {
        if (t instanceof OutOfMemoryError e) throw e;
        String line = report().ticked(mod, object, step, t);
        if (line != null) LOG.warn(line, t);
    }

    private static DriveReport report() {
        if (report == null) report = new DriveReport();
        return report;
    }

    /** True while a test run that asked for the driver has not seen it end: the automatic stop of the test server waits. */
    public static boolean holdsStop() {
        return wanted && !over;
    }

    private static void tick(MinecraftServer server) {
        if (over) return;
        try {
            if (engine == null) start(server);
            else run(server);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("DRIVE FAILED: the driver itself, after {} ticks", engine == null ? 0 : engine.ticks(), e);
            end(server);
        }
    }

    private static void start(MinecraftServer server) {
        if (stage == null) {
            if (++waited > GIVE_UP_TICKS) { // a self test that never unfreezes the world must not keep the server for ever
                LOG.error("DRIVE FAILED: the driver could not start, the world stayed frozen for {} ticks", waited);
                over = true;
                return;
            }
            // the other self tests first: they freeze the world and step it
            quiet = server.getTickCount() < 100 || server.tickRateManager().isFrozen() ? 0 : quiet + 1;
            if (quiet < QUIET_TICKS) return;
            if (only == null && !server.getPlayerList().getPlayers().isEmpty()) {
                LOG.warn("DRIVE refused: somebody is playing on this server");
                over = true;
                return;
            }
            stage = new DriveStage(server, PLACES);
            asked = System.currentTimeMillis();
            stage.load();
            return;
        }
        if (!stage.loaded()) {
            if (System.currentTimeMillis() - asked > CHUNK_MILLIS) {
                LOG.error("DRIVE FAILED: the chunks of the driver's area did not load in {} s: {}", CHUNK_MILLIS / 1000, stage.missing());
                end(server);
            }
            return;
        }
        report(); // it may hold what threw before the drive
        before = GapEvents.result();
        Set<String> mods = mods();
        stage.open(report);
        List<DrivePlan.Subject> subjects = new DriveScripts(stage, mods).subjects(before);
        plan = new DrivePlan(subjects);
        DriveScripts scripts = stage.scripts;
        int given = only != null ? budgetAsked : Flags.DRIVE_TICKS.getInt(0);
        // by what there is: far more ticks than it takes, and an end by the clock for a server that is slow
        int budget = given > 0 ? given : Math.max(LEAST_TICKS, subjects.size() * TICKS_PER_SUBJECT);
        deadline = System.currentTimeMillis() + (given > 0 ? budget * MILLIS_PER_BUDGET_TICK : MOST_MILLIS);
        engine = new DriveEngine(PLACES, budget, place -> {
            if (System.currentTimeMillis() > deadline) return null;
            DrivePlan.Subject s = plan.next();
            if (s == null) return null;
            LOG.info("DRIVE {} {} ({} left)", s.kind().name().toLowerCase(java.util.Locale.ROOT), s.id(), plan.left());
            return scripts.script(s, place, !plan.firstOfItsClass(s));
        }, (script, step, t) -> stage.failed(script.subject.mod(), script.subject.id(), step, t));
        LOG.info("DRIVE START: {} subjects of {} mods ({}), {} ticks", subjects.size(), mods.size(), String.join(", ", mods), budget);
    }

    private static void run(MinecraftServer server) {
        // a server that sprints does not wait between ticks
        if (Flags.AUTOSTOP_TICKS.getInt(0) > 0 && !server.tickRateManager().isFrozen() && !server.tickRateManager().isSprinting()) {
            server.tickRateManager().requestGameToSprint(2000);
        }
        if (server.tickRateManager().isFrozen()) return;
        stage.tickPlayer();
        boolean more = engine.tick();
        if (engine.ticks() % 100 == 0) GapEvents.look(server);
        if (engine.ticks() % 200 == 0) stage.sweep();
        if (!more) end(server);
    }

    /** The mods to drive: the hosted ones and those whose jars are marked, or the one of {@code legacyconnector.driveMod}. */
    private static Set<String> mods() {
        Set<String> mods = new LinkedHashSet<>();
        for (LegacyModRecord m : LegacyMods.all()) mods.add(m.modernId);
        mods.addAll(org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.contentModIds());
        mods.addAll(Gaps.markedPerMod().keySet());
        // a hosted mod may register under another name than its id: whatever the layer's own classes host is a hosted mod's
        BuiltInRegistries.BLOCK.forEach(b -> hosted(mods, b, BuiltInRegistries.BLOCK.getKey(b)));
        BuiltInRegistries.ITEM.forEach(i -> hosted(mods, i, BuiltInRegistries.ITEM.getKey(i)));
        mods.removeAll(List.of("minecraft", "neoforge", "legacyconnector"));
        String asked = only != null ? only : Flags.DRIVE_MOD.get("");
        if (!asked.isEmpty() && !asked.equals("unset")) mods.retainAll(Set.of(asked.split(",")));
        return new java.util.TreeSet<>(mods);
    }

    private static void hosted(Set<String> mods, Object content, ResourceLocation id) {
        String type = content.getClass().getName();
        if (type.startsWith("org.kylebeep.legacyconnector.") || type.startsWith("legacyconnector.")) mods.add(id.getNamespace());
    }

    private static void end(MinecraftServer server) {
        over = true;
        try {
            if (engine != null) write(server);
        } catch (RuntimeException | LinkageError e) {
            LOG.error("DRIVE: the report failed", e);
        }
        try {
            if (stage != null) stage.close();
        } catch (RuntimeException | LinkageError e) {
            LOG.error("DRIVE: the tidying up failed", e);
        }
        if (repeats != null) {
            String left = repeats.summary();
            if (left != null) LOG.info("{}", left);
            repeats.remove();
            repeats = null;
        }
        if (server.tickRateManager().isSprinting()) server.tickRateManager().stopSprinting();
        stage = null;
        engine = null;
        plan = null;
    }

    private static void write(MinecraftServer server) {
        GapEvents.look(server);
        Gaps.Result after = GapEvents.result();
        List<String> out = new ArrayList<>();
        out.add("DRIVE DONE: " + engine.started() + " subjects driven, " + plan.left() + " not reached, " + engine.abandoned() + " cut off, "
                + report.failureCount() + " different failures, " + engine.ticks() + " ticks");
        out.addAll(report.failureLines());
        out.addAll(report.setAsideLines());
        if (report.setAside() > 0) {
            out.add("DRIVE set aside: " + report.setAside() + " exceptions that say they are meant, or that a stack without data causes in the original too");
        }
        out.addAll(report.noEffectLines());
        out.addAll(plan.notReached());
        Map<String, Integer> marked = new HashMap<>(Gaps.markedPerMod());
        out.addAll(DriveReport.tried(new java.util.TreeMap<>(marked), before, after));
        List<String> gaps = Gaps.report(after, null);
        try {
            Path file = FMLPaths.GAMEDIR.get().resolve("logs").resolve(FILE);
            Files.createDirectories(file.getParent());
            List<String> all = new ArrayList<>(out);
            all.add("");
            all.addAll(gaps);
            Files.write(file, all, StandardCharsets.UTF_8);
        } catch (java.io.IOException e) {
            LOG.warn("could not write {}: {}", FILE, e.toString());
        }
        out.forEach(l -> LOG.info("{}", l));
        gaps.stream().filter(l -> !l.isEmpty()).limit(200).forEach(l -> LOG.info("DRIVE GAPS {}", l));
    }
}
