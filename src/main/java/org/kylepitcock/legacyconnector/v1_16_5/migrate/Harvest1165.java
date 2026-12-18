package org.kylepitcock.legacyconnector.v1_16_5.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.WeakHashMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.TieredItem;
import net.minecraft.world.item.component.Tool;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.EventHooks;
import org.kylepitcock.legacyconnector.core.pack.GeneratedPack;

/**
 * Forge 36's harvest tools and levels (forward stage A1), translated into what 1.17+ uses instead:
 * <ul>
 *   <li>a block's {@code harvestTool(ToolType)} / {@code harvestLevel(int)} become the mining tags ({@code minecraft:mineable/<tool>}) and the tier tags
 *       ({@code minecraft:needs_<tier>_tool}) of every block built with those properties, in the generated data pack (a block's own override of
 *       {@code getHarvestTool}/{@code getHarvestLevel} is asked for its default state);</li>
 *   <li>an item's {@code addToolType(ToolType, level)} becomes its {@link Tool} component: correct for drops on the tool's mineable blocks, denied on those
 *       its tier cannot mine (the speed stays the item's own, as Forge 36 left it to {@code getDestroySpeed});</li>
 *   <li>the Forge 36 queries ({@code getHarvestTool}, {@code getToolTypes}, {@code getHarvestLevel}, {@code isToolEffective}) answer from that record, or
 *       from the tags for blocks no legacy mod made, and call a legacy class's own override when it has one.</li>
 * </ul>
 */
public final class Harvest1165 {
    private Harvest1165() {}

    private record Harvest(ToolType1165 tool, int level) {}

    private static final Map<BlockBehaviour.Properties, Harvest> BLOCKS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Item.Properties, Map<ToolType1165, Integer>> ITEM_PROPERTIES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Item, Map<ToolType1165, Integer>> ITEMS = Collections.synchronizedMap(new WeakHashMap<>());
    private static volatile boolean contributing;

    private static final String[] NEEDS = {null, "minecraft:needs_stone_tool", "minecraft:needs_iron_tool", "minecraft:needs_diamond_tool", "neoforge:needs_netherite_tool"};

    // ------------------------------------------------------------------ block properties

    public static BlockBehaviour.Properties harvestTool(BlockBehaviour.Properties p, ToolType1165 tool) {
        BLOCKS.merge(p, new Harvest(tool, -1), (a, b) -> new Harvest(tool, a.level()));
        contribute();
        return p;
    }

    public static BlockBehaviour.Properties harvestLevel(BlockBehaviour.Properties p, int level) {
        BLOCKS.merge(p, new Harvest(null, level), (a, b) -> new Harvest(a.tool(), level));
        contribute();
        return p;
    }

    public static ToolType1165 getHarvestTool(BlockBehaviour.Properties p) {
        Harvest h = BLOCKS.get(p);
        return h == null ? null : h.tool();
    }

    public static int getHarvestLevel(BlockBehaviour.Properties p) {
        Harvest h = BLOCKS.get(p);
        return h == null ? -1 : h.level();
    }

    // ------------------------------------------------------------------ blocks and states

    /** Forge 36's {@code IForgeBlock.getHarvestTool(state)} default: the properties' tool; for a block no legacy mod made, the tool of its mining tag. */
    public static ToolType1165 baseHarvestTool(Block block, BlockState state) {
        Harvest h = BLOCKS.get(block.properties());
        if (h != null) return h.tool();
        if (state.is(BlockTags.MINEABLE_WITH_PICKAXE)) return ToolType1165.PICKAXE;
        if (state.is(BlockTags.MINEABLE_WITH_AXE)) return ToolType1165.AXE;
        if (state.is(BlockTags.MINEABLE_WITH_SHOVEL)) return ToolType1165.SHOVEL;
        if (state.is(BlockTags.MINEABLE_WITH_HOE)) return ToolType1165.HOE;
        return null;
    }

    public static int baseHarvestLevel(Block block, BlockState state) {
        Harvest h = BLOCKS.get(block.properties());
        if (h != null) return h.level();
        if (state.is(BlockTags.NEEDS_DIAMOND_TOOL)) return 3;
        if (state.is(BlockTags.NEEDS_IRON_TOOL)) return 2;
        if (state.is(BlockTags.NEEDS_STONE_TOOL)) return 1;
        return baseHarvestTool(block, state) != null ? 0 : -1;
    }

    public static boolean baseIsToolEffective(Block block, BlockState state, ToolType1165 tool) {
        return tool != null && tool == getHarvestTool(block, state);
    }

