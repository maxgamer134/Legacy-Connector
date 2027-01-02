package org.kylebeep.legacyconnector.v1_15_2.migrate;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.stream.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeMap;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelData;
import net.minecraft.world.level.storage.WritableLevelData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.common.NeoForgeMod;
import net.neoforged.neoforge.event.entity.player.PlayerWakeUpEvent;
import net.neoforged.neoforge.fluids.FluidType;
import org.kylebeep.legacyconnector.v1_16_5.migrate.Level1165;
import org.kylebeep.legacyconnector.v1_16_5.world.Spawners1165;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Entities1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyLootContextBuilder1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPotionUtils;

/** Level, player and entity members of 1.14 and 1.15 that later versions reshaped (the mc-calls.tsv of the forward stages, batch 22); both sides. */
public final class WorldMembers1152 {
    private WorldMembers1152() {}

    // ------------------------------------------------------------------ level

    /** 1.15's {@code LevelAccessor.getSharedSpawnPos()}. */
    public static BlockPos sharedSpawnPos(LevelAccessor level) {
        return level instanceof Level l ? l.getSharedSpawnPos() : level.getLevelData().getSpawnPos();
    }

    /** {@code level.getTopBlockState(pos)} (until 1.16): from sea level up, the last block of the column with air above it. */
    public static BlockState topBlockState(Level level, BlockPos pos) {
        BlockPos p = new BlockPos(pos.getX(), level.getSeaLevel(), pos.getZ());
        while (p.getY() < level.getMaxBuildHeight() && !level.isEmptyBlock(p.above())) p = p.above();
        return level.getBlockState(p);
    }

    /** {@code getEntityCollisions(entity, box, except)}: 1.16 took a filter instead of the entities to leave out. A region being generated has no entities. */
    public static Stream<VoxelShape> entityCollisions(CollisionGetter level, Entity entity, AABB box, Set<Entity> except) {
        if (level instanceof Level l) return Level1165.entityCollisions(l, entity, box, e -> !except.contains(e));
        return level.getEntityCollisions(entity, box).stream();
    }

    /** {@code level.findNearestMapFeature("Village", pos, radius, skipKnown)}: null on a client, as its generator had none. */
    public static BlockPos findNearestMapFeature(Level level, String name, BlockPos pos, int radius, boolean skipKnown) {
        return level instanceof ServerLevel server
                ? Structures1152.findNearestMapFeature(server.getChunkSource().getGenerator(), server, name, pos, radius, skipKnown) : null;
    }

    /** {@code levelData.setDayTime(time)}: the day time went to the writable data of a world. */
    public static void setDayTime(LevelData data, long time) {
        if (data instanceof net.minecraft.world.level.storage.ServerLevelData server) server.setDayTime(time);
        else if (data instanceof WritableLevelData) Client.setDayTime(data, time);
    }

    /** Client classes, loaded on a client only. */
    private static final class Client {
        static void setDayTime(LevelData data, long time) {
            if (data instanceof net.minecraft.client.multiplayer.ClientLevel.ClientLevelData client) client.setDayTime(time);
        }
    }

    public static void spawnMobsForChunkGeneration(LevelAccessor level, Biome biome, int chunkX, int chunkZ, Random random) {
        if (level instanceof ServerLevelAccessor server) Spawners1165.spawnMobsForChunkGeneration(server, biome, chunkX, chunkZ, random);
    }

    // ------------------------------------------------------------------ blocks

    /** Forge's {@code state.onPlantGrow(level, pos, source)}. */
    public static void onPlantGrow(BlockState state, LevelAccessor level, BlockPos pos, BlockPos source) {
        org.kylebeep.legacyconnector.v1_16_5.migrate.Blocks1165.onPlantGrow(state.getBlock(), state, level, pos, source);
    }

