package org.kylebeep.legacyconnector.client.gl;

import com.mojang.blaze3d.platform.GlDebug;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.core.LegacyConfig;
import org.lwjgl.opengl.GL;
import org.lwjgl.opengl.GL11C;
import org.lwjgl.opengl.GL43C;
import org.lwjgl.opengl.GLCapabilities;
import org.lwjgl.opengl.GLDebugMessageCallback;
import org.lwjgl.opengl.KHRDebug;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The graphics driver's own messages in {@code logs/legacyconnector-opengl.txt}, for players whose card draws something wrong: errors, undefined
 * and outdated use, with the mod and the Java calls that led to each. Card, driver and limits are written at every start. The messages are off
 * unless {@code log.opengl} is set or {@code /legacyconnector opengl on} was typed: hearing them in the order of the calls costs frames. The log
 * only listens. It sets no drawing state, and an error it has to read early is handed to whoever asks next.
 */
public final class GlLog {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/OpenGL");
    public static final String FILE = "legacyconnector-opengl.txt", CRASH_FILE = "legacyconnector-opengl-crash.txt";
    private static final String TRAIL = "legacyconnector-opengl.trail";
    /** The order of {@link GlDebug}'s levels, which the game's option glDebugVerbosity counts. */
    private static final int[] GAME_LEVELS = {GL43C.GL_DEBUG_SEVERITY_HIGH, GL43C.GL_DEBUG_SEVERITY_MEDIUM, GL43C.GL_DEBUG_SEVERITY_LOW, GL43C.GL_DEBUG_SEVERITY_NOTIFICATION};
    private static final long WRITE_EVERY_MS = 5000;

    private static List<String> card = List.of();
    private static volatile GlMessages messages = new GlMessages();
    private static volatile boolean on;
    private static volatile GlTrail trail;
    private static GlTable table;
    private static long until, started, lastWrite;
    private static int written = -1, gameVerbosity;
    private static boolean failed, wasDebug, wasSynchronous;
    private static volatile GLDebugMessageCallback ours, games;
    private static long gamesUser;

    private GlLog() {}

    /** {@code log.opengl}: on for the whole start, with a debug context when the game makes the window itself. */
    public static boolean wanted() {
        return LegacyConfig.glLog();
    }

    public static boolean isOn() {
        return on;
    }

    /** Once, when the renderer is ready (render thread, context current). No error of the log stops the game's start. */
    public static void ready(int verbosity) {
        gameVerbosity = verbosity;
        try {
            card = GlCard.read(GL.getCapabilities());
            LOG.info(card.get(0));
            LOG.info(card.get(1));
            try {
                reportLastCrash();
            } catch (IOException e) {
                LOG.warn("What the last start left could not be read", e);
            }
            NeoForge.EVENT_BUS.addListener((RenderFrameEvent.Post e) -> frame());
            Runtime.getRuntime().addShutdownHook(new Thread(GlLog::ending, "LegacyConnector OpenGL log"));
            if (wanted()) start(0);
            else write();
        } catch (RuntimeException | LinkageError e) {
            LOG.warn("The OpenGL log could not start", e);
        }
    }

    private static Path logs() {
        return FMLPaths.GAMEDIR.get().resolve("logs");
    }

    /** What the last start left: the driver's file name and the Java calls Java wrote down, and the last OpenGL calls when the log was on. */
    private static void reportLastCrash() throws IOException {
        Path last = logs().resolve(FILE);
        if (!Files.isRegularFile(last)) return; // the first start with this log
        GlTrail.Left left = GlTrail.read(logs().resolve(TRAIL));
        GlCrash.Found crash = GlCrash.newest(FMLPaths.GAMEDIR.get(), Files.getLastModifiedTime(last).toMillis());
        List<String> lastCard;
        try (var lines = Files.lines(last, StandardCharsets.UTF_8)) {
            lastCard = lines.filter(l -> l.startsWith(GlCard.CARD) || l.startsWith(GlCard.DRIVER)).limit(2).toList();
        }
        String text = GlCrashText.of(crash, left, lastCard);
        Files.deleteIfExists(logs().resolve(TRAIL)); // told once
        if (text == null) return;
        Files.writeString(logs().resolve(CRASH_FILE), text, StandardCharsets.UTF_8);
        if (crash != null) LOG.warn("The last start ended in the graphics driver ({}{}): logs/{}", crash.library(), crash.offset(), CRASH_FILE);
    }