    /** {@code block.getHarvestTool(state)}: the block's own override when a legacy class declares one. */
    public static ToolType1165 getHarvestTool(Block block, BlockState state) {
        Method m = override(block.getClass(), "getHarvestTool", BlockState.class);
        return m != null ? (ToolType1165) invoke(m, block, state) : baseHarvestTool(block, state);
    }

    public static int getHarvestLevel(Block block, BlockState state) {
        Method m = override(block.getClass(), "getHarvestLevel", BlockState.class);
        return m != null ? (Integer) invoke(m, block, state) : baseHarvestLevel(block, state);
    }

    public static boolean isToolEffective(Block block, BlockState state, ToolType1165 tool) {
        Method m = override(block.getClass(), "isToolEffective", BlockState.class, ToolType1165.class);
        return m != null ? (Boolean) invoke(m, block, state, tool) : baseIsToolEffective(block, state, tool);
    }

    public static ToolType1165 getHarvestTool(BlockState state) {
        return getHarvestTool(state.getBlock(), state);
    }

    public static int getHarvestLevel(BlockState state) {
        return getHarvestLevel(state.getBlock(), state);
    }

    public static boolean isToolEffective(BlockState state, ToolType1165 tool) {
        return isToolEffective(state.getBlock(), state, tool);
    }

    /** Forge 36 {@code ForgeHooks.canHarvestBlock}: the 1.17+ harvest check (correct tool when the block requires one, then the harvest event). */
    public static boolean canHarvestBlock(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return EventHooks.doPlayerHarvestCheck(player, state, level, pos);
    }

    // ------------------------------------------------------------------ items

    /** {@code Item.Properties.addToolType(tool, level)}: recorded for the Forge 36 queries, and the item's {@link Tool} component. */
    public static Item.Properties addToolType(Item.Properties p, ToolType1165 tool, int level) {
        Map<ToolType1165, Integer> tools = ITEM_PROPERTIES.computeIfAbsent(p, k -> new LinkedHashMap<>());
        tools.put(tool, level);
        Tool component = toolComponent(tools);
        if (component != null) p.component(DataComponents.TOOL, component);
        return p;
    }

    /** Called when an item is built ({@code Item} constructor): its properties' tool types become the item's. */
    public static void itemMade(Item item, Item.Properties p) {
        Isters1165.itemMade(item, p);
        if (ITEM_PROPERTIES.isEmpty()) return;
        Map<ToolType1165, Integer> tools = ITEM_PROPERTIES.get(p);
        if (tools != null) ITEMS.put(item, Map.copyOf(tools));
    }

    private static Tool toolComponent(Map<ToolType1165, Integer> tools) {
        List<Tool.Rule> rules = new ArrayList<>();
        int best = -1;
        for (var e : tools.entrySet()) {
            TagKey<Block> mineable = mineable(e.getKey());
            if (mineable == null || e.getValue() < 0) continue;
            best = Math.max(best, e.getValue());
        }
        if (best < 0) return null;
        // one tier for the item (a rule cannot say "this tool type at that level"): the highest level it was given
        rules.add(Tool.Rule.deniesDrops(incorrectFor(best)));
        for (var e : tools.entrySet()) {
            TagKey<Block> mineable = mineable(e.getKey());
            if (mineable == null || e.getValue() < 0) continue;
            rules.add(new Tool.Rule(BuiltInRegistries.BLOCK.getOrCreateTag(mineable), Optional.empty(), Optional.of(true)));
        }
        return new Tool(rules, 1.0F, 1);
    }

    private static TagKey<Block> mineable(ToolType1165 tool) {
        if (tool == ToolType1165.PICKAXE) return BlockTags.MINEABLE_WITH_PICKAXE;
        if (tool == ToolType1165.AXE) return BlockTags.MINEABLE_WITH_AXE;
        if (tool == ToolType1165.SHOVEL) return BlockTags.MINEABLE_WITH_SHOVEL;
        if (tool == ToolType1165.HOE) return BlockTags.MINEABLE_WITH_HOE;
        return null;
    }

    private static TagKey<Block> incorrectFor(int level) {
        return switch (Math.min(level, 4)) {
            case 0 -> BlockTags.INCORRECT_FOR_WOODEN_TOOL;
            case 1 -> BlockTags.INCORRECT_FOR_STONE_TOOL;
            case 2 -> BlockTags.INCORRECT_FOR_IRON_TOOL;
            case 3 -> BlockTags.INCORRECT_FOR_DIAMOND_TOOL;
            default -> BlockTags.INCORRECT_FOR_NETHERITE_TOOL;
        };
    }

