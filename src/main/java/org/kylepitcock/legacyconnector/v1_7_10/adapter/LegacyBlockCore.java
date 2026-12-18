package org.kylepitcock.legacyconnector.v1_7_10.adapter;

import org.kylepitcock.legacyconnector.core.degraded.LegacyCall;
import java.lang.reflect.Method;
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
import org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockAccessView;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.BlockBridge;
import org.kylepitcock.legacyconnector.v1_7_10.bridge.EntityBridge;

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
        var type = org.kylepitcock.legacyconnector.v1_7_10.bridge.LegacyPathing.pathType(legacy, state, level, pos);
        return type != null ? type : host.mcc$super$getBlockPathType(state, level, pos, mob);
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
        /** The mod's block answers the ray trace itself: a multipart block (RedPower's wires, covers and machines) picks the part a ray meets and leaves its bounds. */
        final boolean ownRaycast;
        /** The block computes its own collision box per position (so it may stand taller than its cell, which the state cache cannot know). */
        final boolean customCollisionBox;
        final boolean collisionList;
        final boolean ladder;
        final boolean pickBlock;
        final boolean fireSource;
        final boolean entityDestroy;
        /** The mod overrides {@code Block.canHarvestBlock(player, meta)}: it decides itself whether the drop needs a tool (IC2's cables: always). */
        final boolean customCanHarvest;
        /** The mod overrides harvestBlock (drops twice with an axe, awards stats...): its code runs instead of the plain drop. */
        final boolean customHarvest;
        final boolean customRemoval;
        final boolean sustainsPlants;
        final boolean customExplosion;
        /** The mod overrides {@code canConnectRedstone(world, x, y, z, side)}: it decides whether redstone dust connects to it. */
        final boolean redstoneConnect;
        /** The mod overrides the position and exploder aware {@code getExplosionResistance(entity, world, x, y, z, ex, ey, ez)}. */
        final boolean explosionResistance;
        /** The mod overrides {@code canDropFromExplosion(explosion)}. */
        final boolean explosionDrops;
        /** The mod overrides Forge's {@code getExpDrop(world, meta, fortune)}. */
        final boolean expDrop;
        /** The mod overrides Forge's {@code rotateBlock(world, x, y, z, axis)} (what wrenches call). */
        final boolean customRotate;
        /** The mod overrides {@code fillWithRain(world, x, y, z)} (cauldron-like blocks). */
        final boolean rainFill;
        /** The block overrides getSelectedBoundingBoxFromPool: its outline and the box the player's crosshair hits are not its block bounds. */
        final boolean selectedBox;
        final boolean enchantBonus;
        final boolean dynamicLight;
        /** The block answers its light opacity by position ({@code getLightOpacity(IBlockAccess, x, y, z)}, by metadata mostly). */
        final boolean dynamicOpacity;
        /** The legacy block (including its vanilla shim superclass) supplies its own random-display effects. */
        final boolean displayTick;
        /** A block of the water material that is no fluid block (underwater plants, corals): see {@link #getFluidState}. */
        final boolean underwater;
        /** The legacy block overrides getLocalizedName (its name is computed, not a lang key). */
        final boolean customLocalizedName;
        /** Whether the block collides at all ({@code BlockBehaviour.hasCollision}: off for materials that do not block movement, see properties). */
        final boolean hasCollision;
        /** The shapes of a block whose bounds do not depend on the world, by metadata, made on first use (dropped with the binding). */
        final VoxelShape[] staticShapes = new VoxelShape[16];

        Binding(Block legacy) {
            this.legacy = legacy;
            // a mod's portal block inherits the shim BlockPortal's thin slab (overrides() does not look into shim classes): without its
            // bounds-by-state the portal was a full cube
            this.customSideRender = overrides(legacy, "shouldSideBeRendered", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class, int.class);
            // the vanilla shim classes' boxes count too: a mod's slab, trapdoor or ladder inherits them (upside-down slabs collided as lower ones)
            this.dynamicBounds = declaresBelowBlock(legacy, "setBlockBoundsBasedOnState", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class);
            this.customHardness = overrides(legacy, "getPlayerRelativeBlockHardness", EntityPlayer.class, World.class, int.class, int.class, int.class)
                    || overrides(legacy, "getBlockHardness", World.class, int.class, int.class, int.class);
            this.ownRaycast = overrides(legacy, "collisionRayTrace", World.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraft.util.Vec3.class, legacyconnector.v1_7_10.net.minecraft.util.Vec3.class);
            this.customCollisionBox = declaresBelowBlock(legacy, "getCollisionBoundingBoxFromPool", World.class, int.class, int.class, int.class);
            this.collisionList = declaresBelowBlock(legacy, "addCollisionBoxesToList", World.class, int.class, int.class, int.class, AxisAlignedBB.class,
                    java.util.List.class, legacyconnector.v1_7_10.net.minecraft.entity.Entity.class);
            this.ladder = overrides(legacy, "isLadder", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class,
                    EntityLivingBase.class);
            this.pickBlock = overrides(legacy, "getPickBlock", legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.class, World.class, int.class, int.class, int.class)
                    || overrides(legacy, "getPickBlock", legacyconnector.v1_7_10.net.minecraft.util.MovingObjectPosition.class, World.class, int.class, int.class, int.class,
                            EntityPlayer.class);
            this.fireSource = overrides(legacy, "isFireSource", World.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class)
                    // the 1.4.7 to 1.6.4 shape with the metadata (Xycraft's Fire Basin)
                    || overrides(legacy, "isFireSource", World.class, int.class, int.class, int.class, int.class,
                            legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class);
            this.entityDestroy = overrides(legacy, "canEntityDestroy", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class,
                    int.class, legacyconnector.v1_7_10.net.minecraft.entity.Entity.class);
            this.customCanHarvest = overrides(legacy, "canHarvestBlock", EntityPlayer.class, int.class);
            this.customHarvest = overrides(legacy, "harvestBlock", World.class, EntityPlayer.class, int.class, int.class, int.class, int.class);
            this.customRemoval = overrides(legacy, "removedByPlayer", World.class, EntityPlayer.class, int.class, int.class, int.class)
                    || overrides(legacy, "removedByPlayer", World.class, EntityPlayer.class, int.class, int.class, int.class, boolean.class);
            this.sustainsPlants = overrides(legacy, "canSustainPlant", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class,
                    int.class, legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class,
                    legacyconnector.v1_7_10.net.minecraftforge.common.IPlantable.class);
            this.customExplosion = overrides(legacy, "onBlockExploded", World.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraft.world.Explosion.class);
            this.redstoneConnect = overrides(legacy, "canConnectRedstone", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class,
                    int.class, int.class);
            this.explosionResistance = overrides(legacy, "getExplosionResistance", legacyconnector.v1_7_10.net.minecraft.entity.Entity.class, World.class, int.class,
                    int.class, int.class, double.class, double.class, double.class);
            this.explosionDrops = overrides(legacy, "canDropFromExplosion", legacyconnector.v1_7_10.net.minecraft.world.Explosion.class);
            this.expDrop = overrides(legacy, "getExpDrop", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class);
            this.customRotate = overrides(legacy, "rotateBlock", World.class, int.class, int.class, int.class,
                    legacyconnector.v1_7_10.net.minecraftforge.common.util.ForgeDirection.class);
            this.rainFill = overrides(legacy, "fillWithRain", World.class, int.class, int.class, int.class);
            this.selectedBox = overrides(legacy, "getSelectedBoundingBoxFromPool", World.class, int.class, int.class, int.class);
            this.enchantBonus = overrides(legacy, "getEnchantPowerBonus", World.class, int.class, int.class, int.class);
            this.dynamicLight = overrides(legacy, "getLightValue", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class);
            this.dynamicOpacity = overrides(legacy, "getLightOpacity", legacyconnector.v1_7_10.net.minecraft.world.IBlockAccess.class, int.class, int.class, int.class);
            this.displayTick = LegacyBlockCore.overrides(legacy, "randomDisplayTick", World.class, int.class, int.class, int.class, Random.class);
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
                if (cachesBuilt) for (BlockState state : core.block.getStateDefinition().getPossibleStates()) state.initCache();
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
        float resistance = hardness < 0 ? 3600000.0F : Math.max(0.0F, legacy.getExplosionResistance(null));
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

    private static boolean declares(Object obj, boolean modOnly, String name, Class<?>... params) {
        for (Class<?> c = obj.getClass(); c != null && c != Block.class && c != Object.class; c = c.getSuperclass()) {
            if (modOnly && c.getName().startsWith("legacyconnector.")) return false; // shim classes are not mod overrides
            try {
                Method m = c.getDeclaredMethod(name, params);
                return m != null;
            } catch (NoSuchMethodException ignored) {
            } catch (LinkageError e) {
                LegacyCall.expectedFailure("overrides", obj, e, null);
                // A declared method mentions a class that does not exist (an API the modset never provided): look in the superclass.
            }
        }
        return false;
    }

    /** A block of the water material that is no fluid block: a legacy in-water plant (seaweed, coral). */
    static boolean isWaterPlant(Block legacy) {
        return legacy.getMaterial() == Material.water && !(legacy instanceof legacyconnector.v1_7_10.net.minecraftforge.fluids.IFluidBlock)
                && !(legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockLiquid);
    }

    private static BlockBehaviour.Properties properties(Block legacy) {
        Material material = legacy.getMaterial();
        // Mod materials may be built from map colours the shim does not provide yet; fall back to stone.
        var legacyColor = material == null ? null : material.getMaterialMapColor();
        BlockBehaviour.Properties p = org.kylepitcock.legacyconnector.core.host.HostProperties.block().mapColor(legacyColor == null
                ? net.minecraft.world.level.material.MapColor.STONE : legacyColor.mcc$modern());
        float hardness = legacy.mcc$hardness();
        float resistance = legacy.getExplosionResistance(null);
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
            p.isRedstoneConductor((s, g, pos) -> false);
        }
        // Material.air blocks (Railcraft's hidden residual-heat markers, force fields): not solid, not selectable,
        // not rendered - they are air that carries a tile entity.
        if (material == Material.air) p.air();
        // A plant that lives IN water (Material.water, no fluid block; see the underwater field): flowing water must neither replace it nor
        // break it as a replaceable block, so it is solid for fluids and not replaceable (Aquatic Abyss' seaweed was washed away, #520).
        boolean waterPlant = isWaterPlant(legacy);
        if (!material.blocksMovement() && !modCollisionBox(legacy)) {
            p.noCollission();
            if (waterPlant) p.forceSolidOn();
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
        SoundType own = ownSound(legacy);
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

    /**
     * A mod's own sound type (a subclass of 1.7.10's SoundType that names its own break/step/place sounds, as LOTR's treasure piles and plates
     * do): a modern SoundType playing those sounds, as 1.7.10 played them (hits and falls used the step sound). Null for vanilla's types and
     * for plain instances, which the name mapping covers.
     */
    private static SoundType ownSound(Block.SoundType legacy) {
        if (legacy.getClass() == Block.SoundType.class || legacy == Block.soundTypeGlass || legacy == Block.soundTypeLadder
                || legacy == Block.soundTypeAnvil) return null;
        try {
            var breaking = org.kylepitcock.legacyconnector.v1_7_10.bridge.SoundBridge.sound(legacy.getBreakSound());
            var step = org.kylepitcock.legacyconnector.v1_7_10.bridge.SoundBridge.sound(legacy.getStepResourcePath());
            var place = org.kylepitcock.legacyconnector.v1_7_10.bridge.SoundBridge.sound(legacy.getPlaceSound());
            if (breaking == null || step == null || place == null) return null;
            return new SoundType(legacy.volume, legacy.frequency, breaking, step, place, step, step);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("SoundType", legacy, e, null);
            return null;
        }
    }

    /** As BlockBreakable.shouldSideBeRendered: two neighbouring glass-like blocks of the same kind draw no faces between them. */
    @HostOverride
    protected boolean skipRendering(BlockState state, BlockState adjacent, Direction direction) {
        return sameFamily(adjacent) && legacy instanceof legacyconnector.v1_7_10.net.minecraft.block.BlockBreakable bb && bb.mcc$hidesSimilarNeighbours()
                && metaOf(adjacent) == metaIn(state);
    }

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
        if (dynamicOpaque == null) dynamicOpaque = org.kylepitcock.legacyconnector.v1_7_10.entity.LegacyHosts.overrides(legacy.getClass(), "isOpaqueCube");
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
            org.kylepitcock.legacyconnector.core.degraded.LegacyCall.failed("playSoundWhenFallen", legacy, e, null);
        }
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

    /** Whether the block's bounds are its own for good: nothing moves them with the world. */
    public boolean staticBounds() {
        return !bound.dynamicBounds && !bound.ownRaycast;
    }

    /**
     * The modern state of this legacy block with {@code meta}: the state of the flattened member owning that meta, or of the base.
     * A deepslate twin keeps its own states.
     */
    public BlockState stateForMeta(int meta) {
        if (familyBase != host) return familyBase.stateForMeta(meta);
        int m = meta & 15;
        LegacyBlockAdapter[] owners = byMeta;
        LegacyBlockAdapter owner = owners == null ? null : owners[m];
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
        if (memberDescription != null) return memberDescription;
        return legacy.getUnlocalizedName() + ".name";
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
        if (lang.has(plain) || org.kylepitcock.legacyconnector.v1_7_10.bridge.LegacyLang.lookup(lang, plain) != null) return null;
        String found = subtypeNameKey;
        if (found != null) return found;
        java.util.List<String> candidates = new ArrayList<>(2);
        try {
            legacyconnector.v1_7_10.net.minecraft.item.Item item = org.kylepitcock.legacyconnector.v1_7_10.bridge.ItemBridge.fromBlock(legacy);
            if (item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock ib) {
                String n = ib.getUnlocalizedName(new ItemStack(ib, 1, 0));
                if (n != null && !n.isEmpty()) candidates.add(n + ".name");
            }
        } catch (RuntimeException | LinkageError ignored) {
            LegacyCall.failed("subtypeNameKey", legacy, ignored, null);
            // falls through to the metadata key
        }
        candidates.add(legacy.getUnlocalizedName() + ".0.name");
        for (String c : candidates) {
            if (c.equals(plain)) continue;
            if (lang.has(c) || org.kylepitcock.legacyconnector.v1_7_10.bridge.LegacyLang.lookup(lang, c) != null) {
                subtypeNameKey = c;
                return c;
            }
        }
        return null;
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
        Vec3 h = hit.getLocation();
        AutoCloseable aim = org.kylepitcock.legacyconnector.core.ClickAim.begin(player, h);
        try {
            return legacy.onBlockActivated(world(level), pos.getX(), pos.getY(), pos.getZ(), player(player), hit.getDirection().get3DDataValue(),
                    (float) (h.x - pos.getX()), (float) (h.y - pos.getY()), (float) (h.z - pos.getZ()));
        } finally {
            org.kylepitcock.legacyconnector.core.ClickAim.end(aim);
        }
    }

    @HostOverride
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        legacy.onBlockClicked(world(level), pos.getX(), pos.getY(), pos.getZ(), player(player));
    }

    // ------------------------------------------------------------------ lifecycle in the world

    /** Positions whose onBlockAdded already ran during a captured placement (see ItemBlock.placeBlockAt); their replayed onPlace skips it once. */
    private static final java.util.Set<Long> ADDED_NOW = java.util.concurrent.ConcurrentHashMap.newKeySet();

    public static void mcc$addedNow(Level level, BlockPos pos) {
        ADDED_NOW.add(pos.asLong() ^ ((long) System.identityHashCode(level) << 40));
    }

    @HostOverride
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        if (ADDED_NOW.remove(pos.asLong() ^ ((long) System.identityHashCode(level) << 40))) return;
        // a metadata change moving the state to another flattened block of the same legacy block is no new block (1.7.10's setBlockMetadata)
        if (!sameFamily(oldState)) {
            legacy.onBlockAdded(world(level), pos.getX(), pos.getY(), pos.getZ());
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
                if (server.getBlockState(at).getBlock() instanceof LegacyBlockAdapter neighbour) {
                    try {
                        neighbour.mcc$core().legacy.onNeighborChange(world(server), at.getX(), at.getY(), at.getZ(), pos.getX(), pos.getY(), pos.getZ());
                    } catch (RuntimeException | LinkageError e) {
                        legacyFailure("onNeighborChange", e);
                    }
                }
            }
        }));
    }

    @HostOverride
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        // another flattened block of the same legacy block: a metadata change; the tile entity stays (the host type accepts the whole family)
        if (newState.getBlock() != block && sameFamily(newState)) return;
        try {
            if (!newState.is(block) && !(moving && movesTileEntity(state))) legacy.breakBlock(world(level), pos.getX(), pos.getY(), pos.getZ(), legacy, meta(state));
            if (!newState.is(block) && movesTileEntity(state)) notifyTileNeighbours(level, pos);
        } catch (RuntimeException | LinkageError e) {
            // a throwing breakBlock (ChromatiCraft's power tree aux, GeoStrata's RF crystal aux: their tile is gone or of another block) must still
            // remove the block entity, or the next block placed there would reuse the stale one (class cast exceptions in its tile code)
            legacyFailure("breakBlock", e);
        }
        host.mcc$super$onRemove(state, level, pos, newState, moving);
    }

    /**
     * A block with a tile entity removed as "moving" is being carried away whole (Create contraptions, Sable/Create Aeronautics
     * sub-levels: the tile entity's NBT is copied to the new position). 1.7.10's pistons never moved tile entities, so breakBlock
     * always meant destruction; here it would drop the inventory that also travels with the block (a duplicate), so it is skipped.
     * Blocks without a tile entity still get breakBlock, as when a 1.7.10 piston pushed them.
     */
    private boolean movesTileEntity(BlockState state) {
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
        try {
            legacy.onNeighborBlockChange(world(level), pos.getX(), pos.getY(), pos.getZ(), BlockBridge.legacyBlock(neighbor.defaultBlockState()));
        } catch (RuntimeException | LinkageError e) {
            legacyFailure("onNeighborBlockChange", e);
        }
        // A light that depends on its surroundings (Xycraft's lights follow the redstone around them) changes without its block state
        // changing, and the light engine only re-reads a block's emission when the block is checked: relight after the neighbour update.
        if (bound.dynamicLight && !level.isClientSide) org.kylepitcock.legacyconnector.core.network.LightRecheck.check(level, pos);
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
        legacy.onBlockPlacedBy(world(level), pos.getX(), pos.getY(), pos.getZ(),
                placer == null ? null : (EntityLivingBase) EntityBridge.wrap(placer), ItemStack.mcc$wrap(stack));
    }

    @HostOverride
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        org.kylepitcock.legacyconnector.v1_7_10.bridge.BreakingTool.record(player);
        legacy.onBlockHarvested(world(level), pos.getX(), pos.getY(), pos.getZ(), meta(state), player(player));
        return host.mcc$super$playerWillDestroy(level, pos, state, player);
    }

    @HostOverride
    public void destroy(LevelAccessor level, BlockPos pos, BlockState state) {
        legacy.onBlockDestroyedByPlayer(world(level), pos.getX(), pos.getY(), pos.getZ(), meta(state));
    }

    @HostOverride
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        return legacy.onBlockEventReceived(world(level), pos.getX(), pos.getY(), pos.getZ(), id, param);
    }

    @HostOverride
    protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
        return !(level instanceof LevelAccessor acc) || legacy.canBlockStay(world(acc), pos.getX(), pos.getY(), pos.getZ());
    }

    @HostOverride
    protected boolean isRandomlyTicking(BlockState state) {
        return legacy.getTickRandomly();
    }

    // ------------------------------------------------------------------ entities

    @HostOverride
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (legacy.getMaterial().isLiquid()) liquidMotion(level, pos, entity);
        legacy.onEntityCollidedWithBlock(world(level), pos.getX(), pos.getY(), pos.getZ(), EntityBridge.wrap(entity));
    }

    /** Game time an entity last had legacy liquid motion applied (once per tick, however many liquid blocks it overlaps). */
    // identity keys: Entity.equals compares ids, and a singleplayer client entity has its server twin's id
    private static final java.util.Map<Entity, Long> LIQUID_TICK = new com.google.common.collect.MapMaker().weakKeys().makeMap();
    private static java.lang.reflect.Field jumping;

    /**
     * The world holds a legacy fluid as this block (its modern fluid exists for tanks and stacks only), so the engine's fluid physics never see it.
     * 1.7.10 gave every block of the water material water's motion and every block of the lava material lava's, whatever mod made it
     * (Entity.handleWaterMovement / handleLavaMovement, EntityLivingBase.moveEntityWithHeading): drag 0.8 (lava 0.5) and gravity 0.02 instead of the
     * normal fall, a lift of 0.04 while jumping, the block's flow ({@code velocityToAddToEntity}, scaled 0.014 as handleMaterialAcceleration did),
     * no fall damage and no fire in water, fire and damage in lava. Other liquid materials had no motion of their own.
     */
    private void liquidMotion(Level level, BlockPos pos, Entity entity) {
        if (bound.underwater) return; // a water-material plant holds vanilla water: the engine moves the entity already
        boolean water = legacy.getMaterial() == Material.water;
        boolean lava = legacy.getMaterial() == Material.lava;
        if (!water && !lava) return;
        if (entity instanceof Player p && p.getAbilities().flying) return;
        long now = level.getGameTime();
        Long last = LIQUID_TICK.put(entity, now);
        if (last != null && last == now) return;
        net.minecraft.world.phys.Vec3 v = entity.getDeltaMovement();
        // the block's flow (Forge fluid blocks push along their flow vector)
        try {
            var flow = legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(0, 0, 0);
            legacy.velocityToAddToEntity(world(level), pos.getX(), pos.getY(), pos.getZ(), EntityBridge.wrap(entity), flow);
            double len = Math.sqrt(flow.xCoord * flow.xCoord + flow.yCoord * flow.yCoord + flow.zCoord * flow.zCoord);
            if (len > 1.0E-4D && entity.isPushedByFluid()) v = v.add(flow.xCoord / len * 0.014D, flow.yCoord / len * 0.014D, flow.zCoord / len * 0.014D);
        } catch (RuntimeException | LinkageError ignored) {
            // a block without a flow
        }
        if (entity instanceof net.minecraft.world.entity.LivingEntity living) {
            double drag = water ? 0.8D : 0.5D;
            // the modern fall (0.08) and air drag follow this call in the same tick: +0.06 leaves 1.7.10's 0.02 per tick in a liquid
            double y = v.y * drag + (entity.isNoGravity() ? 0 : 0.06D);
            if (isJumping(living)) y += 0.04D;
            v = new net.minecraft.world.phys.Vec3(v.x * drag, y, v.z * drag);
        } else {
            v = v.multiply(0.8D, 0.8D, 0.8D);
        }
        entity.setDeltaMovement(v);
        entity.resetFallDistance();
        if (water) {
            if (entity.isOnFire()) entity.clearFire();
        } else if (!level.isClientSide && !entity.fireImmune()) {
            entity.lavaHurt();
        }
    }

    private static boolean isJumping(net.minecraft.world.entity.LivingEntity living) {
        try {
            if (jumping == null) {
                java.lang.reflect.Field f = net.minecraft.world.entity.LivingEntity.class.getDeclaredField("jumping");
                f.setAccessible(true);
                jumping = f;
            }
            return jumping.getBoolean(living);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return false;
        }
    }

    @HostOverride
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        // 1.7.10 called onEntityWalking once per step (when distanceWalkedModified passed nextStepDistance, with the step sound); the
        // modern stepOn runs on every move on the block, gravity's nudge of an entity standing still included, so a block that dings
        // or acts per step (ChromatiCraft's crystal blocks) did it every tick
        if (!mcc$stepped(entity)) return;
        legacy.onEntityWalking(world(level), pos.getX(), pos.getY(), pos.getZ(), EntityBridge.wrap(entity));
    }

    /** The walked distance at which each entity takes its next step (1.7.10's nextStepDistance, on the modern moveDist). */
    // identity keys: Entity.equals compares ids, so in singleplayer the client player and the server player shared one entry, each side's
    // distance reset the other's, and a block acting per step (ChromatiCraft's crystal altar dings) acted many times per step
    private static final java.util.Map<Entity, float[]> NEXT_STEP = new com.google.common.collect.MapMaker().weakKeys().makeMap();

    private static boolean mcc$stepped(Entity entity) {
        float walked = entity.moveDist;
        float[] next = NEXT_STEP.computeIfAbsent(entity, e -> new float[] {walked});
        synchronized (next) {
            if (walked < next[0] - 1.0F) next[0] = walked; // a reset distance (respawn, dimension change)
            if (walked < next[0]) return false;
            next[0] = (int) walked + 1;
            return true;
        }
    }

    @HostOverride
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float distance) {
        legacy.onFallenUpon(world(level), pos.getX(), pos.getY(), pos.getZ(), EntityBridge.wrap(entity), distance);
        host.mcc$super$fallOn(level, state, pos, entity, distance);
    }

    @HostOverride
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter getter, BlockPos pos) {
        if (bound.customHardness && getter instanceof LevelAccessor level) {
            return legacy.getPlayerRelativeBlockHardness(player(player), world(level), pos.getX(), pos.getY(), pos.getZ());
        }
        return host.mcc$super$getDestroyProgress(state, player, getter, pos);
    }

    // ------------------------------------------------------------------ redstone

    @HostOverride
    protected boolean isSignalSource(BlockState state) {
        return legacy.canProvidePower();
    }

    @HostOverride
    protected int getSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return legacy.isProvidingWeakPower(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), direction.get3DDataValue());
    }

    @HostOverride
    protected int getDirectSignal(BlockState state, BlockGetter level, BlockPos pos, Direction direction) {
        return legacy.isProvidingStrongPower(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), direction.get3DDataValue());
    }

    @HostOverride
    protected boolean hasAnalogOutputSignal(BlockState state) {
        return legacy.hasComparatorInputOverride();
    }

    @HostOverride
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        return legacy.getComparatorInputOverride(world(level), pos.getX(), pos.getY(), pos.getZ(), 0);
    }

    // ------------------------------------------------------------------ shape and rendering

    /**
     * A render id above the vanilla ones with no ISimpleBlockRenderingHandler behind it draws nothing in 1.7.10 (BiblioCraft
     * gives its tile-entity-rendered blocks such ids): the block is invisible, not a cube.
     */
    public static boolean drawnByNobody(int type) {
        if (type <= 41) return false;
        try {
            return legacyconnector.v1_7_10.cpw.mods.fml.client.registry.RenderingRegistry.mcc$blockHandler(type) == null;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("drawnByNobody", LegacyBlockAdapter.class, e, null);
            return false;
        }
    }

    /**
     * 1.7.10 dimmed light passing through a block by its light opacity (0 for every non-opaque block unless the mod set
     * one) and shaded neighbours by its ambient occlusion value; the modern defaults derive both from the block's shape,
     * so full-sized non-opaque blocks (Thaumcraft's crystals and banners) cast shadows.
     */
    @HostOverride
    protected int getLightBlock(BlockState state, BlockGetter level, BlockPos pos) {
        if (legacy.isOpaqueCube()) return host.mcc$super$getLightBlock(state, level, pos);
        // 1.7.10 stairs and half slabs are opaque to light yet lit by their neighbours (useNeighborBrightness); the modern way is light that
        // passes the empty part of the cell, as vanilla's do: left opaque, the cell stayed dark and so did the step faces inside it
        if (neighborLit()) return 0;
        try {
            if (bound.dynamicOpacity) {
                // Forge's getLightOpacity(world, x, y, z), which 1.7.10's light engine asked: blocks keyed by metadata answer it per variant
                // (Thaumcraft's amber dims light, its warded glass does not). Vanilla caches the answer per state over an empty getter, so
                // the state asked about is what the legacy code reads back.
                BlockGetter view = lightView(state, level, pos);
                if (view != null) {
                    return Math.min(15, Math.max(0, legacy.getLightOpacity(BlockAccessView.of(view), pos.getX(), pos.getY(), pos.getZ())));
                }
            }
            return Math.min(15, Math.max(0, legacy.getLightOpacity()));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getLightBlock", legacy, e, null);
            return host.mcc$super$getLightBlock(state, level, pos);
        }
    }

    /**
     * Light that depends on the metadata or the tile entity ({@code getLightValue(IBlockAccess, x, y, z)}): the block properties only
     * hold the plain {@code getLightValue()}, so RotaryCraft's floodlight beam and ChromatiCraft's crystals gave no light.
     */
    /** The view the light engine's questions to legacy code read (see getLightEmission); null when it cannot be read safely. */
    private BlockGetter lightView(BlockState state, BlockGetter level, BlockPos pos) {
        if (level == null || pos == null) return null;
        BlockGetter view = level;
        if (level instanceof net.minecraft.world.level.Level l && !onOwnThread(l)) {
            // the light engine's worker threads: the legacy code reads the chunk being lit, never the level, whose block reads
            // wait for chunks the busy server thread cannot finish (ChromatiCraft's pylon reads its tile entity: the server hung)
            var chunk = l.getChunkSource().getChunkForLighting(pos.getX() >> 4, pos.getZ() >> 4);
            if (!(chunk instanceof BlockGetter)) return null;
            view = new LightingView(l);
        }
        // The light engine asks about a state before (or after) the level holds it there (a block being placed, a state another
        // block leaves behind): the legacy code reads its own metadata back from the world, so it must see the state it is asked
        // about (an ore's light table indexed by whatever block the spot held: index 15 of a 7-entry table).
        if (view.getBlockState(pos) != state) view = new StateAtView(view, pos.immutable(), state);
        return view;
    }

    @HostOverride
    public int getLightEmission(BlockState state, BlockGetter level, BlockPos pos) {
        if (!bound.dynamicLight || level == null || pos == null) return host.mcc$super$getLightEmission(state, level, pos);
        BlockGetter view = lightView(state, level, pos);
        if (view == null) return host.mcc$super$getLightEmission(state, level, pos);
        try {
            return Math.min(15, Math.max(0, legacy.getLightValue(BlockAccessView.of(view), pos.getX(), pos.getY(), pos.getZ())));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getLightEmission", legacy, e, null);
            return host.mcc$super$getLightEmission(state, level, pos);
        }
    }

    /**
     * What the light engine's worker threads let legacy code read: the loaded chunks only (never the level), each position from its own chunk.
     * A chunk's own block read wraps a position of a neighbouring chunk back into itself, so a light that follows the power beside it read
     * the wrong block at a chunk border (Xycraft's lights).
     */
    private static final class LightingView implements BlockGetter {
        private final net.minecraft.world.level.Level level;

        LightingView(net.minecraft.world.level.Level level) {
            this.level = level;
        }

        private BlockGetter chunk(BlockPos pos) {
            return level.getChunkSource().getChunkForLighting(pos.getX() >> 4, pos.getZ() >> 4) instanceof BlockGetter c ? c : null;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) {
            BlockGetter c = chunk(pos);
            return c == null ? null : c.getBlockEntity(pos);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            BlockGetter c = chunk(pos);
            return c == null ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : c.getBlockState(pos);
        }

        @Override
        public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return level.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return level.getMinBuildHeight();
        }
    }

    /** A block view that holds one given state at one position and reads everything else from the view under it. */
    private static final class StateAtView implements BlockGetter {
        private final BlockGetter under;
        private final BlockPos at;
        private final BlockState state;

        StateAtView(BlockGetter under, BlockPos at, BlockState state) {
            this.under = under;
            this.at = at;
            this.state = state;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) {
            return under.getBlockEntity(pos);
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return at.equals(pos) ? state : under.getBlockState(pos);
        }

        @Override
        public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return under.getHeight();
        }

        @Override
        public int getMinBuildHeight() {
            return under.getMinBuildHeight();
        }
    }

    private static boolean onOwnThread(net.minecraft.world.level.Level level) {
        if (level instanceof net.minecraft.server.level.ServerLevel server) return server.getServer().isSameThread();
        return com.mojang.blaze3d.systems.RenderSystem.isOnRenderThread();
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
        if (legacy.isOpaqueCube() || !state.getFluidState().isEmpty()) return host.mcc$super$propagatesSkylightDown(state, level, pos);
        try {
            return legacy.getLightOpacity() == 0;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("propagatesSkylightDown", legacy, e, null);
            return host.mcc$super$propagatesSkylightDown(state, level, pos);
        }
    }

    private boolean neighborLit() {
        return legacy.getUseNeighborBrightness() && !legacy.isOpaqueCube();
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
            float value = legacy.getAmbientOcclusionLightValue();
            // A block that is not an opaque cube does not darken its neighbours' corners, as vanilla's glass and other transparent
            // blocks (getShadeBrightness 1.0). A glass-like block of an opaque material (Thaumcraft's warded glass, rock) reported
            // 0.2 in 1.7.10, where its renderer drew it flat and the value never showed; under modern smooth lighting every block
            // of such a wall darkened the edges of the next and the wall showed its blocks as squares in the light.
            return value < 1.0F && !legacy.isOpaqueCube() ? 1.0F : value;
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
        if (type == -1 || drawnByNobody(type)) return RenderShape.INVISIBLE;
        // 22 = chest: drawn entirely by the tile entity renderer.
        return type == 22 ? RenderShape.ENTITYBLOCK_ANIMATED : RenderShape.MODEL;
    }

    @HostOverride
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        // air and liquids are never targeted (1.7.10's canCollideCheck): a mod fluid (Thaumcraft's purifying fluid) broke at a click
        if (legacy.getMaterial() == Material.air || legacy.getMaterial().isLiquid()) return Shapes.empty();
        if (bound.ownRaycast && context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext entityContext
                && entityContext.getEntity() instanceof net.minecraft.world.entity.player.Player player && level instanceof net.minecraft.world.level.Level l) {
            VoxelShape part = targetedPart(l, pos, player);
            if (part != null) return part;
        }
        if (bound.selectedBox && level instanceof LevelAccessor acc) {
            // IndustrialCraft 2's cables never set their block bounds (full blocks) and answer the selection box from their tile entity:
            // 1.7.10 outlined and ray traced that box (collisionRayTrace aside), here it is the shape.
            synchronized (legacy) {
                try {
                    AxisAlignedBB box = legacy.getSelectedBoundingBoxFromPool(world(acc), pos.getX(), pos.getY(), pos.getZ());
                    if (box != null) {
                        VoxelShape selected = Shapes.create(Math.max(0, box.minX - pos.getX()), Math.max(0, box.minY - pos.getY()), Math.max(0, box.minZ - pos.getZ()),
                                Math.min(1, box.maxX - pos.getX()), Math.min(1, box.maxY - pos.getY()), Math.min(1, box.maxZ - pos.getZ()));
                        // an empty selection box (Thaumcraft's aura nodes) is not drawn (see hidesOutline), but 1.7.10's ray traces (the player's
                        // crosshair too, so a wand's right-click reaches the node) still hit the block's bounds
                        if (!selected.isEmpty()) return selected;
                    }
                } catch (RuntimeException | LinkageError e) {
                    shapeFailure(e);
                }
            }
        }
        if (!bound.dynamicBounds) {
            int m = meta(state);
            VoxelShape s = bound.staticShapes[m];
            if (s == null) bound.staticShapes[m] = s = boundsShape();
            return s;
        }
        // No world at all (a state cache built at resource load, e.g. MoreCulling's): legacy code that walks neighbours (Booze's grape vine) can loop forever on it
        if (!(level instanceof net.minecraft.world.level.LevelReader)) return Shapes.block();
        synchronized (legacy) {
            try {
                legacy.setBlockBoundsBasedOnState(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ());
                return boundsShape();
            } catch (RuntimeException | LinkageError e) {
                // Shapes are also computed without a world (state cache init, worldgen) where legacy code expects its
                // tile entity; a full block is the safe answer there.
                shapeFailure(e);
                return Shapes.block();
            }
        }
    }

    /**
     * What the player's crosshair targets in a multipart block: the part the block's own {@code collisionRayTrace} hits along the player's look (the bounds it leaves are the
     * part's), so a ray through the empty part of the cell reaches the block behind (a second wire is placed against a wall that already carries one). Empty when the ray meets
     * no part, null when the block cannot be asked (the ordinary shape then applies).
     */
    private VoxelShape targetedPart(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player) {
        var eye = player.getEyePosition();
        var look = player.getViewVector(1.0F);
        double reach = player.blockInteractionRange() + 1.0;
        var end = eye.add(look.scale(reach));
        // in the block's own frame: a block on a ship is stored in the ship's plot, the player looks at it from the world (see WorldPositions)
        eye = org.kylepitcock.legacyconnector.core.WorldPositions.toFrame(level, pos, eye);
        end = org.kylepitcock.legacyconnector.core.WorldPositions.toFrame(level, pos, end);
        var from = legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(eye.x, eye.y, eye.z);
        var to = legacyconnector.v1_7_10.net.minecraft.util.Vec3.createVectorHelper(end.x, end.y, end.z);
        synchronized (legacy) {
            double x1 = legacy.getBlockBoundsMinX(), y1 = legacy.getBlockBoundsMinY(), z1 = legacy.getBlockBoundsMinZ();
            double x2 = legacy.getBlockBoundsMaxX(), y2 = legacy.getBlockBoundsMaxY(), z2 = legacy.getBlockBoundsMaxZ();
            try {
                var hit = legacy.collisionRayTrace(world(level), pos.getX(), pos.getY(), pos.getZ(), from, to);
                if (hit == null) return Shapes.empty();
                // 1.7.10 outlined the selection box asked for right after the ray trace; a block that answers one from its tile entity
                // (IC2's cables) leaves its own bounds at the full cube
                if (bound.selectedBox) {
                    AxisAlignedBB box = legacy.getSelectedBoundingBoxFromPool(world(level), pos.getX(), pos.getY(), pos.getZ());
                    if (box != null) {
                        VoxelShape selected = Shapes.create(Math.max(0, box.minX - pos.getX()), Math.max(0, box.minY - pos.getY()), Math.max(0, box.minZ - pos.getZ()),
                                Math.min(1, box.maxX - pos.getX()), Math.min(1, box.maxY - pos.getY()), Math.min(1, box.maxZ - pos.getZ()));
                        if (!selected.isEmpty()) return selected;
                    }
                }
                double minX = legacy.getBlockBoundsMinX(), minY = legacy.getBlockBoundsMinY(), minZ = legacy.getBlockBoundsMinZ();
                double maxX = legacy.getBlockBoundsMaxX(), maxY = legacy.getBlockBoundsMaxY(), maxZ = legacy.getBlockBoundsMaxZ();
                if (maxX <= minX || maxY <= minY || maxZ <= minZ) return null;
                return clampedBox(minX, minY, minZ, maxX, maxY, maxZ, 1);
            } catch (RuntimeException | LinkageError e) {
                shapeFailure(e);
                return null;
            } finally {
                legacy.setBlockBounds((float) x1, (float) y1, (float) z1, (float) x2, (float) y2, (float) z2);
            }
        }
    }

    /** True when the block's legacy selection box is empty: the shape stays targetable (ray traces use the bounds) but no outline is drawn. */
    public boolean hidesOutline(BlockGetter level, BlockPos pos) {
        if (!bound.selectedBox || !(level instanceof LevelAccessor acc)) return false;
        synchronized (legacy) {
            try {
                AxisAlignedBB box = legacy.getSelectedBoundingBoxFromPool(world(acc), pos.getX(), pos.getY(), pos.getZ());
                return box != null && (box.maxX - pos.getX() <= 0 || box.maxY - pos.getY() <= 0 || box.maxZ - pos.getZ() <= 0
                        || box.minX - pos.getX() >= 1 || box.minY - pos.getY() >= 1 || box.minZ - pos.getZ() >= 1
                        || box.maxX <= box.minX || box.maxY <= box.minY || box.maxZ <= box.minZ);
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("hidesOutline", legacy, e, null);
                return false;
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
        if (!bound.hasCollision) return Shapes.empty();
        // a chunk or a mod's own view of a level (Sable's ship collision) reads the level it views (see LevelViews)
        LevelAccessor viewed = org.kylepitcock.legacyconnector.core.LevelViews.of(getter);
        if (viewed == null) {
            // no world at all (a state-only query, Sable's physics voxels): the block's last collision in a world for this metadata,
            // which legacy blocks keyed by metadata answer exactly (an intangible ChromatiCraft relay stays intangible)
            VoxelShape known = lastCollision[meta(state)];
            if (known != null) return known;
        }
        VoxelShape shape = collisionShape(state, getter, viewed, pos, context);
        if (viewed != null) lastCollision[meta(state)] = shape;
        return shape;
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

    private VoxelShape collisionShape(BlockState state, BlockGetter level, LevelAccessor viewed, BlockPos pos, CollisionContext context) {
        if (bound.collisionList && viewed instanceof LevelAccessor acc) {
            // Several boxes (machines, frames): collect what the legacy block adds for a mask around the block.
            java.util.List<Object> boxes = new java.util.ArrayList<>();
            AxisAlignedBB mask = AxisAlignedBB.getBoundingBox(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1, pos.getX() + 2, pos.getY() + 2, pos.getZ() + 2);
            synchronized (legacy) {
                try {
                    updateBounds(acc, pos);
                    legacy.addCollisionBoxesToList(world(acc), pos.getX(), pos.getY(), pos.getZ(), mask, boxes, collidingEntity(context));
                } catch (RuntimeException | LinkageError e) {
                    shapeFailure(e);
                    return Shapes.block();
                }
            }
            VoxelShape shape = Shapes.empty();
            for (Object o : boxes) {
                if (!(o instanceof AxisAlignedBB b)) continue;
                shape = Shapes.or(shape, Shapes.create(b.minX - pos.getX(), b.minY - pos.getY(), b.minZ - pos.getZ(),
                        b.maxX - pos.getX(), b.maxY - pos.getY(), b.maxZ - pos.getZ()));
            }
            return shape;
        }
        if (viewed instanceof LevelAccessor acc) {
            AxisAlignedBB box;
            synchronized (legacy) {
                try {
                    updateBounds(acc, pos);
                    box = legacy.getCollisionBoundingBoxFromPool(world(acc), pos.getX(), pos.getY(), pos.getZ());
                } catch (RuntimeException | LinkageError e) {
                    shapeFailure(e);
                    return Shapes.block();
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
        World world = World.mcc$wrap(level);
        var center = explosion.center();
        var source = explosion.getDirectSourceEntity();
        return new legacyconnector.v1_7_10.net.minecraft.world.Explosion(world, source == null ? null : EntityBridge.wrap(source), center.x, center.y, center.z,
                explosion.radius());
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
            var center = explosion.center();
            var source = explosion.getDirectSourceEntity();
            return Math.max(0.0F, legacy.getExplosionResistance(source == null ? null : EntityBridge.wrap(source), World.mcc$wrap(l),
                    pos.getX(), pos.getY(), pos.getZ(), center.x, center.y, center.z));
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
        }
        return host.mcc$super$canHarvestBlock(state, level, pos, player);
    }

    @HostOverride
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, net.minecraft.world.level.block.entity.BlockEntity be,
            net.minecraft.world.item.ItemStack tool) {
        if (bound.customHarvest && level instanceof ServerLevel) {
            try {
                legacy.harvestBlock(World.mcc$wrap(level), (EntityPlayer) EntityBridge.wrap(player), pos.getX(), pos.getY(), pos.getZ(), meta(state));
                return;
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("playerDestroy", legacy, e, null);
                if (DROP_FAILURES.add(legacy.getClass())) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("harvestBlock of {} failed at {}; using the plain drops", legacy.getClass().getName(), pos, e);
            }
        }
        host.mcc$super$playerDestroy(level, player, pos, state, be, tool);
    }

    @HostOverride
    protected List<net.minecraft.world.item.ItemStack> getDrops(BlockState state, LootParams.Builder params) {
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
        int meta = meta(state);
        Entity breaker = params.getOptionalParameter(LootContextParams.THIS_ENTITY);
        List<ItemStack> legacyDrops;
        if (silk && breaker instanceof Player p && legacy.canSilkHarvest(w, player(p), pos.getX(), pos.getY(), pos.getZ(), meta)) {
            legacyDrops = new ArrayList<>();
            ItemStack s = legacy.mcc$createStackedBlock(meta);
            if (s != null) legacyDrops.add(s);
        } else {
            try {
                legacyDrops = legacy.getDrops(w, pos.getX(), pos.getY(), pos.getZ(), meta, fortune);
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getDrops", legacy, e, null);
                // drops asked for a block whose position holds something else (a Create contraption putting a RotaryCraft engine
                // back where another block now stands drops it there: its getDrops read the other block's tile entity and the
                // server crashed): the block itself
                if (DROP_FAILURES.add(legacy.getClass())) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("getDrops of {} failed at {}; dropping the block itself", legacy.getClass().getName(), pos, e);
                legacyDrops = new ArrayList<>();
                ItemStack s = legacy.mcc$createStackedBlock(meta);
                if (s != null) legacyDrops.add(s);
            }
        }
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        if (legacyDrops != null) {
            for (ItemStack s : legacyDrops) if (s != null && s.mcc$count() > 0) out.add(asDeepStack(s.mcc$modern()));
        }
        return out;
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
                ItemStack picked = legacy.getPickBlock(mop, w, pos.getX(), pos.getY(), pos.getZ(), (EntityPlayer) EntityBridge.wrap(player));
                return picked == null ? net.minecraft.world.item.ItemStack.EMPTY : asDeepStack(picked.mcc$modern());
            } catch (RuntimeException | LinkageError e) {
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

    @HostOverride
    public boolean canEntityDestroy(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        if (!bound.entityDestroy) return host.mcc$super$canEntityDestroy(state, level, pos, entity);
        try {
            return legacy.canEntityDestroy(BlockAccessView.of(level), pos.getX(), pos.getY(), pos.getZ(), EntityBridge.wrap(entity));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canEntityDestroy", legacy, e, null);
            return true;
        }
    }

    @HostOverride
    public net.minecraft.world.item.ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        if (level instanceof LevelAccessor acc) {
            World w = world(acc);
            var item = legacy.getItem(w, pos.getX(), pos.getY(), pos.getZ());
            if (item != null) {
                int damage = legacy.getDamageValue(w, pos.getX(), pos.getY(), pos.getZ());
                if (damage == 0 && metadataPicks(item)) damage = w.getBlockMetadata(pos.getX(), pos.getY(), pos.getZ());
                return asDeepStack(new ItemStack(item, 1, damage).mcc$modern());
            }
        }
        return asDeepStack(host.mcc$super$getCloneItemStack(level, pos, state));
    }

    /** For a deepslate ore variant, converts the ore's item stack into its registered deepslate ore item when one exists. */
    private net.minecraft.world.item.ItemStack asDeepStack(net.minecraft.world.item.ItemStack stack) {
        if (!isDeepVariant() || stack.isEmpty()) return stack;
        var twin = org.kylepitcock.legacyconnector.v1_7_10.bridge.TwinOreItems1710.twinStack(stack);
        return twin != null ? twin : stack;
    }

    /**
     * 1.4.7 to 1.6.4 pick block (the client's middle click): a block whose item has subtypes and whose mod says nothing of the pick damage
     * (no damageDropped, getDamageValue, idPicked or getPickBlock) is picked as the subtype of its own metadata. The base getDamageValue answers
     * damageDropped(meta), which is 0 for such a block, so every Forestry ore picked as apatite.
     */
    private boolean metadataPicks(legacyconnector.v1_7_10.net.minecraft.item.Item item) {
        if (!item.getHasSubtypes() || !(item instanceof legacyconnector.v1_7_10.net.minecraft.item.ItemBlock)
                || legacyconnector.v1_7_10.net.minecraft.block.Block.getBlockFromItem(item) != legacy) return false;
        if (!legacyconnector.v1_6_4.net.minecraft.util.Ids.idEraClass(legacy.getClass())) return false;
        return !overrides(legacy, "damageDropped", int.class) && !overrides(legacy, "getDamageValue", World.class, int.class, int.class, int.class)
                && !overrides(legacy, "idPicked", World.class, int.class, int.class, int.class);
    }
}
