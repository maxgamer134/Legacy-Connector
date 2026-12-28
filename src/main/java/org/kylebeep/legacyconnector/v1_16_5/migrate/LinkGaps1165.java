package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.NonNullList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.decoration.painting.Painting;
import net.minecraft.world.entity.decoration.painting.PaintingVariant;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.inventory.CraftingContainer;
import net.minecraft.world.inventory.TransientCraftingContainer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.shapes.BitSetDiscreteVoxelShape;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;

/**
 * Minecraft 1.16 and Forge 36 members that many 1.16.5 jars still name and 1.21.1 dropped or reshaped (the tooling lane's ranking of blocking symbols,
 * 2026-12-18). Rows: {@code forward/1.16.5/mc-calls.tsv}, block "link gaps".
 */
public final class LinkGaps1165 {
    private LinkGaps1165() {}

    // ---- Forge's HitResult.subHit / hitInfo (NeoForge dropped both): kept per result object ----------------------------------------------------

    private static final Map<HitResult, Integer> SUB_HITS = Collections.synchronizedMap(new WeakHashMap<>());
    private static final Map<HitResult, Object> HIT_INFOS = Collections.synchronizedMap(new WeakHashMap<>());

    /** {@code hit.subHit}: the part of a multi-part block the ray hit; Forge's default -1. */
    public static int subHit(HitResult hit) {
        Integer v = SUB_HITS.get(hit);
        return v == null ? -1 : v;
    }

    public static void setSubHit(HitResult hit, int value) {
        SUB_HITS.put(hit, value);
    }

    /** {@code hit.hitInfo}: whatever the mod attached to the result (a part, a cuboid); null by default. */
    public static Object hitInfo(HitResult hit) {
        return HIT_INFOS.get(hit);
    }

    public static void setHitInfo(HitResult hit, Object value) {
        if (value == null) HIT_INFOS.remove(hit);
        else HIT_INFOS.put(hit, value);
    }

    // ---- entities ----------------------------------------------------------------------------------------------------------------------------

    /** The explosion power of 1.16's {@code new LargeFireball(level, owner, ax, ay, az)} (the field's default; 1.19 made it a constructor argument). */
    public static int fireballPower(Level level) {
        return 1;
    }

    /** {@code fallingBlock.setHurtsEntities(true)}: 1.16's damage (2 per block fallen, at most 40); false stops the damage. */
    public static void setHurtsEntities(FallingBlockEntity entity, boolean hurts) {
        if (hurts) entity.setHurtsEntities(2.0F, 40);
        else entity.hurtEntities = false;
    }

    /** {@code painting.motive} (1.19 made it a registry holder). */
    public static PaintingVariant motive(Painting painting) {
        return painting.getVariant().value();
    }

    public static void setMotive(Painting painting, PaintingVariant variant) {
        org.kylebeep.legacyconnector.v1_18_2.migrate.Members1182.setPaintingMotive(painting, variant);
    }

    /** Forge 36's {@code ForgeHooks.canEntitySpawn(...)}: the position check event as -1 (deny), 0 (default) or 1 (allow). */
    public static int canEntitySpawn(Mob mob, LevelAccessor level, double x, double y, double z, BaseSpawner spawner, EntitySpawnReason type) {
        return switch (Events1165.canEntitySpawn(mob, level, x, y, z, spawner, type)) {
            case ALLOW -> 1;
            case DENY -> -1;
            default -> 0;
        };
    }

    // ---- network, shapes, maps, menus --------------------------------------------------------------------------------------------------------

    /** {@code new ClientboundSoundPacket(sound, source, x, y, z, volume, pitch)}: 1.19 added the random seed the client plays the sound with. */
    public static ClientboundSoundPacket soundPacket(SoundEvent sound, SoundSource source, double x, double y, double z, float volume, float pitch) {
        return org.kylebeep.legacyconnector.v1_19_2.migrate.Common1192.soundPacket(sound, source, x, y, z, volume, pitch,
                java.util.concurrent.ThreadLocalRandom.current().nextLong());
    }

