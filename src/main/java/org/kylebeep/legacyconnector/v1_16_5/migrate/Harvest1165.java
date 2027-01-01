package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import java.lang.invoke.MethodHandle;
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
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201;

/**
 * Forge 36's harvest tools and levels (forward stage A1), translated into what 1.17+ uses instead:
 * <ul>
 *   <li>a block's {@code harvestTool(ToolType)} / {@code harvestLevel(int)} become the mining tags ({@code minecraft:mineable/<tool>}) and the tier tags
 *       ({@code minecraft:needs_<tier>_tool}) of every block built with those properties, in the generated data pack (a block's own override of
 *       {@code getHarvestTool}/{@code getHarvestLevel} is asked for its default state);</li>
 *   <li>an item's {@code addToolType(ToolType, level)} and a digger's block set become its {@link Tool} component ({@link #legacyTool}): Forge 36's drop
 *       rule per tool type and level, and a digger's speed on its tool types' blocks and its block set;</li>
 *   <li>an item class's own {@code getHarvestLevel(stack, tool, player, state)} (a tool whose level depends on the stack: a head, a mode, a charge) decides
 *       at the harvest check ({@link #onHarvestCheck});</li>
 *   <li>the Forge 36 queries ({@code getHarvestTool}, {@code getToolTypes}, {@code getHarvestLevel}, {@code isToolEffective}) answer from that record, or
 *       from the tags for blocks no legacy mod made, and call a legacy class's own override when it has one.</li>
 * </ul>
 */
public final class Harvest1165 {
    private Harvest1165() {}

    private record Harvest(ToolType1165 tool, int level) {}

    private static final Map<BlockBehaviour.Properties, Harvest> BLOCKS = Collections.synchronizedMap(new WeakHashMap<>());
    /** What a mod wrote into a block's own {@code harvestTool} and {@code harvestLevel}; not by properties, which blocks may share. */
    private static final Map<Block, Harvest> BLOCK_FIELDS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Item.Properties, Map<ToolType1165, Integer>> ITEM_PROPERTIES = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<Item, Map<ToolType1165, Integer>> ITEMS = Collections.synchronizedMap(new WeakHashMap<>());
    /** Vanilla tool items {@link #itemMade} saw before their tier was set: the type whose level {@link #tools} adds once it is. */
    private static final Map<Item, ToolType1165> TIER_PENDING = Collections.synchronizedMap(new WeakHashMap<>());

    /** {@link #ITEMS}' entry of the item, with the vanilla type's tier level once the item is built (see {@link #TIER_PENDING}). */
    private static Map<ToolType1165, Integer> tools(Item item) {
        if (!TIER_PENDING.isEmpty() && item instanceof TieredItem tiered && tiered.getTier() != null) {
            ToolType1165 vanilla = TIER_PENDING.remove(item);
            if (vanilla != null) {
                Map<ToolType1165, Integer> own = new LinkedHashMap<>(ITEMS.getOrDefault(item, Map.of()));
                own.put(vanilla, tierLevel(tiered));
                ITEMS.put(item, Map.copyOf(own));
            }
        }
        return ITEMS.get(item);
    }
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

    /** {@code Properties.copy(block)}: Forge 36's copy took the source's harvest tool and level along (a mod's slab, stairs and wall of its own ore or stone). */
    public static void copied(BlockBehaviour.Properties from, BlockBehaviour.Properties to) {
        Harvest h = BLOCKS.get(from);
        if (h != null) BLOCKS.put(to, h);
    }

    public static ToolType1165 getHarvestTool(BlockBehaviour.Properties p) {
        Harvest h = BLOCKS.get(p);
        return h == null ? null : h.tool();
    }

    public static int getHarvestLevel(BlockBehaviour.Properties p) {
        Harvest h = BLOCKS.get(p);
        return h == null ? -1 : h.level();
    }

    /** A write of the private {@code Properties.harvestTool}. */
    public static void setPropertiesHarvestTool(BlockBehaviour.Properties p, ToolType1165 tool) {
        harvestTool(p, tool);
    }

    /** A write of the private {@code Properties.harvestLevel}. */
    public static void setPropertiesHarvestLevel(BlockBehaviour.Properties p, int level) {
        harvestLevel(p, level);
    }

    // ------------------------------------------------------------------ blocks and states

    /** The recorded tool and level: the block's own fields when a mod wrote them, else its properties'; null for a block no legacy mod made or changed. */
    private static Harvest harvest(Block block) {
        Harvest own = BLOCK_FIELDS.get(block);
        return own != null ? own : BLOCKS.get(block.properties());
    }

    /** A read of Forge 36's private {@code Block.harvestTool}: the field, not what an override of {@code getHarvestTool} answers. */
    public static ToolType1165 blockHarvestTool(Block block) {
        return baseHarvestTool(block, block.defaultBlockState());
    }

    public static int blockHarvestLevel(Block block) {
        return baseHarvestLevel(block, block.defaultBlockState());
    }

    /** A write of the field, which keeps the block's level; the mining tags follow it. */
    public static void setBlockHarvestTool(Block block, ToolType1165 tool) {
        BLOCK_FIELDS.put(block, new Harvest(tool, blockHarvestLevel(block)));
        contribute();
    }

    public static void setBlockHarvestLevel(Block block, int level) {
        BLOCK_FIELDS.put(block, new Harvest(blockHarvestTool(block), level));
        contribute();
    }

