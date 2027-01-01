package org.kylebeep.legacyconnector.v1_15_2.migrate;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Vec3i;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.phys.Vec3;

/** Small Minecraft 1.15.2 calls whose 1.21.1 form differs ({@code forward/1.15.2/mc-calls.tsv}): constructors that became factories, moved getters. */
public final class Misc1152 {
    private Misc1152() {}

    /** {@code new BlockPos(entity)}: the block the entity stands in. */
    public static BlockPos blockPos(Entity entity) {
        return entity.blockPosition();
    }

    /** 1.15's {@code new Vec3(corner)}, also as a super constructor call: the corner's coordinates one by one. */
    public static double cornerX(net.minecraft.core.Vec3i corner) {
        return corner.getX();
    }

    public static double cornerY(net.minecraft.core.Vec3i corner) {
        return corner.getY();
    }

    public static double cornerZ(net.minecraft.core.Vec3i corner) {
        return corner.getZ();
    }

    /** {@code new BlockPos.MutableBlockPos(BlockPos)}. */
    public static BlockPos.MutableBlockPos mutable(BlockPos pos) {
        return pos.mutable();
    }

    /** {@code new BlockPos.MutableBlockPos(Entity)}. */
    public static BlockPos.MutableBlockPos mutable(Entity entity) {
        return entity.blockPosition().mutable();
    }

    /** {@code world.getSeed()} on any 1.15 world: the server level's or the generation region's seed, 0 on a client level (1.15 sent none either). */
    public static long seed(LevelReader level) {
        if (level instanceof WorldGenLevel g) return g.getSeed();
        return 0L;
    }

    /** {@code server.getLevelIdName()} (the world's folder / level name). */
    public static String levelIdName(MinecraftServer server) {
        return server.getWorldData().getLevelName();
    }

    /** An empty message for a 1.15 widget constructor that had none (sliders). */
    public static Component empty() {
        return Component.empty();
    }

    /** {@code blockEntity.load(tag)} called from outside the block entity: 1.21.1's public load (the registry access of its level). */
    public static void loadBlockEntity(net.minecraft.world.level.block.entity.BlockEntity be, net.minecraft.nbt.CompoundTag tag) {
        org.kylebeep.legacyconnector.v1_16_5.migrate.BlockEntity1165.load(be, be.getBlockState(), tag);
    }

    /**
     * Forge 1.15's {@code FMLServerStartingEvent.getCommandDispatcher()} (commands were registered there; 1.16 added RegisterCommandsEvent): the server's
     * dispatcher, which holds the commands NeoForge registered before this event, so the mod's commands join them.
     */
    public static com.mojang.brigadier.CommandDispatcher<net.minecraft.commands.CommandSourceStack> commandDispatcher(net.neoforged.neoforge.event.server.ServerStartingEvent event) {
        return event.getServer().getCommands().getDispatcher();
    }

    /** {@code levelAccessor.getLevel()} (1.15 IWorld.getWorld()): the level itself, a server level accessor's level, else null (no level behind it). */
    public static net.minecraft.world.level.Level level(net.minecraft.world.level.LevelAccessor accessor) {
        if (accessor instanceof net.minecraft.world.level.Level level) return level;
        if (accessor instanceof net.minecraft.world.level.ServerLevelAccessor server) return server.getLevel();
        return null;
    }

    /** 1.15's static {@code Block.isFaceSturdy(state, level, pos, face)}: the state's own test since 1.16. */
    public static boolean isFaceSturdy(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
                                       net.minecraft.core.Direction face) {
        return state.isFaceSturdy(level, pos, face);
    }

    /** {@code new LightningBoltEntity(level, x, y, z, effectOnly)}: 1.16 made it an ordinary entity of its type. */
    public static net.minecraft.world.entity.LightningBolt lightningBolt(net.minecraft.world.level.Level level, double x, double y, double z, boolean effectOnly) {
        net.minecraft.world.entity.LightningBolt bolt = net.minecraft.world.entity.EntityType.LIGHTNING_BOLT.create(level);
        bolt.moveTo(x, y, z);
        bolt.setVisualOnly(effectOnly);
        return bolt;
    }

