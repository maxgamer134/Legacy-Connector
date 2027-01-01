package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

/**
 * Signature changes of Minecraft 1.20.1 to 1.21.1 found by the ATM 9 ranking of 2026-11-15 (see {@code mc-calls.tsv}, {@code mc-fields.tsv}): small queries
 * whose answer 1.21.1 still has, in another form.
 */
public final class Round4Compat {
    private Round4Compat() {}

    /**
     * {@code IForgeBlockGetter.getExistingBlockEntity}: the block entity a loaded chunk has, never loading a chunk or creating one. Forge answered on every
     * thread: a block whose light comes from its block entity is asked by the light engine's. The server's chunk source answers {@code getChunkNow} on its own
     * thread only, so another one takes the chunk the light engine itself reads, which neither waits nor loads.
     */
    public static BlockEntity existingBlockEntity(BlockGetter getter, BlockPos pos) {
        if (getter instanceof Level level) {
            int x = pos.getX() >> 4;
            int z = pos.getZ() >> 4;
            if (level instanceof net.minecraft.server.level.ServerLevel server && !server.getServer().isSameThread()) {
                return existingIn(server.getChunkSource().getChunkForLighting(x, z), pos);
            }
            return level.hasChunk(x, z) ? existingIn(level.getChunkSource().getChunkNow(x, z), pos) : null;
        }
        return getter instanceof LevelChunk || getter instanceof net.minecraft.world.level.chunk.ImposterProtoChunk ? existingIn(getter, pos) : getter.getBlockEntity(pos);
    }

    /** Forge read the chunk's map as it is: nothing is taken out of it or made, whichever thread asks. */
    static BlockEntity existingIn(BlockGetter chunk, BlockPos pos) {
        LevelChunk full = chunk instanceof LevelChunk c ? c : chunk instanceof net.minecraft.world.level.chunk.ImposterProtoChunk p ? p.getWrapped() : null;
        return full == null ? null : full.getBlockEntities().get(pos);
    }

    /** {@code MapItem.getMapId(stack)}: the map number, or null when the stack carries none (the id is a component in 1.21.1). */
    public static Integer mapId(ItemStack stack) {
        net.minecraft.world.level.saveddata.maps.MapId id = stack.get(DataComponents.MAP_ID);
        return id == null ? null : id.id();
    }

    /** {@code Sheep.getColorArray(color)}: the sheep wool color as float RGB (1.21.1 stores it as an int). */
    public static float[] sheepColorArray(DyeColor color) {
        int rgb = net.minecraft.world.entity.animal.Sheep.getColor(color);
        return new float[] {((rgb >> 16) & 255) / 255.0F, ((rgb >> 8) & 255) / 255.0F, (rgb & 255) / 255.0F};
    }

    /** {@code new NbtAccounter(long)}: 1.21.1 builds the quota through a factory. */
    public static NbtAccounter newNbtAccounter(long quota) {
        return NbtAccounter.create(quota);
    }

    /** {@code new ClientboundAddEntityPacket(entity, data)}: 1.21.1 also takes the position the entity is spawned at. */
    public static ClientboundAddEntityPacket newAddEntityPacket(Entity entity, int data) {
        return new ClientboundAddEntityPacket(entity, data, entity.blockPosition());
    }

    /**
     * {@code CrossbowItem.getChargeDuration(stack)}: 25 ticks minus 5 per Quick Charge level. 1.21.1 asks the stack's enchantment effects with the shooter in
     * hand; a caller without a shooter gets the vanilla Quick Charge result (modded charge-time effects are not included).
     */
    public static int crossbowChargeDuration(ItemStack stack) {
        int level = 0;
        for (var entry : stack.getEnchantments().entrySet()) {
            if (entry.getKey().is(Enchantments.QUICK_CHARGE)) level = entry.getIntValue();
        }
        return Math.max(0, 25 - 5 * level);
    }


    /** {@code LecternBlock.tryPlaceBook(Entity, ...)}: 1.21.1 takes the living entity that places the book (null for another kind of entity). */
    public static boolean tryPlaceBook(Entity entity, Level level, BlockPos pos, BlockState state, ItemStack book) {
        return LecternBlock.tryPlaceBook(entity instanceof LivingEntity living ? living : null, level, pos, state, book);
    }