    /** {@code state.is(tag)}; while mods load no tag is bound, and a block of the game answers from the game's own tag files. */
    private static boolean tagged(Block block, BlockState state, TagKey<Block> tag) {
        if (state.is(tag)) return true;
        if (BuiltInRegistries.BLOCK.getTag(tag).map(t -> t.size() > 0).orElse(false)) return false;
        ResourceLocation id = BuiltInRegistries.BLOCK.getKey(block);
        return id.getNamespace().equals("minecraft") && org.kylebeep.legacyconnector.core.VanillaBlockTags.contains(tag.location().toString(), id);
    }

    /** Forge 36's {@code IForgeBlock.getHarvestTool(state)} default: the properties' tool; for a block no legacy mod made, the tool of its mining tag. */
    public static ToolType1165 baseHarvestTool(Block block, BlockState state) {
        Harvest h = harvest(block);
        if (h != null) return h.tool();
        if (ofOldMod(block)) return null;   // it named no tool; its mining tags come from its material
        if (tagged(block, state, BlockTags.MINEABLE_WITH_PICKAXE)) return ToolType1165.PICKAXE;
        if (tagged(block, state, BlockTags.MINEABLE_WITH_AXE)) return ToolType1165.AXE;
        if (tagged(block, state, BlockTags.MINEABLE_WITH_SHOVEL)) return ToolType1165.SHOVEL;
        if (tagged(block, state, BlockTags.MINEABLE_WITH_HOE)) return ToolType1165.HOE;
        return null;
    }

    private static boolean ofOldMod(Block block) {
        return org.kylebeep.legacyconnector.v1_20_1.Forge1201Runtime.upTo1165(BuiltInRegistries.BLOCK.getKey(block).getNamespace());
    }

    public static int baseHarvestLevel(Block block, BlockState state) {
        Harvest h = harvest(block);
        if (h != null) return h.level();
        if (ofOldMod(block)) return -1;
        if (tagged(block, state, BlockTags.NEEDS_DIAMOND_TOOL)) return 3;
        if (tagged(block, state, BlockTags.NEEDS_IRON_TOOL)) return 2;
        if (tagged(block, state, BlockTags.NEEDS_STONE_TOOL)) return 1;
        return baseHarvestTool(block, state) != null ? 0 : -1;
    }

    public static boolean baseIsToolEffective(Block block, BlockState state, ToolType1165 tool) {
        return tool != null && tool == getHarvestTool(block, state);
    }

    /** {@code block.getHarvestTool(state)}: the block's own override when a legacy class declares one. */
    public static ToolType1165 getHarvestTool(Block block, BlockState state) {
        MethodHandle m = override(block.getClass(), "getHarvestTool", ToolType1165.class, BlockState.class);
        return m != null ? (ToolType1165) invoke(m, block, state) : baseHarvestTool(block, state);
    }

    public static int getHarvestLevel(Block block, BlockState state) {
        MethodHandle m = override(block.getClass(), "getHarvestLevel", int.class, BlockState.class);
        return m != null ? (Integer) invoke(m, block, state) : baseHarvestLevel(block, state);
    }

