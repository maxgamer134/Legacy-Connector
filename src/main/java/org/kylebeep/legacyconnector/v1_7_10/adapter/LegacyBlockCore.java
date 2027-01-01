package org.kylebeep.legacyconnector.v1_7_10.adapter;

import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.util.AxisAlignedBB;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAccessView;
import org.kylebeep.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;

/**
 * The logic of a hosted 1.7.10 block, shared by its host classes: {@link LegacyPlainBlockAdapter} (a plain modern block) and
 * {@link LegacyRailBlockAdapter} (a modern rail, for mods' tracks), which forward every block method marked {@link HostOverride} here
 * (generated: tools/dev/gen_block_hosts.py). {@link LegacyBlockAdapter} is the type both share.
 *
 * A real 1.21.1 block standing in for a 1.7.10 mod block. Metadata becomes the {@link #META} block state property;
 * every gameplay hook is forwarded to the legacy block using legacy coordinates, sides and world views. Metadata values with a
 * subtype item of their own live in flattened <em>member</em> blocks of the same legacy block ({@link #familyBase()}, see
 * {@code BlockFlattening1710}); read a state's metadata with {@link #metaOf}, never {@code getValue(META)}.
 *
 * <p>Gameplay semantics that changed and are translated here:</p>
 * <ul>
 *     <li>right click: legacy {@code onBlockActivated} ran before item use regardless of the held item; modern splits
 *     this into {@code useItemOn}/{@code useWithoutItem}, both routed to the one legacy method;</li>
 *     <li>drops: legacy blocks compute drops in code ({@code getDrops}), so loot tables are bypassed;
 *     silk touch and fortune are read from the tool's enchantment components;</li>
 *     <li>explosion resistance: legacy stored 3x the configured value and divided by 5 when used;</li>
 *     <li>random ticks: legacy random ticks called {@code updateTick}, same as scheduled ticks;</li>
 *     <li>shapes: legacy block bounds (possibly state dependent) become voxel shapes.</li>
 * </ul>
 */
public final class LegacyBlockCore {
    /**
     * Legacy blocks whose hardness a legacy script set after they were built (core/scripts/ScriptLegacyProperties): their dig speed asks the
     * legacy hardness, as for a block with its own, since the modern state keeps the destroy time it was built with.
     */
    public static final java.util.Set<Object> SCRIPT_HARDNESS =
            java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    /** The modern block this is the logic of (a {@link LegacyPlainBlockAdapter} or {@link LegacyRailBlockAdapter}). */
    final LegacyBlockAdapter host;
    /** {@link #host} as a block. */
    final net.minecraft.world.level.block.Block block;

    public static final IntegerProperty META = IntegerProperty.create("meta", 0, 15);

    /**
     * The legacy block this modern block runs, the same object as {@code bound.legacy}: kept as its own field so the many per-call reads stay
     * one field read. Changed only by {@link #rebind}, which writes it before {@link #bound}.
     */
    private Block legacy;
    /** What {@link #legacy}'s class overrides (see {@link Binding}); replaced as a whole by {@link #rebind}. */
    private Binding bound;

    /** Doors and fence gates of mods are doors and gates for mob pathing (wooden doors are opened by villagers and zombies). */
    @HostOverride
    public net.minecraft.world.level.pathfinder.PathType getBlockPathType(net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, BlockPos pos, @javax.annotation.Nullable net.minecraft.world.entity.Mob mob) {
        var type = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyPathing.pathType(legacy, state, level, pos);
        if (type == null && bound.ownWalkable) type = PlacedAnswers1710.walkable(legacy, level, pos);
        if (type == null && org.kylebeep.legacyconnector.core.MaterialLava.isLava(state)) return net.minecraft.world.level.pathfinder.PathType.LAVA; // PathFinder.func_82565_a
        return type != null ? type : host.mcc$super$getBlockPathType(state, level, pos, mob);
    }

    /** The last question about a block on a mob's path: 1.7.10 asked {@code getBlocksMovement} (its material), the modern game asks whether the collision box is a full cube. */
    @HostOverride
    protected boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
        Binding b = bound;
        if (type == net.minecraft.world.level.pathfinder.PathComputationType.LAND && !b.ownWalkable) { // one that looks at its place was asked before
            if (b.walked == 0) {
                var walked = PlacedAnswers1710.walkable(legacy, net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                b.walked = (byte) (walked == null ? 3 : walked == net.minecraft.world.level.pathfinder.PathType.OPEN ? 1 : 2);
            }
            if (b.walked != 3) return b.walked == 1;
        }
        return host.mcc$super$isPathfindable(state, type);
    }

    /** A block placed against or into this one takes its place when the block says so for the place. */
    @HostOverride
    protected boolean canBeReplaced(BlockState state, net.minecraft.world.item.context.BlockPlaceContext context) {
        Boolean own = bound.ownReplaceable ? PlacedAnswers1710.replaceable(legacy, context.getLevel(), context.getClickedPos()) : null;
        return own != null ? own : host.mcc$super$canBeReplaced(state, context);
    }

    @HostOverride
    public boolean isFertile(BlockState state, BlockGetter level, BlockPos pos) {
        Boolean own = bound.ownFertile && level instanceof Level world ? PlacedAnswers1710.fertile(legacy, world, pos) : null;
        return own != null ? own : host.mcc$super$isFertile(state, level, pos);
    }

    /** Whether the block belongs to a beacon's pyramid at this place, or null where the block tag decides (asked by the mixin of the beacon's base scan). */
    public Boolean mcc$beaconBase(BlockGetter level, BlockPos pos, BlockPos beacon) {
        return bound.ownBeaconBase ? PlacedAnswers1710.beaconBase(legacy, level, pos, beacon) : null;
    }

    /** The deepslate twin of an ore block (same legacy block, deepslate texture), or null; set by BlockBridge. */
    private LegacyBlockAdapter deepVariant;
    private LegacyBlockAdapter deepBase;
    private static final java.util.Set<Class<?>> DROP_FAILURES = java.util.concurrent.ConcurrentHashMap.newKeySet();

    // ------------------------------------------------------------------ flattened subtypes (see BlockFlattening1710)

    /** The member being constructed: createBlockStateDefinition runs inside the Block constructor, before any field is set. */
    private static final ThreadLocal<MemberSpec> PENDING = new ThreadLocal<>();

    private record MemberSpec(LegacyBlockAdapter base, int[] metas, int key, Property<Integer> property) {}

    /** The block whose {@code meta} property holds all 16 values and whose id is the legacy block's (itself unless this is a member). */
    private final LegacyBlockAdapter familyBase;
    /** {@link #META} for the base and deepslate twins, a {@link LegacyMetaProperty} for a member owning several metas, null for one meta. */
    private final Property<Integer> metaProperty;
    /** The metadata of a member's default state (the meta its subtype item places); 0 for the base. */
    private final int keyMeta;
    /** Base only: the member that owns each metadata value (null: the base itself), set when subtypes are flattened. */
    private volatile LegacyBlockAdapter[] byMeta;
    /** Base only: its flattened members (registered whether or not flattening is switched on, so saved worlds keep them). */
    private List<LegacyBlockAdapter> members = List.of();
    /** Member only: the description id of its subtype item, so the block is named like the subtype. */
    private String memberDescription;

    LegacyBlockCore(LegacyBlockAdapter host, Block legacy) {
        this.host = host;
        this.block = (net.minecraft.world.level.block.Block) host;
        this.legacy = legacy;
        this.bound = new Binding(legacy);
        org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710.hosts(legacy);
        if (legacy.getMaterial() == Material.lava) org.kylebeep.legacyconnector.core.MaterialLava.known();
        synchronized (ALL) {
            ALL.add(host);
            BY_LEGACY.computeIfAbsent(legacy, k -> new java.util.ArrayList<>(1)).add(this);
        }
        MemberSpec spec = PENDING.get();
        this.familyBase = spec == null ? host : spec.base();
        this.metaProperty = spec == null ? META : spec.property();
        this.keyMeta = spec == null ? 0 : spec.key();
        host.mcc$registerDefaultState(host.mcc$synced(metaProperty == null ? block.getStateDefinition().any()
                : block.getStateDefinition().any().setValue(metaProperty, keyMeta)));
    }

    /**
     * What the legacy block's class overrides, read once per bound legacy block: decides which modern hooks ask the legacy code. Immutable
     * (published through its final fields), replaced as a whole by {@link #rebind}, so a reader sees one class's flags, never a mix.
     */
    static final class Binding {
        final Block legacy;
        /** The mod overrides shouldSideBeRendered (translucent blocks hiding the faces between neighbours of their own kind): its answer decides the face culling. */
        final boolean customSideRender;
        final boolean dynamicBounds;
        final boolean customHardness;
        /** The mod overrides {@code getBlockHardness(world, x, y, z)}: a piston asks it. */
        final boolean placedHardness;
        /** The block hears of the tile entities beside it ({@code onNeighborChange}), and of those behind a solid block ({@code getWeakChanges}). */
        final boolean tileChange, weakChanges;
        /** The mod's block answers the ray trace itself: a multipart block (RedPower's wires, covers and machines) picks the part a ray meets and leaves its bounds. */
        final boolean ownRaycast;
        /** The block computes its own collision box per position (so it may stand taller than its cell, which the state cache cannot know). */
        final boolean customCollisionBox;
        final boolean collisionList;
        final boolean ladder;
        final boolean pickBlock;
        final boolean fireSource;
        final boolean entityDestroy;
        /** 1.4.7 to 1.6.4: the mod overrides {@code canDragonDestroy(world, x, y, z)}. */
        final boolean dragonDestroy;
        /** The mod overrides {@code Block.canHarvestBlock(player, meta)}: it decides itself whether the drop needs a tool (IC2's cables: always). */
        final boolean customCanHarvest;
        /** The mod overrides harvestBlock (drops twice with an axe, awards stats...): its code runs instead of the plain drop. */
        final boolean customHarvest;
        /** The mod overrides getHarvestTool or getHarvestLevel: Forge asked them each time, the tags the game reads hold one answer. */
        final boolean toolAsked;
        /** The block decides itself whether rays meet it (canCollideCheck, isCollidable), or is a fire, which none met. */
        final boolean rayRule;
        final boolean customRemoval;
        final boolean sustainsPlants;
        /** The block hears of an explosion that takes it: {@code onBlockExploded} or {@code onBlockDestroyedByExplosion}, its own or the TNT's or stairs' it is built on. */
        final boolean customExplosion;
        /** The mod overrides {@code isReplaceable}, {@code isBeaconBase}, {@code getBlocksMovement} (see {@link PlacedAnswers1710}). */
        final boolean ownReplaceable, ownBeaconBase, ownWalkable;
        /** What the material said about a mob's way through, kept because a path asks for many cells: 0 not asked yet, 1 open, 2 blocked, 3 a liquid (the game's own rule). */
        byte walked;
        /** The mod overrides Forge's {@code isFertile(world, x, y, z)}: crops on its soil grow as on wet farmland. */
        final boolean ownFertile;
        /** The mod overrides {@code canConnectRedstone(world, x, y, z, side)}: it decides whether redstone dust connects to it. */
        final boolean redstoneConnect;
        /** The mod overrides {@code shouldCheckWeakPower(world, x, y, z, side)}: it decides whether the block passes on strong power. */
        final boolean checkWeakPower;
        /** The mod overrides {@code getExplosionResistance(entity, world, x, y, z, ex, ey, ez)} or the game's {@code getExplosionResistance(entity)}. */
        final boolean explosionResistance;
        /** The mod's class or the vanilla one it is built on (TNT: never) has {@code canDropFromExplosion(explosion)}. */
        final boolean explosionDrops;
        /** The mod's class or the vanilla one it is built on has Forge's {@code getExpDrop(world, meta, fortune)}. */
        final boolean expDrop;
        /** The mod overrides Forge's {@code isToolEffective(type, meta)}. */
        final boolean ownToolRule;
        /** The mod overrides Forge's {@code rotateBlock(world, x, y, z, axis)} (what wrenches call). */
        final boolean customRotate;
        /** The mod overrides {@code fillWithRain(world, x, y, z)} (cauldron-like blocks). */
        final boolean rainFill;
        /** The block overrides getSelectedBoundingBoxFromPool: its outline and the box the player's crosshair hits are not its block bounds. */
        final boolean selectedBox;
        final boolean enchantBonus;
        /** The mod overrides Forge's {@code isSideSolid(world, x, y, z, side)} / {@code canPlaceTorchOnTop(world, x, y, z)} (see {@code core.SolidFaces}). */
        final boolean sideSolid, torchTop;
        final boolean dynamicLight;
        /** The block answers its light opacity by position ({@code getLightOpacity(IBlockAccess, x, y, z)}, by metadata mostly). */
        final boolean dynamicOpacity;
        /** The legacy block (including its vanilla shim superclass) supplies its own random-display effects. */
        final boolean displayTick;
        /** Whether a mod's {@code World.rayTraceBlocks} asks the block: one with a trace of its own, the shim classes' too (stairs are hit by their eighths). */
        final boolean tracedByMods;
        /** A block of the water material that is no fluid block (underwater plants, corals): see {@link #getFluidState}. */
        final boolean underwater;
        /** The legacy block overrides getLocalizedName (its name is computed, not a lang key). */
        final boolean customLocalizedName;
        /** Whether the block collides at all ({@code BlockBehaviour.hasCollision}: off for materials that do not block movement, see properties). */
        final boolean hasCollision;
        /** The shapes of a block whose bounds do not depend on the world, by metadata, made on first use (dropped with the binding). */
        final VoxelShape[] staticShapes = new VoxelShape[16];
        /** The same for metadata above 15 (a pack with raised limits). */
        final java.util.Map<Integer, VoxelShape> highShapes = new java.util.concurrent.ConcurrentHashMap<>(1);
        /** The bounds the block's renderer left in it, see {@link #settleBounds}; null until then. */
        volatile Settled settled;

        Binding(Block legacy) {
            this.legacy = legacy;
            // a mod's portal block inherits the shim BlockPortal's thin slab (overrides() does not look into shim classes): without its
            // bounds-by-state the portal was a full cube
            this.customSideRender = overrides(legacy, "shouldSideBeRendered", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class, int.class)
                    || legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockPortal; // a mod's portal inherits the game's: no seams
            // the vanilla shim classes' boxes count too: a mod's slab, trapdoor or ladder inherits them (upside-down slabs collided as lower ones)
            this.dynamicBounds = declaresBelowBlock(legacy, "setBlockBoundsBasedOnState", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class);
            this.customHardness = overrides(legacy, "getPlayerRelativeBlockHardness", EntityPlayer.class, World.class, int.class, int.class, int.class)
                    || overrides(legacy, "getBlockHardness", World.class, int.class, int.class, int.class);
            this.placedHardness = overrides(legacy, "getBlockHardness", World.class, int.class, int.class, int.class);
            this.tileChange = declaresBelowBlock(legacy, "onNeighborChange", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class, int.class, int.class, int.class);
            this.weakChanges = declaresBelowBlock(legacy, "getWeakChanges", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class);
            this.ownRaycast = overrides(legacy, "collisionRayTrace", World.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraft.util.Vec3.class, legacyconnector.v1_7_10.net.minecraft.util.Vec3.class);
            this.tracedByMods = declaresBelowBlock(legacy, "collisionRayTrace", World.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraft.util.Vec3.class, legacyconnector.v1_7_10.net.minecraft.util.Vec3.class);
            this.customCollisionBox = declaresBelowBlock(legacy, "getCollisionBoundingBoxFromPool", World.class, int.class, int.class, int.class);
            this.collisionList = declaresBelowBlock(legacy, "addCollisionBoxesToList", World.class, int.class, int.class, int.class, AxisAlignedBB.class,
                    java.util.List.class, legacyconnector.v1_7_10.net.minecraft.entity.Entity.class);
            // a mod's vine or ladder inherits the climbing of the game's
            this.ladder = declaresBelowBlock(legacy, "isLadder", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class,
                    EntityLivingBase.class);
            this.pickBlock = overrides(legacy, "getPickBlock", legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.class, World.class, int.class, int.class, int.class)
                    || overrides(legacy, "getPickBlock", legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.class, World.class, int.class, int.class, int.class,
                            EntityPlayer.class)
                    // a portal's getItem answers nothing
                    || legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockPortal && legacy.mcc$vanilla == null;
            this.fireSource = overrides(legacy, "isFireSource", World.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class)
                    // the 1.4.7 to 1.6.4 shape with the metadata (Xycraft's Fire Basin)
                    || overrides(legacy, "isFireSource", World.class, int.class, int.class, int.class, int.class,
                            legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class);
            this.entityDestroy = overrides(legacy, "canEntityDestroy", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class,
                    int.class, legacyconnector.v1_7_10.net.minecraft.entity.Entity.class);
            this.dragonDestroy = overrides(legacy, "canDragonDestroy", World.class, int.class, int.class, int.class);
            this.customCanHarvest = overrides(legacy, "canHarvestBlock", EntityPlayer.class, int.class);
            this.customHarvest = declaresBelowBlock(legacy, "harvestBlock", World.class, EntityPlayer.class, int.class, int.class, int.class, int.class);
            this.toolAsked = overrides(legacy, "getHarvestTool", int.class) || overrides(legacy, "getHarvestLevel", int.class);
            this.rayRule = overrides(legacy, "canCollideCheck", int.class, boolean.class) || overrides(legacy, "isCollidable")
                    || legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockFire;
            if (rayRule) org.kylebeep.legacyconnector.core.RayPassed.Asked.some();
            this.customRemoval = overrides(legacy, "removedByPlayer", World.class, EntityPlayer.class, int.class, int.class, int.class)
                    || overrides(legacy, "removedByPlayer", World.class, EntityPlayer.class, int.class, int.class, int.class, boolean.class)
                    || legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockFlowerPot; // a mod's pot waits for its drops, as the game's
            this.sustainsPlants = overrides(legacy, "canSustainPlant", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class,
                    int.class, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class,
                    legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable.class);
            this.ownReplaceable = overrides(legacy, "isReplaceable", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class);
            this.ownFertile = overrides(legacy, "isFertile", World.class, int.class, int.class, int.class);
            this.ownBeaconBase = overrides(legacy, "isBeaconBase", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class,
                    int.class, int.class, int.class);
            this.ownWalkable = overrides(legacy, "getBlocksMovement", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class);
            Class<?> X = legacyconnector.v1_7_10.net.minecraft.world.Explosion.class;
            this.customExplosion = overrides(legacy, "onBlockExploded", World.class, int.class, int.class, int.class, X)
                    // Forge's onBlockExploded removes the block and tells it: TNT that lights, a bomb that goes off with it, stairs that ask their model block
                    || hearsExplosion(legacy);
            this.redstoneConnect = overrides(legacy, "canConnectRedstone", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class,
                    int.class, int.class);
            this.checkWeakPower = overrides(legacy, "shouldCheckWeakPower", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class,
                    int.class, int.class);
            this.explosionResistance = ownResistance(legacy);
            this.explosionDrops = declaresBelowBlock(legacy, "canDropFromExplosion", X); // the TNT's no counts too: a mod's TNT lights instead of dropping
            // an ore or a spawner built on the vanilla ones inherits their experience
            this.expDrop = declaresBelowBlock(legacy, "getExpDrop", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class);
            this.ownToolRule = overrides(legacy, "isToolEffective", String.class, int.class);
            this.customRotate = overrides(legacy, "rotateBlock", World.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class);
            this.rainFill = overrides(legacy, "fillWithRain", World.class, int.class, int.class, int.class);
            this.selectedBox = overrides(legacy, "getSelectedBoundingBoxFromPool", World.class, int.class, int.class, int.class);
            this.enchantBonus = overrides(legacy, "getEnchantPowerBonus", World.class, int.class, int.class, int.class);
            this.sideSolid = overrides(legacy, "isSideSolid", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class)
                    // Block.isSideSolid ends in it
                    || overrides(legacy, "isNormalCube", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class);
            this.torchTop = overrides(legacy, "canPlaceTorchOnTop", World.class, int.class, int.class, int.class);
            this.dynamicLight = overrides(legacy, "getLightValue", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class)
                    // Forge's fluid blocks work it out of the level
                    || legacy instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.BlockFluidBase fluid && fluid.mcc$scalesLight();
            this.dynamicOpacity = overrides(legacy, "getLightOpacity", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class);
            this.displayTick = showsParticles(legacy);
            this.underwater = isWaterPlant(legacy);
            this.customLocalizedName = overrides(legacy, "getLocalizedName");
            Material material = legacy.getMaterial();
            this.hasCollision = material == null || material.blocksMovement() || modCollisionBox(legacy);
        }
    }

