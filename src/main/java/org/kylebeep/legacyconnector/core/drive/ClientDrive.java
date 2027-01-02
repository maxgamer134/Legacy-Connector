package org.kylebeep.legacyconnector.core.drive;

import com.mojang.blaze3d.platform.InputConstants;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.core.ServerPlayerScript;
import org.kylebeep.legacyconnector.core.degraded.GapEvents;
import org.kylebeep.legacyconnector.core.degraded.Gaps;
import org.kylebeep.legacyconnector.core.drive.DriveEngine.Script;
import org.kylebeep.legacyconnector.core.drive.DriveEngine.Step;
import org.kylebeep.legacyconnector.core.drive.DrivePlan.Kind;
import org.kylebeep.legacyconnector.core.drive.DrivePlan.Subject;

/**
 * The client's part of the driver, started by the test client's control command {@code drive <modid> [minutes]} (never in a player's game). First the
 * server part runs, watched from above so that the mod's entities and blocks are drawn. Then every screen the mod's things open for the real player is
 * drawn, its slots hovered (tooltips), its widgets clicked and a key typed, all through the client's own mouse and keyboard handlers, and every item
 * of the mod is hovered in the inventory. A crash while drawing ends the game: the last "DRIVE screen" line names the screen.
 */
public final class ClientDrive {
    private static final int SCREEN_X = 30000, SCREEN_Y = 200, SCREEN_Z = 30200;
    private static final int BATCH = 36;
    private static final int MOST_SLOTS = 64, MOST_CLICKS = 40, MOST_REOPENS = 6;
    private static final Pattern LEAVES_THE_GAME = Pattern.compile("(?i)wiki|discord|patreon|github|curseforge|modrinth|website|\\blink\\b|\\burl\\b|quit|disconnect|report|donat");

    private final String mod;
    private final int budget;
    private final MinecraftServer server;
    private final DriveReport report = new DriveReport();
    private final Set<String> screens = new HashSet<>();
    private final List<List<Item>> batches = new ArrayList<>();
    private DrivePlan plan;
    private DriveEngine engine;
    private Gaps.Result before;
    private Vec3 home;
    private GameType homeMode;
    private int ticks;
    private int batch;
    private int reopens;
    private volatile boolean asked;

