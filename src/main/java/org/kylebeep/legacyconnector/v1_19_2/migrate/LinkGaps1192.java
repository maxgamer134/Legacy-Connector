package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.datafixers.util.Pair;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.DynamicOps;
import java.io.File;
import java.nio.ByteBuffer;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_20_1.net.minecraftforge.eventbus.api.Event$Result;
import net.minecraft.CrashReport;
import net.minecraft.BlockUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.client.resources.metadata.animation.FrameSize;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.gossip.GossipContainer;
import net.minecraft.world.entity.animal.Parrot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ThrownEnderpearl;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.DataPackConfig;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.LecternBlock;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.level.storage.WorldData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.EventHooks;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.MobSpawnEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyPortalInfo;
import org.lwjgl.system.MemoryUtil;

/**
 * 1.19.2 members a whole-pack audit found missing on 1.21.1, each still expressible with what 1.21.1 has (forward/1.19.2/mc-calls.tsv rows).
 * Every helper does what the 1.19.2 member did; where a detail cannot be carried it says so.
 */
public final class LinkGaps1192 {
    private LinkGaps1192() {}

    // ------------------------------------------------------------------ Forge 43 event hooks

    /** {@code ForgeEventFactory.saplingGrowTree(level, random, pos)}: posts the tree growth event; false when a listener stopped the tree. */
    public static boolean saplingGrowTree(LevelAccessor level, RandomSource random, BlockPos pos) {
        return !EventHooks.fireBlockGrowFeature(level, random, pos, null).isCanceled();
    }

    /**
     * {@code ForgeEventFactory.canEntitySpawn(mob, level, x, y, z, spawner, type)}: posts the spawn position check and answers its result as Forge 43 did
     * (DEFAULT leaves the vanilla rules to the caller). The mob already stands at x, y, z, as Forge 43 required.
     */
    public static Event$Result canEntitySpawn(Mob mob, LevelAccessor level, double x, double y, double z, BaseSpawner spawner, MobSpawnType type) {
        if (!(level instanceof ServerLevelAccessor server)) return Event$Result.DEFAULT;
        MobSpawnEvent.PositionCheck event = new MobSpawnEvent.PositionCheck(mob, server, type, spawner);
        NeoForge.EVENT_BUS.post(event);
        return switch (event.getResult()) {
            case SUCCEED -> Event$Result.ALLOW;
            case FAIL -> Event$Result.DENY;
            default -> Event$Result.DEFAULT;
        };
    }

    /** {@code ForgeEventFactory.onItemTooltip(stack, player, lines, flag)}: 1.21.1 adds the tooltip context, the player's level. */
    public static ItemTooltipEvent onItemTooltip(ItemStack stack, Player player, List<net.minecraft.network.chat.Component> lines, TooltipFlag flag) {
        Item.TooltipContext context = player != null ? Item.TooltipContext.of(player.level()) : Item.TooltipContext.EMPTY;
        return EventHooks.onItemTooltip(stack, player, lines, flag, context);
    }

    /** {@code ForgeEventFactory.onEnderPearlLand(...)}: 1.21.1 adds the hit, which 1.19.2 callers do not have (a miss at the target). */
    public static EntityTeleportEvent.EnderPearl onEnderPearlLand(ServerPlayer player, double x, double y, double z, ThrownEnderpearl pearl, float damage) {
        Vec3 target = new Vec3(x, y, z);
        return EventHooks.onEnderPearlLand(player, x, y, z, pearl, damage,
                net.minecraft.world.phys.BlockHitResult.miss(target, Direction.UP, BlockPos.containing(target)));
    }

    // ------------------------------------------------------------------ world, blocks, entities

    /** {@code WorldData.getDataPackConfig()}: the data packs of the world's data configuration. */
    public static DataPackConfig getDataPackConfig(WorldData data) {
        return data.getDataConfiguration().dataPacks();
    }

