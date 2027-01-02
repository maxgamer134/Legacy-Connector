package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;
import java.util.stream.Collectors;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.advancements.critereon.EnchantmentPredicate;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerListener;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.DiggerItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.component.ChargedProjectiles;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.SingleRecipeInput;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BubbleColumnBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoulFireBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BeehiveBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.ContainerOpenersCounter;
import net.minecraft.world.level.block.entity.EnderChestBlockEntity;
import net.minecraft.world.level.block.entity.JigsawBlockEntity;
import net.minecraft.world.level.block.entity.ShulkerBoxBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockSetType;
import net.minecraft.world.level.block.state.properties.WoodType;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import org.kylebeep.legacyconnector.v1_16_5.client.BlockItemClient1165;
import org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyCreativeModeTab1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyMaterial1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Tabs1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ApiCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyTreeGrower;
import org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext;
import org.kylebeep.legacyconnector.v1_20_1.migrate.RemovedCalls1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PredicateCompat;
import org.jetbrains.annotations.Nullable;

/**
 * Minecraft 1.16 and Forge 36 block, block entity, item and menu members that 1.17 to 1.21 renamed, reshaped or dropped, as 1.16.5 jars name them
 * (round 10 of the 1.16.5 gap work, area {@code block-item}). Each helper does what the 1.16 member did, in 1.21.1 terms.
 * Rows: {@code forward/1.16.5/mc-calls.tsv}, {@code mc-fields.tsv}, {@code mc-bridges.tsv} and {@code mc-classes.tsv} (blocks {@code r10-block-item});
 * the members 1.21.1 made private are opened by {@code accesstransformer.cfg} (same label).
 */
public final class BlockItem1165 {
    private BlockItem1165() {}

    private static final org.slf4j.Logger LOGGER = org.slf4j.LoggerFactory.getLogger("LegacyConnector");

    // ---- blocks ------------------------------------------------------------------------------------------------------------------------------

    /** {@code super.getOffsetType()} of a 1.16 block (a mixin's override of it): the offset the block's state has. */
    public static BlockBehaviour.OffsetType offsetTypeOf(Object block) {
        return block instanceof Block b ? Blocks1165.offsetType(b) : BlockBehaviour.OffsetType.NONE;
    }

    /**
     * {@code super(material, mapColor)} in a mod's own subclass of {@code Properties} (1.16's constructor, opened by access transformers): the colour,
     * then what the material gave (as {@code Materials1192.superOf} does for the function form).
     */
    public static void propertiesSuperOf(Object properties, Object material, Object color) {
        if (color instanceof MapColor c) ((BlockBehaviour.Properties) properties).mapColor(c);
        org.kylebeep.legacyconnector.v1_19_2.migrate.Materials1192.superOf(properties, material, color instanceof MapColor ? null : color);
    }

    /** {@code props.drops = lootTable} (a block that drops another block's loot): the loot table of that name. */
    public static void setPropsDrops(BlockBehaviour.Properties props, ResourceLocation lootTable) {
        props.drops = lootTable == null ? null : ResourceKey.create(Registries.LOOT_TABLE, lootTable);
    }

    /** 1.16's static {@code SoulFireBlock.canSurviveOnBlock(block)}: the block is a soul fire base (1.17 asks with the state below). */
    public static boolean soulFireBase(Block block) {
        return SoulFireBlock.canSurviveOnBlock(block.defaultBlockState());
    }

    /**
     * 1.16's static {@code BubbleColumnBlock.growColumn(level, pos, dragDown)}: a column block at a still water source (1.17 grows the whole column
     * from the block below with {@code updateColumn}). 1.16's column block grew the next one above it when it was placed ({@code onPlace}, which a chunk calls
     * for a server's level only, not for a generation region), pulling the same way; 1.21.1's does not, so the rest of the column is placed here.
     */
    public static void growColumn(LevelAccessor level, BlockPos pos, boolean dragDown) {
        boolean onPlace = level instanceof Level && !level.isClientSide();
        BlockState column = Blocks.BUBBLE_COLUMN.defaultBlockState().setValue(BubbleColumnBlock.DRAG_DOWN, dragDown);
        while (columnCanExistIn(level, pos) && level.setBlock(pos, column, 2) && onPlace) pos = pos.above();
    }

    /** 1.16's {@code BubbleColumnBlock.canExistIn(level, pos)}. */
    private static boolean columnCanExistIn(LevelAccessor level, BlockPos pos) {
        FluidState fluid = level.getFluidState(pos);
        return level.getBlockState(pos).is(Blocks.WATER) && fluid.getAmount() >= 8 && fluid.isSource();
    }

    /** 1.16's {@code door.setOpen(level, state, pos, open)}: 1.19 added the entity that opened it (none: a mod's machine or redstone logic). */
    public static void setDoorOpen(DoorBlock door, Level level, BlockState state, BlockPos pos, boolean open) {
        door.setOpen(null, level, state, pos, open);
    }

    /** 1.16's {@code door.playSound(level, pos, opening)}: the door's open or close sound (1.20: of its block set type), as 1.21.1's private method plays it. */
    public static void playDoorSound(DoorBlock door, Level level, BlockPos pos, boolean opening) {
        BlockSetType type = door.type();
        level.playSound(null, pos, opening ? type.doorOpen() : type.doorClose(), SoundSource.BLOCKS, 1.0F, level.getRandom().nextFloat() * 0.1F + 0.9F);
    }

    /** 1.16's static {@code FarmBlock.turnToDirt(state, level, pos)}: 1.19 added the entity that trampled it (none). */
    public static void turnToDirt(BlockState state, Level level, BlockPos pos) {
        FarmBlock.turnToDirt(null, state, level, pos);
    }

    /** The trampling entity 1.19 added to {@code turnToDirt} and the opener {@code DoorBlock.setOpen} takes: none for a 1.16 caller. */
    public static Entity noEntity(Object any) {
        return null;
    }