    /** The Forge 36 level of a vanilla tier (by the blocks it cannot mine; 1.20.5 dropped the number). */
    private static int tierLevel(TieredItem item) {
        TagKey<Block> incorrect = item.getTier().getIncorrectBlocksForDrops();
        if (incorrect.equals(BlockTags.INCORRECT_FOR_NETHERITE_TOOL)) return 4;
        if (incorrect.equals(BlockTags.INCORRECT_FOR_DIAMOND_TOOL)) return 3;
        if (incorrect.equals(BlockTags.INCORRECT_FOR_IRON_TOOL)) return 2;
        if (incorrect.equals(BlockTags.INCORRECT_FOR_STONE_TOOL)) return 1;
        return 0;
    }

    /** Forge 36's {@code IForgeItem.getToolTypes(stack)} default: the properties' tool types (vanilla diggers got theirs from Forge's patches). */
    public static Set<ToolType1165> baseToolTypes(Item item, ItemStack stack) {
        Map<ToolType1165, Integer> tools = ITEMS.get(item);
        if (tools != null) return tools.keySet();
        ToolType1165 vanilla = vanillaTool(item);
        return vanilla == null ? Set.of() : Set.of(vanilla);
    }

    public static int baseHarvestLevel(Item item, ItemStack stack, ToolType1165 tool, Player player, BlockState state) {
        Map<ToolType1165, Integer> tools = ITEMS.get(item);
        if (tools != null) return tools.getOrDefault(tool, -1);
        return tool != null && tool == vanillaTool(item) ? tierLevel((TieredItem) item) : -1;
    }

    private static ToolType1165 vanillaTool(Item item) {
        if (item instanceof PickaxeItem) return ToolType1165.PICKAXE;
        if (item instanceof AxeItem) return ToolType1165.AXE;
        if (item instanceof ShovelItem) return ToolType1165.SHOVEL;
        if (item instanceof HoeItem) return ToolType1165.HOE;
        return null;
    }

    @SuppressWarnings("unchecked")
    public static Set<ToolType1165> getToolTypes(Item item, ItemStack stack) {
        Method m = override(item.getClass(), "getToolTypes", ItemStack.class);
        return m != null ? (Set<ToolType1165>) invoke(m, item, stack) : baseToolTypes(item, stack);
    }

    public static int getHarvestLevel(Item item, ItemStack stack, ToolType1165 tool, Player player, BlockState state) {
        Method m = override(item.getClass(), "getHarvestLevel", ItemStack.class, ToolType1165.class, Player.class, BlockState.class);
        return m != null ? (Integer) invoke(m, item, stack, tool, player, state) : baseHarvestLevel(item, stack, tool, player, state);
    }

    public static Set<ToolType1165> getToolTypes(ItemStack stack) {
        return getToolTypes(stack.getItem(), stack);
    }

    public static int getHarvestLevel(ItemStack stack, ToolType1165 tool, Player player, BlockState state) {
        return getHarvestLevel(stack.getItem(), stack, tool, player, state);
    }

    // ------------------------------------------------------------------ legacy overrides

    private record Key(Class<?> owner, String name) {}

    private static final Map<Key, Optional<Method>> OVERRIDES = new ConcurrentHashMap<>();