    public static boolean isToolEffective(Block block, BlockState state, ToolType1165 tool) {
        MethodHandle m = override(block.getClass(), "isToolEffective", boolean.class, BlockState.class, ToolType1165.class);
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

    /**
     * Forge 36's {@code ForgeHooks.canHarvestBlock} for the held stack's own {@code getHarvestLevel} override: on a block that requires a tool and has a
     * harvest tool, a level of 0 or more decides against the block's harvest level. Null when that rule does not decide (no override, no harvest tool, a
     * negative level): the item's correct-tool answer stays, as Forge 36 fell back to {@code canHarvestBlock(stack, state)}.
     */
    static Boolean ownLevelHarvests(ItemStack stack, Player player, BlockState state) {
        if (stack.isEmpty() || !state.requiresCorrectToolForDrops()) return null;
        Item item = stack.getItem();
        if (override(item.getClass(), "getHarvestLevel", int.class, ItemStack.class, ToolType1165.class, Player.class, BlockState.class) == null) return null;
        ToolType1165 tool = getHarvestTool(state);
        if (tool == null) return null;
        int level = getHarvestLevel(item, stack, tool, player, state);
        return level < 0 ? null : level >= getHarvestLevel(state);
    }

    /** Game bus listener of the runtime, first in line: other mods' listeners see Forge 36's answer, as they did there. */
    public static void onHarvestCheck(net.neoforged.neoforge.event.entity.player.PlayerEvent.HarvestCheck event) {
        Boolean own = ownLevelHarvests(event.getEntity().getMainHandItem(), event.getEntity(), event.getTargetBlock());
        if (own == null) own = stateHarvests(event.getEntity().getMainHandItem(), event.getEntity(), event.getTargetBlock(), event.canHarvest());
        if (own == null) own = typeHarvests(event.getEntity().getMainHandItem(), event.getEntity(), event.getTargetBlock());
        if (own != null) event.setCanHarvest(own);
    }

    private static final ClassValue<Boolean> BY_STATE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return override(type, "getHarvestTool", ToolType1165.class, BlockState.class) != null
                    || override(type, "getHarvestLevel", int.class, BlockState.class) != null
                    || override(type, "isToolEffective", boolean.class, BlockState.class, ToolType1165.class) != null;
        }
    };

    /** Whether the block's class answers its tool, its level or {@code isToolEffective} itself: by the state, which the mining tags cannot say. */
    public static boolean answersByState(Block block) {
        return BY_STATE.get(block.getClass());
    }

    /**
     * Whether the mining tags cannot say which tool the block wants: it {@link #answersByState}, or a mod gave it a tool type of its own
     * ({@code harvestTool(ToolType.get("cutter"))}), for which there is no tag.
     */
    public static boolean beyondTags(Block block) {
        if (answersByState(block)) return true;
        Harvest h = harvest(block);
        return h != null && h.tool() != null && mineable(h.tool()) == null;
    }

    /**
     * The first rule of Forge's {@code ForgeHooks.canHarvestBlock} for an item with tool types: on a block that requires a tool and names one, a level of 0
     * or more for that type decides, and the item's own {@code canHarvestBlock} is not asked. Null when that rule does not decide. A block no old mod gave
     * a level has the tags of 1.21.1 for it, and a stack whose tool component was changed keeps what that says.
     */
    static Boolean typeHarvests(ItemStack stack, Player player, BlockState state) {
        if (stack.isEmpty() || !state.requiresCorrectToolForDrops()) return null;
        Item item = stack.getItem();
        if (tools(item) == null || !java.util.Objects.equals(stack.get(DataComponents.TOOL), item.components().get(DataComponents.TOOL))) return null;
        ToolType1165 tool = getHarvestTool(state);
        if (tool == null) return null;
        int level = getHarvestLevel(item, stack, tool, player, state);
        if (level < 0) return null;
        return harvest(state.getBlock()) != null ? level >= getHarvestLevel(state) : !state.is(incorrectFor(level));
    }

    /**
     * Forge's {@code ForgeHooks.canHarvestBlock} (the same from 1.14.4 to 1.16.5) for a block {@link #beyondTags}: the state's tool and level
     * against the stack's level for that tool. Without a tool, or when the stack has none of that type, the item decided: a pickaxe by the block's material,
     * the other diggers of the game refused. Null when the item is none of these: {@code now}, its own answer, stays.
     */
    static Boolean stateHarvests(ItemStack stack, Player player, BlockState state, boolean now) {
        if (stack.isEmpty() || !state.requiresCorrectToolForDrops() || !beyondTags(state.getBlock())) return null;
        Item item = stack.getItem();
        ToolType1165 tool = getHarvestTool(state);
        if (tool != null) {
            int level = getHarvestLevel(item, stack, tool, player, state);
            if (level >= 0) return level >= getHarvestLevel(state);
        }
        Tool component = stack.get(DataComponents.TOOL);
        if (vanillaTool(item) == null || component == null || component.isCorrectForDrops(state) != now) return null;   // an answer of the item's own
        if (!(item instanceof PickaxeItem pickaxe)) return false;
        return tool == ToolType1165.PICKAXE ? tierLevel(pickaxe) >= getHarvestLevel(state) : pickaxeMaterial(state);
    }

    /** 1.16's {@code PickaxeItem}: stone, metal and heavy metal. */
    private static boolean pickaxeMaterial(BlockState state) {
        LegacyMaterial1192 material = Materials1192.getMaterial(state);
        return material == LegacyMaterial1192.STONE || material == LegacyMaterial1192.METAL || material == LegacyMaterial1192.HEAVY_METAL;
    }

    /** 1.16's {@code AxeItem.DIGGABLE_MATERIALS}. */
    private static boolean axeMaterial(BlockState state) {
        LegacyMaterial1192 material = Materials1192.getMaterial(state);
        return material == LegacyMaterial1192.WOOD || material == LegacyMaterial1192.NETHER_WOOD || material == LegacyMaterial1192.PLANT
                || material == LegacyMaterial1192.REPLACEABLE_PLANT || material == LegacyMaterial1192.BAMBOO || material == LegacyMaterial1192.VEGETABLE;
    }

    /**
     * Forge 36's {@code ToolItem.getDestroySpeed} for a block {@link #beyondTags}: the tier's speed when one of the stack's types is effective on
     * the state, when the block is in the item's set, or for the material a pickaxe or an axe digs anyway; else 1. {@code now} stays for an item without
     * tool types and for one that answers its speed itself.
     */
    public static float stateSpeed(ItemStack stack, BlockState state, float now) {
        if (!(stack.getItem() instanceof net.minecraft.world.item.DiggerItem item)) return now;
        Tool component = stack.get(DataComponents.TOOL);
        if (component == null || component.getMiningSpeed(state) != now) return now;
        Set<ToolType1165> types = getToolTypes(stack);
        if (types.isEmpty()) return now;
        boolean fast = item instanceof PickaxeItem && pickaxeMaterial(state) || item instanceof AxeItem && axeMaterial(state);
        for (ToolType1165 type : types) fast |= isToolEffective(state, type);
        if (!fast) {
            Set<Block> own = legacyBlockSet(item);
            fast = own != null && own.contains(state.getBlock());
        }
        return fast ? item.getTier().getSpeed() : 1.0F;
    }

    // ------------------------------------------------------------------ items

    /** {@code Item.Properties.addToolType(tool, level)}: recorded for the Forge 36 queries and the item's {@link Tool} component. */
    public static Item.Properties addToolType(Item.Properties p, ToolType1165 tool, int level) {
        ITEM_PROPERTIES.computeIfAbsent(p, k -> new LinkedHashMap<>()).put(tool, level);
        return p;
    }

    /** A read of the private {@code Item.Properties.toolClasses}: the live map, so a type put into it is one the item gets. */
    public static Map<ToolType1165, Integer> propertiesToolClasses(Item.Properties p) {
        return ITEM_PROPERTIES.computeIfAbsent(p, k -> new LinkedHashMap<>());
    }

    public static void setPropertiesToolClasses(Item.Properties p, Map<ToolType1165, Integer> tools) {
        if (tools == null) ITEM_PROPERTIES.remove(p);
        else ITEM_PROPERTIES.put(p, tools);
    }

    /** Items whose {@link Tool} component {@link #onModifyDefaultComponents} replaces with {@link #legacyTool}. */
    private static final Set<Item> LEGACY_TOOLS = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    /**
     * Called when an item is built ({@code Item} constructor, after the 1.21.1 constructors wrote their {@link Tool} component): its properties' tool types
     * become the item's. Forge 36's {@code PickaxeItem}, {@code AxeItem}, {@code ShovelItem} and {@code HoeItem} constructors added their own type at the
     * tier's level last ({@code addToolType}), so a vanilla tool class keeps that type next to those the mod gave. An item with tool types, or a digger
     * made from a 1.16 block set ({@link #diggerBlocks}), gets the Forge 36 tool component.
     */
    public static void itemMade(Item item, Item.Properties p) {
        Isters1165.itemMade(item, p);
        if (ITEM_PROPERTIES.isEmpty() && !diggersMade) return;
        Map<ToolType1165, Integer> tools = ITEM_PROPERTIES.get(p);
        if (tools != null && !tools.isEmpty()) {
            Map<ToolType1165, Integer> own = new LinkedHashMap<>(tools);
            ToolType1165 vanilla = vanillaTool(item);
            // the hook runs at the end of Item's constructor: a TieredItem has not stored its tier yet (Psi's ItemPsimetalShovel threw here), so the
            // vanilla type's level is put in on the first read (tools(item))
            if (vanilla != null && ((TieredItem) item).getTier() == null) TIER_PENDING.put(item, vanilla);
            else if (vanilla != null) own.put(vanilla, tierLevel((TieredItem) item));
            ITEMS.put(item, Map.copyOf(own));
            LEGACY_TOOLS.add(item);
        } else if (legacyDigger(item)) {
            LEGACY_TOOLS.add(item);
        }
    }

    /** The Forge 36 block set a digger was built from (the mod's own set object), or null for any other item. */
    public static Set<Block> legacyBlockSet(Item item) {
        Tool tool = item.components().get(DataComponents.TOOL);
        if (tool == null) return null;
        for (Tool.Rule r : tool.rules()) {
            Optional<TagKey<Block>> tag = r.blocks().unwrapKey();
            if (tag.isEmpty() || !isDiggerTag(tag.get())) continue;
            String path = tag.get().location().getPath();
            try {
                int n = Integer.parseInt(path.substring(DIGGER_PREFIX.length()));
                synchronized (DIGGER_SETS) {
                    if (n >= 0 && n < DIGGER_SETS.size()) return DIGGER_SETS.get(n);
                }
            } catch (NumberFormatException ignored) {
                // another tag with the prefix: not one of the layer's
            }
        }
        return null;
    }

    /** A {@code DiggerItem} built from a Forge 36 block set: its constructor's rules name a {@code forge36_digger_} tag. */
    private static boolean legacyDigger(Item item) {
        if (!(item instanceof net.minecraft.world.item.DiggerItem)) return false;
        Tool tool = item.components().get(DataComponents.TOOL);
        if (tool == null) return false;
        for (Tool.Rule r : tool.rules()) {
            Optional<TagKey<Block>> tag = r.blocks().unwrapKey();
            if (tag.isPresent() && isDiggerTag(tag.get())) return true;
        }
        return false;
    }

    /** Mod bus listener of the runtime: the Forge 36 tool component of every item {@link #itemMade} found, as the item's default (a native mod's way). */
    public static void onModifyDefaultComponents(net.neoforged.neoforge.event.ModifyDefaultComponentsEvent event) {
        List<Item> items;
        synchronized (LEGACY_TOOLS) {
            items = new ArrayList<>(LEGACY_TOOLS);
        }
        for (Item item : items) {
            Map<ToolType1165, Integer> types = tools(item);
            Tool tool = legacyTool(item, types == null ? Map.of() : types, item.components().get(DataComponents.TOOL));
            event.modify(item, b -> b.set(DataComponents.TOOL, tool));
        }
    }

    /**
     * The {@link Tool} component of a Forge 36 item with these tool types and levels (its {@code current} component is the one its 1.21.1 constructor wrote).
     * Drops: Forge 36's {@code ForgeHooks.canHarvestBlock} let a tool type's level decide on that type's blocks ({@code level >= harvestLevel}); one rule
     * per type, its mineable tag less the blocks its level is incorrect for (the {@code needs_*_tool} tags the harvest levels became). Blocks of no type of
     * the item fell to {@code isCorrectToolForDrops}, false for a Forge 36 {@code ToolItem}: a digger's own rules no longer decide drops (1.21.1 made its
     * block set correct for drops). Speed: a {@code ToolItem} mined at its tier's speed where one of its types is effective (Forge 36's
     * {@code isToolEffective}: the block's harvest tool, never the pickaxe on redstone ore, redstone lamps and obsidian) or the block is in its set; any
     * other item kept its own speed (no type rule), and other rules the item had (a sword's cobweb) stay.
     */
    static Tool legacyTool(Item item, Map<ToolType1165, Integer> tools, Tool current) {
        List<Tool.Rule> rules = new ArrayList<>();
        boolean digger = item instanceof net.minecraft.world.item.DiggerItem;
        Optional<Float> speed = digger ? Optional.of(((TieredItem) item).getTier().getSpeed()) : Optional.empty();
        var blocks = BuiltInRegistries.BLOCK.asLookup();
        for (var e : tools.entrySet()) {
            TagKey<Block> mineable = mineable(e.getKey());
            if (mineable == null || e.getValue() < 0) continue;
            var typeBlocks = BuiltInRegistries.BLOCK.getOrCreateTag(mineable);
            rules.add(new Tool.Rule(new net.neoforged.neoforge.registries.holdersets.AndHolderSet<>(typeBlocks,
                    new net.neoforged.neoforge.registries.holdersets.NotHolderSet<>(blocks, BuiltInRegistries.BLOCK.getOrCreateTag(incorrectFor(e.getValue())))),
                    Optional.empty(), Optional.of(true)));
        }
        for (var e : tools.entrySet()) {
            TagKey<Block> mineable = mineable(e.getKey());
            if (!digger || mineable == null) continue;
            net.minecraft.core.HolderSet<Block> effective = BuiltInRegistries.BLOCK.getOrCreateTag(mineable);
            if (e.getKey() == ToolType1165.PICKAXE) {
                effective = new net.neoforged.neoforge.registries.holdersets.AndHolderSet<>(effective, new net.neoforged.neoforge.registries.holdersets.NotHolderSet<>(
                        blocks, net.minecraft.core.HolderSet.direct(Block::builtInRegistryHolder, net.minecraft.world.level.block.Blocks.REDSTONE_ORE,
                                net.minecraft.world.level.block.Blocks.REDSTONE_LAMP, net.minecraft.world.level.block.Blocks.OBSIDIAN)));
            }
            rules.add(new Tool.Rule(effective, speed, Optional.empty()));
        }
        float defaultSpeed = 1.0F;
        int damage = 1;
        if (current != null) {
            defaultSpeed = current.defaultMiningSpeed();
            damage = current.damagePerBlock();
            for (Tool.Rule r : current.rules()) {
                if (!digger) rules.add(r);
                else if (r.speed().isPresent()) rules.add(new Tool.Rule(r.blocks(), r.speed(), Optional.empty()));
            }
        }
        return new Tool(rules, defaultSpeed, damage);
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

    /** The Forge 36 level of a tier: its own, or by the blocks it cannot mine (1.20.5 dropped the number). */
    private static int tierLevel(TieredItem item) {
        java.util.OptionalInt declared = org.kylebeep.legacyconnector.v1_20_1.migrate.EntityCompat.declaredTierLevel(item.getTier());
        if (declared.isPresent()) return declared.getAsInt();
        TagKey<Block> incorrect = item.getTier().getIncorrectBlocksForDrops();
        if (incorrect.equals(BlockTags.INCORRECT_FOR_NETHERITE_TOOL)) return 4;
        if (incorrect.equals(BlockTags.INCORRECT_FOR_DIAMOND_TOOL)) return 3;
        if (incorrect.equals(BlockTags.INCORRECT_FOR_IRON_TOOL)) return 2;
        if (incorrect.equals(BlockTags.INCORRECT_FOR_STONE_TOOL)) return 1;
        return 0;
    }

    private static final Map<Item, ToolClasses> TOOL_CLASSES = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * Forge 36's {@code Item.toolClasses}, the item's tool types and their levels, which 1.16 mods read by reflection and added to (a mod giving every
     * sword a {@code sword} type for its own blocks): a {@code HashMap}, as Forge's was, holding what {@link #baseToolTypes} answers (the properties'
     * types, or a vanilla digger's own) and writing through to it, so a type put in is one the item has from then on. The item's tool component was
     * made at registration and stays as it is; Forge 36's harvest hooks read the types.
     */
    public static java.util.HashMap<ToolType1165, Integer> toolClasses(Item item) {
        if (item == null) return new java.util.HashMap<>();
        return TOOL_CLASSES.computeIfAbsent(item, ToolClasses::new);
    }

    private static final class ToolClasses extends java.util.HashMap<ToolType1165, Integer> {
        private final java.lang.ref.WeakReference<Item> item;

        ToolClasses(Item item) {
            this.item = new java.lang.ref.WeakReference<>(item);
            Map<ToolType1165, Integer> own = tools(item);
            if (own != null) super.putAll(own);
            else {
                ToolType1165 vanilla = vanillaTool(item);
                if (vanilla != null) super.put(vanilla, tierLevel((TieredItem) item));
            }
        }

        private void written() {
            Item i = item.get();
            if (i != null) ITEMS.put(i, Map.copyOf(this));
        }

        @Override
        public Integer put(ToolType1165 key, Integer value) {
            Integer was = super.put(key, value);
            written();
            return was;
        }

        @Override
        public void putAll(Map<? extends ToolType1165, ? extends Integer> m) {
            super.putAll(m);
            written();
        }

        @Override
        public Integer remove(Object key) {
            Integer was = super.remove(key);
            written();
            return was;
        }

        @Override
        public void clear() {
            super.clear();
            written();
        }
    }

    /** Forge 36's {@code IForgeItem.getToolTypes(stack)} default: the properties' tool types (vanilla diggers got theirs from Forge's patches). */
    public static Set<ToolType1165> baseToolTypes(Item item, ItemStack stack) {
        Map<ToolType1165, Integer> tools = tools(item);
        if (tools != null) return tools.keySet();
        ToolType1165 vanilla = vanillaTool(item);
        return vanilla == null ? Set.of() : Set.of(vanilla);
    }

    public static int baseHarvestLevel(Item item, ItemStack stack, ToolType1165 tool, Player player, BlockState state) {
        Map<ToolType1165, Integer> tools = tools(item);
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
        MethodHandle m = override(item.getClass(), "getToolTypes", Set.class, ItemStack.class);
        return m != null ? (Set<ToolType1165>) invoke(m, item, stack) : baseToolTypes(item, stack);
    }

    public static int getHarvestLevel(Item item, ItemStack stack, ToolType1165 tool, Player player, BlockState state) {
        MethodHandle m = override(item.getClass(), "getHarvestLevel", int.class, ItemStack.class, ToolType1165.class, Player.class, BlockState.class);
        return m != null ? (Integer) invoke(m, item, stack, tool, player, state) : baseHarvestLevel(item, stack, tool, player, state);
    }

    /**
     * NeoForge's {@code item.canPerformAction(stack, ability)} for an item Forge 36 code gave tool types (its properties' {@code addToolType}, or its own
     * {@code getToolTypes(stack)} override): a dig ability whose tool type the stack has. 1.21.1 decides shears drops (leaves, grass, cobwebs, vines)
     * by {@code shears_dig}, where 1.16 matched the shears item, and a 1.16 mod with its own tool type {@code "shears"} (a multi-tool's shearing
     * mode) made such tables accept its items through that type. Other items, and every other ability, answer as NeoForge's default (false).
     */
    public static boolean canPerformAction(Item item, ItemStack stack, net.neoforged.neoforge.common.ItemAbility ability) {
        ToolType1165 type = digType(ability);
        if (type == null) return false;
        MethodHandle own = override(item.getClass(), "getToolTypes", Set.class, ItemStack.class);
        if (own != null && !Set.class.isAssignableFrom(own.type().returnType())) own = null;
        if (own == null && !ITEMS.containsKey(item)) return false;
        Set<?> types = own != null ? (Set<?>) invoke(own, item, stack) : baseToolTypes(item, stack);
        return types != null && types.contains(type);
    }

    /** The Forge 36 tool type a NeoForge dig ability stands for, or null. */
    static ToolType1165 digType(net.neoforged.neoforge.common.ItemAbility ability) {
        if (ability == net.neoforged.neoforge.common.ItemAbilities.SHEARS_DIG) return ToolType1165.get("shears");
        if (ability == net.neoforged.neoforge.common.ItemAbilities.PICKAXE_DIG) return ToolType1165.PICKAXE;
        if (ability == net.neoforged.neoforge.common.ItemAbilities.AXE_DIG) return ToolType1165.AXE;
        if (ability == net.neoforged.neoforge.common.ItemAbilities.SHOVEL_DIG) return ToolType1165.SHOVEL;
        if (ability == net.neoforged.neoforge.common.ItemAbilities.HOE_DIG) return ToolType1165.HOE;
        return null;
    }

    public static Set<ToolType1165> getToolTypes(ItemStack stack) {
        return getToolTypes(stack.getItem(), stack);
    }

    public static int getHarvestLevel(ItemStack stack, ToolType1165 tool, Player player, BlockState state) {
        return getHarvestLevel(stack.getItem(), stack, tool, player, state);
    }

    // ------------------------------------------------------------------ legacy overrides

    private record Key(Class<?> owner, String name) {}

    private static final Map<Key, Optional<MethodHandle>> OVERRIDES = new ConcurrentHashMap<>();

    /** The method a legacy (non-Minecraft) class of {@code cls}'s hierarchy declares with that name, return type and parameters, or null. */
    static MethodHandle override(Class<?> cls, String name, Class<?> returns, Class<?>... params) {
        return OVERRIDES.computeIfAbsent(new Key(cls, name), k -> {
            for (Class<?> c = cls; c != null && c != Object.class; c = c.getSuperclass()) {
                if (c.getName().startsWith("net.minecraft.")) break;
                MethodHandle m = OwnMethods1201.declared(c, name, returns, params);
                if (m != null) return Optional.of(m);
            }
            return Optional.empty();
        }).orElse(null);
    }

    static Object invoke(MethodHandle m, Object receiver, Object... args) {
        return OwnMethods1201.invoke(m, receiver, args);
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
     * main hand; a tool type 1.21.1 has no ability for (the pickaxe, a mod's own) is asked under an ability of its own ({@link #abilityOf}), so the event and
     * a block's override see it as they did.
     */
    public static BlockState toolModifiedState(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, Player player, ItemStack stack,
                                               ToolType1165 tool) {
        net.neoforged.neoforge.common.ItemAbility ability = abilityOf(tool);
        if (ability == null) return null;
        return state.getToolModifiedState(context(level, pos, player, stack), ability, false);
    }

    /**
     * NeoForge's {@code getToolModifiedState(state, context, ability, simulate)} of a block class with a Forge 36 override ({@code self:} row of
     * mc-bridges.tsv): for the three abilities 1.16 had (strip, flatten, till) and those that stand for another tool type the override answers with the context's parts and the ability's tool type,
     * a simulated question as a real one (Forge 36 asked one question, whose answer is the state; the flag has no place in it); any other ability
     * (1.17's scraping, waxing off, dousing and NeoForge's own) is answered by the game without the override, as 1.16 never asked it. The ability is
     * typed Object: the generated bridge passes a parameter of a class outside Minecraft as Object.
     */
    public static BlockState toolModifiedByOverride(Object self, BlockState state, net.minecraft.world.item.context.UseOnContext context,
                                                    Object abilityObject, boolean simulate) {
        net.neoforged.neoforge.common.ItemAbility ability = (net.neoforged.neoforge.common.ItemAbility) abilityObject;
        ToolType1165 type = toolTypeOf(ability);
        if (type != null) return ((Hooks1165.ToolModified) self).getToolModifiedState(state, context.getLevel(), context.getClickedPos(), context.getPlayer(),
                context.getItemInHand(), type);
        try {
            return (BlockState) GAME_TOOL_MODIFIED.get(self.getClass()).invoke(self, state, context, ability, simulate);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable e) {
            throw new IllegalStateException(e);
        }
    }

    /** NeoForge's {@code getToolModifiedState} above a class's topmost Forge 36 override. */
    private static final ClassValue<java.lang.invoke.MethodHandle> GAME_TOOL_MODIFIED = new ClassValue<>() {
        @Override
        protected java.lang.invoke.MethodHandle computeValue(Class<?> type) {
            return Hooks1165.aboveOverrides(type, "getToolModifiedState", java.lang.invoke.MethodType.methodType(BlockState.class, BlockState.class,
                    net.minecraft.world.item.context.UseOnContext.class, net.neoforged.neoforge.common.ItemAbility.class, boolean.class), Hooks1165.ToolModified.class);
        }
    };

    /** The Forge 36 tool type of a tool modification ability 1.16 had, or of one made by {@link #abilityOf}; else null. */
    public static ToolType1165 toolTypeOf(net.neoforged.neoforge.common.ItemAbility ability) {
        if (ability == net.neoforged.neoforge.common.ItemAbilities.AXE_STRIP) return ToolType1165.AXE;
        if (ability == net.neoforged.neoforge.common.ItemAbilities.SHOVEL_FLATTEN) return ToolType1165.SHOVEL;
        if (ability == net.neoforged.neoforge.common.ItemAbilities.HOE_TILL) return ToolType1165.HOE;
        return ability.name().startsWith(TOOL_TYPE) ? ToolType1165.get(ability.name().substring(TOOL_TYPE.length())) : null;
    }

    /** Forge 36's {@code BlockToolInteractEvent.getToolType()}. */
    public static ToolType1165 toolType(net.neoforged.neoforge.event.level.BlockEvent.BlockToolModificationEvent event) {
        return toolTypeOf(event.getItemAbility());
    }

    /**
     * Forge 36's {@code IForgeBlock.getToolModifiedState} default, for a legacy override's super call: the axe strips (vanilla's table), the shovel makes a
     * path, the hoe tills by {@link #tillables} (without 1.17's air check above).
     */
    public static BlockState baseToolModifiedState(Block block, BlockState state, net.minecraft.world.level.Level level, BlockPos pos, Player player,
                                                   ItemStack stack, ToolType1165 tool) {
        if (tool == ToolType1165.AXE) return AxeItem.getAxeStrippingState(state);
        if (tool == ToolType1165.SHOVEL) return ShovelItem.getShovelPathingState(state);
        if (tool == ToolType1165.HOE) return tillables().get(state.getBlock());
        return null;
    }

    private static volatile Map<Block, BlockState> tillables;

    /**
     * 1.14 to 1.16's {@code HoeItem.TILLABLES}, what a hoe makes of a block, which mods added their soils to. 1.21.1's map of that name holds other values and
     * NeoForge does not read it; {@link #onTill} answers a hoe for what mods changed here.
     */
    public static Map<Block, BlockState> tillables() {
        Map<Block, BlockState> map = tillables;
        if (map != null) return map;
        synchronized (Harvest1165.class) {
            if (tillables == null) tillables = new ConcurrentHashMap<>(gameTillables());
            return tillables;
        }
    }

    /** A write of {@code HoeItem.TILLABLES} (an access transformer or a mixin's setter). */
    public static void setTillables(Map<Block, BlockState> map) {
        tillables = map;
    }

    private static Map<Block, BlockState> gameTillables() {
        BlockState farmland = net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState();
        return Map.of(net.minecraft.world.level.block.Blocks.GRASS_BLOCK, farmland, net.minecraft.world.level.block.Blocks.DIRT_PATH, farmland,
                net.minecraft.world.level.block.Blocks.DIRT, farmland,
                net.minecraft.world.level.block.Blocks.COARSE_DIRT, net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState());
    }

    /**
     * Game bus listener, last in line: a hoe on a block whose entry a mod added to, changed in or took from {@link #tillables}. As in 1.16 other listeners come
     * first, a block's own override answers itself, and the hoe needs air above and any face but the lower one.
     */
    public static void onTill(net.neoforged.neoforge.event.level.BlockEvent.BlockToolModificationEvent event) {
        Map<Block, BlockState> map = tillables;
        if (map == null || event.getItemAbility() != net.neoforged.neoforge.common.ItemAbilities.HOE_TILL || event.getFinalState() != event.getState()) return;
        Block block = event.getState().getBlock();
        if (block instanceof Hooks1165.ToolModified) return;
        BlockState now = map.get(block);
        if (now == gameTillables().get(block)) return;
        net.minecraft.world.item.context.UseOnContext context = event.getContext();
        if (context.getClickedFace() == net.minecraft.core.Direction.DOWN || !context.getLevel().isEmptyBlock(context.getClickedPos().above())) return;
        if (now == null) event.setCanceled(true);
        else event.setFinalState(now);
    }

    /** {@code block.getToolModifiedState(state, world, pos, player, stack, toolType)} called on a block: NeoForge's question, which reaches an override. */
    public static BlockState blockToolModifiedState(Block block, BlockState state, net.minecraft.world.level.Level level, BlockPos pos, Player player,
                                                    ItemStack stack, ToolType1165 tool) {
        net.neoforged.neoforge.common.ItemAbility ability = abilityOf(tool);
        if (ability == null) return null;
        return block.getToolModifiedState(state, context(level, pos, player, stack), ability, false);
    }

    private static final String TOOL_TYPE = "legacyconnector:tool_type/";

    /** The ability a tool type is asked under: the game's for the axe, the shovel and the hoe, one named after the type for any other. */
    static net.neoforged.neoforge.common.ItemAbility abilityOf(ToolType1165 tool) {
        if (tool == ToolType1165.AXE) return net.neoforged.neoforge.common.ItemAbilities.AXE_STRIP;
        if (tool == ToolType1165.SHOVEL) return net.neoforged.neoforge.common.ItemAbilities.SHOVEL_FLATTEN;
        if (tool == ToolType1165.HOE) return net.neoforged.neoforge.common.ItemAbilities.HOE_TILL;
        return tool == null ? null : net.neoforged.neoforge.common.ItemAbility.get(TOOL_TYPE + tool.getName());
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
     * built, so blocks a mod adds to it later are in. The item's component is replaced by {@link #legacyTool}, where the set gives speed only, not drops.
     */
    public static TagKey<Block> diggerBlocks(Set<Block> blocks) {
        diggersMade = true;
        synchronized (DIGGER_SETS) {
            for (int i = 0; i < DIGGER_SETS.size(); i++) if (DIGGER_SETS.get(i) == blocks) return diggerTag(i);
            DIGGER_SETS.add(blocks == null ? Set.of() : blocks);
            contribute();
            return diggerTag(DIGGER_SETS.size() - 1);
        }
    }

    private static TagKey<Block> diggerTag(int i) {
        return BlockTags.create(ResourceLocation.fromNamespaceAndPath("legacyconnector", DIGGER_PREFIX + i));
    }

    private static final String DIGGER_PREFIX = "forge36_digger_";
    private static volatile boolean diggersMade;

    private static boolean isDiggerTag(TagKey<Block> tag) {
        return tag.location().getNamespace().equals("legacyconnector") && tag.location().getPath().startsWith(DIGGER_PREFIX);
    }

    // ------------------------------------------------------------------ mining tags

    /** Adds the tags to the generated data pack: a block that answers by method has no properties to do it. */
    public static void contribute() {
        if (contributing) return;
        synchronized (Harvest1165.class) {
            if (contributing) return;
            contributing = true;
            GeneratedPack.addContributor(Harvest1165::tags);
        }
    }

    /** The blocks whose recorded harvest level is higher than {@code level}. */
    public static List<net.minecraft.resources.ResourceLocation> blocksAbove(int level) {
        if (!contributing) return List.of();
        List<net.minecraft.resources.ResourceLocation> out = new ArrayList<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            Harvest recorded = harvest(block);
            boolean overrides = override(block.getClass(), "getHarvestLevel", int.class, BlockState.class) != null;
            if (recorded == null && !overrides) continue;
            try {
                if (getHarvestLevel(block, block.defaultBlockState()) > level) out.add(BuiltInRegistries.BLOCK.getKey(block));
            } catch (RuntimeException | LinkageError e) {
                // a harvest rule that needs a world: the mining tags leave the block out too
            }
        }
        return out;
    }

    /**
     * The mining and tier tags of one block: those of the tool and level it names, and for a block of a mod of 1.16.5 or older ({@code oldMod}) those of its
     * material. {@code PickaxeItem} dug stone, metal and heavy metal at its speed and was the correct tool for them at any level when the block named no
     * pickaxe level; {@code AxeItem} dug the wood and plant materials at its speed, but was not the correct tool for them, so a block that asks for one stays out.
     */
    static Set<String> tagsOf(Block block, boolean oldMod) {
        Set<String> out = new TreeSet<>();
        BlockState state = block.defaultBlockState();
        boolean overrides = override(block.getClass(), "getHarvestTool", ToolType1165.class, BlockState.class) != null
                || override(block.getClass(), "getHarvestLevel", int.class, BlockState.class) != null;
        if (overrides || harvest(block) != null) {
            try {
                ToolType1165 tool = getHarvestTool(block, state);
                int level = getHarvestLevel(block, state);
                TagKey<Block> mineable = tool == null ? null : mineable(tool);
                // without a tool of the game the level said nothing to the game's tools (ForgeHooks.canHarvestBlock)
                if (mineable != null) {
                    out.add(mineable.location().toString());
                    if (level > 0) out.add(NEEDS[Math.min(level, 4)]);
                }
            } catch (RuntimeException | LinkageError e) {
                return out;   // a harvest rule that needs a world: no tags
            }
        }
        if (!oldMod) return out;
        if (pickaxeMaterial(state)) out.add(BlockTags.MINEABLE_WITH_PICKAXE.location().toString());
        if (axeMaterial(state) && !state.requiresCorrectToolForDrops()) out.add(BlockTags.MINEABLE_WITH_AXE.location().toString());
        return out;
    }

    /** The mining and tier tags of the blocks built with recorded properties (or answering through a legacy override), and of old mods' blocks by material. */
    private static void tags(PackType type, Map<String, Supplier<byte[]>> out) {
        if (type != PackType.SERVER_DATA) return;
        Map<String, Set<String>> tags = new LinkedHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            String id = BuiltInRegistries.BLOCK.getKey(block).toString();
            for (String tag : tagsOf(block, ofOldMod(block))) tags.computeIfAbsent(tag, k -> new TreeSet<>()).add(id);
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