    /** Forge 36's {@code IForgeBlock.observedNeighborChange} default ({@code super.observedNeighborChange(...)} of an override): nothing happens. */
    public static void observedNeighborChangeDefault(Block block, BlockState observerState, Level level, BlockPos observerPos, Block changed, BlockPos changedPos) {
    }

    /**
     * {@code super.getPistonPushReaction(state)} of a 1.16 override (1.16's {@code AbstractBlock} answered the material's reaction; 1.20 keeps it in
     * the state): the state's own reaction, read without asking the block again (the override is the block's NeoForge hook).
     */
    public static PushReaction pushReactionDefault(Object block, BlockState state) {
        return state.pushReaction;
    }

    /** {@code block.getPistonPushReaction(state)} called from outside: the block's answer, else the state's (1.21.1's {@code state.getPistonPushReaction()}). */
    public static PushReaction pushReaction(Object block, BlockState state) {
        return state.getPistonPushReaction();
    }

    /** 1.16's {@code AxeItem.DIGGABLE_MATERIALS}: the materials an axe cut at its tier's speed (wood, nether wood, plants, bamboo, vegetables). */
    public static Set<LegacyMaterial1192> axeMaterials() {
        return Set.of(LegacyMaterial1192.WOOD, LegacyMaterial1192.NETHER_WOOD, LegacyMaterial1192.PLANT, LegacyMaterial1192.REPLACEABLE_PLANT,
                LegacyMaterial1192.BAMBOO, LegacyMaterial1192.VEGETABLE);
    }

    /** {@code new ItemFrameItem(properties)} (1.16; 1.17 added the frame's entity type): the item frame. */
    public static EntityType<net.minecraft.world.entity.decoration.ItemFrame> itemFrameType(Object properties) {
        return EntityType.ITEM_FRAME;
    }

    /** {@link #itemFrameType(Object)} as the {@code ItemFrameItem} row calls it, with the properties as typed. */
    public static EntityType<net.minecraft.world.entity.decoration.ItemFrame> itemFrameType(net.minecraft.world.item.Item.Properties properties) {
        return itemFrameType((Object) properties);
    }

    /** 1.16's {@code BlockPredicate.Builder.of(block)}: one block (1.17 takes any number). */
    public static BlockPredicate.Builder blockPredicateOf(BlockPredicate.Builder builder, Block block) {
        return builder.of(block);
    }

    // ---- stems: 1.16 built them from the fruit block (1.20.2: the fruit, attached stem and seed by key) ---------------------------------------

    /** The seed of 1.16's {@code new StemBlock(fruit, props)}: pumpkin seeds for pumpkins, melon seeds otherwise (1.16's {@code getSeedItem}); a mod's own
     *  {@code getSeedItem} override is asked once items are registered ({@link #stemSeedLater}). */
    public static ResourceKey<Item> stemSeedOf(Block fruit) {
        return (fruit == Blocks.PUMPKIN ? Items.PUMPKIN_SEEDS : Items.MELON_SEEDS).builtInRegistryHolder().key();
    }

    /** After a 1.16 stem constructor: a mod stem that answers {@code getSeedItem()} gets that seed once items are registered. */
    public static void stemSeedLater(Object stem, Object fruit) {
        org.kylebeep.legacyconnector.util.OwnMethods.Found own = org.kylebeep.legacyconnector.util.OwnMethods.find(stem.getClass(), "getSeedItem", java.lang.invoke.MethodType.methodType(Item.class));
        if (own == null) return; // no seed method of its own: 1.16's default seed stands
        org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.stemSeedLater(stem, (Supplier<Object>) () -> {
            try {
                return org.kylebeep.legacyconnector.util.OwnMethods.invoke(own.handle(), stem);
            } catch (RuntimeException e) {
                return null;
            }
        });
    }

    // ---- saplings and tree growers -----------------------------------------------------------------------------------------------------------

    /** 1.16's {@code sapling.treeGrower} (an {@code AbstractTreeGrower} then): the legacy grower it was made with, or a view of the game's grower. */
    public static LegacyTreeGrower saplingGrower(SaplingBlock sapling) {
        LegacyTreeGrower legacy = ApiCompat.legacyGrower(sapling.treeGrower);
        return legacy != null ? legacy : VanillaGrowers1165.view(sapling.treeGrower);
    }

    // ---- Forge 36 tags of any registry (block entity types, potions) -------------------------------------------------------------------------

    /** Forge 36's {@code type.isIn(tag)}: the tag holds the type. */
    public static boolean blockEntityTypeIsIn(BlockEntityType<?> type, Tag1171<BlockEntityType<?>> tag) {
        return tag != null && tag.contains(type);
    }

    /** Forge 36's {@code type.getTags()}: the names of the tags that hold the type. */
    public static Set<ResourceLocation> blockEntityTypeTags(BlockEntityType<?> type) {
        return tagNames(BuiltInRegistries.BLOCK_ENTITY_TYPE.wrapAsHolder(type).tags());
    }

    /** Forge 36's {@code potion.getTags()}: the names of the tags that hold the potion. */
    public static Set<ResourceLocation> potionTags(Potion potion) {
        return tagNames(BuiltInRegistries.POTION.wrapAsHolder(potion).tags());
    }

    private static <T> Set<ResourceLocation> tagNames(java.util.stream.Stream<TagKey<T>> tags) {
        return Collections.unmodifiableSet(tags.map(TagKey::location).collect(Collectors.toSet()));
    }

    @Nullable
    private static TagKey<Item> itemKey(Tag1171<Item> tag) {
        if (tag instanceof NamedTag1171<Item> n) return n.key();
        if (tag instanceof Tag1171.Named<Item> n) return TagKey.create(Registries.ITEM, n.getName());
        return null;
    }

    // ---- block entity type -----------------------------------------------------------------------------------------------------------------

    /** 1.16's {@code type.factory} (a {@code Supplier} then): a supplier of a block entity of the type, as {@code type.create()} makes one. */
    public static Supplier<BlockEntity> blockEntityFactory(BlockEntityType<?> type) {
        return () -> BlockEntity1165.create(type);
    }

