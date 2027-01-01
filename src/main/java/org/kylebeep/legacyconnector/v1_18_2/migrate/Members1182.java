package org.kylebeep.legacyconnector.v1_18_2.migrate;

import com.google.common.collect.ImmutableSet;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementNode;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.tags.PaintingVariantTags;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiType;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.decoration.Painting;
import net.minecraft.world.entity.decoration.PaintingVariant;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelSimulatedReader;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.TreeFeature;
import net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecorator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.shapes.DiscreteVoxelShape;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.common.NeoForgeConfig;
import net.neoforged.neoforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Members that 1.18.2 had and 1.19 or later took away or changed (forward stage B, mc-calls.tsv / mc-fields.tsv / mc-bridges.tsv): each answers
 * what the 1.18.2 member did, from where 1.21.1 keeps that state. Server-safe: the client part is {@code v1_18_2.client.ClientAdvancements1182}.
 */
public final class Members1182 {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/1.18.2");
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();
    private static volatile HolderLookup.Provider vanilla;

    private Members1182() {}

    private static RegistryAccess serverAccess() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server == null ? null : server.registryAccess();
    }

    /** The game's own data (the values its bootstrap registers), for data registries read before a world exists. */
    private static HolderLookup.Provider vanilla() {
        HolderLookup.Provider v = vanilla;
        if (v == null) vanilla = v = VanillaRegistries.createLookup();
        return v;
    }

    private static void warnOnce(String key, String message, Object... args) {
        if (WARNED.add(key)) LOG.warn(message, args);
    }

    // ------------------------------------------------------------------ paintings (1.18.2 Motive: a built-in registry; 1.19+: data)

    /** {@code Motive.KEBAB} and the other built-in motives: the running server's entry, else the game's own value. */
    public static PaintingVariant paintingVariant(ResourceKey<PaintingVariant> key) {
        RegistryAccess access = serverAccess();
        if (access != null) {
            Optional<PaintingVariant> value = access.registryOrThrow(Registries.PAINTING_VARIANT).getOptional(key);
            if (value.isPresent()) return value.get();
        }
        return vanilla().lookupOrThrow(Registries.PAINTING_VARIANT).getOrThrow(key).value();
    }

    /** The name of a painting of the running world, or of the game's own list before one: by value, as a field filled earlier holds another copy. Or null. */
    static ResourceLocation paintingName(PaintingVariant variant) {
        var own = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.idOf(Registries.PAINTING_VARIANT, variant);
        if (own != null) return own;
        Registry<PaintingVariant> registry = org.kylebeep.legacyconnector.v1_20_1.migrate.MigrateContext.registryOrVanilla(Registries.PAINTING_VARIANT);
        for (var entry : registry.entrySet()) {
            if (entry.getValue().equals(variant)) return entry.getKey().location();
        }
        return null;
    }

    /**
     * {@code new Painting(level, pos, direction)} (1.19: {@code Painting.create}, which answers nothing when no painting fits): a random one of the largest
     * that fit; when none does, the painting was made all the same, with the last one tried, and the caller asked it whether it survives.
     */
    public static Painting newPainting(Level level, BlockPos pos, Direction direction) {
        return Painting.create(level, pos, direction).orElseGet(() -> {
            Registry<PaintingVariant> registry = level.registryAccess().registryOrThrow(Registries.PAINTING_VARIANT);
            Holder<PaintingVariant> last = registry.getAny().orElseThrow();
            for (Holder<PaintingVariant> h : registry.getTagOrEmpty(PaintingVariantTags.PLACEABLE)) last = h;
            return new Painting(level, pos, direction, last);
        });
    }

    /** {@code painting.motive} (read). */
    public static PaintingVariant paintingMotive(Painting painting) {
        return painting.getVariant().value();
    }

    /** {@code painting.motive = variant}: the entry of the painting's level that is that variant (by value: data entries are records). */
    public static void setPaintingMotive(Painting painting, PaintingVariant variant) {
        if (variant == null) return;
        Registry<PaintingVariant> registry = painting.level().registryAccess().registryOrThrow(Registries.PAINTING_VARIANT);
        Holder<PaintingVariant> holder = paintingHolder(registry, variant);
        if (holder != null) {
            painting.setVariant(holder);
        } else {
            // a variant the level does not have cannot be saved or synced (the painting's codec names registry entries)
            warnOnce("painting:" + variant, "Legacy Connector: an older mod set a painting to a variant the world does not have ({}); the painting keeps its own",
                    variant);
        }
    }

    /** The world's entry of a variant (null: it has none). A mod's own variant from its registry event is not in the world, which has a copy with the picture's id. */
    static Holder<PaintingVariant> paintingHolder(Registry<PaintingVariant> registry, PaintingVariant variant) {
        var own = org.kylebeep.legacyconnector.v1_19_2.migrate.WorldgenData1192.idOf(Registries.PAINTING_VARIANT, variant);
        return own != null && registry.containsKey(own) ? registry.getHolderOrThrow(ResourceKey.create(Registries.PAINTING_VARIANT, own)) : holderOf(registry, variant);
    }

    private static <T> Holder<T> holderOf(Registry<T> registry, T value) {
        Optional<ResourceKey<T>> key = registry.getResourceKey(value);
        if (key.isPresent()) return registry.getHolderOrThrow(key.get());
        for (var entry : registry.entrySet()) {
            if (entry.getValue().equals(value)) return registry.getHolderOrThrow(entry.getKey());
        }
        return null;
    }

    // ------------------------------------------------------------------ points of interest (1.19: PoiType is a record, PoiTypes has the keys)

    /** {@code PoiType.getName()} and its {@code toString()} up to 1.18.2: the name a mod made the type with; of the game's types the registry path. */
    public static String poiName(PoiType type) {
        if (type == null) return "unemployed"; // PoiTypes1182.none: UNEMPLOYED (a NITWIT cannot be told from it)
        String given = Villagers1182.givenName(type);
        if (given != null) return given;
        var id = BuiltInRegistries.POINT_OF_INTEREST_TYPE.getKey(type);
        return id == null ? "" : id.getPath();
    }

    public static ImmutableSet<BlockState> poiBlockStates(PoiType type) {
        // UNEMPLOYED / NITWIT are null here (PoiTypes1182.none); their 1.18 state sets were empty
        return type == null ? ImmutableSet.of() : ImmutableSet.copyOf(type.matchingStates());
    }

    public static Optional<PoiType> poiForState(BlockState state) {
        return PoiTypes.forState(state).map(Holder::value);
    }

    public static boolean poiExistsAt(PoiManager manager, PoiType type, BlockPos pos) {
        Optional<ResourceKey<PoiType>> key = BuiltInRegistries.POINT_OF_INTEREST_TYPE.getResourceKey(type);
        return key.isPresent() && manager.existsAtPosition(key.get(), pos);
    }

    // ------------------------------------------------------------------ advancements (1.20.2: the tree of nodes holds the children)

    /** The node of an advancement in the server's tree, else (a client) the client's. */
    private static AdvancementNode node(AdvancementHolder holder) {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            AdvancementNode node = server.getAdvancements().tree().get(holder);
            if (node != null) return node;
        }
        if (FMLEnvironment.dist.isClient()) return org.kylebeep.legacyconnector.v1_18_2.client.ClientAdvancements1182.node(holder);
        return null;
    }

    /** {@code advancement.getChildren()}. */
    public static Iterable<AdvancementHolder> advancementChildren(AdvancementHolder holder) {
        AdvancementNode node = node(holder);
        if (node == null) return List.of();
        List<AdvancementHolder> out = new ArrayList<>();
        for (AdvancementNode child : node.children()) out.add(child.holder());
        return out;
    }

    /** {@code advancement.addChild(child)}: the child joins the parent's node (once). */
    public static void advancementAddChild(AdvancementHolder parent, AdvancementHolder child) {
        AdvancementNode node = node(parent);
        if (node == null) {
            warnOnce("advancement-child", "Legacy Connector: a 1.18.2 mod added a child to advancement {} outside a loaded advancement tree; ignored",
                    parent.id());
            return;
        }
        for (AdvancementNode existing : node.children()) if (existing.holder().equals(child)) return;
        node.addChild(new AdvancementNode(child, node));
    }

    /** {@code advancement.getMaxCriteraRequired()}: the number of requirement groups. */
    public static int maxCriteriaRequired(AdvancementHolder holder) {
        return holder.value().requirements().size();
    }

    // ------------------------------------------------------------------ tree generation (1.19: TreeDecorator.Context)

    /** 1.18.2's protected {@code Feature.isAir(level, pos)}. */
    public static boolean featureIsAir(LevelSimulatedReader level, BlockPos pos) {
        return level.isStateAtPosition(pos, BlockBehaviour.BlockStateBase::isAir);
    }

    private static volatile Method updateLeaves;

    /**
     * 1.18.2's private {@code TreeFeature.updateLeaves(level, box, logs, decorations)} (a mod's access transformer opened it). 1.21.1's takes
     * (level, box, logs, decorations, roots), as its own {@code place} passes them: the first set is the one the leaf distances count from (distance 0),
     * the other two only occupy the box. A 1.18.2 tree has no roots.
     */
    public static DiscreteVoxelShape updateLeaves(LevelAccessor level, BoundingBox box, Set<BlockPos> logs, Set<BlockPos> decorations) {
        try {
            Method m = updateLeaves;
            if (m == null) {
                m = TreeFeature.class.getDeclaredMethod("updateLeaves", LevelAccessor.class, BoundingBox.class, Set.class, Set.class, Set.class);
                m.setAccessible(true);
                updateLeaves = m;
            }
            return (DiscreteVoxelShape) m.invoke(null, level, box, logs, decorations, new HashSet<BlockPos>());
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("TreeFeature.updateLeaves is not reachable", e);
        }
    }

    /** A call of a decorator's 1.18.2 {@code place(level, setter, random, logs, leaves)}: the decorator gets 1.21.1's context. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void decoratorPlace(TreeDecorator decorator, LevelSimulatedReader level, BiConsumer setter, Random random, List logs, List leaves) {
        decorator.place(new TreeDecorator.Context(level, (BiConsumer<BlockPos, BlockState>) setter, Random1182.source(random),
                new HashSet<BlockPos>(logs), new HashSet<BlockPos>(leaves), new HashSet<BlockPos>()));
    }

    /** The arguments of a 1.18.2 decorator's own {@code place(level, setter, random, logs, leaves)}, from 1.21.1's context (mc-bridges.tsv). */
    public static LevelSimulatedReader decoratorReader(TreeDecorator.Context context) {
        return context.level();
    }

    public static BiConsumer<BlockPos, BlockState> decoratorSetter(TreeDecorator.Context context) {
        return context::setBlock;
    }

    // ------------------------------------------------------------------ Forge 40 server config values NeoForge dropped

    /** Forge 40's {@code ForgeConfig.SERVER} values that NeoForge removed: a spec of their own that is never loaded, so they answer Forge's defaults. */
    private static final class ForgeServer40 {
        static final ModConfigSpec.BooleanValue SKIP_EMPTY_SHAPELESS_CHECK;
        static final ModConfigSpec.BooleanValue TREAT_EMPTY_TAGS_AS_AIR;

        static {
            ModConfigSpec.Builder builder = new ModConfigSpec.Builder();
            SKIP_EMPTY_SHAPELESS_CHECK = builder.define("skipEmptyShapelessCheck", true);
            TREAT_EMPTY_TAGS_AS_AIR = builder.define("treatEmptyTagsAsAir", false);
            builder.build();
        }
    }

    public static ModConfigSpec.BooleanValue skipEmptyShapelessCheck(NeoForgeConfig.Server server) {
        return ForgeServer40.SKIP_EMPTY_SHAPELESS_CHECK;
    }

    public static ModConfigSpec.BooleanValue treatEmptyTagsAsAir(NeoForgeConfig.Server server) {
        return ForgeServer40.TREAT_EMPTY_TAGS_AS_AIR;
    }

    // ------------------------------------------------------------------ entities, blocks, saves, the server's player game mode

    /** {@code cat.setCatType(n)}: as 1.18.2, a number out of range picks one of the first ten types at random. */
    public static void setCatType(net.minecraft.world.entity.animal.Cat cat, int type) {
        ((CatTypes1182.Numbered) cat).setCatType(type);
    }

    /** 1.18.2's {@code CaveVines.use(state, level, pos)}: 1.19 added the entity that picked the berries (the game event's source); none was known. */
    public static net.minecraft.world.InteractionResult caveVinesUse(BlockState state, net.minecraft.world.level.Level level, BlockPos pos) {
        return net.minecraft.world.level.block.CaveVines.use(null, state, level, pos);
    }

    /** {@code NbtUtils.update(fixer, type, tag, version)}: up to the current version. */
    public static net.minecraft.nbt.CompoundTag nbtUpdate(com.mojang.datafixers.DataFixer fixer, net.minecraft.util.datafix.DataFixTypes type,
            net.minecraft.nbt.CompoundTag tag, int version) {
        return type.updateToCurrentVersion(fixer, tag, version);
    }

    /** {@code worldData.getDataPackConfig()} (1.19.3: part of the data configuration). */
    public static net.minecraft.world.level.DataPackConfig dataPackConfig(net.minecraft.world.level.storage.WorldData data) {
        return data.getDataConfiguration().dataPacks();
    }

    /** {@code levelSource.getLevelList()} (1.19.3: found, then summarised asynchronously). */
    public static List<net.minecraft.world.level.storage.LevelSummary> levelList(net.minecraft.world.level.storage.LevelStorageSource source)
            throws net.minecraft.world.level.storage.LevelStorageException {
        return source.loadLevelSummaries(source.findLevelCandidates()).join();
    }

    /** {@code gameMode.handleBlockBreakAction(pos, action, face, maxBuildHeight)}: 1.19 added the client's sequence number, which a mod's own player has none of. */
    public static void handleBlockBreakAction(net.minecraft.server.level.ServerPlayerGameMode gameMode, BlockPos pos,
            net.minecraft.network.protocol.game.ServerboundPlayerActionPacket.Action action, net.minecraft.core.Direction face, int maxBuildHeight) {
        gameMode.handleBlockBreakAction(pos, action, face, maxBuildHeight, 0);
    }

    /**
     * Forge 40's {@code state.getToolModifiedState(level, pos, player, stack, action)}: NeoForge asks with a use-on context, built here as a click on
     * the block's top face with that stack in the main hand.
     */
    public static BlockState toolModifiedState(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
            net.minecraft.world.item.ItemStack stack, net.neoforged.neoforge.common.ItemAbility action) {
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false);
        var context = new net.minecraft.world.item.context.UseOnContext(level, player, net.minecraft.world.InteractionHand.MAIN_HAND, stack, hit);
        return state.getToolModifiedState(context, action, false);
    }
}