    /** {@code new ClientboundSoundEntityPacket(sound, source, entity, volume, pitch)}: 1.19 added the random seed (and the sound became a holder). */
    public static net.minecraft.network.protocol.game.ClientboundSoundEntityPacket soundEntityPacket(SoundEvent sound, SoundSource source,
            net.minecraft.world.entity.Entity entity, float volume, float pitch) {
        return new net.minecraft.network.protocol.game.ClientboundSoundEntityPacket(
                org.kylebeep.legacyconnector.v1_19_2.migrate.Sounds1192.holder(sound), source, entity, volume, pitch,
                java.util.concurrent.ThreadLocalRandom.current().nextLong());
    }

    /** 1.16's {@code VoxelShapes.collide(axis, box, shapes, offset)}: the shapes came as a stream, 1.17 and later take an Iterable. */
    public static double shapesCollide(net.minecraft.core.Direction.Axis axis, AABB box, java.util.stream.Stream<net.minecraft.world.phys.shapes.VoxelShape> shapes,
                                       double offset) {
        return net.minecraft.world.phys.shapes.Shapes.collide(axis, box, shapes.toList(), offset);
    }

    /**
     * 1.16's {@code VoxelShapes.collide(axis, box, world, offset, context, shapes)}: the block collisions along the move plus the given shapes. The 1.16 method walked the
     * world's blocks inside the box swept by the move; the world's block collisions of that swept box are the same set (the context's entity is not used).
     */
    public static double shapesCollideWorld(net.minecraft.core.Direction.Axis axis, AABB box, net.minecraft.world.level.LevelReader world, double offset,
                                            net.minecraft.world.phys.shapes.CollisionContext context,
                                            java.util.stream.Stream<net.minecraft.world.phys.shapes.VoxelShape> shapes) {
        if (Math.abs(offset) < 1.0E-7) return 0.0;
        AABB swept = box.expandTowards(axis == net.minecraft.core.Direction.Axis.X ? offset : 0, axis == net.minecraft.core.Direction.Axis.Y ? offset : 0,
                axis == net.minecraft.core.Direction.Axis.Z ? offset : 0);
        java.util.List<net.minecraft.world.phys.shapes.VoxelShape> all = new java.util.ArrayList<>();
        for (net.minecraft.world.phys.shapes.VoxelShape shape : world.getBlockCollisions(null, swept)) all.add(shape);
        shapes.forEach(all::add);
        return net.minecraft.world.phys.shapes.Shapes.collide(axis, box, all, offset);
    }

    /** 1.16's {@code AABB.ofSize(x, y, z)}: a box of that size around the origin (1.17 added the center). */
    public static AABB aabbOfSize(double x, double y, double z) {
        return new AABB(-x / 2, -y / 2, -z / 2, x / 2, y / 2, z / 2);
    }

    /** 1.16's {@code shape.setFull(x, y, z, full, updateBounds)}: 1.17 kept only {@code fill}; clearing a cell clears the bit set's bit. */
    public static void setFull(DiscreteVoxelShape shape, int x, int y, int z, boolean full, boolean updateBounds) {
        if (full) shape.fill(x, y, z);
        else if (shape instanceof BitSetDiscreteVoxelShape bits) bits.storage.clear(bits.getIndex(x, y, z));
    }

    /**
     * 1.16's {@code MapItem.getOrCreateSavedData(stack, level)}: the map's data; a map item without any gets a new map at the world spawn (scale 3,
     * as 1.16 did) on the server. 1.17 kept only {@code getSavedData}.
     */
    public static MapItemSavedData getOrCreateSavedData(ItemStack stack, Level level) {
        MapItemSavedData data = MapItem.getSavedData(stack, level);
        if (data == null && !level.isClientSide) {
            var spawn = level.getSharedSpawnPos();
            ItemStack fresh = MapItem.create(level, spawn.getX(), spawn.getZ(), (byte) 3, false, false);
            stack.set(DataComponents.MAP_ID, fresh.get(DataComponents.MAP_ID));
            data = MapItem.getSavedData(stack, level);
        }
        return data;
    }

