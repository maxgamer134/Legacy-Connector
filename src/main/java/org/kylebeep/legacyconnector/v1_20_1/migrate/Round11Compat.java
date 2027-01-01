package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.google.gson.JsonObject;
import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Lifecycle;
import java.net.URI;
import java.net.URL;
import java.util.List;
import java.util.Optional;
import net.minecraft.BlockUtil;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistrationInfo;
import net.minecraft.core.WritableRegistry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.NetherPortalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.portal.PortalForcer;
import net.minecraft.world.level.storage.loot.LootPool;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.entries.LootItem;
import net.minecraft.world.level.storage.loot.entries.LootPoolEntryContainer;
import net.minecraft.world.level.storage.loot.entries.LootPoolSingletonContainer;
import net.minecraft.world.level.storage.loot.entries.NestedLootTable;
import net.minecraft.world.level.storage.loot.functions.ApplyBonusCount;
import net.minecraft.world.level.storage.loot.functions.EnchantWithLevelsFunction;
import net.minecraft.world.level.storage.loot.functions.EnchantedCountIncreaseFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemConditionalFunction;
import net.minecraft.world.level.storage.loot.functions.LootItemFunction;
import net.minecraft.world.level.storage.loot.predicates.BonusLevelTableCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceCondition;
import net.minecraft.world.level.storage.loot.predicates.LootItemRandomChanceWithEnchantedBonusCondition;
import net.minecraft.world.level.storage.loot.providers.number.ConstantValue;
import net.minecraft.world.level.storage.loot.providers.number.NumberProvider;

/**
 * Common-side helpers of gap round 11 (1.20.1 mods on 1.21.1): loot tables, registries, portals. Reached from {@code mc-calls.tsv} and {@code mc-classes.tsv}.
 */
public final class Round11Compat {
    private Round11Compat() {}

    // ---- loot: looting and bonus functions --------------------------------------------------------------------------------------------------

    /** {@code LootingEnchantFunction.lootingMultiplier(count)}: the class is {@code EnchantedCountIncreaseFunction} now, which also needs the registries. */
    public static EnchantedCountIncreaseFunction.Builder lootingMultiplier(NumberProvider count) {
        return EnchantedCountIncreaseFunction.lootingMultiplier(MigrateContext.provider(), count);
    }

    /** {@code LootItemRandomChanceWithLootingCondition.randomChanceAndLootingBoost(base, perLevel)}. */
    public static LootItemCondition.Builder randomChanceAndLootingBoost(float base, float perLevel) {
        return LootItemRandomChanceWithEnchantedBonusCondition.randomChanceAndLootingBoost(MigrateContext.provider(), base, perLevel);
    }

    /** 1.20.1's {@code ApplyBonusCount.FormulaDeserializer}: reads a formula from the {@code parameters} object of a loot function JSON. */
    public interface LegacyFormulaDeserializer {
        ApplyBonusCount.Formula deserialize(com.google.gson.JsonObject json, com.google.gson.JsonDeserializationContext context);
    }

    private static volatile java.util.Map<net.minecraft.resources.ResourceLocation, LegacyFormulaDeserializer> formulaDeserializers;

    /** 1.20.1's static {@code ApplyBonusCount.FORMULAS} (id to deserializer), built from 1.21.1's formula types and their codecs. */
    public static java.util.Map<net.minecraft.resources.ResourceLocation, LegacyFormulaDeserializer> legacyFormulas() {
        java.util.Map<net.minecraft.resources.ResourceLocation, LegacyFormulaDeserializer> map = formulaDeserializers;
        if (map == null) {
            map = new java.util.HashMap<>();
            for (ApplyBonusCount.FormulaType type : ApplyBonusCount.FORMULAS.values()) {
                @SuppressWarnings("unchecked")
                com.mojang.serialization.Codec<ApplyBonusCount.Formula> codec =
                        (com.mojang.serialization.Codec<ApplyBonusCount.Formula>) type.codec();
                map.put(type.id(), (json, ctx) -> codec.parse(com.mojang.serialization.JsonOps.INSTANCE, json)
                        .getOrThrow(msg -> new com.google.gson.JsonParseException(String.valueOf(msg))));
            }
            formulaDeserializers = map;
        }
        return map;
    }

    /** 1.20.1's {@code Formula.getType()} was the formula's id. */
    public static net.minecraft.resources.ResourceLocation formulaTypeId(ApplyBonusCount.Formula formula) {
        return formula.getType().id();
    }

