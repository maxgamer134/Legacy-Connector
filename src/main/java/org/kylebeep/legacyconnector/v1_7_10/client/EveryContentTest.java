package org.kylebeep.legacyconnector.v1_7_10.client;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import legacyconnector.v1_21_1.net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemStackLinkedSet;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.model.data.ModelData;
import org.kylebeep.legacyconnector.core.flags.Flags;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Screenshot scenario {@code every}: goes through everything the mods of {@code shotMods} (namespaces) add, whatever legacy version they are
 * from, with no cap per mod (the {@code full} scenario shows a sample). In order: every stack of the creative tabs and every registered item
 * no tab lists (icons in an opened double chest, 54 per shot), every armor piece worn and every tool held on armor stands, every block placed
 * with its own item as a player places it and then right-clicked (each screen that opens is photographed), every machine of the recipe viewers
 * ({@link org.kylebeep.legacyconnector.compat.nei.MachineAudit}), the blocks no item places, and every item used once in the air and on a
 * block. What a picture cannot be searched for is logged: {@code EVERY ... PROBLEM} lines (missing model or texture, no name, a failing
 * tooltip, a block that could not be placed) and one {@code EVERY SUMMARY} line per part. The riskiest parts come last, so a crash there
 * loses nothing before it. {@code tools/dev/every_content.py} runs it with one client per mod.
 */
final class EveryContentTest {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/EveryContent");
    private static final int CHEST_SLOTS = 54, STANDS = 4;
    /** The block platform: {@link #COLUMNS} by {@link #ROWS} spots, {@link #SPACING} apart so neighbours do not connect. */
    private static final int BX = 100, BY = 150, BZ = 0, COLUMNS = 4, ROWS = 3, SPACING = 3;
    private static final int USE_Z = 80;

    /** A block to show: the stack that places it, or null for a block no item places. */
    private record Placement(ItemStack stack, Block block) {
        String id() {
            return String.valueOf(BuiltInRegistries.BLOCK.getKey(block));
        }
    }

    private static Deque<WorldScreenshotTest.Action> steps;
    private static final Set<String> namespaces = new HashSet<>();
    private static int itemProblems, blockProblems, screens, placedByCommand;

    private EveryContentTest() {}

    /** One client tick; true when everything was shown. */
    static boolean tick(Minecraft mc) {
        if (steps == null) {
            steps = new ArrayDeque<>();
            plan(mc);
        }
        WorldScreenshotTest.Action step = steps.peek();
        if (step == null) return true;
        try {
            if (step.tick(mc)) steps.poll();
        } catch (RuntimeException | LinkageError e) {
            LOG.error("EVERY step failed", e);
            steps.poll();
        }
        return false;
    }

    private static void add(WorldScreenshotTest.Action... actions) {
        for (var a : actions) steps.add(a);
    }

    private static WorldScreenshotTest.Action run(java.util.function.Consumer<Minecraft> r) {
        return WorldScreenshotTest.run(r);
    }

    private static boolean ours(Identifier id) {
        return namespaces.contains(id.getNamespace());
    }