    /** @param screensOnly leave the server part out (a {@code drive-*} suite covers it), so that all the time goes to the screens */
    public ClientDrive(Minecraft mc, String mod, int minutes, boolean screensOnly) {
        this.mod = mod;
        // half of the ticks is the server part's
        this.budget = Math.max(1, minutes) * (screensOnly ? 1200 : 600);
        this.server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) throw new IllegalStateException("drive needs a singleplayer world");
        ServerPlayerScript.register();
        server.execute(() -> {
            ServerPlayer p = player();
            home = p.position();
            homeMode = p.gameMode.getGameModeForPlayer();
            if (screensOnly) {
                asked = true;
                return;
            }
            p.setGameMode(GameType.SPECTATOR);
            // above the middle of the driver's area, looking down: what it spawns and places is drawn
            p.teleportTo(server.overworld(), DriveStage.X + DriveStage.SIDE * DriveStage.SPACING / 2.0, DriveStage.Y + 45, DriveStage.Z + DriveStage.SIDE * DriveStage.SPACING / 2.0, 0, 90);
            Drive.command(server, mod, budget);
            asked = true;
        });
    }

    private ServerPlayer player() {
        return server.getPlayerList().getPlayers().get(0);
    }

    /** One client tick; the answer of the command when all is done, else null. */
    public String tick(Minecraft mc) {
        ticks++;
        if (engine == null) {
            if (!asked || Drive.running()) {
                if (ticks > budget * 4 + 12_000) return "error: the server part of the driver did not end";
                return null;
            }
            begin();
        }
        if (engine.tick()) return null;
        return end(mc);
    }

    private void begin() {
        before = GapEvents.result();
        List<Subject> subjects = new ArrayList<>();
        List<Item> items = new ArrayList<>();
        for (ResourceLocation id : BuiltInRegistries.ITEM.keySet().stream().sorted().toList()) {
            if (!id.getNamespace().equals(mod)) continue;
            Item item = BuiltInRegistries.ITEM.get(id);
            items.add(item);
            if (!(item instanceof BlockItem)) subjects.add(new Subject(mod, Kind.ITEM, id.toString(), item.getClass().getName(), 0));
        }
        for (int i = 0; i < items.size(); i += BATCH) batches.add(items.subList(i, Math.min(items.size(), i + BATCH)));
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet()) {
            if (!id.getNamespace().equals(mod)) continue;
            Block b = BuiltInRegistries.BLOCK.get(id);
            // blocks with a block entity are where windows are
            subjects.add(new Subject(mod, Kind.BLOCK, id.toString(), b.getClass().getName(), b instanceof EntityBlock ? 1 : 0));
        }
        for (ResourceLocation id : BuiltInRegistries.ENTITY_TYPE.keySet()) {
            if (id.getNamespace().equals(mod)) subjects.add(new Subject(mod, Kind.ENTITY, id.toString(), id.toString(), 0));
        }
        plan = new DrivePlan(subjects);
        engine = new DriveEngine(1, budget, place -> batch < batches.size() ? tooltips(batch++) : next(),
                (script, step, t) -> {
                    String line = report.failed(mod, script.subject.id(), "screen: " + step, t);
                    if (line != null) Drive.LOG.warn(line, t);
                });
        Drive.LOG.info("DRIVE CLIENT START {}: {} items to hover, {} things that may open a screen, {} ticks", mod, items.size(), subjects.size(), budget);
    }

    private static Step step(String name, int pause, Consumer<Script> action) {
        return new Step(name, false, false, pause, action::accept);
    }

    /** Something done on the server's thread; what it threw is rethrown by the step after it. */
    private void onServer(Script script, String name, int pause, Runnable action) {
        CompletableFuture<?>[] done = {null};
        script.add(step(name, pause, x -> done[0] = server.submit(action)));
        script.add(step(name, 0, x -> done[0].join()));
    }

    /** The player in survival on a floor of its own, with empty pockets. Returns where what is used stands. */
    private BlockPos setUp() {
        ServerLevel level = server.overworld();
        ServerPlayer p = player();
        BlockPos stand = new BlockPos(SCREEN_X, SCREEN_Y, SCREEN_Z);
        p.closeContainer();
        p.setGameMode(GameType.SURVIVAL);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        for (BlockPos at : BlockPos.betweenClosed(stand.offset(-2, -1, -3), stand.offset(6, 4, 3))) {
            level.setBlock(at, (at.getY() < SCREEN_Y ? Blocks.STONE : Blocks.AIR).defaultBlockState(), flags);
        }
        for (Entity e : level.getEntitiesOfClass(Entity.class, new net.minecraft.world.phys.AABB(stand).inflate(12),
                e -> !(e instanceof net.minecraft.world.entity.player.Player))) e.discard();
        p.getInventory().clearContent();
        p.getInventory().selected = 0;
        // looking east and a little down, at what stands two blocks away
        p.teleportTo(level, stand.getX() + 0.5, stand.getY(), stand.getZ() + 0.5, -90, 25);
        return stand.east(2);
    }

    private Script tooltips(int n) {
        Script script = new Script(new Subject(mod, Kind.ITEM, "tooltips " + n, "", 0));
        onServer(script, "fill the inventory", 10, () -> {
            setUp();
            List<Item> items = batches.get(n);
            for (int i = 0; i < items.size(); i++) player().getInventory().setItem(i, new ItemStack(items.get(i)));
        });
        script.add(step("open the inventory", 5, x -> Minecraft.getInstance().setScreen(new InventoryScreen(Minecraft.getInstance().player))));
        script.add(step("hover", 1, x -> {
            if (!(Minecraft.getInstance().screen instanceof AbstractContainerScreen<?> screen)) return;
            List<Step> hovers = new ArrayList<>();
            for (var slot : screen.getMenu().slots) {
                if (!slot.hasItem()) continue;
                String what = BuiltInRegistries.ITEM.getKey(slot.getItem().getItem()).toString();
                hovers.add(step("tooltip of " + what, 1, y -> mouseTo(screen.getGuiLeft() + slot.x + 8, screen.getGuiTop() + slot.y + 8)));
            }
            x.then(hovers);
        }));
        script.add(step("tidy", 2, x -> close()));
        return script;
    }

    private Script next() {
        Subject s = plan.next();
        if (s == null) return null;
        Script script = new Script(s);
        ResourceLocation id = ResourceLocation.parse(s.id());
        int[] entity = {-1};
        reopens = 0;
        onServer(script, "set up", 5, () -> {
            BlockPos at = setUp();
            ServerLevel level = server.overworld();
            ItemStack coal = new ItemStack(Items.COAL, 64);
            if (s.kind() == Kind.BLOCK) {
                level.setBlock(at, BuiltInRegistries.BLOCK.get(id).defaultBlockState(), Block.UPDATE_ALL);
                player().getInventory().setItem(9, coal);
            } else if (s.kind() == Kind.ITEM) {
                player().getInventory().setItem(0, new ItemStack(BuiltInRegistries.ITEM.get(id)));
            } else {
                EntityType<?> type = BuiltInRegistries.ENTITY_TYPE.get(id);
                Entity e = type.spawn(level, at, MobSpawnType.SPAWN_EGG);
                if (e instanceof Mob mob) mob.setNoAi(true);
                entity[0] = e == null ? -1 : e.getId();
            }
        });
        Consumer<Script> open = x -> open(s, entity[0]);
        script.add(step("open", 7, open));
        script.add(step("look at the screen", 1, x -> {
            Screen screen = Minecraft.getInstance().screen;
            if (screen == null) return;
            if (!screens.add(screen.getClass().getName())) return; // done with another thing
            Drive.LOG.info("DRIVE screen {} {}", s.id(), screen.getClass().getName());
            x.then(exercise(screen, open));
        }));
        script.add(step("tidy", 2, x -> close()));
        return script;
    }

    /** A right click of the real player, as the client does it. */
    private void open(Subject s, int entity) {
        Minecraft mc = Minecraft.getInstance();
        BlockPos at = new BlockPos(SCREEN_X + 2, SCREEN_Y, SCREEN_Z);
        switch (s.kind()) {
            case BLOCK -> mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                    new BlockHitResult(Vec3.atCenterOf(at).add(-0.5, 0, 0), Direction.WEST, at, false));
            case ENTITY -> {
                Entity e = mc.level.getEntity(entity);
                if (e == null) return;
                mc.gameMode.interactAt(mc.player, e, new EntityHitResult(e), InteractionHand.MAIN_HAND);
                mc.gameMode.interact(mc.player, e, InteractionHand.MAIN_HAND);
            }
            default -> {
                mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND);
                if (mc.screen == null) {
                    mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND,
                            new BlockHitResult(Vec3.atCenterOf(at.below()).add(0, 0.5, 0), Direction.UP, at.below(), false));
                }
            }
        }
    }

    /** Draws a screen for a while, hovers its slots, clicks its widgets one by one and types. */
    private List<Step> exercise(Screen screen, Consumer<Script> open) {
        List<Step> steps = new ArrayList<>();
        steps.add(step("draw", 10, x -> {}));
        if (screen instanceof net.minecraft.client.gui.screens.ConfirmLinkScreen) return steps;
        if (screen instanceof AbstractContainerScreen<?> container) {
            container.getMenu().slots.stream().limit(MOST_SLOTS).forEach(slot -> steps.add(step("hover a slot", 1,
                    x -> mouseTo(container.getGuiLeft() + slot.x + 8, container.getGuiTop() + slot.y + 8))));
        }
        steps.add(step("type", 2, x -> type()));
        steps.add(step("click", 0, x -> {
            List<int[]> points = new ArrayList<>();
            Screen now = Minecraft.getInstance().screen;
            if (now != null) widgets(now.children(), points);
            // what a screen draws itself and takes clicks on is no widget: a few points of the window too
            if (now instanceof AbstractContainerScreen<?> c) {
                for (int i = 1; i <= 3; i++) for (int j = 1; j <= 3; j++) {
                    points.add(new int[] {c.getGuiLeft() + c.getXSize() * i / 4, c.getGuiTop() + c.getYSize() * j / 8});
                }
            }
            List<Step> clicks = new ArrayList<>();
            for (int i = 0; i < Math.min(points.size(), MOST_CLICKS); i++) clicks.add(click(screen.getClass(), points.get(i), open));
            x.then(clicks);
        }));
        return steps;
    }

    private Step click(Class<?> of, int[] point, Consumer<Script> open) {
        return step("click at " + point[0] + "," + point[1], 3, x -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.screen == null || mc.screen.getClass() != of) {
                // an earlier click closed it or opened another: that one is drawn and typed into, then the screen is opened again
                if (reopens++ >= MOST_REOPENS) return;
                List<Step> again = new ArrayList<>();
                if (mc.screen != null && screens.add(mc.screen.getClass().getName())) {
                    Drive.LOG.info("DRIVE screen {} {}", x.subject.id(), mc.screen.getClass().getName());
                    again.add(step("draw", 10, y -> {}));
                    again.add(step("type", 2, y -> type()));
                }
                again.add(step("close", 3, y -> close()));
                again.add(step("open again", 10, open));
                again.add(click(of, point, open));
                x.then(again);
                return;
            }
            mouseTo(point[0], point[1]);
            press(true);
            press(false);
        });
    }

    private static void widgets(List<? extends GuiEventListener> children, List<int[]> out) {
        for (GuiEventListener child : children) {
            if (child instanceof AbstractWidget w) {
                if (w.visible && w.active && !LEAVES_THE_GAME.matcher(w.getMessage().getString()).find()) {
                    out.add(new int[] {w.getX() + w.getWidth() / 2, w.getY() + w.getHeight() / 2});
                }
            } else if (child instanceof ContainerEventHandler inner) {
                widgets(inner.children(), out);
            }
        }
    }

    private static void close() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen instanceof AbstractContainerScreen<?>) mc.player.closeContainer();
        else if (mc.screen != null) mc.screen.onClose();
        if (mc.screen != null) mc.setScreen(null);
    }

    // ---- mouse and keyboard, through the game's handlers ----

    private static void handler(Class<?> owner, Object on, String name, Class<?>[] types, Object... args) {
        try {
            Method m = owner.getDeclaredMethod(name, types);
            m.setAccessible(true);
            m.invoke(on, args);
        } catch (java.lang.reflect.InvocationTargetException e) {
            throw new IllegalStateException(name + " threw", e.getCause());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(name, e);
        }
    }

    private static void mouseTo(int x, int y) {
        Minecraft mc = Minecraft.getInstance();
        var window = mc.getWindow();
        double px = (double) x * window.getScreenWidth() / window.getGuiScaledWidth();
        double py = (double) y * window.getScreenHeight() / window.getGuiScaledHeight();
        handler(MouseHandler.class, mc.mouseHandler, "onMove", new Class<?>[] {long.class, double.class, double.class}, window.getWindow(), px, py);
    }

    private static void press(boolean down) {
        Minecraft mc = Minecraft.getInstance();
        handler(MouseHandler.class, mc.mouseHandler, "onPress", new Class<?>[] {long.class, int.class, int.class, int.class},
                mc.getWindow().getWindow(), 0, down ? InputConstants.PRESS : InputConstants.RELEASE, 0);
    }

    private static void type() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen == null) return;
        long window = mc.getWindow().getWindow();
        mc.keyboardHandler.keyPress(window, InputConstants.KEY_A, 0, InputConstants.PRESS, 0);
        handler(net.minecraft.client.KeyboardHandler.class, mc.keyboardHandler, "charTyped", new Class<?>[] {long.class, int.class, int.class},
                window, (int) 'a', 0);
        mc.keyboardHandler.keyPress(window, InputConstants.KEY_A, 0, InputConstants.RELEASE, 0);
    }

    private String end(Minecraft mc) {
        close();
        server.execute(() -> {
            setUp();
            ServerPlayer p = player();
            p.setGameMode(homeMode);
            p.teleportTo(server.overworld(), home.x, home.y, home.z, 0, 0);
        });
        Gaps.Result after = GapEvents.result();
        List<String> out = new ArrayList<>();
        out.add("DRIVE CLIENT DONE " + mod + ": " + screens.size() + " screens, " + (plan.left() + batches.size() - batch) + " not reached, "
                + report.failureCount() + " different failures, " + engine.ticks() + " ticks");
        out.addAll(report.failureLines());
        out.addAll(DriveReport.tried(new java.util.TreeMap<>(Gaps.markedPerMod()), before, after));
        out.forEach(l -> Drive.LOG.info("{}", l));
        Gaps.report(after, mod).stream().filter(l -> !l.isEmpty()).limit(200).forEach(l -> Drive.LOG.info("DRIVE GAPS {}", l));
        return "drive done: " + screens.size() + " screens, " + report.failureCount() + " screen failures";
    }
}