    /** 1.14's {@code ChestBlock.getContainer(state, level, pos, ignoreBlocked)}: 1.15 added the chest block. */
    public static Container chestContainer(BlockState state, Level level, BlockPos pos, boolean ignoreBlocked) {
        return state.getBlock() instanceof ChestBlock chest ? ChestBlock.getContainer(chest, state, level, pos, ignoreBlocked) : null;
    }

    /** {@code Block.dropResources(state, lootContextBuilder)} (until 1.19.2): drops what the loot answers at the context's place. */
    public static void dropResources(BlockState state, LegacyLootContextBuilder1192 builder) {
        ServerLevel level = builder.getLevel();
        net.minecraft.world.phys.Vec3 origin = builder.getParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN);
        BlockPos pos = BlockPos.containing(origin);
        ItemStack tool = builder.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.TOOL);
        for (ItemStack drop : state.getDrops(builder.params())) Block.popResource(level, pos, drop);
        state.spawnAfterBreak(level, pos, tool == null ? ItemStack.EMPTY : tool, true);
    }

    // ------------------------------------------------------------------ entities and players

    /** {@code type.spawn(level, tag, name, player, pos, reason, align, invertY)}: 1.16 takes a server level; nothing is spawned on a client. */
    public static Entity spawn(EntityType<?> type, Level level, CompoundTag tag, Component name, Player player, BlockPos pos, MobSpawnType reason,
            boolean align, boolean invertY) {
        return level instanceof ServerLevel server ? Entities1192.spawn(type, server, tag, name, player, pos, reason, align, invertY) : null;
    }

    private static java.lang.reflect.Method setFluidTypeHeight;

    /** {@code entity.setInLava()}: marks the entity as in lava until its fluids are looked at again. */
    public static void setInLava(Entity entity) {
        FluidType lava = NeoForgeMod.LAVA_TYPE.value();
        if (entity.getFluidTypeHeight(lava) > 0.0) return;
        try {
            if (setFluidTypeHeight == null) {
                setFluidTypeHeight = net.neoforged.fml.util.ObfuscationReflectionHelper.findMethod(Entity.class, "setFluidTypeHeight", FluidType.class, double.class);
            }
            setFluidTypeHeight.invoke(entity, lava, 0.1);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** {@code player.setRespawnPosition(pos, forced, message)} (1.15), in the player's dimension; only a server player keeps one. */
    public static void setRespawnPosition(Player player, BlockPos pos, boolean forced, boolean message) {
        if (player instanceof ServerPlayer server) BlockMembers1152.setSpawnPoint(server, pos, forced, message, null);
    }

    /** 1.14's {@code player.setRespawnPosition(pos, forced)}. */
    public static void setRespawnPosition(Player player, BlockPos pos, boolean forced) {
        setRespawnPosition(player, pos, forced, false);
    }

    public static void setSpawnPoint(Player player, BlockPos pos, boolean forced, boolean message, LegacyDimensionType1152 dimension) {
        if (player instanceof ServerPlayer server) BlockMembers1152.setSpawnPoint(server, pos, forced, message, dimension);
    }

    /** Forge 28's {@code player.setSpawnPoint(pos, forced, dimension)}. */
    public static void setSpawnPoint(Player player, BlockPos pos, boolean forced, LegacyDimensionType1152 dimension) {
        setSpawnPoint(player, pos, forced, false, dimension);
    }

    /** {@code attributeMap.getAttributes()}: every attribute instance of the entity. */
    public static Collection<AttributeInstance> attributes(AttributeMap map) {
        List<AttributeInstance> out = new ArrayList<>();
        BuiltInRegistries.ATTRIBUTE.holders().forEach(holder -> {
            AttributeInstance instance = map.hasAttribute(holder) ? map.getInstance(holder) : null;
            if (instance != null) out.add(instance);
        });
        return out;
    }

    /**
     * Forge 28's {@code PlayerWakeUpEvent.shouldSetSpawn()}: 1.14 set it when the player got up by itself or the night had passed, and not when it was
     * woken (hurt, bed gone), which are the calls that wake immediately.
     */
    public static boolean shouldSetSpawn(PlayerWakeUpEvent event) {
        return !event.wakeImmediately();
    }

    /** {@code PotionUtils.getCustomEffects(tag, list)}: adds the tag's effects to the list. */
    public static void addCustomEffects(CompoundTag tag, List<MobEffectInstance> effects) {
        effects.addAll(LegacyPotionUtils.getCustomEffects(tag));
    }

    /** Forge's {@code EventHooks.canEntityDespawn(mob)} before it took the level. */
    public static legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result canEntityDespawn(Mob mob) {
        return mob.level() instanceof ServerLevel level ? org.kylebeep.legacyconnector.v1_20_1.migrate.RoundCompat.canEntityDespawn(mob, level)
                : legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result.DEFAULT;
    }

    // ------------------------------------------------------------------ text

    /** 1.15's {@code hoverEvent.getValue()}: always a text; an item and an entity were written as their tag. */
    public static Component hoverValue(HoverEvent event) {
        Component text = event.getValue(HoverEvent.Action.SHOW_TEXT);
        if (text != null) return text;
        HoverEvent.ItemStackInfo item = event.getValue(HoverEvent.Action.SHOW_ITEM);
        CompoundTag tag = new CompoundTag();
        if (item != null) {
            ItemStack stack = item.getItemStack();
            tag.putString("id", BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
            if (org.kylebeep.legacyconnector.core.SavedCounts.fits(stack.getCount())) tag.putByte("Count", (byte) stack.getCount());
            else tag.putInt("Count", stack.getCount());
            CompoundTag own = org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt.getTagCopy(stack, org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.provider());
            if (own != null) tag.put("tag", own);
            return Component.literal(tag.toString());
        }
        HoverEvent.EntityTooltipInfo entity = event.getValue(HoverEvent.Action.SHOW_ENTITY);
        if (entity == null) return Component.empty();
        entity.name.ifPresent(n -> tag.putString("name", org.kylebeep.legacyconnector.v1_20_1.migrate.TextJson1201.toJson(n, net.minecraft.core.RegistryAccess.EMPTY)));
        tag.putString("type", BuiltInRegistries.ENTITY_TYPE.getKey(entity.type).toString());
        tag.putString("id", entity.id.toString());
        return Component.literal(tag.toString());
    }

    private static final java.util.concurrent.atomic.AtomicInteger OWN_REGISTRIES = new java.util.concurrent.atomic.AtomicInteger();

    /** {@code new MappedRegistry()}: a mod's own list of named things; 1.16 gave every registry a name, so it gets one of the layer's. */
    public static <T> net.minecraft.core.MappedRegistry<T> newRegistry() {
        return new net.minecraft.core.MappedRegistry<>(net.minecraft.resources.ResourceKey.createRegistryKey(net.minecraft.resources.ResourceLocation
                .fromNamespaceAndPath("legacyconnector", "own_registry_" + OWN_REGISTRIES.getAndIncrement())), com.mojang.serialization.Lifecycle.stable());
    }

    /** {@code type.create(level, tag, name, player, pos, reason, offset, extraOffset)}: made for the server's level only. */
    public static net.minecraft.world.entity.Entity create(net.minecraft.world.entity.EntityType<?> type, net.minecraft.world.level.Level level, net.minecraft.nbt.CompoundTag tag,
            net.minecraft.network.chat.Component name, net.minecraft.world.entity.player.Player player, net.minecraft.core.BlockPos pos,
            net.minecraft.world.entity.MobSpawnType reason, boolean offset, boolean extraOffset) {
        return level instanceof net.minecraft.server.level.ServerLevel server
                ? org.kylebeep.legacyconnector.v1_19_2.migrate.Entities1192.create((net.minecraft.world.entity.EntityType<net.minecraft.world.entity.Entity>) type, server, tag, name, player, pos, reason, offset, extraOffset) : null;
    }
}