    // ------------------------------------------------------------------ enchanting table hook

    /** {@code item.canApplyAtEnchantingTable(stack, enchantment)}: the item's primary-item hook (a mod's override is bridged to it). */
    public static boolean itemCanApplyAtEnchantingTable(net.minecraft.world.item.Item item, ItemStack stack, LegacyEnchantment enchantment) {
        return item.isPrimaryItemFor(stack, HolderCompat.holder(enchantment));
    }

    /** {@code super.canApplyAtEnchantingTable(stack, enchantment)} of a mod's item: the vanilla answer, the enchantment's primary items. */
    public static boolean superCanApplyAtEnchantingTable(Object item, ItemStack stack, LegacyEnchantment enchantment) {
        return HolderCompat.holder(enchantment).value().isPrimaryItem(stack);
    }

    /** {@code stack.canApplyAtEnchantingTable(enchantment)} (on ItemStack or through the IItemStackExtension interface): the enchanting table picks primary items. */
    public static boolean stackCanApplyAtEnchantingTable(ItemStack stack, LegacyEnchantment enchantment) {
        return stack.isPrimaryItemFor(HolderCompat.holder(enchantment));
    }

    /** The same through the stack extension interface (a call whose owner is that interface: the row gives no helper descriptor). */
    public static boolean stackCanApplyAtEnchantingTable(net.neoforged.neoforge.common.extensions.IItemStackExtension stack, LegacyEnchantment enchantment) {
        return stackCanApplyAtEnchantingTable((ItemStack) stack, enchantment);
    }

    /** {@code LevelChunk.getBlockEntityNbtForSaving(pos)}: 1.21.1 also takes the registry provider (the chunk's level has it). */
    public static net.minecraft.nbt.CompoundTag blockEntityNbtForSaving(LevelChunk chunk, BlockPos pos) {
        return chunk.getBlockEntityNbtForSaving(pos, chunk.getLevel().registryAccess());
    }

    // ------------------------------------------------------------------ jigsaw structures

    /**
     * {@code JigsawPlacement.addPieces(context, pool, jigsawName, depth, pos, expansionHack, heightmap, maxDistance)}: 1.21.1 added pool aliases, the dimension
     * padding and the liquid settings; the 1.20.1 behaviour is no aliases, no padding and waterlogging applied.
     */
    public static java.util.Optional<net.minecraft.world.level.levelgen.structure.Structure.GenerationStub> addPieces(
            net.minecraft.world.level.levelgen.structure.Structure.GenerationContext context,
            net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool> pool,
            java.util.Optional<net.minecraft.resources.ResourceLocation> jigsawName, int depth, BlockPos pos, boolean expansionHack,
            java.util.Optional<net.minecraft.world.level.levelgen.Heightmap.Types> heightmap, int maxDistance) {
        return net.minecraft.world.level.levelgen.structure.pools.JigsawPlacement.addPieces(context, pool, jigsawName, depth, pos, expansionHack, heightmap,
                maxDistance, net.minecraft.world.level.levelgen.structure.pools.alias.PoolAliasLookup.EMPTY,
                net.minecraft.world.level.levelgen.structure.pools.DimensionPadding.ZERO,
                net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING);
    }

    /** The liquid settings parameter that single pool elements gained in 1.21.1 (the 1.20.1 behaviour: waterlogging applied). */
    public static java.util.Optional<net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings> defaultLiquid(
            net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool.Projection projection) {
        return java.util.Optional.of(net.minecraft.world.level.levelgen.structure.templatesystem.LiquidSettings.APPLY_WATERLOGGING);
    }

    // ------------------------------------------------------------------ loot entries

    /** The condition array of a 1.20.1 loot entry constructor as the list 1.21.1 takes. */
    public static java.util.List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> conditionList(
            net.minecraft.world.level.storage.loot.predicates.LootItemCondition[] conditions) {
        // a view of the mod's array, as the 1.20.1 entry kept the array itself (List.of would copy it and refuse a null element)
        return conditions == null ? java.util.List.of() : java.util.Arrays.asList(conditions);
    }