    /** 1.20.1's {@code Formula.serializeParams(JsonObject, JsonSerializationContext)}. */
    @SuppressWarnings("unchecked")
    public static void serializeFormula(ApplyBonusCount.Formula formula, com.google.gson.JsonObject out, com.google.gson.JsonSerializationContext ctx) {
        com.mojang.serialization.Codec<ApplyBonusCount.Formula> codec =
                (com.mojang.serialization.Codec<ApplyBonusCount.Formula>) formula.getType().codec();
        com.google.gson.JsonElement e = codec.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, formula)
                .getOrThrow(msg -> new com.google.gson.JsonParseException(String.valueOf(msg)));
        if (e instanceof com.google.gson.JsonObject o) o.entrySet().forEach(en -> out.add(en.getKey(), en.getValue()));
    }

    /** 1.20.1's {@code LootContextParamSets.get(id)} (null when unknown); 1.21.1 keeps the registry as a public BiMap. */
    public static net.minecraft.world.level.storage.loot.parameters.LootContextParamSet lootParamSet(net.minecraft.resources.ResourceLocation id) {
        return net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.REGISTRY.get(id);
    }

    /** 1.20.1's {@code LootContextParamSets.getKey(set)} (null when unregistered). */
    public static net.minecraft.resources.ResourceLocation lootParamSetKey(net.minecraft.world.level.storage.loot.parameters.LootContextParamSet set) {
        return net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.REGISTRY.inverse().get(set);
    }

    public static LootItemConditionalFunction.Builder<?> addOreBonusCount(LegacyEnchantment e) {
        return ApplyBonusCount.addOreBonusCount(e.holder());
    }

    public static LootItemConditionalFunction.Builder<?> addUniformBonusCount(LegacyEnchantment e) {
        return ApplyBonusCount.addUniformBonusCount(e.holder());
    }

    public static LootItemConditionalFunction.Builder<?> addUniformBonusCount(LegacyEnchantment e, int multiplier) {
        return ApplyBonusCount.addUniformBonusCount(e.holder(), multiplier);
    }

    public static LootItemConditionalFunction.Builder<?> addBonusBinomialDistributionCount(LegacyEnchantment e, float probability, int extraRounds) {
        return ApplyBonusCount.addBonusBinomialDistributionCount(e.holder(), probability, extraRounds);
    }

    public static LootItemCondition.Builder bonusLevelFlatChance(LegacyEnchantment e, float[] chances) {
        return BonusLevelTableCondition.bonusLevelFlatChance(e.holder(), chances);
    }

    /** {@code EnchantWithLevelsFunction.enchantWithLevels(levels)}: without {@code allowTreasure()} what an enchanting table offers. */
    public static EnchantWithLevelsFunction.Builder enchantWithLevels(NumberProvider levels) {
        return new RollTimeEnchantWithLevels1201.Builder(levels);
    }

    /** {@code EnchantWithLevelsFunction.Builder.allowTreasure()}; a builder 1.21.1's own method made takes treasure already. */
    public static EnchantWithLevelsFunction.Builder allowTreasure(EnchantWithLevelsFunction.Builder b) {
        return b instanceof RollTimeEnchantWithLevels1201.Builder old ? old.allowTreasure() : b;
    }

    // ---- loot: reads of fields whose type changed ---------------------------------------------------------------------------------------------

    /** {@code LootTable.pools} was an array. */
    public static LootPool[] tablePools(LootTable table) {
        return table.pools.toArray(new LootPool[0]);
    }

    /** {@code LootTable.functions} (field read, accessor included) was an array. */
    public static net.minecraft.world.level.storage.loot.functions.LootItemFunction[] tableFunctions(LootTable table) {
        return table.functions.toArray(new net.minecraft.world.level.storage.loot.functions.LootItemFunction[0]);
    }

    /**
     * {@code LootTable.functions = array} (field write, a mutable accessor included). The table's composite function is not recomputed: 1.19.2
     * kept both fields, and mods that change the functions set the composite function themselves.
     */
    public static void setTableFunctions(LootTable table, net.minecraft.world.level.storage.loot.functions.LootItemFunction[] functions) {
        table.functions = java.util.List.of(functions);
    }

    /** {@code LootPool.conditions} was an array. */
    public static LootItemCondition[] poolConditions(LootPool pool) {
        return pool.conditions.toArray(new LootItemCondition[0]);
    }

    /** {@code CompositeEntryBase.children} was an array. */
    public static LootPoolEntryContainer[] compositeChildren(net.minecraft.world.level.storage.loot.entries.CompositeEntryBase entry) {
        return entry.children.toArray(new LootPoolEntryContainer[0]);
    }

    /** Forge's {@code builder.pool(pool)}: a pool that is already built. */
    public static net.minecraft.world.level.storage.loot.LootTable.Builder tablePool(net.minecraft.world.level.storage.loot.LootTable.Builder builder,
            LootPool pool) {
        builder.pools.add(pool);
        return builder;
    }

    /** 1.20.1's {@code FollowOwnerGoal.canTeleportTo(pos)}: the check moved to the tamed animal. */
    public static boolean canTeleportTo(net.minecraft.world.entity.ai.goal.FollowOwnerGoal goal, net.minecraft.core.BlockPos pos) {
        return goal.tamable.canTeleportTo(pos);
    }

    /** {@code LootPool.functions} was an array. */
    public static LootItemFunction[] poolFunctions(LootPool pool) {
        return pool.functions.toArray(new LootItemFunction[0]);
    }

    /** {@code new LootPool(entries, conditions, functions, rolls, bonusRolls, name)}: arrays and a name that may be null up to 1.20.1. */
    public static LootPool newPool(LootPoolEntryContainer[] entries, LootItemCondition[] conditions, LootItemFunction[] functions,
            net.minecraft.world.level.storage.loot.providers.number.NumberProvider rolls,
            net.minecraft.world.level.storage.loot.providers.number.NumberProvider bonusRolls, String name) {
        return new LootPool(java.util.List.of(entries), java.util.List.of(conditions), java.util.List.of(functions), rolls, bonusRolls,
                java.util.Optional.ofNullable(name));
    }

    /** {@code LootPoolEntryContainer.conditions} (read through any entry class) was an array. */
    public static LootItemCondition[] entryConditions(LootPoolEntryContainer entry) {
        return entry.conditions.toArray(new LootItemCondition[0]);
    }

    /** {@code LootPoolSingletonContainer.functions} was an array. */
    public static LootItemFunction[] entryFunctions(LootPoolSingletonContainer entry) {
        return entry.functions.toArray(new LootItemFunction[0]);
    }

    /** {@code LootItem.item} is a holder now. */
    public static Item lootItemItem(LootItem entry) {
        return entry.item.value();
    }

    /**
     * {@code LootTableReference.name} (the id of the referenced table). A reference that carries a table inline (1.21.1 only) answers the empty table id:
     * APPROXIMATION, 1.20.1 had no such entries.
     */
    public static ResourceLocation nestedName(NestedLootTable entry) {
        Either<ResourceKey<LootTable>, LootTable> c = entry.contents;
        return c.left().map(ResourceKey::location).orElse(ResourceLocation.withDefaultNamespace("empty"));
    }

    /**
     * {@code LootItemRandomChanceCondition.probability}. APPROXIMATION: the chance is a number provider now; a constant answers its value, any other provider 0
     * (a context is needed to roll it).
     */
    public static float chanceProbability(LootItemRandomChanceCondition c) {
        return c.chance() instanceof ConstantValue v ? v.value() : 0f;
    }

    /** {@code new ServerPacksSource()}: the validator of 1.21.1 decides which symbolic links a pack may contain; none are allowed here. */
    public static ServerPacksSource serverPacksSource() {
        return new ServerPacksSource(new net.minecraft.world.level.validation.DirectoryValidator(path -> false));
    }

    /** {@code BlockBehaviour.Properties.drops} (the loot table id set with {@code lootFrom}/{@code noLootTable}); a resource key in 1.21.1. */
    public static ResourceLocation propsDrops(net.minecraft.world.level.block.state.BlockBehaviour.Properties props) {
        return props.drops == null ? null : props.drops.location();
    }

    /** The entry array of {@code CompositeEntryBase}'s constructor as the list 1.21.1 takes. */
    public static List<LootPoolEntryContainer> entryList(LootPoolEntryContainer[] entries) {
        return entries == null ? List.of() : List.of(entries);
    }

    // ---- ingredients -------------------------------------------------------------------------------------------------------------------------

    /** {@code Ingredient.TagValue.serialize()}: the JSON of a tag ingredient entry, {@code {"tag": "<id>"}}. */
    public static JsonObject tagValueSerialize(Ingredient.TagValue value) {
        JsonObject o = new JsonObject();
        o.addProperty("tag", value.tag().location().toString());
        return o;
    }

    // ---- registries --------------------------------------------------------------------------------------------------------------------------

    /** {@code WritableRegistry.register(key, value, lifecycle)}: the lifecycle is part of the registration info now. */
    public static <T> Holder.Reference<T> register(WritableRegistry<T> registry, ResourceKey<T> key, T value, Lifecycle lifecycle) {
        T entry = legacyconnector.v1_20_1.ForgeApi1201.registryEntry(registry, value);
        RegistrationInfo info = new RegistrationInfo(Optional.empty(), lifecycle);
        Holder.Reference<T> repeated = RepeatedEntry1201.register(registry, key, entry, info);
        return repeated != null ? repeated : registry.register(key, entry, info);
    }

    /**
     * {@code WritableRegistry.registerMapping(id, key, value, lifecycle)}: 1.21.1 registries number their entries themselves, in registration order, so the
     * entry is registered with its lifecycle and gets the next id rather than the one asked for.
     */
    public static <T> Holder.Reference<T> registerMapping(WritableRegistry<T> registry, int id, ResourceKey<T> key, T value, Lifecycle lifecycle) {
        return register(registry, key, value, lifecycle);
    }

    /**
     * {@code Registry.lifecycle(value)}: the entry's lifecycle is part of its registration info now. A value the registry does not hold answers stable
     * (1.20.1 answered null, which the usual next step, registering it elsewhere with that lifecycle, could not take either).
     */
    public static <T> Lifecycle lifecycle(Registry<T> registry, T value) {
        return registry.getResourceKey(value).flatMap(registry::registrationInfo).map(RegistrationInfo::lifecycle).orElse(Lifecycle.stable());
    }

    /** {@code BuiltInRegistries.ROOT_REGISTRY_NAME} (the id of the registry of registries). */
    public static ResourceLocation rootRegistryName() {
        return net.minecraft.core.registries.Registries.ROOT_REGISTRY_NAME;
    }

    /** {@code Util.OS.openUrl(URL)}: {@code openUri(URI)} since 1.20.2. */
    public static void openUrl(Util.OS os, URL url) {
        try {
            os.openUri(url.toURI());
        } catch (java.net.URISyntaxException e) {
            throw new IllegalArgumentException(e);
        }
    }

    /**
     * {@code TagManager.getTagDir(registryKey)}: {@code Registries.tagsDirPath}, in the spelling of 1.18.2 to 1.20.1. Mods look a registry up by the folder
     * of its tag loader, which they are told in that spelling too ({@link #tagLoaderDirectory}): REI found no item tags while the two differed.
     */
    public static String tagDir(ResourceKey<? extends Registry<?>> key) {
        String now = net.minecraft.core.registries.Registries.tagsDirPath(key);
        return PLURAL_TAG_FOLDERS.getOrDefault(now, now);
    }

    /** The tag folders of vanilla registries that 1.21 renamed ({@code TagManager.CUSTOM_REGISTRY_DIRECTORIES} of 1.18.2 to 1.20.1). */
    private static final java.util.Map<String, String> PLURAL_TAG_FOLDERS = java.util.Map.of("tags/block", "tags/blocks", "tags/entity_type", "tags/entity_types",
            "tags/fluid", "tags/fluids", "tags/game_event", "tags/game_events", "tags/item", "tags/items");

    /** {@code TagLoader.directory} as 1.17 to 1.20.6 named it ({@code tags/items}). */
    public static String tagLoaderDirectory(net.minecraft.tags.TagLoader<?> loader) {
        String now = org.kylebeep.legacyconnector.v1_16_5.migrate.TagFolders1165.directory(loader);
        return PLURAL_TAG_FOLDERS.getOrDefault(now, now);
    }

    // ---- blocks and portals ------------------------------------------------------------------------------------------------------------------

    /** {@code BlockItem.updateState(state, property, value)}: a private helper of 1.20.1 ({@code BlockItem} state tags); 1.21.1 reads components instead. */
    public static <T extends Comparable<T>> BlockState blockItemUpdateState(BlockState state, Property<T> property, String value) {
        return property.getValue(value).map(v -> state.setValue(property, v)).orElse(state);
    }

    /**
     * {@code PortalForcer.findPortalAround(pos, isNether, border)}: 1.20.1 returned the largest rectangle of portal blocks around the closest portal position
     * ({@code findClosestPortalPosition} in 1.21.1 returns only the position).
     */
    public static Optional<BlockUtil.FoundRectangle> findPortalAround(PortalForcer forcer, BlockPos pos, boolean isNether, WorldBorder border) {
        return forcer.findClosestPortalPosition(pos, isNether, border).map(found -> {
            BlockState state = forcer.level.getBlockState(found);
            return BlockUtil.getLargestRectangleAround(found, state.getValue(NetherPortalBlock.AXIS), 21, Direction.Axis.Y, 21,
                    p -> forcer.level.getBlockState(p) == state);
        });
    }

    // ---- mixin bodies and small members ---------------------------------------------------------------------------------------------------

    /** {@code ChunkMap.isChunkInRange(x1, z1, x2, z2, distance)}: the 1.20.1 distance test of the view area (a circle-ish square), static in the old class. */
    public static boolean isChunkInRange(int x1, int z1, int x2, int z2, int distance) {
        int i = Math.max(0, Math.abs(x1 - x2) - 1);
        int j = Math.max(0, Math.abs(z1 - z2) - 1);
        long k = Math.max(0, Math.max(i, j) - 1);
        long l = Math.min(i, j);
        long sum = l * l + k * k;
        int d = distance - 1;
        return sum <= (long) d * d;
    }

    /** {@code ClientboundLoginPacket.seed()}: part of the spawn info record in 1.21.1. */
    public static long loginSeed(net.minecraft.network.protocol.game.ClientboundLoginPacket p) {
        return p.commonPlayerSpawnInfo().seed();
    }

    /** {@code ClientboundLoginPacket.dimension()}: part of the spawn info record in 1.21.1. */
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> loginDimension(net.minecraft.network.protocol.game.ClientboundLoginPacket p) {
        return p.commonPlayerSpawnInfo().dimension();
    }

    /** {@code ClientboundLoginPacket.dimensionType()}: a key in 1.20.1, a holder in the spawn info record in 1.21.1. */
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.level.dimension.DimensionType> loginDimensionType(net.minecraft.network.protocol.game.ClientboundLoginPacket p) {
        return p.commonPlayerSpawnInfo().dimensionType().unwrapKey().orElse(null);
    }

    /** {@code ClientboundLoginPacket.gameType()}. */
    public static net.minecraft.world.level.GameType loginGameType(net.minecraft.network.protocol.game.ClientboundLoginPacket p) {
        return p.commonPlayerSpawnInfo().gameType();
    }

    /** {@code ClientboundLoginPacket.previousGameType()}. */
    public static net.minecraft.world.level.GameType loginPreviousGameType(net.minecraft.network.protocol.game.ClientboundLoginPacket p) {
        return p.commonPlayerSpawnInfo().previousGameType();
    }

    /** {@code ClientboundLoginPacket.isDebug()}. */
    public static boolean loginIsDebug(net.minecraft.network.protocol.game.ClientboundLoginPacket p) {
        return p.commonPlayerSpawnInfo().isDebug();
    }

    /** {@code ClientboundLoginPacket.isFlat()}. */
    public static boolean loginIsFlat(net.minecraft.network.protocol.game.ClientboundLoginPacket p) {
        return p.commonPlayerSpawnInfo().isFlat();
    }

    /** {@code ClientboundLoginPacket.lastDeathLocation()}. */
    public static java.util.Optional<net.minecraft.core.GlobalPos> loginLastDeathLocation(net.minecraft.network.protocol.game.ClientboundLoginPacket p) {
        return p.commonPlayerSpawnInfo().lastDeathLocation();
    }

    /** {@code ClientboundLoginPacket.portalCooldown()}. */
    public static int loginPortalCooldown(net.minecraft.network.protocol.game.ClientboundLoginPacket p) {
        return p.commonPlayerSpawnInfo().portalCooldown();
    }

    /** {@code ClientboundRespawnPacket.getSeed()}. */
    public static long respawnSeed(net.minecraft.network.protocol.game.ClientboundRespawnPacket p) {
        return p.commonPlayerSpawnInfo().seed();
    }

    /** {@code ArmorStand.brokenByAnything(source)}: takes the level now (private, access transformer). */
    public static void armorStandBroken(net.minecraft.world.entity.decoration.ArmorStand stand, net.minecraft.world.damagesource.DamageSource source) {
        if (stand.level() instanceof net.minecraft.server.level.ServerLevel level) stand.brokenByAnything(level, source);
    }

    /** {@code AbstractHorse.equipSaddle(sound)}: 1.21.1 takes the saddle stack. */
    public static void equipSaddle(net.minecraft.world.entity.animal.horse.AbstractHorse horse, net.minecraft.sounds.SoundSource sound) {
        horse.equipSaddle(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SADDLE), sound);
    }

    /** {@code LootTableTrigger.trigger(player, tableId)}: tables are resource keys now. */
    public static void lootTableTrigger(net.minecraft.advancements.critereon.LootTableTrigger t, net.minecraft.server.level.ServerPlayer player, ResourceLocation id) {
        t.trigger(player, ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id));
    }

    /**
     * {@code new ClientboundMapItemDataPacket(id, scale, locked, decorations, patch)}: the map id is a component. Made through the packet's own
     * (MapId, scale, locked, decorations, patch) constructor, its counterpart of the old one, so legacy injections at the end of the old constructor
     * (moved there by mixin-targets.tsv) run for it as for the game's own packets; the record's canonical constructor would skip them.
     */
    public static net.minecraft.network.protocol.game.ClientboundMapItemDataPacket mapItemPacket(int id, byte scale, boolean locked,
            java.util.Collection<net.minecraft.world.level.saveddata.maps.MapDecoration> decorations,
            net.minecraft.world.level.saveddata.maps.MapItemSavedData.MapPatch patch) {
        return new net.minecraft.network.protocol.game.ClientboundMapItemDataPacket(new net.minecraft.world.level.saveddata.maps.MapId(id), scale, locked,
                decorations, patch);
    }

    /** {@code scoreboard.addObjective(name, criteria, displayName, renderType)}: auto-update off and no number format, as 1.20.1 had neither. */
    public static net.minecraft.world.scores.Objective scoreboardAddObjective(net.minecraft.world.scores.Scoreboard board, String name,
            net.minecraft.world.scores.criteria.ObjectiveCriteria criteria, net.minecraft.network.chat.Component displayName,
            net.minecraft.world.scores.criteria.ObjectiveCriteria.RenderType renderType) {
        return board.addObjective(name, criteria, displayName, renderType, false, null);
    }

    /** {@code GsonHelper.convertToItem(json, member)}: a holder in 1.21.1. */
    public static Item convertToItem(com.google.gson.JsonElement json, String member) {
        return net.minecraft.util.GsonHelper.convertToItem(json, member).value();
    }

    /** {@code menuType.create(id, inventory, buffer)} (Forge's menu type extension): the extra data buffer carries registry access now. */
    public static net.minecraft.world.inventory.AbstractContainerMenu menuTypeCreate(net.minecraft.world.inventory.MenuType<?> type, int id,
            net.minecraft.world.entity.player.Inventory inventory, net.minecraft.network.FriendlyByteBuf buffer) {
        return type.create(id, inventory, new net.minecraft.network.RegistryFriendlyByteBuf(buffer, inventory.player.registryAccess()));
    }

    /** The same call through the extension interface (erased result {@code Object}). */
    public static Object menuTypeCreateObject(net.neoforged.neoforge.common.extensions.IMenuTypeExtension<?> ext, int id,
            net.minecraft.world.entity.player.Inventory inventory, net.minecraft.network.FriendlyByteBuf buffer) {
        return ext.create(id, inventory, new net.minecraft.network.RegistryFriendlyByteBuf(buffer, inventory.player.registryAccess()));
    }

    // ---- chunk holders -----------------------------------------------------------------------------------------------------------------------

    private static final Either<net.minecraft.world.level.chunk.ChunkAccess, Object> UNLOADED = Either.right(LegacyChunkLoadingFailure.UNLOADED);

    private static Either<net.minecraft.world.level.chunk.ChunkAccess, Object> either(net.minecraft.server.level.ChunkResult<net.minecraft.world.level.chunk.ChunkAccess> r) {
        net.minecraft.world.level.chunk.ChunkAccess c = r.orElse(null);
        return c != null ? Either.left(c) : Either.right(LegacyChunkLoadingFailure.UNLOADED);
    }

    /**
     * {@code ChunkHolder.getOrScheduleFuture(status, map)}: 1.21.1 answers a {@code ChunkResult}; the 1.20.1 {@code Either<ChunkAccess, ChunkLoadingFailure>} is
     * built from it (the failure side is {@link LegacyChunkLoadingFailure#UNLOADED}, as 1.20.1 failed its futures).
     */
    public static java.util.concurrent.CompletableFuture<Either<net.minecraft.world.level.chunk.ChunkAccess, Object>> chunkScheduleFuture(
            net.minecraft.server.level.ChunkHolder holder, net.minecraft.world.level.chunk.status.ChunkStatus status, net.minecraft.server.level.ChunkMap map) {
        return holder.scheduleChunkGenerationTask(status, map).thenApply(Round11Compat::either);
    }

    /** {@code ChunkHolder.getFutureIfPresent(status)}: an already completed future (the chunk if the holder has it at that status, else unloaded). */
    public static java.util.concurrent.CompletableFuture<Either<net.minecraft.world.level.chunk.ChunkAccess, Object>> chunkFutureIfPresent(
            net.minecraft.server.level.ChunkHolder holder, net.minecraft.world.level.chunk.status.ChunkStatus status) {
        net.minecraft.world.level.chunk.ChunkAccess c = holder.getChunkIfPresent(status);
        return java.util.concurrent.CompletableFuture.completedFuture(c != null ? Either.left(c) : UNLOADED);
    }

    /**
     * {@code ChunkHolder.getFutureIfPresentUnchecked(status)}: the same without the holder's ticket level check (a chunk pregenerator asking whether a
     * chunk already reached a status: {@code getNow(UNLOADED_CHUNK).left().isPresent()}).
     */
    public static java.util.concurrent.CompletableFuture<Either<net.minecraft.world.level.chunk.ChunkAccess, Object>> chunkFutureIfPresentUnchecked(
            net.minecraft.server.level.ChunkHolder holder, net.minecraft.world.level.chunk.status.ChunkStatus status) {
        net.minecraft.world.level.chunk.ChunkAccess c = holder.getChunkIfPresentUnchecked(status);
        return java.util.concurrent.CompletableFuture.completedFuture(c != null ? Either.left(c) : UNLOADED);
    }

    // --- ATM8 client gaps
    /**
     * {@code ChunkHolder.getFullChunkFuture()} / {@code getTickingChunkFuture()} / {@code getEntityTickingChunkFuture()}: 1.20.1 code reads the result as an
     * {@code Either} (left: the chunk; right: not loaded), 1.21.1's futures hold a {@code ChunkResult}. A colony mod's chunk check ({@code getNow(UNLOADED)
     * .left().isPresent()}) cast the ChunkResult to Either and the server crashed while ticking the player (pack client run 38).
     */
    public static java.util.concurrent.CompletableFuture<Either<net.minecraft.world.level.chunk.LevelChunk, Object>> fullChunkFuture(net.minecraft.server.level.ChunkHolder holder) {
        return asEither(holder.getFullChunkFuture());
    }

    public static java.util.concurrent.CompletableFuture<Either<net.minecraft.world.level.chunk.LevelChunk, Object>> tickingChunkFuture(net.minecraft.server.level.ChunkHolder holder) {
        return asEither(holder.getTickingChunkFuture());
    }

    public static java.util.concurrent.CompletableFuture<Either<net.minecraft.world.level.chunk.LevelChunk, Object>> entityTickingChunkFuture(net.minecraft.server.level.ChunkHolder holder) {
        return asEither(holder.getEntityTickingChunkFuture());
    }

    /** {@code ServerChunkCache.getChunkFuture(x, z, status, load)}: the same Either (a machine mod's chunk check, pack client run 40). */
    public static java.util.concurrent.CompletableFuture<Either<net.minecraft.world.level.chunk.ChunkAccess, Object>> chunkCacheFuture(
            net.minecraft.server.level.ServerChunkCache cache, int x, int z, net.minecraft.world.level.chunk.status.ChunkStatus status, boolean load) {
        return asEither(cache.getChunkFuture(x, z, status, load));
    }

    static <T> java.util.concurrent.CompletableFuture<Either<T, Object>> asEither(java.util.concurrent.CompletableFuture<net.minecraft.server.level.ChunkResult<T>> future) {
        return future.thenApply(Round11Compat::eitherOf);
    }

    static <T> Either<T, Object> eitherOf(net.minecraft.server.level.ChunkResult<T> result) {
        T value = result == null ? null : result.orElse(null);
        return value != null ? Either.left(value) : Either.right(LegacyChunkLoadingFailure.UNLOADED);
    }
    // --- END ATM8 client gaps

    /** {@code ChunkHolder.getChunkToSave()}: a completed future of the newest chunk the holder has. */
    public static java.util.concurrent.CompletableFuture<net.minecraft.world.level.chunk.ChunkAccess> chunkToSave(net.minecraft.server.level.ChunkHolder holder) {
        return java.util.concurrent.CompletableFuture.completedFuture(holder.getLatestChunk());
    }

    // ---- criteria, effects, entity data, loot tables of entities --------------------------------------------------------------------------------

    /** {@code StatePropertiesPredicate.Builder.build()}: an optional predicate in 1.21.1 (always present for a builder). */
    public static net.minecraft.advancements.critereon.StatePropertiesPredicate statePropertiesBuild(net.minecraft.advancements.critereon.StatePropertiesPredicate.Builder b) {
        return b.build().orElseThrow();
    }

    /** {@code BlockPredicate.Builder.setProperties(predicate)}: takes the finished predicate (1.21.1 wants the builder). */
    public static net.minecraft.advancements.critereon.BlockPredicate.Builder blockPredicateProperties(net.minecraft.advancements.critereon.BlockPredicate.Builder b,
            net.minecraft.advancements.critereon.StatePropertiesPredicate predicate) {
        b.properties = Optional.ofNullable(predicate);
        return b;
    }


    /** {@code RandomizableContainerBlockEntity.lootTable} was a resource location. */
    public static ResourceLocation containerLootTable(net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity be) {
        return be.lootTable == null ? null : be.lootTable.location();
    }

    public static void setContainerLootTable(net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity be, ResourceLocation id) {
        be.lootTable = id == null ? null : ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id);
    }

    /** {@code DataValue.write(buffer)}: the registry-aware buffer wraps the same bytes. */
    public static void dataValueWrite(net.minecraft.network.syncher.SynchedEntityData.DataValue<?> v, net.minecraft.network.FriendlyByteBuf buffer) {
        v.write(new net.minecraft.network.RegistryFriendlyByteBuf(buffer, MigrateContext.registries()));
    }

    /** {@code DataValue.read(buffer, id)}. */
    public static net.minecraft.network.syncher.SynchedEntityData.DataValue<?> dataValueRead(net.minecraft.network.FriendlyByteBuf buffer, int id) {
        return net.minecraft.network.syncher.SynchedEntityData.DataValue.read(new net.minecraft.network.RegistryFriendlyByteBuf(buffer, MigrateContext.registries()), id);
    }

    /** The loot table id of an entity's default table (result adapter of the {@code getDefaultLootTable} bridge: the mod's id becomes the key 1.21.1 wants). */
    public static ResourceKey<net.minecraft.world.level.storage.loot.LootTable> lootTableKey(ResourceLocation id) {
        return id == null ? null : ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE, id);
    }

    /** {@code LootItemRandomChanceWithLootingCondition.percent}: the unenchanted chance. */
    public static float bonusPercent(LootItemRandomChanceWithEnchantedBonusCondition c) {
        return c.unenchantedChance();
    }

    /** {@code ...WithLootingCondition.lootingMultiplier}: the chance each looting level adds (the slope of the level based value). */
    public static float bonusLootingMultiplier(LootItemRandomChanceWithEnchantedBonusCondition c) {
        return c.enchantedChance().calculate(2) - c.enchantedChance().calculate(1);
    }

    // ---- more members of the second ranking ---------------------------------------------------------------------------------------------------

    /** {@code MinMaxBounds.Doubles.serializeToJson()}: the codec writes the same JSON ({@code null} for an unbounded range, as 1.20.1's JsonNull). */
    public static com.google.gson.JsonElement doublesToJson(net.minecraft.advancements.critereon.MinMaxBounds.Doubles bounds) {
        // 1.20.1 wrote an unbounded range as JSON null
        if (bounds == null || bounds.isAny()) return com.google.gson.JsonNull.INSTANCE;
        return net.minecraft.advancements.critereon.MinMaxBounds.Doubles.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, bounds).result()
                .orElse(com.google.gson.JsonNull.INSTANCE);
    }

    public static com.google.gson.JsonElement intsToJson(net.minecraft.advancements.critereon.MinMaxBounds.Ints bounds) {
        // 1.20.1 wrote an unbounded range as JSON null
        if (bounds == null || bounds.isAny()) return com.google.gson.JsonNull.INSTANCE;
        return net.minecraft.advancements.critereon.MinMaxBounds.Ints.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, bounds).result()
                .orElse(com.google.gson.JsonNull.INSTANCE);
    }

    /** {@code new VillagerTrades.ItemsAndEmeraldsToItems(from, fromCount, emeralds, to, toCount, maxUses, xp)}: the price multiplier (0.05 in 1.20.1) is a parameter now. */
    public static net.minecraft.world.entity.npc.VillagerTrades.ItemsAndEmeraldsToItems itemsAndEmeraldsToItems(net.minecraft.world.level.ItemLike from, int fromCount,
            int emeralds, Item to, int toCount, int maxUses, int xp) {
        return new net.minecraft.world.entity.npc.VillagerTrades.ItemsAndEmeraldsToItems(from, fromCount, emeralds, to, toCount, maxUses, xp, 0.05F);
    }

    /**
     * {@code MinecraftSessionService.fillProfileProperties(profile, requireSecure)}: authlib 6 fetches the whole profile; an unknown profile (offline, no
     * network) is returned unchanged.
     */
    public static com.mojang.authlib.GameProfile fillProfileProperties(com.mojang.authlib.minecraft.MinecraftSessionService service, com.mojang.authlib.GameProfile profile,
            boolean requireSecure) {
        try {
            com.mojang.authlib.yggdrasil.ProfileResult r = service.fetchProfile(profile.getId(), requireSecure);
            return r == null ? profile : r.profile();
        } catch (RuntimeException e) {
            return profile;
        }
    }

    /** {@code ReloadableServerResources.getLootData()}: the loot data of the running server. */
    public static LegacyLootData reloadableLootData(net.minecraft.server.ReloadableServerResources resources) {
        // the loot data of these resources: a hook at the end of a data load reads them before any server exists
        return new LegacyLootData(resources.fullRegistries());
    }

    /** {@code SoundEvent.readFromNetwork(buffer)} (Forge's extension, static in 1.20.1): the direct stream codec of the event. */
    public static net.minecraft.sounds.SoundEvent soundEventRead(net.minecraft.network.FriendlyByteBuf buffer) {
        return net.minecraft.sounds.SoundEvent.DIRECT_STREAM_CODEC.decode(buffer);
    }

    /** {@code soundEvent.writeToNetwork(buffer)}. */
    public static void soundEventWrite(net.minecraft.sounds.SoundEvent event, net.minecraft.network.FriendlyByteBuf buffer) {
        net.minecraft.sounds.SoundEvent.DIRECT_STREAM_CODEC.encode(buffer, event);
    }

    /**
     * {@code EnchantRandomlyFunction.randomApplicableEnchantment()}: needs the registries in 1.21.1. Before a world exists (a mod building loot entries
     * in common setup: Placebo 1.16's ChestBuilder) there is no enchantment registry: the tag is looked up when the loot rolls instead
     * ({@link RollTimeEnchantRandomly1201}), so the same enchantments roll as in 1.16.
     */
    public static net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction.Builder randomApplicableEnchantment() {
        var provider = MigrateContext.provider();
        if (provider == null || provider.lookup(net.minecraft.core.registries.Registries.ENCHANTMENT).isEmpty()) {
            return new RollTimeEnchantRandomly1201.Builder();
        }
        return net.minecraft.world.level.storage.loot.functions.EnchantRandomlyFunction.randomApplicableEnchantment(provider);
    }

    /** {@code predicate.checkState(definition, onInvalid)}: 1.21.1 answers the problem as an optional string. */
    public static void checkState(net.minecraft.advancements.critereon.StatePropertiesPredicate predicate, net.minecraft.world.level.block.state.StateDefinition<?, ?> definition,
            java.util.function.Consumer<String> onInvalid) {
        predicate.checkState(definition).ifPresent(onInvalid);
    }

    /** {@code ChunkHolder.UNLOADED_CHUNK} (an {@code Either<ChunkAccess, ChunkLoadingFailure>} in 1.20.1): the failure side, as the chunk future helpers answer. */
    public static Either<net.minecraft.world.level.chunk.ChunkAccess, Object> unloadedChunk() {
        return UNLOADED;
    }

    /** {@code ChunkHolder.UNLOADED_LEVEL_CHUNK} (an {@code Either} in 1.20.1): the failure side, the same object the chunk future helpers answer. */
    public static Either<net.minecraft.world.level.chunk.LevelChunk, Object> unloadedLevelChunk() {
        return Either.right(LegacyChunkLoadingFailure.UNLOADED);
    }

    /** {@code ChorusPlantBlock.getStateForPlacement(level, pos)} (1.20.5: the static {@code getStateWithConnections}): the plant's state with its connections. */
    public static net.minecraft.world.level.block.state.BlockState chorusPlacement(net.minecraft.world.level.block.ChorusPlantBlock block,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return net.minecraft.world.level.block.ChorusPlantBlock.getStateWithConnections(level, pos, block.defaultBlockState());
    }
}