    /** Render thread. {@code seconds} 0: until it is switched off. */
    public static void start(int seconds) {
        until = seconds <= 0 ? 0 : System.currentTimeMillis() + seconds * 1000L;
        if (on) return;
        GLCapabilities caps = GL.getCapabilities();
        messages = new GlMessages();
        started = System.currentTimeMillis();
        failed = false;
        try {
            trail = GlTrail.open(logs().resolve(TRAIL), started);
        } catch (IOException e) {
            LOG.warn("The last OpenGL calls are not kept: {}", e.toString());
        }
        try {
            if (caps.GL_KHR_debug) listen();
            if (table == null) table = GlTable.install(caps, WATCHER);
            else table.attach();
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            LOG.warn("The OpenGL calls are not watched; what the driver says by itself is still written", e);
        }
        on = true;
        LOG.info("OpenGL messages go to logs/{}", FILE);
        write();
    }

    /** Render thread. */
    public static void stop() {
        if (!on) return;
        on = false;
        if (table != null) table.remove();
        if (ours != null) unlisten();
        if (trail != null) trail.close();
        trail = null;
        write();
        LOG.info("OpenGL messages are off; {} kinds are in logs/{}", messages.size(), FILE);
    }

    private static void listen() {
        long before = GL11C.glGetPointer(GL43C.GL_DEBUG_CALLBACK_FUNCTION);
        gamesUser = GL11C.glGetPointer(GL43C.GL_DEBUG_CALLBACK_USER_PARAM);
        games = before == 0 ? null : GLDebugMessageCallback.create(before);
        wasDebug = GL11C.glIsEnabled(GL43C.GL_DEBUG_OUTPUT);
        wasSynchronous = GL11C.glIsEnabled(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS);
        ours = GLDebugMessageCallback.create(GlLog::message);
        GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT);
        GL11C.glEnable(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS); // the message comes inside the call that caused it, so the stack is the caller's
        KHRDebug.glDebugMessageControl(GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, (int[]) null, true);
        KHRDebug.glDebugMessageCallback(ours, 0);
    }

    private static void unlisten() {
        // a mod may have put its own listener there since: that one stays
        if (GL11C.glGetPointer(GL43C.GL_DEBUG_CALLBACK_FUNCTION) == ours.address()) {
            for (int level : GAME_LEVELS) KHRDebug.glDebugMessageControl(GL11C.GL_DONT_CARE, GL11C.GL_DONT_CARE, level, (int[]) null, passes(level));
            KHRDebug.nglDebugMessageCallback(games == null ? 0 : games.address(), gamesUser);
            if (!wasDebug) GL11C.glDisable(GL43C.GL_DEBUG_OUTPUT);
            if (!wasSynchronous) GL11C.glDisable(GL43C.GL_DEBUG_OUTPUT_SYNCHRONOUS);
        }
        // not freed: the driver may still be inside it on a thread of its own
        ours = null;
        games = null;
    }

    /** Whether a level reached the game before: by its option glDebugVerbosity, or by OpenGL's own rule (all but the low ones) when that is 0. */
    private static boolean passes(int severity) {
        if (gameVerbosity <= 0) return severity != GL43C.GL_DEBUG_SEVERITY_LOW;
        for (int i = 0; i < GAME_LEVELS.length; i++) if (GAME_LEVELS[i] == severity) return i < gameVerbosity;
        return true;
    }

    private static void message(int source, int type, int id, int severity, int length, long message, long user) {
        try {
            if (type != GL43C.GL_DEBUG_TYPE_PUSH_GROUP && type != GL43C.GL_DEBUG_TYPE_POP_GROUP && (table == null || !table.busy())) {
                messages.add(GlDebug.severityToString(severity), GlDebug.typeToString(type),
                        GlDebug.sourceToString(source).toLowerCase(Locale.ROOT) + ", id " + id + ": " + GLDebugMessageCallback.getMessage(length, message), GlCaller::now);
            }
            GLDebugMessageCallback g = games;
            if (g != null && passes(severity)) g.invoke(source, type, id, severity, length, message, gamesUser); // the game's log gets what it got before
        } catch (Throwable t) {
            failed(t); // must not go back into the driver
        }
    }

    private static final GlTable.Watcher WATCHER = new GlTable.Watcher() {
        private final long[] numbers = new long[GlTrail.ARGS];

        @Override
        public void before(int call, long args) {
            if (trail == null) return;
            String types = GlTable.types(call);
            int n = Math.min(types.length(), GlTrail.ARGS);
            for (int i = 0; i < n; i++) numbers[i] = GlTable.arg(args, i, types.charAt(i));
            trail.entered(call, numbers, n);
        }

        @Override
        public void after(int call, long args, long answer) {
            if (trail != null) trail.returned();
            if (ours == null && call != GlTable.GET_ERROR) unread("after " + GlTable.name(call) + " (from it or from a call before it)", GlCaller::now);
        }
    };

    /** An error nobody has asked for yet: it is noted and then handed to the next one who asks. Only while the table is busy with the log's own calls. */
    private static void unread(String where, java.util.function.Supplier<GlMessages.Place> caller) {
        if (table.owesError()) return;
        int error = GL11C.glGetError();
        if (error == 0) return;
        table.owedError(error);
        messages.add("HIGH", "ERROR", errorName(error) + " " + where, caller);
    }

    static String errorName(int error) {
        return switch (error) {
            case 0x500 -> "GL_INVALID_ENUM";
            case 0x501 -> "GL_INVALID_VALUE";
            case 0x502 -> "GL_INVALID_OPERATION";
            case 0x503 -> "GL_STACK_OVERFLOW";
            case 0x504 -> "GL_STACK_UNDERFLOW";
            case 0x505 -> "GL_OUT_OF_MEMORY";
            case 0x506 -> "GL_INVALID_FRAMEBUFFER_OPERATION";
            case 0x507 -> "GL_CONTEXT_LOST";
            default -> "error 0x" + Integer.toHexString(error);
        };
    }

    private static void frame() {
        if (!on) return;
        if (table != null) table.quietly(() -> unread("that nobody asked for by the end of the frame", () -> GlCaller.EARLIER));
        long now = System.currentTimeMillis();
        if (until != 0 && now >= until) {
            stop();
            var player = Minecraft.getInstance().player;
            if (player != null) player.sendSystemMessage(GlLogCommand.done(messages.size()));
        } else if (now - lastWrite > WRITE_EVERY_MS && messages.changes() != written) {
            write();
        }
    }

    static int kinds() {
        return messages.size();
    }

    static void failed(Throwable t) {
        if (failed) return;
        failed = true;
        LOG.warn("The OpenGL log failed at a call; the call itself was made", t);
    }

    private static void ending() {
        GlTrail t = trail;
        if (on) write();
        if (t != null) t.close();
    }

    /** For the bug report: as current as can be. */
    public static void refresh() {
        if (on) write();
    }

    private static synchronized void write() {
        lastWrite = System.currentTimeMillis();
        written = messages.changes();
        StringBuilder b = new StringBuilder("OpenGL of this start (Legacy Connector)\n");
        for (String line : card) b.append(line).append('\n');
        if (started == 0) {
            b.append("Messages: off. /legacyconnector opengl on, or log.opengl = true in config/legacyconnector.properties for a whole start.\n");
        } else {
            b.append("Messages: ").append(on ? "on" : "off again").append(", from ").append(time(started)).append(", written ").append(time(lastWrite)).append(", ").append(messages.size())
                    .append(" kinds\n").append(messages.text());
        }
        try {
            Files.createDirectories(logs());
            Path tmp = logs().resolve(FILE + ".tmp");
            Files.writeString(tmp, b, StandardCharsets.UTF_8);
            Files.move(tmp, logs().resolve(FILE), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            failed(e);
        }
    }

    private static String time(long ms) {
        return DateTimeFormatter.ofPattern("HH:mm:ss").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms));
    }
}
