package org.kylepitcock.legacyconnector.v1_20_1.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundMapItemDataPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raid;
import net.minecraft.world.entity.raid.Raids;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.MapItemColor;
import net.minecraft.world.item.component.WrittenBookContent;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.scores.DisplaySlot;
import net.minecraft.world.scores.Objective;
import net.minecraft.world.scores.Scoreboard;
import net.neoforged.neoforge.common.extensions.IEntityExtension;
import net.neoforged.neoforge.common.extensions.IItemExtension;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Minecraft and NeoForge 1.20.1 methods that 1.21.1 removed or reshaped (mc-calls.tsv rows): each answers what the 1.20.1 method answered, built from
 * the 1.21.1 API that replaced it. Where 1.21.1 needs something the old call did not pass, the value the old method used is supplied (the player's
 * position for a raid, the event's default action or cure).
 */
public final class RemovedCalls1201 {
    private RemovedCalls1201() {}

    // ---- maps ----------------------------------------------------------------------------------------------------------------------------------

    /** {@code ClientboundMapItemDataPacket.getMapId()I}: the map id became a record. */
    public static int getMapId(ClientboundMapItemDataPacket packet) {
        return packet.mapId().id();
    }

    /** {@code MapItem.getSavedData(Integer, Level)}: a null id has no data, as before. */
    public static MapItemSavedData getSavedData(Integer id, Level level) {
        return id == null ? null : net.minecraft.world.item.MapItem.getSavedData(new MapId(id), level);
    }

    /** {@code MapItem.getColor(ItemStack)I}: the map color is a data component (the default color when unset, as the old "MapColor" tag lookup). */
    public static int getMapColor(ItemStack stack) {
        return stack.getOrDefault(DataComponents.MAP_COLOR, MapItemColor.DEFAULT).rgb();
    }

    // ---- scoreboard and chat ---------------------------------------------------------------------------------------------------------------------

    /** {@code Scoreboard.hasObjective(String)Z}. */
    public static boolean hasObjective(Scoreboard board, String name) {
        return board.getObjective(name) != null;
    }

    /** {@code Scoreboard.getDisplayObjective(I)}: display slots became an enum of the same ids. */
    public static Objective getDisplayObjective(Scoreboard board, int slot) {
        DisplaySlot s = DisplaySlot.BY_ID.apply(slot);
        return s == null ? null : board.getDisplayObjective(s);
    }

    /** {@code ClickEvent.Action.getByName(String)}: the action whose serialized name it is, or null. */
    public static ClickEvent.Action clickActionByName(String name) {
        for (ClickEvent.Action a : ClickEvent.Action.values()) if (a.getSerializedName().equals(name)) return a;
        return null;
    }

    /** {@code ComponentUtils.getDisplayName(GameProfile)}: the name, else the id, else "Unknown" (the 1.20.1 order). */
    public static Component profileDisplayName(com.mojang.authlib.GameProfile profile) {
        if (profile.getName() != null) return Component.literal(profile.getName());
        if (profile.getId() != null) return Component.literal(profile.getId().toString());
        return Component.literal("(unknown)");
    }

    // ---- world, items, entities -----------------------------------------------------------------------------------------------------------------

    /** {@code WrittenBookItem.getPageCount(ItemStack)I}: the pages are a data component. */
    public static int bookPageCount(ItemStack stack) {
        WrittenBookContent content = stack.get(DataComponents.WRITTEN_BOOK_CONTENT);
        return content == null ? 0 : content.pages().size();
    }

    /** {@code AbstractHorse.isWearingArmor()Z}: horse armor is body armor. */
    public static boolean isWearingArmor(AbstractHorse horse) {
        return horse.isWearingBodyArmor();
    }

    /** {@code BlockState.shouldSpawnParticlesOnBreak()Z}: renamed. */
    public static boolean shouldSpawnParticlesOnBreak(BlockState state) {
        return state.shouldSpawnTerrainParticles();
    }

    public static boolean shouldSpawnParticlesOnBreak(net.minecraft.world.level.block.state.BlockBehaviour.BlockStateBase state) {
        return state.shouldSpawnTerrainParticles();
    }

    /** {@code Raids.createOrExtendRaid(ServerPlayer)}: 1.21.1 asks for the position, which was the player's. */
    public static Raid createOrExtendRaid(Raids raids, ServerPlayer player) {
        return raids.createOrExtendRaid(player, player.blockPosition());
    }

    /** {@code IItemExtension.isCorrectToolForDrops(ItemStack, BlockState)Z}: the stack-aware check is vanilla's now. */
    public static boolean isCorrectToolForDrops(IItemExtension item, ItemStack stack, BlockState state) {
        return item instanceof Item i ? i.isCorrectToolForDrops(stack, state) : stack.isCorrectToolForDrops(state);
    }

    /** {@code IEntityExtension.serializeNBT()}: the registries come from the running game. */
    public static CompoundTag serializeEntityNBT(IEntityExtension entity) {
        return entity.serializeNBT(MigrateContext.provider());
    }

    /** {@code MerchantOffer.isRequiredItem(ItemStack offered, ItemStack cost)Z}: the offered stack is the cost's item with at least its components. */
    public static boolean isRequiredItem(MerchantOffer offer, ItemStack offered, ItemStack cost) {
        return itemCost(cost).test(offered);
    }

    /** The cost an {@code ItemStack} stood for in a 1.20.1 trade: its item and count (at least one), with its components asked for. */
    public static ItemCost itemCost(ItemStack stack) {
        DataComponentPredicate.Builder b = DataComponentPredicate.builder();
        for (var e : stack.getComponentsPatch().entrySet()) {
            if (e.getValue().isPresent()) addExact(b, e.getKey(), e.getValue().get());
        }
        return new ItemCost(stack.getItemHolder(), Math.max(1, stack.getCount()), b.build());
    }

    @SuppressWarnings("unchecked")
    private static <T> void addExact(DataComponentPredicate.Builder b, net.minecraft.core.component.DataComponentType<T> type, Object value) {
        b.expect(type, (T) value);
    }

    /** The second cost of a 1.20.1 trade: none for an empty stack. */
    public static java.util.Optional<ItemCost> optionalItemCost(ItemStack stack) {
        return stack == null || stack.isEmpty() ? java.util.Optional.empty() : java.util.Optional.of(itemCost(stack));
    }

    // ---- constructor arguments ({@code =args} rows: they serve a subclass's super call as well as a plain new) -----------------------------------

    /** {@code new AABB(BlockPos, BlockPos)} is {@code new AABB(a.x, a.y, a.z, b.x, b.y, b.z)}. */
    public static double blockX(BlockPos pos) {
        return pos.getX();
    }

    public static double blockY(BlockPos pos) {
        return pos.getY();
    }

    public static double blockZ(BlockPos pos) {
        return pos.getZ();
    }

    /** {@code new FluidStack(FluidStack other, int amount)}: the other stack's fluid and components with the new amount. */
    public static Holder<net.minecraft.world.level.material.Fluid> fluidHolder(net.neoforged.neoforge.fluids.FluidStack other) {
        return other.getFluidHolder();
    }

    public static net.minecraft.core.component.DataComponentPatch fluidPatch(net.neoforged.neoforge.fluids.FluidStack other) {
        return other.getComponentsPatch();
    }

    // ---- batch 2 --------------------------------------------------------------------------------------------------------------------------------

    /** {@code ItemStack.sameItem(a, b)} (1.19): renamed {@code isSameItem}. */
    public static boolean sameItem(ItemStack a, ItemStack b) {
        return ItemStack.isSameItem(a, b);
    }

    /** {@code CompassItem.getLodestoneDimension(CompoundTag)}: the dimension a 1.20.1 lodestone compass tag names ("LodestoneDimension"). */
    public static java.util.Optional<net.minecraft.resources.ResourceKey<Level>> getLodestoneDimension(CompoundTag tag) {
        if (tag == null || !tag.contains("LodestoneDimension")) return java.util.Optional.empty();
        return Level.RESOURCE_KEY_CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag.get("LodestoneDimension")).result();
    }

    /** {@code new BeaconBeamSection(float[] rgb)}: the colour is one ARGB int now (opaque, as the beam was). */
    public static int beamColor(float[] rgb) {
        return Round13Compat.rgbToInt(rgb); // the same colour the plain-new factory builds
    }

    /** {@code DecoratedPotPatterns.getResourceKey(Item)}: renamed {@code getPatternFromItem}. */
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.block.entity.DecoratedPotPattern> potPattern(Item item) {
        return net.minecraft.world.level.block.entity.DecoratedPotPatterns.getPatternFromItem(item);
    }

    /** {@code IForgeEntity.canUpdate()Z}: Forge's per-entity tick switch is gone; every entity ticks (its default answer). */
    public static boolean canUpdate(Entity entity) {
        return true;
    }

    /** {@code PlayerList.getPlayerForLogin(GameProfile)}: the client options were added; a new player has the defaults. */
    public static ServerPlayer getPlayerForLogin(net.minecraft.server.players.PlayerList list, com.mojang.authlib.GameProfile profile) {
        return list.getPlayerForLogin(profile, net.minecraft.server.level.ClientInformation.createDefault());
    }

    /** {@code new RecipeManager(ICondition.IContext)} (also a subclass's super call): 1.21.1 builds it with the registries, which conditions are evaluated with. */
    public static net.minecraft.core.HolderLookup.Provider recipeProvider(net.neoforged.neoforge.common.conditions.ICondition.IContext context) {
        return MigrateContext.registries(); // as the plain-new factory
    }

    /** {@code CopyNameFunction.NameSource.getByName(String)}: the source with that serialized name. */
    public static net.minecraft.world.level.storage.loot.functions.CopyNameFunction.NameSource nameSourceByName(String name) {
        for (var s : net.minecraft.world.level.storage.loot.functions.CopyNameFunction.NameSource.values()) if (s.getSerializedName().equals(name)) return s;
        throw new IllegalArgumentException("Invalid name source " + name);
    }

    /** {@code CraftingMenu.slotChangedCraftingGrid(...)} gained the last recipe as a hint: none, so the grid is looked up as before ({@code =args} token without arguments). */
    public static net.minecraft.world.item.crafting.RecipeHolder<net.minecraft.world.item.crafting.CraftingRecipe> noRecipeHint() {
        return null;
    }

    /** An advancement predicate 1.21.1 takes as optional (absent for null, which 1.20.1 read as "any"). */
    public static java.util.Optional<net.minecraft.advancements.critereon.ContextAwarePredicate> optionalPredicate(net.minecraft.advancements.critereon.ContextAwarePredicate value) {
        return java.util.Optional.ofNullable(value);
    }

    /** {@code LocationPredicate.inStructure(ResourceKey)}: a predicate on the structure registered under the key. */
    public static net.minecraft.advancements.critereon.LocationPredicate inStructure(net.minecraft.resources.ResourceKey<net.minecraft.world.level.levelgen.structure.Structure> key) {
        var structure = MigrateContext.provider().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).getOrThrow(key);
        return net.minecraft.advancements.critereon.LocationPredicate.Builder.inStructure(structure).build();
    }

    // ---- batch 3 --------------------------------------------------------------------------------------------------------------------------------

    /** {@code SignBlockEntity.getTextFacingPlayer(player)}: the side the player looks at. */
    public static net.minecraft.world.level.block.entity.SignText getTextFacingPlayer(net.minecraft.world.level.block.entity.SignBlockEntity sign, Player player) {
        return sign.getText(sign.isFacingFrontText(player));
    }

    /** {@code PlayerMap.getPlayers(long)}: 1.20.1 ignored the chunk position and answered every player of the map. */
    public static java.util.Set<ServerPlayer> getPlayers(net.minecraft.server.level.PlayerMap map, long chunkPos) {
        return map.getAllPlayers();
    }

    /** {@code ItemStack.hasAdventureModeBreakTagForBlock(registry, block)}: the can-break component decides now. */
    public static boolean hasAdventureModeBreakTagForBlock(ItemStack stack, net.minecraft.core.Registry<?> registry, net.minecraft.world.level.block.state.pattern.BlockInWorld block) {
        return stack.canBreakBlockInAdventureMode(block);
    }

    /** {@code Level.createFireworks(x, y, z, dx, dy, dz, tag)}: the explosions of the 1.20.1 firework tag ("Explosions": Type, Colors, FadeColors, Flicker, Trail). */
    public static void createFireworks(Level level, double x, double y, double z, double dx, double dy, double dz, CompoundTag tag) {
        java.util.List<net.minecraft.world.item.component.FireworkExplosion> explosions = new java.util.ArrayList<>();
        if (tag != null) {
            net.minecraft.nbt.ListTag list = tag.getList("Explosions", net.minecraft.nbt.Tag.TAG_COMPOUND);
            for (int i = 0; i < list.size(); i++) {
                CompoundTag e = list.getCompound(i);
                explosions.add(new net.minecraft.world.item.component.FireworkExplosion(net.minecraft.world.item.component.FireworkExplosion.Shape.byId(e.getByte("Type")),
                        new it.unimi.dsi.fastutil.ints.IntArrayList(e.getIntArray("Colors")), new it.unimi.dsi.fastutil.ints.IntArrayList(e.getIntArray("FadeColors")),
                        e.getBoolean("Trail"), e.getBoolean("Flicker")));
            }
        }
        level.createFireworks(x, y, z, dx, dy, dz, explosions);
    }

    /** {@code Block.getBeaconColorMultiplier(...)} answered red, green, blue as 0-1 floats (null: the block does not tint the beam); an ARGB Integer now. */
    public static float[] getBeaconColorMultiplier(net.minecraft.world.level.block.Block block, BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos,
            BlockPos beaconPos) {
        Integer c = block.getBeaconColorMultiplier(state, level, pos, beaconPos);
        if (c == null) return null;
        return new float[] {(c >> 16 & 255) / 255.0F, (c >> 8 & 255) / 255.0F, (c & 255) / 255.0F};
    }

    /** A super call of the old {@code getBeaconColorMultiplier}: the default of 1.20.1 Forge and of 1.21.1 NeoForge alike, no tint. */
    public static float[] superBeaconColorMultiplier(net.minecraft.world.level.block.Block block, BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos,
            BlockPos beaconPos) {
        return null;
    }

    /** A mod block's old {@code getBeaconColorMultiplier} answer (0-1 floats, null for none) as the opaque ARGB colour 1.21.1 asks for. */
    public static Integer beaconColorInt(float[] rgb) {
        return rgb == null ? null : Round13Compat.rgbToInt(rgb);
    }

    /** The spawner of a 1.20.1 {@code FinalizeSpawn} event: 1.21.1 names its owner (block entity or entity); the spawn NBT is not part of the event any more. */
    public static com.mojang.datafixers.util.Either<net.minecraft.world.level.block.entity.BlockEntity, Entity> spawnerOwner(net.minecraft.world.level.BaseSpawner spawner) {
        return spawner == null ? null : spawner.getOwner();
    }

    /** {@code new RegionFile(path, dir, sync)}: 1.21.1 also takes what the region stores, used only for logging and profiling. */
    public static net.minecraft.world.level.chunk.storage.RegionStorageInfo regionInfo(java.nio.file.Path path) {
        return new net.minecraft.world.level.chunk.storage.RegionStorageInfo("legacy", Level.OVERWORLD, "chunk");
    }

    /** {@code new ClientboundBlockEntityDataPacket(buf)}: read with the packet's codec. */
    public static net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket blockEntityDataPacket(net.minecraft.network.FriendlyByteBuf buf) {
        return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.STREAM_CODEC.decode(MigrateContext.registryBuf(buf));
    }

    /** {@code ClientboundBlockEntityDataPacket.write(buf)}: written with the packet's codec. */
    public static void write(net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket packet, net.minecraft.network.FriendlyByteBuf buf) {
        net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.STREAM_CODEC.encode(MigrateContext.registryBuf(buf), packet);
    }

    /** {@code new ClientboundMapItemDataPacket(buf)}: read with the packet's codec. */
    public static net.minecraft.network.protocol.game.ClientboundMapItemDataPacket mapItemDataPacket(net.minecraft.network.FriendlyByteBuf buf) {
        return net.minecraft.network.protocol.game.ClientboundMapItemDataPacket.STREAM_CODEC.decode(MigrateContext.registryBuf(buf));
    }

    /** {@code ClientboundMapItemDataPacket.write(buf)}: written with the packet's codec. */
    public static void write(net.minecraft.network.protocol.game.ClientboundMapItemDataPacket packet, net.minecraft.network.FriendlyByteBuf buf) {
        net.minecraft.network.protocol.game.ClientboundMapItemDataPacket.STREAM_CODEC.encode(MigrateContext.registryBuf(buf), packet);
    }

    /** {@code new ClientboundRespawnPacket(dimensionType, dimension, seed, mode, previousMode, debug, flat, keep, deathPos, portalCooldown)}: the spawn info is one record. */
    public static net.minecraft.network.protocol.game.ClientboundRespawnPacket respawnPacket(net.minecraft.resources.ResourceKey<net.minecraft.world.level.dimension.DimensionType> type,
            net.minecraft.resources.ResourceKey<Level> dimension, long seed, net.minecraft.world.level.GameType mode, net.minecraft.world.level.GameType previous, boolean debug,
            boolean flat, byte keep, java.util.Optional<net.minecraft.core.GlobalPos> deathPos, int portalCooldown) {
        var holder = MigrateContext.registries().registryOrThrow(net.minecraft.core.registries.Registries.DIMENSION_TYPE).getHolderOrThrow(type);
        return new net.minecraft.network.protocol.game.ClientboundRespawnPacket(
                new net.minecraft.network.protocol.game.CommonPlayerSpawnInfo(holder, dimension, seed, mode, previous, debug, flat, deathPos, portalCooldown), keep);
    }

    /** The conditions of a 1.20.1 loot function or entry (an array) as the list 1.21.1 takes. */
    public static java.util.List<net.minecraft.world.level.storage.loot.predicates.LootItemCondition> conditionList(
            net.minecraft.world.level.storage.loot.predicates.LootItemCondition[] conditions) {
        return conditions == null ? java.util.List.of() : java.util.List.of(conditions);
    }

    /** {@code SetLoreFunction}'s 1.20.1 "replace" flag: replace the lore, else append to it. */
    public static net.minecraft.world.level.storage.loot.functions.ListOperation loreOperation(boolean replace) {
        return replace ? net.minecraft.world.level.storage.loot.functions.ListOperation.ReplaceAll.INSTANCE
                : net.minecraft.world.level.storage.loot.functions.ListOperation.Append.INSTANCE;
    }

    /** A loot entity target 1.21.1 takes as optional (absent for null). */
    public static java.util.Optional<net.minecraft.world.level.storage.loot.LootContext.EntityTarget> entityTarget(net.minecraft.world.level.storage.loot.LootContext.EntityTarget target) {
        return java.util.Optional.ofNullable(target);
    }

    /** {@code FluidStack.getChildTag(key)}: a compound of the stack's NBT (its custom data); null when the stack has none. */
    public static CompoundTag getChildTag(net.neoforged.neoforge.fluids.FluidStack stack, String key) {
        var data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
        return data == null ? null : data.copyTag().getCompound(key);
    }

    /** {@code ItemPredicate.Builder.hasNbt(tag)}: the item's custom data must contain the tag. */
    public static net.minecraft.advancements.critereon.ItemPredicate.Builder hasNbt(net.minecraft.advancements.critereon.ItemPredicate.Builder builder, CompoundTag tag) {
        return builder.withSubPredicate(net.minecraft.advancements.critereon.ItemSubPredicates.CUSTOM_DATA, net.minecraft.advancements.critereon.ItemCustomDataPredicate.customData(new net.minecraft.advancements.critereon.NbtPredicate(tag)));
    }

    /** {@code EntityPredicate.Builder.flags(predicate)}: 1.21.1 takes a builder, filled with the predicate's flags. */
    public static net.minecraft.advancements.critereon.EntityPredicate.Builder flags(net.minecraft.advancements.critereon.EntityPredicate.Builder builder, net.minecraft.advancements.critereon.EntityFlagsPredicate flags) {
        var b = net.minecraft.advancements.critereon.EntityFlagsPredicate.Builder.flags();
        flags.isOnGround().ifPresent(b::setOnGround);
        flags.isOnFire().ifPresent(b::setOnFire);
        flags.isCrouching().ifPresent(b::setCrouching);
        flags.isSprinting().ifPresent(b::setSprinting);
        flags.isSwimming().ifPresent(b::setSwimming);
        flags.isFlying().ifPresent(b::setIsFlying);
        flags.isBaby().ifPresent(b::setIsBaby);
        return builder.flags(b);
    }

    /** {@code AdvancementRequirements.Strategy.createRequirements(criteria)}: the requirement groups as arrays. */
    public static String[][] createRequirements(net.minecraft.advancements.AdvancementRequirements.Strategy strategy, java.util.Collection<String> criteria) {
        return strategy.create(criteria).requirements().stream().map(l -> l.toArray(new String[0])).toArray(String[][]::new);
    }

    private static <T> com.google.gson.JsonElement toJson(com.mojang.serialization.Codec<T> codec, T value) {
        return codec.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, value).getOrThrow();
    }

    /** {@code DamageSourcePredicate.serializeToJson()}: written with the predicate's codec. */
    public static com.google.gson.JsonElement serializeToJson(net.minecraft.advancements.critereon.DamageSourcePredicate p) {
        return toJson(net.minecraft.advancements.critereon.DamageSourcePredicate.CODEC, p);
    }

    /** {@code EntityFlagsPredicate.serializeToJson()}: written with the predicate's codec. */
    public static com.google.gson.JsonElement serializeToJson(net.minecraft.advancements.critereon.EntityFlagsPredicate p) {
        return toJson(net.minecraft.advancements.critereon.EntityFlagsPredicate.CODEC, p);
    }

    /** {@code MobEffectsPredicate.serializeToJson()}: written with the predicate's codec. */
    public static com.google.gson.JsonElement serializeToJson(net.minecraft.advancements.critereon.MobEffectsPredicate p) {
        return toJson(net.minecraft.advancements.critereon.MobEffectsPredicate.CODEC, p);
    }

    /** {@code NbtPredicate.serializeToJson()}: written with the predicate's codec. */
    public static com.google.gson.JsonElement serializeToJson(net.minecraft.advancements.critereon.NbtPredicate p) {
        return toJson(net.minecraft.advancements.critereon.NbtPredicate.CODEC, p);
    }

    /** {@code EntityFlagsPredicate.fromJson(json)}: read with the codec; absent (1.20.1's ANY) is the predicate without flags. */
    public static net.minecraft.advancements.critereon.EntityFlagsPredicate entityFlagsFromJson(com.google.gson.JsonElement json) {
        if (json == null || json.isJsonNull()) return net.minecraft.advancements.critereon.EntityFlagsPredicate.Builder.flags().build();
        return net.minecraft.advancements.critereon.EntityFlagsPredicate.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
    }

    /** {@code MobEffectsPredicate.fromJson(json)}: read with the codec; absent (1.20.1's ANY) is the predicate without effects. */
    public static net.minecraft.advancements.critereon.MobEffectsPredicate mobEffectsFromJson(com.google.gson.JsonElement json) {
        if (json == null || json.isJsonNull()) return new net.minecraft.advancements.critereon.MobEffectsPredicate(java.util.Map.of());
        return net.minecraft.advancements.critereon.MobEffectsPredicate.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow();
    }

    // ---- batch 4: members inherited by mod classes, accessor fields ----------------------------------------------------------------------------

    /** {@code CrossbowItem.getChargedProjectiles(stack)} (1.20.1, static): the charged projectiles component's items. */
    public static java.util.List<ItemStack> getChargedProjectiles(ItemStack crossbow) {
        var charged = crossbow.get(DataComponents.CHARGED_PROJECTILES);
        return charged == null ? new java.util.ArrayList<>() : new java.util.ArrayList<>(charged.getItems());
    }

    /** {@code CrossbowItem.getShootingPower(stack)} (1.20.1, static): 1.6 with a firework charged, else 3.15. */
    public static float getShootingPower(ItemStack crossbow) {
        var charged = crossbow.get(DataComponents.CHARGED_PROJECTILES);
        return charged != null && charged.contains(net.minecraft.world.item.Items.FIREWORK_ROCKET) ? 1.6F : 3.15F;
    }

    /** {@code CrossbowItem.onCrossbowShot(level, shooter, stack)} (1.20.1, static): the shot trigger and statistic, then the crossbow is unloaded. */
    public static void onCrossbowShot(Level level, LivingEntity shooter, ItemStack crossbow) {
        if (shooter instanceof ServerPlayer player) {
            if (!level.isClientSide) net.minecraft.advancements.CriteriaTriggers.SHOT_CROSSBOW.trigger(player, crossbow);
            player.awardStat(net.minecraft.stats.Stats.ITEM_USED.get(crossbow.getItem()));
        }
        crossbow.set(DataComponents.CHARGED_PROJECTILES, net.minecraft.world.item.component.ChargedProjectiles.EMPTY);
    }

    /** {@code AbstractFurnaceMenu.getBurnProgress()} answered the arrow's width in pixels (0-24); 1.21.1 answers the fraction. Same integer formula. */
    public static int getBurnProgress(net.minecraft.world.inventory.AbstractFurnaceMenu menu) {
        int progress = menu.data.get(2), total = menu.data.get(3);
        return total != 0 && progress != 0 ? progress * 24 / total : 0;
    }

    /** {@code AbstractFurnaceMenu.getLitProgress()} answered the flame's height in pixels (0-13); 1.21.1 answers the fraction. Same integer formula. */
    public static int getLitProgress(net.minecraft.world.inventory.AbstractFurnaceMenu menu) {
        int total = menu.data.get(1);
        if (total == 0) total = 200;
        return menu.data.get(0) * 13 / total;
    }

    /** {@code WorldGenRegion.firstPos} (1.20.1 field): the lowest chunk of the region's cache. */
    public static net.minecraft.world.level.ChunkPos worldGenFirstPos(net.minecraft.server.level.WorldGenRegion region) {
        return new net.minecraft.world.level.ChunkPos(region.cache.minX, region.cache.minZ);
    }

    /** {@code WorldGenRegion.size} (1.20.1 field): the region's width in chunks. */
    public static int worldGenSize(net.minecraft.server.level.WorldGenRegion region) {
        return region.cache.sizeX;
    }

    /** A duration set before the effect (1.20.1 kept two fields; 1.21.1 keeps one list of effect entries). */
    private static final java.util.Map<net.minecraft.world.entity.animal.MushroomCow, Integer> PENDING_STEW_DURATION =
            java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** {@code MushroomCow.effect} (1.20.1 field): the effect of its stew, the first of the 1.21.1 list; null for none. */
    public static MobEffect mushroomEffect(net.minecraft.world.entity.animal.MushroomCow cow) {
        var e = cow.stewEffects;
        return e == null || e.effects().isEmpty() ? null : e.effects().get(0).effect().value();
    }

    /** {@code MushroomCow.effectDuration} (1.20.1 field). */
    public static int mushroomEffectDuration(net.minecraft.world.entity.animal.MushroomCow cow) {
        var e = cow.stewEffects;
        if (e == null || e.effects().isEmpty()) return PENDING_STEW_DURATION.getOrDefault(cow, 0);
        return e.effects().get(0).duration();
    }

    /** Writes {@code MushroomCow.effect}: the stew has this one effect, with the duration set before (null: no stew effect). */
    public static void setMushroomEffect(net.minecraft.world.entity.animal.MushroomCow cow, MobEffect effect) {
        if (effect == null) {
            cow.stewEffects = null;
            return;
        }
        int duration = mushroomEffectDuration(cow);
        PENDING_STEW_DURATION.remove(cow);
        cow.stewEffects = new net.minecraft.world.item.component.SuspiciousStewEffects(
                java.util.List.of(new net.minecraft.world.item.component.SuspiciousStewEffects.Entry(HolderCompat.holder(effect), duration)));
    }

    /** Writes {@code MushroomCow.effectDuration}: the duration of the stew's effect, kept for the effect set next when there is none yet. */
    public static void setMushroomEffectDuration(net.minecraft.world.entity.animal.MushroomCow cow, int duration) {
        var e = cow.stewEffects;
        if (e == null || e.effects().isEmpty()) {
            PENDING_STEW_DURATION.put(cow, duration);
            return;
        }
        cow.stewEffects = new net.minecraft.world.item.component.SuspiciousStewEffects(
                java.util.List.of(new net.minecraft.world.item.component.SuspiciousStewEffects.Entry(e.effects().get(0).effect(), duration)));
    }

    /** {@code BlockBehaviour.Properties.offsetFunction} (1.20.1: optional; 1.21.1: null for none). */
    public static java.util.Optional<net.minecraft.world.level.block.state.BlockBehaviour.OffsetFunction> offsetFunction(
            net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        return java.util.Optional.ofNullable(properties.offsetFunction);
    }

    /** Writes {@code BlockBehaviour.Properties.offsetFunction}. */
    public static void setOffsetFunction(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties,
            java.util.Optional<net.minecraft.world.level.block.state.BlockBehaviour.OffsetFunction> function) {
        properties.offsetFunction = function == null ? null : function.orElse(null);
    }

    // ---- events ----------------------------------------------------------------------------------------------------------------------------------

    /** {@code new LeftClickBlock(Player, BlockPos, Direction)}: the 1.20.1 event was the start of a click. */
    public static PlayerInteractEvent.LeftClickBlock leftClickBlock(Player player, BlockPos pos, Direction face) {
        return new PlayerInteractEvent.LeftClickBlock(player, pos, face, PlayerInteractEvent.LeftClickBlock.Action.START);
    }

    /** {@code new MobEffectEvent.Remove(LivingEntity, MobEffect)}: no cure named, as the 1.20.1 event had none. */
    @SuppressWarnings("unchecked")
    public static MobEffectEvent.Remove effectRemove(LivingEntity entity, MobEffect effect) {
        return new MobEffectEvent.Remove(entity, (Holder<MobEffect>) HolderCompat.holderOf(effect), null);
    }

    /** {@code new MobEffectEvent.Applicable(LivingEntity, MobEffectInstance)}: no source entity, as the 1.20.1 event had none. */
    public static MobEffectEvent.Applicable effectApplicable(LivingEntity entity, MobEffectInstance instance) {
        return new MobEffectEvent.Applicable(entity, instance, (Entity) null);
    }
}
