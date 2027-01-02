package org.kylebeep.legacyconnector.v1_7_10.client;

import com.mojang.blaze3d.platform.NativeImage;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.util.Arrays;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Development remote control of a running (headless) client: command files {@code <dir>/in/<id>.cmd} are executed one
 * per tick and answered in {@code <dir>/out/<id>.txt}; screenshots go to {@code <dir>/out/<name>.png}. Lets a developer
 * drive one long-lived game (run commands, open GUIs, move the mouse, click, press keys, look at screenshots) without
 * restarting it. Enabled by the {@code control} screenshot scenario; see tools/dev/session.sh.
 *
 * <pre>
 * cmd &lt;slash command&gt;   shot &lt;name&gt;   wait &lt;ticks&gt;   look &lt;yaw&gt; &lt;pitch&gt;   use   forcekey &lt;lwjgl code&gt; [on|off]   useat &lt;x&gt; &lt;y&gt; &lt;z&gt;   mouse &lt;x&gt; &lt;y&gt;   click &lt;x&gt; &lt;y&gt; [button]
 * key &lt;glfw code&gt;   type &lt;text&gt;   close   title   info   quit        (x, y are GUI-scaled coordinates)
 * newworld [type [name]]   (leave the world and create a new one through the create-world screen; answers "world ready" once the player is in it)
 * button &lt;0|1|2&gt; [ticks]   (a mouse button through the game's mouse handler, input events included)
 * drive &lt;modid&gt; [minutes] [screens]   (the automatic driver: everything the mod registers is used and its screens gone through; docs/wiki/Diagnostics.md)
 * survey entities|blocks [mods=a,b] [only=ns:id] [skip=ns:id] [known=STATUS@ns:id] [max=n]   (every type of the mods drawn and compared: RemoteControlSurvey)
 * player safe|mortal|falls|real   (whether the test player takes no harm and hovers where there is no ground: ServerPlayerScript)
 * js &lt;JavaScript&gt;   (the rest of the file, several lines allowed; see DevScript)
 * walk forward|back|left|right [ticks] [sprint]   jump [ticks]   sneak [ticks]   attack [ticks]   slot &lt;0-8&gt;   (play like a player)
 * </pre>
 */
public final class RemoteControl implements java.util.function.Consumer<Minecraft> {
    private final File in;
    private final File out;
    private String current;      // id of the command in progress
    private int waitTicks;
    private RemoteControlSurvey survey;
    private org.kylebeep.legacyconnector.core.drive.ClientDrive drive;
    private String pendingShot;
    private int shotDelay;

    public RemoteControl(File dir) {
        this.in = new File(dir, "in");
        this.out = new File(dir, "out");
        in.mkdirs();
        out.mkdirs();
        org.kylebeep.legacyconnector.core.ServerPlayerScript.register();
    }

    @Override
    public void accept(Minecraft mc) {
        tick(mc);
    }

    /** Called every client tick. */
    public void tick(Minecraft mc) {
        if (connecting) {
            // after "connect": in the server's world (a remote level), or the server refused / the time ran out
            if (mc.level != null && mc.player != null && mc.getSingleplayerServer() == null && mc.getConnection() != null) {
                if (++connectTicks > 60) {
                    connecting = false;
                    WorldScreenshotTest.switchingServer = false;
                    finish("connected " + connectAddress);
                }
            } else if (mc.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen screen) {
                connecting = false;
                WorldScreenshotTest.switchingServer = false;
                String reason = screen.getTitle().getString();
                mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
                finish("connect failed: " + reason);
            } else if (++connectWaited > 20 * 60) {
                connecting = false;
                WorldScreenshotTest.switchingServer = false;
                finish("connect failed: not in the server's world after 60 s");
            }
            return;
        }
        if (newWorld != null) {
            // after "newworld": the create-world screen is driven, then the player is in the new world
            if (!newWorldCreated) {
                newWorldCreated = newWorld.test(mc);
            } else if (mc.getSingleplayerServer() != null && newWorldEntered.test(mc)) {
                newWorld = null;
                finish("world ready");
                return;
            }
            if (++newWorldWaited > 20 * 300) {
                newWorld = null;
                finish("error: no new world after 300 s (screen: " + (mc.screen == null ? "none" : mc.screen.getClass().getName()) + ")");
            }
            return;
        }
        if (reloading) {
            // after "reload": the world is open again and the player is in it
            if (mc.level != null && mc.player != null && ++reloadTicks > 60) {
                reloading = false;
                System.clearProperty("fml.queryResult");
                finish("reloaded");
            }
            return;
        }
        if (survey != null) {
            // after "survey": one type after the other until all are done
            String done;
            try {
                done = survey.tick(mc);
            } catch (RuntimeException e) {
                done = "error: " + e;
            }
            if (done != null) {
                survey = null;
                finish(done);
            }
            return;
        }
        if (drive != null) {
            String done;
            try {
                done = drive.tick(mc);
            } catch (RuntimeException e) {
                done = "error: " + e;
            }
            if (done != null) {
                drive = null;
                finish(done);
            }
            return;
        }
        if (current != null) {
            if (pendingShot != null) {
                if (--shotDelay > 0) return;
                try (NativeImage image = Screenshot.takeScreenshot(mc.getMainRenderTarget())) {
                    image.writeToFile(new File(out, pendingShot + ".png"));
                    finish("saved " + new File(out, pendingShot + ".png").getName());
                } catch (Exception e) {
                    finish("screenshot failed: " + e);
                }
                pendingShot = null;
                return;
            }
            // keys stay held for the whole command, whatever released them in between (mod key bindings did not stay down)
            for (var key : held) key.setDown(true);
            if (--waitTicks > 0) return;
            finish(later != null ? later : "ok");
            later = null;
            return;
        }
        File[] files = in.listFiles((d, n) -> n.endsWith(".cmd"));
        if (files == null || files.length == 0) return;
        Arrays.sort(files);
        File f = files[0];
        String line;
        try {
            line = Files.readString(f.toPath()).trim();
        } catch (IOException e) {
            return;
        }
        f.delete();
        current = f.getName().replace(".cmd", "");
        waitTicks = 1;
        try {
            run(mc, line);
        } catch (RuntimeException | ReflectiveOperationException e) {
            finish("error: " + e);
        }
    }

    /** Keys a player verb holds down (walk, jump, attack, sneak) until its command finishes. */
    private final java.util.List<net.minecraft.client.KeyMapping> held = new java.util.ArrayList<>();

    private void hold(net.minecraft.client.KeyMapping key, int ticks) {
        key.setDown(true);
        held.add(key);
        waitTicks = Math.max(waitTicks, ticks);
    }

    /** Keys pressed through the keyboard handler, as a player's would be (input events included); released when done. */
    private final java.util.List<Integer> heldKeys = new java.util.ArrayList<>();

    private void pressKey(Minecraft mc, int glfwKey, int ticks) {
        mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), glfwKey, 0, org.lwjgl.glfw.GLFW.GLFW_PRESS, 0);
        heldKeys.add(glfwKey);
        waitTicks = Math.max(waitTicks, ticks);
    }

    /** Mouse buttons pressed through the mouse handler; released when done. */
    private final java.util.List<Integer> heldButtons = new java.util.ArrayList<>();

    /**
     * A mouse button through the game's mouse handler, as the player's hand presses it: input events first (a gun that fires on the event never sees the
     * attack and use keys), then the key bound to the button. The unattended client never grabs the mouse ({@link TestWindow}), and the handler and
     * mods take a click without the grab for the one that grabs it: it counts as grabbed for the call.
     */
    private static void mouseButton(Minecraft mc, int button, boolean down) {
        try {
            var grabbed = net.minecraft.client.MouseHandler.class.getDeclaredField("mouseGrabbed");
            grabbed.setAccessible(true);
            boolean was = grabbed.getBoolean(mc.mouseHandler);
            var press = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onPress", long.class, int.class, int.class, int.class);
            press.setAccessible(true);
            if (mc.screen == null) grabbed.setBoolean(mc.mouseHandler, true);
            try {
                press.invoke(mc.mouseHandler, mc.getWindow().getWindow(), button, down ? 1 : 0, 0);
            } finally {
                if (mc.screen == null) grabbed.setBoolean(mc.mouseHandler, was);
            }
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("mouse button " + button + ": " + (e.getCause() != null ? e.getCause() : e), e);
        }
    }

    private void finish(String text) {
        for (var key : held) key.setDown(false);
        held.clear();
        var mc = Minecraft.getInstance();
        for (int key : heldKeys) mc.keyboardHandler.keyPress(mc.getWindow().getWindow(), key, 0, org.lwjgl.glfw.GLFW.GLFW_RELEASE, 0);
        heldKeys.clear();
        for (int button : heldButtons) mouseButton(mc, button, false);
        heldButtons.clear();
        try {
            Files.writeString(new File(out, current + ".txt").toPath(), text + "\n");
        } catch (IOException ignored) {
        }
        current = null;
    }

    private void run(Minecraft mc, String line) throws ReflectiveOperationException {
        String[] p = line.split("\\s+", 2);
        String verb = p[0];
        String arg = p.length > 1 ? p[1] : "";
        String[] a = arg.isEmpty() ? new String[0] : arg.split("\\s+");
        switch (verb) {
            case "cmd" -> {
                mc.player.connection.sendCommand(arg.startsWith("/") ? arg.substring(1) : arg);
                waitTicks = 20;
            }
            case "player" -> finish("player " + org.kylebeep.legacyconnector.core.ServerPlayerScript.mode(a[0]));
            case "survey" -> survey = new RemoteControlSurvey(a, out);
            // "drive <modid> [minutes] [screens]": everything the mod registers is used, and its screens are gone through (core.drive)
            case "drive" -> drive = new org.kylebeep.legacyconnector.core.drive.ClientDrive(mc, a[0], a.length > 1 ? Integer.parseInt(a[1]) : 2,
                    a.length > 2 && a[2].equals("screens"));
            case "wait" -> waitTicks = Integer.parseInt(a[0]);
            case "shot" -> {
                if (a.length < 2 || !a[1].equals("chat")) mc.gui.getChat().clearMessages(false); // "shot <name> chat" leaves the chat in the picture
                pendingShot = a.length > 0 ? a[0] : "shot";
                shotDelay = 6;
            }
            // player verbs: hold movement/action keys for a number of ticks, like a player would
            case "walk" -> {
                var o = mc.options;
                var key = switch (a[0]) {
                    case "back" -> o.keyDown;
                    case "left" -> o.keyLeft;
                    case "right" -> o.keyRight;
                    default -> o.keyUp;
                };
                hold(key, a.length > 1 ? Integer.parseInt(a[1]) : 20);
                if (a.length > 2 && a[2].equals("sprint")) hold(o.keySprint, a.length > 1 ? Integer.parseInt(a[1]) : 20);
            }
            case "jump" -> hold(mc.options.keyJump, a.length > 0 ? Integer.parseInt(a[0]) : 5);
            case "sneak" -> hold(mc.options.keyShift, a.length > 0 ? Integer.parseInt(a[0]) : 20);
            // holds right-click: items used over time (Thaumometer scans, bows, food) see the use key held
            case "holduse" -> {
                // a press starts the use (the game only starts on a click), holding keeps it going
                net.minecraft.client.KeyMapping.click(mc.options.keyUse.getKey());
                hold(mc.options.keyUse, a.length > 0 ? Integer.parseInt(a[0]) : 40);
            }
            case "attack" -> {
                // a tap hits the entity under the crosshair; holding mines the block under it
                if (mc.hitResult instanceof net.minecraft.world.phys.EntityHitResult eh) {
                    mc.gameMode.attack(mc.player, eh.getEntity());
                    mc.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND);
                    finishLater("attacked " + eh.getEntity().getName().getString());
                    waitTicks = 5;
                } else {
                    hold(mc.options.keyAttack, a.length > 0 ? Integer.parseInt(a[0]) : 40);
                }
            }
            case "slot" -> {
                mc.player.getInventory().selected = Math.max(0, Math.min(8, Integer.parseInt(a[0])));
                finishLater("holding " + mc.player.getMainHandItem());
            }
            case "look" -> {
                mc.player.setYRot(Float.parseFloat(a[0]));
                mc.player.setXRot(Float.parseFloat(a[1]));
            }
            case "use" -> {
                HitResult hit = mc.player.pick(6.0, 0.0F, false);
                if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
                    var r = mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, b);
                    finishLater("use -> " + r);
                } else {
                    finishLater("use: no block in reach");
                }
                waitTicks = 15;
            }
            case "useitem" -> {
                finishLater("useitem -> " + mc.gameMode.useItem(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND));
                waitTicks = 20;
            }
            case "useat" -> {
                var pos = new net.minecraft.core.BlockPos(Integer.parseInt(a[0]), Integer.parseInt(a[1]), Integer.parseInt(a[2]));
                var hit = new BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
                finishLater("useat -> " + mc.gameMode.useItemOn(mc.player, net.minecraft.world.InteractionHand.MAIN_HAND, hit));
                waitTicks = 15;
            }
            case "mouse" -> {
                moveMouse(mc, Double.parseDouble(a[0]), Double.parseDouble(a[1]));
                waitTicks = 3;
            }
            case "click" -> {
                double x = Double.parseDouble(a[0]), y = Double.parseDouble(a[1]);
                int button = a.length > 2 ? Integer.parseInt(a[2]) : 0;
                moveMouse(mc, x, y);
                if (mc.screen != null) click(mc.screen, x, y, button);
                waitTicks = 5;
            }
            // presses a mouse button (0 left, 1 right, 2 middle) in the world as the player's hand does, for a number of ticks: "button 1 3"
            case "button" -> {
                int button = Integer.parseInt(a[0]);
                mouseButton(mc, button, true);
                heldButtons.add(button);
                waitTicks = a.length > 1 ? Integer.parseInt(a[1]) : 2;
            }
            // holds a mouse button (0 left, 1 right, 2 middle) for legacy mods that poll Mouse.isButtonDown: "forcebutton 2 on", "forcebutton 2 off"
            case "forcebutton" -> {
                org.kylebeep.legacyconnector.core.input.MouseButtons.force(Integer.parseInt(a[0]), !"off".equals(a.length > 1 ? a[1] : "on"));
                waitTicks = 3;
            }
            // holds an LWJGL 2 key code for legacy mods that poll Keyboard.isKeyDown: "forcekey 41 on"
            case "forcekey" -> {
                legacyconnector.v1_7_10.org.lwjgl.input.Keyboard.mcc$forceKey(Integer.parseInt(a[0]), !"off".equals(a.length > 1 ? a[1] : "on"));
                waitTicks = 3;
            }
            case "key" -> {
                if (mc.screen != null) {
                    int key = Integer.parseInt(a[0]);
                    // KeyboardHandler.keyPress: a Pre listener that takes the key ends it there
                    if (!net.neoforged.neoforge.client.ClientHooks.onScreenKeyPressedPre(mc.screen, key, 0, 0)) mc.screen.keyPressed(key, 0, 0);
                    if (mc.screen != null && !net.neoforged.neoforge.client.ClientHooks.onScreenKeyReleasedPre(mc.screen, key, 0, 0)) mc.screen.keyReleased(key, 0, 0);   // Escape has closed it
                }
                waitTicks = 3;
            }
            // holds a key binding found by (part of) its name, mods' included: "holdkey Wand Focus 40"
            case "holdkey" -> {
                int ticks = Integer.parseInt(a[a.length - 1]);
                String name = String.join(" ", java.util.Arrays.copyOf(a, a.length - 1)).toLowerCase(java.util.Locale.ROOT);
                net.minecraft.client.KeyMapping found = null;
                for (var k : mc.options.keyMappings) {
                    if (k.getName().toLowerCase(java.util.Locale.ROOT).contains(name)
                            || net.minecraft.network.chat.Component.translatable(k.getName()).getString().toLowerCase(java.util.Locale.ROOT).contains(name)) {
                        found = k;
                        break;
                    }
                }
                if (found == null) {
                    finishLater("holdkey: no key binding named " + name);
                } else {
                    var key = found.getKey();
                    if (key.getType() == com.mojang.blaze3d.platform.InputConstants.Type.KEYSYM) {
                        pressKey(mc, key.getValue(), ticks);
                    } else {
                        net.minecraft.client.KeyMapping.click(key);
                        hold(found, ticks);
                    }
                    finishLater("holdkey " + found.getName());
                }
            }
            case "type" -> {
                if (mc.screen != null) for (char c : arg.toCharArray())
                    if (!net.neoforged.neoforge.client.ClientHooks.onScreenCharTypedPre(mc.screen, c, 0)) mc.screen.charTyped(c, 0);
                waitTicks = 3;
            }
            case "inv" -> {
                mc.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(mc.player));
                waitTicks = 8;
            }
            case "creative" -> {
                mc.setScreen(new net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen(mc.player, mc.player.connection.enabledFeatures(), true));
                waitTicks = 8;
            }
            case "title" -> {
                // back to the title screen (a mod that replaces it, Custom Main Menu, gets its GuiOpenEvent)
                mc.level.disconnect();
                mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.empty()));
                mc.setScreen(new net.minecraft.client.gui.screens.TitleScreen());
                waitTicks = 40;
            }
            case "close" -> {
                // like Escape: a container screen tells the server, or the server keeps the menu open and inventory updates go to it
                if (mc.screen instanceof net.minecraft.client.gui.screens.inventory.AbstractContainerScreen<?>) mc.player.closeContainer();
                else mc.setScreen(null);
                waitTicks = 3;
            }
            case "info" -> {
                finishLater(info(mc));
                waitTicks = 1;
            }
            case "js" -> {
                // JavaScript in the live game: mc (client), server (integrated server), log
                try {
                    finishLater(org.kylebeep.legacyconnector.core.DevConsoles.eval(arg, java.util.Map.of("mc", mc,
                            "server", (Object) java.util.Objects.requireNonNullElse(mc.getSingleplayerServer(), "none"),
                            "log", org.slf4j.LoggerFactory.getLogger("LegacyConnector/DevScript"))));
                } catch (Exception e) {
                    finishLater("error: " + e);
                }
                waitTicks = 1;
            }
            case "newworld" -> {
                // leaves the world and creates a new one of the given type (default: the test's world type) through the create-world screen,
                // like the test's first world; finishes once the player is in it. The scenario runner sets the world up afterwards.
                String type = a.length > 0 ? a[0] : org.kylebeep.legacyconnector.core.flags.Flags.SHOT_WORLD_TYPE.get("minecraft:flat");
                if (mc.level != null) {
                    mc.level.disconnect();
                    mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("newworld")));
                }
                net.minecraft.client.gui.screens.worldselection.CreateWorldScreen.openFresh(mc, new net.minecraft.client.gui.screens.TitleScreen());
                newWorld = WorldScreenshotTest.createWorldDriver(type, a.length > 1 ? String.join(" ", java.util.Arrays.copyOfRange(a, 1, a.length)) : null);
                newWorldCreated = false;
                newWorldEntered = WorldScreenshotTest.enteredWorldDriver(); // closes the window of a mod that greets the player
                newWorldWaited = 0;
            }
            case "reload" -> {
                // saves and closes the singleplayer world and opens it again (what a player's quit and rejoin does: chunks, entities and
                // block entities go through their saved form)
                String id = mc.getSingleplayerServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).normalize().getFileName().toString();
                mc.level.disconnect();
                mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("reload")));
                reloading = true;
                reloadTicks = 0;
                mc.createWorldOpenFlows().openWorld(id, () -> mc.setScreen(null));
            }
            case "open" -> {
                // leaves the world and opens another one in saves/ (a world the scenario wrote), saying yes to the layer's question about it; finishes once
                // the player is in it
                if (mc.level != null) {
                    mc.level.disconnect();
                    mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("open")));
                }
                reloading = true;
                reloadTicks = 0;
                System.setProperty("fml.queryResult", "confirm");
                mc.createWorldOpenFlows().openWorld(arg, () -> mc.setScreen(null));
            }
            case "connect" -> {
                // leaves the singleplayer world and joins a server (a dedicated test server the scenario harness started: header `server:`);
                // finishes once the player is in the server's world, or with the reason it failed
                connectAddress = a.length > 0 ? a[0] : "127.0.0.1";
                if (mc.level != null) {
                    mc.level.disconnect();
                    mc.disconnect(new net.minecraft.client.gui.screens.GenericMessageScreen(net.minecraft.network.chat.Component.literal("connect")));
                }
                var title = new net.minecraft.client.gui.screens.TitleScreen();
                mc.setScreen(title);
                net.minecraft.client.gui.screens.ConnectScreen.startConnecting(title, mc,
                        net.minecraft.client.multiplayer.resolver.ServerAddress.parseString(connectAddress),
                        new net.minecraft.client.multiplayer.ServerData("test server", connectAddress, net.minecraft.client.multiplayer.ServerData.Type.OTHER),
                        false, null);
                connecting = true;
                WorldScreenshotTest.switchingServer = true;
                connectTicks = 0;
                connectWaited = 0;
            }
            case "quit" -> {
                finishLater("bye");
                mc.stop();
            }
            default -> finishLater("unknown command '" + verb + "'");
        }
    }

    private boolean reloading;
    private java.util.function.Predicate<Minecraft> newWorld;   // "newworld" in progress: drives the create-world screen
    private boolean newWorldCreated;
    private java.util.function.Predicate<Minecraft> newWorldEntered;
    private int newWorldWaited;
    private boolean connecting;
    private int connectTicks, connectWaited;
    private String connectAddress;
    private int reloadTicks;
    private String later;

    private void finishLater(String text) {
        later = text;
    }

    /**
     * A click as the game's mouse handler delivers it: NeoForge's screen mouse events around the screen's own handling, so widgets that mods add
     * through screen events (a recipe switch button, a JEI overlay) get it too.
     */
    static void click(net.minecraft.client.gui.screens.Screen screen, double x, double y, int button) {
        // MouseHandler.onPress: a Pre listener that takes the click ends it there; otherwise the screen, then the Post event
        if (!net.neoforged.neoforge.client.ClientHooks.onScreenMouseClickedPre(screen, x, y, button))
            net.neoforged.neoforge.client.ClientHooks.onScreenMouseClickedPost(screen, x, y, button, screen.mouseClicked(x, y, button));
        if (!net.neoforged.neoforge.client.ClientHooks.onScreenMouseReleasedPre(screen, x, y, button))
            net.neoforged.neoforge.client.ClientHooks.onScreenMouseReleasedPost(screen, x, y, button, screen.mouseReleased(x, y, button));
    }

    private void moveMouse(Minecraft mc, double guiX, double guiY) throws ReflectiveOperationException {
        double scale = mc.getWindow().getGuiScale();
        double px = guiX * scale, py = guiY * scale;
        var m = net.minecraft.client.MouseHandler.class.getDeclaredMethod("onMove", long.class, double.class, double.class);
        m.setAccessible(true);
        m.invoke(mc.mouseHandler, mc.getWindow().getWindow(), px, py);
    }

    private String info(Minecraft mc) {
        StringBuilder sb = new StringBuilder();
        var pl = mc.player;
        sb.append("player ").append(String.format("%.1f %.1f %.1f", pl.getX(), pl.getY(), pl.getZ())).append(" yaw ").append((int) pl.getYRot())
                .append(" pitch ").append((int) pl.getXRot()).append(" dimension ").append(mc.level.dimension().location()).append('\n');
        HitResult hit = pl.pick(8.0, 0.0F, false);
        if (hit instanceof BlockHitResult b && hit.getType() == HitResult.Type.BLOCK) {
            sb.append("looking at ").append(mc.level.getBlockState(b.getBlockPos())).append(" at ").append(b.getBlockPos().toShortString()).append('\n');
        }
        sb.append("gui scale ").append(mc.getWindow().getGuiScale()).append(" screen ").append(mc.getWindow().getGuiScaledWidth()).append('x')
                .append(mc.getWindow().getGuiScaledHeight()).append('\n');
        var s = mc.screen;
        if (s == null) return sb.append("no screen").toString();
        sb.append("screen ").append(s.getClass().getName()).append('\n');
        if (s instanceof LegacyContainerScreen lcs && lcs.legacy() != null) sb.append("legacy gui ").append(lcs.legacy().getClass().getName()).append('\n');
        if (s instanceof AbstractContainerScreen<?> acs) {
            sb.append("container origin ").append(acs.getGuiLeft()).append(',').append(acs.getGuiTop()).append(" size ").append(acs.getXSize()).append('x')
                    .append(acs.getYSize()).append('\n');
            int n = 0;
            for (var slot : acs.getMenu().slots) {
                if (n++ < 60) sb.append("  slot ").append(slot.index).append(" at ").append(acs.getGuiLeft() + slot.x).append(',').append(acs.getGuiTop() + slot.y)
                        .append(' ').append(slot.getItem().isEmpty() ? "" : slot.getItem().getHoverName().getString())
                        .append(slot instanceof org.kylebeep.legacyconnector.v1_7_10.gui.LegacySlot ls ? " [legacy " + ls.legacy().getClass().getName() + " "
                                + ls.legacy().xDisplayPosition + "," + ls.legacy().yDisplayPosition + "]" : "").append('\n');
            }
        }
        for (var child : s.children()) {
            if (child instanceof AbstractWidget w) sb.append("  widget ").append(w.getClass().getSimpleName()).append(" at ").append(w.getX()).append(',').append(w.getY())
                    .append(' ').append(w.getWidth()).append('x').append(w.getHeight()).append(" '").append(w.getMessage().getString()).append("'\n");
        }
        return sb.toString();
    }
}
