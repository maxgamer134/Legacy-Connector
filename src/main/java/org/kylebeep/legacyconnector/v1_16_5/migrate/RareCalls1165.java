package org.kylebeep.legacyconnector.v1_16_5.migrate;

import com.google.gson.JsonDeserializationContext;
import com.google.gson.JsonElement;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import java.lang.reflect.Type;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import javax.annotation.Nullable;
import net.minecraft.advancements.critereon.BlockPredicate;
import net.minecraft.advancements.critereon.DamageSourcePredicate;
import net.minecraft.advancements.critereon.EntityEquipmentPredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.EntityTypePredicate;
import net.minecraft.advancements.critereon.FluidPredicate;
import net.minecraft.advancements.critereon.ItemPredicate;
import net.minecraft.advancements.critereon.LightPredicate;
import net.minecraft.advancements.critereon.LocationPredicate;
import net.minecraft.advancements.critereon.MinMaxBounds;
import net.minecraft.advancements.critereon.NbtPredicate;
import net.minecraft.advancements.critereon.StatePropertiesPredicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import org.kylebeep.legacyconnector.v1_16_5.world.Structures1165;
import org.kylebeep.legacyconnector.v1_17_1.migrate.NamedTag1171;
import org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171;
import org.kylebeep.legacyconnector.v1_17_1.world.structure.StructureFeature1171;
import org.kylebeep.legacyconnector.v1_19_2.migrate.PredicateBuilders1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ApiCompat;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyComponentSerializer;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PredicateGaps1201;

/** Members of 1.16.5 and its Forge that a mod reaches in play and that failed when reached; each does what the old body did. */
public final class RareCalls1165 {
    private RareCalls1165() {}

    /** The predicates that ask for nothing, made at the first question. */
    private static final class Any {
        static final EntityPredicate ENTITY = EntityPredicate.Builder.entity().build();
        static final ItemPredicate ITEM = ItemPredicate.Builder.item().build();
    }

    // ---- predicates made whole

    @Nullable
    private static <T> TagKey<T> key(@Nullable Tag1171<T> tag, ResourceKey<? extends Registry<T>> registry) {
        if (tag instanceof NamedTag1171<T> named) return named.key();
        return tag instanceof Tag1171.Named<T> named ? TagKey.create(registry, named.getName()) : null;
    }

    /** {@code new BlockPredicate(tag, block, state, nbt)}: a mod's own unnamed tag is its values. */
    public static BlockPredicate newBlock(@Nullable Tag1171<Block> tag, @Nullable Block block, @Nullable StatePropertiesPredicate state, @Nullable NbtPredicate nbt) {
        TagKey<Block> key = key(tag, Registries.BLOCK);
        Set<Block> blocks = block == null ? null : Set.of(block);
        if (tag != null && key == null) blocks = block == null ? Set.copyOf(tag.getValues()) : tag.contains(block) ? blocks : Set.of();
        return PredicateGaps1201.newBlockPredicate(key, blocks, state, nbt);
    }

    /** {@code new FluidPredicate(tag, fluid, state)}. */
    public static FluidPredicate newFluid(@Nullable Tag1171<Fluid> tag, @Nullable Fluid fluid, @Nullable StatePropertiesPredicate state) {
        TagKey<Fluid> key = key(tag, Registries.FLUID);
        FluidPredicate made = PredicateGaps1201.newFluidPredicate(key, fluid, state);
        if (tag == null || key != null) return made;
        List<Fluid> values = fluid == null ? tag.getValues() : tag.contains(fluid) ? List.of(fluid) : List.of();
        return new FluidPredicate(Optional.of(HolderSet.direct(Fluid::builtInRegistryHolder, values)), made.properties());
    }

    /** {@code new DamageSourcePredicate(projectile, explosion, armor, invulnerability, magic, fire, isMagic, lightning, direct, source)}: null asks nothing. */
    public static DamageSourcePredicate newDamageSource(@Nullable Boolean projectile, @Nullable Boolean explosion, @Nullable Boolean bypassesArmor,
            @Nullable Boolean bypassesInvulnerability, @Nullable Boolean bypassesMagic, @Nullable Boolean fire, @Nullable Boolean magic,
            @Nullable Boolean lightning, @Nullable EntityPredicate direct, @Nullable EntityPredicate source) {
        DamageSourcePredicate.Builder b = DamageSourcePredicate.Builder.damageType();
        PredicateBuilders1192.isProjectile(b, projectile);
        PredicateBuilders1192.isExplosion(b, explosion);
        PredicateBuilders1192.bypassesArmor(b, bypassesArmor);
        PredicateBuilders1192.bypassesInvulnerability(b, bypassesInvulnerability);
        PredicateBuilders1192.bypassesMagic(b, bypassesMagic);
        PredicateBuilders1192.isFire(b, fire);
        PredicateBuilders1192.isMagic(b, magic);
        PredicateBuilders1192.isLightning(b, lightning);
        return new DamageSourcePredicate(b.build().tags(), entity(direct), entity(source), Optional.empty());
    }