    /** {@code type.factory = supplier} (a mod replacing a game block entity's class): the type makes the supplier's block entities. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void setBlockEntityFactory(BlockEntityType<?> type, Supplier<? extends BlockEntity> supplier) {
        ((BlockEntityType) type).factory = BlockEntity1165.factory(supplier);
    }

    // ---- block entities --------------------------------------------------------------------------------------------------------------------

    private static final ThreadLocal<BlockState> RETYPED_STATE = new ThreadLocal<>();

    /**
     * The state for 1.16's {@code super(type)} of a barrel subclass (1.17's barrel constructor has no type and checks the state against the barrel
     * type): a barrel's state now; the state the mod's type accepts is kept for {@link #retypeBarrel}.
     */
    public static BlockState barrelState(Object type) {
        BlockState wanted = BlockEntity1165.state(type);
        RETYPED_STATE.set(wanted);
        return BlockEntityType.BARREL.isValid(wanted) ? wanted : Blocks.BARREL.defaultBlockState();
    }

    /** {@link #barrelState(Object)} as the barrel constructor row calls it, with the type as typed. */
    public static BlockState barrelState(BlockEntityType<?> type) {
        return barrelState((Object) type);
    }

    /** After that constructor: the block entity has the mod's type and the state that type accepts, as 1.16's {@code super(type)} made it. */
    public static void retypeBarrel(Object be, Object type) {
        BlockState wanted = RETYPED_STATE.get();
        RETYPED_STATE.remove();
        if (!(be instanceof BlockEntity entity) || !(type instanceof BlockEntityType<?> t)) return;
        entity.type = t;
        if (wanted != null) entity.setBlockState(wanted);
    }

    /** Forge 36's {@code IForgeTileEntity.getTileEntity()}: the block entity itself. */
    public static BlockEntity self(BlockEntity be) {
        return be;
    }

    private static final Set<BlockEntity> LOGGED_INVALID = Collections.synchronizedSet(Collections.newSetFromMap(new WeakHashMap<>()));

    /** 1.16's {@code be.logInvalidState()}: a warning, once per block entity, that its block does not take it. */
    public static void logInvalidState(BlockEntity be) {
        if (LOGGED_INVALID.add(be)) {
            LOGGER.warn("Block entity invalid: {} @ {}", BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(be.getType()), be.getBlockPos());
        }
    }

    /** {@code furnace.tick()} called from outside (a mod speeding a furnace up): the furnace's own {@code tick()} override, else 1.16's. */
    public static void tickFurnace(AbstractFurnaceBlockEntity furnace) {
        if (furnace instanceof TickableBlockEntity1165 own) own.tick();
        else tickFurnaceDefault(furnace);
    }

    /** 1.16's own {@code furnace.tick()} (a ticking block entity then; 1.17 ticks it with the static server ticker): one furnace tick on the server. */
    public static void tickFurnaceDefault(AbstractFurnaceBlockEntity furnace) {
        Level level = furnace.getLevel();
        if (level != null && !level.isClientSide) AbstractFurnaceBlockEntity.serverTick(level, furnace.getBlockPos(), furnace.getBlockState(), furnace);
    }

    /** {@code hive.tick()} called from outside: the hive's own {@code tick()} override, else 1.16's. */
    public static void tickBeehive(BeehiveBlockEntity hive) {
        if (hive instanceof TickableBlockEntity1165 own) own.tick();
        else tickBeehiveDefault(hive);
    }

    /** 1.16's own {@code hive.tick()}: one hive tick on the server (occupants, and the hive's state checks). */
    public static void tickBeehiveDefault(BeehiveBlockEntity hive) {
        Level level = hive.getLevel();
        if (level != null && !level.isClientSide) BeehiveBlockEntity.serverTick(level, hive.getBlockPos(), hive.getBlockState(), hive);
    }

    /** {@code chest.tick()} called on a chest: its own 1.16 tick, or the default one. */
    public static void tickChest(net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
        if (chest instanceof TickableBlockEntity1165 own) own.tick();
        else tickChestDefault(chest);
    }

    /**
     * 1.16's own {@code chest.tick()} (a subclass's {@code super.tick()}): the lid's animation on the client. The viewer count 1.16 also checked here
     * every 200 ticks is 1.21.1's scheduled recheck, which runs on its own.
     */
    public static void tickChestDefault(net.minecraft.world.level.block.entity.ChestBlockEntity chest) {
        Level level = chest.getLevel();
        if (level != null && level.isClientSide) net.minecraft.world.level.block.entity.ChestBlockEntity.lidAnimateTick(level, chest.getBlockPos(), chest.getBlockState(), chest);
    }

    /** A 1.16 furnace subclass that overrides {@code getTotalCookTime()} (1.21.1 asks a private static method; the furnace mixin asks this). */
    public interface OwnCookTime {
        int getTotalCookTime();
    }

    /** {@code furnace.getTotalCookTime()}: the furnace's own answer, else 1.16's (the cooking time of the recipe of the input, 200 without one). */
    public static int furnaceCookTime(AbstractFurnaceBlockEntity furnace) {
        return furnace instanceof OwnCookTime own ? own.getTotalCookTime() : furnaceCookTimeDefault(furnace);
    }

    /** 1.16's own {@code getTotalCookTime()} ({@code super.getTotalCookTime()} of an override): the recipe's cooking time, 200 without one. */
    public static int furnaceCookTimeDefault(AbstractFurnaceBlockEntity furnace) {
        Level level = furnace.getLevel();
        if (level == null) return 200;
        return furnace.quickCheck.getRecipeFor(new SingleRecipeInput(furnace.getItem(0)), level).map(h -> h.value().getCookingTime()).orElse(200);
    }