    /** {@code WorldData.endDragonFightData()}: the fight's data in its 1.19.2 NBT form (1.21.1 keeps the record). */
    public static CompoundTag endDragonFightData(WorldData data) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.DragonFightNbt1201.toTag(data.endDragonFightData());
    }

    /** {@code PlainVillagePools.bootstrap()} and the other village pools: 1.19.2 registered the vanilla pools in code; 1.21.1 loads them as data. */
    public static void bootstrapPools() {}

    /** {@code LecternBlock.resetBookState(level, pos, state, hasBook)}: 1.21.1 names the entity behind the change; 1.19.2 callers have none. */
    public static void resetBookState(Level level, BlockPos pos, BlockState state, boolean hasBook) {
        LecternBlock.resetBookState(null, level, pos, state, hasBook);
    }

    /** {@code JukeboxBlock.setRecord(entity, level, pos, state, record)}: puts the record in the jukebox block entity, which sets the block state. */
    public static void setRecord(JukeboxBlock block, Entity entity, LevelAccessor level, BlockPos pos, BlockState state, ItemStack record) {
        if (level.getBlockEntity(pos) instanceof JukeboxBlockEntity jukebox) {
            jukebox.setTheItem(record.copy());
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(entity, state));
        }
    }

    /** {@code new ClientboundCustomSoundPacket(sound, source, pos, volume, pitch, seed)}: the sound packet with a direct holder of that sound. */
    public static ClientboundSoundPacket customSoundPacket(ResourceLocation sound, SoundSource source, Vec3 pos, float volume, float pitch, long seed) {
        return new ClientboundSoundPacket(Holder.direct(SoundEvent.createVariableRangeEvent(sound)), source, pos.x, pos.y, pos.z, volume, pitch, seed);
    }

    /** {@code super.onUsingTick(stack, entity, count)}: Forge 43's default did nothing (the item's own tick is {@code onUseTick}). */
    public static void onUsingTick(Item item, ItemStack stack, LivingEntity entity, int count) {}

    /** {@code Registry.getOrCreateHolder(key)}: the holder of a registered key, or an error result. */
    public static <T> DataResult<Holder<T>> getOrCreateHolder(Registry<T> registry, ResourceKey<T> key) {
        return registry.getHolder(key).<DataResult<Holder<T>>>map(DataResult::success)
                .orElseGet(() -> DataResult.error(() -> "Missing registry key " + key));
    }

    /** {@code AbstractContainerMenu.getQuickCraftSlotCount(slots, mode, stack, slotCount)}: sets the stack's count, as 1.19.2 did. */
    public static void getQuickCraftSlotCount(Set<Slot> slots, int mode, ItemStack stack, int slotCount) {
        stack.setCount(AbstractContainerMenu.getQuickCraftPlaceCount(slots, mode, stack) + slotCount);
    }

    /** {@code Biome.isHumid()}: downfall above 0.85. */
    public static boolean isHumid(Biome biome) {
        return biome.getModifiedClimateSettings().downfall() > 0.85F;
    }

    /** {@code Biome.shouldSnowGolemBurn(pos)}: the temperature at the position above 1. */
    public static boolean shouldSnowGolemBurn(Biome biome, BlockPos pos) {
        return biome.getTemperature(pos) > 1.0F;
    }

    /** {@code BaseSpawner.getOrCreateDisplayEntity(level)}: 1.21.1 also takes the spawner's position (used when it has to pick its next entity). */
    public static Entity getOrCreateDisplayEntity(BaseSpawner spawner, Level level) {
        return spawner.getOrCreateDisplayEntity(level, ownerPos(spawner));
    }

    static BlockPos ownerPos(BaseSpawner spawner) {
        var owner = spawner.getOwner();
        if (owner == null) return BlockPos.ZERO;
        return owner.map(be -> be.getBlockPos(), e -> e.blockPosition());
    }

    /** {@code Parrot.getVariant()} as 1.19.2's id. */
    public static int getParrotVariant(Parrot parrot) {
        return parrot.getVariant().getId();
    }

    /** {@code Parrot.setVariant(id)}. */
    public static void setParrotVariant(Parrot parrot, int id) {
        parrot.setVariant(Parrot.Variant.byId(id));
    }

    /** {@code GossipContainer.store(ops)}: 1.21.1 answers the value; 1.19.2 wrapped it. */
    public static <T> Dynamic<T> storeGossips(GossipContainer gossips, DynamicOps<T> ops) {
        return new Dynamic<>(ops, gossips.store(ops));
    }

    /** {@code LayerLightEngine.getLightBlockInto(...)}: the same static on 1.21.1's {@code LightEngine}. */
    public static int getLightBlockInto(BlockGetter level, BlockState from, BlockPos fromPos, BlockState to, BlockPos toPos, Direction direction, int fallback) {
        return LightEngine.getLightBlockInto(level, from, fromPos, to, toPos, direction, fallback);
    }

    /**
     * {@code PortalShape.createPortalInfo(level, rect, axis, relative, dimensions, speed, yRot, xRot)} of 1.19.2 (the arriving entity's size instead of
     * the entity): the arrival position inside the found portal, as 1.19.2 placed it, collision checked without an entity.
     */
    public static LegacyPortalInfo createPortalInfo(ServerLevel level, BlockUtil.FoundRectangle rect, Direction.Axis axis, Vec3 relative,
            EntityDimensions dims, Vec3 speed, float yRot, float xRot) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.Round5Compat.createPortalInfo(level, rect, axis, relative, null, dims, speed, yRot, xRot);
    }

    // ------------------------------------------------------------------ client

    /** {@code Minecraft.crash(report)}: 1.21.1 also takes the game and its folder. */
    public static void crash(CrashReport report) {
        Minecraft mc = Minecraft.getInstance();
        Minecraft.crash(mc, mc.gameDirectory, report);
    }

    /** {@code Minecraft.getResourcePackDirectory()} as a file. */
    public static File getResourcePackDirectory(Minecraft mc) {
        return mc.getResourcePackDirectory().toFile();
    }

    /** {@code AnimationMetadataSection.calculateFrameSize(w, h)} as 1.19.2's pair. */
    public static Pair<Integer, Integer> calculateFrameSize(AnimationMetadataSection section, int width, int height) {
        FrameSize size = section.calculateFrameSize(width, height);
        return Pair.of(size.width(), size.height());
    }

    /** {@code AnimationMetadataSection.getFrameWidth(fallback)}: the declared frame width, or the fallback. */
    public static int getFrameWidth(AnimationMetadataSection section, int fallback) {
        return section.calculateFrameSize(fallback, Integer.MAX_VALUE).width();
    }

    /** {@code AnimationMetadataSection.getFrameHeight(fallback)}: the declared frame height, or the fallback. */
    public static int getFrameHeight(AnimationMetadataSection section, int fallback) {
        return section.calculateFrameSize(Integer.MAX_VALUE, fallback).height();
    }

    /** {@code new ModelPart.Cube(...)} of 1.19.2: every face is visible (1.21.1 lists the visible faces). */
    public static ModelPart.Cube cube(int u, int v, float x, float y, float z, float w, float h, float d, float growX, float growY, float growZ,
            boolean mirror, float texW, float texH) {
        return new ModelPart.Cube(u, v, x, y, z, w, h, d, growX, growY, growZ, mirror, texW, texH, EnumSet.allOf(Direction.class));
    }

    /** {@code MemoryTracker.create(size)}: an off-heap buffer from LWJGL's allocator (the class is gone; callers free with MemoryUtil, as before). */
    public static ByteBuffer createBuffer(int size) {
        return MemoryUtil.memAlloc(size);
    }

    /** {@code MemoryTracker.resize(buffer, size)}. */
    public static ByteBuffer resizeBuffer(ByteBuffer buffer, int size) {
        return MemoryUtil.memRealloc(buffer, size);
    }

    // ---- group 2 of the ATM8 audit -------------------------------------------------------------------------------------------------------------

    /**
     * Forge 43 {@code ForgeHooks.canEntitySpawn(mob, level, x, y, z, spawner, type)}: the position check's result as a number, as Forge 43 answered it
     * (-1 denied, 0 the vanilla rules decide, 1 allowed).
     */
    public static int canEntitySpawnNumber(Mob mob, LevelAccessor level, double x, double y, double z, BaseSpawner spawner, MobSpawnType type) {
        Event$Result result = canEntitySpawn(mob, level, x, y, z, spawner, type);
        return result == Event$Result.DEFAULT ? 0 : result == Event$Result.DENY ? -1 : 1;
    }

    /** {@code FarmBlock.turnToDirt(state, level, pos)}: 1.21.1 names the entity that trampled it first; 1.19.2 callers have none. */
    public static void turnToDirt(BlockState state, Level level, BlockPos pos) {
        net.minecraft.world.level.block.FarmBlock.turnToDirt(null, state, level, pos);
    }

    /** {@code CommonComponents.joinForNarration(a, b)}: 1.21.1 takes any number of parts. */
    public static net.minecraft.network.chat.MutableComponent joinForNarration(net.minecraft.network.chat.Component a, net.minecraft.network.chat.Component b) {
        return net.minecraft.network.chat.CommonComponents.joinForNarration(a, b);
    }

    /** {@code Entity.getAllSlots()}: 1.21.1 keeps it on living entities; any other entity held nothing (1.19.2's default answered an empty list). */
    public static Iterable<ItemStack> getAllSlots(Entity entity) {
        return entity instanceof LivingEntity living ? living.getAllSlots() : List.of();
    }

    /** {@code CombatTracker.getLastEntry()}: the latest damage recorded, or null. */
    public static net.minecraft.world.damagesource.CombatEntry getLastEntry(net.minecraft.world.damagesource.CombatTracker tracker) {
        List<net.minecraft.world.damagesource.CombatEntry> entries = tracker.entries;
        return entries.isEmpty() ? null : entries.get(entries.size() - 1);
    }

    private static final java.util.Map<net.minecraft.world.damagesource.CombatEntry, Integer> ENTRY_TIMES = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /** Called when a tracker records an entry (mixin {@code CombatTrackerEntryTimeMixin}): 1.19.2 stamped it with the mob's tick count. */
    public static void recordedEntry(net.minecraft.world.damagesource.CombatEntry entry, int tickCount) {
        ENTRY_TIMES.put(entry, tickCount);
    }

    /** {@code CombatEntry.getTime()}: the mob's tick count when the entry was recorded (0 for an entry no tracker recorded). */
    public static int getTime(net.minecraft.world.damagesource.CombatEntry entry) {
        Integer time = entry == null ? null : ENTRY_TIMES.get(entry);
        return time == null ? 0 : time;
    }

    /** {@code CombatTracker.isInCombat()}. */
    public static boolean isInCombat(net.minecraft.world.damagesource.CombatTracker tracker) {
        return tracker.inCombat;
    }

    /**
     * {@code CombatTracker.getKiller()}, as 1.19.2 computed it: the living attacker that dealt the most in one hit, or the player that did when the player's
     * hit was at least a third of that.
     */
    public static LivingEntity getKiller(net.minecraft.world.damagesource.CombatTracker tracker) {
        LivingEntity living = null;
        Player player = null;
        float most = 0;
        float mostByPlayer = 0;
        for (net.minecraft.world.damagesource.CombatEntry entry : tracker.entries) {
            Entity attacker = entry.source().getEntity();
            if (attacker instanceof Player p && (player == null || entry.damage() > mostByPlayer)) {
                mostByPlayer = entry.damage();
                player = p;
            }
            if (attacker instanceof LivingEntity l && (living == null || entry.damage() > most)) {
                most = entry.damage();
                living = l;
            }
        }
        return player != null && mostByPlayer >= most / 3.0F ? player : living;
    }

    /** {@code CombatEntry.getAttackerName()}: the attacking entity's display name, or null. */
    public static net.minecraft.network.chat.Component getAttackerName(net.minecraft.world.damagesource.CombatEntry entry) {
        Entity attacker = entry.source().getEntity();
        return attacker == null ? null : attacker.getDisplayName();
    }

    /** {@code CombatEntry.getLocation()}: the fall location's id ("ladder", "water"...), or null. */
    public static String getLocation(net.minecraft.world.damagesource.CombatEntry entry) {
        return entry.fallLocation() == null ? null : entry.fallLocation().id();
    }

    // ---- group 3 of the ATM8 audit -------------------------------------------------------------------------------------------------------------

    /** 1.19.2 {@code new Advancement(id, parent, display, rewards, criteria, requirements)}: 1.20 added the telemetry flag, which 1.19.2 never sent. */
    public static net.minecraft.advancements.AdvancementHolder newAdvancement(ResourceLocation id, net.minecraft.advancements.AdvancementHolder parent,
            net.minecraft.advancements.DisplayInfo display, net.minecraft.advancements.AdvancementRewards rewards,
            java.util.Map<String, net.minecraft.advancements.Criterion<?>> criteria, String[][] requirements) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.AdvancementCompat.newAdvancement(id, parent, display, rewards, criteria, requirements, false);
    }

    /** {@code Advancement.getMaxCriteraRequired()}: the number of requirement groups (each needs one of its criteria). */
    public static int getMaxCriteraRequired(net.minecraft.advancements.AdvancementHolder holder) {
        return holder.value().requirements().size();
    }

    /**
     * {@code Advancement.getChildren()}: 1.19.2 advancements held their children; 1.21.1 keeps them in the advancement tree, looked up where the holder
     * lives (the server's manager, else the connected client's tree). Empty when neither knows it.
     */
    public static Iterable<net.minecraft.advancements.AdvancementHolder> getChildren(net.minecraft.advancements.AdvancementHolder holder) {
        net.minecraft.advancements.AdvancementTree tree = null;
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) tree = server.getAdvancements().tree();
        else if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) tree = ClientTree.get();
        net.minecraft.advancements.AdvancementNode node = tree == null ? null : tree.get(holder);
        if (node == null) return List.of();
        List<net.minecraft.advancements.AdvancementHolder> children = new java.util.ArrayList<>();
        for (net.minecraft.advancements.AdvancementNode child : node.children()) children.add(child.holder());
        return children;
    }

    private static final class ClientTree {
        static net.minecraft.advancements.AdvancementTree get() {
            var connection = net.minecraft.client.Minecraft.getInstance().getConnection();
            return connection == null ? null : connection.getAdvancements().getTree();
        }
    }

    /** {@code Horse.getCustomJump()}: the horse's jump strength (1.19.2 read the same attribute). */
    public static double getCustomJump(net.minecraft.world.entity.animal.horse.AbstractHorse horse) {
        return horse.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.JUMP_STRENGTH);
    }

    /**
     * 1.19 {@code PlayerList.broadcastSystemMessage(message, chatType)}: the chat type picked chat or the action bar, which is 1.21.1's overlay
     * flag ({@link #overlay}).
     */
    public static void broadcastSystemMessage(net.minecraft.server.players.PlayerList list, net.minecraft.network.chat.Component message,
            ResourceKey<?> chatType) {
        list.broadcastSystemMessage(message, overlay(chatType));
    }

    private static final ResourceLocation GAME_INFO = ResourceLocation.withDefaultNamespace("game_info");

    /** A 1.19 system message's chat type as 1.21.1's overlay flag: {@code ChatType.GAME_INFO} was the action bar, every other type chat. */
    public static boolean overlay(ResourceKey<?> chatType) {
        return chatType != null && GAME_INFO.equals(chatType.location());
    }

    /** {@code PlayerList.getPlayerForLogin(profile, publicKey)}: 1.21.1 takes the client's settings; a new player has the defaults. */
    public static ServerPlayer getPlayerForLogin(net.minecraft.server.players.PlayerList list, com.mojang.authlib.GameProfile profile,
            net.minecraft.world.entity.player.ProfilePublicKey publicKey) {
        return list.getPlayerForLogin(profile, net.minecraft.server.level.ClientInformation.createDefault());
    }

    // ---- group 4 of the ATM8 audit -------------------------------------------------------------------------------------------------------------

    /** {@code RegistryAccess.knownRegistries()}: the data-driven registries a world loads from data packs (1.21.1 keeps the list on the loader). */
    public static Iterable<net.minecraft.resources.RegistryDataLoader.RegistryData<?>> knownRegistries() {
        return net.minecraft.resources.RegistryDataLoader.WORLDGEN_REGISTRIES;
    }

    /** {@code RegistryData.codec()}: the codec of one entry. */
    public static com.mojang.serialization.Codec<?> registryDataCodec(net.minecraft.resources.RegistryDataLoader.RegistryData<?> data) {
        return data.elementCodec();
    }

    /** {@code TropicalFish.getBaseVariant(variant)}: the low byte (the body shape). */
    public static int getBaseVariant(int variant) {
        return variant & 255;
    }

    /** {@code TropicalFish.getPatternVariant(variant)}: the second byte (the pattern). */
    public static int getPatternVariant(int variant) {
        return (variant & 0xFF00) >> 8;
    }

    /** {@code NbtUtils.update(fixer, type, tag, version)}: the tag brought up to the running game's version. */
    public static net.minecraft.nbt.CompoundTag nbtUpdate(com.mojang.datafixers.DataFixer fixer, net.minecraft.util.datafix.DataFixTypes type,
            net.minecraft.nbt.CompoundTag tag, int version) {
        return type.updateToCurrentVersion(fixer, tag, version);
    }

    /** {@code StructurePlaceSettings.shouldKeepLiquids()}: keeping the liquids is 1.21.1's waterlogging setting. */
    public static boolean shouldKeepLiquids(net.minecraft.world.level.levelgen.structure.templatesystem.StructurePlaceSettings settings) {
        return settings.shouldApplyWaterlogging();
    }

    /** {@code MushroomCow.getMushroomType()}: the variant. */
    public static net.minecraft.world.entity.animal.MushroomCow.MushroomType getMushroomType(net.minecraft.world.entity.animal.MushroomCow cow) {
        return cow.getVariant();
    }

    // ---- group 5 of the ATM8 audit -------------------------------------------------------------------------------------------------------------

    /** {@code ThrownTrident.tridentItem}: the trident stack, which 1.21.1 keeps as the arrow's pickup stack. */
    public static net.minecraft.world.item.ItemStack tridentItem(net.minecraft.world.entity.projectile.ThrownTrident trident) {
        return trident.getPickupItemStackOrigin();
    }

    /** {@code NoiseBasedChunkGenerator.defaultBlock}: the settings' default block (1.19.2 cached it in a field). */
    public static BlockState defaultBlock(net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator generator) {
        return generator.generatorSettings().value().defaultBlock();
    }

    /** {@code TreePlacements.SNOW_TREE_PREDICATE}: trees on snow block or powder snow (1.19.2's value). */
    public static net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate snowTreePredicate() {
        return net.minecraft.world.level.levelgen.blockpredicates.BlockPredicate.matchesBlocks(Direction.DOWN.getNormal(),
                net.minecraft.world.level.block.Blocks.SNOW_BLOCK, net.minecraft.world.level.block.Blocks.POWDER_SNOW);
    }

    /** A write of {@code ThrownTrident.tridentItem}: the arrow's pickup stack (an empty stack gives the default one, as {@code setPickupItemStack}). */
    public static void setTridentItem(net.minecraft.world.entity.projectile.ThrownTrident trident, net.minecraft.world.item.ItemStack stack) {
        trident.pickupItemStack = stack.isEmpty() ? new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.TRIDENT) : stack;
    }

    /**
     * A write of {@code LivingEntity.hurtDir}: 1.21.1 keeps the hit direction on players only (the camera tilt reads it); other entities answer 0 and
     * nothing reads theirs, so the write has nowhere to go.
     */
    public static void setHurtDir(net.minecraft.world.entity.LivingEntity entity, float dir) {
        if (entity instanceof net.minecraft.world.entity.player.Player player) player.hurtDir = dir;
    }

    /** {@code LivingEntity.hurtDir}: the direction of the last hit. */
    public static float hurtDir(net.minecraft.world.entity.LivingEntity entity) {
        return entity.getHurtDir();
    }

    /** {@code CraftingContainer.menu}: the menu of a crafting grid (the transient grid keeps it; other grids have none). */
    public static net.minecraft.world.inventory.AbstractContainerMenu craftingMenu(net.minecraft.world.inventory.CraftingContainer container) {
        return container instanceof net.minecraft.world.inventory.TransientCraftingContainer grid ? grid.menu : null;
    }

    /** {@code MinMaxBounds.serializeToJson()}: the bounds as 1.19.2 wrote them (a number when exact, else min/max, null when any). */
    public static com.google.gson.JsonElement boundsToJson(net.minecraft.advancements.critereon.MinMaxBounds<?> bounds) {
        if (bounds instanceof net.minecraft.advancements.critereon.MinMaxBounds.Ints ints) {
            return net.minecraft.advancements.critereon.MinMaxBounds.Ints.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, ints)
                    .result().orElse(com.google.gson.JsonNull.INSTANCE);
        }
        if (bounds instanceof net.minecraft.advancements.critereon.MinMaxBounds.Doubles doubles) {
            return net.minecraft.advancements.critereon.MinMaxBounds.Doubles.CODEC.encodeStart(com.mojang.serialization.JsonOps.INSTANCE, doubles)
                    .result().orElse(com.google.gson.JsonNull.INSTANCE);
        }
        return com.google.gson.JsonNull.INSTANCE;
    }

    /** 1.19.2 {@code CaveVines.use(state, level, pos)}: picking the berries with no entity named (1.21.1 takes the picker for the game event). */
    public static net.minecraft.world.InteractionResult caveVinesUse(BlockState state, Level level, BlockPos pos) {
        return net.minecraft.world.level.block.CaveVines.use(null, state, level, pos);
    }

    /** {@code AttachedStemBlock.fruit}: the fruit block (1.21.1 keeps its registry key). */
    public static net.minecraft.world.level.block.Block stemFruit(net.minecraft.world.level.block.AttachedStemBlock stem) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(stem.fruit);
    }

    /** {@code item.onUsingTick(stack, entity, count)} on any item: its own, else Forge's default. */
    public static void usingTick(net.minecraft.world.item.Item item, net.minecraft.world.item.ItemStack stack, net.minecraft.world.entity.LivingEntity entity,
            int count) {
        UsingTick1192.tick(item, stack, entity, count);
    }

    // ---- group 6 of the ATM8 audit -------------------------------------------------------------------------------------------------------------

    /** {@code HolderLookup.forRegistry(registry)}: the registry's own lookup. */
    public static net.minecraft.core.HolderLookup<?> forRegistry(Registry<?> registry) {
        return registry.asLookup();
    }

    /** {@code EntitySelector.predicate}: the selector's filters that need no position (1.21.1 keeps them as a list). */
    public static java.util.function.Predicate<net.minecraft.world.entity.Entity> selectorPredicate(
            net.minecraft.commands.arguments.selector.EntitySelector selector) {
        return net.minecraft.Util.allOf(selector.contextFreePredicates);
    }

    /** {@code EntitySelectorParser.ORDER_ARBITRARY}: leaves the entities in the order they were found. */
    public static java.util.function.BiConsumer<net.minecraft.world.phys.Vec3, List<? extends net.minecraft.world.entity.Entity>> orderArbitrary() {
        return (pos, entities) -> {};
    }

    /** 1.19.2 {@code calculateEntityAnimation(entity, flying)} updated the given entity's walk animation; 1.21.1 asks the entity itself. */
    public static void calculateEntityAnimation(net.minecraft.world.entity.LivingEntity receiver, net.minecraft.world.entity.LivingEntity entity, boolean flying) {
        entity.calculateEntityAnimation(flying);
    }

    // ---- soft-linked 1.19.2 members (ATM8 link survey, one row each in forward/1.19.2|1.20.1 mc-calls.tsv) ------------------------------------

    /** 1.20.1 {@code SignRenderer.getWoodType(block)}: 1.21.1 asks the sign block class. */
    public static net.minecraft.world.level.block.state.properties.WoodType signWoodType(net.minecraft.world.level.block.Block block) {
        return net.minecraft.world.level.block.SignBlock.getWoodType(block);
    }

    /** 1.19.2 {@code new MultiNoiseBiomeSource(parameters)}: 1.21.1 builds one from a direct parameter list with a factory. */
    public static net.minecraft.world.level.biome.MultiNoiseBiomeSource multiNoiseFromList(
            net.minecraft.world.level.biome.Climate.ParameterList<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>> parameters) {
        return net.minecraft.world.level.biome.MultiNoiseBiomeSource.createFromList(parameters);
    }

    /** 1.19.2 {@code mob.equipItemIfPossible(stack)} answered whether the stack was equipped; 1.21.1 answers the equipped copy (empty when none). */
    public static boolean equipItemIfPossible(net.minecraft.world.entity.Mob mob, net.minecraft.world.item.ItemStack stack) {
        return !mob.equipItemIfPossible(stack).isEmpty();
    }

    /** 1.19.2 {@code chatScreen.handleChatInput(message, addToHistory)} answered true when the screen should close; 1.21.1's is void and always sends. */
    public static boolean handleChatInput(net.minecraft.client.gui.screens.ChatScreen screen, String message, boolean addToHistory) {
        screen.handleChatInput(message, addToHistory);
        return true;
    }

    /**
     * 1.19.2's {@code new ClientPacketListener(minecraft, screen, connection, profile, telemetry)} called by a mod's own listener subclass (a stand-in
     * listener for a detached camera player that drops what it would send): 1.21.1 takes a {@code CommonListenerCookie}. The cookie copies the
     * game's current listener (registries, features, brand, server, telemetry, links) with the given profile; the 1.19.2 screen and telemetry
     * arguments have no 1.21.1 use there.
     */
    public static net.minecraft.client.multiplayer.CommonListenerCookie listenerCookie(com.mojang.authlib.GameProfile profile) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        net.minecraft.client.multiplayer.ClientPacketListener current = mc.getConnection();
        net.minecraft.core.RegistryAccess.Frozen registries = current != null ? current.registryAccess()
                : mc.level != null ? (net.minecraft.core.RegistryAccess.Frozen) mc.level.registryAccess() : net.minecraft.core.RegistryAccess.EMPTY;
        net.minecraft.world.flag.FeatureFlagSet features = current != null ? current.enabledFeatures() : net.minecraft.world.flag.FeatureFlags.DEFAULT_FLAGS;
        net.minecraft.client.telemetry.WorldSessionTelemetryManager telemetry = current == null ? null
                : (net.minecraft.client.telemetry.WorldSessionTelemetryManager) commonField(current, net.minecraft.client.telemetry.WorldSessionTelemetryManager.class);
        net.minecraft.server.ServerLinks links = current != null ? current.serverLinks() : net.minecraft.server.ServerLinks.EMPTY;
        return new net.minecraft.client.multiplayer.CommonListenerCookie(profile, telemetry, registries, features, current == null ? null : current.serverBrand(),
                current == null ? null : current.getServerData(), null, java.util.Map.of(), null, false, java.util.Map.of(), links);
    }

    private static Object commonField(Object listener, Class<?> type) {
        for (Class<?> c = listener.getClass(); c != null; c = c.getSuperclass()) {
            for (java.lang.reflect.Field f : c.getDeclaredFields()) {
                if (f.getType() == type && !java.lang.reflect.Modifier.isStatic(f.getModifiers())) {
                    try {
                        f.setAccessible(true);
                        return f.get(listener);
                    } catch (ReflectiveOperationException | RuntimeException e) {
                        return null;
                    }
                }
            }
        }
        return null;
    }

    /** 1.19.2's {@code HolderSet.Named(registry, tag)} (a mod's own named holder set extends it): 1.21.1 takes the registry's holder owner. */
    public static <T> net.minecraft.core.HolderOwner<T> holderOwner(net.minecraft.core.Registry<T> registry) {
        return registry.holderOwner();
    }

    private static volatile java.lang.reflect.Field dynamicListener;

    /**
     * 1.19.2 {@code DynamicGameEventListener.updateListener(listener, level)} (an entity that reads its vibration listener back from its save data):
     * the old listener leaves the level's listener sections, the new one is kept and registered where the entity is. 1.21.1 keeps the listener
     * final; it is replaced in place, as 1.19.2 did.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void updateListener(net.minecraft.world.level.gameevent.DynamicGameEventListener dynamic,
            net.minecraft.world.level.gameevent.GameEventListener listener, net.minecraft.world.level.Level level) {
        if (dynamic.getListener() == listener) return;
        net.minecraft.server.level.ServerLevel server = level instanceof net.minecraft.server.level.ServerLevel s ? s : null;
        if (server != null) dynamic.remove(server);
        try {
            java.lang.reflect.Field f = dynamicListener;
            if (f == null) {
                f = net.minecraft.world.level.gameevent.DynamicGameEventListener.class.getDeclaredField("listener");
                f.setAccessible(true);
                dynamicListener = f;
            }
            f.set(dynamic, listener);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("DynamicGameEventListener.listener", e);
        }
        if (server != null) dynamic.add(server);
    }

    /** 1.19.2 {@code NetherFeatures.CRIMSON_VEGETATION_PROVIDER} (a bootstrap local since 1.19.3): crimson roots 87, crimson fungus 11, warped fungus 1. */
    public static net.minecraft.world.level.levelgen.feature.stateproviders.WeightedStateProvider crimsonVegetationProvider() {
        return new net.minecraft.world.level.levelgen.feature.stateproviders.WeightedStateProvider(
                net.minecraft.util.random.SimpleWeightedRandomList.<net.minecraft.world.level.block.state.BlockState>builder()
                        .add(net.minecraft.world.level.block.Blocks.CRIMSON_ROOTS.defaultBlockState(), 87)
                        .add(net.minecraft.world.level.block.Blocks.CRIMSON_FUNGUS.defaultBlockState(), 11)
                        .add(net.minecraft.world.level.block.Blocks.WARPED_FUNGUS.defaultBlockState(), 1));
    }

    /** 1.19.2 {@code NetherFeatures.WARPED_VEGETATION_PROVIDER}: warped roots 85, crimson roots 1, warped fungus 13, crimson fungus 1. */
    public static net.minecraft.world.level.levelgen.feature.stateproviders.WeightedStateProvider warpedVegetationProvider() {
        return new net.minecraft.world.level.levelgen.feature.stateproviders.WeightedStateProvider(
                net.minecraft.util.random.SimpleWeightedRandomList.<net.minecraft.world.level.block.state.BlockState>builder()
                        .add(net.minecraft.world.level.block.Blocks.WARPED_ROOTS.defaultBlockState(), 85)
                        .add(net.minecraft.world.level.block.Blocks.CRIMSON_ROOTS.defaultBlockState(), 1)
                        .add(net.minecraft.world.level.block.Blocks.WARPED_FUNGUS.defaultBlockState(), 13)
                        .add(net.minecraft.world.level.block.Blocks.CRIMSON_FUNGUS.defaultBlockState(), 1));
    }

    /** 1.19.2 {@code optionsList.addBig(option)} answered the index of the new row; 1.21.1's is void. */
    public static int addBig(net.minecraft.client.gui.components.OptionsList list, net.minecraft.client.OptionInstance<?> option) {
        list.addBig(option);
        return list.children().size() - 1;
    }

    /** 1.19.2 {@code steering.boostTimeTotal} (a field set when a boost starts); 1.21.1 reads it from the entity data. */
    public static int boostTimeTotal(net.minecraft.world.entity.ItemBasedSteering steering) {
        return steering.boostTimeTotal();
    }

    /** 1.19.2 {@code RespawnAnchorBlock.charge(level, pos, state)}: 1.21.1 also takes the entity that charged it (for the game event; none known here). */
    public static void chargeAnchor(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        net.minecraft.world.level.block.RespawnAnchorBlock.charge(null, level, pos, state);
    }

    /** Forge 1.19.2 {@code ValueSpec.needsWorldRestart()}: NeoForge 1.21.1 names how a change applies ({@code restartType()}). */
    public static boolean needsWorldRestart(net.neoforged.neoforge.common.ModConfigSpec.ValueSpec spec) {
        return spec.restartType() != net.neoforged.neoforge.common.ModConfigSpec.RestartType.NONE;
    }

    /** Forge 1.19.2 {@code climate.getPrecipitation()}: 1.19.3 replaced the kind with a flag; a biome with precipitation snows where it is cold. */
    public static net.minecraft.world.level.biome.Biome.Precipitation getPrecipitation(net.neoforged.neoforge.common.world.ClimateSettingsBuilder climate) {
        if (!climate.hasPrecipitation()) return net.minecraft.world.level.biome.Biome.Precipitation.NONE;
        return climate.getTemperature() < 0.15F ? net.minecraft.world.level.biome.Biome.Precipitation.SNOW : net.minecraft.world.level.biome.Biome.Precipitation.RAIN;
    }

    /** Forge 1.19.2 {@code climate.setPrecipitation(kind)}: whether the biome has any (rain or snow follow from its temperature since 1.19.3). */
    public static void setPrecipitation(net.neoforged.neoforge.common.world.ClimateSettingsBuilder climate, net.minecraft.world.level.biome.Biome.Precipitation kind) {
        climate.setHasPrecipitation(kind != net.minecraft.world.level.biome.Biome.Precipitation.NONE);
    }

    /** 1.19.2 {@code EnchantmentHelper.hasSoulSpeed(entity)}: the entity wears soul speed. */
    public static boolean hasSoulSpeed(net.minecraft.world.entity.LivingEntity entity) {
        var holder = entity.level().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getHolder(net.minecraft.world.item.enchantment.Enchantments.SOUL_SPEED);
        return holder.isPresent() && net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(holder.get(), entity) > 0;
    }

    /** 1.19.2 {@code chestVehicle.interactWithChestVehicle(gameEvent, player)}: 1.21.1 opens the container and sends the game event itself. */
    public static net.minecraft.world.InteractionResult interactWithChestVehicle(net.minecraft.world.entity.vehicle.ContainerEntity vehicle,
            java.util.function.BiConsumer<?, ?> gameEvent, net.minecraft.world.entity.player.Player player) {
        return vehicle.interactWithContainerVehicle(player);
    }

    /** 1.19.2 {@code RenderSystem.glBindBuffer(target, bufferId)} with the id from a supplier. */
    public static void glBindBuffer(int target, java.util.function.IntSupplier buffer) {
        com.mojang.blaze3d.systems.RenderSystem.glBindBuffer(target, buffer.getAsInt());
    }

    /** To 1.20.1 {@code RenderSystem.glBindVertexArray(id)} took the id from a supplier. */
    public static void glBindVertexArray(java.util.function.Supplier<Integer> array) {
        com.mojang.blaze3d.systems.RenderSystem.glBindVertexArray(array.get());
    }

    /** To 1.20.1 {@code clientChunkCache.drop(x, z)}: 1.21.1 takes the position as one object. */
    public static void dropChunk(net.minecraft.client.multiplayer.ClientChunkCache chunks, int x, int z) {
        chunks.drop(new net.minecraft.world.level.ChunkPos(x, z));
    }

    /** 1.19.2 {@code combatTracker.getMob()}: the entity the tracker belongs to. */
    public static net.minecraft.world.entity.LivingEntity combatTrackerMob(net.minecraft.world.damagesource.CombatTracker tracker) {
        return tracker.mob;
    }

    /** 1.19.2 {@code Mth.clamp(byte, byte, byte)}. */
    public static byte clamp(byte value, byte min, byte max) {
        return value < min ? min : value > max ? max : value;
    }

    /** 1.19.2 {@code Fallable.getHurtsEntitySelector()}: what a falling block hurts (living, not spectating), as 1.21.1's FallingBlockEntity asks. */
    public static java.util.function.Predicate<net.minecraft.world.entity.Entity> fallableHurtsEntitySelector(Object fallable) {
        return net.minecraft.world.entity.EntitySelector.NO_SPECTATORS.and(net.minecraft.world.entity.EntitySelector.LIVING_ENTITY_STILL_ALIVE);
    }

    /** 1.19.2 {@code new ClientboundRespawnPacket(dimensionType, dimension, seed, mode, previousMode, debug, flat, keepAllPlayerData, deathPos)}. */
    public static net.minecraft.network.protocol.game.ClientboundRespawnPacket respawnPacket(ResourceKey<net.minecraft.world.level.dimension.DimensionType> type,
            ResourceKey<net.minecraft.world.level.Level> dimension, long seed, net.minecraft.world.level.GameType mode, net.minecraft.world.level.GameType previous,
            boolean debug, boolean flat, boolean keepAll, java.util.Optional<net.minecraft.core.GlobalPos> deathPos) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.RemovedCalls1201.respawnPacket(type, dimension, seed, mode, previous, debug, flat,
                keepAll ? net.minecraft.network.protocol.game.ClientboundRespawnPacket.KEEP_ALL_DATA : 0, deathPos, 0);
    }

    // ---- batch B: visible members of the ATM8 link survey

    /** 1.19.2 {@code LocateCommand.showLocateResult(...)} without the search time 1.19.4 added; 1.21.1 only logs that time. */
    public static int locateResult(net.minecraft.commands.CommandSourceStack source,
            net.minecraft.commands.arguments.ResourceOrTagKeyArgument.Result<?> result, BlockPos from,
            Pair<BlockPos, ? extends Holder<?>> found, String key, boolean absoluteY) {
        return net.minecraft.server.commands.LocateCommand.showLocateResult(source, result, from, found, key, absoluteY, java.time.Duration.ZERO);
    }

    /**
     * 1.19.2 {@code Mob.canCutCorner(type)} (1.20 moved it to PathNavigation): not through fire, other danger or a walkable door. 1.19.2 also named
     * DANGER_CACTUS, which 1.20 folded into DANGER_OTHER, so the rule is the same. Kept as the rule itself, not a call on the mob's navigation, which
     * may be the very mod class asking.
     */
    public static boolean canCutCorner(net.minecraft.world.entity.Mob mob, net.minecraft.world.level.pathfinder.PathType type) {
        return type != net.minecraft.world.level.pathfinder.PathType.DANGER_FIRE && type != net.minecraft.world.level.pathfinder.PathType.DANGER_OTHER
                && type != net.minecraft.world.level.pathfinder.PathType.WALKABLE_DOOR;
    }

    /** 1.19.2 {@code SingleItemRecipeBuilder.stonecutting(ingredient, result)}: 1.19.4 added the recipe book category; stone cutting is building blocks. */
    public static net.minecraft.data.recipes.SingleItemRecipeBuilder stonecutting(net.minecraft.world.item.crafting.Ingredient ingredient,
            net.minecraft.world.level.ItemLike result) {
        return net.minecraft.data.recipes.SingleItemRecipeBuilder.stonecutting(ingredient, net.minecraft.data.recipes.RecipeCategory.BUILDING_BLOCKS, result);
    }

    /** 1.19.2 {@code SignBlockEntity.messages}: the sign's one side, now its front text (unfiltered). */
    public static net.minecraft.network.chat.Component[] signMessages(net.minecraft.world.level.block.entity.SignBlockEntity sign) {
        return sign.getFrontText().getMessages(false);
    }

    /** 1.19.2 {@code DoorBlock.playSound(level, pos, open)}: the door type's open or close sound, as 1.21.1's private method plays it, with no source. */
    public static void doorSound(net.minecraft.world.level.block.DoorBlock door, net.minecraft.world.level.Level level, BlockPos pos, boolean open) {
        level.playSound(null, pos, open ? door.type().doorOpen() : door.type().doorClose(), SoundSource.BLOCKS, 1.0F,
                level.getRandom().nextFloat() * 0.1F + 0.9F);
    }

    /**
     * 1.19.2 {@code new PackSelectionScreen(lastScreen, repository, output, dir, title)}: 1.21.1 takes a Path and no last screen, and its onClose only
     * commits; 1.19.2's onClose committed (the output) and then went back to the last screen, so the output does both.
     */
    public static net.minecraft.client.gui.screens.packs.PackSelectionScreen packScreen(net.minecraft.client.gui.screens.Screen last,
            net.minecraft.server.packs.repository.PackRepository repository,
            java.util.function.Consumer<net.minecraft.server.packs.repository.PackRepository> output, File dir, net.minecraft.network.chat.Component title) {
        return new net.minecraft.client.gui.screens.packs.PackSelectionScreen(repository, r -> {
            output.accept(r);
            Minecraft.getInstance().setScreen(last);
        }, dir.toPath(), title);
    }

    /**
     * 1.19.2 {@code RecipeHolder.awardUsedRecipes(player)} (the interface is RecipeCraftingHolder now): 1.21.1 also passes the items crafted from, for the
     * crafting trigger; a holder that is a container gives its own items.
     */
    public static void awardUsedRecipes(net.minecraft.world.inventory.RecipeCraftingHolder holder, net.minecraft.world.entity.player.Player player) {
        holder.awardUsedRecipes(player, containerItems(holder));
    }

    /** The items of a recipe holder that is a container (none for a crafting result, which holds only what was made, or for any other holder), which 1.21.1's {@code awardUsedRecipes} hands to the crafting trigger. */
    public static List<net.minecraft.world.item.ItemStack> containerItems(net.minecraft.world.inventory.RecipeCraftingHolder holder) {
        List<net.minecraft.world.item.ItemStack> items = new java.util.ArrayList<>();
        if (holder instanceof net.minecraft.world.Container c && !(holder instanceof net.minecraft.world.inventory.ResultContainer)) for (int i = 0; i < c.getContainerSize(); i++) items.add(c.getItem(i));
        return items;
    }

    /** The flag of a {@code ServerPlaceRecipe.clearGrid(boolean)} override, which 1.21.1 calls without one: see {@link LegacyGridClear}. */
    public static boolean clearedForGhost(Object placer) {
        return placer instanceof LegacyGridClear clear && clear.legacyconnector$clearedForGhost();
    }

    // ---- batch C: overrides and helper calls whose 1.19.2 form 1.21.1 changed

    /** 1.19.2 {@code DiodeBlock.getAlternateSignalAt(level, pos, side)}: a side input's power, as 1.21.1's {@code SignalGetter.getControlInputSignal} reads it. */
    public static int alternateSignalAt(net.minecraft.world.level.block.DiodeBlock diode, net.minecraft.world.level.LevelReader level, BlockPos pos,
            Direction side) {
        return level instanceof net.minecraft.world.level.SignalGetter signals ? signals.getControlInputSignal(pos, side, false) : 0;
    }

    /** 1.19.2 {@code RecipeBookMenu.handlePlacement(placeAll, recipe, player)}: 1.20.2 takes the recipe's holder (looked up by the recipe). */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static void handlePlacement(net.minecraft.world.inventory.RecipeBookMenu menu, boolean placeAll, net.minecraft.world.item.crafting.Recipe recipe,
            ServerPlayer player) {
        menu.handlePlacement(placeAll, holderOf(recipe, player.server.getRecipeManager()), player);
    }

    /** 1.19.2 {@code RecipeBook.add(recipe)}: 1.20.2 takes the recipe's holder (looked up by the recipe). */
    public static void recipeBookAdd(net.minecraft.stats.RecipeBook book, net.minecraft.world.item.crafting.Recipe<?> recipe) {
        book.add(holderOf(recipe, recipeManager()));
    }

    /** The recipe manager of the running game: the server's, else (a client on a remote server) the client level's. */
    private static net.minecraft.world.item.crafting.RecipeManager recipeManager() {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) return server.getRecipeManager();
        if (net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) return ClientRecipes.manager();
        return null;
    }

    /** Client-only part of {@link #recipeManager}, in its own class so a dedicated server never loads the client classes. */
    private static final class ClientRecipes {
        static net.minecraft.world.item.crafting.RecipeManager manager() {
            var level = Minecraft.getInstance().level;
            return level == null ? null : level.getRecipeManager();
        }
    }

    /** The holder the manager keeps for {@code recipe}, else one under the recipe's own id, by which a recipe book knows it. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    static net.minecraft.world.item.crafting.RecipeHolder<?> holderOf(net.minecraft.world.item.crafting.Recipe<?> recipe,
            net.minecraft.world.item.crafting.RecipeManager manager) {
        if (manager != null) for (var h : manager.getRecipes()) if (h.value() == recipe) return h;
        ResourceLocation id = org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeCompat.getId(recipe);
        return new net.minecraft.world.item.crafting.RecipeHolder(id != null ? id : ResourceLocation.fromNamespaceAndPath("legacyconnector", "unlisted_recipe"), recipe);
    }

    /** Per class: a mod block's own {@code getFallDamageSource()}. */
    private static final ClassValue<java.util.Optional<java.lang.invoke.MethodHandle>> OWN_FALL_DAMAGE = new ClassValue<>() {
        @Override
        protected java.util.Optional<java.lang.invoke.MethodHandle> computeValue(Class<?> type) {
            var own = org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201.nearest(type,
                    org.kylebeep.legacyconnector.v1_20_1.migrate.OwnMethods1201::belowTheGame, "getFallDamageSource",
                    net.minecraft.world.damagesource.DamageSource.class);
            return own == null ? java.util.Optional.empty() : java.util.Optional.of(own.handle());
        }
    };

    /** 1.19.2 {@code fallable.getFallDamageSource()}: the block's own answer, else the default ({@link #superFallDamageSource}). */
    public static net.minecraft.world.damagesource.DamageSource fallDamageSource(net.minecraft.world.level.block.Fallable fallable) {
        java.lang.invoke.MethodHandle own = OWN_FALL_DAMAGE.get(fallable.getClass()).orElse(null);
        if (own == null) return superFallDamageSource(fallable);
        try {
            return (net.minecraft.world.damagesource.DamageSource) own.invoke(fallable);
        } catch (RuntimeException | Error e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException(t);
        }
    }

    /** The reader 1.19.2's {@code DiodeBlock} methods took: the level behind 1.21.1's signal getter. */
    public static net.minecraft.world.level.LevelReader reader(net.minecraft.world.level.SignalGetter signals) {
        return (net.minecraft.world.level.LevelReader) signals;
    }

    public static net.minecraft.world.level.SignalGetter signals(net.minecraft.world.level.LevelReader reader) {
        return (net.minecraft.world.level.SignalGetter) reader;
    }

    /** The level {@code FlowingFluid.getNewLiquid} takes since 1.19.3; 1.19.2 passed the ticked level as a reader. */
    public static net.minecraft.world.level.Level level(net.minecraft.world.level.LevelReader reader) {
        return (net.minecraft.world.level.Level) reader;
    }

    /**
     * 1.19.2's own {@code getFallDamageSource()} (1.19.4 passes the falling entity), as a source with no entity: an anvil's, a stalactite's
     * ({@code PointedDripstoneBlock}), else {@code Fallable}'s falling block. No mod's method is above the caller, so the game's class decides.
     */
    public static net.minecraft.world.damagesource.DamageSource superFallDamageSource(net.minecraft.world.level.block.Fallable fallable) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        var sources = server.overworld().damageSources();
        if (fallable instanceof net.minecraft.world.level.block.AnvilBlock) return sources.anvil(null);
        if (fallable instanceof net.minecraft.world.level.block.PointedDripstoneBlock) return sources.fallingStalactite(null);
        return sources.fallingBlock(null);
    }

    /** 1.19.2 {@code GameEvent.is(tag)}: the event's registry holder in the tag. */
    public static boolean gameEventIs(net.minecraft.world.level.gameevent.GameEvent event,
            net.minecraft.tags.TagKey<net.minecraft.world.level.gameevent.GameEvent> tag) {
        return net.minecraft.core.registries.BuiltInRegistries.GAME_EVENT.wrapAsHolder(event).is(tag);
    }

    /** 1.19.2 {@code FlowingFluid.spreadToSides(level, pos, fluid, state)}: 1.20 takes a Level (the tick's level is one). */
    public static void spreadToSides(net.minecraft.world.level.material.FlowingFluid fluid, net.minecraft.world.level.LevelAccessor level, BlockPos pos,
            net.minecraft.world.level.material.FluidState state, net.minecraft.world.level.block.state.BlockState block) {
        if (level instanceof net.minecraft.world.level.Level l)
            ((org.kylebeep.legacyconnector.mixin.FlowingFluidSpreadInvoker1192) fluid).legacyconnector$spreadToSides(l, pos, state, block);
    }

    /**
     * 1.19.2 {@code TreeFeature.doPlace(..., foliageSetter, config)}: the foliage setter was a {@code BiConsumer}; 1.20 made it a FoliageSetter that also
     * answers whether a position was set, which the placers ask of the positions this setter set (as 1.21.1's own setter tracks them).
     */
    public static boolean treeDoPlace(net.minecraft.world.level.levelgen.feature.TreeFeature feature, net.minecraft.world.level.WorldGenLevel level,
            RandomSource random, BlockPos pos,
            java.util.function.BiConsumer<BlockPos, net.minecraft.world.level.block.state.BlockState> roots,
            java.util.function.BiConsumer<BlockPos, net.minecraft.world.level.block.state.BlockState> trunk,
            java.util.function.BiConsumer<BlockPos, net.minecraft.world.level.block.state.BlockState> foliage,
            net.minecraft.world.level.levelgen.feature.configurations.TreeConfiguration config) {
        Set<BlockPos> set = new java.util.HashSet<>();
        net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer.FoliageSetter setter =
                new net.minecraft.world.level.levelgen.feature.foliageplacers.FoliagePlacer.FoliageSetter() {
            @Override
            public void set(BlockPos p, net.minecraft.world.level.block.state.BlockState state) {
                set.add(p.immutable());
                foliage.accept(p, state);
            }

            @Override
            public boolean isSet(BlockPos p) {
                return set.contains(p);
            }
        };
        return ((org.kylebeep.legacyconnector.mixin.TreeFeatureDoPlaceInvoker1192) feature).legacyconnector$doPlace(level, random, pos, roots, trunk, setter, config);
    }

    /**
     * 1.19.2's {@code ServerLevel} constructor had no random sequences (1.20 added them). A level a mod makes is never the overworld, so it gets the
     * overworld's, as MinecraftServer.createLevels hands them to every other level; null (the level keeps its own) only before the overworld exists.
     */
    public static net.minecraft.world.RandomSequences randomSequencesOf(net.minecraft.server.MinecraftServer server) {
        net.minecraft.server.level.ServerLevel overworld = server == null ? null : server.overworld();
        return overworld == null ? null : overworld.getRandomSequences();
    }

    // ---- batch E: fields and calls of blocks, world generation and trades whose 1.19.2 form 1.21.1 changed

    /**
     * 1.19.2/1.20.1 {@code plate.sensitivity}: 1.20 moved it to the plate's block set type (stone plates react to mobs, others to every entity);
     * null for a 1.19.2 plate made without one (Blocks1192.NO_SENSITIVITY).
     */
    public static org.kylebeep.legacyconnector.v1_20_1.migrate.LegacySensitivity plateSensitivity(net.minecraft.world.level.block.PressurePlateBlock plate) {
        if (plate.type == Blocks1192.NO_SENSITIVITY) return null;
        return plate.type.pressurePlateSensitivity() == net.minecraft.world.level.block.state.properties.BlockSetType.PressurePlateSensitivity.MOBS
                ? org.kylebeep.legacyconnector.v1_20_1.migrate.LegacySensitivity.MOBS
                : org.kylebeep.legacyconnector.v1_20_1.migrate.LegacySensitivity.EVERYTHING;
    }

    /** 1.19.2 {@code properties.materialColor} (1.20: {@code mapColor}, the same function of the state). */
    public static java.util.function.Function<net.minecraft.world.level.block.state.BlockState, net.minecraft.world.level.material.MapColor> propertiesMapColor(
            net.minecraft.world.level.block.state.BlockBehaviour.Properties properties) {
        return properties.mapColor;
    }

    public static void setPropertiesMapColor(net.minecraft.world.level.block.state.BlockBehaviour.Properties properties,
            java.util.function.Function<net.minecraft.world.level.block.state.BlockState, net.minecraft.world.level.material.MapColor> color) {
        properties.mapColor = color;
    }

    /** 1.19.2 {@code state.materialColor} (1.20: {@code mapColor}, the state's own color before the block's getMapColor hook). */
    public static net.minecraft.world.level.material.MapColor stateMapColor(net.minecraft.world.level.block.state.BlockState state) {
        return state.mapColor;
    }

    public static void setStateMapColor(net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.material.MapColor color) {
        state.mapColor = color;
    }

    /**
     * 1.19.2 {@code generator.getPlacementsForStructure(structure, randomState)}: 1.19.3 moved the placements to the level's
     * {@code ChunkGeneratorStructureState}; the one of the server level running this generator (with this random state) answers.
     */
    public static java.util.List<net.minecraft.world.level.levelgen.structure.placement.StructurePlacement> placementsForStructure(
            net.minecraft.world.level.chunk.ChunkGenerator generator,
            net.minecraft.core.Holder<net.minecraft.world.level.levelgen.structure.Structure> structure,
            net.minecraft.world.level.levelgen.RandomState randomState) {
        net.minecraft.server.level.ServerChunkCache source = chunkSourceOf(generator, randomState);
        return source == null ? java.util.List.of() : source.getGeneratorState().getPlacementsForStructure(structure);
    }

    /** 1.19.2 {@code randomState.legacyLevelSeed()}: the seed of the level it was made for (every level of a server shares the world seed). */
    public static long legacyLevelSeed(net.minecraft.world.level.levelgen.RandomState randomState) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return 0L;
        for (ServerLevel level : server.getAllLevels()) if (level.getChunkSource().randomState() == randomState) return level.getSeed();
        return server.overworld().getSeed();
    }

    /** 1.19.2's private {@code ChunkGenerator.placementsForStructure}: the structures the generator's level places, with their placements (a copy). */
    public static java.util.Map<net.minecraft.world.level.levelgen.structure.Structure, java.util.List<net.minecraft.world.level.levelgen.structure.placement.StructurePlacement>>
            placementsByStructure(net.minecraft.world.level.chunk.ChunkGenerator generator) {
        net.minecraft.server.level.ServerChunkCache source = chunkSourceOf(generator, null);
        if (source == null) return java.util.Map.of();
        source.getGeneratorState().ensureStructuresGenerated();
        return new java.util.HashMap<>(source.getGeneratorState().placementsForStructure);
    }

    /** 1.19.2's private {@code FolderRepositorySource.folder}, a {@code File} there. */
    public static File packFolder(net.minecraft.server.packs.repository.FolderRepositorySource source) {
        return source.folder.toFile();
    }

    private static net.minecraft.server.level.ServerChunkCache chunkSourceOf(net.minecraft.world.level.chunk.ChunkGenerator generator,
            net.minecraft.world.level.levelgen.RandomState randomState) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null) return null;
        net.minecraft.server.level.ServerChunkCache any = null;
        for (ServerLevel level : server.getAllLevels()) {
            net.minecraft.server.level.ServerChunkCache source = level.getChunkSource();
            if (source.getGenerator() != generator) continue;
            if (randomState == null || source.randomState() == randomState) return source;
            if (any == null) any = source;
        }
        return any;
    }

    /** {@code TextureAtlasSprite.isTransparent(frame, x, y)} (1.19.3 moved the pixels to {@code SpriteContents}): the same pixel test. */
    public static boolean spriteTransparent(net.minecraft.client.renderer.texture.TextureAtlasSprite sprite, int frame, int x, int y) {
        return sprite.contents().isTransparent(frame, x, y);
    }

    /** {@code LocalPlayer.isRidingJumpable()} (1.19.4: {@code jumpableVehicle()}): whether the player rides a vehicle it can make jump. */
    public static boolean ridingJumpable(net.minecraft.client.player.LocalPlayer player) {
        return player.jumpableVehicle() != null;
    }

    /**
     * {@code serverStatus.setDescription(text)} on the running server's status (1.19.4 made the status a record the server rebuilds from its MOTD):
     * the server's MOTD becomes the text (its plain string; formatting codes in it still show) and the status is rebuilt. A status that is not the
     * running server's is a copy nobody sends, as before.
     */
    public static void statusDescription(net.minecraft.network.protocol.status.ServerStatus status, net.minecraft.network.chat.Component description) {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || description == null || server.getStatus() != status) return;
        server.setMotd(description.getString());
        server.invalidateStatus();
    }

    /** {@code StructureTemplate.processBlockInfos(level, ...)} with a plain level accessor (since 1.19.3 a server one): the level, which is one. */
    public static net.minecraft.world.level.ServerLevelAccessor serverAccessor(net.minecraft.world.level.LevelAccessor level) {
        return (net.minecraft.world.level.ServerLevelAccessor) level;
    }

    /** 1.16-1.19.2 {@code Quaternion}'s fields i, j, k, r: JOML's x, y, z, w. */
    public static float quaternionI(org.joml.Quaternionf q) { return q.x; }
    public static float quaternionJ(org.joml.Quaternionf q) { return q.y; }
    public static float quaternionK(org.joml.Quaternionf q) { return q.z; }
    public static float quaternionR(org.joml.Quaternionf q) { return q.w; }
    public static void setQuaternionI(org.joml.Quaternionf q, float v) { q.x = v; }
    public static void setQuaternionJ(org.joml.Quaternionf q, float v) { q.y = v; }
    public static void setQuaternionK(org.joml.Quaternionf q, float v) { q.z = v; }
    public static void setQuaternionR(org.joml.Quaternionf q, float v) { q.w = v; }

    /** {@code EditBox.renderHighlight(x1, y1, x2, y2)} (1.16-1.19.2 drew it without a matrix argument): drawn with the frame's graphics. */
    public static void editBoxHighlight(net.minecraft.client.gui.components.EditBox box, int x1, int y1, int x2, int y2) {
        box.renderHighlight(Gui1192.frameGraphics(), x1, y1, x2, y2);
    }

    /** 1.19.2 {@code SingleItemRecipeBuilder.stonecutting(ingredient, result, count)}. */
    public static net.minecraft.data.recipes.SingleItemRecipeBuilder stonecutting(net.minecraft.world.item.crafting.Ingredient ingredient,
            net.minecraft.world.level.ItemLike result, int count) {
        return net.minecraft.data.recipes.SingleItemRecipeBuilder.stonecutting(ingredient, net.minecraft.data.recipes.RecipeCategory.BUILDING_BLOCKS, result, count);
    }
}