    /** {@code craftingContainer.items} (1.16's {@code CraftingInventory.stackList}): the live list of a vanilla grid, else a copy of the items. */
    public static NonNullList<ItemStack> craftingItems(CraftingContainer container) {
        if (container instanceof TransientCraftingContainer t) return t.items;
        NonNullList<ItemStack> out = NonNullList.withSize(container.getContainerSize(), ItemStack.EMPTY);
        for (int i = 0; i < out.size(); i++) out.set(i, container.getItem(i));
        return out;
    }

    // ---- batch 2 --------------------------------------------------------------------------------------------------------------------------------

    /** {@code Util.toStream(optional)} (1.17 dropped it for {@code Optional.stream()}). */
    public static <T> java.util.stream.Stream<T> toStream(java.util.Optional<T> optional) {
        return optional.stream();
    }

    /** {@code RecipeType.tryMatch(recipe, level, container)}: the recipe when it matches the container. */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static java.util.Optional tryMatch(net.minecraft.world.item.crafting.RecipeType type, net.minecraft.world.item.crafting.Recipe recipe,
                                              Level level, net.minecraft.world.Container container) {
        return org.kylebeep.legacyconnector.v1_20_1.migrate.RecipeCompat.matches(recipe, container, level) ? java.util.Optional.of(recipe) : java.util.Optional.empty();
    }

    /**
     * {@code ChestBlockEntity.getOpenCount(level, container, x, y, z)} (1.17 moved the count into ContainerOpenersCounter): the players within five
     * blocks whose open chest menu shows this container (alone or as half of a double chest), as 1.16 counted them.
     */
    public static int chestOpenCount(Level level, net.minecraft.world.level.block.entity.BaseContainerBlockEntity container, int x, int y, int z) {
        int n = 0;
        AABB box = new AABB(x - 5.0, y - 5.0, z - 5.0, x + 6.0, y + 6.0, z + 6.0);
        for (net.minecraft.world.entity.player.Player p : level.getEntitiesOfClass(net.minecraft.world.entity.player.Player.class, box)) {
            if (p.containerMenu instanceof net.minecraft.world.inventory.ChestMenu menu) {
                net.minecraft.world.Container c = menu.getContainer();
                if (c == container || (c instanceof net.minecraft.world.CompoundContainer cc && cc.contains(container))) n++;
            }
        }
        return n;
    }

    /**
     * {@code registry.getKey(int id)} of Forge 36's ForgeRegistry, which answered with the entry's registry key. On the biome registry the number is the
     * 1.16 biome number {@code getID} answered ({@link org.kylebeep.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165}), so both go the same way
     * (1.16 BOP's layers turn their biome numbers back into keys here: the registry's own number found nothing and generation failed).
     */
    @SuppressWarnings({"rawtypes", "unchecked"})
    public static net.minecraft.resources.ResourceKey registryKeyById(legacyconnector.v1_20_1.net.minecraftforge.registries.ForgeRegistry registry, int id) {
        net.minecraft.resources.Identifier name = org.kylebeep.legacyconnector.v1_16_5.newbiome.LegacyBiomeIds1165.forgeGetKey(registry, id);
        return name == null ? null : net.minecraft.resources.ResourceKey.create((net.minecraft.resources.ResourceKey) registry.getRegistryKey(), name);
    }

    /**
     * {@code orb.throwTime}, 1.16's pickup delay (1.17 dropped it): the delay the layer's orb mixin keeps for legacy mods (ExperienceOrbPickupDelay1122Mixin,
     * shared with 1.12's delayBeforeCanPickup). It counts down each tick, and no player collects the orb while it is above 0, as in 1.16. An orb no
     * legacy mod gave a delay keeps 0, the vanilla path.
     */
    public static int throwTime(net.minecraft.world.entity.ExperienceOrb orb) {
        return ((org.kylebeep.legacyconnector.v1_12_2.entity.XpOrbDelay1122) orb).legacyconnector$pickupDelay();
    }