    private static Optional<EntityPredicate> entity(@Nullable EntityPredicate predicate) {
        return predicate == null || predicate.equals(Any.ENTITY) ? Optional.empty() : Optional.of(predicate);
    }

    private static Optional<ItemPredicate> item(@Nullable ItemPredicate predicate) {
        return predicate == null || predicate.equals(Any.ITEM) ? Optional.empty() : Optional.of(predicate);
    }

    /** {@code new EntityEquipmentPredicate(head, chest, legs, feet, mainhand, offhand)}. */
    public static EntityEquipmentPredicate newEquipment(@Nullable ItemPredicate head, @Nullable ItemPredicate chest, @Nullable ItemPredicate legs,
            @Nullable ItemPredicate feet, @Nullable ItemPredicate mainhand, @Nullable ItemPredicate offhand) {
        return new EntityEquipmentPredicate(item(head), item(chest), item(legs), item(feet), Optional.empty(), item(mainhand), item(offhand));
    }

    /** {@code new LocationPredicate(x, y, z, biome, feature, dimension, smokey, light, block, fluid)}. */
    public static LocationPredicate newLocation(@Nullable MinMaxBounds.Doubles x, @Nullable MinMaxBounds.Doubles y, @Nullable MinMaxBounds.Doubles z,
            @Nullable ResourceKey<Biome> biome, @Nullable StructureFeature1171<?> feature, @Nullable ResourceKey<Level> dimension, @Nullable Boolean smokey,
            @Nullable LightPredicate light, @Nullable BlockPredicate block, @Nullable FluidPredicate fluid) {
        LocationPredicate made = PredicateGaps1201.newLocation(x, y, z, biome, null, dimension, smokey, light, block, fluid);
        if (feature == null) return made;
        return new LocationPredicate(made.position(), made.biomes(), Structures1165.inFeature(feature).structures(), made.dimension(), made.smokey(),
                made.light(), made.block(), made.fluid(), made.canSeeSky());
    }

    /** {@code EntityTypePredicate.of(tag)}. */
    public static EntityTypePredicate entityTypes(Tag1171<EntityType<?>> tag) {
        TagKey<EntityType<?>> key = key(tag, Registries.ENTITY_TYPE);
        if (key != null) return EntityTypePredicate.of(key);
        List<Holder<EntityType<?>>> types = new java.util.ArrayList<>();
        for (EntityType<?> type : tag.getValues()) types.add(type.builtInRegistryHolder());
        return new EntityTypePredicate(HolderSet.direct(types));
    }

    /** {@code EntityPredicate.Builder.of(tag)}. */
    public static EntityPredicate.Builder ofTag(EntityPredicate.Builder builder, Tag1171<EntityType<?>> tag) {
        return builder.entityType(entityTypes(tag));
    }

    // ---- loot

    /** {@code context.addVisitedCondition(condition)}: false when it is being asked already. */
    public static boolean addVisited(LootContext context, LootItemCondition condition) {
        return context.pushVisitedElement(LootContext.createVisitedEntry(condition));
    }

    public static void removeVisited(LootContext context, LootItemCondition condition) {
        context.popVisitedElement(LootContext.createVisitedEntry(condition));
    }

    public static boolean addVisited(LootContext context, LootTable table) {
        return context.pushVisitedElement(LootContext.createVisitedEntry(table));
    }

    public static void removeVisited(LootContext context, LootTable table) {
        context.popVisitedElement(LootContext.createVisitedEntry(table));
    }

    /** {@code modifier.apply(loot, context)} with any list. */
    public static List<ItemStack> applyModifier(IGlobalLootModifier modifier, List<ItemStack> loot, LootContext context) {
        return modifier.apply(loot instanceof ObjectArrayList<ItemStack> own ? own : new ObjectArrayList<>(loot), context);
    }

    // ---- events and worlds