    /** The method a legacy (non-Minecraft) class of {@code cls}'s hierarchy declares with that name and these parameters, or null. */
    static Method override(Class<?> cls, String name, Class<?>... params) {
        return OVERRIDES.computeIfAbsent(new Key(cls, name), k -> {
            for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
                if (c.getName().startsWith("net.minecraft.")) break;
                try {
                    Method m = c.getDeclaredMethod(name, params);
                    m.setAccessible(true);
                    return Optional.of(m);
                } catch (NoSuchMethodException | RuntimeException e) {
                    // not declared here
                }
            }
            return Optional.empty();
        }).orElse(null);
    }

    private static Object invoke(Method m, Object receiver, Object... args) {
        try {
            return m.invoke(receiver, args);
        } catch (InvocationTargetException e) {
            if (e.getCause() instanceof RuntimeException r) throw r;
            if (e.getCause() instanceof Error r) throw r;
            throw new IllegalStateException(e.getCause());
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code state.isToolEffective(tool)} called through Forge 36's {@code IForgeBlockState} (NeoForge's {@code IBlockStateExtension}). */
    public static boolean isToolEffective(net.neoforged.neoforge.common.extensions.IBlockStateExtension state, ToolType1165 tool) {
        return isToolEffective((BlockState) state, tool);
    }

    /** Forge 36's {@code ForgeHooks.isToolEffective(world, pos, stack)}: one of the stack's tool types is effective on the block there. */
    public static boolean isToolEffective(net.minecraft.world.level.LevelReader level, BlockPos pos, ItemStack stack) {
        BlockState state = level.getBlockState(pos);
        for (ToolType1165 type : getToolTypes(stack)) if (isToolEffective(state, type)) return true;
        return false;
    }

    // ------------------------------------------------------------------ tool modification (stripping, tilling, flattening)

    /**
     * Forge 36's {@code state.getToolModifiedState(world, pos, player, stack, toolType)}: NeoForge's {@code getToolModifiedState(context, ability, false)},
     * which fires {@code BlockToolModificationEvent} and asks the block as Forge 36 did. The context is the block's top face at its centre, held in the
     * main hand; a tool type without an ability (a mod's own) answers null as Forge 36's default did.
     */
    public static BlockState toolModifiedState(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, Player player, ItemStack stack,
                                               ToolType1165 tool) {
        net.neoforged.neoforge.common.ItemAbility ability = abilityOf(tool);
        if (ability == null) return null;
        return state.getToolModifiedState(context(level, pos, player, stack), ability, false);
    }

    /** A legacy block's override, called by NeoForge: the context's parts and the ability's Forge 36 tool type (null for an ability 1.16 did not have). */
    public static net.minecraft.world.level.Level contextLevel(net.minecraft.world.item.context.UseOnContext context) {
        return context.getLevel();
    }

    public static BlockPos contextPos(net.minecraft.world.item.context.UseOnContext context) {
        return context.getClickedPos();
    }

    public static Player contextPlayer(net.minecraft.world.item.context.UseOnContext context) {
        return context.getPlayer();
    }

    public static ItemStack contextStack(net.minecraft.world.item.context.UseOnContext context) {
        return context.getItemInHand();
    }

    public static ToolType1165 toolTypeOf(net.neoforged.neoforge.common.ItemAbility ability) {
        if (ability == net.neoforged.neoforge.common.ItemAbilities.AXE_STRIP) return ToolType1165.AXE;
        if (ability == net.neoforged.neoforge.common.ItemAbilities.SHOVEL_FLATTEN) return ToolType1165.SHOVEL;
        if (ability == net.neoforged.neoforge.common.ItemAbilities.HOE_TILL) return ToolType1165.HOE;
        return null;
    }

    /** Forge 36's {@code BlockToolInteractEvent.getToolType()}. */
    public static ToolType1165 toolType(net.neoforged.neoforge.event.level.BlockEvent.BlockToolModificationEvent event) {
        return toolTypeOf(event.getItemAbility());
    }

    /**
     * Forge 36's {@code IForgeBlock.getToolModifiedState} default, for a legacy override's super call: the axe strips (vanilla's table), the shovel makes a
     * path, the hoe tills grass, paths and dirt to farmland and coarse dirt to dirt (1.16's table, without 1.17's air check above).
     */
    public static BlockState baseToolModifiedState(Block block, BlockState state, net.minecraft.world.level.Level level, BlockPos pos, Player player,
                                                   ItemStack stack, ToolType1165 tool) {
        if (tool == ToolType1165.AXE) return AxeItem.getAxeStrippingState(state);
        if (tool == ToolType1165.SHOVEL) return ShovelItem.getShovelPathingState(state);
        if (tool == ToolType1165.HOE) {
            Block b = state.getBlock();
            if (b == net.minecraft.world.level.block.Blocks.GRASS_BLOCK || b == net.minecraft.world.level.block.Blocks.DIRT_PATH
                    || b == net.minecraft.world.level.block.Blocks.DIRT) return net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState();
            if (b == net.minecraft.world.level.block.Blocks.COARSE_DIRT) return net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
        }
        return null;
    }

    /** {@code block.getToolModifiedState(state, world, pos, player, stack, toolType)} called on a block: NeoForge's question, which reaches an override. */
    public static BlockState blockToolModifiedState(Block block, BlockState state, net.minecraft.world.level.Level level, BlockPos pos, Player player,
                                                    ItemStack stack, ToolType1165 tool) {
        net.neoforged.neoforge.common.ItemAbility ability = abilityOf(tool);
        if (ability == null) return null;
        return block.getToolModifiedState(state, context(level, pos, player, stack), ability, false);
    }

    private static net.neoforged.neoforge.common.ItemAbility abilityOf(ToolType1165 tool) {
        if (tool == ToolType1165.AXE) return net.neoforged.neoforge.common.ItemAbilities.AXE_STRIP;
        if (tool == ToolType1165.SHOVEL) return net.neoforged.neoforge.common.ItemAbilities.SHOVEL_FLATTEN;
        if (tool == ToolType1165.HOE) return net.neoforged.neoforge.common.ItemAbilities.HOE_TILL;
        return null;
    }

    private static net.minecraft.world.item.context.UseOnContext context(net.minecraft.world.level.Level level, BlockPos pos, Player player, ItemStack stack) {
        net.minecraft.world.phys.BlockHitResult hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos),
                net.minecraft.core.Direction.UP, pos, false);
        return new net.minecraft.world.item.context.UseOnContext(level, player, net.minecraft.world.InteractionHand.MAIN_HAND,
                stack == null ? ItemStack.EMPTY : stack, hit);
    }

    // ------------------------------------------------------------------ digger block sets

    /** The block sets of Forge 36 {@code ToolItem}s, in the order they were first given: set {@code i} is the tag {@link #diggerTag}{@code (i)}. */
    private static final List<Set<Block>> DIGGER_SETS = new ArrayList<>();

    /**
     * {@code new ToolItem(damage, speed, tier, Set<Block> effectiveBlocks, props)} (1.17: a block tag; 1.21.1: a {@code TagKey}): the set becomes a block tag
     * of the generated data pack ({@code legacyconnector:forge36_digger_<n>}), so the item's {@link Tool} component mines those blocks at the tier's
     * speed as {@code ToolItem.getDestroySpeed} did. Items that share one set (a mod's static field) share one tag. The set is read when the data pack is
     * built, so blocks a mod adds to it later are in; 1.21.1 also makes them correct for drops, which Forge 36 left to the tier and tool type.
     */
    public static TagKey<Block> diggerBlocks(Set<Block> blocks) {
        synchronized (DIGGER_SETS) {
            for (int i = 0; i < DIGGER_SETS.size(); i++) if (DIGGER_SETS.get(i) == blocks) return diggerTag(i);
            DIGGER_SETS.add(blocks == null ? Set.of() : blocks);
            contribute();
            return diggerTag(DIGGER_SETS.size() - 1);
        }
    }

    private static TagKey<Block> diggerTag(int i) {
        return BlockTags.create(ResourceLocation.fromNamespaceAndPath("legacyconnector", "forge36_digger_" + i));
    }

    // ------------------------------------------------------------------ mining tags

    private static void contribute() {
        if (contributing) return;
        synchronized (Harvest1165.class) {
            if (contributing) return;
            contributing = true;
            GeneratedPack.addContributor(Harvest1165::tags);
        }
    }

    /** The mining and tier tags of the blocks built with recorded properties (or answering through a legacy override). */
    private static void tags(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        Map<String, Set<String>> tags = new LinkedHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            Harvest recorded = BLOCKS.get(block.properties());
            boolean overrides = override(block.getClass(), "getHarvestTool", BlockState.class) != null
                    || override(block.getClass(), "getHarvestLevel", BlockState.class) != null;
            if (recorded == null && !overrides) continue;
            ToolType1165 tool;
            int level;
            try {
                BlockState state = block.defaultBlockState();
                tool = getHarvestTool(block, state);
                level = getHarvestLevel(block, state);
            } catch (RuntimeException | LinkageError e) {
                continue;   // a harvest rule that needs a world: no tags
            }
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            TagKey<Block> mineable = tool == null ? null : mineable(tool);
            if (mineable != null) tags.computeIfAbsent(mineable.location().toString(), k -> new TreeSet<>()).add(id);
            if (level > 0) tags.computeIfAbsent(NEEDS[Math.min(level, 4)], k -> new TreeSet<>()).add(id);
        }
        synchronized (DIGGER_SETS) {
            for (int i = 0; i < DIGGER_SETS.size(); i++) {
                Set<String> ids = tags.computeIfAbsent(diggerTag(i).location().toString(), k -> new TreeSet<>());
                for (Object o : DIGGER_SETS.get(i).toArray()) {
                    if (o instanceof Block b) {
                        ResourceLocation key = BuiltInRegistries.BLOCK.getKey(b);
                        if (key != null && BuiltInRegistries.BLOCK.containsKey(key)) ids.add(key.toString());
                    }
                }
            }
        }
        for (var e : tags.entrySet()) {
            ResourceLocation rl = ResourceLocation.parse(e.getKey());
            JsonObject json = new JsonObject();
            json.addProperty("replace", false);
            JsonArray values = new JsonArray();
            e.getValue().forEach(values::add);
            json.add("values", values);
            byte[] bytes = json.toString().getBytes(StandardCharsets.UTF_8);
            out.put("data/" + rl.getNamespace() + "/tags/block/" + rl.getPath() + ".json", () -> bytes);
        }
    }
}