    public static void setThrowTime(net.minecraft.world.entity.ExperienceOrb orb, int value) {
        ((org.kylebeep.legacyconnector.v1_12_2.entity.XpOrbDelay1122) orb).legacyconnector$setPickupDelay(value);
    }

    /** {@code mooshroom.getMushroomType()} (1.19: getVariant). */
    public static net.minecraft.world.entity.animal.cow.MushroomCow.MushroomType mushroomType(net.minecraft.world.entity.animal.cow.MushroomCow cow) {
        return cow.getVariant();
    }

    /** {@code tnt.getLife()} (1.17: getFuse). */
    public static int tntLife(net.minecraft.world.entity.item.PrimedTnt tnt) {
        return tnt.getFuse();
    }

    /** {@code EnchantmentHelper.hasSoulSpeed(entity)} (1.21 made enchantments data: the level of soul speed on the entity's gear). */
    public static boolean hasSoulSpeed(LivingEntity entity) {
        return entity.level().registryAccess().registryOrThrow(Registries.ENCHANTMENT).getHolder(net.minecraft.world.item.enchantment.Enchantments.SOUL_SPEED)
                .map(h -> net.minecraft.world.item.enchantment.EnchantmentHelper.getEnchantmentLevel(h, entity) > 0).orElse(false);
    }

    /** {@code gossips.store(ops)}: 1.16 wrapped the value in a Dynamic, 1.19 returns it bare. */
    public static <T> com.mojang.serialization.Dynamic<T> storeGossips(net.minecraft.world.entity.ai.gossip.GossipContainer gossips, com.mojang.serialization.DynamicOps<T> ops) {
        return new com.mojang.serialization.Dynamic<>(ops, gossips.store(ops));
    }

    // ---- batch 3 --------------------------------------------------------------------------------------------------------------------------------

    /** {@code LayerLightEngine.getLightBlockInto(...)} (1.20: LightEngine): how much light the side between the two states lets through. */
    public static int lightBlockInto(net.minecraft.world.level.BlockGetter level, net.minecraft.world.level.block.state.BlockState from, net.minecraft.core.BlockPos fromPos,
                                     net.minecraft.world.level.block.state.BlockState to, net.minecraft.core.BlockPos toPos, net.minecraft.core.Direction dir, int opacity) {
        return net.minecraft.world.level.lighting.LightEngine.getLightBlockInto(level, from, fromPos, to, toPos, dir, opacity);
    }

    // ---- batch 4 --------------------------------------------------------------------------------------------------------------------------------

    /** {@code new SPlaySoundPacket(id, source, pos, volume, pitch)} (1.16's ClientboundCustomSoundPacket; 1.19.3 folded it into the sound packet). */
    public static ClientboundSoundPacket customSoundPacket(net.minecraft.resources.Identifier id, SoundSource source, net.minecraft.world.phys.Vec3 pos,
                                                           float volume, float pitch) {
        return soundPacket(SoundEvent.createVariableRangeEvent(id), source, pos.x, pos.y, pos.z, volume, pitch);
    }

    /** {@code server.ownerUUID} of a Realms server: a string in 1.16, a UUID since. */
    public static String realmsOwnerUuid(com.mojang.realmsclient.dto.RealmsServer server) {
        return server.ownerUUID == null ? null : server.ownerUUID.toString();
    }

    public static void setRealmsOwnerUuid(com.mojang.realmsclient.dto.RealmsServer server, String value) {
        server.ownerUUID = value == null ? null : java.util.UUID.fromString(value);
    }

    /** Forge 36's {@code SaplingGrowTreeEvent.getRand()} (a java.util.Random; 1.19's event hands out a RandomSource). */
    public static java.util.Random saplingRand(legacyconnector.v1_20_1.net.minecraftforge.event.level.SaplingGrowTreeEvent event) {
        return org.kylebeep.legacyconnector.v1_18_2.migrate.Random1182.random(event.getRandomSource());
    }

