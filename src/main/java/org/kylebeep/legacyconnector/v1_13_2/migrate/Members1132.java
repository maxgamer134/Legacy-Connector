package org.kylebeep.legacyconnector.v1_13_2.migrate;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.context.ParsedCommandNode;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.tree.CommandNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.Explosion;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Common1192;

/** Members 1.14 dropped that several 1.13.2 mods use (rows of {@code forward/1.13.2/mc-calls.tsv}); each does what 1.13's did with today's game. */
public final class Members1132 {
    private Members1132() {}

    /** {@code NBTBase.NBT_TYPES}: the tag types' names, by their id. */
    public static String[] tagNames() {
        return new String[] {"END", "BYTE", "SHORT", "INT", "LONG", "FLOAT", "DOUBLE", "BYTE[]", "STRING", "LIST", "COMPOUND", "INT[]", "LONG[]"};
    }

    // ------------------------------------------------------------------ positions and distances

    /** {@code entity.getDistance(x, y, z)}: from the feet, not squared. */
    public static double distance(Entity entity, double x, double y, double z) {
        return Math.sqrt(entity.distanceToSqr(x, y, z));
    }

    /** {@code Camera.projectViewFromEntity(entity, partialTicks)}: the entity's position between the last tick and this one. */
    public static Vec3 position(Entity entity, double partialTicks) {
        return entity.getPosition((float) partialTicks);
    }

    // ------------------------------------------------------------------ levels

    /** {@code world.isBlockLoaded(pos, allowEmpty)}. */
    @SuppressWarnings("deprecation")
    public static boolean isLoaded(net.minecraft.world.level.LevelReader level, BlockPos pos, boolean allowEmpty) {
        return level.hasChunkAt(pos);
    }