    /**
     * Runs {@code replacement} in place of the legacy block from now on: a mod put another block object into this block's registry slot
     * (name, id and the owner's static field), so the world's block is the new object, as in 1.7.10. Everything read from the legacy class
     * is read again from the replacement's (a new {@link Binding}, published in one write); caches of the old object's answers are dropped.
     * Caller holds {@link #ALL}.
     */
    private void rebind(Block replacement) {
        Binding next = new Binding(replacement);
        this.legacy = replacement;
        this.bound = next;
        org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710.hosts(replacement);
        if (replacement.getMaterial() == Material.lava) org.kylebeep.legacyconnector.core.MaterialLava.known();
        java.util.Arrays.fill(lastCollision, null);
        this.dynamicOpaque = null;
        this.subtypeNameKey = null;
        this.reportedShapeFailure = false;
    }

    /**
     * Rebinds every modern block running {@code original} (the base, its flattened members and its deepslate twin) to {@code replacement};
     * answers them. The modern blocks, their states and ids stay as they are.
     */
    public static List<LegacyBlockAdapter> rebindAll(Block original, Block replacement) {
        List<LegacyBlockAdapter> hosts = new java.util.ArrayList<>();
        if (original == replacement) return hosts;
        synchronized (ALL) {
            List<LegacyBlockCore> cores = BY_LEGACY.remove(original);
            if (cores == null) return hosts;
            for (LegacyBlockCore core : cores) {
                core.rebind(replacement);
                hosts.add(core.host);
            }
            BY_LEGACY.computeIfAbsent(replacement, k -> new java.util.ArrayList<>(cores.size())).addAll(cores);
        }
        return hosts;
    }

