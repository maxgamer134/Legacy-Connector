package org.kylebeep.legacyconnector.v1_7_10.client;

import org.kylebeep.legacyconnector.core.flags.Flags;
import com.mojang.blaze3d.platform.NativeImage;
import java.io.File;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Graphical test ({@code -Dlegacyconnector.screenshotTest=true}): creates a world, flies around, builds showcase platforms of
 * legacy blocks, shows the legacy items in an opened double chest and writes a screenshot after each step, then quits. The
 * screenshots go to {@code legacyconnector.screenshotDir} (default {gameDir}/shots), so what the game really draws can be looked at.
 *
 * <p>Properties: {@code legacyconnector.shotWorldType} (preset id such as biomesoplenty:biomesop, or {@code void}), {@code legacyconnector.shotMods}
 * (comma list; default every legacy mod), {@code legacyconnector.shotBlocksPerMod} (default 24), {@code legacyconnector.shotItemsPerMod}
 * (default 36), {@code legacyconnector.shotTour} (terrain shots, default 6), {@code legacyconnector.shotSeed}.</p>
 */
public final class WorldScreenshotTest {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/Screenshots");
    private static boolean started;
    private static final Deque<Action> QUEUE = new ArrayDeque<>();
    private static File dir;
    private static long ticks;
    /** The run stops when no screenshot was written for this long (a whole pack takes far longer than this in total). */
    private static final long WATCHDOG_TICKS = 20L * 60 * 25;
    /** shotPace=ready: waits end when the world around is loaded and drawn (tick-driven); fixed: the old fixed tick counts. */
    private static final boolean READY = !"fixed".equals(Flags.SHOT_PACE.get("ready"));
    /** PNG encoding and writing happen off the render thread, in order; the run waits for them before it quits. */
    private static final java.util.concurrent.ExecutorService WRITER = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "LegacyConnector screenshot writer");
        t.setDaemon(true);
        return t;
    });
    /** Where the last showcase placed its blocks and the block each should become (the ready pace waits for the client to have them). */
    private static final List<Map.Entry<BlockPos, net.minecraft.world.level.block.Block>> placed = new ArrayList<>();
    private static net.minecraft.world.phys.Vec3 cameraTarget;

    interface Action {
        /** @return true when finished (called once per client tick). */
        boolean tick(Minecraft mc);
    }

    private WorldScreenshotTest() {}

    public static void register() {
        if (Flags.SCREENSHOT_TEST.get() == null) return;
        TestWindow.register();
        // muted from launch: on the first client tick that has a sound engine (the loading and title screens play sounds before any world
        // exists; during mod construction there is none yet, and setting a volume then fails), on the title screen and again on login.
        // Session only, never saved.
        boolean[] mutedOnce = {false};
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Pre e) -> {
            if (!mutedOnce[0] && Minecraft.getInstance().getSoundManager() != null) {
                mutedOnce[0] = true;
                mute();
            }
        });
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingIn e) -> mute());
        boolean[] jadeChecked = {false};
        NeoForge.EVENT_BUS.addListener((ScreenEvent.Opening e) -> {
            // a development game runs Jade's dev-only translation check when the first screen after loading is set up (the title screen or a
            // mod's notice screen); its AssertionError makes Minecraft roll back and repeat the whole first resource reload. Opening is posted
            // before that screen's init, where Jade checks.
            if (!jadeChecked[0]) {
                jadeChecked[0] = true;
                org.kylebeep.legacyconnector.compat.jade.JadeDevCheck.skipInTestRun();
            }
            if (e.getNewScreen() instanceof TitleScreen) mute();
            // A fresh game directory opens the narrator/accessibility onboarding first and waits for a click: skip it.
            // So do the loading warnings (a legacy mod's missing dependency): the test goes on to the title screen.
            if (e.getNewScreen() instanceof net.minecraft.client.gui.screens.AccessibilityOnboardingScreen
                    || e.getNewScreen() instanceof net.neoforged.neoforge.client.gui.LoadingErrorScreen) {
                Minecraft.getInstance().options.onboardAccessibility = false;
                e.setNewScreen(new TitleScreen());
            }
            if (!started) LOG.info("Screenshot test: screen opening before the test starts: {}",
                    e.getNewScreen() == null ? "none" : e.getNewScreen().getClass().getName());
            if (started || !(e.getNewScreen() instanceof TitleScreen)) return;
            started = true;
            Minecraft.getInstance().tell(WorldScreenshotTest::begin);
        });
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post e) -> onTick());
    }

    /** Every sound category at zero for this session (the options are not saved), unless {@code legacyconnector.shotSound} asks for sound. */
    private static void mute() {
        if (Flags.SHOT_SOUND.on()) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.options == null || mc.getSoundManager() == null) return;
        for (net.minecraft.sounds.SoundSource s : net.minecraft.sounds.SoundSource.values()) mc.options.getSoundSourceOptionInstance(s).set(0.0);
        try {
            mc.getMusicManager().stopPlaying();
            mc.getSoundManager().stop();
        } catch (RuntimeException ignored) {
            // the sound engine is not up yet: the zero volumes are enough
        }
    }

    /**
     * A screen a mod opens after loading in place of the title screen (a notice that waits for a click) holds an unattended test forever: after a
     * minute with loading done, it is logged and the title screen is opened, which starts the test. So does a title screen, or no screen, whose opening
     * a mod handled in a way the listener above did not see.
     */
    private static void waitOnForeignScreen() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.getOverlay() != null) {
            waitingTicks = 0;
            return;
        }
        if (++waitingTicks < 1200) return;
        waitingTicks = 0;
        LOG.warn("Screenshot test: {} held the game for a minute after loading; opening the title screen", mc.screen == null ? "no screen" : mc.screen.getClass().getName());
        mc.setScreen(new TitleScreen());
        // a mod with a main menu of its own puts it in place of every title screen: that menu is the title screen here
        if (started || mc.screen instanceof TitleScreen) return;
        started = true;
        begin();
    }

    private static int intProp(Flags key, int def) {
        try {
            return Integer.parseInt(key.get(String.valueOf(def)));
        } catch (NumberFormatException ex) {
            return def;
        }
    }

    /** True while a remote "connect" step leaves one world for a server's: the test must not end the game on that disconnect. */
    static volatile boolean switchingServer;

    /** The command file console of development builds; the release jar leaves its class out (the {@code jar} task in build.gradle). */
    @SuppressWarnings("unchecked")
    private static java.util.function.Consumer<Minecraft> remoteControl() {
        try {
            return (java.util.function.Consumer<Minecraft>) Class.forName("org.kylebeep.legacyconnector.v1_7_10.client.RemoteControl")
                    .getConstructor(File.class).newInstance(new File(dir.getParentFile(), "control"));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("the control scenarios are only part of development builds", e);
        }
    }

    private static void begin() {
        Minecraft mc = Minecraft.getInstance();
        dir = new File(Flags.SCREENSHOT_DIR.get(new File(mc.gameDirectory, "shots").getPath()));
        dir.mkdirs();
        // The window may not be focused (the harness runs unattended): never pause, never show the tutorial toast.
        mc.options.pauseOnLostFocus = false;
        mc.options.tutorialStep = net.minecraft.client.tutorial.TutorialSteps.NONE;
        mc.options.cloudStatus().set(net.minecraft.client.CloudStatus.OFF);
        mc.options.renderDistance().set(intProp(Flags.SHOT_RENDER_DISTANCE, 16));
        if ("renderoracle".equals(Flags.SHOT_SCENARIO.get(""))) {
            // the rendering oracle (docs/wiki/Development.md, "Rendering oracle"): legacy GL scenarios against a CPU reference, then quit;
            // silent for this session only (the options are never saved)
            for (net.minecraft.sounds.SoundSource s : net.minecraft.sounds.SoundSource.values()) mc.options.getSoundSourceOptionInstance(s).set(0.0);
            int[] quiet = {0};
            add(m -> (quiet[0] = m.getOverlay() == null ? quiet[0] + 1 : 0) > 100, run(m -> {
                org.kylebeep.legacyconnector.client.renderoracle.RenderOracle.run(Flags.RENDER_ORACLE.get(""));
                flushShots();
                LOG.info("Screenshot test finished");
                m.stop();
            }));
            return;
        }
        if ("glslcensus".equals(Flags.SHOT_SCENARIO.get(""))) {
            // the shader census (docs/wiki/Development.md, "Shader census"): every legacy program the mods made is translated and linked, then quit
            for (net.minecraft.sounds.SoundSource s : net.minecraft.sounds.SoundSource.values()) mc.options.getSoundSourceOptionInstance(s).set(0.0);
            int[] quiet = {0};
            add(m -> (quiet[0] = m.getOverlay() == null ? quiet[0] + 1 : 0) > 100, run(m -> {
                org.kylebeep.legacyconnector.core.glsl.LegacyPrograms.census(dir.toPath().resolve("glsl-census.txt"));
                flushShots();
                LOG.info("Screenshot test finished");
                m.stop();
            }));
            return;
        }
        if (Flags.SHOT_SCENARIO.get("").startsWith("title")) {
            // stays on the title screen (whatever a mod's menu made of it), shoots it and quits
            int[] quiet = {0};
            if (Flags.SHOT_SCENARIO.get().equals("titlecontrol")) {
                var control = remoteControl();
                add(m -> (quiet[0] = m.getOverlay() == null ? quiet[0] + 1 : 0) > 100, m -> {
                    control.accept(m);
                    return false;
                });
                return;
            }
            add(m -> (quiet[0] = m.getOverlay() == null ? quiet[0] + 1 : 0) > 100, run(m -> {
                LOG.info("Title screen is {}", m.screen == null ? "null" : m.screen.getClass().getName());
                java.nio.ByteBuffer cm = org.lwjgl.BufferUtils.createByteBuffer(16);
                org.lwjgl.opengl.GL11.glGetBooleanv(org.lwjgl.opengl.GL11.GL_COLOR_WRITEMASK, cm);
                int[] vp = new int[4];
                org.lwjgl.opengl.GL11.glGetIntegerv(org.lwjgl.opengl.GL11.GL_VIEWPORT, vp);
                LOG.info("GL state: colorMask={}{}{}{} viewport={} scissor={} drawFbo={} mainFbo={} window={}x{} fb={}x{} overlay={}", cm.get(0), cm.get(1), cm.get(2), cm.get(3),
                        java.util.Arrays.toString(vp), org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_SCISSOR_TEST), org.lwjgl.opengl.GL11.glGetInteger(org.lwjgl.opengl.GL30.GL_DRAW_FRAMEBUFFER_BINDING),
                        m.getMainRenderTarget().frameBufferId, m.getWindow().getWidth(), m.getWindow().getHeight(), m.getMainRenderTarget().width, m.getMainRenderTarget().height, m.getOverlay());
            }), shot("title"), run(m -> {
                flushShots();
                LOG.info("Screenshot test finished");
                m.stop();
            }));
            return;
        }
        String remote = Flags.SHOT_SERVER.get("");
        if (!remote.isEmpty()) {
            LOG.info("Connecting the screenshot client to '{}', shots go to {}", remote, dir);
            var data = new net.minecraft.client.multiplayer.ServerData("Compatibility test", remote,
                    net.minecraft.client.multiplayer.ServerData.Type.OTHER);
            net.minecraft.client.gui.screens.ConnectScreen.startConnecting(new TitleScreen(), mc,
                    net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(remote), data, false, null);
            queueScript();
            return;
        }
        String type = Flags.SHOT_WORLD_TYPE.get("");
        long seed = Long.parseLong(Flags.SHOT_SEED.get("20241022"));
        String existing = Flags.SHOT_LOAD_WORLD.get("");
        if (!existing.isEmpty() && !mc.getLevelSource().levelExists(existing)) {
            // pack runs keep their world: the first run creates it under this name (folder), later runs open it (no new terrain to generate)
            LOG.info("Creating the screenshot world '{}' to keep (type '{}', seed {}), shots go to {}", existing, type, seed, dir);
            net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, new TitleScreen());
            QUEUE.add(createWorld(type, String.valueOf(seed), existing));
            queueScript();
            return;
        }
        if (!existing.isEmpty()) {
            // a copy of a real save (big packs whose create-world flow a script cannot drive): opened like the world list does
            LOG.info("Opening the existing world '{}', shots go to {}", existing, dir);
            mc.createWorldOpenFlows().openWorld(existing, () -> LOG.error("Opening the world '{}' was cancelled or failed", existing));
            queueScript();
            return;
        }
        LOG.info("Creating the screenshot world through the create-world screen (type '{}', seed {}), shots go to {}", type, seed, dir);
        net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, new TitleScreen());
        // The screen builds itself asynchronously; configure it like a player would, then press "Create New World".
        QUEUE.add(createWorld(type, String.valueOf(seed), "LegacyConnectorShots" + System.currentTimeMillis()));
        queueScript();
    }

    // ------------------------------------------------------------------ script

    /**
     * Drives the create-world screen (already opened with {@code CreateWorldScreen.openFresh}) to a new world of this type, as the test does
     * at start; true once the create button was pressed (or the screen never showed). For RemoteControl's {@code newworld}: client scenarios
     * that load the same mods run one after another in one client, each in a world of its own.
     */
    static java.util.function.Predicate<Minecraft> createWorldDriver(String type, String name) {
        Action a = createWorld(type, String.valueOf(Long.parseLong(Flags.SHOT_SEED.get("20241022"))), name != null ? name : "LegacyConnectorShots" + System.currentTimeMillis());
        return a::tick;
    }

    /** A 1.12.2 mod shows a notice of its own before the create-world screen (Realistic Terrain Generation, once): its one button leads on, as for a player. */
    private static void pressOnlyButton(org.kylebeep.legacyconnector.v1_12_2.client.LegacyScreen1122 notice) {
        try {
            var field = legacyconnector.v1_12_2.net.minecraft.client.gui.GuiScreen.class.getDeclaredField("buttonList");
            field.setAccessible(true);
            var buttons = (List<?>) field.get(notice.legacy());
            LOG.info("Notice before the create-world screen: {}, {} button(s)", notice.legacy().getClass().getName(), buttons.size());
            if (buttons.size() != 1) return;
            var button = (legacyconnector.v1_12_2.net.minecraft.client.gui.GuiButton) buttons.get(0);
            double x = button.x + button.width / 2.0, y = button.y + button.height / 2.0;
            notice.mouseClicked(x, y, 0);
            notice.mouseReleased(x, y, 0);
        } catch (ReflectiveOperationException e) {
            LOG.error("The notice before the create-world screen could not be answered", e);
        }
    }

    private static Action createWorld(String type, String seed, String worldName) {
        int[] waited = {0};
        return mc -> {
            if (!(mc.screen instanceof net.minecraft.client.gui.screens.worldselection.CreateWorldScreen screen)) {
                if (waited[0] == 100 && mc.screen instanceof org.kylebeep.legacyconnector.v1_12_2.client.LegacyScreen1122 notice) pressOnlyButton(notice);
                if (++waited[0] == 600) LOG.error("The create-world screen never showed (screen: {}); use -Dlegacyconnector.shotLoadWorld=<save>",
                        mc.screen == null ? "none" : mc.screen.getClass().getName());
                return waited[0] > 600;
            }
            if (++waited[0] < 20) return false;
            var state = screen.getUiState();
            state.setName(worldName);
            state.setGameMode(net.minecraft.client.gui.screens.worldselection.WorldCreationUiState.SelectedGameMode.CREATIVE);
            state.setDifficulty(Difficulty.PEACEFUL);
            state.setAllowCommands(true);
            state.setSeed(seed);
            if (!type.isEmpty()) {
                // "void": vanilla's flat preset "The Void" (air, a small stone platform at spawn), for block and mob checks with no terrain
                boolean voidWorld = type.equals("void");
                var wanted = ResourceLocation.parse(voidWorld ? "minecraft:flat" : type);
                boolean found = false;
                var all = new ArrayList<>(state.getNormalPresetList());
                all.addAll(state.getAltPresetList());
                for (var entry : all) {
                    var key = entry.preset().unwrapKey();
                    if (key.isPresent() && key.get().location().equals(wanted)) {
                        state.setWorldType(entry);
                        found = true;
                    }
                }
                if (found && voidWorld) {
                    state.updateDimensions((registries, dims) -> {
                        var preset = registries.registryOrThrow(net.minecraft.core.registries.Registries.FLAT_LEVEL_GENERATOR_PRESET)
                                .getHolderOrThrow(net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorPresets.THE_VOID);
                        return dims.replaceOverworldGenerator(registries,
                                new net.minecraft.world.level.levelgen.FlatLevelSource(preset.value().settings()));
                    });
                }
                if (!found) {
                    var names = new ArrayList<String>();
                    for (var entry : all) entry.preset().unwrapKey().ifPresent(k -> names.add(k.location().toString()));
                    LOG.warn("World type {} is not offered on the create-world screen (offered: {})", type, names);
                }
            }
            for (var child : screen.children()) {
                if (child instanceof net.minecraft.client.gui.components.Button button
                        && button.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc
                        && tc.getKey().equals("selectWorld.create")) {
                    LOG.info("Creating the world: type {}", state.getWorldType().describePreset().getString());
                    button.onPress();
                    return true;
                }
            }
            LOG.error("No create button on the create-world screen");
            return true;
        };
    }

    static Action wait(int n) {
        int[] left = {n};
        return mc -> --left[0] <= 0;
    }

    /** {@link #waitForWorld} for RemoteControl's {@code newworld}. */
    static java.util.function.Predicate<Minecraft> enteredWorldDriver() {
        return waitForWorld()::tick;
    }

    /** The player is in the world with no screen open. A mod's screen that greets the player is closed after five seconds, or the test never starts. */
    private static Action waitForWorld() {
        int[] greeted = {0};
        return mc -> {
            if (mc.player == null || mc.level == null) return false;
            if (mc.screen == null) return mc.player.tickCount > 40;
            if (mc.screen.getClass().getName().startsWith("net.minecraft.")) {
                greeted[0] = 0; // the game's own: the level is still arriving
            } else if (++greeted[0] >= 100) {
                greeted[0] = 0;
                LOG.warn("Screenshot test: {} ({}) was open on joining the world; closing it", mc.screen.getClass().getName(), mc.screen.getTitle().getString());
                mc.setScreen(null);
            }
            return false;
        };
    }

    private static Action waitForTerrain(int minTicks) {
        // ready pace: the chunks around must be there too (an empty client world has nothing left to draw either)
        if (READY) return settle(0, Math.min(minTicks, 20), Math.max(600, minTicks * 4));
        int[] t = {0};
        return mc -> ++t[0] >= minTicks && mc.levelRenderer.hasRenderedAllSections();
    }

    // ---- tick-driven readiness (shotPace=ready; shotPace=fixed keeps the fixed tick counts given as the first argument) ----

    /** Every chunk within the render distance (less one, as a circle) around the camera is on the client and every visible section is compiled. */
    private static boolean worldDrawn(Minecraft mc) {
        if (mc.level == null || mc.player == null) return false;
        int r = Math.max(1, mc.options.getEffectiveRenderDistance() - 1);
        net.minecraft.world.level.ChunkPos c = mc.player.chunkPosition();
        var chunks = mc.level.getChunkSource();
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                if (!chunks.hasChunk(c.x + dx, c.z + dz)) return false;
            }
        }
        return mc.levelRenderer.hasRenderedAllSections();
    }

    /**
     * Waits for the world around the camera: {@code fixed} ticks with the fixed pace; with the ready pace at least {@code min} ticks (the round
     * trip of a command that was just sent), then until {@link #worldDrawn} holds on three ticks in a row, at most {@code max} ticks (logged).
     */
    static Action settle(int fixed, int min, int max) {
        if (!READY) return wait(fixed);
        int[] t = {0, 0};
        return mc -> {
            t[0]++;
            t[1] = worldDrawn(mc) ? t[1] + 1 : 0;
            if (t[0] >= min && t[1] >= 3) return true;
            if (t[0] >= max) {
                LOG.info("Screenshot wait: the world around was not drawn after {} ticks, going on", max);
                return true;
            }
            return false;
        };
    }

    /**
     * After a showcase: {@code fixed} ticks with the fixed pace; with the ready pace until the client has every placed block (the block the
     * setblock asked for, or anything after 40 ticks: some blocks turn into others when placed) and the camera is where the showcase put it,
     * then until the sections are drawn ({@link #settle}).
     */
    private static Action showcasePlaced(int fixed) {
        if (!READY) return wait(fixed);
        int[] t = {0};
        Action drawn = settle(0, 1, 200);
        boolean[] arrived = {false};
        return mc -> {
            if (!arrived[0]) {
                t[0]++;
                boolean ok = t[0] >= 3 && mc.player != null && (cameraTarget == null || horizontalDistanceSqr(mc.player.position(), cameraTarget) < 0.01);
                for (int i = 0; ok && i < placed.size(); i++) {
                    var p = placed.get(i);
                    var state = mc.level.getBlockState(p.getKey());
                    ok = t[0] >= 40 ? true : state.getBlock() == p.getValue();
                }
                if (t[0] >= 200) {
                    LOG.info("Screenshot wait: showcase blocks not all on the client after 200 ticks, going on");
                    ok = true;
                }
                arrived[0] = ok;
                return false;
            }
            return drawn.tick(mc);
        };
    }

    private static double horizontalDistanceSqr(net.minecraft.world.phys.Vec3 a, net.minecraft.world.phys.Vec3 b) {
        double dx = a.x - b.x, dz = a.z - b.z;
        return dx * dx + dz * dz;
    }

    static Action command(String c) {
        return mc -> {
            mc.player.connection.sendCommand(c);
            return true;
        };
    }

    private static Action look(float yaw, float pitch) {
        return mc -> {
            mc.player.setYRot(yaw);
            mc.player.setXRot(pitch);
            mc.player.yRotO = yaw;
            mc.player.xRotO = pitch;
            return true;
        };
    }

    static Action hideGui(boolean hide) {
        return mc -> {
            mc.options.hideGui = hide;
            return true;
        };
    }

    private static Action debug(boolean on) {
        return mc -> {
            mc.getDebugOverlay().toggleOverlay();
            return true;
        };
    }

    static Action shot(String name) {
        int[] t = {0};
        // the chat is cleared, then a frame or two is drawn without it (fixed pace: 4 ticks after 8)
        int clearAt = READY ? 1 : 8;
        int takeAt = READY ? 3 : 12;
        return mc -> {
            if (++t[0] == clearAt) mc.gui.getChat().clearMessages(false);
            if (t[0] < takeAt) return false;
            ticks = 0; // the watchdog counts from the last shot
            NativeImage image;
            try {
                image = Screenshot.takeScreenshot(mc.getMainRenderTarget());
            } catch (Exception e) {
                LOG.error("Screenshot {} failed", name, e);
                return true;
            }
            File file = new File(dir, name + ".png");
            WRITER.execute(() -> {
                try (image) {
                    image.writeToFile(file);
                    LOG.info("Screenshot {}", file.getName());
                } catch (Exception e) {
                    LOG.error("Screenshot {} failed", name, e);
                }
            });
            return true;
        };
    }

    /** Waits for the screenshots still being written (called before the game stops). */
    private static void flushShots() {
        WRITER.shutdown();
        try {
            if (!WRITER.awaitTermination(60, java.util.concurrent.TimeUnit.SECONDS)) LOG.error("Screenshots still being written after 60 s");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    static Action run(java.util.function.Consumer<Minecraft> r) {
        return mc -> {
            r.accept(mc);
            return true;
        };
    }

    private static void add(Action... actions) {
        for (Action a : actions) QUEUE.add(a);
    }

    private static void queueScript() {
        int tour = intProp(Flags.SHOT_TOUR, 6);
        int perModBlocks = intProp(Flags.SHOT_BLOCKS_PER_MOD, 24);
        int perModItems = intProp(Flags.SHOT_ITEMS_PER_MOD, 36);
        if ("controlkeep".equals(Flags.SHOT_SCENARIO.get())) {
            // reload checks: the world is opened as saved (no game mode, time or position change), then RemoteControl takes over
            var control = remoteControl();
            add(waitForWorld(), wait(60));
            add(mc -> {
                control.accept(mc);
                return false;
            });
            return;
        }
        add(waitForWorld(), wait(40),
                command("gamemode spectator"), command("time set noon"), command("weather clear"),
                command("gamerule doDaylightCycle false"), command("gamerule doMobSpawning false"), command("gamerule doWeatherCycle false"),
                command("tp @s 0 180 0"), waitForTerrain(200));
        if ("portal".equals(Flags.SHOT_SCENARIO.get())) {
            queuePortalScenario();
            return;
        }
        if ("control".equals(Flags.SHOT_SCENARIO.get())) {
            // an interactive session: RemoteControl executes command files until it is told to quit
            var control = remoteControl();
            add(command("gamemode creative"), command("time set noon"), command("weather clear"), command("gamerule doDaylightCycle false"),
                    command("gamerule doMobSpawning false"), command("tp @s 0 150 0"), waitForTerrain(100));
            add(mc -> {
                control.accept(mc);
                return false;
            });
            return;
        }
        if ("commands".equals(Flags.SHOT_SCENARIO.get())) {
            // runs the commands of -Dlegacyconnector.shotCommands (separated by ';') and logs the chat
            add(waitForWorld(), wait(40), command("gamemode creative"), command("tp @s 0 150 0"), waitForTerrain(60));
            for (String c0 : Flags.SHOT_COMMANDS.get("legacyconnector mods").split(";")) {
                final String c = c0.trim();
                final String camName = c.startsWith("cam:") ? c.substring(4) : "";
                // "shot:<name>" takes a screenshot (after the world around has had time to render), "wait:<ticks>" waits
                if (c.startsWith("shot:")) add(wait(100), shot(c.substring(5)));
                else if (c.startsWith("wait:")) add(wait(Integer.parseInt(c.substring(5))));
                else if (c.equals("use")) add(run(mc -> mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND)), wait(40));
                else if (c.startsWith("key:")) add(run(mc -> mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), Integer.parseInt(c.substring(4)), 0, 1, 0)), wait(10));
                else if (c.startsWith("cam:")) add(run(mc -> mc.options.setCameraType(camName.equals("front") ? net.minecraft.client.CameraType.THIRD_PERSON_FRONT
                        : camName.equals("back") ? net.minecraft.client.CameraType.THIRD_PERSON_BACK : net.minecraft.client.CameraType.FIRST_PERSON)));
                else add(command(c), wait(30));
            }
            add(run(mc -> {
                flushShots();
                LOG.info("Screenshot test finished");
                mc.stop();
            }));
            return;
        }
        if ("tabs".equals(Flags.SHOT_SCENARIO.get())) {
            add(waitForWorld(), wait(60), run(mc -> {
                net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), true, mc.level.registryAccess());
                for (var tab : net.minecraft.world.item.CreativeModeTabs.allTabs()) {
                    Map<String, Integer> perNamespace = new java.util.TreeMap<>();
                    for (var stack : tab.getDisplayItems()) perNamespace.merge(BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace(), 1, Integer::sum);
                    LOG.info("TAB {}: {} item(s) {}", tab.getDisplayName().getString(), tab.getDisplayItems().size(), perNamespace);
                }
                // items of the mods that no tab lists
                Map<String, Integer> missing = new java.util.TreeMap<>();
                var listed = new java.util.HashSet<net.minecraft.world.item.Item>();
                for (var tab : net.minecraft.world.item.CreativeModeTabs.allTabs()) for (var stack : tab.getDisplayItems()) listed.add(stack.getItem());
                for (var e : BuiltInRegistries.ITEM.entrySet()) if (!e.getKey().location().getNamespace().equals("minecraft") && !listed.contains(e.getValue())) missing.merge(e.getKey().location().getNamespace(), 1, Integer::sum);
                LOG.info("TAB TEST: items in no creative tab: {}", missing);
            }), command("gamemode creative"), wait(10));
            String wanted = Flags.SHOT_MODS.get("appliedenergistics2");
            int page = 0;
            for (String modWanted : wanted.split(",")) {
                add(run(mc -> {
                    var screen = new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true);
                    mc.setScreen(screen);
                    for (var tab : net.minecraft.world.item.CreativeModeTabs.allTabs()) {
                        boolean mine = false;
                        for (var stack : tab.getDisplayItems()) if (BuiltInRegistries.ITEM.getKey(stack.getItem()).getNamespace().equals(modWanted)) { mine = true; break; }
                        if (!mine || tab.getType() == net.minecraft.world.item.CreativeModeTab.Type.SEARCH) continue;
                        try {
                            var m = net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen.class.getDeclaredMethod("selectTab", net.minecraft.world.item.CreativeModeTab.class);
                            m.setAccessible(true);
                            m.invoke(screen, tab);
                            LOG.info("Creative tab shown: {}", tab.getDisplayName().getString());
                        } catch (ReflectiveOperationException e) {
                            LOG.warn("Cannot select the tab: {}", e.toString());
                        }
                        break;
                    }
                }), wait(30), shot("creative_" + modWanted), run(mc -> mc.setScreen(null)));
            }
            add(run(mc -> {
                flushShots();
                LOG.info("Screenshot test finished");
                mc.stop();
            }));
            return;
        }
        if ("gallery".equals(Flags.SHOT_SCENARIO.get())) {
            queueGalleryScenario();
            return;
        }
        if ("entities".equals(Flags.SHOT_SCENARIO.get())) {
            queueEntityScenario();
            return;
        }
        if ("village".equals(Flags.SHOT_SCENARIO.get())) {
            queueVillageScenario();
            return;
        }
        if ("gui".equals(Flags.SHOT_SCENARIO.get())) {
            queueGuiScenario();
            return;
        }
        if ("every".equals(Flags.SHOT_SCENARIO.get())) {
            // everything the mods of shotMods add, without a cap (EveryContentTest)
            add(waitForWorld(), wait(40), command("gamemode creative"), command("time set noon"), command("gamerule doDaylightCycle false"),
                    command("gamerule doMobSpawning false"), command("gamerule doWeatherCycle false"), command("gamerule doFireTick false"), waitForTerrain(60));
            add(EveryContentTest::tick);
            add(run(mc -> {
                flushShots();
                LOG.info("Screenshot test finished");
                mc.stop();
            }));
            return;
        }
        if ("machines".equals(Flags.SHOT_SCENARIO.get())) {
            // every legacy machine fed its first recipe and powered, then its GUI photographed (compat/nei/MachineAudit)
            add(waitForWorld(), wait(40), command("gamemode creative"), command("time set noon"), command("gamerule doDaylightCycle false"),
                    command("gamerule doMobSpawning false"), waitForTerrain(60));
            add(mc -> org.kylebeep.legacyconnector.compat.nei.MachineAudit.tick(mc, WorldScreenshotTest::shotNow));
            add(run(mc -> {
                flushShots();
                LOG.info("Screenshot test finished");
                mc.stop();
            }));
            return;
        }
        // terrain tour: spectator camera above the surface at spread-out places, four headings and a straight-down shot
        for (int i = 0; i < tour; i++) {
            int x = (int) (Math.cos(i * 1.1) * 220 * (i + 1) / 2);
            int z = (int) (Math.sin(i * 1.1) * 220 * (i + 1) / 2);
            add(run(mc -> {}), command("tp @s " + x + " 200 " + z), settle(100, 5, 1200), waitForTerrain(120));
            int idx = i;
            add(run(mc -> {
                int y = mc.level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                mc.player.connection.sendCommand("tp @s " + x + " " + (y + 6) + " " + z);
            }), settle(60, 5, 600), waitForTerrain(20));
            for (int h = 0; h < 4; h++) add(look(h * 90f, 15f), settle(8, 2, 200), shot("terrain_" + idx + "_h" + h));
            add(look(0f, 90f), settle(8, 2, 200), shot("terrain_" + idx + "_down"));
            add(look(30f, 25f), debug(true), settle(8, 2, 200), shot("terrain_" + idx + "_debug"), debug(false));
            // from far above, straight down: shows how big the biomes are
            add(command("tp @s " + x + " 300 " + z), settle(60, 5, 1200), waitForTerrain(40), look(0f, 90f), settle(8, 2, 200), shot("terrain_" + idx + "_overview"));
        }
        // block showcases
        String modsProp = Flags.SHOT_MODS.get("");
        List<String> onlyBlocks = java.util.Arrays.asList(Flags.SHOT_BLOCKS.get("").split(","));
        if (onlyBlocks.size() == 1 && onlyBlocks.get(0).isEmpty()) onlyBlocks = List.of();
        List<String> mods = new ArrayList<>();
        Map<String, List<ResourceLocation>> blocks = new LinkedHashMap<>();
        for (var e : inIdOrder(BuiltInRegistries.BLOCK)) {
            if (!(e.getValue() instanceof LegacyBlockAdapter a0) || a0.isFlattenedMember()) continue;
            ResourceLocation id = e.getKey().location();
            if (!modsProp.isEmpty() && !java.util.Arrays.asList(modsProp.split(",")).contains(id.getNamespace())) continue;
            if (!onlyBlocks.isEmpty() && !onlyBlocks.contains(id.toString())) continue;
            blocks.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(id);
        }
        // Forge 1.20.1 mods register ordinary blocks under their own namespace (no adapter): spread over each mod's registry
        java.util.Set<String> mods1201 = org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.modIds();
        java.util.Set<String> skip = new java.util.HashSet<>(java.util.Arrays.asList(Flags.SHOT_SKIP.get("").split(",")));
        skip.remove("");
        java.util.Set<String> skipBlocks = new java.util.HashSet<>(java.util.Arrays.asList(Flags.SHOT_SKIP_BLOCKS.get("").split(",")));
        if (!mods1201.isEmpty()) {
            Map<String, List<ResourceLocation>> all = new LinkedHashMap<>();
            for (var e : inIdOrder(BuiltInRegistries.BLOCK)) {
                ResourceLocation id = e.getKey().location();
                if (!mods1201.contains(id.getNamespace()) || e.getValue().defaultBlockState().isAir()) continue;
                // a block without an item is technical (a mod's render or placeholder block, a fluid's block): only the mod's own code places it, with the
                // data its block entity needs; set bare, a mod's render block crashed the server on its first update packet (a null list it fills on use)
                if (e.getValue().asItem() == net.minecraft.world.item.Items.AIR) continue;
                if (skip.contains(id.getNamespace()) || skipBlocks.contains(id.getNamespace()) || skip.contains(id.toString())) continue;
                if (!modsProp.isEmpty() && !java.util.Arrays.asList(modsProp.split(",")).contains(id.getNamespace())) continue;
                if (!onlyBlocks.isEmpty() && !onlyBlocks.contains(id.toString())) continue;
                all.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(id);
            }
            all.forEach((ns, ids) -> blocks.put(ns, spread(ids, perModBlocks)));
            LOG.info("Forge 1.20.1 mods with blocks to show: {} of {}", all.size(), mods1201.size());
        }
        // 1.12.2 mods' blocks have adapters of their own
        Map<String, List<ResourceLocation>> blocks1122 = new LinkedHashMap<>();
        for (var block : org.kylebeep.legacyconnector.v1_12_2.bridge.BlockBridge1122.modBlocks()) {
            if (!(block.mcc$modern instanceof net.minecraft.world.level.block.Block modern) || modern.asItem() == net.minecraft.world.item.Items.AIR) continue;
            ResourceLocation id = BuiltInRegistries.BLOCK.getKey(modern);
            if (skip.contains(id.getNamespace()) || skipBlocks.contains(id.getNamespace()) || skip.contains(id.toString())) continue;
            if (!modsProp.isEmpty() && !java.util.Arrays.asList(modsProp.split(",")).contains(id.getNamespace())) continue;
            if (!onlyBlocks.isEmpty() && !onlyBlocks.contains(id.toString())) continue;
            blocks1122.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(id);
        }
        blocks1122.forEach((ns, ids) -> blocks.putIfAbsent(ns, spread(ids, perModBlocks)));
        add(command("gamemode creative"), command("tp @s 0 200 0"), settle(60, 5, 600), look(0f, 20f), settle(10, 2, 200), shot("hud_creative"));
        // the held item (a pack's starting kit) covered part of every later shot: the hand is not drawn from here on
        add(run(mc -> mc.gameRenderer.setRenderHand(false)));
        for (var entry : blocks.entrySet()) {
            List<ResourceLocation> ids = entry.getValue();
            for (int start = 0, part = 0; start < Math.min(ids.size(), perModBlocks); start += 12, part++) {
                int from = start;
                int to = Math.min(Math.min(ids.size(), perModBlocks), start + 12);
                String name = "blocks_" + entry.getKey() + "_" + part;
                add(run(mc -> buildShowcase(mc, ids.subList(from, to))), showcasePlaced(50), look(0f, 20f), settle(15, 2, 200), shot(name));
            }
        }
        // items in the inventory
        Map<String, List<ResourceLocation>> items = new LinkedHashMap<>();
        for (var item : ItemBridge.modItems()) {
            for (var modern : item.mcc$variants.values()) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(modern);
                if (!modsProp.isEmpty() && !java.util.Arrays.asList(modsProp.split(",")).contains(id.getNamespace())) continue;
                items.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(id);
            }
        }
        Map<String, List<ResourceLocation>> items1122 = new LinkedHashMap<>();
        for (var item : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.modItems()) {
            for (var modern : org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).values()) {
                ResourceLocation id = BuiltInRegistries.ITEM.getKey(modern);
                if (skip.contains(id.getNamespace()) || skip.contains(id.toString())) continue;
                if (!modsProp.isEmpty() && !java.util.Arrays.asList(modsProp.split(",")).contains(id.getNamespace())) continue;
                items1122.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(id);
            }
        }
        items1122.forEach((ns, ids) -> items.putIfAbsent(ns, spread(ids, perModItems)));
        if (!mods1201.isEmpty()) {
            Map<String, List<ResourceLocation>> all = new LinkedHashMap<>();
            for (var e : inIdOrder(BuiltInRegistries.ITEM)) {
                ResourceLocation id = e.getKey().location();
                if (!mods1201.contains(id.getNamespace()) || skip.contains(id.getNamespace()) || skip.contains(id.toString())) continue;
                if (!modsProp.isEmpty() && !java.util.Arrays.asList(modsProp.split(",")).contains(id.getNamespace())) continue;
                all.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>()).add(id);
            }
            all.forEach((ns, ids) -> items.put(ns, spread(ids, perModItems)));
            LOG.info("Forge 1.20.1 mods with items to show: {} of {}", all.size(), mods1201.size());
        }
        for (var entry : items.entrySet()) {
            List<ResourceLocation> ids = entry.getValue();
            int cap = Math.min(ids.size(), perModItems);
            for (int start = 0, part = 0; start < cap; start += CHEST_SLOTS, part++) {
                List<ResourceLocation> chunk = ids.subList(start, Math.min(cap, start + CHEST_SLOTS));
                add(command("gamemode creative"), command("clear @s"), command("tp @s " + CHEST_X + ".0 " + CHEST_Y + " " + (CHEST_Z - 2) + ".0 0 30"), wait(20),
                        run(mc -> fillDoubleChest(mc, chunk)), wait(20), run(WorldScreenshotTest::openDoubleChest), wait(15),
                        shot("items_" + entry.getKey() + "_" + part), run(mc -> {
                            if (mc.player != null) mc.player.closeContainer();
                        }));
            }
        }
        queueStands(items.keySet(), intProp(Flags.SHOT_STANDS_PER_MOD, 6));
        add(run(mc -> {
            flushShots();
            LOG.info("Screenshot test finished");
            mc.stop();
        }));
    }

    /** Up to {@code n} entries spread evenly over {@code ids} (all of them when there are no more than {@code n}). */
    /**
     * A registry's entries in id (registration) order. {@code entrySet()} follows the identity hash codes of the keys, which change on every launch, so the
     * shot list (which blocks and items of a mod are shown) would differ from run to run and screenshots of two runs could not be compared.
     */
    static <T> List<Map.Entry<net.minecraft.resources.ResourceKey<T>, T>> inIdOrder(net.minecraft.core.Registry<T> registry) {
        List<Map.Entry<net.minecraft.resources.ResourceKey<T>, T>> out = new ArrayList<>(registry.entrySet());
        out.sort(java.util.Comparator.comparingInt(e -> registry.getId(e.getValue())));
        return out;
    }

    static <T> List<T> spread(List<T> ids, int n) {
        if (ids.size() <= n || n <= 0) return ids.size() <= n ? ids : List.of();
        List<T> out = new ArrayList<>(n);
        for (int i = 0; i < n; i++) out.add(ids.get((int) ((long) i * ids.size() / n)));
        return out;
    }

    /** Reflective probe of Twilight Forest's portal conditions on the server thread (development diagnostics). */
    private static void probePortal(Minecraft mc) {
        var server = mc.getSingleplayerServer();
        if (server == null) return;
        server.execute(() -> {
            try {
                var level = server.overworld();
                var world = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(level);
                int x = 40, y = 148, z = 40;
                Class<?> mod = Class.forName("twilightforest.TwilightForestMod");
                Object handler = mod.getField("tickHandler").get(null);
                Object portalItem = handler.getClass().getField("portalItem").get(handler);
                LOG.info("PORTAL PROBE: portalItem={}, allowOther={}", portalItem, mod.getField("allowPortalsInOtherDimensions").get(null));
                Object portal = Class.forName("twilightforest.block.TFBlocks").getField("portal").get(null);
                LOG.info("PORTAL PROBE: portal block {}", portal);
                var list = world.getEntitiesWithinAABB(legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem.class,
                        legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB.getBoundingBox(x - 5, y - 5, z - 5, x + 5, y + 5, z + 5));
                LOG.info("PORTAL PROBE: {} item entities near the pool", list.size());
                for (Object o : list) {
                    var item = (legacyconnector.v1_7_10.net.minecraft.entity.item.EntityItem) o;
                    var stack = item.getEntityItem();
                    LOG.info("PORTAL PROBE: item {} == portalItem: {}, in water: {}", stack.getItem(), stack.getItem() == portalItem,
                            world.isMaterialInBB(legacyconnector.v1_7_10.net.minecraft.entity.Entity.mcc$get$boundingBox(item), legacyconnector.v1_7_10.net.minecraft.block.material.Material.water));
                }
                var m = portal.getClass().getMethod("isGoodPortalPool", legacyconnector.v1_7_10.net.minecraft.world.World.class, int.class, int.class, int.class);
                LOG.info("PORTAL PROBE: isGoodPortalPool={}", m.invoke(portal, world, x, y, z));
                var strict = portal.getClass().getMethod("isGoodPortalPoolStrict", legacyconnector.v1_7_10.net.minecraft.world.World.class, int.class, int.class, int.class);
                LOG.info("PORTAL PROBE: strict={}", strict.invoke(portal, world, x, y, z));
                var sp = server.getPlayerList().getPlayers().get(0);
                var legacyPlayer = org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(sp);
                var check = handler.getClass().getDeclaredMethod("checkForPortalCreation", legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer.class,
                        legacyconnector.v1_7_10.net.minecraft.world.World.class, float.class);
                check.setAccessible(true);
                check.invoke(handler, legacyPlayer, world, 32.0F);
                LOG.info("PORTAL PROBE: after checkForPortalCreation the pool block is {} (player at {} {} {})", world.getBlock(x, y, z).getUnlocalizedName(), sp.getX(), sp.getY(), sp.getZ());
                var gb = world.getBlock(x - 1, y, z - 1);
                LOG.info("PORTAL PROBE: ring block {} class {} material {} grass? {} ground? {} sameAsBlocksGrass {}", gb.getUnlocalizedName(), gb.getClass().getName(), gb.getMaterial(),
                        gb.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.grass,
                        gb.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.ground, gb == legacyconnector.v1_7_10.net.minecraft.init.Blocks.grass);
                var grassOrDirt = portal.getClass().getDeclaredMethod("isGrassOrDirt", legacyconnector.v1_7_10.net.minecraft.world.World.class, int.class, int.class, int.class);
                var nature = portal.getClass().getDeclaredMethod("isNatureBlock", legacyconnector.v1_7_10.net.minecraft.world.World.class, int.class, int.class, int.class);
                grassOrDirt.setAccessible(true);
                nature.setAccessible(true);
                for (int dx = -1; dx <= 2; dx++) for (int dz = -1; dz <= 2; dz++) {
                    LOG.info("PORTAL PROBE: ({},{}) grassOrDirt={} nature(y+1)={} solid(y-1)={} mat(y+1)={}", dx, dz, grassOrDirt.invoke(portal, world, x + dx, y, z + dz),
                            nature.invoke(portal, world, x + dx, y + 1, z + dz), world.getBlock(x + dx, y - 1, z + dz).getMaterial().isSolid(),
                            world.getBlock(x + dx, y + 1, z + dz).getUnlocalizedName());
                    var below = world.getBlock(x + dx, y - 1, z + dz);
                    var at = world.getBlock(x + dx, y, z + dz);
                    LOG.info("PORTAL PROBE: ({},{}) below={} at={} water={}", dx, dz, below.getUnlocalizedName(), at.getUnlocalizedName(), at.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water);
                }
            } catch (Throwable t) {
                LOG.error("PORTAL PROBE failed", t);
            }
        });
    }

    /** Ids from a property; "namespace:all" stands for up to {@code perMod} of that mod's entries spread over its registry. */
    private static <T> List<ResourceLocation> expand(Flags property, net.minecraft.core.Registry<T> registry, int perMod, boolean legacyBlocksOnly) {
        List<ResourceLocation> out = new ArrayList<>();
        for (String part : property.get("").split(",")) {
            if (part.isEmpty()) continue;
            if (part.endsWith(":all")) {
                String ns = part.substring(0, part.length() - 4);
                List<ResourceLocation> all = new ArrayList<>();
                for (var e : inIdOrder(registry)) {
                    if (!e.getKey().location().getNamespace().equals(ns)) continue;
                    if (legacyBlocksOnly && !(e.getValue() instanceof LegacyBlockAdapter a0 && !a0.isFlattenedMember())) continue;
                    all.add(e.getKey().location());
                }
                int step = Math.max(1, all.size() / perMod);
                for (int i = 0, n = 0; i < all.size() && n < perMod; i += step, n++) out.add(all.get(i));
                LOG.info("Gallery entries of {}: {}", ns, all);
            } else {
                ResourceLocation id = ResourceLocation.tryParse(part);
                if (id != null && registry.containsKey(id)) out.add(id);
            }
        }
        return out;
    }

    private static List<ResourceLocation> idList(Flags property) {
        List<ResourceLocation> out = new ArrayList<>();
        for (String part : property.get("").split(",")) {
            if (part.isEmpty()) continue;
            ResourceLocation id = ResourceLocation.tryParse(part);
            if (id != null) out.add(id);
        }
        return out;
    }

    /**
     * Pictures for the README: legacy blocks next to modern ones in a small scene, the same blocks seen through Jade's tooltip,
     * legacy items in the inventory beside JEI, and legacy entities beside vanilla ones. SHOW / SHOWITEMS / SHOWENT give the ids.
     */
    private static void queueGalleryScenario() {
        List<ResourceLocation> blocks = expand(Flags.SHOT_BLOCKS, BuiltInRegistries.BLOCK, 4, true);
        List<ResourceLocation> items = expand(Flags.SHOT_ITEMS, BuiltInRegistries.ITEM, 6, false);
        List<ResourceLocation> entities = expand(Flags.SHOT_ENTITIES, BuiltInRegistries.ENTITY_TYPE, 8, false);
        String[] modern = {"minecraft:diamond_block", "minecraft:crafting_table", "minecraft:furnace", "minecraft:enchanting_table", "minecraft:bookshelf",
                "minecraft:beacon", "minecraft:lantern", "minecraft:oak_log", "minecraft:copper_block", "minecraft:amethyst_block", "minecraft:target", "minecraft:honey_block"};
        int y = 150;
        add(waitForWorld(), wait(40), command("gamemode creative"), command("time set 3000"), command("weather clear"), command("gamerule doDaylightCycle false"),
                command("gamerule doMobSpawning false"), command("tp @s 0 170 0"), waitForTerrain(150));
        add(run(mc -> {
            var c = mc.player.connection;
            c.sendCommand("fill -40 " + (y - 3) + " -14 40 " + (y + 8) + " 24 minecraft:air");
            c.sendCommand("fill -40 " + (y - 3) + " -14 40 " + (y - 2) + " 24 minecraft:dirt");
            c.sendCommand("fill -40 " + (y - 1) + " -14 40 " + (y - 1) + " 24 minecraft:grass_block");
            c.sendCommand("fill -16 " + (y - 1) + " 0 16 " + (y - 1) + " 2 minecraft:dirt_path");
            c.sendCommand("fill -16 " + (y - 1) + " 5 16 " + (y - 1) + " 7 minecraft:dirt_path");
            for (int i = 0; i < blocks.size() && i < 24; i++) {
                int x = -23 + (i % 12) * 4;
                c.sendCommand("setblock " + x + " " + y + " " + (i < 12 ? 1 : -1) + " " + blocks.get(i));
            }
            for (int i = 0; i < modern.length; i++) c.sendCommand("setblock " + (-22 + i * 4) + " " + y + " 6 " + modern[i]);
            c.sendCommand("setblock -12 " + y + " 10 minecraft:oak_leaves");
            c.sendCommand("fill -40 " + y + " 12 40 " + (y + 2) + " 12 minecraft:stone_bricks");
        }), wait(60));
        add(run(mc -> mc.player.connection.sendCommand("tp @s 0 " + (y + 7) + " -12")), wait(30), look(0f, 28f), hideGui(true), wait(40), shot("gallery_blocks"));
        // a close view of the first legacy blocks with Jade's tooltip: the crosshair on one of them
        if (!blocks.isEmpty()) {
            for (int k = 0; k < Math.min(3, blocks.size()); k++) {
                int idx = k * Math.max(1, blocks.size() / 3);
                int bx = -23 + (idx % 12) * 4;
                String name = "gallery_jade_" + k;
                add(hideGui(false), command("gamemode spectator"), run(mc -> mc.player.connection.sendCommand("tp @s " + bx + ".5 " + (y + 0.0) + " -2.5")), wait(40), look(0f, 15.6f), wait(60),
                        run(mc -> LOG.info("Gallery target of {}: {} (player at {})", name, mc.hitResult, mc.player.position())), wait(100), shot(name));
            }
        }
        if (!items.isEmpty()) {
            add(command("gamemode survival"), command("clear @s"));
            for (ResourceLocation id : items) add(command("give @s " + id + " 1"));
            add(hideGui(false), wait(20), run(mc -> mc.setScreen(new InventoryScreen(mc.player))), wait(30), shot("gallery_inventory"), run(mc -> mc.setScreen(null)));
        }
        if (!entities.isEmpty()) {
            add(command("gamemode spectator"), command("difficulty normal"), run(mc -> {
                var c = mc.player.connection;
                c.sendCommand("kill @e[type=!player,distance=..40]");
                c.sendCommand("fill -40 " + y + " 2 40 " + (y + 4) + " 4 minecraft:air");
                LOG.info("Gallery entities: {}", entities);
                for (int i = 0; i < entities.size() && i < 10; i++) c.sendCommand("summon " + entities.get(i) + " " + (-14 + i * 3) + " " + y + " 3 {NoAI:1b,PersistenceRequired:1b}");
                c.sendCommand("summon minecraft:cow 16 " + y + " 3 {NoAI:1b}");
                c.sendCommand("summon minecraft:villager 19 " + y + " 3 {NoAI:1b}");
                c.sendCommand("tp @s 2 " + (y + 4) + " -10");
            }), wait(60), look(0f, 14f), hideGui(true), wait(40), shot("gallery_entities"));
        }
        add(run(mc -> {
            flushShots();
            LOG.info("Screenshot test finished");
            mc.stop();
        }));
    }

    /** Summons the legacy entity types of the selected mods in rows on a platform, twelve per picture. */
    private static void queueEntityScenario() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent e) -> {
            if (e.getLevel().isClientSide() || e.getEntity() instanceof net.minecraft.world.entity.player.Player) return;
            var key = BuiltInRegistries.ENTITY_TYPE.getKey(e.getEntity().getType());
            if (!key.getNamespace().equals("minecraft")) LOG.info("Entity left the level: {} reason {} health {}", key, e.getEntity().getRemovalReason(),
                    e.getEntity() instanceof net.minecraft.world.entity.LivingEntity l ? l.getHealth() : -1);
        });
        String modsProp = Flags.SHOT_MODS.get("");
        int cap = intProp(Flags.SHOT_BLOCKS_PER_MOD, 24);
        Map<String, List<ResourceLocation>> byMod = new LinkedHashMap<>();
        for (var e : inIdOrder(BuiltInRegistries.ENTITY_TYPE)) {
            ResourceLocation id = e.getKey().location();
            if (id.getNamespace().equals("minecraft")) continue;
            if (!modsProp.isEmpty() && !java.util.Arrays.asList(modsProp.split(",")).contains(id.getNamespace())) continue;
            var list = byMod.computeIfAbsent(id.getNamespace(), k -> new ArrayList<>());
            if (list.size() < cap) list.add(id);
        }
        add(waitForWorld(), wait(40), command("gamemode creative"), command("difficulty normal"), command("time set noon"), command("gamerule doMobSpawning false"), command("tp @s 0 200 0"), waitForTerrain(100));
        for (var entry : byMod.entrySet()) {
            List<ResourceLocation> ids = entry.getValue();
            for (int start = 0, part = 0; start < ids.size(); start += 12, part++) {
                List<ResourceLocation> batch = ids.subList(start, Math.min(ids.size(), start + 12));
                String name = "entities_" + entry.getKey() + "_" + part;
                add(command("kill @e[type=!player]"), wait(10), run(mc -> {
                    var c = mc.player.connection;
                    BlockPos base = mc.player.blockPosition();
                    int x0 = base.getX() - 10, y = 150, z0 = base.getZ() + 10;
                    LOG.info("Entity showcase (rows of six, front row first): {}", batch);
                    c.sendCommand("fill " + (x0 - 3) + " " + (y - 1) + " " + (z0 - 3) + " " + (x0 + 26) + " " + (y + 8) + " " + (z0 + 12) + " minecraft:air");
                    c.sendCommand("fill " + (x0 - 3) + " " + (y - 1) + " " + (z0 - 3) + " " + (x0 + 26) + " " + (y - 1) + " " + (z0 + 12) + " minecraft:smooth_stone");
                    var server = mc.getSingleplayerServer();
                    if (server != null) {
                        final int fx0 = x0, fz0 = z0;
                        server.execute(() -> {
                            var level = server.overworld();
                            for (int i = 0; i < batch.size(); i++) {
                                double x = fx0 + (i % 6) * 4 + 0.5, z = fz0 + (i / 6) * 5 + 0.5;
                                try {
                                    var type = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.ENTITY_TYPE, batch.get(i));
                                    var e = type.create(level);
                                    if (e == null) {
                                        LOG.warn("Entity {} could not be created (null)", batch.get(i));
                                        continue;
                                    }
                                    e.moveTo(x, y, z, 0f, 0f);
                                    if (e instanceof net.minecraft.world.entity.Mob mob) {
                                        mob.setNoAi(true);
                                        mob.setPersistenceRequired();
                                    }
                                    if (!level.addFreshEntity(e)) LOG.warn("Entity {} was not added to the world", batch.get(i));
                                } catch (Throwable t) {
                                    LOG.warn("Entity {} failed to spawn: {}", batch.get(i), t.toString(), t);
                                }
                            }
                        });
                    }
                    c.sendCommand("tp @s " + (x0 + 10) + " " + (y + 4) + " " + (z0 - 9));
                }), wait(40), look(0f, 15f), run(mc -> {
                    var server = mc.getSingleplayerServer();
                    if (server == null) return;
                    server.execute(() -> {
                        var found = new java.util.TreeMap<String, String>();
                        for (var e : server.overworld().getAllEntities()) {
                            if (e instanceof net.minecraft.world.entity.player.Player) continue;
                            var key = BuiltInRegistries.ENTITY_TYPE.getKey(e.getType());
                            if (key.getNamespace().equals("minecraft")) continue;
                            found.put(key.toString(), String.format("%.0f,%.0f,%.0f%s", e.getX(), e.getY(), e.getZ(), e.isInvisible() ? " invisible" : ""));
                        }
                        LOG.info("Entity showcase alive: {}", found);
                    });
                }), wait(10), shot(name));
            }
        }
        add(run(mc -> {
            flushShots();
            LOG.info("Screenshot test finished");
            mc.stop();
        }));
    }

    /** Flies over the nearest village and takes pictures of it (legacy village components). */
    private static void queueVillageScenario() {
        add(waitForWorld(), wait(40), command("gamemode spectator"), command("time set noon"));
        int[] at = new int[2];
        add(run(mc -> {
            var server = mc.getSingleplayerServer();
            if (server == null) return;
            var level = server.overworld();
            var found = level.findNearestMapStructure(net.minecraft.tags.StructureTags.VILLAGE, level.getSharedSpawnPos(), 100, false);
            if (found != null) {
                at[0] = found.getX();
                at[1] = found.getZ();
                LOG.info("VILLAGE SHOT: village near {} {}", at[0], at[1]);
            }
        }), wait(20));
        add(run(mc -> mc.player.connection.sendCommand("tp @s " + at[0] + " 130 " + at[1])), wait(200), waitForTerrain(200),
                look(0f, 90f), wait(8), shot("village_down"),
                run(mc -> mc.player.connection.sendCommand("tp @s " + (at[0] - 40) + " 95 " + (at[1] - 40))), wait(120), waitForTerrain(100),
                look(-45f, 25f), wait(8), shot("village_oblique"),
                run(mc -> {
                    flushShots();
                    LOG.info("Screenshot test finished");
                    mc.stop();
                }));
    }

    /** Right-clicks each legacy block of the selected mods and records which screen opens (custom GUIs). */
    private static void queueGuiScenario() {
        String modsProp = Flags.SHOT_MODS.get("");
        String metasProp = Flags.SHOT_METAS.get("0");
        int cap = intProp(Flags.SHOT_BLOCKS_PER_MOD, 24);
        Map<String, Integer> perMod = new LinkedHashMap<>();
        // (block, metadata) pairs: metadata from the property, or "variants" = the block item's registered subtypes
        List<Object[]> targets = new ArrayList<>();
        for (var e : inIdOrder(BuiltInRegistries.BLOCK)) {
            if (!(e.getValue() instanceof LegacyBlockAdapter adapter) || adapter.isFlattenedMember()) continue;
            ResourceLocation id = e.getKey().location();
            if (!modsProp.isEmpty() && !java.util.Arrays.asList(modsProp.split(",")).contains(id.getNamespace())) continue;
            var only = idList(Flags.SHOT_BLOCKS);
            if (!only.isEmpty() && !only.contains(id)) continue;
            if (perMod.merge(id.getNamespace(), 1, Integer::sum) > cap) continue;
            java.util.TreeSet<Integer> metas = new java.util.TreeSet<>();
            if (metasProp.equals("variants")) {
                metas.add(0);
                try {
                    var item = org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.fromBlock((legacyconnector.v1_7_10.net.minecraft.block.Block) adapter.legacy());
                    if (item != null) for (int m : item.mcc$variants.keySet()) if (m >= 0 && m < 16) metas.add(m);
                } catch (RuntimeException | LinkageError ex) {
                    // metadata 0 only
                }
            } else {
                for (String m : metasProp.split(",")) metas.add(Integer.parseInt(m.trim()));
            }
            for (int m : metas) targets.add(new Object[] {id, m});
        }
        add(waitForWorld(), wait(40), command("gamemode creative"), command("time set noon"), command("tp @s 0 150 0"), waitForTerrain(100));
        for (Object[] target : targets) {
            ResourceLocation id = (ResourceLocation) target[0];
            int meta = (Integer) target[1];
            String state = id + "[meta=" + meta + "]";
            add(run(mc -> {
                var c = mc.player.connection;
                BlockPos at = mc.player.blockPosition();
                int x = at.getX() + 2, y = at.getY(), z = at.getZ();
                c.sendCommand("setblock " + x + " " + y + " " + z + " minecraft:air");
                c.sendCommand("setblock " + x + " " + y + " " + z + " " + state);
            }), wait(20), run(mc -> {
                BlockPos at = mc.player.blockPosition().offset(2, 0, 0);
                if (mc.level.getBlockEntity(at) instanceof org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockEntity lbe) {
                    var te = lbe.legacy();
                    LOG.info("GUI TEST: {} client state {} tile entity {}", state, mc.level.getBlockState(at), te == null ? null : te.getClass().getName());
                }
                var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(at), net.minecraft.core.Direction.UP, at, false);
                var result = mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
                LOG.info("GUI TEST: {} use result {}", state, result);
            }), wait(12), run(mc -> {
                var screen = mc.screen;
                if (screen != null) {
                    LOG.info("GUI TEST: {} opened {}", state, screen.getClass().getName());
                    if (screen instanceof LegacyContainerScreen lcs && lcs.legacy() != null) {
                        var g = lcs.legacy();
                        LOG.info("GUI TEST: {} legacy gui {} size {}x{} slots {} screen {}x{}", state, g.getClass().getName(), g.mcc$xSize(), g.mcc$ySize(),
                                g.inventorySlots.inventorySlots.size(), lcs.width, lcs.height);
                    }
                    mc.gui.getChat().clearMessages(false);
                } else {
                    LOG.info("GUI TEST: {} opened no screen", state);
                }
            }), wait(4), run(mc -> {
                if (mc.screen != null) {
                    mc.gui.getChat().clearMessages(false);
                    shotNow(mc, "gui_" + id.getNamespace() + "_" + id.getPath().replace('/', '_') + "_m" + meta);
                    mc.setScreen(null);
                }
            }), wait(2));
        }
        add(run(mc -> {
            flushShots();
            LOG.info("Screenshot test finished");
            mc.stop();
        }));
    }

    /**
     * Twilight Forest style portal: a 2x2 pool in a ring of grass, a diamond thrown in, a player standing next to it.
     * Logs the dimension the player ends up in and the blocks of the pool.
     */
    private static void queuePortalScenario() {
        add(run(mc -> {
            var c = mc.player.connection;
            int x = 40, y = 150, z = 40;
            c.sendCommand("gamemode survival");
            c.sendCommand("forceload add " + (x - 8) + " " + (z - 8) + " " + (x + 8) + " " + (z + 8));
            // ground: grass over dirt; the pool is a 2x2 of water sunk into the grass (dirt below, grass all around)
            c.sendCommand("fill " + (x - 6) + " " + (y - 4) + " " + (z - 6) + " " + (x + 8) + " " + (y + 6) + " " + (z + 8) + " minecraft:air");
            c.sendCommand("fill " + (x - 6) + " " + (y - 4) + " " + (z - 6) + " " + (x + 8) + " " + (y - 3) + " " + (z + 8) + " minecraft:dirt");
            c.sendCommand("fill " + (x - 6) + " " + (y - 2) + " " + (z - 6) + " " + (x + 8) + " " + (y - 2) + " " + (z + 8) + " minecraft:grass_block");
            c.sendCommand("fill " + x + " " + (y - 2) + " " + z + " " + (x + 1) + " " + (y - 2) + " " + (z + 1) + " minecraft:water");
            // the shore plants on top of the ring
            c.sendCommand("fill " + (x - 1) + " " + (y - 1) + " " + (z - 1) + " " + (x + 2) + " " + (y - 1) + " " + (z + 2) + " minecraft:poppy");
            c.sendCommand("fill " + x + " " + (y - 1) + " " + z + " " + (x + 1) + " " + (y - 1) + " " + (z + 1) + " minecraft:air");
            c.sendCommand("tp @s " + (x - 4) + " " + y + " " + (z + 1));
        }), wait(60), run(mc -> {
            int x = 40, y = 150, z = 40;
            mc.player.connection.sendCommand("summon minecraft:item " + (x + 1) + " " + (y + 1) + " " + (z + 1) + " {PickupDelay:32767,Item:{id:\"minecraft:diamond\",count:1}}");
        }), wait(120), shot("portal_created"), run(WorldScreenshotTest::probePortal), wait(30), run(mc -> {
            int x = 40, y = 150, z = 40;
            for (int dx = 0; dx < 2; dx++) for (int dz = 0; dz < 2; dz++)
                LOG.info("PORTAL TEST: pool block {} is {}", dx + "," + dz, mc.level.getBlockState(new BlockPos(x + dx, y - 2, z + dz)).getBlock());
            mc.player.connection.sendCommand("tp @s " + x + " " + (y - 2) + " " + z);
        }), wait(100), shot("portal_enter"), run(mc -> {
            LOG.info("PORTAL TEST: player dimension {}", mc.level.dimension().location());
            flushShots();
            LOG.info("Screenshot test finished");
            mc.stop();
        }));
    }

    /** A stone platform in front of the player with the blocks in rows of six, two blocks apart. */
    /** Item shots show the items in an opened double chest (54 slots), high above the showcases. */
    static final int CHEST_SLOTS = 54, CHEST_X = 0, CHEST_Y = 230, CHEST_Z = 0;

    /**
     * A double chest facing north at ({@code CHEST_X}, {@code CHEST_Y}, {@code CHEST_Z}) and the block east of it (facing north, the "left" half
     * connects east), filled with one of each item: the first 27 in the east half (type=right, the upper rows of the chest screen), the rest in the west half.
     */
    private static void fillDoubleChest(Minecraft mc, List<ResourceLocation> ids) {
        LOG.info("Chest items: {}", ids);
        // the creative tab's stack of each item, as for the armor stands (a bare one of an item built from stack data shows nothing or a missing model)
        Map<net.minecraft.world.item.Item, net.minecraft.world.item.ItemStack> listed = tabStacks(mc);
        List<net.minecraft.world.item.ItemStack> stacks = new ArrayList<>();
        for (ResourceLocation id : ids) {
            var item = BuiltInRegistries.ITEM.get(id);
            stacks.add(listed.getOrDefault(item, new net.minecraft.world.item.ItemStack(item)));
        }
        fillDoubleChestWith(mc, stacks);
    }

    /** A double chest with these client-side stacks, one per slot. */
    static void fillDoubleChestWith(Minecraft mc, List<net.minecraft.world.item.ItemStack> stacks) {
        int x = CHEST_X, y = CHEST_Y, z = CHEST_Z;
        net.minecraft.core.RegistryAccess clientRegs = mc.level.registryAccess();
        var server = mc.getSingleplayerServer();
        var dimension = mc.player.level().dimension();
        if (server == null) return;
        server.execute(() -> {
            var level = server.getLevel(dimension);
            if (level == null) return;
            // the chest and its contents in one step: sent as commands, the chest often came after the items
            var commands = server.createCommandSourceStack().withLevel(level).withSuppressedOutput();
            for (String command : List.of("fill " + (x - 3) + " " + y + " " + (z - 4) + " " + (x + 4) + " " + (y + 3) + " " + (z + 2) + " minecraft:air",
                    "fill " + (x - 3) + " " + (y - 1) + " " + (z - 4) + " " + (x + 4) + " " + (y - 1) + " " + (z + 2) + " minecraft:smooth_stone",
                    "setblock " + x + " " + y + " " + z + " minecraft:chest[facing=north,type=left]",
                    "setblock " + (x + 1) + " " + y + " " + z + " minecraft:chest[facing=north,type=right]")) {
                server.getCommands().performPrefixedCommand(commands, command);
            }
            for (int i = 0; i < stacks.size(); i++) {
                var stack = toServer(clientRegs, server, stacks.get(i));
                if (level.getBlockEntity(new BlockPos(x + 1 - i / 27, y, z)) instanceof net.minecraft.world.Container chest) chest.setItem(i % 27, stack);
            }
        });
    }

    /**
     * Armor stand shots: a row of stands wearing a mod's armor and holding its tools, weapons and shields, seen from the front with the GUI hidden. The
     * chest shots only show inventory icons; this shows the armor layers and the third-person (held) item models. East of the item chest.
     */
    static final int STANDS_X = 40, STANDS_Y = 230, STANDS_Z = 0;

    /** Where an item goes on a stand; {@code NONE} items are not shown. */
    enum StandSlot { HEAD, CHEST, LEGS, FEET, MAIN_HAND, OFF_HAND, NONE }

    private static final StandSlot[] ARMOR_SLOTS = {StandSlot.HEAD, StandSlot.CHEST, StandSlot.LEGS, StandSlot.FEET};

    /**
     * The stands of one mod, at most {@code max}: each piece of armor goes on the first stand whose slot is still free (sets registered helmet to boots end up
     * on one stand), main-hand and off-hand items one per stand in order. Each stand is {@code [head, chest, legs, feet, main hand, off hand]}, null = empty.
     */
    static <T> List<List<T>> planStands(List<T> items, java.util.function.Function<T, StandSlot> slotOf, int max) {
        List<List<T>> stands = new ArrayList<>();
        int[] nextHand = new int[2];
        for (T item : items) {
            StandSlot slot = slotOf.apply(item);
            if (slot == null || slot == StandSlot.NONE) continue;
            int index = slot.ordinal();
            int from = slot == StandSlot.MAIN_HAND ? nextHand[0] : slot == StandSlot.OFF_HAND ? nextHand[1] : 0;
            int at = -1;
            for (int i = from; i < max; i++) {
                if (i >= stands.size() || stands.get(i).get(index) == null) {
                    at = i;
                    break;
                }
            }
            if (at < 0) continue;
            while (stands.size() <= at) stands.add(new ArrayList<>(java.util.Collections.nCopies(6, (T) null)));
            stands.get(at).set(index, item);
            if (slot == StandSlot.MAIN_HAND) nextHand[0] = at + 1;
            if (slot == StandSlot.OFF_HAND) nextHand[1] = at + 1;
        }
        return stands;
    }

    /** Where a stand shows {@code item}: its armor slot, a hand for tools, weapons and shields (block items and anything else: NONE). */
    private static StandSlot standSlot(net.minecraft.world.item.Item item) {
        return standSlot(new net.minecraft.world.item.ItemStack(item));
    }

    static StandSlot standSlot(net.minecraft.world.item.ItemStack stack) {
        var item = stack.getItem();
        try {
            net.minecraft.world.entity.EquipmentSlot slot = stack.getEquipmentSlot();
            if (slot == null) {
                var equipable = net.minecraft.world.item.Equipable.get(stack);
                if (equipable != null) slot = equipable.getEquipmentSlot();
            }
            if (slot != null && slot.getType() == net.minecraft.world.entity.EquipmentSlot.Type.HUMANOID_ARMOR) {
                return switch (slot) {
                    case HEAD -> StandSlot.HEAD;
                    case CHEST -> StandSlot.CHEST;
                    case LEGS -> StandSlot.LEGS;
                    default -> StandSlot.FEET;
                };
            }
            if (item instanceof net.minecraft.world.item.BlockItem) return StandSlot.NONE;
            if (item instanceof net.minecraft.world.item.ShieldItem || slot == net.minecraft.world.entity.EquipmentSlot.OFFHAND) return StandSlot.OFF_HAND;
            if (item instanceof net.minecraft.world.item.TieredItem || item instanceof net.minecraft.world.item.ProjectileWeaponItem
                    || item instanceof net.minecraft.world.item.TridentItem || item instanceof net.minecraft.world.item.MaceItem
                    || slot == null && stack.isDamageableItem()) return StandSlot.MAIN_HAND;
        } catch (RuntimeException | LinkageError e) {
            LOG.info("Armor stand shot: {} not shown: {}", BuiltInRegistries.ITEM.getKey(item), e.toString());
        }
        return StandSlot.NONE;
    }

    /** One armor stand shot per mod of {@code mods} that has armor or held items ({@code max} stands; 0 leaves them out). */
    private static void queueStands(java.util.Set<String> mods, int max) {
        if (max <= 0 || mods.isEmpty()) return;
        Map<String, List<net.minecraft.world.item.Item>> byMod = new LinkedHashMap<>();
        for (var e : inIdOrder(BuiltInRegistries.ITEM)) {
            String ns = e.getKey().location().getNamespace();
            if (mods.contains(ns)) byMod.computeIfAbsent(ns, k -> new ArrayList<>()).add(e.getValue());
        }
        int shots = 0;
        for (var entry : byMod.entrySet()) {
            List<List<net.minecraft.world.item.Item>> stands = planStands(entry.getValue(), WorldScreenshotTest::standSlot, max);
            if (stands.isEmpty()) continue;
            shots++;
            String mod = entry.getKey();
            double eyeX = STANDS_X + 0.5 + (stands.size() - 1) * 0.75;
            // 7 blocks back: beyond the reach in which the crosshair targets a stand (Jade and the like draw its name over the shot)
            add(command("gamemode creative"), command("clear @s"), command("tp @s " + eyeX + " " + STANDS_Y + " " + (STANDS_Z - 7) + ".5 0 10"), wait(20),
                    run(mc -> {
                        LOG.info("Armor stands of {}: {}", mod, stands.stream().map(s -> s.stream().map(it -> it == null ? "-" : BuiltInRegistries.ITEM.getKey(it).getPath()).toList()).toList());
                        dressStands(mc, stands.size());
                    }), wait(20), run(mc -> {
                        // the stack a creative tab lists for each item, not a bare one
                        var listed = tabStacks(mc);
                        List<List<net.minecraft.world.item.ItemStack>> stacks = new ArrayList<>();
                        for (var stand : stands) {
                            List<net.minecraft.world.item.ItemStack> row = new ArrayList<>();
                            for (var item : stand) row.add(item == null ? null : listed.getOrDefault(item, new net.minecraft.world.item.ItemStack(item)));
                            stacks.add(row);
                        }
                        equipStands(mc, stacks);
                    }), wait(10), hideGui(true), settle(10, 2, 200),
                    shot("stands_" + mod), hideGui(false));
        }
        LOG.info("Armor stand shots: {} of {} mod(s) have armor, tools or weapons to show", shots, byMod.size());
    }

    /** A floor and {@code count} stands (see {@link #planStands}), 1.5 blocks apart, facing the camera; earlier stands are removed. */
    static void dressStands(Minecraft mc, int count) {
        var conn = mc.player.connection;
        int x = STANDS_X, y = STANDS_Y, z = STANDS_Z;
        conn.sendCommand("kill @e[type=minecraft:armor_stand,x=" + (x - 3) + ",y=" + (y - 1) + ",z=" + (z - 3) + ",dx=16,dy=5,dz=6]");
        conn.sendCommand("fill " + (x - 3) + " " + y + " " + (z - 6) + " " + (x + 12) + " " + (y + 3) + " " + (z + 3) + " minecraft:air");
        conn.sendCommand("fill " + (x - 3) + " " + (y - 1) + " " + (z - 6) + " " + (x + 12) + " " + (y - 1) + " " + (z + 3) + " minecraft:smooth_stone");
        for (int i = 0; i < count; i++) {
            String command = "summon minecraft:armor_stand " + (x + 0.5 + i * 1.5) + " " + y + " " + (z + 0.5)
                    + " {ShowArms:1b,NoBasePlate:1b,NoGravity:1b,Invulnerable:1b,Rotation:[180f,0f],Pose:{RightArm:[-30f,0f,0f],LeftArm:[-30f,0f,0f]}}";
            conn.sendCommand(command);
        }
    }

    /**
     * Puts the items on the stands {@link #dressStands} summoned, on the server thread: stacks as a creative tab lists them, not bare ones. Items
     * built from data on the stack (a tool of materials, a filled tank) render as nothing or a missing model without it, as no player ever holds them.
     */
    static void equipStands(Minecraft mc, List<List<net.minecraft.world.item.ItemStack>> stands) {
        var server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        net.minecraft.core.RegistryAccess clientRegs = mc.level.registryAccess();
        var slots = new net.minecraft.world.entity.EquipmentSlot[] {net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                net.minecraft.world.entity.EquipmentSlot.OFFHAND};
        var dimension = mc.player.level().dimension();
        server.execute(() -> {
            var level = server.getLevel(dimension);
            if (level == null) return;
            var box = new net.minecraft.world.phys.AABB(STANDS_X - 3, STANDS_Y - 1, STANDS_Z - 3, STANDS_X + 13, STANDS_Y + 4, STANDS_Z + 3);
            List<net.minecraft.world.entity.decoration.ArmorStand> found = new ArrayList<>(level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ArmorStand.class, box));
            found.sort(java.util.Comparator.comparingDouble(net.minecraft.world.entity.Entity::getX));
            for (int i = 0; i < Math.min(found.size(), stands.size()); i++) {
                var s = stands.get(i);
                for (int k = 0; k < slots.length; k++) {
                    if (s.get(k) != null) found.get(i).setItemSlot(slots[k], toServer(clientRegs, server, s.get(k)));
                }
            }
        });
    }

    /**
     * One of a creative tab stack, rebound to the integrated server's registries. The client's tabs hold the client's holders (banner patterns,
     * enchantments...: another registry instance with the same keys); a game moves such a stack to the server through the creative slot packet, which
     * encodes it with the client's registries and decodes it with the server's. Put into a server container directly, a client holder made the
     * next container packet fail ("Can't find id for ... minecraft:banner_pattern / minecraft:cross") and dropped the player. Same round trip here.
     */
    static net.minecraft.world.item.ItemStack toServer(net.minecraft.core.RegistryAccess clientRegs, net.minecraft.server.MinecraftServer server,
            net.minecraft.world.item.ItemStack stack) {
        var one = stack.copyWithCount(1);
        try {
            var tag = one.save(clientRegs);
            return net.minecraft.world.item.ItemStack.parse(server.registryAccess(), tag).orElse(new net.minecraft.world.item.ItemStack(one.getItem()));
        } catch (RuntimeException e) {
            LOG.warn("Item {} could not be moved to the server's registries ({}): a bare stack is used", BuiltInRegistries.ITEM.getKey(one.getItem()), e.toString());
            return new net.minecraft.world.item.ItemStack(one.getItem());
        }
    }

    /** The first stack each item has in the creative tabs (built for this world first). */
    private static Map<net.minecraft.world.item.Item, net.minecraft.world.item.ItemStack> tabStacks(Minecraft mc) {
        Map<net.minecraft.world.item.Item, net.minecraft.world.item.ItemStack> out = new java.util.HashMap<>();
        try {
            net.minecraft.world.item.CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), true, mc.level.registryAccess());
            for (var tab : net.minecraft.world.item.CreativeModeTabs.allTabs()) for (var stack : tab.getDisplayItems()) out.putIfAbsent(stack.getItem(), stack);
        } catch (RuntimeException | LinkageError e) {
            LOG.info("Creative tab stacks for the armor stands: {}", e.toString());
        }
        return out;
    }

    /** Opens the double chest of {@link #fillDoubleChest} as a player's right click on its front does. */
    static void openDoubleChest(Minecraft mc) {
        if (mc.player == null || mc.gameMode == null) return;
        BlockPos pos = new BlockPos(CHEST_X, CHEST_Y, CHEST_Z);
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0, 0, -0.5), net.minecraft.core.Direction.NORTH, pos, false);
        mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit);
    }

    private static void buildShowcase(Minecraft mc, List<ResourceLocation> ids) {
        BlockPos base = mc.player.blockPosition();
        int x0 = base.getX() - 6;
        int y = 150;
        int z0 = base.getZ() + 8;
        var conn = mc.player.connection;
        LOG.info("Showcase blocks (rows of six, front row first): {}", ids);
        for (ResourceLocation id : ids) {
            try {
                var b = org.kylebeep.legacyconnector.core.host.HostRegistries.get(BuiltInRegistries.BLOCK, id);
                if (b instanceof LegacyBlockAdapter adapter && adapter.legacy() instanceof legacyconnector.v1_7_10.net.minecraft.block.Block lb) {
                    int rt = lb.getRenderType();
                    var access = legacyconnector.v1_7_10.net.minecraft.world.World.mcc$wrap(mc.level);
                    LOG.info("Showcase {}: tinted={} colorMultiplier={} renderColor={}", id, org.kylebeep.legacyconnector.v1_7_10.Assets1710.tinted(lb),
                            Integer.toHexString(lb.colorMultiplier(access, 0, 150, 0)), Integer.toHexString(lb.getRenderColor(0)));
                    for (int side = 0; side < 6; side += 5) {
                        var icon = lb.getIcon(side, 0);
                        LOG.info("Showcase {}: icon(side {}, meta 0) = {}", id, side, icon == null ? "null" : icon.getIconName());
                    }
                    LOG.info("Showcase {}: render type {}, handler {}, shape {}", id, rt,
                            legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$blockHandler(rt), b.defaultBlockState().getRenderShape());
                }
            } catch (RuntimeException | LinkageError e) {
                LOG.info("Showcase {}: {}", id, e.toString());
            }
        }
        placed.clear();
        List<Map.Entry<BlockPos, net.minecraft.world.level.block.Block>> spots = new ArrayList<>();
        for (int i = 0; i < ids.size(); i++) {
            int x = x0 + (i % 6) * 2;
            int z = z0 + (i / 6) * 3;
            spots.add(Map.entry(new BlockPos(x, y, z), BuiltInRegistries.BLOCK.get(ids.get(i))));
        }
        placed.addAll(spots);
        var server = mc.getSingleplayerServer();
        if (server != null) {
            java.util.UUID who = mc.player.getUUID();
            int fx0 = x0, fz0 = z0;
            server.execute(() -> placeAsPlayer(server, who, fx0, y, fz0, spots));
        } else {
            conn.sendCommand("fill " + (x0 - 2) + " " + (y - 1) + " " + (z0 - 2) + " " + (x0 + 14) + " " + (y + 5) + " " + (z0 + 6) + " minecraft:air");
            conn.sendCommand("fill " + (x0 - 2) + " " + (y - 1) + " " + (z0 - 2) + " " + (x0 + 14) + " " + (y - 1) + " " + (z0 + 6) + " minecraft:smooth_stone");
            for (var spot : spots) {
                var p = spot.getKey();
                conn.sendCommand("setblock " + p.getX() + " " + p.getY() + " " + p.getZ() + " " + BuiltInRegistries.BLOCK.getKey(spot.getValue()));
            }
        }
        conn.sendCommand("tp @s " + (x0 + 5) + " " + (y + 3) + " " + (z0 - 6));
        cameraTarget = new net.minecraft.world.phys.Vec3(x0 + 5 + 0.5, y + 3, z0 - 6 + 0.5);
    }

    /**
     * Places a showcase the way a player's hand would, in one server task so nothing ticks in between: clears the platform, sets each block (a
     * waterloggable one dry: a block that never calls registerDefaultState keeps waterlogged=true, whose water flooded the platform; a player's placement
     * asks the fluid at the spot), then calls the block's setPlacedBy with the player and the block's item, as a placed block gets it (multiblocks join
     * their network, owned blocks record their owner there; a command placement skips it). Then it runs the tasks the placements queued on the server
     * (bounded), so the blocks first tick on what those tasks set up, as in play, also on a server that runs behind.
     */
    private static void placeAsPlayer(net.minecraft.server.MinecraftServer server, java.util.UUID who, int x0, int y, int z0,
            List<Map.Entry<BlockPos, net.minecraft.world.level.block.Block>> spots) {
        var level = server.overworld();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        var floor = net.minecraft.world.level.block.Blocks.SMOOTH_STONE.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(x0 - 2, y - 1, z0 - 2, x0 + 14, y + 5, z0 + 6)) {
            level.setBlock(p, p.getY() == y - 1 ? floor : air, net.minecraft.world.level.block.Block.UPDATE_ALL);
        }
        var player = server.getPlayerList().getPlayer(who);
        var waterlogged = net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED;
        for (var spot : spots) {
            BlockPos pos = spot.getKey();
            var block = spot.getValue();
            var state = block.defaultBlockState();
            if (state.hasProperty(waterlogged)) state = state.setValue(waterlogged, false);
            try {
                level.setBlock(pos, state, net.minecraft.world.level.block.Block.UPDATE_ALL);
                var now = level.getBlockState(pos);
                if (now.getBlock() == block) block.setPlacedBy(level, pos, now, player, new net.minecraft.world.item.ItemStack(block.asItem()));
            } catch (RuntimeException | LinkageError e) {
                LOG.warn("Showcase {}: placing it as a player failed: {}", BuiltInRegistries.BLOCK.getKey(block), e.toString(), e);
            }
        }
        int ran = 0;
        while (ran < 10_000 && server.getPendingTasksCount() > 0 && server.pollTask()) ran++;
        if (ran > 0) LOG.info("Showcase: ran {} server tasks the placements queued", ran);
    }

    /**
     * Creating a world with data packs the game cannot vouch for (the generated legacy world types) shows the
     * "Experimental Settings" warning, a backup/optimise prompt can follow: confirm them like a player pressing Proceed.
     */
    private static void confirmWarnings(Minecraft mc) {
        var screen = mc.screen;
        if (screen == null) return;
        if (!asksAboutTheWorld(screen.getClass(), screen.getTitle())) return;
        net.minecraft.client.gui.components.Button chosen = null;
        for (var child : screen.children()) {
            if (!(child instanceof net.minecraft.client.gui.components.Button button)) continue;
            String key = button.getMessage().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc ? tc.getKey() : "";
            if (key.equals("gui.proceed") || key.equals("gui.yes") || key.contains("experimental") && key.contains("yes")) {
                chosen = button;
                break;
            }
            if (chosen == null) chosen = button;
        }
        if (chosen != null && warned++ % 10 == 0) {
            LOG.info("Confirming the '{}' prompt with '{}'", screen.getClass().getSimpleName(), chosen.getMessage().getString());
        }
        if (chosen != null && chosen.active) chosen.onPress();
    }

    /** The game's own questions on the way into a world. A mod's question, or one a scene opened, waits for the scene's answer. */
    static boolean asksAboutTheWorld(Class<?> screen, net.minecraft.network.chat.Component title) {
        if (screen == net.minecraft.client.gui.screens.BackupConfirmScreen.class
                || screen == net.minecraft.client.gui.screens.worldselection.ConfirmExperimentalFeaturesScreen.class) return true;
        String key = title.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents tc ? tc.getKey() : "";
        return screen == net.minecraft.client.gui.screens.ConfirmScreen.class
                && (key.startsWith("selectWorld.warning.") || key.equals("dataPack.validation.failed") || key.startsWith("multiplayer.texturePrompt.failure."));
    }

    private static int warned;

    static void shotNow(Minecraft mc, String name) {
        mc.gui.getChat().clearMessages(false);
        try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
            image.writeToFile(new File(dir, name + ".png"));
        } catch (Exception e) {
            LOG.error("Screenshot {} failed", name, e);
        }
    }

    /** Client ticks with loading done and another screen than the title screen open, before the test starts. */
    private static int waitingTicks;

    private static void onTick() {
        if (!started) {
            waitOnForeignScreen();
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        // (an interactive control session opens the pause screen on purpose)
        if (mc.screen instanceof net.minecraft.client.gui.screens.PauseScreen && !"control".equals(Flags.SHOT_SCENARIO.get())) mc.setScreen(null);
        confirmWarnings(mc);
        if (mc.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen && !switchingServer) {
            LOG.error("The game disconnected during the screenshot test: {}", mc.screen.getNarrationMessage().getString());
            shotNow(mc, "disconnected");
            mc.stop();
            return;
        }
        if (++ticks > WATCHDOG_TICKS && !Flags.SHOT_SCENARIO.get("").startsWith("control") && !"machines".equals(Flags.SHOT_SCENARIO.get(""))
                && !"every".equals(Flags.SHOT_SCENARIO.get(""))) {
            LOG.error("Screenshot test timed out");
            mc.stop();
            return;
        }
        // Never act under a loading overlay: a player cannot click through one, and a world created while a resource reload
        // runs never finishes loading (Minecraft.doWorldLoad ticks without running the reload's render-thread tasks).
        if (mc.getOverlay() != null) return;
        Action a = QUEUE.peek();
        if (a == null) return;
        try {
            if (a.tick(mc)) QUEUE.poll();
        } catch (RuntimeException e) {
            LOG.error("Screenshot step failed", e);
            QUEUE.poll();
        }
    }
}
