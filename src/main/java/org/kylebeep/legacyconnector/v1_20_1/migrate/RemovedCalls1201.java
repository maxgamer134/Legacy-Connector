package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.world.level.material.FlowingFluid;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.item.Equipable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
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

    /** {@code EntityEquipmentPredicate.ANY} (up to 1.20.4): a predicate that asks nothing of any slot. */
    public static net.minecraft.advancements.critereon.EntityEquipmentPredicate anyEquipment() {
        return net.minecraft.advancements.critereon.EntityEquipmentPredicate.Builder.equipment().build();
    }

    // ---- maps ----------------------------------------------------------------------------------------------------------------------------------

    /** {@code ClientboundMapItemDataPacket.getMapId()I}: the map id became a record. */
    public static int getMapId(ClientboundMapItemDataPacket packet) {
        return packet.mapId().id();
    }

    /** 1.20.1's {@code ClientboundMapItemDataPacket.mapId} field (an int): the record's map id. */
    public static int mapPacketId(ClientboundMapItemDataPacket packet) {
        return packet.mapId().id();
    }

    /** 1.20.1's {@code decorations} field: null when the packet carries none, as before. */
    public static java.util.List<net.minecraft.world.level.saveddata.maps.MapDecoration> mapPacketDecorations(ClientboundMapItemDataPacket packet) {
        return packet.decorations().orElse(null);
    }

    /** 1.20.1's {@code colorPatch} field: null when the packet carries none, as before. */
    public static MapItemSavedData.MapPatch mapPacketColorPatch(ClientboundMapItemDataPacket packet) {
        return packet.colorPatch().orElse(null);
    }

    /** A write of one of those fields (final in 1.20.1 too): the record keeps its components. */
    public static void mapPacketFieldSet(ClientboundMapItemDataPacket packet, Object value) {
    }

    public static void mapPacketIdSet(ClientboundMapItemDataPacket packet, int value) {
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

    /** {@code HoverEvent.Action.getByName(String)}: the action whose serialized name it is, or null. */
    public static net.minecraft.network.chat.HoverEvent.Action<?> hoverActionByName(String name) {
        for (var a : java.util.List.of(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, net.minecraft.network.chat.HoverEvent.Action.SHOW_ITEM,
                net.minecraft.network.chat.HoverEvent.Action.SHOW_ENTITY)) if (a.getSerializedName().equals(name)) return a;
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

    /** The boolean {@code FishingHookPredicate.inOpenWater}, which was false in {@code ANY}. */
    public static boolean inOpenWater(net.minecraft.advancements.critereon.FishingHookPredicate predicate) {
        return predicate.inOpenWater().orElse(false);
    }

    /** {@code AbstractHorse.isWearingArmor()Z}: horse armor is body armor. */
    public static boolean isWearingArmor(AbstractHorse horse) {
        return horse.isWearingBodyArmor();
    }

    /** {@code Horse.equipArmor(player, stack)}: the horse puts one of the stack on, and a player who is not in creative mode loses it. */
    public static void equipHorseArmor(AbstractHorse horse, net.minecraft.world.entity.player.Player player, net.minecraft.world.item.ItemStack stack) {
        horse.equipBodyArmor(player, stack);
    }

    /** {@code PacketListener.shouldPropagateHandlingExceptions()}: true but for the server's game listener, which logs a packet's failure and goes on. */
    public static boolean propagatesHandlingExceptions(net.minecraft.network.PacketListener listener) {
        return !(listener instanceof net.minecraft.network.protocol.game.ServerGamePacketListener);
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
        return org.kylebeep.legacyconnector.core.OldTradeCosts.tagHeld(stack);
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

    /** {@code IForgeEntity.canUpdate()Z}: whether the entity is ticked, see {@link EntityTickSwitch1201}. */
    public static boolean canUpdate(Entity entity) {
        return EntityTickSwitch1201.get(entity);
    }

    /** {@code IForgeEntity.canUpdate(boolean)}: switches the entity's ticking, see {@link EntityTickSwitch1201}. */
    public static void canUpdate(Entity entity, boolean value) {
        EntityTickSwitch1201.set(entity, value);
    }

    private static volatile java.lang.reflect.Field nextTickTimeNanos;

    private static java.lang.reflect.Field nextTickField() throws ReflectiveOperationException {
        java.lang.reflect.Field f = nextTickTimeNanos;
        if (f == null) {
            f = net.minecraft.server.MinecraftServer.class.getDeclaredField("nextTickTimeNanos");
            f.setAccessible(true);
            nextTickTimeNanos = f;
        }
        return f;
    }

    /**
     * {@code MinecraftServer.nextTickTime} (milliseconds of {@code Util.getMillis()} until 1.20.3; {@code nextTickTimeNanos} of {@code Util.getNanos()}
     * since, the same clock): a mod doing long work in a tick reads it and sets it to now so the server does not try to catch up.
     */
    public static long nextTickTime(net.minecraft.server.MinecraftServer server) {
        try {
            return nextTickField().getLong(server) / 1_000_000L;
        } catch (ReflectiveOperationException e) {
            return net.minecraft.Util.getMillis();
        }
    }

    public static void setNextTickTime(net.minecraft.server.MinecraftServer server, long millis) {
        try {
            nextTickField().setLong(server, millis * 1_000_000L);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("MinecraftServer.nextTickTimeNanos", e);
        }
    }

    /**
     * {@code SynchedEntityData.itemsById} (1.20.1: the entity's data items by id in a map; 1.20.5: an array): the same item objects by id. A mod that
     * walks them (marks them clean, collects their values) works on the entity's own items.
     */
    public static it.unimi.dsi.fastutil.ints.Int2ObjectMap<net.minecraft.network.syncher.SynchedEntityData.DataItem<?>> entityDataItems(
            net.minecraft.network.syncher.SynchedEntityData data) {
        net.minecraft.network.syncher.SynchedEntityData.DataItem<?>[] items = data.itemsById;
        it.unimi.dsi.fastutil.ints.Int2ObjectMap<net.minecraft.network.syncher.SynchedEntityData.DataItem<?>> byId =
                new it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap<>(items.length);
        for (int i = 0; i < items.length; i++) if (items[i] != null) byId.put(i, items[i]);
        return byId;
    }

    /**
     * {@code SynchedEntityData.lock} (1.20.1 guarded the items with a read/write lock; 1.20.5 dropped it: entity data is used on its level's thread):
     * one shared lock that never blocks, so a mod's lock and unlock pair up as before.
     */
    public static java.util.concurrent.locks.ReadWriteLock entityDataLock(net.minecraft.network.syncher.SynchedEntityData data) {
        return NO_LOCK;
    }

    private static final java.util.concurrent.locks.Lock FREE = new java.util.concurrent.locks.Lock() {
        @Override public void lock() {}
        @Override public void lockInterruptibly() {}
        @Override public boolean tryLock() { return true; }
        @Override public boolean tryLock(long time, java.util.concurrent.TimeUnit unit) { return true; }
        @Override public void unlock() {}
        @Override public java.util.concurrent.locks.Condition newCondition() { throw new UnsupportedOperationException("entity data has no lock since 1.20.5"); }
    };

    private static final java.util.concurrent.locks.ReadWriteLock NO_LOCK = new java.util.concurrent.locks.ReadWriteLock() {
        @Override public java.util.concurrent.locks.Lock readLock() { return FREE; }
        @Override public java.util.concurrent.locks.Lock writeLock() { return FREE; }
    };

    private static volatile com.google.common.util.concurrent.ListeningExecutorService downloadExecutor;

    /**
     * {@code HttpUtil.DOWNLOAD_EXECUTOR} (1.20.1: the pool resource pack downloads ran on; 1.20.3 moved downloads to their own queue): a listening view
     * of the game's non-critical I/O pool, which runs the same kind of work.
     */
    public static com.google.common.util.concurrent.ListeningExecutorService downloadExecutor() {
        com.google.common.util.concurrent.ListeningExecutorService e = downloadExecutor;
        if (e == null) {
            synchronized (RemovedCalls1201.class) {
                if (downloadExecutor == null) downloadExecutor = com.google.common.util.concurrent.MoreExecutors.listeningDecorator(net.minecraft.Util.nonCriticalIoPool());
                e = downloadExecutor;
            }
        }
        return e;
    }

    /** {@code Potions.EMPTY_ID} (Forge 1.20.1: the key of the empty potion, which 1.21 dropped): the same key, {@code minecraft:empty}. */
    public static net.minecraft.resources.ResourceKey<net.minecraft.world.item.alchemy.Potion> emptyPotionId() {
        return net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.POTION,
                net.minecraft.resources.ResourceLocation.withDefaultNamespace("empty"));
    }

    private static final java.util.Set<Object> DATA_FIX_TYPES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * {@code SharedConstants.DATA_FIX_TYPES_TO_OPTIMIZE} (1.20.1: the data fixer types the game optimised ahead of time; gone since 1.20.5, fixers
     * build on use): an empty set mods may add to, read by nothing.
     */
    public static java.util.Set<Object> dataFixTypesToOptimize() {
        return DATA_FIX_TYPES;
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

    /** {@code ItemStackLinkedSet.hashStackAndTag(stack)}: the hash of the item and its data, 1.21.1's components standing for the tag (0 for null). */
    public static int hashStackAndTag(@javax.annotation.Nullable net.minecraft.world.item.ItemStack stack) {
        return net.minecraft.world.item.ItemStack.hashItemAndComponents(stack);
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
                explosions.add(new net.minecraft.world.item.component.FireworkExplosion(DroppedMembers1201.fireworkShape(e),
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

    /** {@code new ClientboundAddEntityPacket(buf)}: read with the packet's codec. */
    public static net.minecraft.network.protocol.game.ClientboundAddEntityPacket addEntityPacket(net.minecraft.network.FriendlyByteBuf buf) {
        return net.minecraft.network.protocol.game.ClientboundAddEntityPacket.STREAM_CODEC.decode(MigrateContext.registryBuf(buf));
    }

    /** {@code ClientboundAddEntityPacket.write(buf)}: written with the packet's codec. */
    public static void write(net.minecraft.network.protocol.game.ClientboundAddEntityPacket packet, net.minecraft.network.FriendlyByteBuf buf) {
        net.minecraft.network.protocol.game.ClientboundAddEntityPacket.STREAM_CODEC.encode(MigrateContext.registryBuf(buf), packet);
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
        return LiveFluidTag.getChildTag(stack, key);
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

    /** {@code WorldGenRegion.lastPos} (1.20.1 field): the highest chunk of the region's cache. */
    public static net.minecraft.world.level.ChunkPos worldGenLastPos(net.minecraft.server.level.WorldGenRegion region) {
        return new net.minecraft.world.level.ChunkPos(region.cache.minX + region.cache.sizeX - 1, region.cache.minZ + region.cache.sizeZ - 1);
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
        if (ApplicableWithSource.THERE) return new MobEffectEvent.Applicable(entity, instance, (Entity) null);
        try {
            return MobEffectEvent.Applicable.class.getConstructor(LivingEntity.class, MobEffectInstance.class).newInstance(entity, instance);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }

    /** Later NeoForge 21.1 builds give the event the effect's source; the earlier ones have only the 1.20.1 shape. */
    private static final class ApplicableWithSource { // asked on first use: this helper's own initialiser must not load game classes
        static final boolean THERE = org.kylebeep.legacyconnector.core.HostHas.method(net.neoforged.neoforge.common.CommonHooks.class,
                "canMobEffectBeApplied", LivingEntity.class, MobEffectInstance.class, Entity.class);
    }

    /** The level of an entity, as an argument of a 1.21.1 constructor that takes it beside the entity ({@code new EntityMobGriefingEvent(entity)}). */
    public static net.minecraft.world.level.Level levelOf(net.minecraft.world.entity.Entity entity) {
        return entity.level();
    }
    /** 1.20.1's {@code AdvancementRewards.getRecipes()}: the recipe ids as an array; 1.21.1 keeps them as a list ({@code recipes()}). */
    public static net.minecraft.resources.ResourceLocation[] advancementRecipes(net.minecraft.advancements.AdvancementRewards rewards) {
        return rewards.recipes().toArray(new net.minecraft.resources.ResourceLocation[0]);
    }

    /**
     * 1.20.1's {@code PlayerList.respawn(player, keepEverything)}. Vanilla passed {@code true} only for the return from the End (the player changes
     * dimension and keeps everything) and {@code false} after death; 1.21.1 adds that as the removal reason, and its own two callers pair the flag with
     * {@code CHANGED_DIMENSION} and {@code KILLED} the same way.
     */
    public static ServerPlayer respawn(net.minecraft.server.players.PlayerList list, ServerPlayer player, boolean keepEverything) {
        return list.respawn(player, keepEverything, keepEverything ? Entity.RemovalReason.CHANGED_DIMENSION : Entity.RemovalReason.KILLED);
    }

    /**
     * 1.20.1's {@code CommandSourceStack.withCallback(ResultConsumer)}: 1.21.1 reports a command's result through a {@code CommandResultCallback}
     * (success, result) instead. The consumer gets the context of the command that ran, as in 1.20.1: 1.21.1's {@code ExecuteCommand} still hands it to
     * {@code ExecutionCommandSource.resultConsumer()}, which calls the callback, and {@link #withCommandContext} keeps it for the call. Where 1.21.1
     * fires the callback without a parsed command (a fork that failed before it ran, a function's return), the context holds only the source stack.
     */
    public static net.minecraft.commands.CommandSourceStack withCallback(net.minecraft.commands.CommandSourceStack stack,
            com.mojang.brigadier.ResultConsumer<net.minecraft.commands.CommandSourceStack> consumer) {
        if (consumer == null) return stack.withCallback(net.minecraft.commands.CommandResultCallback.EMPTY);
        // the source the consumer sees is the stack it was set on (1.20.1 handed it the context of the command run with this stack)
        java.util.concurrent.atomic.AtomicReference<net.minecraft.commands.CommandSourceStack> self = new java.util.concurrent.atomic.AtomicReference<>(stack);
        net.minecraft.commands.CommandSourceStack withIt = stack.withCallback((success, result) -> {
            com.mojang.brigadier.context.CommandContext<?> ran = RUNNING_COMMAND.get();
            @SuppressWarnings("unchecked")
            com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> ctx = ran != null && ran.getSource() instanceof net.minecraft.commands.CommandSourceStack
                    ? (com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack>) ran : sourceContext(self.get());
            consumer.onCommandComplete(ctx, success, result);
        });
        self.set(withIt);
        return withIt;
    }

    /** The context of the command whose result is being reported right now (set only while 1.21.1's result consumer runs). */
    private static final ThreadLocal<com.mojang.brigadier.context.CommandContext<?>> RUNNING_COMMAND = new ThreadLocal<>();

    /**
     * Wraps 1.21.1's command result consumer ({@code ExecutionCommandSource.resultConsumer()}, which passes the result on to the source's callback) so
     * a legacy consumer set through {@link #withCallback} sees the parsed context of the command, as 1.20.1's dispatcher handed it over.
     */
    public static <S> com.mojang.brigadier.ResultConsumer<S> withCommandContext(com.mojang.brigadier.ResultConsumer<S> original) {
        return (ctx, success, result) -> {
            com.mojang.brigadier.context.CommandContext<?> outer = RUNNING_COMMAND.get();
            RUNNING_COMMAND.set(ctx);
            try {
                original.onCommandComplete(ctx, success, result);
            } finally {
                if (outer == null) RUNNING_COMMAND.remove();
                else RUNNING_COMMAND.set(outer);
            }
        };
    }

    /** A command context holding only its source (no input, arguments or nodes). */
    static <S> com.mojang.brigadier.context.CommandContext<S> sourceContext(S source) {
        return new com.mojang.brigadier.context.CommandContext<>(source, "", java.util.Map.of(), null, null, java.util.List.of(),
                com.mojang.brigadier.context.StringRange.at(0), null, null, false);
    }
    /** A write of 1.20.1's {@code Pack.required}: the pack's selection config with only that value changed (see PackSelectionAccess1201). */
    public static void setPackRequired(net.minecraft.server.packs.repository.Pack pack, boolean required) {
        net.minecraft.server.packs.PackSelectionConfig c = pack.selectionConfig();
        selection(pack, new net.minecraft.server.packs.PackSelectionConfig(required, c.defaultPosition(), c.fixedPosition()));
    }

    /** A write of 1.20.1's {@code Pack.defaultPosition}. */
    public static void setPackDefaultPosition(net.minecraft.server.packs.repository.Pack pack, net.minecraft.server.packs.repository.Pack.Position position) {
        net.minecraft.server.packs.PackSelectionConfig c = pack.selectionConfig();
        selection(pack, new net.minecraft.server.packs.PackSelectionConfig(c.required(), position, c.fixedPosition()));
    }

    /** A write of 1.20.1's {@code Pack.fixedPosition}. */
    public static void setPackFixedPosition(net.minecraft.server.packs.repository.Pack pack, boolean fixed) {
        net.minecraft.server.packs.PackSelectionConfig c = pack.selectionConfig();
        selection(pack, new net.minecraft.server.packs.PackSelectionConfig(c.required(), c.defaultPosition(), fixed));
    }

    private static void selection(net.minecraft.server.packs.repository.Pack pack, net.minecraft.server.packs.PackSelectionConfig config) {
        ((org.kylebeep.legacyconnector.mixin.PackSelectionAccess1201) pack).legacyconnector$setSelectionConfig(config);
    }


    /** A 1.20.1 firework explosion tag ({@code Type}, {@code Colors}, {@code FadeColors}, {@code Trail}, {@code Flicker}) as 1.21.1's component. */
    static net.minecraft.world.item.component.FireworkExplosion fireworkExplosion(CompoundTag e) {
        return new net.minecraft.world.item.component.FireworkExplosion(DroppedMembers1201.fireworkShape(e),
                new it.unimi.dsi.fastutil.ints.IntArrayList(e.getIntArray("Colors")), new it.unimi.dsi.fastutil.ints.IntArrayList(e.getIntArray("FadeColors")),
                e.getBoolean("Trail"), e.getBoolean("Flicker"));
    }

    /**
     * 1.20.1's static {@code FireworkStarItem.appendHoverText(explosionTag, tooltip)}: the shape name, colors, fade colors, trail and twinkle lines of an
     * explosion tag (a recipe viewer's firework recipe). 1.21.1 writes the same lines from the explosion component ({@code FireworkExplosion.addToTooltip}).
     */
    public static void fireworkStarHoverText(CompoundTag explosionTag, java.util.List<net.minecraft.network.chat.Component> tooltip) {
        if (explosionTag == null) return;
        fireworkExplosion(explosionTag).addToTooltip(net.minecraft.world.item.Item.TooltipContext.EMPTY, tooltip::add, net.minecraft.world.item.TooltipFlag.NORMAL);
    }

    /** 1.20.1's {@code FireworkRocketItem.Shape.getName()}: the shape's name ({@code "small_ball"}, ...), 1.21.1's {@code getSerializedName()}. */
    public static String fireworkShapeName(net.minecraft.world.item.component.FireworkExplosion.Shape shape) {
        return shape.getSerializedName();
    }

    /** {@code LivingEntity.playEquipSound(ItemStack)}: the sound and game event of putting the item on. */
    public static void playEquipSound(LivingEntity entity, ItemStack stack) {
        Equipable equipable = stack.isEmpty() ? null : Equipable.get(stack);
        if (equipable == null || entity.isSpectator()) return;
        entity.gameEvent(GameEvent.EQUIP);
        entity.playSound(equipable.getEquipSound().value(), 1.0F, 1.0F);
    }

    /** {@code Scoreboard.getDisplaySlotName(int)}: "list", "sidebar", "belowName", "sidebar.team.red", or null. */
    public static String displaySlotName(int slot) {
        DisplaySlot s = slot < 0 || slot >= DisplaySlot.values().length ? null : DisplaySlot.BY_ID.apply(slot);
        if (s == null) return null;
        return s == DisplaySlot.BELOW_NAME ? "belowName" : s.getSerializedName();
    }

    /** {@code Scoreboard.getDisplaySlotByName(String)}: the slot's number, or -1. */
    public static int displaySlotByName(String name) {
        for (int i = 0; i < DisplaySlot.values().length; i++) {
            String n = displaySlotName(i);
            if (n != null && n.equalsIgnoreCase(name)) return i;
        }
        return -1;
    }

    public static void setDisplayObjective(Scoreboard board, int slot, Objective objective) {
        DisplaySlot s = displaySlotName(slot) == null ? null : DisplaySlot.BY_ID.apply(slot);
        if (s != null) board.setDisplayObjective(s, objective);
    }

    /** {@code FlowingFluid.canConvertToSource()} asked without a level: what the fluid answers in the overworld. */
    public static boolean canConvertToSource(FlowingFluid fluid) {
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server == null || server.overworld() == null) return fluid.isSame(net.minecraft.world.level.material.Fluids.WATER);
        return fluid.canConvertToSource(fluid.getSource().defaultFluidState(), server.overworld(), net.minecraft.core.BlockPos.ZERO);
    }
}