    /** {@code CrashReportCategory.populateBlockDetails(category, pos, state)} (1.17 added the level's height range): the overworld's. */
    public static void populateBlockDetails(net.minecraft.CrashReportCategory category, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        net.minecraft.CrashReportCategory.populateBlockDetails(category, net.minecraft.world.level.LevelHeightAccessor.create(-64, 384), pos, state);
    }

    // ---- batch 4 (second part) ------------------------------------------------------------------------------------------------------------------

    /** Forge's {@code TextComponentHelper.createComponentTranslation(source, key, args)}: the translated text, as a 1.16 component. */
    public static org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyBaseComponent1182 componentTranslation(net.minecraft.commands.CommandSource source, String key, Object... args) {
        return new org.kylebeep.legacyconnector.v1_18_2.migrate.LegacyTranslatableComponent1182(key, args);
    }

    /** Forge's {@code IForgeKeybinding.getKeyBinding()}: the key mapping itself. */
    public static net.minecraft.client.KeyMapping keyBinding(net.minecraft.client.KeyMapping key) {
        return key;
    }

    /** {@code gameMode.hasFarPickRange()} (gone in 1.20.5): creative players reached farther. */
    public static boolean hasFarPickRange(net.minecraft.client.multiplayer.MultiPlayerGameMode gameMode) {
        return gameMode.getPlayerMode().isCreative();
    }

    /** {@code events.getSound()} (1.19 takes the random source). */
    public static net.minecraft.client.resources.sounds.Sound weighedSound(net.minecraft.client.sounds.WeighedSoundEvents events) {
        return events.getSound(net.minecraft.util.RandomSource.create());
    }

    /** {@code playerGameMode.setGameModeForPlayer(type)} (1.17: changeGameModeForPlayer, which also tells the client). */
    public static void setGameMode(net.minecraft.server.level.ServerPlayerGameMode gameMode, net.minecraft.world.level.GameType type) {
        gameMode.changeGameModeForPlayer(type);
    }

    private static volatile net.minecraft.core.HolderGetter<net.minecraft.world.level.block.entity.BannerPattern> vanillaPatterns;

    /** {@code Raid.getLeaderBannerInstance()} (1.21 takes the banner patterns): the running server's, else the vanilla ones. */
    public static ItemStack leaderBanner() {
        net.minecraft.server.MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        net.minecraft.core.HolderGetter<net.minecraft.world.level.block.entity.BannerPattern> patterns;
        if (server != null) patterns = server.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
        else {
            if (vanillaPatterns == null) vanillaPatterns = net.minecraft.data.registries.VanillaRegistries.createLookup().lookupOrThrow(Registries.BANNER_PATTERN);
            patterns = vanillaPatterns;
        }
        return net.minecraft.world.entity.raid.Raid.getLeaderBannerInstance(patterns);
    }

    /** {@code button.sensitive} (1.20: the button's block set type says whether arrows press it; Forge 36's wooden buttons were the sensitive ones). */
    public static boolean buttonSensitive(net.minecraft.world.level.block.ButtonBlock button) {
        return button.type.canButtonBeActivatedByArrows();
    }

    /** {@code ModLoadingContext.get().setActiveContainer(container, extension)} (NeoForge takes the container alone, and its
     * context is the extension {@code extension()} answers: {@link org.kylebeep.legacyconnector.v1_20_1.migrate.ForgeMembers1201#contextExtension}). */
    public static void setActiveContainer(net.neoforged.fml.ModLoadingContext context, net.neoforged.fml.ModContainer container, Object extension) {
        context.setActiveContainer(container);
    }

    /**
     * {@code Launcher.INSTANCE.environment().findNameMapping("mcp")} (ModLauncher 8's SRG-to-MCP naming function, gone from ModLauncher 11): a translated
     * jar already names everything as the game does, so the mapping is the identity (receiver typed Object: the layer does not compile against ModLauncher).
     */
    public static java.util.Optional<java.util.function.BiFunction<Object, String, String>> findNameMapping(Object environment, String naming) {
        return java.util.Optional.of((domain, name) -> name);
    }
}