    /** The function array of a 1.20.1 loot entry constructor as the list 1.21.1 takes. */
    public static java.util.List<net.minecraft.world.level.storage.loot.functions.LootItemFunction> functionList(
            net.minecraft.world.level.storage.loot.functions.LootItemFunction[] functions) {
        return functions == null ? java.util.List.of() : java.util.Arrays.asList(functions);
    }

    // ------------------------------------------------------------------ tooltip hide flags

    /** {@code stack.hideTooltipPart(part)}: the hide flag of 1.20.1 is the {@code show_in_tooltip} switch of the matching component in 1.21.1. */
    public static void hideTooltipPart(ItemStack stack, LegacyTooltipPart part) {
        if (!stack.isEmpty()) ItemStackNbt.view(stack).putInt("HideFlags", ItemTagKeys.HideFlagsKey.of(stack) | part.getMask());
    }

    // ------------------------------------------------------------------ items and containers

    /** {@code item.appendHoverText(stack, level, lines, flag)}: 1.21.1 takes a tooltip context (the level is all a 1.20.1 caller can give). */
    public static void itemAppendHoverText(net.minecraft.world.item.Item item, ItemStack stack, Level level, java.util.List<net.minecraft.network.chat.Component> lines,
                                           net.minecraft.world.item.TooltipFlag flag) {
        item.appendHoverText(stack, BridgeHelpers.tooltipContext(level), lines, flag);
    }

    /** {@code ItemUtils.onContainerDestroyed(entity, stacks)}: takes the stacks as an iterable now. */
    public static Iterable<ItemStack> iterable(java.util.stream.Stream<ItemStack> stacks) {
        return stacks::iterator;
    }

    /** {@code NbtAccounter.UNLIMITED}. */
    public static NbtAccounter unlimitedAccounter() {
        return NbtAccounter.unlimitedHeap();
    }

    /** {@code BundleItem.getContentWeight(stack)}: the bundle's fill in 64ths (1.21.1 keeps it as a fraction of one). */
    public static int bundleContentWeight(ItemStack stack) {
        var contents = stack.get(DataComponents.BUNDLE_CONTENTS);
        return contents == null ? 0 : (int) Math.floor(contents.weight().doubleValue() * 64.0);
    }

    /** {@code BundleItem.getWeight(stack)}: the weight of one stack in 64ths; a filled bundle counts 4 plus its content. */
    public static int bundleItemWeight(ItemStack stack) {
        var contents = stack.get(DataComponents.BUNDLE_CONTENTS);
        if (contents != null) return 4 + bundleContentWeight(stack);
        return 64 / stack.getMaxStackSize();
    }

    // ------------------------------------------------------------------ predicates, registries, entities