    /** {@code world.getPlayers(class, filter)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static List<?> players(Level level, Class<?> type, Predicate filter) {
        return matching(level.players(), type, filter);
    }

    /** {@code world.getEntities(class, filter)}: every loaded entity of the class. */
    @SuppressWarnings("rawtypes")
    public static List<?> entities(Level level, Class<?> type, Predicate filter) {
        return matching(World1132.loadedEntities(level), type, filter);
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static List<?> matching(List<?> all, Class<?> type, Predicate filter) {
        List<Object> out = new ArrayList<>();
        for (Object o : all) if (type.isInstance(o) && filter.test(o)) out.add(o);
        return out;
    }

    /** {@code world.markBlockRangeForRenderUpdate(from, to)}: nothing on a server, as then. */
    public static void renderUpdate(Level level, BlockPos from, BlockPos to) {
        if (level.isClientSide) Client.renderUpdate(from, to);
    }

    /** {@code world.createExplosion(entity, source, x, y, z, strength, fire, damagesTerrain)}. */
    public static Explosion explode(Level level, Entity entity, DamageSource source, double x, double y, double z, float strength, boolean fire, boolean damagesTerrain) {
        return level.explode(entity, source, null, x, y, z, strength, fire, damagesTerrain ? Level.ExplosionInteraction.BLOCK : Level.ExplosionInteraction.NONE);
    }

    /** The last argument of 1.13's {@code new Explosion(..., fire, damagesTerrain)}. */
    public static Explosion.BlockInteraction interaction(boolean damagesTerrain) {
        return damagesTerrain ? Explosion.BlockInteraction.DESTROY : Explosion.BlockInteraction.KEEP;
    }

    // ------------------------------------------------------------------ block states

    /** {@code state.isTopSolid()}: an opaque material in a full cube. */
    public static boolean isTopSolid(BlockState state) {
        return BlockQueries1132.isTopSolid(state.getBlock(), state);
    }

    public static void neighborChanged(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.block.Block block, BlockPos from) {
        state.handleNeighborChanged(level, pos, block, from, false);
    }

    // ------------------------------------------------------------------ entities and containers

    /** {@code EntityType.getById("mod:name")}: null for an unknown name. */
    public static EntityType<?> typeByName(String name) {
        return EntityType.byString(name).orElse(null);
    }

    /** {@code EntityType.create(world, id)}: null for an unknown id. */
    public static Entity create(Level level, ResourceLocation id) {
        return BuiltInRegistries.ENTITY_TYPE.getOptional(id).map(type -> type.create(level)).orElse(null);
    }

    /**
     * {@code player.displayGUIChest(inventory)}: an inventory that provides its own menu opens that; any other opens as a chest of its size (1.13 showed
     * up to six rows of nine; a size that is no multiple of nine has no menu of the game and stays shut).
     */
    public static void displayChest(Player player, Container container) {
        if (container instanceof MenuProvider provider) {
            player.openMenu(provider);
            return;
        }
        int size = container.getContainerSize(), rows = size / 9;
        if (rows < 1 || rows > 6 || size % 9 != 0) return;
        MenuType<?>[] types = {MenuType.GENERIC_9x1, MenuType.GENERIC_9x2, MenuType.GENERIC_9x3, MenuType.GENERIC_9x4, MenuType.GENERIC_9x5, MenuType.GENERIC_9x6};
        Component title = container instanceof net.minecraft.world.Nameable named ? named.getDisplayName() : Component.translatable("container.chest");
        player.openMenu(new SimpleMenuProvider((id, inventory, who) -> new ChestMenu(types[rows - 1], id, inventory, container, rows), title));
    }

    /** {@code lootContext.getKillerPlayer()}. */
    public static Entity killerPlayer(LootContext context) {
        return context.getParamOrNull(LootContextParams.LAST_DAMAGE_PLAYER);
    }

    // ------------------------------------------------------------------ recipes

    /** {@code recipeManager.getRecipe(inventory, world, type)}: null when nothing matches. */
    @SuppressWarnings("rawtypes")
    public static Recipe<?> recipe(RecipeManager manager, Container container, Level level, RecipeType type) {
        return (Recipe<?>) Common1192.recipeFor(manager, type, container, level).orElse(null);
    }

    /** {@code recipeManager.getResult(inventory, world, type)}: empty when nothing matches. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ItemStack result(RecipeManager manager, Container container, Level level, RecipeType type) {
        Recipe found = recipe(manager, container, level, type);
        return found == null ? ItemStack.EMPTY : found.getResultItem(level.registryAccess()).copy();
    }

    /** {@code recipeManager.getRecipe(inventory, world)}: the first recipe of any kind that fits. */
    public static Recipe<?> craftingRecipe(RecipeManager manager, Container container, Level level) {
        return recipe(manager, container, level, kind(container));
    }

    /** {@code recipeManager.getResult(inventory, world)}: what that recipe makes of it. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static ItemStack craftingResult(RecipeManager manager, Container container, Level level) {
        Recipe found = craftingRecipe(manager, container, level);
        return found == null ? ItemStack.EMPTY : found.assemble(org.kylebeep.legacyconnector.v1_20_1.migrate.BridgeHelpers.input(kind(container), container), level.registryAccess());
    }

    /** 1.13 asked the recipes of every kind; a smelting recipe only fitted the game's furnace, so the inventory says which kind is meant. */
    private static RecipeType kind(Container container) {
        return container instanceof net.minecraft.world.level.block.entity.AbstractFurnaceBlockEntity ? RecipeType.SMELTING : RecipeType.CRAFTING;
    }

    public static EntityType<net.minecraft.world.entity.monster.Slime> slime() {
        return EntityType.SLIME;
    }

    /** {@code recipeManager.getRecipe(id)}: null for an unknown one. */
    public static Recipe<?> byId(RecipeManager manager, ResourceLocation id) {
        return manager.byKey(id).<Recipe<?>>map(net.minecraft.world.item.crafting.RecipeHolder::value).orElse(null);
    }

    /** {@code state.onBlockActivated(world, pos, player, hand, side, x, y, z)}. */
    public static boolean activate(BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand,
            net.minecraft.core.Direction side, float x, float y, float z) {
        return org.kylebeep.legacyconnector.v1_14_4.migrate.Use1144.stateUse(state, level, player, hand, World1132.hit(pos, side, x, y, z));
    }

    /** {@code ownable.getOwner()}: any entity then, a living one now. */
    public static Entity owner(net.minecraft.world.entity.OwnableEntity owned) {
        return owned.getOwner();
    }

    /** {@code inventory.getDisplayName()}. */
    public static Component displayName(Container container) {
        return container instanceof net.minecraft.world.Nameable named ? named.getDisplayName() : Component.translatable("container.chest");
    }

    // ------------------------------------------------------------------ constructors, game

    public static Component text(String key) {
        return Component.translatable(key);
    }

    public static EntityType<net.minecraft.world.entity.animal.Cow> cow() {
        return EntityType.COW;
    }

    /** {@code commandContext.getNodes()}: a map from node to the range it matched. */
    public static Map<CommandNode<?>, StringRange> nodes(CommandContext<?> context) {
        Map<CommandNode<?>, StringRange> out = new LinkedHashMap<>();
        for (ParsedCommandNode<?> node : context.getNodes()) out.put(node.getNode(), node.getRange());
        return out;
    }

    /** The client parts, loaded only there. */
    private static final class Client {
        static void renderUpdate(BlockPos from, BlockPos to) {
            org.kylebeep.legacyconnector.core.client.DirtySections.mark(net.minecraft.client.Minecraft.getInstance().levelRenderer,
                    from.getX(), from.getY(), from.getZ(), to.getX(), to.getY(), to.getZ());
        }
    }

    /**
     * 1.13.2's {@code BlockPos.getAllInBox}: every position its own object (mods collect and sort them), x running fastest, then y, then z. The corners are
     * read at the call, as the original did.
     */
    public static Iterable<net.minecraft.core.BlockPos> allInBox(net.minecraft.core.BlockPos from, net.minecraft.core.BlockPos to) {
        return copies(net.minecraft.core.BlockPos.betweenClosed(from, to));
    }

    public static Iterable<net.minecraft.core.BlockPos> allInBox(int x1, int y1, int z1, int x2, int y2, int z2) {
        return copies(net.minecraft.core.BlockPos.betweenClosed(x1, y1, z1, x2, y2, z2));
    }

    private static Iterable<net.minecraft.core.BlockPos> copies(Iterable<net.minecraft.core.BlockPos> moving) {
        return () -> com.google.common.collect.Iterators.transform(moving.iterator(), net.minecraft.core.BlockPos::immutable);
    }

    /** {@code block.onBlockActivated(state, ...)} called on a block: asked through the state. */
    public static boolean activateBlock(Object block, BlockState state, Level level, BlockPos pos, Player player, net.minecraft.world.InteractionHand hand,
            net.minecraft.core.Direction side, float x, float y, float z) {
        return activate(state, level, pos, player, hand, side, x, y, z);
    }

    // ------------------------------------------------------------------ distances and places

    /** {@code entity.getDistanceSqToCenter(pos)}. */
    public static double distanceToCenter(net.minecraft.world.entity.Entity entity, net.minecraft.core.BlockPos pos) {
        return entity.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5);
    }