    /** {@code new PlayerInteractEvent.RightClickBlock(player, hand, pos, face)}: the event had no point of the block then, its middle stands for it. */
    public static PlayerInteractEvent.RightClickBlock rightClick(Player player, InteractionHand hand, BlockPos pos, Direction face) {
        return new PlayerInteractEvent.RightClickBlock(player, hand, pos, new BlockHitResult(Vec3.atCenterOf(pos), face, pos, false));
    }

    /**
     * {@code SpawnLocationHelper.getSpawnPosInChunk(level, chunk, checkValid)}: the first column of the chunk with the biome's own top block in it, above
     * which a player can stand; with the check only where that block is one of the valid spawn blocks.
     */
    @Nullable
    public static BlockPos spawnPosInChunk(ServerLevel level, ChunkPos chunk, boolean checkValid) {
        for (int x = chunk.getMinBlockX(); x <= chunk.getMaxBlockX(); x++) {
            for (int z = chunk.getMinBlockZ(); z <= chunk.getMaxBlockZ(); z++) {
                BlockPos pos = standing(level, x, z, checkValid);
                if (pos != null) return pos;
            }
        }
        return null;
    }

    @Nullable
    private static BlockPos standing(ServerLevel level, int x, int z, boolean checkValid) {
        var in = level.getChunk(x >> 4, z >> 4);
        int top = level.dimensionType().hasCeiling() ? level.getChunkSource().getGenerator().getSpawnHeight(level)
                : in.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
        if (top < level.getMinBuildHeight()) return null;
        // 1.16 had one biome for the whole column: that of the surface
        BlockState ground = org.kylebeep.legacyconnector.v1_16_5.world.BiomeTerrain1165.topOf(level.getBiome(new BlockPos(x, top, z)).value());
        if (checkValid && ground != null && !ground.is(BlockTags.VALID_SPAWN)) return null;
        int surface = in.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
        if (surface <= top && surface > in.getHeight(Heightmap.Types.OCEAN_FLOOR, x & 15, z & 15)) return null;
        return above(level, x, z, top + 1, ground, checkValid);
    }

    /**
     * The place above the column's {@code ground}, looked for from {@code top} down to the first fluid. Null stands for a biome 1.16 had no top block for:
     * there the first full face that no tree grew.
     */
    @Nullable
    static BlockPos above(BlockGetter level, int x, int z, int top, @Nullable BlockState ground, boolean checkValid) {
        var at = new BlockPos.MutableBlockPos();
        for (int y = top; y >= level.getMinBuildHeight(); y--) {
            BlockState state = level.getBlockState(at.set(x, y, z));
            if (!state.getFluidState().isEmpty()) return null;
            boolean found = ground != null ? state.equals(ground)
                    : Block.isFaceFull(state.getCollisionShape(level, at), Direction.UP) && !state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES)
                            && (!checkValid || state.is(BlockTags.VALID_SPAWN));
            if (found) return at.above().immutable();
        }
        return null;
    }

    /** {@code ForgeEventFactory.getEntitySizeForge(entity, pose, size, eyeHeight)}: the listeners see the eye height that was handed in, as the size's own. */
    public static EntityEvent.Size entitySize(Entity entity, Pose pose, EntityDimensions size, float eyeHeight) {
        return EventHooks.getEntitySizeForge(entity, pose, size.withEyeHeight(eyeHeight));
    }

    /** {@code ForgeEventFactory.canCreateFluidSource(level, pos, state, otherwise)}: {@code otherwise} unless a listener says something else. */
    public static boolean canCreateFluidSource(LevelReader level, BlockPos pos, BlockState state, boolean otherwise) {
        return level instanceof Level real ? ApiCompat.canCreateFluidSource(real, pos, state, otherwise) : otherwise;
    }

    /** {@code ForgeHooks.onServerChatEvent(connection, raw, message)}: the message as the listeners leave it, null when one refused it. */
    @Nullable
    public static Component serverChat(ServerGamePacketListenerImpl connection, String raw, Component message) {
        return CommonHooks.onServerChatSubmittedEvent(connection.player, raw, message);
    }

    /** {@code new Style.Serializer().deserialize(json, type, context)}; the adapter comes from the constructor's row. */
    public static Style readStyle(Object adapter, JsonElement json, Type type, JsonDeserializationContext context) {
        return ((LegacyComponentSerializer.StyleAdapter) adapter).deserialize(json, type, context);
    }
}