    private static Identifier id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem());
    }

    private static void plan(Minecraft mc) {
        for (String s : Flags.SHOT_MODS.get("").split(",")) if (!s.isBlank()) namespaces.add(s.trim().toLowerCase(Locale.ROOT));
        Map<String, int[]> counts = new TreeMap<>();
        for (var k : BuiltInRegistries.BLOCK.keySet()) counts.computeIfAbsent(k.getNamespace(), n -> new int[2])[0]++;
        for (var k : BuiltInRegistries.ITEM.keySet()) counts.computeIfAbsent(k.getNamespace(), n -> new int[2])[1]++;
        if (namespaces.isEmpty()) {
            namespaces.addAll(counts.keySet());
            namespaces.removeAll(List.of("minecraft", "neoforge"));
        }
        // a mod that registers under another namespace than its id would go unnoticed otherwise: the runner reads this line
        LOG.info("EVERY namespaces (blocks/items): {}", counts.entrySet().stream().map(e -> e.getKey() + "=" + e.getValue()[0] + "/" + e.getValue()[1]).toList());

        Set<ItemStack> listed = ItemStackLinkedSet.createTypeAndComponentsSet();
        Set<Item> listedItems = new HashSet<>();
        try {
            CreativeModeTabs.tryRebuildTabContents(mc.player.connection.enabledFeatures(), true, mc.level.registryAccess());
        } catch (RuntimeException | LinkageError e) {
            LOG.error("EVERY ITEM PROBLEM creative tabs could not be built", e);
        }
        for (var tab : CreativeModeTabs.allTabs()) {
            if (tab.getType() != CreativeModeTab.Type.CATEGORY) continue;
            for (ItemStack stack : tab.getDisplayItems()) {
                if (stack.isEmpty() || !ours(id(stack))) continue;
                listed.add(stack.copyWithCount(1));
                listedItems.add(stack.getItem());
            }
        }
        List<ItemStack> stacks = new ArrayList<>(listed);
        int unlisted = 0;
        for (var e : WorldScreenshotTest.inIdOrder(BuiltInRegistries.ITEM)) {
            if (!ours(e.getKey().identifier()) || listedItems.contains(e.getValue())) continue;
            ItemStack stack = new ItemStack(e.getValue());
            if (stack.isEmpty()) continue;
            stacks.add(stack);
            unlisted++;
        }
        LOG.info("EVERY SUMMARY stacks: {} of {}, {} items registered, {} in no creative tab", stacks.size(), namespaces,
                BuiltInRegistries.ITEM.keySet().stream().filter(EveryContentTest::ours).count(), unlisted);

        List<Placement> withItem = new ArrayList<>(), unlistedBlocks = new ArrayList<>(), bare = new ArrayList<>();
        Set<Block> covered = new HashSet<>();
        for (ItemStack stack : stacks) {
            if (!(stack.getItem() instanceof BlockItem bi)) continue;
            (listedItems.contains(stack.getItem()) ? withItem : unlistedBlocks).add(new Placement(stack, bi.getBlock()));
            covered.add(bi.getBlock());
        }
        for (var e : WorldScreenshotTest.inIdOrder(BuiltInRegistries.BLOCK)) {
            if (ours(e.getKey().identifier()) && !covered.contains(e.getValue()) && !e.getValue().defaultBlockState().isAir()) bare.add(new Placement(null, e.getValue()));
        }
        LOG.info("EVERY SUMMARY blocks: {} placed by {} item stack(s), {} that no item places", covered.size(), withItem.size() + unlistedBlocks.size(), bare.size());

        add(WorldScreenshotTest.command("gamerule sendCommandFeedback false"), run(mc2 -> mc2.gameRenderer.setRenderHand(false)));
        String from = Flags.SHOT_USES_FROM.get("");
        if (!from.isEmpty()) {
            queueUses(stacks, Integer.parseInt(from));
            add(run(mc2 -> LOG.info("EVERY DONE uses from {} on", from)));
            return;
        }
        queueItems(stacks);
        queueStands(stacks);
        queueBlocks(withItem, "blocks", true);
        queueMachines();
        // last, since a block its mod never offers may fail in the original too, and what the player gets is through by then
        queueBlocks(unlistedBlocks, "unlisted", true);
        add(run(mc2 -> LOG.info("EVERY SUMMARY screens: {} block(s) opened a screen, {} failed", screens, ScreenGuard.failures())));
        queueBlocks(bare, "bare", false);
        add(run(mc2 -> LOG.info("EVERY SUMMARY blocks shown: {} problem(s), {} only by command", blockProblems, placedByCommand)));
        queueUses(stacks, 0);
        add(run(mc2 -> LOG.info("EVERY DONE items {} problem(s), blocks {} problem(s), screens {}", itemProblems, blockProblems, screens)));
    }

    private static WorldScreenshotTest.Action goTo(double x, double y, double z, float yaw, float pitch) {
        // from whatever dimension a used block or item sent the player to
        return WorldScreenshotTest.command("execute in minecraft:overworld run tp @s " + x + " " + y + " " + z + " " + yaw + " " + pitch);
    }

    // ------------------------------------------------------------------ items

    private static void queueItems(List<ItemStack> stacks) {
        for (int start = 0, part = 0; start < stacks.size(); start += CHEST_SLOTS, part++) {
            List<ItemStack> page = stacks.subList(start, Math.min(stacks.size(), start + CHEST_SLOTS));
            String name = "items_" + String.format(Locale.ROOT, "%03d", part);
            int[] waited = {0};
            add(WorldScreenshotTest.command("clear @s"), goTo(WorldScreenshotTest.CHEST_X, WorldScreenshotTest.CHEST_Y, WorldScreenshotTest.CHEST_Z - 2, 0, 30),
                    WorldScreenshotTest.wait(5), run(mc -> {
                        LOG.info("EVERY {}: {}", name, page.stream().map(EveryContentTest::describe).toList());
                        for (ItemStack stack : page) checkItem(mc, stack);
                        WorldScreenshotTest.fillDoubleChestWith(mc, page);
                    }), WorldScreenshotTest.wait(10), run(WorldScreenshotTest::openDoubleChest), mc -> {
                        int there = chestCount(mc);
                        if (there < page.size() && ++waited[0] < 60) return false;
                        if (there < page.size()) {
                            LOG.warn("EVERY ITEM PROBLEM {}: {} of {} stacks arrived in the chest", name, there, page.size());
                        }
                        return true;
                    }, WorldScreenshotTest.wait(4), WorldScreenshotTest.shot(name), run(mc -> mc.player.closeContainer()));
        }
        add(run(mc -> LOG.info("EVERY SUMMARY items: {} stack(s) shown, {} problem(s)", stacks.size(), itemProblems)));
    }

    /** Filled slots of the opened chest, -1 with no chest open. */
    private static int chestCount(Minecraft mc) {
        if (mc.screen == null || mc.player.containerMenu == mc.player.inventoryMenu) return -1;
        int n = 0;
        for (var slot : mc.player.containerMenu.slots) if (!(slot.container instanceof net.minecraft.world.entity.player.Inventory) && slot.hasItem()) n++;
        return n;
    }

    private static String describe(ItemStack stack) {
        String name;
        try {
            name = stack.getHoverName().getString();
        } catch (RuntimeException | LinkageError e) {
            name = "?";
        }
        return id(stack) + " '" + name + "'";
    }

    private static void checkItem(Minecraft mc, ItemStack stack) {
        List<String> problems = new ArrayList<>();
        try {
            BakedModel model = mc.getItemRenderer().getModel(stack, mc.level, mc.player, 0);
            if (model == mc.getModelManager().getMissingModel()) problems.add("missing model");
            else if (!model.isCustomRenderer()) {
                int[] found = new int[2];
                for (BakedModel pass : model.getRenderPasses(stack, true)) count(pass, null, ModelData.EMPTY, found);
                if (found[1] > 0) problems.add("missing texture on " + found[1] + " of " + found[0] + " quads");
                else if (found[0] == 0) problems.add("draws nothing");
            }
        } catch (RuntimeException | LinkageError e) {
            problems.add("model fails: " + e);
        }
        try {
            String name = stack.getHoverName().getString();
            if (name.isBlank() || name.equals(stack.getDescriptionId()) || name.matches("(item|tile|block)\\.\\S+")) problems.add("no name: '" + name + "'");
        } catch (RuntimeException | LinkageError e) {
            problems.add("name fails: " + e);
        }
        try {
            stack.getTooltipLines(Item.TooltipContext.of(mc.level), mc.player, TooltipFlag.NORMAL);
        } catch (RuntimeException | LinkageError e) {
            problems.add("tooltip fails: " + e);
        }
        if (problems.isEmpty()) return;
        itemProblems++;
        LOG.warn("EVERY ITEM PROBLEM {} {}: {}", id(stack), stack.getComponentsPatch(), String.join("; ", problems));
    }

    /** Adds the quads of a model to {@code found[0]}, those with the missing texture to {@code found[1]}. */
    private static void count(BakedModel model, BlockState state, ModelData data, int[] found) {
        for (int i = -1; i < 6; i++) {
            Direction side = i < 0 ? null : Direction.from3DDataValue(i);
            for (BakedQuad quad : model.getQuads(state, side, RandomSource.create(42), data, null)) {
                found[0]++;
                if (quad.materialInfo().sprite() != null && quad.materialInfo().sprite().contents().name().equals(MissingTextureAtlasSprite.getLocation())) found[1]++;
            }
        }
    }

    // ------------------------------------------------------------------ armor and held items

    private static void queueStands(List<ItemStack> stacks) {
        List<List<ItemStack>> all = WorldScreenshotTest.planStands(stacks, WorldScreenshotTest::standSlot, Integer.MAX_VALUE);
        int pieces = 0;
        for (var stand : all) for (ItemStack s : stand) if (s != null) pieces++;
        LOG.info("EVERY SUMMARY stands: {} piece(s) of armor, tools and weapons on {} stand(s)", pieces, all.size());
        for (int start = 0, part = 0; start < all.size(); start += STANDS, part++) {
            List<List<ItemStack>> page = all.subList(start, Math.min(all.size(), start + STANDS));
            String name = "stands_" + String.format(Locale.ROOT, "%03d", part);
            double eyeX = WorldScreenshotTest.STANDS_X + 0.5 + (page.size() - 1) * 0.75;
            add(WorldScreenshotTest.command("clear @s"), goTo(eyeX, WorldScreenshotTest.STANDS_Y, WorldScreenshotTest.STANDS_Z - 3, 0, 14), WorldScreenshotTest.wait(5),
                    run(mc -> {
                        LOG.info("EVERY {}: {}", name, page.stream().map(s -> s.stream().map(it -> it == null ? "-" : id(it).toString()).toList()).toList());
                        WorldScreenshotTest.dressStands(mc, page.size());
                    }), WorldScreenshotTest.wait(10), run(mc -> WorldScreenshotTest.equipStands(mc, page)), WorldScreenshotTest.wait(8), WorldScreenshotTest.hideGui(true),
                    WorldScreenshotTest.settle(10, 2, 200), WorldScreenshotTest.shot(name), WorldScreenshotTest.hideGui(false));
        }
    }

    // ------------------------------------------------------------------ blocks and their screens

    private static BlockPos spot(int i) {
        return new BlockPos(BX + (i % COLUMNS) * SPACING, BY, BZ + (i / COLUMNS) * SPACING);
    }

    private static void queueBlocks(List<Placement> all, String prefix, boolean use) {
        int perPage = COLUMNS * ROWS;
        for (int start = 0, part = 0; start < all.size(); start += perPage, part++) {
            List<Placement> page = all.subList(start, Math.min(all.size(), start + perPage));
            String name = prefix + "_" + String.format(Locale.ROOT, "%03d", part);
            String[] how = new String[page.size()];
            add(WorldScreenshotTest.command("clear @s"), goTo(BX + (COLUMNS - 1) * SPACING / 2.0 + 0.5, BY + 3.5, BZ - 3.5, 0, 38), WorldScreenshotTest.wait(5), run(mc -> {
                LOG.info("EVERY {} (rows of {}, front row first): {}", name, COLUMNS, page.stream().map(p -> p.stack() == null ? p.id() : describe(p.stack())).toList());
                place(mc, page, how);
            }), WorldScreenshotTest.wait(10), WorldScreenshotTest.hideGui(true), WorldScreenshotTest.settle(10, 5, 200), run(mc -> {
                for (int i = 0; i < page.size(); i++) checkBlock(mc, page.get(i), spot(i), how[i]);
            }), WorldScreenshotTest.shot(name), WorldScreenshotTest.hideGui(false));
            if (!use) continue;
            for (int i = 0; i < page.size(); i++) queueScreen(page.get(i), spot(i), prefix.equals("blocks") ? start + i : i);
        }
    }

    /** Places a page of blocks on the server the way a player does: each with its own item used on the floor. */
    private static void place(Minecraft mc, List<Placement> page, String[] how) {
        MinecraftServer server = mc.getSingleplayerServer();
        if (server == null) return;
        var uuid = mc.player.getUUID();
        var clientRegs = mc.level.registryAccess();
        server.execute(() -> {
            ServerLevel level = server.overworld();
            ServerPlayer sp = server.getPlayerList().getPlayer(uuid);
            if (sp == null) return;
            clear(level, new BlockPos(BX - 3, BY - 1, BZ - 3), new BlockPos(BX + COLUMNS * SPACING, BY + 6, BZ + ROWS * SPACING));
            for (int i = 0; i < page.size(); i++) {
                Placement p = page.get(i);
                BlockPos at = spot(i);
                try {
                    how[i] = placeOne(level, sp, p, at, p.stack() == null ? ItemStack.EMPTY : WorldScreenshotTest.toServer(clientRegs, server, p.stack()));
                } catch (RuntimeException | LinkageError e) {
                    how[i] = "placing it failed: " + e;
                    LOG.warn("EVERY BLOCK PROBLEM {}: placing it failed", p.id(), e);
                }
            }
            sp.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        });
    }

    private static String placeOne(ServerLevel level, ServerPlayer sp, Placement p, BlockPos at, ItemStack stack) {
        if (!stack.isEmpty()) {
            // smooth stone first; a plant, a crop or a cactus takes its own soil
            for (Block floor : new Block[] {Blocks.SMOOTH_STONE, Blocks.GRASS_BLOCK, Blocks.FARMLAND, Blocks.SAND, Blocks.SOUL_SAND, Blocks.END_STONE}) {
                level.setBlock(at.below(), floor.defaultBlockState(), Block.UPDATE_ALL);
                ItemStack held = stack.copy();
                sp.setItemInHand(InteractionHand.MAIN_HAND, held);
                sp.gameMode.useItemOn(sp, level, held, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atBottomCenterOf(at), Direction.UP, at.below(), false));
                if (!level.getBlockState(at).isAir()) return "as a player";
            }
            level.setBlock(at.below(), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        level.setBlock(at, p.block().defaultBlockState(), Block.UPDATE_ALL);
        return level.getBlockState(at).isAir() ? "not placeable" : "by command";
    }

    private static void clear(ServerLevel level, BlockPos from, BlockPos to) {
        for (var e : level.getEntities((net.minecraft.world.entity.Entity) null, AABB.encapsulatingFullBlocks(from, to).inflate(6), e -> !(e instanceof Player))) e.discard();
        for (BlockPos p : BlockPos.betweenClosed(from, to)) {
            var state = p.getY() == from.getY() ? Blocks.SMOOTH_STONE.defaultBlockState() : Blocks.AIR.defaultBlockState();
            // no drops and no neighbour updates while a multiblock is half gone
            if (level.getBlockState(p) != state) level.setBlock(p, state, Block.UPDATE_CLIENTS | Block.UPDATE_SUPPRESS_DROPS | Block.UPDATE_KNOWN_SHAPE);
        }
        for (var e : level.getEntities((net.minecraft.world.entity.Entity) null, AABB.encapsulatingFullBlocks(from, to).inflate(6), e -> !(e instanceof Player))) e.discard();
    }

    private static void checkBlock(Minecraft mc, Placement p, BlockPos at, String how) {
        BlockState state = mc.level.getBlockState(at);
        if ("by command".equals(how)) {
            placedByCommand++;
            if (p.stack() != null) LOG.info("EVERY BLOCK NOTE {}: its item {} placed nothing, set by command", p.id(), id(p.stack()));
        }
        String problem = null;
        if (state.isAir()) problem = "not there (" + how + ")";
        else {
            try {
                var be = mc.level.getBlockEntity(at);
                boolean drawnByRenderer = be != null && mc.getBlockEntityRenderDispatcher().getRenderer(be) != null;
                BakedModel model = mc.getBlockRenderer().getBlockModel(state);
                if (state.getRenderShape() == RenderShape.MODEL && model == mc.getModelManager().getMissingModel()) problem = "missing model";
                else if (state.getRenderShape() == RenderShape.MODEL) {
                    int[] found = new int[2];
                    count(model, state, model.getModelData(mc.level, at, state, be == null ? ModelData.EMPTY : be.getModelData()), found);
                    if (found[1] > 0) problem = "missing texture on " + found[1] + " of " + found[0] + " quads";
                    else if (found[0] == 0 && !drawnByRenderer) LOG.info("EVERY BLOCK NOTE {}: its model has no quads and it has no renderer", p.id());
                }
            } catch (RuntimeException | LinkageError e) {
                problem = "model fails: " + e;
            }
        }
        if (problem == null) return;
        blockProblems++;
        LOG.warn("EVERY BLOCK PROBLEM {} ({}): {}", p.id(), state, problem);
    }

    /** Right-clicks a placed block with an empty hand, standing in front of it, and photographs the screen it opens. */
    private static void queueScreen(Placement p, BlockPos at, int number) {
        int[] waited = {0}, failed = {0};
        add(goTo(at.getX() + 0.5, at.getY(), at.getZ() - 1, 0, 30), WorldScreenshotTest.wait(3), run(mc -> {
            failed[0] = ScreenGuard.failures();
            if (mc.level.getBlockState(at).isAir()) return;
            mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(at).add(0, 0, -0.5), Direction.NORTH, at, false));
        }), mc -> mc.screen != null || ++waited[0] >= 8, screenShot("gui_", p.id(), number, () -> "EVERY SCREEN " + p.id()), run(mc -> {
            if (ScreenGuard.failures() > failed[0]) LOG.warn("EVERY SCREEN PROBLEM {}: its screen failed and was closed (see the error above)", p.id());
        }));
    }

    /** With a screen open: waits a moment, takes the picture and closes it. */
    private static WorldScreenshotTest.Action screenShot(String prefix, String id, int number, java.util.function.Supplier<String> line) {
        int[] t = {0};
        return mc -> {
            if (mc.screen == null) return true;
            if (++t[0] < 4) return false;
            screens++;
            LOG.info("{} opened {}", line.get(), mc.screen.getClass().getName());
            WorldScreenshotTest.shotNow(mc, prefix + id.replace(':', '_').replace('/', '_') + "_" + number);
            if (mc.player.containerMenu != mc.player.inventoryMenu) mc.player.closeContainer();
            mc.setScreen(null);
            return true;
        };
    }

    // ------------------------------------------------------------------ machines, item use

    private static void queueMachines() {
        // on the ground: a power source or a heater the audit builds beside a machine may need a floor
        add(WorldScreenshotTest.command("clear @s"), goTo(300, -60, 0, 0, 0), WorldScreenshotTest.settle(60, 10, 600),
                mc -> org.kylebeep.legacyconnector.compat.nei.MachineAudit.tick(mc, WorldScreenshotTest::shotNow), run(mc -> {
                    if (mc.screen != null) mc.setScreen(null);
                }));
    }

    private static void queueUses(List<ItemStack> stacks, int from) {
        Map<Item, ItemStack> first = new LinkedHashMap<>();
        for (ItemStack s : stacks) first.putIfAbsent(s.getItem(), s);
        int[] screensBefore = {0};
        add(run(mc -> screensBefore[0] = screens));
        int number = 0;
        for (ItemStack stack : first.values()) {
            int n = number++;
            if (n < from) continue;
            boolean fresh = n % 10 == 0 || n == from;
            int[] waited = {0};
            BlockPos floor = new BlockPos(BX, BY - 1, USE_Z);
            add(goTo(BX + 0.5, BY, USE_Z + 0.5, 0, 60), run(mc -> {
                MinecraftServer server = mc.getSingleplayerServer();
                if (fresh && server != null) server.execute(() -> clear(server.overworld(), floor.offset(-4, 0, -4), floor.offset(4, 7, 4)));
                LOG.info("EVERY USE {} {}", n, id(stack));
                int slot = mc.player.getInventory().selected;
                mc.player.getInventory().setItem(slot, stack.copy());
                mc.gameMode.handleCreativeModeItemAdd(stack.copy(), 36 + slot);
            }), WorldScreenshotTest.wait(2), run(mc -> mc.gameMode.useItem(mc.player, InteractionHand.MAIN_HAND)), mc -> mc.screen != null || ++waited[0] >= 3,
                    screenShot("use_", id(stack).toString(), n, () -> "EVERY USE " + id(stack)), run(mc -> {
                        if (mc.player.isUsingItem()) mc.gameMode.releaseUsingItem(mc.player);
                        BlockPos at = floor.offset(0, 0, 1);
                        mc.gameMode.useItemOn(mc.player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atBottomCenterOf(at.above()), Direction.UP, at, false));
                    }), WorldScreenshotTest.wait(2), screenShot("useon_", id(stack).toString(), n, () -> "EVERY USE " + id(stack) + " on a block"));
        }
        add(run(mc -> LOG.info("EVERY SUMMARY uses: {} item(s) used, {} opened a screen", first.size(), screens - screensBefore[0])));
    }
}