    /** 1.16's {@code furnace.burn(recipe)}: the recipe's result moves to the output and one input is used (the furnace's items, stack limit and registries). */
    public static void furnaceBurn(AbstractFurnaceBlockEntity furnace, net.minecraft.world.item.crafting.Recipe<?> recipe) {
        if (recipe == null || furnace.getLevel() == null) return;
        // 1.21.1's burn reads only the recipe of the holder
        var holder = new net.minecraft.world.item.crafting.RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "furnace_burn"), recipe);
        AbstractFurnaceBlockEntity.burn(furnace.getLevel().registryAccess(), holder, furnace.items, furnace.getMaxStackSize(), furnace);
    }

    /** The opener count of a chest ({@code chest.openCount} of 1.16; 1.17 counts the players through {@code ContainerOpenersCounter}). */
    /**
     * 1.16's {@code chest.openness} / {@code oOpenness} (the lid angle this tick and the last; 1.17 moved them into the chest's lid controller, which the
     * renderer reads): a subclass that runs 1.16's own lid tick on them moves the lid the renderer draws.
     */
    public static float chestOpenness(ChestBlockEntity chest) {
        return chest.chestLidController.openness;
    }

    public static void setChestOpenness(ChestBlockEntity chest, float value) {
        chest.chestLidController.openness = value;
    }

    public static float chestOOpenness(ChestBlockEntity chest) {
        return chest.chestLidController.oOpenness;
    }

    public static void setChestOOpenness(ChestBlockEntity chest, float value) {
        chest.chestLidController.oOpenness = value;
    }

    /** 1.16's {@code anvil.updateItemName(name)} (void; 1.20 named it {@code setItemName} and answers whether the name was valid). */
    public static void anvilItemName(net.minecraft.world.inventory.AnvilMenu menu, String name) {
        menu.setItemName(name);
    }

    public static int chestOpenCount(ChestBlockEntity chest) {
        ContainerOpenersCounter counter = chest.openersCounter;
        return counter == null ? 0 : counter.getOpenerCount();
    }

    /**
     * 1.16's {@code chest.numPlayersUsing = n} (a mob's AI opening a chest, then sending the lid event itself): the count of 1.21.1's openers counter,
     * which the chest's own rechecks keep correcting as 1.16's tick did.
     */
    public static void setChestOpenCount(ChestBlockEntity chest, int count) {
        ContainerOpenersCounter counter = chest.openersCounter;
        if (counter != null) counter.openCount = count;
    }

    /** 1.16's {@code barrel.openCount} (a mod's barrel subclass): the players that have it open, 1.21.1's openers counter. */
    public static int barrelOpenCount(net.minecraft.world.level.block.entity.BarrelBlockEntity barrel) {
        ContainerOpenersCounter counter = barrel.openersCounter;
        return counter == null ? 0 : counter.getOpenerCount();
    }

    /** 1.16's {@code barrel.openCount = n}: the count of the openers counter, which the barrel's own rechecks keep correcting as 1.16's did. */
    public static void setBarrelOpenCount(net.minecraft.world.level.block.entity.BarrelBlockEntity barrel, int count) {
        ContainerOpenersCounter counter = barrel.openersCounter;
        if (counter != null) counter.openCount = count;
    }

    /** Forge 36's {@code IForgeTileEntity.getTileEntity()} reached through a mod's own interface or class: the block entity itself. */
    public static BlockEntity selfOf(net.neoforged.neoforge.common.extensions.IBlockEntityExtension be) {
        return (BlockEntity) be;
    }

    /**
     * 1.16's {@code chest.signalOpenCount()} (called after the count changed; 1.17 passes the counts): the lid event with the current count to the
     * clients, and the neighbours (a trapped chest's comparators) are updated, as 1.16 did for a chest block.
     */
    public static void signalOpenCount(ChestBlockEntity chest) {
        Level level = chest.getLevel();
        if (level == null) return;
        Block block = chest.getBlockState().getBlock();
        if (block instanceof ChestBlock) {
            level.blockEvent(chest.getBlockPos(), block, 1, chestOpenCount(chest));
            level.updateNeighborsAt(chest.getBlockPos(), block);
        }
    }

    /** A bridged 1.16 {@code signalOpenCount()} override reached from 1.21.1's {@code signalOpenCount(level, pos, state, before, after)}. */
    public interface OwnSignalOpenCount {
        void signalOpenCount();
    }

    private static final Map<EnderChestBlockEntity, int[]> ENDER_OPENERS = Collections.synchronizedMap(new WeakHashMap<>());

    /**
     * 1.16's {@code enderChest.startOpen()} (no player; 1.17 counts players and rechecks them): one more opener, the lid event with the count, as
     * 1.16 sent it. Kept per chest beside the game's own count, which a recheck sets from the players that have the chest's menu open.
     */
    public static void enderChestStartOpen(EnderChestBlockEntity chest) {
        int n;
        synchronized (ENDER_OPENERS) {
            n = ++ENDER_OPENERS.computeIfAbsent(chest, c -> new int[1])[0];
        }
        Level level = chest.getLevel();
        if (level != null) level.blockEvent(chest.getBlockPos(), Blocks.ENDER_CHEST, 1, n);
    }

    /** 1.16's {@code enderChest.stopOpen()}: one opener less. */
    public static void enderChestStopOpen(EnderChestBlockEntity chest) {
        int n;
        synchronized (ENDER_OPENERS) {
            int[] c = ENDER_OPENERS.computeIfAbsent(chest, k -> new int[1]);
            c[0] = Math.max(0, c[0] - 1);
            n = c[0];
        }
        Level level = chest.getLevel();
        if (level != null) level.blockEvent(chest.getBlockPos(), Blocks.ENDER_CHEST, 1, n);
    }

    /** 1.16's {@code shulkerBox.saveToTag(tag)}: the box's items (or its loot table) written into the tag, which is returned. */
    public static CompoundTag shulkerSaveToTag(ShulkerBoxBlockEntity box, CompoundTag tag) {
        if (!box.trySaveLootTable(tag)) {
            NonNullList<ItemStack> items = NonNullList.withSize(box.getContainerSize(), ItemStack.EMPTY);
            for (int i = 0; i < items.size(); i++) items.set(i, box.getItem(i));
            org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.saveAllItems(tag, items, false);
        }
        return tag;
    }

    /** 1.16's {@code banner.getItem(state)}: the banner as an item (1.17 dropped the state, the banner knows its color). */
    public static ItemStack bannerItem(BannerBlockEntity banner, BlockState state) {
        return banner.getItem();
    }

    /** 1.16's {@code jigsaw.getPool()}: the pool's name (1.18 answers its key). */
    public static ResourceLocation jigsawPool(JigsawBlockEntity jigsaw) {
        return jigsaw.getPool().location();
    }

    /** 1.16's {@code sign.isEditable}: someone may still edit the sign (1.20: the one player allowed to). */
    public static boolean signEditable(SignBlockEntity sign) {
        return sign.getPlayerWhoMayEdit() != null;
    }

    /** 1.16's {@code sign.getRenderMessage(line, formatter)}: the front text's line as shown (unfiltered, as 1.16 showed it). */
    public static net.minecraft.util.FormattedCharSequence signRenderMessage(SignBlockEntity sign, int line,
            java.util.function.Function<net.minecraft.network.chat.Component, net.minecraft.util.FormattedCharSequence> formatter) {
        net.minecraft.util.FormattedCharSequence[] lines = sign.getFrontText().getRenderMessages(false, formatter);
        return line >= 0 && line < lines.length ? lines[line] : net.minecraft.util.FormattedCharSequence.EMPTY;
    }

    /** 1.16's static {@code SkullBlockEntity.sessionService}: the server's (or the client's) session service. */
    public static com.mojang.authlib.minecraft.MinecraftSessionService skullSessionService() {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.getSessionService();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return BlockItemClient1165.sessionService();
        return null;
    }

    /** 1.16's {@code new BeehiveBlockEntity.BeeData(entityTag, ticksInHive, minOccupationTicks)} (1.20.5: kept as an occupant record). */
    public static BeehiveBlockEntity.BeeData newBeeData(CompoundTag entityData, int ticksInHive, int minOccupationTicks) {
        return new BeehiveBlockEntity.BeeData(new BeehiveBlockEntity.Occupant(CustomData.of(entityData), ticksInHive, minOccupationTicks));
    }

    /** 1.16's {@code beeData.entityData}: the bee's saved entity (a copy; 1.20.5 keeps it immutable). */
    public static CompoundTag beeEntityData(BeehiveBlockEntity.BeeData data) {
        return data.occupant.entityData().copyTag();
    }

    // ---- items ---------------------------------------------------------------------------------------------------------------------------------

    /** 1.16's static {@code WrittenBookItem.getGeneration(stack)}: 0 original, 1 copy, 2 copy of a copy, 3 tattered (1.20.5: the book's content). */
    public static int bookGeneration(ItemStack stack) {
        WrittenBookContent content = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        return content == null ? 0 : content.generation();
    }

    /** 1.16's static {@code CrossbowItem.addChargedProjectile(crossbow, projectile)}: one more loaded projectile (1.20.5: a data component). */
    public static void addChargedProjectile(ItemStack crossbow, ItemStack projectile) {
        List<ItemStack> loaded = new ArrayList<>(crossbow.getOrDefault(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.EMPTY).getItems());
        loaded.add(projectile.copy());
        crossbow.set(DataComponents.CHARGED_PROJECTILES, ChargedProjectiles.of(loaded));
    }

    /** 1.16's {@code spawnEgg.color1} (the background). */
    public static int eggBackground(SpawnEggItem egg) {
        return egg.getColor(0);
    }

    /** 1.16's {@code spawnEgg.color2} (the spots). */
    public static int eggHighlight(SpawnEggItem egg) {
        return egg.getColor(1);
    }

    /** 1.16's {@code tool.attackDamageBaseline} (the tier's bonus plus the tool's own damage; 1.20.5 keeps it as the item's base attack modifier). */
    public static float diggerAttackDamage(DiggerItem tool) {
        ItemAttributeModifiers modifiers = tool.components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        for (ItemAttributeModifiers.Entry e : modifiers.modifiers()) {
            if (e.attribute().is(Attributes.ATTACK_DAMAGE) && e.modifier().id().equals(Item.BASE_ATTACK_DAMAGE_ID)) return (float) e.modifier().amount();
        }
        return 0.0F;
    }

    private static java.lang.reflect.Field itemComponents;

    /**
     * {@code item.maxDamage = n} (a 1.16 item setting its durability after construction): the item's default components get that durability (and,
     * damageable now, one per stack, which 1.21.1 requires of a damageable item).
     */
    public static void setItemMaxDamage(Item item, int maxDamage) {
        DataComponentMap.Builder b = DataComponentMap.builder().addAll(item.components());
        if (maxDamage > 0) {
            b.set(DataComponents.MAX_DAMAGE, maxDamage);
            b.set(DataComponents.DAMAGE, item.components().getOrDefault(DataComponents.DAMAGE, 0));
            b.set(DataComponents.MAX_STACK_SIZE, 1);
        } else {
            b.set(DataComponents.MAX_DAMAGE, null);
        }
        setItemComponents(item, b, "durability");
    }

    /** The item's default components become {@code b}'s (1.21.1 keeps an item's fixed properties there; stacks made from then on start from them). */
    private static void setItemComponents(Item item, DataComponentMap.Builder b, String what) {
        try {
            java.lang.reflect.Field f = itemComponents;
            if (f == null) {
                f = Item.class.getDeclaredField("components");
                f.setAccessible(true);
                itemComponents = f;
            }
            f.set(item, b.build());
        } catch (ReflectiveOperationException | RuntimeException e) {
            LOGGER.warn("Could not set the {} of {}: {}", what, item, e.toString());
        }
    }

    private static <T> void setItemComponent(Item item, DataComponentType<T> type, @Nullable T value, String what) {
        setItemComponents(item, DataComponentMap.builder().addAll(item.components()).set(type, value), what);
    }

    // Item fields of 1.16 a mod (or a mixin accessor) writes after construction: maxStackSize, rarity, foodProperties, isFireResistant

    public static int itemMaxStackSize(Item item) {
        return item.components().getOrDefault(DataComponents.MAX_STACK_SIZE, 64);
    }

    /** {@code item.maxStackSize = n}: any size from 1 ({@link org.kylebeep.legacyconnector.core.inventory.BigStacks}; a damageable item stays at one per stack, as 1.21.1 requires). */
    public static void setItemMaxStackSize(Item item, int size) {
        if (item.components().has(DataComponents.MAX_DAMAGE) && size != 1) return;
        setItemComponent(item, DataComponents.MAX_STACK_SIZE, org.kylebeep.legacyconnector.core.inventory.BigStacks.ofItem(size), "stack size");
    }

    public static Rarity itemRarity(Item item) {
        return item.components().getOrDefault(DataComponents.RARITY, Rarity.COMMON);
    }

    public static void setItemRarity(Item item, Rarity rarity) {
        setItemComponent(item, DataComponents.RARITY, rarity, "rarity");
    }

    public static FoodProperties itemFood(Item item) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.FoodMeat1201.ofItem(item);
    }

    public static void setItemFood(Item item, FoodProperties food) {
        setItemComponent(item, DataComponents.FOOD, food, "food");
    }

    public static void setItemFireResistant(Item item, boolean fireResistant) {
        setItemComponent(item, DataComponents.FIRE_RESISTANT, fireResistant ? net.minecraft.util.Unit.INSTANCE : null, "fire resistance");
    }

    // Item.Properties fields of 1.16 (1.20.5 keeps them as default components of the properties): read and written as those components

    private static DataComponentMap propertyComponents(Item.Properties props) {
        DataComponentMap.Builder b = props.components;
        return b == null ? DataComponents.COMMON_ITEM_COMPONENTS : b.build();
    }

    private static <T> void setPropertyComponent(Item.Properties props, DataComponentType<T> type, @Nullable T value) {
        props.component(type, value);
    }

    public static int propsMaxStackSize(Item.Properties props) {
        return propertyComponents(props).getOrDefault(DataComponents.MAX_STACK_SIZE, 64);
    }

    public static void setPropsMaxStackSize(Item.Properties props, int size) {
        setPropertyComponent(props, DataComponents.MAX_STACK_SIZE, size);
    }

    public static int propsMaxDamage(Item.Properties props) {
        return propertyComponents(props).getOrDefault(DataComponents.MAX_DAMAGE, 0);
    }

    /** {@code props.maxDamage = n}: durability n (a fresh item undamaged), none for 0. */
    public static void setPropsMaxDamage(Item.Properties props, int damage) {
        setPropertyComponent(props, DataComponents.MAX_DAMAGE, damage > 0 ? damage : null);
        setPropertyComponent(props, DataComponents.DAMAGE, damage > 0 ? 0 : null);
    }

    public static Rarity propsRarity(Item.Properties props) {
        return propertyComponents(props).getOrDefault(DataComponents.RARITY, Rarity.COMMON);
    }

    public static void setPropsRarity(Item.Properties props, Rarity rarity) {
        setPropertyComponent(props, DataComponents.RARITY, rarity);
    }

    public static FoodProperties propsFood(Item.Properties props) {
        return propertyComponents(props).get(DataComponents.FOOD);
    }

    public static void setPropsFood(Item.Properties props, FoodProperties food) {
        setPropertyComponent(props, DataComponents.FOOD, food);
    }

    public static boolean propsFireResistant(Item.Properties props) {
        return propertyComponents(props).has(DataComponents.FIRE_RESISTANT);
    }

    public static void setPropsFireResistant(Item.Properties props, boolean fireResistant) {
        setPropertyComponent(props, DataComponents.FIRE_RESISTANT, fireResistant ? net.minecraft.util.Unit.INSTANCE : null);
    }

    public static LegacyCreativeModeTab1192 propsCategory(Item.Properties props) {
        return Tabs1192.propertiesTab(props);
    }

    public static void setPropsCategory(Item.Properties props, LegacyCreativeModeTab1192 tab) {
        Tabs1192.tab(props, tab);
    }

    /** 1.16's {@code new Ingredient.TagList(tag)} (a {@code TagValue} record since 1.17, of a tag key): the tag's name; a mod's own unnamed tag has none. */
    public static Ingredient.TagValue ingredientTagValue(Tag1171<Item> tag) {
        TagKey<Item> key = itemKey(tag);
        if (key == null) throw new IllegalArgumentException("Legacy Connector: an ingredient of an unnamed 1.16 tag has no 1.21.1 form");
        return new Ingredient.TagValue(key);
    }

    /**
     * 1.16's {@code new ItemPredicate(tag, item, count, durability, enchantments, storedEnchantments, potion, nbt)}: the 1.20.1 form of
     * {@link PredicateCompat#newItemPredicate} with the one item as its set; a mod's own unnamed tag is its values.
     */
    /** 1.16's {@code ItemPredicate.tag} (an {@code ITag}): the predicate's item tag as a 1.16 named tag, or null. */
    public static Tag1171<Item> itemPredicateTag(ItemPredicate predicate) {
        TagKey<Item> key = PredicateCompat.itemPredicateTag(predicate);
        return key == null ? null : org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171.of(Registries.ITEM, key.location());
    }

    /** 1.16's {@code ItemPredicate.item}: the one item of a set that is not a tag, or null (1.16 held one item; a set of several has no such form). */
    public static Item itemPredicateItem(ItemPredicate predicate) {
        Set<Item> items = PredicateCompat.itemPredicateItems(predicate);
        return items != null && items.size() == 1 ? items.iterator().next() : null;
    }

    public static ItemPredicate newItemPredicate(Tag1171<Item> tag, Item item, MinMaxBounds.Ints count, MinMaxBounds.Ints durability,
            EnchantmentPredicate[] enchantments, EnchantmentPredicate[] storedEnchantments, Potion potion, NbtPredicate nbt) {
        TagKey<Item> key = tag == null ? null : itemKey(tag);
        Set<Item> items = item != null ? Set.of(item) : key == null && tag != null ? Set.copyOf(tag.getValues()) : null;
        return PredicateCompat.newItemPredicate(key, items, count, durability, enchantments, storedEnchantments, potion, nbt);
    }

    // ---- effects -------------------------------------------------------------------------------------------------------------------------------

    // weak identity keys: MobEffectInstance's hashCode/equals include the remaining duration, so a hash map lost the instance one tick later
    private static final Map<MobEffectInstance, Boolean> NO_COUNTER = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * 1.16's {@code effect.setNoCounter(flag)}: the effect's time is hidden (1.16 drew "**:**"). Kept per instance and answered by
     * {@link #isNoCounter}; 1.21.1 writes the time of every finite effect.
     */
    public static void setNoCounter(MobEffectInstance instance, boolean noCounter) {
        if (noCounter) NO_COUNTER.put(instance, Boolean.TRUE);
        else NO_COUNTER.remove(instance);
    }

    /** 1.16's {@code effect.isNoCounter()}. */
    public static boolean isNoCounter(MobEffectInstance instance) {
        return NO_COUNTER.containsKey(instance);
    }

    /** Forge 36's {@code instance.shouldRenderHUD()}: its effect's answer (a 1.16 override, else shown). */
    public static boolean instanceShownInHud(MobEffectInstance instance) {
        return org.kylebeep.legacyconnector.v1_16_5.client.EffectRender1165.shouldRenderHUD(instance.getEffect().value(), instance);
    }

    /** Forge 36's {@code instance.shouldRender()}: its effect's answer (a 1.16 override, else shown). */
    public static boolean instanceShown(MobEffectInstance instance) {
        return org.kylebeep.legacyconnector.v1_16_5.client.EffectRender1165.shouldRender(instance.getEffect().value(), instance);
    }

    /** Forge 36's {@code IForgeEffectInstance.getEffectInstance()}: the instance itself (the interface type is the instance class here). */
    public static MobEffectInstance effectInstance(MobEffectInstance instance) {
        return instance;
    }

    /** Forge 36's {@code instance.shouldRenderInvText()}: its effect's answer (a 1.16 override, else shown). */
    public static boolean instanceInvText(MobEffectInstance instance) {
        return Hooks1165.shouldRenderInvText(instance.getEffect().value(), instance);
    }

    // ---- menus ---------------------------------------------------------------------------------------------------------------------------------

    /**
     * 1.16's {@code craftingInventory.menu}: the menu the crafting grid tells about changes. Never null there (a machine gave a menu of its own), and recipes
     * read it to find the player's slots. The layer's grid made from a 1.21.1 recipe input answers the window that looks the recipe up, else a menu without
     * slots.
     */
    public static AbstractContainerMenu craftingMenu(CraftingContainer container) {
        if (container instanceof TransientCraftingContainer t) return t.menu;
        AbstractContainerMenu window = org.kylebeep.legacyconnector.core.CraftingWindow.current();
        return window != null ? window : new NoWindow();
    }

    private static final class NoWindow extends AbstractContainerMenu {
        NoWindow() {
            super(null, -1);
        }

        @Override
        public net.minecraft.world.item.ItemStack quickMoveStack(net.minecraft.world.entity.player.Player player, int slot) {
            return net.minecraft.world.item.ItemStack.EMPTY;
        }

        @Override
        public boolean stillValid(net.minecraft.world.entity.player.Player player) {
            return false;
        }
    }

    /** Per listener class: its own {@code refreshContainer(menu, items)} when a mod written for 1.13.2 to 1.16.5 brought the class, else empty. */
    private static final ClassValue<java.util.Optional<org.kylebeep.legacyconnector.util.OwnMethods.Found>> OWN_REFRESH = new ClassValue<>() {
        @Override
        protected java.util.Optional<org.kylebeep.legacyconnector.util.OwnMethods.Found> computeValue(Class<?> type) {
            return BlockEntity1165.upTo1165(org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(type)) ? ownRefresh(type) : java.util.Optional.empty();
        }
    };

    static java.util.Optional<org.kylebeep.legacyconnector.util.OwnMethods.Found> ownRefresh(Class<?> type) {
        return java.util.Optional.ofNullable(org.kylebeep.legacyconnector.util.OwnMethods.find(type, "refreshContainer",
                java.lang.invoke.MethodType.methodType(void.class, AbstractContainerMenu.class, NonNullList.class)));
    }

    /**
     * A listener was added to a menu ({@code MenuListener1165Mixin}). Up to 1.16.5 the menu told it all its contents at once ({@code refreshContainer});
     * since 1.17 a listener hears of later changes only. A mod's screen filled its name field from that call, a quest book looked through the inventory.
     */
    public static void listenerAdded(ContainerListener listener, AbstractContainerMenu menu) {
        tell(OWN_REFRESH.get(listener.getClass()), listener, menu);
    }

    static void tell(java.util.Optional<org.kylebeep.legacyconnector.util.OwnMethods.Found> own, ContainerListener listener, AbstractContainerMenu menu) {
        if (own.isPresent()) org.kylebeep.legacyconnector.util.OwnMethods.invoke(own.get().handle(), listener, menu, menu.getItems());
    }

    /**
     * 1.16's {@code listener.refreshContainer(menu, items)} (Forge 36: {@code sendAllContents}): the listener learns every slot. A player was the
     * listener in 1.16 and got the whole window; 1.17 sends that through the menu's synchronizer. Another listener hears of each slot.
     */
    public static void refreshContainer(ContainerListener listener, AbstractContainerMenu menu, NonNullList<ItemStack> items) {
        Class<?> owner = listener.getClass().getEnclosingClass();
        if (owner != null && ServerPlayer.class.isAssignableFrom(owner)) {
            menu.sendAllDataToRemote();
            return;
        }
        // a mod's own listener still answers its 1.16 method; one of the game or of a modern mod has none
        org.kylebeep.legacyconnector.util.OwnMethods.Found own = org.kylebeep.legacyconnector.util.OwnMethods.find(listener.getClass(), "refreshContainer",
                java.lang.invoke.MethodType.methodType(void.class, AbstractContainerMenu.class, NonNullList.class));
        if (own != null) {
            org.kylebeep.legacyconnector.util.OwnMethods.invoke(own.handle(), listener, menu, items);
            return;
        }
        for (int i = 0; i < items.size(); i++) listener.slotChanged(menu, i, items.get(i));
    }

    /** 1.16's {@code menu.recipeMatches(recipe)} (1.20.2 asks with the recipe's holder): the menu's answer for the recipe, under its registered name. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static boolean recipeMatches(net.minecraft.world.inventory.RecipeBookMenu<?, ?> menu, net.minecraft.world.item.crafting.Recipe<?> recipe) {
        if (recipe == null) return false;
        net.minecraft.world.item.crafting.RecipeHolder<?> holder = null;
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            for (net.minecraft.world.item.crafting.RecipeHolder<?> h : server.getRecipeManager().getRecipes()) {
                if (h.value() == recipe) {
                    holder = h;
                    break;
                }
            }
        }
        if (holder == null) holder = new net.minecraft.world.item.crafting.RecipeHolder<>(ResourceLocation.fromNamespaceAndPath("legacyconnector", "menu_recipe"), recipe);
        return ((net.minecraft.world.inventory.RecipeBookMenu) menu).recipeMatches(holder);
    }

    /**
     * 1.16's {@code merchant.getLevel()}: an entity merchant's level; a mod's own merchant still answers its method of that name (1.17 dropped it
     * from the interface); else the trading player's level, as 1.16's client-side merchant answered.
     */
    public static Level merchantLevel(Merchant merchant) {
        if (merchant instanceof Entity entity) return entity.level();
        org.kylebeep.legacyconnector.util.OwnMethods.Found own = org.kylebeep.legacyconnector.util.OwnMethods.find(merchant.getClass(), "getLevel", java.lang.invoke.MethodType.methodType(Level.class));
        if (own != null) return (Level) org.kylebeep.legacyconnector.util.OwnMethods.invoke(own.handle(), merchant);
        Player player = merchant.getTradingPlayer();
        return player == null ? null : player.level();
    }

    /** 1.16's {@code enchantmentMenu.getEnchantmentList(stack, slot, cost)}: the enchantments the table offers (1.21: of the level's registries). */
    public static List<EnchantmentInstance> enchantmentList(EnchantmentMenu menu, ItemStack stack, int slot, int cost) {
        return menu.getEnchantmentList(MigrateContext.registries(), stack, slot, cost);
    }

    // ---- trades --------------------------------------------------------------------------------------------------------------------------------

    /** {@code offer.baseCostA = stack} (1.20.5: an item cost of the stack's item, count and components). */
    public static void setOfferCostA(MerchantOffer offer, ItemStack stack) {
        offer.baseCostA = RemovedCalls1201.itemCost(stack);
    }

    /** {@code offer.costB = stack}: none for an empty stack. */
    public static void setOfferCostB(MerchantOffer offer, ItemStack stack) {
        offer.costB = stack == null || stack.isEmpty() ? Optional.empty() : Optional.of(RemovedCalls1201.itemCost(stack));
    }

    /** 1.16's {@code new MerchantOffer(costA, costB, result, uses, maxUses, xp, priceMultiplier, demand)} as constructor arguments (a subclass's super call). */
    public static ItemCost offerCost(ItemStack stack) {
        return RemovedCalls1201.itemCost(stack);
    }

    public static Optional<ItemCost> offerOptionalCost(ItemStack stack) {
        return stack == null || stack.isEmpty() ? Optional.empty() : Optional.of(RemovedCalls1201.itemCost(stack));
    }

    // 1.16's new MerchantOffer(tag) (a subclass's super call): each argument of the full constructor read from the 1.16 tag. A tag 1.21.1 wrote
    // (the offer codec) is read the same way: both name the parts buy, buyB, sell, uses, maxUses, rewardExp, xp, priceMultiplier, specialPrice, demand.

    private static ItemStack offerStack(CompoundTag tag, String key) {
        if (!tag.contains(key, 10)) return ItemStack.EMPTY;
        return org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.of(tag.getCompound(key));
    }

    public static ItemCost offerTagCostA(CompoundTag tag) {
        ItemStack s = offerStack(tag, "buy");
        return RemovedCalls1201.itemCost(s.isEmpty() ? new ItemStack(Items.EMERALD) : s);
    }

    public static Optional<ItemCost> offerTagCostB(CompoundTag tag) {
        return offerOptionalCost(offerStack(tag, "buyB"));
    }

    public static ItemStack offerTagResult(CompoundTag tag) {
        return offerStack(tag, "sell");
    }

    public static int offerTagUses(CompoundTag tag) {
        return tag.getInt("uses");
    }

    public static int offerTagMaxUses(CompoundTag tag) {
        return tag.contains("maxUses", 99) ? tag.getInt("maxUses") : 4;
    }

    public static boolean offerTagRewardExp(CompoundTag tag) {
        return !tag.contains("rewardExp", 1) || tag.getBoolean("rewardExp");
    }

    public static int offerTagSpecialPrice(CompoundTag tag) {
        return tag.getInt("specialPrice");
    }

    public static int offerTagDemand(CompoundTag tag) {
        return tag.getInt("demand");
    }

    public static float offerTagPriceMultiplier(CompoundTag tag) {
        return tag.contains("priceMultiplier", 5) ? tag.getFloat("priceMultiplier") : 0.0F;
    }

    public static int offerTagXp(CompoundTag tag) {
        return tag.contains("xp", 3) ? tag.getInt("xp") : 1;
    }
}