    /** {@code world.isAreaLoaded(center, radius)}. */
    public static boolean isAreaLoaded(net.minecraft.world.level.LevelReader level, net.minecraft.core.BlockPos center, int radius) {
        return level.hasChunksAt(center.offset(-radius, -radius, -radius), center.offset(radius, radius, radius));
    }

    /** {@code registry.register(id, value)}. */
    public static void register(net.minecraft.core.Registry<Object> registry, net.minecraft.resources.ResourceLocation id, Object value) {
        org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat.registerLate(registry, id, value);
    }

    private static final java.util.Map<net.minecraft.core.particles.ParticleType<?>, net.minecraft.resources.ResourceLocation> PARTICLE_IDS =
            java.util.Collections.synchronizedMap(new java.util.IdentityHashMap<>());

    /** {@code new ParticleType(id, alwaysShow, deserializer)}. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static net.minecraft.core.particles.ParticleType<?> particle(net.minecraft.resources.ResourceLocation id, boolean always,
            org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyParticleDeserializer deserializer) {
        net.minecraft.core.particles.ParticleType<?> type = org.kylebeep.legacyconnector.v1_15_2.migrate.LegacyParticle1152.of(always, deserializer);
        PARTICLE_IDS.put(type, id);
        return type;
    }

    /** What a mod's own subclass was made with. */
    public static void particleMade(Object made, Object id, Object deserializer) {
        var type = (net.minecraft.core.particles.ParticleType<?>) made;
        PARTICLE_IDS.put(type, (net.minecraft.resources.ResourceLocation) id);
        org.kylebeep.legacyconnector.v1_20_1.migrate.ApiCompat.rememberParticleDeserializer(type,
                (org.kylebeep.legacyconnector.v1_20_1.migrate.LegacyParticleDeserializer<?>) deserializer);
    }

    /** {@code type.getId()}. */
    public static net.minecraft.resources.ResourceLocation particleId(net.minecraft.core.particles.ParticleType<?> type) {
        net.minecraft.resources.ResourceLocation id = PARTICLE_IDS.get(type);
        return id != null ? id : net.minecraft.core.registries.BuiltInRegistries.PARTICLE_TYPE.getKey(type);
    }
}