    /** {@code StatePropertiesPredicate.fromJson(json)}: a record with a codec now. */
    public static net.minecraft.advancements.critereon.StatePropertiesPredicate statePropertiesFromJson(com.google.gson.JsonElement json) {
        // an absent "state" key (null or JSON null) was StatePropertiesPredicate.ANY up to 1.20.1; 1.21.1 has no ANY: no properties match every state
        if (json == null || json.isJsonNull()) return new net.minecraft.advancements.critereon.StatePropertiesPredicate(java.util.List.of());
        return net.minecraft.advancements.critereon.StatePropertiesPredicate.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json)
                .getOrThrow(com.google.gson.JsonParseException::new);
    }

    /** {@code predicate.serializeToJson()}. */
    public static com.google.gson.JsonElement statePropertiesToJson(net.minecraft.advancements.critereon.StatePropertiesPredicate predicate) {
        return net.minecraft.advancements.critereon.StatePropertiesPredicate.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, predicate)
                .getOrThrow(IllegalStateException::new);
    }

    /** {@code MinMaxBounds.Ints.serializeToJson()}. */
    public static com.google.gson.JsonElement intsToJson(net.minecraft.advancements.critereon.MinMaxBounds.Ints bounds) {
        return net.minecraft.advancements.critereon.MinMaxBounds.Ints.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, bounds)
                .getOrThrow(IllegalStateException::new);
    }

    /**
     * {@code BuiltInRegistries.BANNER_PATTERN}: a data-driven registry now, looked up in the running game's registries on each use (a library may read the
     * field in a static initializer while the client starts, before there is a world).
     */
    public static net.minecraft.core.Registry<BannerPattern> bannerPatternRegistry() {
        return LazyRegistryView1201.of(net.minecraft.core.registries.Registries.BANNER_PATTERN);
    }

    /** {@code AbstractArrow.setShotFromCrossbow(flag)}: 1.21.1 derives the flag from the weapon that fired the arrow; what a mod says counts ({@link CrossbowShot1201}). */
    public static void setShotFromCrossbow(net.minecraft.world.entity.projectile.AbstractArrow arrow, boolean flag) {
        CrossbowShot1201.set(arrow, flag);
    }

    /** {@code CrossbowItem.containsChargedProjectile(crossbow, item)}. */
    public static boolean containsChargedProjectile(ItemStack crossbow, net.minecraft.world.item.Item item) {
        var charged = crossbow.get(DataComponents.CHARGED_PROJECTILES);
        return charged != null && charged.contains(item);
    }

    /** {@code ArmorTrim.getTrim(access, stack)}: the trim component. */
    public static java.util.Optional<net.minecraft.world.item.armortrim.ArmorTrim> getTrim(net.minecraft.core.RegistryAccess access, ItemStack stack) {
        return java.util.Optional.ofNullable(stack.get(DataComponents.TRIM));
    }

    /** {@code crashReport.getFriendlyReport()}: 1.21.1 asks for the kind of report. */
    public static String friendlyReport(net.minecraft.CrashReport report) {
        return report.getFriendlyReport(net.minecraft.ReportType.CRASH);
    }

    /** {@code FinalizeSpawnEvent.getSpawner()}: the spawner of a spawner block entity, null when the mob came from elsewhere. */
    public static net.minecraft.world.level.BaseSpawner finalizeSpawnSpawner(net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent event) {
        var either = event.getSpawner();
        if (either == null) return null;
        return either.left().filter(be -> be instanceof net.minecraft.world.level.block.entity.SpawnerBlockEntity)
                .map(be -> ((net.minecraft.world.level.block.entity.SpawnerBlockEntity) be).getSpawner()).orElse(null);
    }

    /**
     * {@code evaluator.getBlockPathType(getter, x, y, z, mob)}: the path type of the block, asked through a pathfinding context of the mob.
     * 1.20.1 evaluators answered without being prepared; 1.21.1's read the mob and its size that {@code prepare} sets ("this.mob is null"
     * otherwise). An evaluator that is not in use is prepared on a small region around the block for the one question and released
     * after it; one in use (a path search is running) is asked as it stands. Without a mob the block's own path type is the answer.
     */
    public static net.minecraft.world.level.pathfinder.PathType blockPathType(net.minecraft.world.level.pathfinder.NodeEvaluator evaluator,
                                                                          net.minecraft.world.level.BlockGetter getter, int x, int y, int z,
                                                                          net.minecraft.world.entity.Mob mob) {
        if (mob == null) return net.minecraft.world.level.pathfinder.WalkNodeEvaluator.getPathTypeFromState(getter, new BlockPos(x, y, z));
        if (evaluator.mob != null) {
            return evaluator.getPathTypeOfMob(new net.minecraft.world.level.pathfinder.PathfindingContext(mob.level(), mob), x, y, z, mob);
        }
        int r = net.minecraft.util.Mth.ceil(Math.max(mob.getBbWidth(), mob.getBbHeight())) + 2;
        BlockPos at = new BlockPos(x, y, z);
        evaluator.prepare(new net.minecraft.world.level.PathNavigationRegion(mob.level(), at.offset(-r, -r, -r), at.offset(r, r, r)), mob);
        try {
            return evaluator.getPathTypeOfMob(evaluator.currentContext, x, y, z, mob);
        } finally {
            evaluator.done();
        }
    }

    /** {@code state.getBeaconColorMultiplier(level, pos, beaconPos)}: the tint as float RGB, null when the block does not tint the beam. */
    public static float[] beaconColor(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos, BlockPos beacon) {
        Integer rgb = state.getBeaconColorMultiplier(level, pos, beacon);
        if (rgb == null) return null;
        return new float[] {((rgb >> 16) & 255) / 255.0F, ((rgb >> 8) & 255) / 255.0F, (rgb & 255) / 255.0F};
    }

    /** {@code entity.getLootTable()}: the table's name (1.21.1 keeps a resource key). */
    public static net.minecraft.resources.ResourceLocation lootTableLocation(LivingEntity entity) {
        return entity.getLootTable().location();
    }

    /** What {@code super.getLootTable()} and {@code super.getDefaultLootTable()} of a mod's entity got from the parent, as the id 1.20.1 returned. */
    public static Object tableName(net.minecraft.resources.ResourceKey<?> table) {
        return table.location();
    }

    /** {@code super.getDefaultLootTable()} of an entity that is no mob: the default table of its type. */
    public static net.minecraft.resources.ResourceLocation superLootTableLocation(LivingEntity entity) {
        return entity.getType().getDefaultLootTable().location();
    }

    /** The resource key 1.21.1 wants for a loot table name a bridged {@code getLootTable} override returned. */
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.storage.loot.LootTable> lootTableKey(net.minecraft.resources.ResourceLocation location) {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, location);
    }

    // ------------------------------------------------------------------ fluid stacks on the network buffer

    /** {@code buf.writeFluidStack(stack)}: the stack codec wants the registry-aware buffer; a plain one receives the bytes. */
    public static void writeFluidStack(net.minecraft.network.FriendlyByteBuf buf, net.neoforged.neoforge.fluids.FluidStack stack) {
        if (buf instanceof net.minecraft.network.RegistryFriendlyByteBuf reg) {
            net.neoforged.neoforge.fluids.FluidStack.OPTIONAL_STREAM_CODEC.encode(reg, stack);
            return;
        }
        var out = new net.minecraft.network.RegistryFriendlyByteBuf(io.netty.buffer.Unpooled.buffer(), MigrateContext.registries());
        net.neoforged.neoforge.fluids.FluidStack.OPTIONAL_STREAM_CODEC.encode(out, stack);
        buf.writeBytes(out);
    }

    /** {@code buf.readFluidStack()}. */
    public static net.neoforged.neoforge.fluids.FluidStack readFluidStack(net.minecraft.network.FriendlyByteBuf buf) {
        var reg = Round3Compat.registryBuffer(buf);
        int before = reg.readerIndex();
        var stack = net.neoforged.neoforge.fluids.FluidStack.OPTIONAL_STREAM_CODEC.decode(reg);
        if (reg != buf) buf.readerIndex(buf.readerIndex() + (reg.readerIndex() - before));
        return stack;
    }

    /** The same through the buffer extension interface (a call or method reference whose owner is that interface: its rows give no helper descriptor). */
    public static void writeFluidStack(net.neoforged.neoforge.common.extensions.IFriendlyByteBufExtension buf, net.neoforged.neoforge.fluids.FluidStack stack) {
        writeFluidStack((net.minecraft.network.FriendlyByteBuf) buf, stack);
    }

    /** {@code buf.readFluidStack()} through the buffer extension interface. */
    public static net.neoforged.neoforge.fluids.FluidStack readFluidStack(net.neoforged.neoforge.common.extensions.IFriendlyByteBufExtension buf) {
        return readFluidStack((net.minecraft.network.FriendlyByteBuf) buf);
    }

    /** The children 1.21.1's {@code CompositeEntryBase.compose(List)} gets, as the array 1.20.1's {@code compose} took. */
    public static net.minecraft.world.level.storage.loot.entries.ComposableEntryContainer[] composableArray(
            java.util.List<? extends net.minecraft.world.level.storage.loot.entries.ComposableEntryContainer> children) {
        return children.toArray(new net.minecraft.world.level.storage.loot.entries.ComposableEntryContainer[0]);
    }
}