    /** {@code serverLevel.addGlobalEntity(bolt)}: lightning is added like any entity since 1.16. */
    public static void addGlobalEntity(net.minecraft.server.level.ServerLevel level, net.minecraft.world.entity.LightningBolt bolt) {
        level.addFreshEntity(bolt);
    }

    /** Forge 1.15's {@code LazyOptional.filter} answered a LazyOptional (Forge 1.16: an Optional). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional lazyFilter(legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional optional,
                                                                                                legacyconnector.v1_20_1.net.minecraftforge.common.util.NonNullPredicate predicate) {
        return optional.filter(predicate).isPresent() ? optional : legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional.empty();
    }

    /** 1.15's {@code NbtUtils.createUUIDTag(uuid)}: the {M, L} compound 1.15 wrote (read back by {@link #loadUUIDTag}). */
    public static net.minecraft.nbt.CompoundTag createUUIDTag(java.util.UUID id) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putLong("M", id.getMostSignificantBits());
        tag.putLong("L", id.getLeastSignificantBits());
        return tag;
    }

    /** 1.15's {@code NbtUtils.loadUUIDTag(tag)}: the {M, L} compound (1.16's loadUUID reads an int array). */
    public static java.util.UUID loadUUIDTag(net.minecraft.nbt.CompoundTag tag) {
        return new java.util.UUID(tag.getLong("M"), tag.getLong("L"));
    }

    /**
     * 1.15's {@code tag.putUUID(key, uuid)}: the longs {@code <key>Most} and {@code <key>Least} (1.16 writes an int array under the key itself, which a mod
     * may use for something else: a block entity's {@code id}). The four keys both 1.15.2 and 1.21.1 read as a UUID get the int array too: a mod's tag for
     * the game (an entity made from a tag) reaches it.
     */
    public static void putUUID(net.minecraft.nbt.CompoundTag tag, String key, java.util.UUID id) {
        tag.putLong(key + "Most", id.getMostSignificantBits());
        tag.putLong(key + "Least", id.getLeastSignificantBits());
        switch (key) {
            case "UUID", "LoveCause", "ConversionPlayer", "Attach" -> tag.putUUID(key, id);
            default -> { }
        }
    }

    /**
     * 1.15's {@code tag.getUUID(key)}: from the two longs, a missing one reads as 0 (1.16 throws for a missing id). An int array is read where the longs are
     * not there: what the 1.21.1 game wrote, and worlds saved before the layer kept 1.15's form.
     */
    public static java.util.UUID getUUID(net.minecraft.nbt.CompoundTag tag, String key) {
        if (!hasLongs(tag, key) && tag.hasUUID(key)) return tag.getUUID(key);
        return new java.util.UUID(tag.getLong(key + "Most"), tag.getLong(key + "Least"));
    }

    /** 1.15's {@code tag.hasUUID(key)}. */
    public static boolean hasUUID(net.minecraft.nbt.CompoundTag tag, String key) {
        return hasLongs(tag, key) || tag.hasUUID(key);
    }

    private static boolean hasLongs(net.minecraft.nbt.CompoundTag tag, String key) {
        return tag.contains(key + "Most", 99) && tag.contains(key + "Least", 99);
    }

    /** 1.15's item interaction answered a boolean (handled or not): 1.16's result. */
    public static net.minecraft.world.InteractionResult interactionResult(boolean handled) {
        return handled ? net.minecraft.world.InteractionResult.SUCCESS : net.minecraft.world.InteractionResult.PASS;
    }

    /** {@code stack.interactEnemy(player, target, hand)} (1.15, a boolean): the stack's interaction since 1.16. */
    public static boolean interactEnemy(net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.player.Player player,
                                        net.minecraft.world.entity.LivingEntity target, net.minecraft.world.InteractionHand hand) {
        return stack.interactLivingEntity(player, target, hand).consumesAction();
    }

    /** A 1.16 interaction result read back as 1.15's boolean (handled or not). */
    public static boolean consumed(net.minecraft.world.InteractionResult result) {
        return result.consumesAction();
    }

    private static final legacyconnector.v1_20_1.net.minecraftforge.common.PlantType[] PLANT_TYPES = {
            legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.PLAINS, legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.DESERT,
            legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.BEACH, legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.CAVE,
            legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.WATER, legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.NETHER,
            legacyconnector.v1_20_1.net.minecraftforge.common.PlantType.CROP};

    /** Forge 1.15's {@code PlantType.values()} (an enum then; a switch over it reads this): the seven built-in types in the enum's order. */
    public static legacyconnector.v1_20_1.net.minecraftforge.common.PlantType[] plantTypes() {
        return PLANT_TYPES.clone();
    }

    /** {@code plantType.ordinal()}: the index in {@link #plantTypes()}, a mod-created type after them (by its name, stable for the run). */
    public static int plantOrdinal(legacyconnector.v1_20_1.net.minecraftforge.common.PlantType type) {
        for (int i = 0; i < PLANT_TYPES.length; i++) if (PLANT_TYPES[i] == type) return i;
        return PLANT_TYPES.length + (type.getName().hashCode() & 0xffff);
    }

    /** 1.15's {@code level.containsAnyBlocks(box)} (1.16 removed it): whether any block in the box is not air. */
    public static boolean containsAnyBlocks(net.minecraft.world.level.Level level, net.minecraft.world.phys.AABB box) {
        return net.minecraft.core.BlockPos.betweenClosedStream(box.deflate(1.0E-7)).anyMatch(pos -> !level.getBlockState(pos).isAir());
    }

    /**
     * 1.15's IWorld where 1.16 takes an ISeedReader: a feature placing another feature passes the world it was given (a generation region, a
     * WorldGenLevel), a sapling its ServerLevel (also one).
     */
    public static net.minecraft.world.level.WorldGenLevel genLevel(net.minecraft.world.level.LevelAccessor level) {
        if (level instanceof net.minecraft.world.level.WorldGenLevel g) return g;
        throw new IllegalArgumentException("a 1.15 feature was placed into " + level.getClass().getName() + ", which is no world generation level");
    }

    /** {@link #genLevel} for a 1.21.1 method that takes a {@code ServerLevelAccessor}. */
    public static net.minecraft.world.level.ServerLevelAccessor genServerLevel(net.minecraft.world.level.LevelAccessor level) {
        return genLevel(level);
    }

    /**
     * 1.15's {@code server.getResources()} (the reloadable data manager): 1.16's data pack resources' manager, on which a registered loader joins every
     * later data reload (LateReloadListeners1165), and the world's first load when the server is only about to start (OldServerStart1152).
     */
    public static net.minecraft.server.packs.resources.ReloadableResourceManager serverResources(net.minecraft.server.MinecraftServer server) {
        return org.kylebeep.legacyconnector.v1_16_5.migrate.LateReloadListeners1165.ofOldServer(server);
    }

    /** 1.15's {@code server.getStorageSource()}: the saves folder the world is in (1.21.1's server keeps only its own world's access). */
    public static net.minecraft.world.level.storage.LevelStorageSource storageSource(net.minecraft.server.MinecraftServer server) {
        java.nio.file.Path world = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT).toAbsolutePath().normalize();
        return net.minecraft.world.level.storage.LevelStorageSource.createDefault(world.getParent());
    }

    /** 1.15's {@code source.getFile(levelId, name)}: the file in the level's folder. */
    public static java.io.File storageFile(net.minecraft.world.level.storage.LevelStorageSource source, String levelId, String name) {
        return source.getBaseDir().resolve(levelId).resolve(name).toFile();
    }

    /** 1.15's {@code setSitting(sit)}: the one flag 1.15 had is 1.16's order and pose. */
    public static void setSitting(net.minecraft.world.entity.TamableAnimal mob, boolean sit) {
        mob.setOrderedToSit(sit);
        mob.setInSittingPose(sit);
    }

    /**
     * 1.15's game event packets took the event's number (1.16: a type object of that number). The game's own object: a new one takes its number over, and the
     * client, which compares the objects, then ignored every later packet of that event (rain, game mode).
     */
    public static net.minecraft.network.protocol.game.ClientboundGameEventPacket.Type gameEventType(int id) {
        return switch (id) {
            case 0 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.NO_RESPAWN_BLOCK_AVAILABLE;
            case 1 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.START_RAINING;
            case 2 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.STOP_RAINING;
            case 3 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.CHANGE_GAME_MODE;
            case 4 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.WIN_GAME;
            case 5 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.DEMO_EVENT;
            case 6 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.ARROW_HIT_PLAYER;
            case 7 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.RAIN_LEVEL_CHANGE;
            case 8 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.THUNDER_LEVEL_CHANGE;
            case 9 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.PUFFER_FISH_STING;
            case 10 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.GUARDIAN_ELDER_EFFECT;
            case 11 -> net.minecraft.network.protocol.game.ClientboundGameEventPacket.IMMEDIATE_RESPAWN;
            default -> new net.minecraft.network.protocol.game.ClientboundGameEventPacket.Type(id); // none of the game's
        };
    }

    /** Of its own, so that this class names none of the game's when it loads: mods ask it before their mixins are in place. */
    private static final class OwnTickDelay {
        static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> METHODS =
                org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.own("getTickDelay", int.class, LevelReader.class);
    }

    /** {@code block.getTickDelay(level)} (MCP tickRate, until 1.15.2): a mod block's own answer, else the game's. */
    public static int tickDelay(net.minecraft.world.level.block.Block block, LevelReader level) {
        return ownTickDelay(block, level, () -> tickDelaySuper(block, level));
    }

    /** The same in 1.16.5, whose own blocks no longer had numbers of theirs. */
    public static int tickDelay1165(net.minecraft.world.level.block.Block block, LevelReader level) {
        return ownTickDelay(block, level, () -> 10);
    }

    public static int tickDelay1165Super(net.minecraft.world.level.block.Block block, LevelReader level) {
        return 10;
    }

    /** A mod block's own {@code getTickDelay(level)}, else {@code other}. */
    public static int ownTickDelay(Object block, LevelReader level, java.util.function.IntSupplier other) {
        java.lang.invoke.MethodHandle own = OwnTickDelay.METHODS.get(block.getClass()).orElse(null);
        return own != null ? (int) org.kylebeep.legacyconnector.util.OwnMethods.invoke(own, block, level) : other.getAsInt();
    }

    /** What the game's own classes answered (the same in 1.13.2, 1.14.4 and 1.15.2), also {@code super} in a mod's block. */
    public static int tickDelaySuper(net.minecraft.world.level.block.Block block, LevelReader level) {
        if (block instanceof net.minecraft.world.level.block.StairBlock stairs) return tickDelay(stairs.baseState.getBlock(), level);
        if (block instanceof net.minecraft.world.level.block.LiquidBlock liquid) return liquid.fluid.getTickDelay(level);
        if (block instanceof net.minecraft.world.level.block.ButtonBlock button) return button.type.canButtonBeActivatedByArrows() ? 30 : 20;
        if (block instanceof net.minecraft.world.level.block.WeightedPressurePlateBlock) return 10;
        if (block instanceof net.minecraft.world.level.block.FireBlock) return 30;
        if (block instanceof net.minecraft.world.level.block.BasePressurePlateBlock || block instanceof net.minecraft.world.level.block.DetectorRailBlock
                || block instanceof net.minecraft.world.level.block.MagmaBlock || block instanceof net.minecraft.world.level.block.SoulSandBlock) return 20;
        if (block instanceof net.minecraft.world.level.block.BubbleColumnBlock || block instanceof net.minecraft.world.level.block.DragonEggBlock) return 5;
        if (block instanceof net.minecraft.world.level.block.DispenserBlock) return 4;
        if (block instanceof net.minecraft.world.level.block.FallingBlock || block instanceof net.minecraft.world.level.block.RedstoneTorchBlock) return 2;
        if (block instanceof net.minecraft.world.level.block.CommandBlock) return 1;
        return 10;
    }

    /** 1.15's {@code levelData.getLevelName()} (the world's name; 1.16 kept it on the server's level data only). */
    public static String levelName(net.minecraft.world.level.storage.LevelData data) {
        return data instanceof net.minecraft.world.level.storage.ServerLevelData s ? s.getLevelName() : "";
    }

    /** 1.15's {@code integratedServer.getLevelName()}. */
    public static String serverLevelName(net.minecraft.server.MinecraftServer server) {
        return server.getWorldData().getLevelName();
    }

    /** 1.15's static {@code DamageSource.netherBedExplosion()}: the bad respawn point explosion of the running server's overworld. */
    public static net.minecraft.world.damagesource.DamageSource netherBedExplosion() {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) throw new IllegalStateException("1.15 DamageSource.netherBedExplosion() needs a running server");
        return server.overworld().damageSources().badRespawnPointExplosion(net.minecraft.world.phys.Vec3.ZERO);
    }

    /** 1.15's {@code projectile.owner} field (a living entity; 1.16 keeps any entity as the owner). */
    public static net.minecraft.world.entity.LivingEntity projectileOwner(net.minecraft.world.entity.projectile.AbstractHurtingProjectile projectile) {
        return projectile.getOwner() instanceof net.minecraft.world.entity.LivingEntity living ? living : null;
    }

    public static void setProjectileOwner(net.minecraft.world.entity.projectile.AbstractHurtingProjectile projectile, net.minecraft.world.entity.LivingEntity owner) {
        writeOwner(projectile, owner);
    }

    /** The owner field of an old projectile, written: null clears it ({@code Projectile.setOwner(null)} does nothing since 1.16). */
    public static void writeOwner(net.minecraft.world.entity.projectile.Projectile projectile, net.minecraft.world.entity.Entity owner) {
        if (owner == null) projectile.setOwner(null); // a mod's override sees it; the game's own method ignores it
        org.kylebeep.legacyconnector.core.entity.ProjectileOwner.set(projectile, owner);
    }

    /** {@code AbstractArrow.setOwner}, which cleared the owner for null in 1.14 and 1.15. A mod's override runs first. */
    public static void setArrowOwner(net.minecraft.world.entity.projectile.AbstractArrow arrow, net.minecraft.world.entity.Entity owner) {
        writeOwner(arrow, owner);
    }

    /** 1.14's and 1.15's public field {@code AbstractArrow.ownerUUID} (MCP {@code shootingEntity}); in the projectile since 1.16. */
    public static java.util.UUID arrowOwnerUuid(net.minecraft.world.entity.projectile.AbstractArrow arrow) {
        return arrow.ownerUUID;
    }

    public static void setArrowOwnerUuid(net.minecraft.world.entity.projectile.AbstractArrow arrow, java.util.UUID owner) {
        arrow.ownerUUID = owner;
        arrow.cachedOwner = null; // looked up again by the new id
    }

    /** 1.15's {@code configuredFeature.place(world, generator, random, pos)}: the 1.21.1 placement into the generation level, with the caller's random. */
    public static boolean placeConfigured(net.minecraft.world.level.levelgen.feature.ConfiguredFeature<?, ?> feature, net.minecraft.world.level.LevelAccessor level,
                                          net.minecraft.world.level.chunk.ChunkGenerator generator, java.util.Random random, net.minecraft.core.BlockPos pos) {
        return feature.place(genLevel(level), generator, org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random), pos);
    }

    /** 1.15's {@code feature.place(world, generator, random, pos, config)} called on another feature: its 1.21.1 placement (the mod's own method through the bridges). */
    @SuppressWarnings({"rawtypes"})
    public static boolean placeFeature(net.minecraft.world.level.levelgen.feature.Feature feature, net.minecraft.world.level.LevelAccessor level,
                                       net.minecraft.world.level.chunk.ChunkGenerator generator, java.util.Random random, net.minecraft.core.BlockPos pos,
                                       net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration config) {
        return org.kylebeep.legacyconnector.v1_16_5.world.Generators1165.placeFeature(feature, genLevel(level), generator, random, pos, config);
    }

    // ------------------------------------------------------------------ level data: one class in 1.15; its server part is ServerLevelData since 1.16

    private static net.minecraft.world.level.storage.ServerLevelData server(net.minecraft.world.level.storage.LevelData data) {
        return data instanceof net.minecraft.world.level.storage.ServerLevelData s ? s : null;
    }

    public static void setRainTime(net.minecraft.world.level.storage.LevelData data, int ticks) {
        if (server(data) != null) server(data).setRainTime(ticks);
    }

    public static int getRainTime(net.minecraft.world.level.storage.LevelData data) {
        return server(data) == null ? 0 : server(data).getRainTime();
    }

    public static void setThundering(net.minecraft.world.level.storage.LevelData data, boolean thundering) {
        if (server(data) != null) server(data).setThundering(thundering);
    }

    public static void setThunderTime(net.minecraft.world.level.storage.LevelData data, int ticks) {
        if (server(data) != null) server(data).setThunderTime(ticks);
    }

    public static int getThunderTime(net.minecraft.world.level.storage.LevelData data) {
        return server(data) == null ? 0 : server(data).getThunderTime();
    }

    public static void setClearWeatherTime(net.minecraft.world.level.storage.LevelData data, int ticks) {
        if (server(data) != null) server(data).setClearWeatherTime(ticks);
    }

    /** 1.15's {@code levelData.getGameType()}; a client's level data has none since 1.16, the integrated server's default answers. */
    public static net.minecraft.world.level.GameType getGameType(net.minecraft.world.level.storage.LevelData data) {
        if (server(data) != null) return server(data).getGameType();
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? net.minecraft.world.level.GameType.DEFAULT_MODE : server.getDefaultGameType();
    }

    public static boolean getAllowCommands(net.minecraft.world.level.storage.LevelData data) {
        return server(data) != null && server(data).isAllowCommands();
    }

    /** 1.15's {@code levelData.getSeed()} and {@code chunkGenerator.getSeed()}: the running server's world seed (0 without one). */
    public static long worldSeed(Object holder) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        return server == null ? 0L : server.getWorldData().worldGenOptions().seed();
    }

    /**
     * 1.15's {@code BlockEntity.loadStatic(tag)}: the block entity of the tag's id and position. 1.16 also takes the block state; the first block the type
     * accepts stands in for it (the caller places the block entity with the real one).
     */
    public static net.minecraft.world.level.block.entity.BlockEntity loadBlockEntityStatic(net.minecraft.nbt.CompoundTag tag) {
        net.minecraft.resources.ResourceLocation id = net.minecraft.resources.ResourceLocation.tryParse(tag.getString("id"));
        net.minecraft.world.level.block.entity.BlockEntityType<?> type = id == null ? null : net.minecraft.core.registries.BuiltInRegistries.BLOCK_ENTITY_TYPE.get(id);
        if (type == null) return null;
        for (net.minecraft.world.level.block.Block block : type.getValidBlocks()) {
            return org.kylebeep.legacyconnector.v1_16_5.migrate.BlockEntity1165.loadStatic(block.defaultBlockState(), tag);
        }
        return null;
    }

    /** 1.15's {@code new DiskConfiguration(state, radius, halfHeight, targets)}: the radius was drawn as {@code nextInt(radius - 2) + 2}. */
    public static net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration disk(net.minecraft.world.level.block.state.BlockState state, int radius,
                                                                                                    int halfHeight, java.util.List<net.minecraft.world.level.block.state.BlockState> targets) {
        return org.kylebeep.legacyconnector.v1_16_5.world.FeatureConfigs1165.disk(state,
                net.minecraft.util.valueproviders.UniformInt.of(2, Math.max(2, Math.min(8, radius - 1))), halfHeight, targets);
    }

    /** 1.14's and 1.15's {@code DamageSource.fireball(projectile, owner)}: any hurting projectile (1.16: fireballs only, wither skulls got their own). */
    public static net.minecraft.world.damagesource.DamageSource fireball(net.minecraft.world.entity.projectile.AbstractHurtingProjectile projectile,
            net.minecraft.world.entity.Entity owner) {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.Damage1192.fireball(projectile, owner);
    }

    /** 1.14's and 1.15's {@code DiskConfiguration.radius}: the disk was 2 to {@code radius - 1} blocks wide ({@link #disk}). */
    public static int diskRadius(net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration config) {
        return config.radius().getMaxValue() + 1;
    }

    /** 1.14's and 1.15's {@code DiskConfiguration.ySize} (1.16: {@code halfHeight}). */
    public static int diskHeight(net.minecraft.world.level.levelgen.feature.configurations.DiskConfiguration config) {
        return config.halfHeight();
    }

    /** Forge 31's {@code BannerPattern.create(enumName, fileName, hashName, item)}: the pattern in 1.16.5's form (without 1.15's crafting item). */
    public static net.minecraft.world.level.block.entity.BannerPattern bannerPattern(String enumName, String fileName, String hashName, net.minecraft.world.item.ItemStack item) {
        return org.kylebeep.legacyconnector.v1_16_5.migrate.BannerData1165.create(enumName, fileName, hashName);
    }

    /** Forge 31's {@code dyeColor.getTag()}. */
    public static org.kylebeep.legacyconnector.v1_17_1.migrate.Tag1171<net.minecraft.world.item.Item> dyeTag(net.minecraft.world.item.DyeColor color) {
        return org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165.dyeTag(color);
    }

    // ------------------------------------------------------------------ chat without a sender, explosions without a calculator, NBT files

    public static void broadcastMessage(net.minecraft.server.players.PlayerList list, net.minecraft.network.chat.Component message) {
        list.broadcastSystemMessage(message, false);
    }

    /** 1.15's {@code broadcastMessage(message, system)}: a system message or a chat line, both in the chat. */
    public static void broadcastMessage(net.minecraft.server.players.PlayerList list, net.minecraft.network.chat.Component message, boolean system) {
        list.broadcastSystemMessage(message, false);
    }

    public static void sendMessage(net.minecraft.server.level.ServerPlayer player, net.minecraft.network.chat.Component message,
                                   org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyChatType1182 type) {
        org.kylebeep.legacyconnector.v1_18_2.migrate.Chat1182.sendMessage(player, message, type, net.minecraft.Util.NIL_UUID);
    }

    public static net.minecraft.world.level.Explosion explode(net.minecraft.world.level.Level level, net.minecraft.world.entity.Entity source,
            net.minecraft.world.damagesource.DamageSource damage, double x, double y, double z, float radius, boolean fire,
            net.minecraft.world.level.Explosion.BlockInteraction interaction) {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.Stage1Level.explode(level, source, damage, null, x, y, z, radius, fire, interaction);
    }

    /** 1.15's {@code NbtIo.safeWrite(tag, file)}: written to a temporary file first, which then replaces the old one. */
    public static void safeWrite(net.minecraft.nbt.CompoundTag tag, java.io.File file) throws java.io.IOException {
        java.nio.file.Path to = file.toPath().toAbsolutePath();
        java.nio.file.Path temporary = to.resolveSibling(to.getFileName() + "_tmp");
        net.minecraft.nbt.NbtIo.write(tag, temporary);
        java.nio.file.Files.move(temporary, to, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
    }

    /** 1.15's {@code registry.getRandom(random)}: an entry, null for an empty registry. */
    public static <T> T randomEntry(net.minecraft.core.Registry<T> registry, java.util.Random random) {
        return registry.getRandom(org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.source(random)).map(net.minecraft.core.Holder::value).orElse(null);
    }

    /** 1.15's {@code level.setDayTime(time)} on either side. */
    public static void setDayTime(net.minecraft.world.level.Level level, long time) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) server.setDayTime(time);
        else if (level.isClientSide) ClientOnly.setDayTime(level, time);
    }

    /** 1.15's {@code level.setGameTime(time)} on either side. */
    public static void setGameTime(net.minecraft.world.level.Level level, long time) {
        if (level.isClientSide) ClientOnly.setGameTime(level, time);
        else if (level.getLevelData() instanceof net.minecraft.world.level.storage.ServerLevelData data) data.setGameTime(time);
    }

    /** Client classes, loaded on a client only. */
    private static final class ClientOnly {
        static void setGameTime(net.minecraft.world.level.Level level, long time) {
            if (level instanceof net.minecraft.client.multiplayer.ClientLevel client) client.setGameTime(time);
        }

        static void setDayTime(net.minecraft.world.level.Level level, long time) {
            if (level instanceof net.minecraft.client.multiplayer.ClientLevel client) client.setDayTime(time);
        }
    }

    public static net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket forgetChunk(int x, int z) {
        return new net.minecraft.network.protocol.game.ClientboundForgetLevelChunkPacket(new net.minecraft.world.level.ChunkPos(x, z));
    }

    public static net.minecraft.advancements.critereon.RecipeUnlockedTrigger.TriggerInstance recipeUnlocked(net.minecraft.resources.ResourceLocation recipe) {
        return new net.minecraft.advancements.critereon.RecipeUnlockedTrigger.TriggerInstance(java.util.Optional.empty(), recipe);
    }

    public static void serverWarn(net.minecraft.server.MinecraftServer server, String message) {
        org.slf4j.LoggerFactory.getLogger("MinecraftServer").warn(message);
    }

    /** {@code attribute.importLegacyName(name)}: the name an attribute had in worlds before 1.8; nothing reads those any more. */
    public static net.minecraft.world.entity.ai.attributes.RangedAttribute importLegacyName(net.minecraft.world.entity.ai.attributes.RangedAttribute attribute, String name) {
        return attribute;
    }

    /** {@code registry.register(id, value)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static Object register(net.minecraft.core.WritableRegistry registry, net.minecraft.resources.ResourceLocation id, Object value) {
        return net.minecraft.core.Registry.register((net.minecraft.core.Registry) registry, id, value);
    }

    /** {@code CountFeatureConfiguration.count}: a number until 1.16, a provider since. */
    public static int count(net.minecraft.world.level.levelgen.feature.configurations.CountConfiguration config) {
        return config.count().getMaxValue();
    }

    /**
     * 1.14/1.15's {@code ServerLevel.globalEntities}: the lightning bolts of the level, which were kept apart from its other entities. A bolt added to the
     * list is added to the level, as {@link #addGlobalEntity} does.
     */
    public static java.util.List<net.minecraft.world.entity.Entity> globalEntities(net.minecraft.server.level.ServerLevel level) {
        java.util.List<net.minecraft.world.entity.Entity> bolts = new java.util.ArrayList<>();
        for (net.minecraft.world.entity.Entity e : level.getAllEntities()) {
            if (e instanceof net.minecraft.world.entity.LightningBolt) bolts.add(e);
        }
        return new java.util.AbstractList<>() {
            @Override
            public net.minecraft.world.entity.Entity get(int index) {
                return bolts.get(index);
            }

            @Override
            public int size() {
                return bolts.size();
            }

            @Override
            public void add(int index, net.minecraft.world.entity.Entity bolt) {
                bolts.add(index, bolt);
                level.addFreshEntity(bolt);
            }

            @Override
            public net.minecraft.world.entity.Entity remove(int index) {
                net.minecraft.world.entity.Entity bolt = bolts.remove(index);
                bolt.discard();
                return bolt;
            }
        };
    }

    /** 1.14/1.15's {@code block.getOffset(state, level, pos)}; the state answers it now. */
    public static net.minecraft.world.phys.Vec3 blockOffset(net.minecraft.world.level.block.Block block, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        return state.getOffset(level, pos);
    }

    /** 1.15's {@code vehicle.positionRider(rider, move)}: only one that rides it is placed, where it sits, by the callback given. */
    public static void positionRider(net.minecraft.world.entity.Entity vehicle, net.minecraft.world.entity.Entity rider,
            net.minecraft.world.entity.Entity.MoveFunction move) {
        if (vehicle.hasPassenger(rider)) {
            ((org.kylebeep.legacyconnector.mixin.EntityPositionRiderInvoker) vehicle).legacyconnector$positionRider(rider, move);
        }
    }

    /** 1.15's {@code vehicle.repositionDirectPassengers(move)}: each one that rides it. */
    public static void repositionDirectPassengers(net.minecraft.world.entity.Entity vehicle, net.minecraft.world.entity.Entity.MoveFunction move) {
        for (net.minecraft.world.entity.Entity rider : vehicle.getPassengers()) positionRider(vehicle, rider, move);
    }

    /**
     * {@code world.notifyBlockUpdate}: up to 1.15.2 it did no harm outside the world, a modern chunk holder throws there. 1.13.2's world listeners still
     * hear of it (the game's level tells them when it is called). A client's level and a mod's own world that is no server level are called as before.
     */
    public static void sendBlockUpdated(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.level.block.state.BlockState before,
            net.minecraft.world.level.block.state.BlockState after, int flags) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel) || !level.isOutsideBuildHeight(pos)) level.sendBlockUpdated(pos, before, after, flags);
        else org.kylebeep.legacyconnector.v1_13_2.migrate.WorldListeners1132.tell(level, l -> l.blockChanged(level, pos, before, after, flags));
    }

    /** 1.14 and 1.15's {@code ServerChunkProvider.markBlockChanged}, which did no harm outside the world either. */
    public static void blockChanged(net.minecraft.server.level.ServerChunkCache chunks, BlockPos pos) {
        if (!chunks.getLevel().isOutsideBuildHeight(pos)) chunks.blockChanged(pos);
    }
}