    /**
     * After {@link #rebindAll}: writes what the new legacy block's constructor set (sound, hardness, resistance, slipperiness, random ticks,
     * light) into the modern blocks and states, and, once the registries are frozen (a swap in postInit), builds the states' shape and light
     * caches again from the new block's answers.
     */
    public static void refreshSwapped(List<LegacyBlockAdapter> hosts) {
        boolean cachesBuilt = ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).frozen;
        for (LegacyBlockAdapter a : hosts) {
            LegacyBlockCore core = a.mcc$core();
            try {
                core.refreshProperties();
                if (cachesBuilt) org.kylebeep.legacyconnector.util.StateCaches.rebuild(core.block);
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("refreshProperties", core.legacy, e, null);
            }
        }
    }

    /**
     * What a modern block made for another legacy block cannot do for {@code replacement} (its kind was chosen at registration): null when
     * nothing. The block's material properties (replaceable, occlusion, map colour, push reaction, required tool) also stay the original's.
     */
    public static String hostLimits(LegacyBlockAdapter host, Block original, Block replacement) {
        List<String> lost = new java.util.ArrayList<>();
        boolean te = replacement instanceof legacyconnector.v1_7_10.net.minecraft.block.ITileEntityProvider
                || overrides(replacement, "hasTileEntity", int.class) || overrides(replacement, "createTileEntity", World.class, int.class);
        if (te && !(host instanceof net.minecraft.world.level.block.EntityBlock)) lost.add("its tile entities are not created (the original had none)");
        boolean rail = replacement instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockRailBase;
        if (rail != host instanceof net.minecraft.world.level.block.BaseRailBlock) lost.add(rail ? "it is no modern rail" : "it stays a modern rail");
        if (original.getMaterial() != replacement.getMaterial()) lost.add("its material properties stay the original's");
        return lost.isEmpty() ? null : String.join("; ", lost);
    }

    /** The modern blocks running {@code legacy} (base, flattened members, deepslate twin); empty for a block no host runs. */
    public static List<LegacyBlockAdapter> hostsOf(Block legacy) {
        synchronized (ALL) {
            List<LegacyBlockCore> cores = BY_LEGACY.get(legacy);
            if (cores == null) return List.of();
            List<LegacyBlockAdapter> out = new java.util.ArrayList<>(cores.size());
            for (LegacyBlockCore c : cores) out.add(c.host);
            return out;
        }
    }

    /** A block's bounds and their shape. */
    private record Settled(double x1, double y1, double z1, double x2, double y2, double z2, VoxelShape shape) {}

    /**
     * Minecraft 1.3.2 and older had one set of bounds per block: a renderer sets them box by box while it draws and leaves the block with the ones it is hit and
     * outlined by (a chair's seat, a carpet's sheet); such a mod sets them nowhere else. Called when a block was drawn in the world, while no other draw runs. The
     * fields themselves change during every draw, so other threads read what is kept here. A block that sets its bounds by position is asked for them as before.
     */
    public static void settleBounds(Block legacy) {
        List<LegacyBlockCore> cores;
        synchronized (ALL) {
            cores = BY_LEGACY.get(legacy);
            if (cores == null) return;
            cores = List.copyOf(cores);
        }
        for (LegacyBlockCore core : cores) {
            Binding b = core.bound;
            if (b.dynamicBounds) continue;
            double x1 = legacy.getBlockBoundsMinX(), y1 = legacy.getBlockBoundsMinY(), z1 = legacy.getBlockBoundsMinZ();
            double x2 = legacy.getBlockBoundsMaxX(), y2 = legacy.getBlockBoundsMaxY(), z2 = legacy.getBlockBoundsMaxZ();
            Settled old = b.settled;
            if (old != null && old.x1 == x1 && old.y1 == y1 && old.z1 == z1 && old.x2 == x2 && old.y2 == y2 && old.z2 == z2) continue;
            VoxelShape shape = core.boundsShape();
            if (!shape.isEmpty()) b.settled = new Settled(x1, y1, z1, x2, y2, z2, shape);
        }
    }

    /** Every adapter (flattened members included), for {@link #refreshAll}. */
    private static final java.util.List<LegacyBlockAdapter> ALL = new java.util.ArrayList<>();
    /** The cores running each legacy block (guarded by {@link #ALL}): a registry swap rebinds them all at once. */
    private static final java.util.Map<Block, List<LegacyBlockCore>> BY_LEGACY = new java.util.IdentityHashMap<>();
    private static final org.slf4j.Logger REFRESH_LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks");

    /**
     * Writes what legacy code set after the adapter was built into the modern block, its properties and its states: mods whose base class
     * registers the block inside {@code setBlockName} and only then call {@code setStepSound}, {@code setHardness}, {@code setResistance},
     * {@code setLightLevel}, {@code setTickRandomly} or set {@code slipperiness} (a sand that stepped like stone, an ore as soft as the
     * default). Called after preInit and after postInit; only changed values are written.
     */
    public static void refreshAll() {
        java.util.List<LegacyBlockAdapter> all;
        synchronized (ALL) {
            all = new java.util.ArrayList<>(ALL);
        }
        int changed = 0;
        for (LegacyBlockAdapter a : all) {
            try {
                if (a.mcc$core().refreshProperties()) changed++;
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("refreshProperties", a.legacy(), e, null);
            }
        }
        if (changed > 0) REFRESH_LOG.info("Legacy blocks with properties set after registration: {} updated", changed);
    }

    private boolean refreshProperties() {
        boolean changed = false;
        BlockBehaviour.Properties properties = block.properties();
        SoundType sound = sound(legacy.stepSound);
        if (sound != block.soundType) {
            block.soundType = sound;
            properties.soundType = sound;
            changed = true;
        }
        float hardness = legacy.mcc$hardness();
        float destroy = hardness < 0 ? -1.0F : hardness;
        float resistance = hardness < 0 ? 3600000.0F : Math.max(0.0F, restingResistance(legacy));
        if (resistance != block.explosionResistance) {
            block.explosionResistance = resistance;
            properties.explosionResistance = resistance;
            changed = true;
        }
        if (legacy.slipperiness != block.friction) {
            block.friction = legacy.slipperiness;
            properties.friction = block.friction;
            changed = true;
        }
        if (legacy.getTickRandomly() != block.isRandomlyTicking) {
            block.isRandomlyTicking = legacy.getTickRandomly();
            properties.isRandomlyTicking = block.isRandomlyTicking;
            changed = true;
        }
        int light = Math.min(15, Math.max(0, legacy.getLightValue()));
        if (properties.destroyTime != destroy) {
            properties.destroyTime = destroy;
            changed = true;
        }
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            if (state.destroySpeed != destroy) {
                state.destroySpeed = destroy;
                changed = true;
            }
            if (state.lightEmission != light) {
                state.lightEmission = light;
                properties.lightEmission = s -> light;
                changed = true;
            }
        }
        return changed;
    }

    public static LegacyBlockAdapter create(Block legacy) {
        BlockBehaviour.Properties p = properties(legacy);
        boolean te = legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.ITileEntityProvider
                || overrides(legacy, "hasTileEntity", int.class) || overrides(legacy, "createTileEntity", World.class, int.class);
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockRailBase) {
            // a mod's track is a modern rail (minecarts, dispensers, mob pathing and other mods see it as one)
            return te ? new LegacyEntityRailBlockAdapter(legacy, p) : new LegacyRailBlockAdapter(legacy, p);
        }
        if (LegacyWaterlogging.waterloggable(legacy)) {
            // a mod's stairs, slab, fence, ladder... waterlogs as its vanilla counterpart does
            return te ? new LegacyWaterloggedEntityBlockAdapter(legacy, p) : new LegacyWaterloggedBlockAdapter(legacy, p);
        }
        return te ? new LegacyEntityBlockAdapter(legacy, p) : new LegacyPlainBlockAdapter(legacy, p);
    }

    /** Whether the block's {@code onBlockDestroyedByExplosion} does something: a mod's own, TNT's, or that of the block its stairs are made of. */
    private static boolean hearsExplosion(Block legacy) {
        return legacy != null && (overrides(legacy, "onBlockDestroyedByExplosion", World.class, int.class, int.class, int.class,
                legacyconnector.v1_7_10.net.minecraft.world.Explosion.class) || legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockTNT
                || legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockStairs stairs && hearsExplosion(stairs.mcc$modModel()));
    }

    public static boolean overrides(Object obj, String name, Class<?>... params) {
        return declares(obj, true, name, params);
    }

    /** Whether any class between the object's and {@code Block} declares the method, the hand-written vanilla shim classes included. */
    /**
     * A mod class that declares its own {@code getCollisionBoundingBoxFromPool}: 1.7.10 asked it whatever the material (a rope ladder's material does not block
     * movement, its box is the ladder on the wall, #485); only the shim classes (flowers, fire: null) answer by their material here.
     */
    private static boolean modCollisionBox(Object legacy) {
        return declares(legacy, true, "getCollisionBoundingBoxFromPool", legacyconnector.v1_7_10.net.minecraft.world.World.class, int.class, int.class, int.class);
    }

    private static boolean declaresBelowBlock(Object obj, String name, Class<?>... params) {
        return declares(obj, false, name, params);
    }

    /** Whether the block has a {@code randomDisplayTick}, the shim classes included: a mod's torch or leaves without one show the particles of the vanilla class. */
    static boolean showsParticles(Block legacy) {
        return declaresBelowBlock(legacy, "randomDisplayTick", World.class, int.class, int.class, int.class, Random.class);
    }

    private static boolean declares(Object obj, boolean modOnly, String name, Class<?>... params) {
        for (Class<?> c = obj.getClass(); c != null && c != Block.class && c != Object.class; c = c.getSuperclass()) {
            if (modOnly && c.getName().startsWith("legacyconnector.")) return false; // shim classes are not mod overrides
            if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, name, params)) return true;
        }
        return false;
    }

    /** A mod's own liquid as a block: Forge's fluid block, or the {@code ILiquid} of Forge up to 1.5.2, which had no block class for one. */
    public static boolean ownLiquid(Block legacy) {
        return legacy instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidBlock
                || legacy instanceof legacyconnector.v1_6_4.net.minecraftforge.liquids.ILiquid;
    }

    /** A block of the water material that is no fluid block: a legacy in-water plant (seaweed, coral). */
    static boolean isWaterPlant(Block legacy) {
        return legacy.getMaterial() == Material.water && !ownLiquid(legacy)
                && !(legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockLiquid);
    }

    private static BlockBehaviour.Properties properties(Block legacy) {
        Material material = legacy.getMaterial();
        // Mod materials may be built from map colours the shim does not provide yet; fall back to stone.
        var legacyColor = material == null ? null : material.getMaterialMapColor();
        BlockBehaviour.Properties p = org.kylebeep.legacyconnector.core.host.HostProperties.block().mapColor(legacyColor == null
                ? net.minecraft.world.level.material.MapColor.STONE : legacyColor.mcc$modern());
        float hardness = legacy.mcc$hardness();
        float resistance = restingResistance(legacy);
        if (hardness < 0) p.strength(-1.0F, 3600000.0F);
        else p.strength(hardness, resistance);
        p.sound(sound(legacy.stepSound));
        // 1.7.10 clamped a block's light to 15 when the light engine read it (mods declared values such as 50); the modern state keeps
        // the value as given
        int light = Math.min(15, legacy.getLightValue());
        if (light > 0) p.lightLevel(s -> light);
        if (!legacy.isOpaqueCube()) {
            p.noOcclusion();
            p.isViewBlocking((s, g, pos) -> false);
            p.isSuffocating((s, g, pos) -> false);
        } else {
            p.isSuffocating((s, g, pos) -> { // Entity.isEntityInsideOpaqueBlock: isNormalCube, so none that gives power
                try {
                    return s.blocksMotion() && s.isCollisionShapeFullBlock(g, pos) && legacy.isNormalCube();
                } catch (RuntimeException | LinkageError e) {
                    LegacyCall.failed("isNormalCube", legacy, e, null);
                    return true;
                }
            });
        }
        // the isNormalCube without a position: what 1.7.10's dust, comparators and Block.shouldCheckWeakPower went by (Forge's positional one: normalCube)
        boolean otherwise = legacy.isOpaqueCube();
        p.isRedstoneConductor((s, g, pos) -> {
            try {
                return legacy.isNormalCube();
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("isNormalCube", legacy, e, null);
                return otherwise;
            }
        });
        // Material.air blocks (Railcraft's hidden residual-heat markers, force fields): not solid, not selectable,
        // not rendered - they are air that carries a tile entity.
        if (material == Material.air) p.air();
        // A plant that lives IN water (Material.water, no fluid block; see the underwater field): flowing water must neither replace it nor
        // break it as a replaceable block, so it is solid for fluids and not replaceable (Aquatic Abyss' seaweed was washed away, #520).
        boolean waterPlant = isWaterPlant(legacy);
        if (!material.blocksMovement()) {
            if (!modCollisionBox(legacy)) p.noCollission();
            // the material alone said so: a carpet or a rope ladder with a box of its own gives way to water, nobody lands on it from a teleport, and rain falls past it
            if (waterPlant) p.forceSolidOn();
            else p.forceSolidOff();
        }
        // 1.7.10 flowing liquids displaced only blocks whose material does not block movement (BlockDynamicLiquid.isBlockSolid); the modern
        // fluid spreads into every block whose collision shape is smaller than ~73% of a cube (blocksMotion), which washed away
        // Traincraft's thin rails (material iron) and the trains' tracks. Blocks that block movement are solid for fluids.
        else p.forceSolidOn();
        if (legacy.getTickRandomly()) p.randomTicks();
        if (material.isReplaceable() && !waterPlant) p.replaceable();
        if (!material.isToolNotRequired()) p.requiresCorrectToolForDrops();
        if (material.getCanBurn()) p.ignitedByLava();
        if (material.isLiquid()) p.liquid();
        // the block's own answer (1.7.10's piston asked getMobilityFlag, whose default is the material's)
        int mobility = material.getMaterialMobility();
        try {
            mobility = legacy.getMobilityFlag();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getMobilityFlag", legacy, e, null);
        }
        if (mobility == 1) p.pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY);
        else if (mobility == 2) p.pushReaction(net.minecraft.world.level.material.PushReaction.BLOCK);
        p.friction(legacy.slipperiness);
        p.noLootTable(); // drops are computed by the legacy code in getDrops
        // The modern default spawns mobs on every full top face, leaves included; legacy blocks answer canCreatureSpawn
        // (by default: a normal cube, so never on leaves or other see-through materials).
        p.isValidSpawn((s, g, pos, type) -> s.isFaceSturdy(g, pos, Direction.UP) && s.getLightEmission(g, pos) < 14
                && legacyAllowsSpawn(legacy, g, pos, type));
        return p;
    }

    private static boolean legacyAllowsSpawn(Block legacy, BlockGetter level, BlockPos pos, net.minecraft.world.entity.EntityType<?> type) {
        var creature = switch (type.getCategory()) {
            case MONSTER -> legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.monster;
            case AMBIENT -> legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.ambient;
            case WATER_CREATURE, WATER_AMBIENT, UNDERGROUND_WATER_CREATURE, AXOLOTLS ->
                    legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.waterCreature;
            default -> legacyconnector.v1_7_10.net.minecraft.entity.EnumCreatureType.creature;
        };
        try {
            return legacy.canCreatureSpawn(creature, BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canCreatureSpawn", legacy, e, null);
            return true;
        }
    }

    private static SoundType sound(Block.SoundType legacy) {
        if (legacy == null) return SoundType.STONE;
        SoundType own = OwnBlockSound1710.of(legacy);
        if (own != null) return own;
        SoundType base = namedSound(legacy);
        if (legacy.volume == base.getVolume() && legacy.frequency == base.getPitch()) return base;
        // a mod's own volume or pitch (ChromatiCraft's crystal blocks: "stone" at volume 0, silent to walk on in 1.7.10) is kept: steps,
        // hits, falls and breaking scale with it as they did in 1.7.10
        return SCALED_SOUNDS.computeIfAbsent(java.util.List.of(base, legacy.volume, legacy.frequency),
                k -> new SoundType(legacy.volume, legacy.frequency, base.getBreakSound(), base.getStepSound(), base.getPlaceSound(),
                        base.getHitSound(), base.getFallSound()));
    }

    /** Modern sound types made for a legacy volume and pitch, one per base type, volume and pitch (block sound changes compare by identity). */
    private static final java.util.Map<java.util.List<Object>, SoundType> SCALED_SOUNDS = new java.util.concurrent.ConcurrentHashMap<>();

    private static SoundType namedSound(Block.SoundType legacy) {
        return switch (legacy.soundName) {
            case "wood" -> SoundType.WOOD;
            case "gravel" -> SoundType.GRAVEL;
            case "grass" -> SoundType.GRASS;
            case "cloth" -> SoundType.WOOL;
            case "sand" -> SoundType.SAND;
            case "snow" -> SoundType.SNOW;
            case "ladder" -> SoundType.LADDER;
            case "anvil" -> SoundType.ANVIL;
            default -> legacy == Block.soundTypeGlass ? SoundType.GLASS : legacy.frequency > 1.2F ? SoundType.METAL : SoundType.STONE;
        };
    }

    /** As BlockBreakable.shouldSideBeRendered: two neighbouring glass-like blocks of the same kind draw no faces between them. */
    @HostOverride
    protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
        return sameFamily(adjacent) && metaOf(adjacent) == metaIn(state)
                && (legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockBreakable bb && bb.mcc$hidesSimilarNeighbours() || hidesOwnKind());
    }

    /**
     * A full see-through cube of a 1.6.4 or older mod. Its {@code shouldSideBeRendered} may well ask for the faces between two of them: the game did not
     * show them behind the outer ones, see {@link org.kylebeep.legacyconnector.core.client.FrontmostLayer} (#721).
     */
    private boolean hidesOwnKind() {
        Boolean known = hidesOwnKind;
        if (known == null) {
            try {
                known = legacy.getRenderBlockPass() == 1 && !legacy.isOpaqueCube() && legacy.renderAsNormalBlock()
                        && legacy.getBlockBoundsMinX() <= 0.0D && legacy.getBlockBoundsMinY() <= 0.0D && legacy.getBlockBoundsMinZ() <= 0.0D
                        && legacy.getBlockBoundsMaxX() >= 1.0D && legacy.getBlockBoundsMaxY() >= 1.0D && legacy.getBlockBoundsMaxZ() >= 1.0D
                        && org.kylebeep.legacyconnector.core.LegacyMods.isPre17(org.kylebeep.legacyconnector.core.LegacyMods.find(
                                net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getNamespace()));
            } catch (RuntimeException | LinkageError e) {
                known = false;
            }
            hidesOwnKind = known;
        }
        return known;
    }

    private Boolean hidesOwnKind;

    /**
     * 1.7.10 asked the block being drawn ({@code shouldSideBeRendered(world, x, y, z, side)} with the neighbour's coordinates and the
     * drawn face): translucent blocks whose faces touch their own kind drew none, and without this every face between two clouds showed.
     * The modern culling asks the neighbour, which here answers with the drawn block's legacy rule.
     */
    @HostOverride
    public boolean hidesNeighborFace(BlockGetter level, BlockPos pos, BlockState state, BlockState neighborState, Direction dir) {
        if (neighborState.getBlock() instanceof LegacyBlockAdapter host2 && host2.mcc$core() != null && host2.mcc$core().bound.customSideRender) {
            LegacyBlockCore drawn = host2.mcc$core();
            try {
                // no lock: this runs on chunk mesher threads, and holding a block's lock there while the server thread holds it for a
                // world access has deadlocked before (a face-culling answer only reads blocks)
                return !drawn.legacy.shouldSideBeRendered(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), dir.getOpposite().get3DDataValue());
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("hidesNeighborFace", drawn.legacy, e, null);
                return false;
            }
        }
        // A block whose isOpaqueCube answers differently over time (opaque only while the player is in the mod's dimension) was given
        // noOcclusion at registration, while it answered false: no face next to it was ever culled. 1.7.10 drew a face only when the block
        // beside it was not an opaque cube, asked at render time.
        if (dynamicOpaque == null) dynamicOpaque = org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(legacy.getClass(), "isOpaqueCube");
        if (dynamicOpaque) {
            try {
                if (legacy.isOpaqueCube() && legacy.renderAsNormalBlock()) return true;
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("hidesNeighborFace", legacy, e, null);
            }
        }
        return host.mcc$super$hidesNeighborFace(level, pos, state, neighborState, dir);
    }

    /** Whether the legacy class overrides isOpaqueCube (null: not asked yet). */
    private Boolean dynamicOpaque;

    /** The states of a host being built (called from its createBlockStateDefinition, inside the Block constructor). */
    static void defineStates(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        MemberSpec spec = PENDING.get();
        if (spec == null) builder.add(META);
        else if (spec.property() != null) builder.add(spec.property());
    }

    /**
     * A flattened subtype block of this (base) block: the same legacy block, owning the metadata values {@code metas}, with
     * {@code key} (the meta its subtype item places) as its default state. Same class (entity block or not) and properties.
     */
    public LegacyBlockAdapter createMember(int[] metas, int key) {
        if (familyBase != host) throw new IllegalStateException(host + " is itself a flattened member");
        PENDING.set(new MemberSpec(host, metas.clone(), key, metas.length > 1 ? new LegacyMetaProperty(metas) : null));
        try {
            BlockBehaviour.Properties p = BlockBehaviour.Properties.ofFullCopy(block);
            return host.mcc$sibling(legacy, p);
        } finally {
            PENDING.remove();
        }
    }

    /** Base: records its members; {@code owners[meta]} is the member owning that meta (null: the base). Null owners: flattening off. */
    public void linkMembers(List<LegacyBlockAdapter> all, LegacyBlockAdapter[] owners) {
        this.members = List.copyOf(all);
        this.byMeta = owners == null ? null : owners.clone();
    }

    /** The legacy block's base block (its own id, all 16 metas); this unless this is a flattened member. */
    public LegacyBlockAdapter familyBase() {
        return familyBase;
    }

    /** Whether this is a flattened subtype block of another block. */
    public boolean isFlattenedMember() {
        return familyBase != host;
    }

    /** Base: its flattened members (empty for members, twins and blocks without block subtypes). */
    public List<LegacyBlockAdapter> members() {
        return members;
    }

    /** The base and its members: every modern block this legacy block's states live in (deepslate twin aside). */
    public List<LegacyBlockAdapter> familyBlocks() {
        LegacyBlockAdapter base = familyBase;
        List<LegacyBlockAdapter> baseMembers = base.mcc$core().members;
        if (baseMembers.isEmpty()) return List.of(base);
        List<LegacyBlockAdapter> out = new ArrayList<>(baseMembers.size() + 1);
        out.add(base);
        out.addAll(baseMembers);
        return out;
    }

    /** The metadata values this block's states hold. */
    public int[] ownMetas() {
        if (metaProperty == null) return new int[] {keyMeta};
        return metaProperty.getPossibleValues().stream().mapToInt(Integer::intValue).sorted().toArray();
    }

    /** The metadata of a member's default state; 0 for the base. */
    public int keyMeta() {
        return keyMeta;
    }

    public void setMemberDescription(String descriptionId) {
        this.memberDescription = descriptionId;
    }

    /** Whether two modern blocks hold states of the same legacy block (a base and its flattened members). */
    public static boolean sameFamily(net.minecraft.world.level.block.Block a, net.minecraft.world.level.block.Block b) {
        return a == b || a instanceof LegacyBlockAdapter x && b instanceof LegacyBlockAdapter y && x.mcc$core() != null && y.mcc$core() != null && x.mcc$core().familyBase == y.mcc$core().familyBase;
    }

    private boolean sameFamily(BlockState other) {
        return sameFamily(block, other.getBlock());
    }

    /** The legacy metadata of a state of any legacy block adapter (base, member or deepslate twin); 0 for other blocks. */
    public static int metaOf(BlockState state) {
        return state.getBlock() instanceof LegacyBlockAdapter a && a.mcc$core() != null ? a.mcc$core().metaIn(state) : 0;
    }

    private int metaIn(BlockState state) {
        return metaProperty == null ? keyMeta : state.getValue(metaProperty);
    }

    /** The state of this very block for a meta it holds (the base holds all; otherwise the base's), ignoring the flattening. */
    private BlockState ownState(int meta) {
        if (metaProperty == META) return host.mcc$synced(block.defaultBlockState().setValue(META, meta));
        if (metaProperty == null) return meta == keyMeta ? block.defaultBlockState() : familyBase.mcc$core().ownState(meta);
        return metaProperty.getPossibleValues().contains(meta) ? host.mcc$synced(block.defaultBlockState().setValue(metaProperty, meta))
                : familyBase.mcc$core().ownState(meta);
    }

    /** The state legacy code means by this state's legacy block and metadata now (the flattened member's when flattening is on). */
    public BlockState canonical(BlockState state) {
        return familyBase.stateForMeta(metaIn(state));
    }

    /**
     * A block of the water material that is no fluid block (underwater plants such as kelp and coral): 1.7.10 counted it as water (entities swam in it,
     * and flowing water never entered a block of its own material, {@code BlockDynamicLiquid.func_149809_q}). The modern fluid washes out every
     * block that does not block motion and drops it as an item, so each such plant a world generator placed in the sea came loose as soon as
     * the water beside it updated: thousands of item entities in a few minutes of exploring the oceans, until the server could not keep up.
     * Here the block holds a water source, as a waterlogged block does: water is not spread into it, entities swim in it, and breaking it
     * leaves the water behind.
     */
    @HostOverride
    protected net.minecraft.world.level.material.FluidState getFluidState(BlockState state) {
        return bound.underwater ? net.minecraft.world.level.material.Fluids.WATER.getSource(false) : host.mcc$super$getFluidState(state);
    }

    public Object legacy() {
        return legacy;
    }

    /** The current class flags (tests). */
    Binding binding() {
        return bound;
    }

    /**
     * A falling block entity of this block came to rest ({@code Fallable.onLand}; 1.7.10's EntityFallingBlock called
     * {@code BlockFalling.func_149828_a}, anvils play their landing sound there).
     */
    public void onFallingBlockLanded(Level level, BlockPos pos, BlockState landed) {
        if (!(legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockFalling falling)) return;
        try {
            falling.playSoundWhenFallen(World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(), metaOf(landed));
        } catch (RuntimeException | LinkageError e) {
            org.kylebeep.legacyconnector.core.degraded.LegacyCall.failed("playSoundWhenFallen", legacy, e, null);
        }
    }

    /** The metadata values whose ore sits in a rock of the mod's own (limestone, marble...): bit per value; they never become the deepslate twin. */
    private volatile java.util.BitSet ownRock = new java.util.BitSet(0);

    public void sitsInOwnRock(int meta) {
        java.util.BitSet more = (java.util.BitSet) ownRock.clone();
        more.set(org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.meta(meta));
        ownRock = more;
    }

    public boolean inOwnRock(int meta) {
        return ownRock.get(org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.meta(meta));
    }

    public LegacyBlockAdapter deepVariant() {
        return deepVariant;
    }

    /** Pairs an ore block with its deepslate twin. */
    public void linkDeepVariant(LegacyBlockAdapter variant) {
        this.deepVariant = variant;
        variant.mcc$core().deepBase = host;
    }

    /** Whether this is the deepslate twin of another block, or one of the twin's subtype blocks. */
    public boolean isDeepVariant() {
        return familyDeepBase() != null;
    }

    /** The block a deepslate twin stands for (itself otherwise). */
    public LegacyBlockAdapter baseBlock() {
        LegacyBlockAdapter base = familyDeepBase();
        return base != null ? base : host;
    }

    private LegacyBlockAdapter familyDeepBase() {
        if (familyBase == host) return deepBase;
        LegacyBlockCore c = familyBase.mcc$core();
        return c == null ? deepBase : c.deepBase;
    }

    /** A member's subtype name key, or null. */
    public String memberDescription() {
        return memberDescription;
    }

    /** See {@link LegacyBlockAdapter#mayCollideBeyondCell}. */
    public boolean mayCollideBeyondCell() {
        return bound.hasCollision && (bound.dynamicBounds || bound.collisionList || bound.customCollisionBox);
    }

    /** The mod's own {@code isSideSolid} at the place, or null when its class has none or it failed. */
    Boolean mcc$sideSolid(BlockGetter getter, BlockPos pos, Direction face) {
        return bound.sideSolid ? forgeSideSolid(getter, pos, face) : null;
    }

    /** Forge's {@code isSideSolid} at the place, the default included (a normal cube by the block's word, the game's half shapes); null when it failed. */
    Boolean forgeSideSolid(BlockGetter getter, BlockPos pos, Direction face) {
        if (face == null) return null;
        try {
            return legacy.isSideSolid(BlockAccessView.of(getter), pos.getX(), pos.getY(), pos.getZ(),
                    legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.mcc$of(face));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isSideSolid", legacy, e, null);
            return null;
        }
    }

    /** {@code BlockVine}'s question to the block beside it: drawn as a normal block, of a material that blocks movement. Its box was not looked at. */
    boolean holdsVine() {
        try {
            return legacy.renderAsNormalBlock() && legacy.getMaterial().blocksMovement();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("renderAsNormalBlock", legacy, e, null);
            return false;
        }
    }

    /** The version the mod was written for, empty when unknown; null until asked. */
    private String writtenFor;

    /** The mod's answer to a block of the game that 1.7.10 had ({@code BlockAskers1710}). */
    Boolean mcc$holds(org.kylebeep.legacyconnector.core.SolidFaces.Asker asker, BlockGetter getter, BlockPos pos, Direction face) {
        if (face == null) return null;
        if (writtenFor == null) writtenFor = org.kylebeep.legacyconnector.util.LegacyCallers.writtenFor(legacy.getClass());
        if (!writtenFor.isEmpty() && !writtenFor.equals("1.7.10")) return null;
        try {
            return org.kylebeep.legacyconnector.v1_7_10.bridge.BlockAskers1710.holds(asker, legacy, getter, pos, face);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isSideSolid", legacy, e, null);
            return null;
        }
    }

    /** Whether the mod's own {@code canPlaceTorchOnTop} lets a torch stand here (1.7.10 asked it with a world only). */
    boolean mcc$torchOnTop(BlockGetter getter, BlockPos pos) {
        if (!bound.torchTop || !(getter instanceof LevelAccessor level)) return false;
        try {
            return legacy.canPlaceTorchOnTop(World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canPlaceTorchOnTop", legacy, e, null);
            return false;
        }
    }

    /** Whether the block's bounds are its own for good: nothing moves them with the world. */
    public boolean staticBounds() {
        return !bound.dynamicBounds && !bound.ownRaycast;
    }

    /** Metadata above 15 without a state was reported. */
    private boolean noState;

    /**
     * The modern state of this legacy block with {@code meta}: the state of the flattened member owning that meta, or of the base.
     * A deepslate twin keeps its own states.
     */
    public BlockState stateForMeta(int meta) {
        if (familyBase != host) return familyBase.stateForMeta(meta);
        int m = org.kylebeep.legacyconnector.v1_7_10.compat.ids.WideIds1710.meta(meta);
        LegacyBlockAdapter[] owners = byMeta;
        LegacyBlockAdapter owner = owners == null || m >= owners.length ? null : owners[m];
        if (owner == null && m > 15) {
            // no item places this one and none drops from it: no state was made for it
            if (!noState) {
                noState = true;
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("{} has no block state for metadata {}; it keeps the low four bits (logged once per block)", legacy, m);
            }
            m &= 15;
            owner = owners == null ? null : owners[m];
        }
        return owner != null ? owner.mcc$core().ownState(m) : host.mcc$synced(block.defaultBlockState().setValue(META, m));
    }

    // ------------------------------------------------------------------ helpers

    protected static World world(LevelAccessor level) {
        return World.mcc$wrap(level);
    }

    protected static int meta(BlockState state) {
        return metaOf(state);
    }

    private static EntityPlayer player(Player p) {
        return p == null ? null : (EntityPlayer) EntityBridge.wrap(p);
    }

    @HostOverride
    public String getDescriptionId() {
        if (memberDescription != null) return shownKey(memberDescription);
        String shown = shownNameKey();
        String key = shown != null ? shown : legacy.getUnlocalizedName() + ".name";
        String given = shownKey(key);
        // blocks without a name all have one key: each goes by the modern key it was given (none before it is registered)
        String own = org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.placeholder(key) ? given : key;
        if (!aliased && !org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.placeholder(own)) {
            aliased = true;
            // a plain key no lang file has (a block named per metadata through its ItemBlock) shows the name of its metadata 0, as getName does
            org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.alias(own, this::subtypeNameCandidates);
        }
        return given;
    }

    private String shownKey(String key) {
        return host instanceof org.kylebeep.legacyconnector.core.CodeNames.Named named ? org.kylebeep.legacyconnector.core.CodeNames.blockKey(named, key) : key;
    }

    /** The name the block's item builds in code for this block's metadata, or null. */
    String codeName() {
        return org.kylebeep.legacyconnector.v1_7_10.bridge.ShownNames1710.byCode(legacy, keyMeta);
    }

    private volatile boolean aliased;

    /** The key of the block's item when that is not {@code unlocalizedName.name}: 1.7.10 showed a block by its item's name. Empty: there is none. */
    private volatile String shownNameKey;

    private String shownNameKey() {
        String known = shownNameKey;
        if (known == null) {
            legacyconnector.v1_7_10.net.minecraft.item.Item item = org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.fromBlock(legacy);
            if (item == null) return null; // not registered yet
            known = "";
            try {
                if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock) {
                    ItemStack stack = new ItemStack(item, 1, 0);
                    String key = org.kylebeep.legacyconnector.v1_7_10.bridge.ShownNames1710.key(item, stack);
                    if (key != null && !key.equals(item.getUnlocalizedName(stack) + ".name")) known = key;
                }
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("shownNameKey", legacy, e, null); // a name that needs stack data: the block's own key
            }
            shownNameKey = known;
        }
        return known.isEmpty() ? null : known;
    }

    /**
     * The block's name (Jade/WTHIT without a pick item, death messages, the block's stat): a legacy block that computes its name
     * in {@code getLocalizedName} is named by it, as 1.7.10 showed it; otherwise its lang key (legacy keys resolve through
     * {@code LegacyLang}).
     */
    @HostOverride
    public net.minecraft.network.chat.MutableComponent getName() {
        net.minecraft.network.chat.MutableComponent name = baseName();
        return isDeepVariant() ? net.minecraft.network.chat.Component.translatable("block.legacyconnector.deepslate_ore", name) : name;
    }

    private net.minecraft.network.chat.MutableComponent baseName() {
        if (memberDescription == null && bound.customLocalizedName) {
            try {
                String name = legacy.getLocalizedName();
                if (name != null && !name.isEmpty()) return net.minecraft.network.chat.Component.literal(name);
            } catch (RuntimeException | LinkageError ignored) {
                LegacyCall.failed("getName", legacy, ignored, null);
                // a broken name falls back to the key
            }
        }
        if (memberDescription == null) {
            String alt = subtypeNameKey();
            if (alt != null) return net.minecraft.network.chat.Component.translatable(alt);
        }
        return host.mcc$super$getName();
    }

    /** The name key found for a block whose plain key has no text (see {@link #subtypeNameKey()}); remembered once found. */
    private volatile String subtypeNameKey;

    /**
     * A block that 1.7.10 named per metadata through its ItemBlock or {@code unlocalizedName.meta} keys has no text under its plain
     * {@code unlocalizedName.name} key, so Jade (which names a block without a pick item by the block alone) showed the raw key
     * (Thaumcraft's aura node: only {@code tile.blockAiry.0.name} exists). The name of its metadata 0, as the ItemBlock gave it, is
     * used then. Null when the plain key has text or no such key exists.
     */
    private String subtypeNameKey() {
        net.minecraft.locale.Language lang = net.minecraft.locale.Language.getInstance();
        String plain = getDescriptionId();
        if (lang.has(plain) || org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.lookup(lang, plain) != null) return null;
        String found = subtypeNameKey;
        if (found != null) return found;
        java.util.List<String> candidates = subtypeNameCandidates();
        for (String c : candidates) {
            if (c.equals(plain)) continue;
            if (lang.has(c) || org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.lookup(lang, c) != null) {
                subtypeNameKey = c;
                return c;
            }
        }
        return null;
    }

    /**
     * The keys 1.7.10 named the block's metadata 0 by: its ItemBlock's key, then {@code unlocalizedName.0.name}. Last, the name of what the
     * block is when it is picked up whole ({@code createStackedBlock}, Silk Touch): the lit state of an ore the mod gave a name of its own but
     * no text (Artifice's glowing ender ore, whose key 1.7.10 would have shown raw) is called what the ore is, as vanilla's lit redstone ore is.
     */
    private java.util.List<String> subtypeNameCandidates() {
        java.util.List<String> candidates = new ArrayList<>(3);
        try {
            legacyconnector.v1_7_10.net.minecraft.item.Item item = org.kylebeep.legacyconnector.v1_7_10.bridge.ItemBridge.fromBlock(legacy);
            if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib) {
                String n = ib.getUnlocalizedName(new ItemStack(ib, 1, 0));
                if (n != null && !n.isEmpty()) candidates.add(n + ".name");
            }
        } catch (RuntimeException | LinkageError ignored) {
            LegacyCall.failed("subtypeNameKey", legacy, ignored, null);
            // falls through to the metadata key
        }
        candidates.add(legacy.getUnlocalizedName() + ".0.name");
        try {
            ItemStack whole = legacy.mcc$createStackedBlock(0);
            String n = whole == null || whole.getItem() == null ? null : whole.getItem().getUnlocalizedNameInefficiently(whole);
            if (n != null && !n.isEmpty()) candidates.add(n + ".name");
        } catch (RuntimeException | LinkageError ignored) {
            LegacyCall.failed("createStackedBlock", legacy, ignored, null);
        }
        return candidates;
    }

    // ------------------------------------------------------------------ interaction

    @HostOverride
    protected ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
                                              InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND) return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        return activate(level, pos, player, hit) ? ItemInteractionResult.sidedSuccess(level.isClientSide)
                : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @HostOverride
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return activate(level, pos, player, hit) ? InteractionResult.sidedSuccess(level.isClientSide) : InteractionResult.PASS;
    }

    private boolean activate(Level level, BlockPos pos, Player player, BlockHitResult hit) {
        return click(legacy, level, pos, player, hit);
    }

    /** The legacy block's right click, with the exact point the player looks at (also of a mod's block that runs in a vanilla one, VanillaSwap1710). */
    public static boolean click(Block legacy, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        Vec3 h = hit.getLocation();
        AutoCloseable aim = org.kylebeep.legacyconnector.core.ClickAim.begin(player, h);
        try {
            return org.kylebeep.legacyconnector.v1_6_4.bridge.SingleWorldUse.run(legacy, level, () -> legacyconnector.v1_7_10.net.minecraft.world.World.mcc$click(player, () -> legacy.onBlockActivated(world(level), pos.getX(), pos.getY(), pos.getZ(), player(player),
                    hit.getDirection().get3DDataValue(), (float) (h.x - pos.getX()), (float) (h.y - pos.getY()), (float) (h.z - pos.getZ()))));
        } catch (RuntimeException | LinkageError e) {
            return LegacyCall.failed("onBlockActivated", legacy, e, false);
        } finally {
            org.kylebeep.legacyconnector.core.ClickAim.end(aim);
        }
    }

    @HostOverride
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        try {
            legacy.onBlockClicked(world(level), pos.getX(), pos.getY(), pos.getZ(), player(player));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onBlockClicked", legacy, e, null);
        }
    }

    // ------------------------------------------------------------------ lifecycle in the world

    @HostOverride
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        if (sameFamily(oldState) && SetAgain1710.placed(level, pos, state)) {
            setAgainAdded(level, pos);
            return;
        }
        // a metadata change moving the state to another flattened block of the same legacy block is no new block (1.7.10's setBlockMetadata)
        if (!sameFamily(oldState)) {
            try {
                legacy.onBlockAdded(world(level), pos.getX(), pos.getY(), pos.getZ());
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("onBlockAdded", legacy, e, null);
            }
            if (movesTileEntity(state)) notifyTileNeighbours(level, pos);
        }
    }

    /**
     * Forge 1.7.10's {@code Block.onNeighborChange(world, x, y, z, tileX, tileY, tileZ)}: "called when a tile entity on a side of this
     * block is created or destroyed". Thermal Expansion's dynamos and machines, BuildCraft's pipes and engines and most conduit mods
     * find the machine next to them through it (the plain neighbour-block hook runs before the new tile exists): without it a dynamo
     * never fed the machine placed beside it and pipes did not connect to a newly placed chest. Deferred by a server step because
     * the host block entity is created after {@code onPlace}.
     */
    private void notifyTileNeighbours(Level level, BlockPos pos) {
        if (!(level instanceof net.minecraft.server.level.ServerLevel server)) return;
        net.minecraft.server.MinecraftServer minecraft = server.getServer();
        minecraft.tell(new net.minecraft.server.TickTask(minecraft.getTickCount(), () -> {
            if (!server.isLoaded(pos)) return;
            if (server.getBlockEntity(pos) instanceof LegacyBlockEntity host) host.legacy(); // exists before the neighbours look for it
            for (Direction d : Direction.values()) {
                BlockPos at = pos.relative(d);
                if (!server.isLoaded(at)) continue;
                BlockState beside = server.getBlockState(at);
                if (beside.getBlock() instanceof LegacyBlockAdapter neighbour) tileChanged(neighbour, server, at, pos, false);
                if (!normalCube(server, at, beside)) continue;
                BlockPos behind = at.relative(d);
                if (server.isLoaded(behind) && server.getBlockState(behind).getBlock() instanceof LegacyBlockAdapter far) tileChanged(far, server, behind, pos, true);
            }
        }));
    }

    /** Forge's positional {@code isNormalCube}, by which 1.7.10 answered isBlockNormalCubeDefault and passed a comparator's update on; a modern block conducts or not. */
    public static boolean normalCube(BlockGetter getter, BlockPos pos, BlockState state) {
        if (state.getBlock() instanceof LegacyBlockAdapter host) {
            var block = host.mcc$core().legacy;
            try {
                return block.isNormalCube(BlockAccessView.of(getter), pos.getX(), pos.getY(), pos.getZ());
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("isNormalCube", block, e, null);
            }
        }
        return state.isRedstoneConductor(getter, pos);
    }

    /** Forge's {@code onNeighborChange}: the tile entity beside the block changed (every {@code markDirty} said so), appeared or went. */
    @HostOverride
    public void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {
        if (!bound.tileChange) {
            host.mcc$super$onNeighborChange(state, level, pos, neighbor);
            return;
        }
        try {
            legacy.onNeighborChange(access(level), pos.getX(), pos.getY(), pos.getZ(), neighbor.getX(), neighbor.getY(), neighbor.getZ());
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("onNeighborChange", e);
        }
    }

    /** Forge's {@code getWeakChanges}: whether the block hears of a tile entity behind the solid block beside it. */
    @HostOverride
    public boolean getWeakChanges(BlockState state, LevelReader level, BlockPos pos) {
        if (!bound.weakChanges) return host.mcc$super$getWeakChanges(state, level, pos);
        try {
            return legacy.getWeakChanges(access(level), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("getWeakChanges", e);
            return false;
        }
    }

    /**
     * A block entity of today placed beside: 1.7.10's {@code setTileEntity} told the neighbours of each one, the game now only of those a comparator reads.
     * The update names the block that was there before.
     */
    private static boolean modernTilePlaced(Level level, BlockPos from, net.minecraft.world.level.block.Block before) {
        BlockState now = level.getBlockState(from);
        return now.hasBlockEntity() && !now.is(before) && !(now.getBlock() instanceof LegacyBlockAdapter) && !now.hasAnalogOutputSignal();
    }

    private static legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess access(LevelReader level) {
        return level instanceof LevelAccessor l ? world(l) : BlockAccessView.of(level);
    }

    /** The hardness a piston asks for, at the block's place as 1.7.10's {@code canPushBlock} did (-1: it does not move); {@code modern} for a block that has one for all. */
    public static float pistonHardness(BlockState state, BlockGetter getter, BlockPos pos, float modern) {
        if (!(state.getBlock() instanceof LegacyBlockAdapter host) || !(getter instanceof Level level)) return modern;
        LegacyBlockCore core = host.mcc$core();
        if (core == null || !core.bound.placedHardness) return modern;
        try {
            return core.legacy.getBlockHardness(world(level), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            core.legacyFailure("getBlockHardness", e);
            return modern;
        }
    }

    /** {@code through}: the block sits behind a solid one and hears of the change only when its {@code getWeakChanges} says so. */
    private void tileChanged(LegacyBlockAdapter listener, net.minecraft.server.level.ServerLevel server, BlockPos at, BlockPos tile, boolean through) {
        try {
            var block = listener.mcc$core().legacy;
            if (through && !block.getWeakChanges(world(server), at.getX(), at.getY(), at.getZ())) return;
            block.onNeighborChange(world(server), at.getX(), at.getY(), at.getZ(), tile.getX(), tile.getY(), tile.getZ());
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("onNeighborChange", e);
        }
    }

    @HostOverride
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        if (sameFamily(newState)) SetAgain1710.removed(level, pos, newState, () -> setAgainBroken(level, pos, state, newState));
        // another flattened block of the same legacy block: a metadata change; the tile entity stays (the host type accepts the whole family)
        if (newState.getBlock() != block && sameFamily(newState)) return;
        if (!moving && !newState.is(block) && isDeepVariant()) org.kylebeep.legacyconnector.v1_7_10.bridge.TwinOreItems1710.removed(level, pos, block);
        try {
            if (!newState.is(block) && !(moving && movesTileEntity(state))) preDestroy(level, pos, state);
            if (!newState.is(block) && !(moving && movesTileEntity(state)) && !org.kylebeep.legacyconnector.core.UnloadingChunk.swaps(level, pos)) {
                legacy.breakBlock(world(level), pos.getX(), pos.getY(), pos.getZ(), legacy, meta(state));
                SetAgain1710.metadataAgain(level, pos, newState, legacy.getClass());
            }
            if (!newState.is(block) && movesTileEntity(state)) notifyTileNeighbours(level, pos);
        } catch (RuntimeException | LinkageError e) {
            // a throwing breakBlock (ChromatiCraft's power tree aux, GeoStrata's RF crystal aux: their tile is gone or of another block) must still
            // remove the block entity, or the next block placed there would reuse the stale one (class cast exceptions in its tile code)
            legacyFailure("breakBlock", e);
        }
        host.mcc$super$onRemove(state, level, pos, newState, moving);
    }

    /** The block is set again with another metadata ({@link SetAgain1710}): it breaks with the old one, then its tile entity says whether it goes. */
    private void setAgainBroken(Level level, BlockPos pos, BlockState state, BlockState newState) {
        preDestroy(level, pos, state);
        try {
            legacy.breakBlock(world(level), pos.getX(), pos.getY(), pos.getZ(), legacy, meta(state));
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("breakBlock", e);
        }
        if (sameFamily(level.getBlockState(pos)) && level.getBlockEntity(pos) instanceof LegacyBlockEntity host) host.refreshForMeta(meta(state), meta(newState));
    }

    void setAgainAdded(Level level, BlockPos pos) {
        legacy.onBlockAdded(world(level), pos.getX(), pos.getY(), pos.getZ());
    }

    /** A block of a generator's run that is undone: 1.7.10's {@code Chunk.func_150807_a} called {@code breakBlock} for every block that went. */
    void takenBack(net.minecraft.server.level.WorldGenRegion region, BlockPos pos, BlockState state) {
        org.kylebeep.legacyconnector.core.LegacyModLocks.generation(org.kylebeep.legacyconnector.core.LegacyModLocks.of(legacy), () -> {
            try {
                legacy.breakBlock(world(region), pos.getX(), pos.getY(), pos.getZ(), legacy, meta(state));
            } catch (RuntimeException | LinkageError e) {
                legacyFailure("breakBlock", e);
            }
        });
    }

    /** The place whose block was told by {@link #beforeWrite} that it goes; {@code onRemove} follows right after the write. */
    private static final ThreadLocal<BlockPos> TOLD = new ThreadLocal<>();

    /**
     * The chunk is about to write {@code next} over {@code state}. {@code Chunk.func_150807_a} called {@code onBlockPreDestroy} on the server at that moment:
     * the block still stood there with its tile entity, and a block of several parts that looked whether it is complete found that it was.
     */
    public static void beforeWrite(Level level, BlockPos pos, BlockState state, BlockState next, boolean moving) {
        if (level.isClientSide || state == next || !(state.getBlock() instanceof LegacyBlockAdapter host) || host.mcc$core() == null) return;
        LegacyBlockCore core = host.mcc$core();
        if (core.sameFamily(next) ? !SetAgain1710.due(level, pos, next) : moving && core.movesTileEntity(state)) return;
        core.preDestroy(level, pos, state);
        TOLD.set(pos.immutable());
    }

    /** The write changed nothing after all (the block put {@code next} there itself), so no {@code onRemove} follows. */
    public static void notWritten() {
        TOLD.remove();
    }

    /** Once per block that goes; from {@code onRemove} only when something other than a chunk's write removed it. */
    private void preDestroy(Level level, BlockPos pos, BlockState state) {
        BlockPos told = TOLD.get();
        if (told != null) {
            TOLD.remove();
            if (told.equals(pos)) return;
        }
        // a failing one must not keep breakBlock from running
        try {
            legacy.onBlockPreDestroy(world(level), pos.getX(), pos.getY(), pos.getZ(), meta(state));
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("onBlockPreDestroy", e);
        }
    }

    /**
     * A block with a tile entity removed as "moving" is being carried away whole (Create contraptions, Sable/Create Aeronautics
     * sub-levels: the tile entity's NBT is copied to the new position). 1.7.10's pistons never moved tile entities, so breakBlock
     * always meant destruction; here it would drop the inventory that also travels with the block (a duplicate), so it is skipped.
     * Blocks without a tile entity still get breakBlock, as when a 1.7.10 piston pushed them.
     */
    boolean movesTileEntity(BlockState state) {
        try {
            return legacy.hasTileEntity(meta(state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("movesTileEntity", legacy, e, null);
            return false;
        }
    }

    @HostOverride
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.block.Block neighbor, BlockPos from, boolean moving) {
        // what a legacy tile offers per side (canConnectEnergy, accessible slots, ...) can depend on its neighbours: let cached capabilities (Create, pipes) re-ask
        if (!level.isClientSide && state.hasBlockEntity()) level.invalidateCapabilities(pos);
        // the changed tile entity stands behind a solid block: 1.7.10's func_147453_f called onNeighborChange there too, today's this
        if (bound.weakChanges && org.kylebeep.legacyconnector.core.NeighbourUpdates.throughABlock(pos, from) && getWeakChanges(state, level, pos)) {
            onNeighborChange(state, level, pos, from);
            return;
        }
        if (bound.tileChange && modernTilePlaced(level, from, neighbor)) onNeighborChange(state, level, pos, from);
        try {
            legacy.onNeighborBlockChange(world(level), pos.getX(), pos.getY(), pos.getZ(), BlockBridge.legacyBlock(neighbor.defaultBlockState()));
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("onNeighborBlockChange", e);
        }
        // A light that depends on its surroundings (Xycraft's lights follow the redstone around them) changes without its block state
        // changing, and the light engine only re-reads a block's emission when the block is checked: relight after the neighbour update.
        if (bound.dynamicLight && !level.isClientSide) org.kylebeep.legacyconnector.core.network.LightRecheck.check(level, pos);
    }

    @HostOverride
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        World w = world(level);
        try {
            legacy.updateTick(w, pos.getX(), pos.getY(), pos.getZ(), w.rand);
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("updateTick", e);
        }
    }

    @HostOverride
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        World w = world(level);
        try {
            legacy.updateTick(w, pos.getX(), pos.getY(), pos.getZ(), w.rand);
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("updateTick", e);
        }
    }

    /** Legacy block code throwing in a world callback must not crash the server; log it, a few times per block. */
    private void legacyFailure(String callback, Throwable e) {
        LegacyCall.failed(callback, legacy, e, null);
        if (failures++ < 3) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").error("{} of {} threw; the call is skipped{}", callback, legacy,
                    failures == 3 ? " (further failures of this block are not logged)" : "", e);
        }
    }

    private int failures;

    @HostOverride
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!bound.displayTick) return;
        World w = world(level);
        try {
            legacy.randomDisplayTick(w, pos.getX(), pos.getY(), pos.getZ(), new Random(random.nextLong()));
        } catch (RuntimeException | LinkageError e) {
            // particles only: a block with a metadata its effect code does not expect must not crash the client
            legacyFailure("randomDisplayTick", e);
        }
    }

    @HostOverride
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
        try {
            legacy.onBlockPlacedBy(world(level), pos.getX(), pos.getY(), pos.getZ(),
                    placer == null ? null : (EntityLivingBase) EntityBridge.wrap(placer), ItemStack.mcc$wrap(stack));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onBlockPlacedBy", legacy, e, null);
        }
    }

    @HostOverride
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        org.kylebeep.legacyconnector.v1_7_10.bridge.BreakingTool.record(player);
        return host.mcc$super$playerWillDestroy(level, pos, state, player);
    }

    /**
     * {@code onBlockHarvested}: 1.7.10's server (ItemInWorldManager.tryHarvestBlock, removeBlock) called it right before {@code removedByPlayer}, after the
     * tool was told ({@code Item.onBlockDestroyed}) and the block asked whether it can be harvested; the modern game calls playerWillDestroy before both.
     * The old client (PlayerControllerMP.onPlayerDestroyBlock) never called it.
     */
    private void harvested(Level level, BlockPos pos, BlockState state, Player player) {
        try {
            legacy.onBlockHarvested(world(level), pos.getX(), pos.getY(), pos.getZ(), meta(state), player(player));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onBlockHarvested", legacy, e, null);
        }
    }

    @HostOverride
    public void destroy(LevelAccessor level, BlockPos pos, BlockState state) {
        try {
            legacy.onBlockDestroyedByPlayer(world(level), pos.getX(), pos.getY(), pos.getZ(), meta(state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onBlockDestroyedByPlayer", legacy, e, null);
        }
    }

    @HostOverride
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        try {
            return legacy.onBlockEventReceived(world(level), pos.getX(), pos.getY(), pos.getZ(), id, param);
        } catch (RuntimeException | LinkageError e) {
            return LegacyCall.failed("onBlockEventReceived", legacy, e, false);
        }
    }

    @HostOverride
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        try {
            return !(level instanceof LevelAccessor acc) || legacy.canBlockStay(world(acc), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            return LegacyCall.failed("canBlockStay", legacy, e, true);
        }
    }

    @HostOverride
    protected boolean isRandomlyTicking(BlockState state) {
        return legacy.getTickRandomly();
    }

    // ------------------------------------------------------------------ entities

    @HostOverride
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (legacy.getMaterial().isLiquid()) liquidMotion(level, pos, entity);
        try {
            if (!level.isClientSide && legacy.isBurning(world(level), pos.getX(), pos.getY(), pos.getZ())) org.kylebeep.legacyconnector.core.BurningBlocks.touch(entity);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isBurning", legacy, e, null);
        }
        try {
            legacy.onEntityCollidedWithBlock(world(level), pos.getX(), pos.getY(), pos.getZ(), EntityBridge.wrap(entity));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onEntityCollidedWithBlock", legacy, e, null);
        }
    }

    /** Game time an entity last had legacy liquid motion applied (once per tick, however many liquid blocks it overlaps). */
    // identity keys: Entity.equals compares ids, and a singleplayer client entity has its server twin's id
    private static final java.util.Map<Entity, Long> LIQUID_TICK = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    /**
     * The world holds a legacy fluid as this block (its modern fluid exists for tanks and stacks only), so the engine's fluid physics never see it.
     * 1.7.10 gave every block of the water material water's motion and every block of the lava material lava's, whatever mod made it
     * (Entity.handleWaterMovement / handleLavaMovement). That something is in one is told to the game itself, with all that follows from it
     * ({@link org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710}, {@link org.kylebeep.legacyconnector.core.MaterialLava}); here follow the lift of a
     * boat and a fishing hook ({@link #thingInWater}) and the throw of an experience orb ({@link #thrownUpByLava}). Other liquid materials had no motion of
     * their own.
     */
    private void liquidMotion(Level level, BlockPos pos, Entity entity) {
        if (bound.underwater) return; // a water-material plant holds vanilla water: the engine moves the entity already
        if (entity instanceof org.kylebeep.legacyconnector.v1_7_10.entity.LegacyHost) return; // a mod's own thing does it itself
        if (legacy.getMaterial() == Material.lava && entity instanceof net.minecraft.world.entity.ExperienceOrb) {
            thrownUpByLava(entity, pos);
            return;
        }
        boolean boat = entity instanceof net.minecraft.world.entity.vehicle.Boat;
        if (legacy.getMaterial() != Material.water || !boat && !(entity instanceof net.minecraft.world.entity.projectile.FishingHook)) return;
        // these moved first, which let every block they touched act on them, and only then lost speed or were lifted
        net.minecraft.world.phys.Vec3 came = entity.getDeltaMovement();
        if (org.kylebeep.legacyconnector.core.LiquidLast.waits(entity, () -> {
            // the game's boat tells its blocks a second time in its tick, the old one did once: what they did to its motion now is taken back
            if (boat && Long.valueOf(level.getGameTime()).equals(LIQUID_TICK.get(entity))) entity.setDeltaMovement(came);
            else liftInWater(level, entity);
        })) return;
        liftInWater(level, entity);
    }

    private static void liftInWater(Level level, Entity entity) {
        long now = level.getGameTime();
        Long last = LIQUID_TICK.put(entity, now);
        if (last == null || last != now) entity.setDeltaMovement(thingInWater(level, entity, entity.getDeltaMovement()));
    }

    /**
     * What the update of a boat and of a fishing hook did about water: they were lifted by as much of their box as was in it, and floated. Arrows, thrown
     * things and fireballs lose their motion in the game's own update, everything else (items, orbs, falling blocks, primed TNT, carts) moved as in air.
     */
    private static net.minecraft.world.phys.Vec3 thingInWater(Level level, Entity entity, net.minecraft.world.phys.Vec3 v) {
        if (entity instanceof net.minecraft.world.entity.vehicle.Boat boat) {
            if (!boat.isControlledByLocalInstance()) return v; // it is moved by the side that steers it
            // EntityBoat: the motion of the last tick keeps 0.95, then the current pushes (Entity.onEntityUpdate), then the water lifts and halves a fall.
            // The game's boat falls by its gravity before the next move: taken off here
            boat.setDeltaMovement(v.x, v.y * 0.949999988079071D, v.z);
            org.kylebeep.legacyconnector.v1_7_10.bridge.MaterialWater1710.carry(boat);
            v = boat.getDeltaMovement();
            int deep = fifthsInWater(level, boat, 0.125D);
            double y = v.y;
            if (deep < 5) y += 0.03999999910593033D * (deep * 0.2D * 2.0D - 1.0D);
            else y = (y < 0.0D ? y / 2.0D : y) + 0.007000000216066837D;
            return new net.minecraft.world.phys.Vec3(v.x, y + boat.getGravity(), v.z);
        }
        if (entity instanceof net.minecraft.world.entity.projectile.FishingHook) {
            int deep = fifthsInWater(level, entity, 0.0D);
            if (deep == 0) return v;
            // EntityFishHook: lifted, then 0.8 of the fall and 0.9 of all on top of its 0.92, which follows here; so does the game's fall of 0.03, taken off
            double y = (v.y + 0.03999999910593033D * (deep * 0.2D * 2.0D - 1.0D)) * 0.8D * 0.9D + 0.03D / 0.92D;
            return new net.minecraft.world.phys.Vec3(v.x * 0.9D, y, v.z * 0.9D);
        }
        return v;
    }

    /** In how many of five slices of its box, {@code down} lower than it is, an entity has water of any kind (the loop of 1.7.10's boat and fishing hook). */
    private static int fifthsInWater(Level level, Entity entity, double down) {
        var box = entity.getBoundingBox();
        World world = world(level);
        int found = 0;
        for (int i = 0; i < 5; i++) {
            double from = box.minY + (box.maxY - box.minY) * i / 5.0D - down, to = box.minY + (box.maxY - box.minY) * (i + 1) / 5.0D - down;
            if (world.isAABBInMaterial(AxisAlignedBB.getBoundingBox(box.minX, from, box.minZ, box.maxX, to, box.maxZ), Material.water)) found++;
        }
        return found;
    }

    /** An experience orb whose position is in this block of lava is thrown up (EntityXPOrb.onUpdate); a dropped item: {@code core.MaterialLava}. */
    private static void thrownUpByLava(Entity orb, BlockPos pos) {
        // its old position was the middle of its box (yOffset = height / 2), today's is the bottom
        if (!BlockPos.containing(orb.getX(), orb.getY() + orb.getBbHeight() / 2.0D, orb.getZ()).equals(pos)) return;
        var random = orb.getRandom();
        // 1.7.10 did it between the orb's fall (0.03) and its move, here its drag (0.98) and the next fall come before that move
        orb.setDeltaMovement((random.nextFloat() - random.nextFloat()) * 0.2F / 0.98D, (0.2F + 0.03D) / 0.98D,
                (random.nextFloat() - random.nextFloat()) * 0.2F / 0.98D);
        org.kylebeep.legacyconnector.core.LavaHop.fizz(orb);
    }

    @HostOverride
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        try {
            // 1.7.10 called onEntityWalking once per step (when distanceWalkedModified passed nextStepDistance, with the step sound); the
            // modern stepOn runs on every move on the block, gravity's nudge of an entity standing still included, so a block that dings
            // or acts per step (ChromatiCraft's crystal blocks) did it every tick
            if (!org.kylebeep.legacyconnector.core.entity.Footsteps.stepped(entity)) return;
            legacy.onEntityWalking(world(level), pos.getX(), pos.getY(), pos.getZ(), EntityBridge.wrap(entity));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onEntityWalking", legacy, e, null);
        }
    }

    @HostOverride
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float distance) {
        try {
            legacy.onFallenUpon(world(level), pos.getX(), pos.getY(), pos.getZ(), EntityBridge.wrap(entity), distance);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onFallenUpon", legacy, e, null);
        }
        host.mcc$super$fallOn(level, state, pos, entity, distance);
    }

    /** See {@link org.kylebeep.legacyconnector.core.OwnToolRule}. */
    boolean rightTool(BlockState state, net.minecraft.world.item.ItemStack tool) {
        if (!bound.ownToolRule) return false;
        try {
            return legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.isToolEffective(ItemStack.mcc$wrap(tool), legacy, meta(state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isToolEffective", legacy, e, null);
            return false;
        }
    }

    @HostOverride
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter getter, BlockPos pos) {
        try {
            if ((bound.customHardness || bound.toolAsked || !SCRIPT_HARDNESS.isEmpty() && SCRIPT_HARDNESS.contains(legacy)) && getter instanceof LevelAccessor level) {
                return legacy.getPlayerRelativeBlockHardness(player(player), world(level), pos.getX(), pos.getY(), pos.getZ());
            }
            return host.mcc$super$getDestroyProgress(state, player, getter, pos);
        } catch (RuntimeException | LinkageError e) {
            return LegacyCall.failed("getPlayerRelativeBlockHardness", legacy, e, host.mcc$super$getDestroyProgress(state, player, getter, pos));
        }
    }

    // ------------------------------------------------------------------ redstone

    @HostOverride
    protected boolean isSignalSource(BlockState state) {
        return legacy.canProvidePower();
    }

    @HostOverride
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        try {
            return legacy.isProvidingWeakPower(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), direction.get3DDataValue());
        } catch (RuntimeException | LinkageError e) {
            return LegacyCall.failed("isProvidingWeakPower", legacy, e, 0);
        }
    }

    @HostOverride
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        try {
            return legacy.isProvidingStrongPower(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), direction.get3DDataValue());
        } catch (RuntimeException | LinkageError e) {
            return LegacyCall.failed("isProvidingStrongPower", legacy, e, 0);
        }
    }

    @HostOverride
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return legacy.hasComparatorInputOverride();
    }

    @HostOverride
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        try {
            return legacy.getComparatorInputOverride(world(level), pos.getX(), pos.getY(), pos.getZ(), 0);
        } catch (RuntimeException | LinkageError e) {
            return LegacyCall.failed("getComparatorInputOverride", legacy, e, 0);
        }
    }

    // ------------------------------------------------------------------ shape and rendering

    /**
     * A render id outside the vanilla ones (above 41, or negative: mods write -2 as well as -1) with no ISimpleBlockRenderingHandler behind it
     * draws nothing in 1.7.10 (BiblioCraft gives its tile-entity-rendered blocks such ids): the block is invisible, not a cube over the tile's model.
     */
    public static boolean drawnByNobody(int type) {
        // 0 to 41 are the shapes RenderBlocks drew itself; every other id (a mod's, or a negative one other than -1, as Wintercraft's
        // snow globe uses -2 for a block drawn only by its tile entity renderer) went to FML's handlers, which drew nothing without one
        if (type >= 0 && type <= 41) return false;
        try {
            return legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$blockHandler(type) == null;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("drawnByNobody", LegacyBlockAdapter.class, e, null);
            return false;
        }
    }

    /**
     * 1.7.10 dimmed light passing through a block by its light opacity alone ({@code World.computeLightValue}, {@code Chunk.generateSkylightMap}).
     * {@code isOpaqueCube} only gave the number Block's constructor starts with, 255 or 0: an opaque cube with a smaller one (a generator drawn
     * inside a full cube, a goblet that never said it is no cube) lets light in. Neighbours were shaded by its ambient
     * occlusion value; the modern defaults derive both from the block's shape, so full-sized non-opaque blocks (Thaumcraft's crystals and banners) cast shadows.
     */
    @HostOverride
    protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        // 1.7.10 stairs and half slabs are opaque to light yet lit by their neighbours (useNeighborBrightness); the modern way is light that
        // passes the empty part of the cell, as vanilla's do: left opaque, the cell stayed dark and so did the step faces inside it
        if (neighborLit()) return 0;
        try {
            if (bound.dynamicOpacity && (level != net.minecraft.world.level.EmptyBlockGetter.INSTANCE || !opacityByPlace(state))) {
                // Forge's getLightOpacity(world, x, y, z), which 1.7.10's light engine asked: blocks keyed by metadata answer it per variant
                // (Thaumcraft's amber dims light, its warded glass does not). Vanilla caches the answer per state over an empty getter, so
                // the state asked about is what the legacy code reads back.
                BlockGetter view = org.kylebeep.legacyconnector.core.LightViews.forQuery(state, level, pos);
                if (view != null) {
                    int there = legacy.getLightOpacity(BlockAccessView.of(view), pos.getX(), pos.getY(), pos.getZ());
                    return keepsGameLight(there) ? host.mcc$super$getLightBlock(state, org.kylebeep.legacyconnector.core.LightViews.forGame(state, level, pos), pos) : Math.min(15, Math.max(0, there));
                }
            }
            int own = legacy.getLightOpacity();
            return keepsGameLight(own) ? host.mcc$super$getLightBlock(state, org.kylebeep.legacyconnector.core.LightViews.forGame(state, level, pos), pos) : Math.min(15, Math.max(0, own));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getLightBlock", legacy, e, null);
            return host.mcc$super$getLightBlock(state, org.kylebeep.legacyconnector.core.LightViews.forGame(state, level, pos), pos);
        }
    }

    /**
     * Light that depends on the metadata or the tile entity ({@code getLightValue(IBlockAccess, x, y, z)}): the block properties only
     * hold the plain {@code getLightValue()}, so RotaryCraft's floodlight beam and ChromatiCraft's crystals gave no light.
     */
    @HostOverride
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        if (!bound.dynamicLight || level == null || pos == null) return host.mcc$super$getLightEmission(state, level, pos);
        BlockGetter view = org.kylebeep.legacyconnector.core.LightViews.forQuery(state, level, pos);
        if (view == null) return host.mcc$super$getLightEmission(state, level, pos);
        try {
            return Math.min(15, Math.max(0, legacy.getLightValue(BlockAccessView.of(view), pos.getX(), pos.getY(), pos.getZ())));
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            LegacyCall.failed("getLightEmission", legacy, e, null);
            return host.mcc$super$getLightEmission(state, level, pos);
        }
    }

    /** Whether it says by place how much light it takes, for a state with a tile entity; every other state's answer is kept with the state. */
    public boolean opacityByPlace(BlockState state) {
        return bound.dynamicOpacity && state.hasBlockEntity();
    }

    /** Whether the light this block gives can change without its block state changing ({@code getLightValue(IBlockAccess, x, y, z)}). */
    public boolean dynamicLight() {
        return bound.dynamicLight;
    }

    @HostOverride
    public boolean hasDynamicLightEmission(BlockState state) {
        return bound.dynamicLight || host.mcc$super$hasDynamicLightEmission(state);
    }

    @HostOverride
    protected boolean propagatesSkylightDown(BlockState state, BlockGetter level, BlockPos pos) {
        if (!state.getFluidState().isEmpty()) return host.mcc$super$propagatesSkylightDown(state, org.kylebeep.legacyconnector.core.LightViews.forGame(state, level, pos), pos);
        try {
            int own = legacy.getLightOpacity();
            return keepsGameLight(own) ? host.mcc$super$propagatesSkylightDown(state, org.kylebeep.legacyconnector.core.LightViews.forGame(state, level, pos), pos) : own == 0;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("propagatesSkylightDown", legacy, e, null);
            return host.mcc$super$propagatesSkylightDown(state, org.kylebeep.legacyconnector.core.LightViews.forGame(state, level, pos), pos);
        }
    }

    /** An opaque cube that takes all light, as almost every one does: the game's answer goes by its shape. */
    private boolean keepsGameLight(int opacity) {
        return opacity >= 15 && legacy.isOpaqueCube();
    }

    private boolean neighborLit() {
        if (legacy.isOpaqueCube()) return false;
        // a half slab that keeps the opacity of its constructor: 1.7.10 lit it from the cell below without the flag (Block.getMixedBrightnessForBlock)
        return legacy.getUseNeighborBrightness() || !bound.dynamicOpacity && legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockSlab
                && legacy.getLightOpacity() >= 15;
    }

    @HostOverride
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return legacy != null && neighborLit() || host.mcc$super$useShapeForLightOcclusion(state);
    }

    @HostOverride
    protected VoxelShape getOcclusionShape(BlockState state, BlockGetter level, BlockPos pos) {
        if (legacy == null || !neighborLit()) return host.mcc$super$getOcclusionShape(state, level, pos);
        // asked without a world (the state cache): the closed half of a stair or slab follows from its metadata
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockStairs) return (meta(state) & 4) != 0 ? UPPER_HALF : LOWER_HALF;
        if (legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockSlab) return (meta(state) & 8) != 0 ? UPPER_HALF : LOWER_HALF;
        return Shapes.empty();
    }

    private static final VoxelShape LOWER_HALF = Shapes.box(0, 0, 0, 1, 0.5, 1);
    private static final VoxelShape UPPER_HALF = Shapes.box(0, 0.5, 0, 1, 1, 1);

    @HostOverride
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        try {
            // the original goes by renderAsNormalBlock, not by isOpaqueCube: a machine of a solid material that is no opaque cube darkens the ground at its
            // foot too, while a glass of an opaque material (warded glass) says itself that it is no normal block
            return legacy.getAmbientOcclusionLightValue();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getShadeBrightness", legacy, e, null);
            return host.mcc$super$getShadeBrightness(state, level, pos);
        }
    }

    @HostOverride
    protected RenderShape getRenderShape(BlockState state) {
        int type;
        try {
            type = legacy.getRenderType();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getRenderShape", legacy, e, null);
            // Called by resource reloading and rendering; a throwing legacy block must not abort either.
            return RenderShape.MODEL;
        }
        // Drawn by its tile entity only (a model of its own, as rails laid over several blocks are): "nothing here" would hide it from minimaps, which
        // 1.7.10's drew it on, and take the bits that fly off when it is hit or run over, which 1.7.10 made for every block that is not air.
        if (type == -1 || drawnByNobody(type)) return movesTileEntity(state) ? RenderShape.ENTITYBLOCK_ANIMATED : RenderShape.INVISIBLE;
        // 22 = chest: drawn entirely by the tile entity renderer.
        return type == 22 ? RenderShape.ENTITYBLOCK_ANIMATED : RenderShape.MODEL;
    }

    /**
     * The mod's own selection box. RenderGlobal.drawSelectionBox let the block set its bounds for the position first: one block class with several sizes
     * answers from them (ChromatiCraft's plants), and would give the bounds of the plant that was asked before. The caller holds the block's lock.
     */
    static AxisAlignedBB selectionBox(Block legacy, World world, int x, int y, int z) {
        legacy.setBlockBoundsBasedOnState(world, x, y, z);
        return legacy.getSelectedBoundingBoxFromPool(world, x, y, z);
    }

    @HostOverride
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (level instanceof ReadyChunksView line) level = line.level();
        // air and liquids are never targeted (1.7.10's canCollideCheck): a mod fluid (Thaumcraft's purifying fluid) broke at a click
        if (legacy.getMaterial() == Material.air || legacy.getMaterial().isLiquid()) return Shapes.empty();
        if (bound.ownRaycast && context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext entityContext
                && entityContext.getEntity() instanceof net.minecraft.world.entity.player.Player player && level instanceof net.minecraft.world.level.Level l) {
            VoxelShape part = targetedPart(l, pos, player, false);
            if (part != null) return part;
        }
        LegacyRayContext trace = context instanceof LegacyRayContext t ? t : null;
        if (trace != null && bound.tracedByMods) {
            VoxelShape met = askedByTrace(trace, pos);
            if (met != null) return met;
        }
        if (bound.selectedBox && !bound.ownRaycast && level instanceof LevelAccessor acc) {
            VoxelShape met = tracedBounds(trace != null ? trace.world : world(acc), pos);
            if (met != null) return met;
        }
        if (trace == null && bound.selectedBox && bound.ownRaycast && level instanceof LevelAccessor acc) {
            // asked without a player, whose look the block's own trace answers above: the selection box, since such a block (a cable) may leave its bounds full
            synchronized (legacy) {
                int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
                try {
                    AxisAlignedBB box = selectionBox(legacy, world(acc), pos.getX(), pos.getY(), pos.getZ());
                    if (box != null) {
                        VoxelShape selected = Shapes.create(Math.max(0, box.minX - pos.getX()), Math.max(0, box.minY - pos.getY()), Math.max(0, box.minZ - pos.getZ()),
                                Math.min(1, box.maxX - pos.getX()), Math.min(1, box.maxY - pos.getY()), Math.min(1, box.maxZ - pos.getZ()));
                        if (!selected.isEmpty()) return selected;
                    }
                } catch (RuntimeException | LinkageError e) {
                    shapeFailure(e);
                } finally {
                    org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
                }
            }
        }
        if (!bound.dynamicBounds) {
            Settled settled = bound.settled;
            if (settled != null) return settled.shape;
            int m = meta(state);
            VoxelShape s = m < 16 ? bound.staticShapes[m] : bound.highShapes.get(m);
            if (s == null) {
                s = boundsShape();
                if (m < 16) bound.staticShapes[m] = s;
                else bound.highShapes.put(m, s);
            }
            return s;
        }
        // No world at all (a state cache built at resource load, e.g. MoreCulling's): legacy code that walks neighbours (Booze's grape vine) can loop forever on it
        // (a mod's trace has one, whatever view of it the clip reads)
        if (trace == null && !(level instanceof net.minecraft.world.level.LevelReader) && !org.kylebeep.legacyconnector.core.LightViews.hasLitChunks(level)) return Shapes.block();
        synchronized (legacy) {
            int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
            try {
                legacy.setBlockBoundsBasedOnState(trace != null ? trace.world : BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ());
                return boundsShape();
            } catch (RuntimeException | LinkageError e) {
                // Shapes are also computed without a world (state cache init, worldgen) where legacy code expects its
                // tile entity; a full block is the safe answer there.
                shapeFailure(e);
                return Shapes.block();
            } finally {
                org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
            }
        }
    }

    /**
     * What {@code Block.collisionRayTrace} met of a block with a selection box of its own: the bounds, never that box, which was only drawn. It was asked for
     * the outline in every frame, and what it left in the bounds was there for the next trace, which first let the block set them for the position. Null when
     * the block cannot be asked.
     */
    private VoxelShape tracedBounds(World world, BlockPos pos) {
        synchronized (legacy) {
            int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
            try {
                selectionBox(legacy, world, pos.getX(), pos.getY(), pos.getZ());
                legacy.setBlockBoundsBasedOnState(world, pos.getX(), pos.getY(), pos.getZ());
                return boundsShape();
            } catch (RuntimeException | LinkageError e) {
                shapeFailure(e);
                return null;
            } finally {
                org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
            }
        }
    }

    /** The selection box relative to the block, however far it leaves the cell; null when there is none to see. */
    private VoxelShape selectionShape(World world, BlockPos pos) {
        synchronized (legacy) {
            int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
            try {
                AxisAlignedBB box = selectionBox(legacy, world, pos.getX(), pos.getY(), pos.getZ());
                if (box == null) return null;
                double x1 = box.minX - pos.getX(), y1 = box.minY - pos.getY(), z1 = box.minZ - pos.getZ();
                double x2 = box.maxX - pos.getX(), y2 = box.maxY - pos.getY(), z2 = box.maxZ - pos.getZ();
                return reachable(x1, y1, z1, x2, y2, z2) ? Shapes.create(x1, y1, z1, x2, y2, z2) : null;
            } catch (RuntimeException | LinkageError e) {
                shapeFailure(e);
                return null;
            } finally {
                org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
            }
        }
    }

    /** The block's own {@code collisionRayTrace} for a mod's {@code World.rayTraceBlocks}; null when it failed (the block's bounds then stand). */
    private VoxelShape askedByTrace(LegacyRayContext trace, BlockPos pos) {
        try {
            return trace.ask(pos, (from, to) -> ownTrace(trace.world, pos, from, to, () -> {}));
        } catch (RuntimeException | LinkageError e) {
            shapeFailure(e);
            return null;
        }
    }

    /** Asks the block's own trace under its lock. {@code whenMet} runs while the bounds are those the trace left; they are put back afterwards. */
    private legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition ownTrace(World world, BlockPos pos, net.minecraft.world.phys.Vec3 from,
            net.minecraft.world.phys.Vec3 to, Runnable whenMet) {
        var start = legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(from.x, from.y, from.z);
        var end = legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(to.x, to.y, to.z);
        synchronized (legacy) {
            double x1 = legacy.getBlockBoundsMinX(), y1 = legacy.getBlockBoundsMinY(), z1 = legacy.getBlockBoundsMinZ();
            double x2 = legacy.getBlockBoundsMaxX(), y2 = legacy.getBlockBoundsMaxY(), z2 = legacy.getBlockBoundsMaxZ();
            int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
            try {
                var hit = legacy.collisionRayTrace(world, pos.getX(), pos.getY(), pos.getZ(), start, end);
                if (hit != null) whenMet.run();
                return hit;
            } finally {
                org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
                legacy.setBlockBounds((float) x1, (float) y1, (float) z1, (float) x2, (float) y2, (float) z2);
            }
        }
    }

    /**
     * The block's own answer to a look from {@code eye} that the game says ended at {@code hit}, when it has more in it than such a result: an object of a mod's
     * class, the part that was hit. 1.7.10 kept the object the block made ({@code Minecraft.objectMouseOver}) and gave it to the highlight event,
     * {@code getPickBlock} and {@code addHitEffects}; mods cast it. Null otherwise.
     */
    public legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition ownHit(Level level, net.minecraft.world.phys.BlockHitResult hit, net.minecraft.world.phys.Vec3 eye) {
        BlockPos pos = hit.getBlockPos();
        var to = bound.ownRaycast && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? org.kylebeep.legacyconnector.core.TraceContext.through(eye, hit.getLocation()) : null;
        if (to == null) return null;
        try {
            var from = org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, eye);
            to = org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, to);
            var own = ownTrace(world(level), pos, org.kylebeep.legacyconnector.core.TraceContext.entry(pos, from, to), to, () -> {});
            if (own == null || own.typeOfHit != legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.MovingObjectType.BLOCK
                    || own.blockX != pos.getX() || own.blockY != pos.getY() || own.blockZ != pos.getZ()) return null;
            return own.getClass() != legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.class || own.subHit != -1 || own.hitInfo != null ? own : null;
        } catch (RuntimeException | LinkageError e) {
            shapeFailure(e);
            return null;
        }
    }

    /**
     * What an arrow, a thrown thing or a fireball of the game meets on its way through a block with a trace of its own: 1.7.10 traced their step with
     * {@code World.func_147447_a}, which asked the block. Such an entity never collides by its box, so its step is the line. Null when the block cannot be asked.
     */
    private VoxelShape metInFlight(Level level, BlockPos pos, Entity flying) {
        var from = org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, flying.position());
        var to = org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, flying.position().add(flying.getDeltaMovement()));
        VoxelShape[] left = new VoxelShape[1];
        try {
            var hit = ownTrace(world(level), pos, org.kylebeep.legacyconnector.core.TraceContext.entry(pos, from, to), to, () -> left[0] = boundsShape());
            if (hit == null) return Shapes.empty();
            return org.kylebeep.legacyconnector.core.TraceContext.hitPart(pos, left[0], from, to, hit.hitVec == null ? null : hit.hitVec.mcc$modern(), hit.sideHit);
        } catch (RuntimeException | LinkageError e) {
            shapeFailure(e);
            return null;
        }
    }

    /**
     * What the player's crosshair targets in a multipart block: the part the block's own {@code collisionRayTrace} hits along the player's look (the bounds it leaves are the
     * part's), so a ray through the empty part of the cell reaches the block behind (a second wire is placed against a wall that already carries one). Empty when the ray meets
     * no part, null when the block cannot be asked (the ordinary shape then applies). Where the bounds it leaves are not those of the hit, the click goes by the
     * hit; {@code drawn}: the outline, which 1.7.10 drew by the bounds all the same.
     */
    private VoxelShape targetedPart(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player, boolean drawn) {
        var eye = player.getEyePosition();
        var look = level.isClientSide ? player.getViewVector(1.0F) : player.getLookAngle(); // the server's items look where the body does
        double reach = player.blockInteractionRange() + 1.0;
        var end = eye.add(look.scale(reach));
        // in the block's own frame: a block on a ship is stored in the ship's plot, the player looks at it from the world (see WorldPositions)
        eye = org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, eye);
        end = org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, end);
        var from = legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(eye.x, eye.y, eye.z);
        var to = legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(end.x, end.y, end.z);
        synchronized (legacy) {
            double x1 = legacy.getBlockBoundsMinX(), y1 = legacy.getBlockBoundsMinY(), z1 = legacy.getBlockBoundsMinZ();
            double x2 = legacy.getBlockBoundsMaxX(), y2 = legacy.getBlockBoundsMaxY(), z2 = legacy.getBlockBoundsMaxZ();
            int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
            try {
                var hit = legacy.collisionRayTrace(world(level), pos.getX(), pos.getY(), pos.getZ(), from, to);
                if (hit == null) return Shapes.empty();
                // 1.7.10 outlined the selection box asked for right after the ray trace; a block that answers one from its tile entity
                // (IC2's cables) leaves its own bounds at the full cube
                if (bound.selectedBox) {
                    AxisAlignedBB box = selectionBox(legacy, world(level), pos.getX(), pos.getY(), pos.getZ());
                    if (box != null) {
                        // a block of a larger door answers the whole door's box: where the look meets it, that is the target and the outline
                        VoxelShape whole = wholeSelection(box, pos, eye, end);
                        if (whole != null) {
                            // today's server refuses a click further than a block from the middle of the block it names, 1.7.10 did not: name the cell the
                            // look meets the box in when it is one of the same door, else keep to this block's own part of the box
                            BlockPos met = meetingCell(box, eye, end);
                            if (met == null || met.equals(pos)) return whole;
                            if (level.getBlockState(met).getBlock() == level.getBlockState(pos).getBlock()
                                    && sameBox(box, selectionBox(legacy, world(level), met.getX(), met.getY(), met.getZ()))) return Shapes.empty();
                            if (clickAccepted(box, pos, eye, end)) return whole;
                        }
                        VoxelShape selected = Shapes.create(Math.max(0, box.minX - pos.getX()), Math.max(0, box.minY - pos.getY()), Math.max(0, box.minZ - pos.getZ()),
                                Math.min(1, box.maxX - pos.getX()), Math.min(1, box.maxY - pos.getY()), Math.min(1, box.maxZ - pos.getZ()));
                        if (!selected.isEmpty()) return selected;
                    }
                }
                double minX = legacy.getBlockBoundsMinX(), minY = legacy.getBlockBoundsMinY(), minZ = legacy.getBlockBoundsMinZ();
                double maxX = legacy.getBlockBoundsMaxX(), maxY = legacy.getBlockBoundsMaxY(), maxZ = legacy.getBlockBoundsMaxZ();
                if (maxX <= minX || maxY <= minY || maxZ <= minZ) return null;
                VoxelShape left = clampedBox(minX, minY, minZ, maxX, maxY, maxZ, 1);
                if (drawn) return left;
                VoxelShape part = org.kylebeep.legacyconnector.core.TraceContext.hitPart(pos, left, eye, end, hit.hitVec == null ? null : hit.hitVec.mcc$modern(), hit.sideHit);
                return part == null ? left : part;
            } catch (RuntimeException | LinkageError e) {
                shapeFailure(e);
                return null;
            } finally {
                org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
                legacy.setBlockBounds((float) x1, (float) y1, (float) z1, (float) x2, (float) y2, (float) z2);
            }
        }
    }

    /** See {@link org.kylebeep.legacyconnector.core.DrawnWhole}. */
    VoxelShape drawnWhole(Level level, BlockPos pos, Player player) {
        if (!bound.ownRaycast && !bound.selectedBox || legacy.getMaterial() == Material.air || legacy.getMaterial().isLiquid()) return null;
        if (bound.selectedBox) {
            return bound.ownRaycast ? null : org.kylebeep.legacyconnector.core.DrawnWhole.differing(selectionShape(world(level), pos), tracedBounds(world(level), pos));
        }
        return org.kylebeep.legacyconnector.core.DrawnWhole.differing(targetedPart(level, pos, player, true), targetedPart(level, pos, player, false));
    }

    /** How far a selection box may reach out of its block's cell, in blocks. */
    private static final double SELECTION_REACH = 8;

    /**
     * A selection box (world coordinates) that leaves its block's cell, relative to the block, when the look from {@code eye} to {@code end} meets it: 1.7.10 drew it
     * whole and hit it through every cell whose block answers it (a 2x2 hatch lies in one layer of its 2x3x2 cells). Null for a box inside the cell, or one not met.
     */
    static VoxelShape wholeSelection(AxisAlignedBB box, BlockPos pos, net.minecraft.world.phys.Vec3 eye, net.minecraft.world.phys.Vec3 end) {
        double x1 = box.minX - pos.getX(), y1 = box.minY - pos.getY(), z1 = box.minZ - pos.getZ();
        double x2 = box.maxX - pos.getX(), y2 = box.maxY - pos.getY(), z2 = box.maxZ - pos.getZ();
        if (x1 >= 0 && y1 >= 0 && z1 >= 0 && x2 <= 1 && y2 <= 1 && z2 <= 1 || !reachable(x1, y1, z1, x2, y2, z2)) return null;
        var modern = new net.minecraft.world.phys.AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
        if (!modern.contains(eye) && modern.clip(eye, end).isEmpty()) return null;
        return Shapes.create(x1, y1, z1, x2, y2, z2);
    }

    private static net.minecraft.world.phys.AABB modern(AxisAlignedBB box) {
        return new net.minecraft.world.phys.AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
    }

    /** See {@link org.kylebeep.legacyconnector.core.WholeBox#meetingCell}. */
    static BlockPos meetingCell(AxisAlignedBB box, net.minecraft.world.phys.Vec3 eye, net.minecraft.world.phys.Vec3 end) {
        return org.kylebeep.legacyconnector.core.WholeBox.meetingCell(modern(box), eye, end);
    }

    /** See {@link org.kylebeep.legacyconnector.core.WholeBox#clickAccepted}. */
    static boolean clickAccepted(AxisAlignedBB box, BlockPos pos, net.minecraft.world.phys.Vec3 eye, net.minecraft.world.phys.Vec3 end) {
        return org.kylebeep.legacyconnector.core.WholeBox.clickAccepted(modern(box), pos, eye, end);
    }

    private static boolean sameBox(AxisAlignedBB a, AxisAlignedBB b) {
        return b != null && a.minX == b.minX && a.minY == b.minY && a.minZ == b.minZ && a.maxX == b.maxX && a.maxY == b.maxY && a.maxZ == b.maxZ;
    }

    /** A box (relative to the block) with a volume, not further than {@link #SELECTION_REACH} from the cell. */
    private static boolean reachable(double x1, double y1, double z1, double x2, double y2, double z2) {
        return x2 > x1 && y2 > y1 && z2 > z1 && x1 >= -SELECTION_REACH && y1 >= -SELECTION_REACH && z1 >= -SELECTION_REACH
                && x2 <= 1 + SELECTION_REACH && y2 <= 1 + SELECTION_REACH && z2 <= 1 + SELECTION_REACH;
    }

    /** True when the block's legacy selection box is none or empty: the shape stays targetable (ray traces use the bounds) but no outline is drawn. */
    public boolean hidesOutline(BlockGetter level, BlockPos pos) {
        if (!bound.selectedBox || !(level instanceof LevelAccessor acc)) return false;
        synchronized (legacy) {
            int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
            try {
                AxisAlignedBB box = selectionBox(legacy, world(acc), pos.getX(), pos.getY(), pos.getZ());
                if (box == null) return !bound.ownRaycast;
                if (reachable(box.minX - pos.getX(), box.minY - pos.getY(), box.minZ - pos.getZ(),
                        box.maxX - pos.getX(), box.maxY - pos.getY(), box.maxZ - pos.getZ())) return false; // drawn: the target itself (wholeSelection) or drawnWhole
                return box.maxX - pos.getX() <= 0 || box.maxY - pos.getY() <= 0 || box.maxZ - pos.getZ() <= 0
                        || box.minX - pos.getX() >= 1 || box.minY - pos.getY() >= 1 || box.minZ - pos.getZ() >= 1
                        || box.maxX <= box.minX || box.maxY <= box.minY || box.maxZ <= box.minZ;
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("hidesOutline", legacy, e, null);
                return false;
            } finally {
                org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
            }
        }
    }

    private boolean reportedShapeFailure;

    private void shapeFailure(Throwable e) {
        LegacyCall.expectedFailure("shape", legacy, e, null);
        if (reportedShapeFailure) return;
        reportedShapeFailure = true;
        org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").debug("Legacy bounds of {} failed outside a world context: {}", legacy, e.toString());
    }

    private VoxelShape boundsShape() {
        double x1 = legacy.getBlockBoundsMinX(), y1 = legacy.getBlockBoundsMinY(), z1 = legacy.getBlockBoundsMinZ();
        double x2 = legacy.getBlockBoundsMaxX(), y2 = legacy.getBlockBoundsMaxY(), z2 = legacy.getBlockBoundsMaxZ();
        if (x1 <= 0 && y1 <= 0 && z1 <= 0 && x2 >= 1 && y2 >= 1 && z2 >= 1) return Shapes.block();
        // taller than the block is allowed (fences stand 1.5 high): Botania's altar is 1.25 high and watches for items resting on its top
        return clampedBox(x1, y1, z1, x2, y2, z2, 1.5);
    }

    /** Legacy bounds clamped to the block cell ({@code maxY} high); bounds wholly outside it (or inverted, NaN) leave nothing, where {@link Shapes#box} would throw. */
    private static VoxelShape clampedBox(double x1, double y1, double z1, double x2, double y2, double z2, double maxY) {
        x1 = Math.max(0, x1);
        y1 = Math.max(0, y1);
        z1 = Math.max(0, z1);
        x2 = Math.min(1, x2);
        y2 = Math.min(maxY, y2);
        z2 = Math.min(1, z2);
        if (!(x2 > x1 && y2 > y1 && z2 > z1)) return Shapes.empty();
        return Shapes.box(x1, y1, z1, x2, y2, z2);
    }

    @HostOverride
    protected VoxelShape getCollisionShape(BlockState state, BlockGetter getter, BlockPos pos, CollisionContext context) {
        if ((bound.ownRaycast || bound.selectedBox) && org.kylebeep.legacyconnector.core.TraceContext.flies(context) && getter instanceof Level flown
                && legacy.getMaterial() != Material.air && !legacy.getMaterial().isLiquid()) {
            Entity flying = ((net.minecraft.world.phys.shapes.EntityCollisionContext) context).getEntity();
            // only the arrow left out blocks without a collision box (EntityArrow asked func_147447_a so, EntityThrowable and EntityFireball asked for every block)
            if (flying instanceof net.minecraft.world.entity.projectile.AbstractArrow
                    && (!bound.hasCollision || bound.customCollisionBox && !hasBox(world(flown), pos))) return Shapes.empty();
            VoxelShape met = bound.ownRaycast ? metInFlight(flown, pos, flying) : tracedBounds(world(flown), pos);
            if (met != null) return met;
        }
        if ((bound.collisionList || bound.customCollisionBox) && !(context instanceof LegacyRayContext)) {
            var query = org.kylebeep.legacyconnector.core.BoxQuery.at(pos, AxisAlignedBB.class);
            LevelAccessor asked = query == null ? null : org.kylebeep.legacyconnector.core.LevelViews.of(getter);
            if (asked != null) return ownBoxes(query, asked, pos);
        }
        if (!bound.hasCollision) return Shapes.empty();
        if (context instanceof LegacyRayContext trace) {
            // ignoreBlockWithoutBoundingBox: 1.7.10 asked only whether there is a collision box, then traced the block as always
            return bound.customCollisionBox && !hasBox(trace.world, pos) ? Shapes.empty() : getShape(state, getter, pos, context);
        }
        if (getter instanceof ReadyChunksView line) getter = line.level();
        // a chunk or a mod's own view of a level (Sable's ship collision) reads the level it views (see LevelViews)
        LevelAccessor viewed = org.kylebeep.legacyconnector.core.LevelViews.of(getter);
        if (viewed == null) {
            // no world at all (a state-only query, Sable's physics voxels): the block's last collision in a world for this metadata,
            // which legacy blocks keyed by metadata answer exactly (an intangible ChromatiCraft relay stays intangible)
            int m = meta(state);
            VoxelShape known = m < 16 ? lastCollision[m] : null;
            if (known != null) return known;
        }
        VoxelShape shape = collisionShape(state, getter, viewed, pos, context);
        if (viewed != null && meta(state) < 16) lastCollision[meta(state)] = shape;
        return shape;
    }

    private boolean hasBox(World world, BlockPos pos) {
        synchronized (legacy) {
            int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
            try {
                return legacy.getCollisionBoundingBoxFromPool(world, pos.getX(), pos.getY(), pos.getZ()) != null;
            } catch (RuntimeException | LinkageError e) {
                shapeFailure(e);
                return true;
            } finally {
                org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
            }
        }
    }

    /**
     * The entity a collision query is for, as the legacy entity (1.7.10 passed it to {@code addCollisionBoxesToList}; a block that only collides
     * for some entities, such as a rope that is solid for a player holding it, answers nothing for null), or null without one.
     */
    private static legacyconnector.v1_7_10.net.minecraft.entity.Entity collidingEntity(CollisionContext context) {
        if (!(context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext ec) || ec.getEntity() == null) return null;
        try {
            return EntityBridge.wrap(ec.getEntity());
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
    }

    /** The last collision shape answered in a world, by metadata (see getCollisionShape). */
    private final VoxelShape[] lastCollision = new VoxelShape[16];

    /**
     * A block with per-position bounds keeps them in fields shared by every position. 1.7.10's client set them again for the looked-at
     * block every frame and for every rendered block, so a collision box read from those fields (the default getCollisionBoundingBoxFromPool,
     * or a mod's that reads minX..maxX) was usually the right one; here they are set for this position first. Caller holds the lock.
     */
    private void updateBounds(LevelAccessor level, BlockPos pos) {
        if (!bound.dynamicBounds) return;
        try {
            legacy.setBlockBoundsBasedOnState(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            shapeFailure(e); // the collision box is read from the bounds as they were
        }
    }

    private static final ClassValue<Boolean> OWN_BOXES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return org.kylebeep.legacyconnector.core.OwnBoxShape.hasRules(type, AxisAlignedBB.class, "calculateXOffset", "calculateYOffset", "calculateZOffset");
        }
    };

    /** A mod asks the world for the boxes in a box: the block puts its own into the list, as in 1.7.10, and there is no shape left to add. */
    private VoxelShape ownBoxes(org.kylebeep.legacyconnector.core.BoxQuery query, LevelAccessor level, BlockPos pos) {
        synchronized (legacy) {
            int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
            try {
                query.answer(() -> {
                    updateBounds(level, pos);
                    legacy.addCollisionBoxesToList((World) query.world, pos.getX(), pos.getY(), pos.getZ(), (AxisAlignedBB) query.mask, query.boxes,
                            (legacyconnector.v1_7_10.net.minecraft.entity.Entity) query.entity);
                });
                return Shapes.empty();
            } catch (RuntimeException | LinkageError e) {
                shapeFailure(e);
                return Shapes.block();
            } finally {
                org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
            }
        }
    }

    private VoxelShape collisionShape(BlockState state, BlockGetter level, LevelAccessor viewed, BlockPos pos, CollisionContext context) {
        if (bound.collisionList && viewed instanceof LevelAccessor acc) {
            // Several boxes (machines, frames): collect what the legacy block adds for a mask around the block.
            java.util.List<Object> boxes = new java.util.ArrayList<>();
            AxisAlignedBB mask = AxisAlignedBB.getBoundingBox(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1, pos.getX() + 2, pos.getY() + 2, pos.getZ() + 2);
            synchronized (legacy) {
                int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
                try {
                    updateBounds(acc, pos);
                    legacy.addCollisionBoxesToList(world(acc), pos.getX(), pos.getY(), pos.getZ(), mask, boxes, collidingEntity(context));
                } catch (RuntimeException | LinkageError e) {
                    shapeFailure(e);
                    return Shapes.block();
                } finally {
                    org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
                }
            }
            var shape = new org.kylebeep.legacyconnector.core.BoxShapes();
            boolean own = false;
            for (Object o : boxes) {
                if (!(o instanceof AxisAlignedBB b)) continue;
                own |= OWN_BOXES.get(b.getClass());
                shape.add(b.minX - pos.getX(), b.minY - pos.getY(), b.minZ - pos.getZ(), b.maxX - pos.getX(), b.maxY - pos.getY(), b.maxZ - pos.getZ());
            }
            if (!own) return shape.shape();
            // a turned box or a slope: Entity.moveEntity asked each box how far the entity may go
            return org.kylebeep.legacyconnector.core.OwnBoxShape.of(shape.shape(), pos, (axis, other, by) -> {
                AxisAlignedBB box = AxisAlignedBB.getBoundingBox(other.minX, other.minY, other.minZ, other.maxX, other.maxY, other.maxZ);
                double left = by;
                for (Object o : boxes) {
                    if (!(o instanceof AxisAlignedBB b)) continue;
                    left = switch (axis) {
                        case X -> b.calculateXOffset(box, left);
                        case Y -> b.calculateYOffset(box, left);
                        case Z -> b.calculateZOffset(box, left);
                    };
                }
                return left;
            });
        }
        Settled settled = bound.settled;
        if (settled != null && !bound.customCollisionBox) return settled.shape; // the default box is made of the bounds, which a draw may be changing now
        if (viewed instanceof LevelAccessor acc) {
            AxisAlignedBB box;
            synchronized (legacy) {
                int[] here = org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.enter();
                try {
                    updateBounds(acc, pos);
                    box = legacy.getCollisionBoundingBoxFromPool(world(acc), pos.getX(), pos.getY(), pos.getZ());
                } catch (RuntimeException | LinkageError e) {
                    shapeFailure(e);
                    return Shapes.block();
                } finally {
                    org.kylebeep.legacyconnector.core.worldgen.GenerationMonitors.leave(here);
                }
            }
            if (box == null) return Shapes.empty();
            // 1.7.10 collided with flat (zero-thickness) boxes, a floor with nothing under it (Aether II's aerclouds); the modern
            // voxel shapes drop boxes thinner than 1e-7, so such a box gets a hair of thickness
            double x1 = box.minX - pos.getX(), y1 = box.minY - pos.getY(), z1 = box.minZ - pos.getZ();
            double x2 = box.maxX - pos.getX(), y2 = box.maxY - pos.getY(), z2 = box.maxZ - pos.getZ();
            if (x2 - x1 < 0.002 && x2 >= x1) x2 = x1 + 0.002;
            if (y2 - y1 < 0.002 && y2 >= y1) y2 = y1 + 0.002;
            if (z2 - z1 < 0.002 && z2 >= z1) z2 = z1 + 0.002;
            return Shapes.create(x1, y1, z1, x2, y2, z2);
        }
        return getShape(state, level, pos, context);
    }

    // ------------------------------------------------------------------ Forge hooks

    /** 1.7.10 read the public {@code slipperiness} field each time something moved over the block, so a mod may change it at any time. */
    @HostOverride
    public float getFriction(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        return legacy.slipperiness;
    }

    @HostOverride
    public int getFlammability(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        try {
            return legacy.getFlammability(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(),
                    legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.getOrientation(direction.get3DDataValue()));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getFlammability", legacy, e, null);
            return 0;
        }
    }

    @HostOverride
    public int getFireSpreadSpeed(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        try {
            return legacy.getFireSpreadSpeed(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(),
                    legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.getOrientation(direction.get3DDataValue()));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getFireSpreadSpeed", legacy, e, null);
            return 0;
        }
    }

    @HostOverride
    public boolean isFlammable(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return getFlammability(state, level, pos, direction) > 0;
    }

    @HostOverride
    public boolean isLadder(BlockState state, LevelReader level, BlockPos pos, LivingEntity entity) {
        if (!bound.ladder) return host.mcc$super$isLadder(state, level, pos, entity);
        try {
            return legacy.isLadder(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), (EntityLivingBase) EntityBridge.wrap(entity));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isLadder", legacy, e, null);
            return false;
        }
    }

    @HostOverride
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest,
            net.minecraft.world.level.material.FluidState fluid) {
        if (!level.isClientSide) harvested(level, pos, state, player);
        if (!bound.customRemoval) return host.mcc$super$onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        try {
            return legacy.removedByPlayer(World.mcc$wrap(level), (EntityPlayer) EntityBridge.wrap(player), pos.getX(), pos.getY(), pos.getZ(), willHarvest);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onDestroyedByPlayer", legacy, e, null);
            return host.mcc$super$onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
    }

    @HostOverride
    public net.neoforged.neoforge.common.util.TriState canSustainPlant(BlockState state, BlockGetter level, BlockPos pos, Direction facing,
            BlockState plant) {
        if (!bound.sustainsPlants) return host.mcc$super$canSustainPlant(state, level, pos, facing, plant);
        legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable plantable;
        if (plant.getBlock() instanceof LegacyBlockAdapter adapter) {
            if (!(adapter.legacy() instanceof legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable p)) return host.mcc$super$canSustainPlant(state, level, pos, facing, plant);
            plantable = p;
        } else {
            // a modern plant (vanilla crops, saplings, flowers) on a legacy soil: the soil's rule answers for it as for a legacy plant of that kind
            plantable = ModernPlant.of(plant);
            if (plantable == null) return host.mcc$super$canSustainPlant(state, level, pos, facing, plant);
        }
        try {
            boolean ok = legacy.canSustainPlant(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(),
                    legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.getOrientation(facing.get3DDataValue()), plantable);
            return ok ? net.neoforged.neoforge.common.util.TriState.TRUE : net.neoforged.neoforge.common.util.TriState.FALSE;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canSustainPlant", legacy, e, null);
            return net.neoforged.neoforge.common.util.TriState.DEFAULT;
        }
    }

    /** A modern plant block seen as the legacy {@code IPlantable} a soil's {@code canSustainPlant} asks about. */
    private static final class ModernPlant implements legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable {
        private final BlockState plant;
        private final legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType type;

        private ModernPlant(BlockState plant, legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType type) {
            this.plant = plant;
            this.type = type;
        }

        static ModernPlant of(BlockState plant) {
            var block = plant.getBlock();
            if (block instanceof net.minecraft.world.level.block.NetherWartBlock) return new ModernPlant(plant, legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.Nether);
            if (block instanceof net.minecraft.world.level.block.CropBlock || block instanceof net.minecraft.world.level.block.StemBlock) {
                return new ModernPlant(plant, legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.Crop);
            }
            if (block instanceof net.minecraft.world.level.block.CactusBlock || block instanceof net.minecraft.world.level.block.DeadBushBlock) {
                return new ModernPlant(plant, legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.Desert);
            }
            if (block instanceof net.minecraft.world.level.block.SugarCaneBlock) return new ModernPlant(plant, legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.Beach);
            if (block instanceof net.minecraft.world.level.block.WaterlilyBlock) return new ModernPlant(plant, legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.Water);
            if (block instanceof net.minecraft.world.level.block.MushroomBlock) return new ModernPlant(plant, legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.Cave);
            if (block instanceof net.minecraft.world.level.block.BushBlock) return new ModernPlant(plant, legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType.Plains);
            return null;
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraftforge.common.EnumPlantType getPlantType(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            return type;
        }

        @Override
        public legacyconnector.v1_7_10.net.minecraft.block.Block getPlant(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            return BlockBridge.legacyBlock(plant);
        }

        @Override
        public int getPlantMetadata(legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess world, int x, int y, int z) {
            return 0;
        }
    }

    @HostOverride
    public void onBlockExploded(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (!bound.customExplosion) {
            host.mcc$super$onBlockExploded(state, level, pos, explosion);
            return;
        }
        try {
            legacy.onBlockExploded(World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(), legacyExplosion(level, explosion));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onBlockExploded", legacy, e, null);
            host.mcc$super$onBlockExploded(state, level, pos, explosion);
        }
    }

    /** The legacy {@code Explosion} of a modern one: its exploder (a creeper, TNT), centre and radius as the legacy hooks read them. */
    private static legacyconnector.v1_7_10.net.minecraft.world.Explosion legacyExplosion(Level level, net.minecraft.world.level.Explosion explosion) {
        return legacyconnector.v1_7_10.net.minecraft.world.Explosion.mcc$of(World.mcc$wrap(level), explosion);
    }

    /** Whether the mod says how well the block resists an explosion by the place or by who exploded (Forge's form asks the game's). */
    public static boolean ownResistance(Block legacy) {
        Class<?> E = legacyconnector.v1_7_10.net.minecraft.entity.Entity.class;
        return overrides(legacy, "getExplosionResistance", E, World.class, int.class, int.class, int.class, double.class, double.class, double.class)
                || overrides(legacy, "getExplosionResistance", E) || legacy instanceof legacyconnector.v1_6_4.net.minecraft.src.forge.ISpecialResistance;
    }

    /** The resistance with nobody exploding, for the block's fixed value: a mod that looks at the exploder may not expect that. */
    private static float restingResistance(Block legacy) {
        try {
            return legacy.getExplosionResistance(null);
        } catch (RuntimeException | LinkageError e) {
            return legacy.mcc$resistance() / 5.0F;
        }
    }

    /** The legacy block's answer for this explosion. */
    public static float resistance(Block legacy, Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        var center = explosion.center();
        var source = explosion.getDirectSourceEntity();
        return Math.max(0.0F, legacy.getExplosionResistance(source == null ? null : EntityBridge.wrap(source), World.mcc$wrap(level),
                pos.getX(), pos.getY(), pos.getZ(), center.x, center.y, center.z));
    }

    /**
     * Forge's {@code Block.getExplosionResistance(exploder, world, x, y, z, explosionX, explosionY, explosionZ)}, asked once per block an explosion's
     * ray passes (the modern damage calculator asks this per block too): the mod's answer for the exploder and the place, not the static value
     * registered at start-up. Unbreakable blocks keep their fixed value.
     */
    @HostOverride
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (!bound.explosionResistance || !(level instanceof Level l) || legacy.mcc$hardness() < 0) return host.mcc$super$getExplosionResistance(state, level, pos, explosion);
        try {
            return resistance(legacy, l, pos, explosion);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getExplosionResistance", legacy, e, null);
            return host.mcc$super$getExplosionResistance(state, level, pos, explosion);
        }
    }

    /** Forge's {@code Block.canDropFromExplosion(explosion)}: whether the exploded block drops its items (the layer asked nobody; TNT-proof ores, mines). */
    @HostOverride
    public boolean canDropFromExplosion(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (!bound.explosionDrops || !(level instanceof Level l)) return host.mcc$super$canDropFromExplosion(state, level, pos, explosion);
        try {
            return legacy.canDropFromExplosion(legacyExplosion(l, explosion));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canDropFromExplosion", legacy, e, null);
            return host.mcc$super$canDropFromExplosion(state, level, pos, explosion);
        }
    }

    /** Forge's {@code Block.getExpDrop(world, meta, fortune)}: the experience a broken block gives (ores, spawners), with the tool's fortune. */
    @HostOverride
    public int getExpDrop(BlockState state, LevelAccessor level, BlockPos pos, @javax.annotation.Nullable net.minecraft.world.level.block.entity.BlockEntity blockEntity,
            @javax.annotation.Nullable Entity breaker, net.minecraft.world.item.ItemStack tool) {
        if (!bound.expDrop) return host.mcc$super$getExpDrop(state, level, pos, blockEntity, breaker, tool);
        try {
            int fortune = 0;
            if (tool != null && !tool.isEmpty() && level instanceof Level l) {
                var enchants = l.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
                fortune = EnchantmentHelper.getItemEnchantmentLevel(enchants.getOrThrow(Enchantments.FORTUNE), tool);
            }
            return Math.max(0, legacy.getExpDrop(BlockAccessView.of(level), meta(state), fortune));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getExpDrop", legacy, e, null);
            return 0;
        }
    }

    /**
     * Forge's {@code Block.canConnectRedstone(world, x, y, z, side)}: redstone dust connects to the block when the mod says so (a wire runs to a machine
     * or a bus that is no signal source). {@code side} is the wire's direction of look in the legacy {@code Direction} numbering (0 south, 1 west, 2 north,
     * 3 east), -1 for the diagonal checks above and below: the modern {@code direction} is the same face, null for those.
     */
    @HostOverride
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, @javax.annotation.Nullable Direction direction) {
        if (!bound.redstoneConnect) return host.mcc$super$canConnectRedstone(state, level, pos, direction);
        try {
            int side = direction == null ? -1 : switch (direction) {
                case SOUTH -> 0;
                case WEST -> 1;
                case NORTH -> 2;
                case EAST -> 3;
                default -> -1;
            };
            return legacy.canConnectRedstone(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), side);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canConnectRedstone", legacy, e, null);
            return host.mcc$super$canConnectRedstone(state, level, pos, direction);
        }
    }

    /** Forge's {@code Block.shouldCheckWeakPower(world, x, y, z, side)}: whether the block passes on the strong power it gets from its neighbours. */
    @HostOverride
    public boolean shouldCheckWeakPower(BlockState state, net.minecraft.world.level.SignalGetter level, BlockPos pos, Direction direction) {
        if (!bound.checkWeakPower) return host.mcc$super$shouldCheckWeakPower(state, level, pos, direction);
        try {
            return legacy.shouldCheckWeakPower(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), direction.get3DDataValue());
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("shouldCheckWeakPower", legacy, e, null);
            return host.mcc$super$shouldCheckWeakPower(state, level, pos, direction);
        }
    }

    /**
     * Forge's {@code Block.rotateBlock(world, x, y, z, axis)} for a modern wrench or rotation request: a quarter turn about the vertical axis (clockwise
     * about up, counter-clockwise about down) is asked of the mod's own code, which changes the world itself; the state it leaves is the answer.
     */
    @HostOverride
    public BlockState rotate(BlockState state, LevelAccessor level, BlockPos pos, net.minecraft.world.level.block.Rotation rotation) {
        // rotate() is a query in the modern game (structure templates, schematics, Create contraptions and Sable ships ask it of virtual levels and of
        // states that are not at pos); the legacy method mutates the world. Run it only for the real server world, on its thread, for the state that
        // stands at pos; anything else gets the pure property rotation.
        if (!bound.customRotate || rotation == net.minecraft.world.level.block.Rotation.NONE || level == null || level.getClass() != ServerLevel.class
                || !((ServerLevel) level).getServer().isSameThread() || ((ServerLevel) level).getBlockState(pos) != state) {
            return host.mcc$super$rotate(state, level, pos, rotation);
        }
        Level l = (Level) level;
        try {
            World w = World.mcc$wrap(l);
            var axis = legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.getOrientation(
                    rotation == net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90 ? Direction.DOWN.get3DDataValue() : Direction.UP.get3DDataValue());
            boolean turned = legacy.rotateBlock(w, pos.getX(), pos.getY(), pos.getZ(), axis);
            if (turned && rotation == net.minecraft.world.level.block.Rotation.CLOCKWISE_180) legacy.rotateBlock(w, pos.getX(), pos.getY(), pos.getZ(), axis);
            return turned ? l.getBlockState(pos) : state;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("rotateBlock", legacy, e, null);
            return state;
        }
    }

    /** Forge's {@code Block.fillWithRain(world, x, y, z)}: rain falling on the block (a mod's cauldron fills). */
    @HostOverride
    public void handlePrecipitation(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.biome.Biome.Precipitation precipitation) {
        if (!bound.rainFill || precipitation != net.minecraft.world.level.biome.Biome.Precipitation.RAIN) {
            host.mcc$super$handlePrecipitation(state, level, pos, precipitation);
            return;
        }
        try {
            legacy.fillWithRain(World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("fillWithRain", legacy, e, null);
        }
    }

    @HostOverride
    public float getEnchantPowerBonus(BlockState state, LevelReader level, BlockPos pos) {
        if (!bound.enchantBonus || !(level instanceof LevelAccessor acc)) return host.mcc$super$getEnchantPowerBonus(state, level, pos);
        try {
            return legacy.getEnchantPowerBonus(world(acc), pos.getX(), pos.getY(), pos.getZ());
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getEnchantPowerBonus", legacy, e, null);
            return 0.0F;
        }
    }

    // ------------------------------------------------------------------ drops

    @HostOverride
    public boolean canHarvestBlock(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, Player player) {
        if (bound.customCanHarvest) {
            try {
                return legacy.canHarvestBlock(player(player), meta(state));
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("canHarvestBlock", legacy, e, null);
                // fall through to the default tool check
            }
        } else if (bound.toolAsked && player != null) {
            try {
                Boolean own = legacyconnector.v1_7_10.net.minecraftforge.common.ForgeHooks.mcc$toolHarvests(legacy, player(player), meta(state));
                if (own != null) return own;
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getHarvestTool", legacy, e, null);
            }
        }
        return host.mcc$super$canHarvestBlock(state, level, pos, player);
    }

    @HostOverride
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, net.minecraft.world.level.block.entity.BlockEntity be,
            net.minecraft.world.item.ItemStack tool) {
        if (bound.customHarvest && level instanceof ServerLevel) {
            try {
                legacy.harvestBlock(World.mcc$wrap(level), (EntityPlayer) EntityBridge.wrap(player), pos.getX(), pos.getY(), pos.getZ(), meta(state));
                ownExperience((ServerLevel) level, player, pos, state, be, tool);
                return;
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("playerDestroy", legacy, e, null);
                if (DROP_FAILURES.add(legacy.getClass())) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("harvestBlock of {} failed at {}; using the plain drops", legacy.getClass().getName(), pos, e);
            }
        }
        host.mcc$super$playerDestroy(level, player, pos, state, be, tool);
        player.causeFoodExhaustion(HARVEST_EXHAUSTION - 0.005F); // the game's own playerDestroy took 0.005
    }

    /** See {@link org.kylebeep.legacyconnector.core.SilkExperience}. */
    Integer refusedSilkExperience(ServerLevel level, Player player, BlockPos pos, BlockState state, net.minecraft.world.level.block.entity.BlockEntity be,
            net.minecraft.world.item.ItemStack tool) {
        if (!bound.expDrop) return null;
        try {
            if (legacy.canSilkHarvest(World.mcc$wrap(level), player(player), pos.getX(), pos.getY(), pos.getZ(), meta(state))) return null;
            return getExpDrop(state, level, pos, be, player, tool);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canSilkHarvest", legacy, e, null);
            return null;
        }
    }

    /** 1.7.10 dropped the experience after harvestBlock, whoever dropped the items: what the break event answered, by default the block's getExpDrop without silk touch. */
    private void ownExperience(ServerLevel level, Player player, BlockPos pos, BlockState state, net.minecraft.world.level.block.entity.BlockEntity be,
            net.minecraft.world.item.ItemStack tool) {
        try {
            World world = World.mcc$wrap(level);
            int exp = org.kylebeep.legacyconnector.core.BreakExperience.due(level, pos, () -> {
                if (!bound.expDrop || org.kylebeep.legacyconnector.core.BreakExperience.silkTouch(level, tool)
                        && legacy.canSilkHarvest(world, player(player), pos.getX(), pos.getY(), pos.getZ(), meta(state))) return 0;
                return getExpDrop(state, level, pos, be, player, tool);
            });
            if (exp > 0) legacy.dropXpOnBlockBreak(world, pos.getX(), pos.getY(), pos.getZ(), exp);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("dropXpOnBlockBreak", legacy, e, null);
        }
    }

    /** BlockDynamicLiquid.func_149809_q: not into its own material or lava's, nor (func_149807_p) into a portal's or one that blocks movement. */
    Boolean mcc$fluidProof(net.minecraft.world.level.material.Fluid fluid) {
        try {
            var material = legacy.getMaterial();
            if (material == null) return null;
            return material == legacyconnector.v1_7_10.net.minecraft.block.material.Material.portal
                    || material == legacyconnector.v1_7_10.net.minecraft.block.material.Material.lava
                    || material == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water && net.minecraft.world.level.material.Fluids.WATER.isSame(fluid)
                    || material.blocksMovement();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getMaterial", legacy, e, null);
            return null;
        }
    }

    /** What BlockLiquid.func_149805_n and BlockDynamicLiquid.updateTick ask of the block beside or below lava. */
    boolean mcc$waterMaterial() {
        try {
            return legacy.getMaterial() == legacyconnector.v1_7_10.net.minecraft.block.material.Material.water;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getMaterial", legacy, e, null);
            return false;
        }
    }

    /** What Entity.handleLavaMovement asks of every block the entity is in. */
    boolean mcc$lavaMaterial() {
        try {
            return legacy.getMaterial() == Material.lava;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getMaterial", legacy, e, null);
            return false;
        }
    }

    /** Whether a ray trace goes through the block, by its own canCollideCheck. */
    boolean mcc$passedByRays(BlockState state, boolean liquids) {
        if (!bound.rayRule) return false;
        try {
            return !legacy.canCollideCheck(meta(state), liquids);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canCollideCheck", legacy, e, null);
            return false;
        }
    }

    /** What 1.7.10's {@code Block.harvestBlock} added to the player's exhaustion for every block, five times what the game takes now. */
    private static final float HARVEST_EXHAUSTION = 0.025F;

    @HostOverride
    protected List<net.minecraft.world.item.ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        for (ItemStack s : legacyDrops(legacy, params, meta(state))) if (s != null && s.mcc$count() > 0) out.add(asDeepStack(s.mcc$modern()));
        return out;
    }

    /**
     * The classes below {@code Block} that have a {@code dropBlockAsItem(world, x, y, z, stack)} of their own, where every stack of every break ended, Silk
     * Touch's too: mods leave it empty (a barrel that drops itself, filled, when it is removed), change the stack or put it into the world themselves.
     */
    private static final ClassValue<Boolean> DROPS_EACH_ITSELF = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            for (Class<?> c = type; c != null && c != Block.class && c != Object.class; c = c.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "dropBlockAsItem", World.class, int.class, int.class, int.class, ItemStack.class)) return true;
            }
            return false;
        }
    };

    /** What Silk Touch gives: the block itself, as its own {@code dropBlockAsItem} lets it through. */
    private static List<ItemStack> silkDrops(Block legacy, World world, BlockPos pos, int meta) {
        ItemStack s = legacy.mcc$createStackedBlock(meta);
        if (s == null) return List.of();
        if (legacy.mcc$vanilla != null || !DROPS_EACH_ITSELF.get(legacy.getClass())) return List.of(s);
        try {
            return legacy.mcc$listDrop(world, pos.getX(), pos.getY(), pos.getZ(), s);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("dropBlockAsItem", legacy, e, null);
            return List.of(s);
        }
    }

    /**
     * The classes below {@code Block} that have a {@code dropBlockAsItemWithChance} of their own, the game's included: crops leave Fortune out, a bed drops
     * at its foot only, leaves do not mind an explosion, and mods drop a second kind of item there.
     */
    private static final ClassValue<Boolean> DROPS_ITS_OWN_WAY = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            if (DROPS_EACH_ITSELF.get(type)) return true;
            for (Class<?> c = type; c != null && c != Block.class && c != Object.class; c = c.getSuperclass()) {
                if (org.kylebeep.legacyconnector.util.OwnMethods.declares(c, "dropBlockAsItemWithChance", World.class, int.class, int.class, int.class, int.class,
                        float.class, int.class)) return true;
            }
            return false;
        }
    };

    /**
     * What a block gives that is broken without Silk Touch: 1.7.10 went through {@code dropBlockAsItemWithChance}, an explosion with the chance
     * 1 / size for each stack.
     */
    public static List<ItemStack> brokenDrops(Block legacy, World world, int x, int y, int z, int meta, float chance, int fortune) {
        if (legacy.mcc$vanilla == null && DROPS_ITS_OWN_WAY.get(legacy.getClass())) return legacy.mcc$listDrops(world, x, y, z, meta, chance, fortune);
        List<ItemStack> all = legacy.getDrops(world, x, y, z, meta, fortune);
        if (all == null || chance >= 1.0F) return all;
        List<ItemStack> left = new ArrayList<>();
        for (ItemStack stack : all) if (world.rand.nextFloat() <= chance) left.add(stack);
        return left;
    }

    /** The chance of each stack of a block an explosion of this size breaks ({@code Explosion.doExplosionB}; null: not by one that loses drops): up to 1.4.7 the same for every size. */
    static float explosionChance(Block legacy, Float size) {
        if (size == null) return 1.0F;
        if (legacyconnector.v1_6_4.net.minecraft.util.Ids.madeBefore15(legacy)) return 0.3F;
        return size <= 1.0F ? 1.0F : 1.0F / size;
    }

    /** What the legacy block drops for the loot call: itself under silk touch where it says so, else its {@code getDrops} with the tool's fortune. */
    public static List<ItemStack> legacyDrops(Block legacy, LootParams.Builder params, int meta) {
        ServerLevel level = params.getLevel();
        Vec3 origin = params.getOptionalParameter(LootContextParams.ORIGIN);
        if (origin == null) return List.of();
        BlockPos pos = BlockPos.containing(origin);
        net.minecraft.world.item.ItemStack tool = params.getOptionalParameter(LootContextParams.TOOL);
        int fortune = 0;
        boolean silk = false;
        if (tool != null && !tool.isEmpty()) {
            var enchants = level.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
            fortune = EnchantmentHelper.getItemEnchantmentLevel(enchants.getOrThrow(Enchantments.FORTUNE), tool);
            silk = EnchantmentHelper.getItemEnchantmentLevel(enchants.getOrThrow(Enchantments.SILK_TOUCH), tool) > 0;
        }
        World w = world(level);
        Entity breaker = params.getOptionalParameter(LootContextParams.THIS_ENTITY);
        List<ItemStack> legacyDrops;
        if (silk && breaker instanceof Player p && legacy.canSilkHarvest(w, player(p), pos.getX(), pos.getY(), pos.getZ(), meta)) {
            legacyDrops = silkDrops(legacy, w, pos, meta);
        } else {
            // 1.7.10's harvestBlock named the player to getDrops through the block's harvesters
            try {
                legacy.mcc$harvester(breaker instanceof Player p ? player(p) : null);
                Float blast = params.getOptionalParameter(LootContextParams.EXPLOSION_RADIUS); // only where the game's own blocks lose drops too
                legacyDrops = brokenDrops(legacy, w, pos.getX(), pos.getY(), pos.getZ(), meta, explosionChance(legacy, blast), fortune);
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getDrops", legacy, e, null);
                // drops asked for a block whose position holds something else (a Create contraption putting a RotaryCraft engine
                // back where another block now stands drops it there: its getDrops read the other block's tile entity and the
                // server crashed): the block itself
                if (DROP_FAILURES.add(legacy.getClass())) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("getDrops of {} failed at {}; dropping the block itself", legacy.getClass().getName(), pos, e);
                legacyDrops = new ArrayList<>();
                ItemStack s = legacy.mcc$createStackedBlock(meta);
                if (s != null) legacyDrops.add(s);
            } finally {
                legacy.mcc$harvester(null);
            }
        }
        return legacyDrops != null ? legacyDrops : List.of();
    }

    @HostOverride
    public net.minecraft.world.item.ItemStack getCloneItemStack(BlockState state, net.minecraft.world.phys.HitResult target, LevelReader level, BlockPos pos,
            Player player) {
        if (bound.pickBlock && level instanceof LevelAccessor acc && target instanceof net.minecraft.world.phys.BlockHitResult hit) {
            try {
                World w = world(acc);
                var loc = hit.getLocation();
                var mop = new legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition(pos.getX(), pos.getY(), pos.getZ(), hit.getDirection().get3DDataValue(),
                        legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(loc.x, loc.y, loc.z));
                var own = player == null || !(level instanceof Level asked) ? null : ownHit(asked, hit, player.getEyePosition());
                if (own != null) mop = own;
                ItemStack picked = legacy.getPickBlock(mop, w, pos.getX(), pos.getY(), pos.getZ(), (EntityPlayer) EntityBridge.wrap(player));
                return picked == null ? net.minecraft.world.item.ItemStack.EMPTY : asDeepStack(picked.mcc$modern());
            } catch (RuntimeException | LinkageError | StackOverflowError e) { // a mod's two shapes of this method can call each other
                LegacyCall.failed("getCloneItemStack", legacy, e, null);
                // fall through to the plain clone stack
            }
        }
        return asDeepStack(host.mcc$super$getCloneItemStack(state, target, level, pos, player));
    }

    @HostOverride
    public boolean isFireSource(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos, net.minecraft.core.Direction side) {
        if (!bound.fireSource || !(level instanceof LevelAccessor acc)) return host.mcc$super$isFireSource(state, level, pos, side);
        try {
            return legacy.isFireSource(world(acc), pos.getX(), pos.getY(), pos.getZ(), legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.mcc$of(side));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isFireSource", legacy, e, null);
            return false;
        }
    }

    /** The block's colour on maps, by metadata. */
    @HostOverride
    public net.minecraft.world.level.material.MapColor getMapColor(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
            net.minecraft.world.level.material.MapColor defaultColor) {
        try {
            var color = legacy.getMapColor(meta(state));
            return color == null ? defaultColor : color.mcc$modern();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getMapColor", legacy, e, null);
            return defaultColor;
        }
    }

    @HostOverride
    public boolean canEntityDestroy(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        boolean dragon = bound.dragonDestroy && level instanceof Level && entity instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon;
        if (!bound.entityDestroy && !dragon) return host.mcc$super$canEntityDestroy(state, level, pos, entity);
        try {
            if (dragon && !legacy.canDragonDestroy(World.mcc$wrap((Level) level), pos.getX(), pos.getY(), pos.getZ())) return false;
            if (!bound.entityDestroy) return true;
            return legacy.canEntityDestroy(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), EntityBridge.wrap(entity));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canEntityDestroy", legacy, e, null);
            return true;
        }
    }

    @HostOverride
    public net.minecraft.world.item.ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        try {
            if (level instanceof LevelAccessor acc) {
                World w = world(acc);
                var item = legacy.getItem(w, pos.getX(), pos.getY(), pos.getZ());
                if (item != null) {
                    int damage = legacy.getDamageValue(w, pos.getX(), pos.getY(), pos.getZ());
                    if ((damage == 0 || picksMetadata147(item)) && metadataPicks(item)) damage = w.getBlockMetadata(pos.getX(), pos.getY(), pos.getZ());
                    return asDeepStack(new ItemStack(item, 1, damage).mcc$modern());
                }
            }
            return asDeepStack(host.mcc$super$getCloneItemStack(level, pos, state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getPickBlock", legacy, e, null);
            return asDeepStack(host.mcc$super$getCloneItemStack(level, pos, state));
        }
    }

    /** For a deepslate ore variant, converts the ore's item stack into its registered deepslate ore item when one exists. */
    private net.minecraft.world.item.ItemStack asDeepStack(net.minecraft.world.item.ItemStack stack) {
        if (!isDeepVariant() || stack.isEmpty()) return stack;
        var twin = org.kylebeep.legacyconnector.v1_7_10.bridge.TwinOreItems1710.twinStack(stack);
        return twin != null ? twin : stack;
    }

    /**
     * 1.4.7 to 1.6.4 pick block (the client's middle click): a block whose item has subtypes and whose mod says nothing of the pick damage
     * (no damageDropped, getDamageValue, idPicked or getPickBlock) is picked as the subtype of its own metadata. The base getDamageValue answers
     * damageDropped(meta), which is 0 for such a block, so every Forestry ore picked as apatite.
     */
    private boolean picksMetadata147(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        // 1.4.7 took the metadata whatever getDamageValue/damageDropped said (RedPower's Basalt answers damageDropped = its cobblestone, a nonzero damage)
        return "1.4.7".equals(legacyconnector.v1_6_4.net.minecraft.util.Ids.versionOf(legacy.getClass()));
    }

    private boolean metadataPicks(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        if (!item.getHasSubtypes() || !(item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock)
                || legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromItem(item) != legacy) return false;
        if (!legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(legacy.getClass())) return false;
        // 1.4.7's middle click took the metadata of every block whose item has subtypes (RedPower's Basalt, damageDropped = its cobblestone, picked
        // the cobblestone); getDamageValue came with later versions
        if ("1.4.7".equals(legacyconnector.v1_6_4.net.minecraft.util.Ids.versionOf(legacy.getClass()))
                && !overrides(legacy, "idPicked", World.class, int.class, int.class, int.class)) return true;
        return !overrides(legacy, "damageDropped", int.class) && !overrides(legacy, "getDamageValue", World.class, int.class, int.class, int.class)
                && !overrides(legacy, "idPicked", World.class, int.class, int.class, int.class);
    }

    // ------------------------------------------------------------------ beds (the game's side: core.HostedBeds)

    /** Forge's {@code isBed}: a sleeper stays asleep only in a block that says it is one. */
    @HostOverride
    public boolean isBed(BlockState state, BlockGetter level, BlockPos pos, @javax.annotation.Nullable LivingEntity sleeper) {
        try {
            return legacy.isBed(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(),
                    sleeper != null && EntityBridge.wrap(sleeper) instanceof legacyconnector.v1_7_10.net.minecraft.entity.EntityLivingBase l ? l : null);
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("isBed", e);
            return false;
        }
    }

    @HostOverride
    public Direction getBedDirection(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        try {
            return Direction.from2DDataValue(legacy.getBedDirection(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ()) & 3);
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("getBedDirection", e);
            return Direction.NORTH;
        }
    }

    @HostOverride
    public void setBedOccupied(BlockState state, Level level, BlockPos pos, LivingEntity sleeper, boolean occupied) {
        try {
            legacy.setBedOccupied(world(level), pos.getX(), pos.getY(), pos.getZ(), sleeper instanceof Player p ? player(p) : null, occupied);
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("setBedOccupied", e);
        }
    }

    /** Forge's {@code getBedSpawnPosition}: where one gets up from the bed, or respawns by it; none when the way is blocked. */
    @HostOverride
    public java.util.Optional<net.minecraft.server.level.ServerPlayer.RespawnPosAngle> getRespawnPosition(BlockState state, net.minecraft.world.entity.EntityType<?> type,
            net.minecraft.world.level.LevelReader level, BlockPos pos, float yaw) {
        if (!isBed(state, level, pos, null)) return java.util.Optional.empty();
        try {
            var spot = legacy.getBedSpawnPosition(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), null);
            if (spot == null) return java.util.Optional.empty();
            var at = net.minecraft.world.phys.Vec3.atBottomCenterOf(new BlockPos(spot.posX, spot.posY, spot.posZ));
            return java.util.Optional.of(net.minecraft.server.level.ServerPlayer.RespawnPosAngle.of(at.add(0, 0.1, 0), pos));
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("getBedSpawnPosition", e);
            return java.util.Optional.empty();
        }
    }
}
