package org.kylebeep.legacyconnector.v1_12_2.adapter;

import org.kylebeep.legacyconnector.core.degraded.LegacyCall;
import org.kylebeep.legacyconnector.util.MergedHandlers;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.util.EnumFacing;
import legacyconnector.v1_12_2.net.minecraft.util.EnumHand;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122;

/**
 * The logic of a hosted 1.12.2 block, shared by its host classes: {@link Legacy1122PlainBlock} (a plain modern block, and its entity, fluid
 * and deepslate-ore kinds) and {@link Legacy1122RailBlock} (a modern rail, for mods' tracks), which forward every block method marked
 * {@link HostOverride} here (generated: tools/dev/gen_block_hosts.py). {@link Legacy1122Block} is the type both share.
 *
 * <p>The modern block standing for a 1.12.2 block. A 1.12 block saved its state as 4 metadata bits, so the modern block keeps exactly
 * that: one {@link #META} property, mapped to the legacy state through the block's own {@code getStateFromMeta}/{@code getMetaFromState}
 * (a rail host keeps its rail shape beside it, always the one of the metadata).</p>
 *
 * <p>Gameplay hooks the mod's block overrides are forwarded with legacy worlds, positions, states and players (as the 1.7.10 adapter
 * does); hooks it does not override keep the modern behaviour. Translated semantics:</p>
 * <ul>
 *     <li>right click: 1.12 called {@code onBlockActivated} for each hand before the item was used; the modern {@code useItemOn} runs
 *     for each hand (also an empty one), so it is the one forwarded, and a false answer lets the item be used;</li>
 *     <li>drops: computed by the legacy code ({@code getItemDropped}, {@code quantityDropped}, {@code damageDropped}, silk touch),
 *     not by loot tables; a mod's own {@code harvestBlock} replaces the modern harvesting;</li>
 *     <li>random ticks: the legacy {@code randomTick} (an update tick by default) when the block asked for them.</li>
 * </ul>
 */
public final class Legacy1122BlockCore {
    /**
     * Legacy blocks whose hardness a legacy script set after they were built (core/scripts/ScriptLegacyProperties): their dig speed asks the
     * legacy hardness, as for a block with its own, since the modern state keeps the destroy time it was built with.
     */
    public static final java.util.Set<Object> SCRIPT_HARDNESS =
            java.util.Collections.synchronizedSet(java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>()));

    public static final IntegerProperty META = IntegerProperty.create("meta", 0, 15);

    /** The modern block this is the logic of (a {@link Legacy1122PlainBlock} or {@link Legacy1122RailBlock}). */
    final Legacy1122Block host;
    /** {@link #host} as a block. */
    final net.minecraft.world.level.block.Block block;

    private final Block legacy;
    private final boolean activated;
    private final boolean clicked;
    private final boolean added;
    private final boolean broken;
    private final boolean neighbor;
    private final boolean updateTick;
    private final boolean randomTick;
    private final boolean displayTick;
    private final boolean placedBy;
    private final boolean harvested;
    private final boolean playerDestroy;
    private final boolean collision;
    /** A mod's own {@code modifyAcceleration} on a water-material block. */
    private final boolean acceleration;
    private final boolean walk;
    private final boolean fallen;
    private final boolean landed;
    private final boolean underwater;
    private final boolean soundType;
    private final boolean sideRendered;
    private final boolean event;
    private final boolean harvest;
    private final boolean removed;
    private final boolean comparator;
    private final boolean pickItem;
    private final boolean collisionList;
    private final boolean pushReaction;
    private final boolean relativeHardness;
    private final boolean positionHardness;
    /** The block traces rays over its collision boxes and has no bounding box of its own (1.12 stairs): those boxes are its outline. */
    private final boolean tracedBoxes;
    /**
     * The block is selected by its own collisionRayTrace, which does not trace its collision boxes (Thermal Dynamics ducts: the arms, servos and
     * filters are cuboids their tile entity hands to the ray tracer, while the bounding box is the centre): 1.12 picked what the ray tracer answers,
     * so the outline and the hit test are that, sampled, instead of the block's static bounds.
     */
    private final boolean rayTraced;
    // hooks taking an IBlockAccess
    private final boolean bounds;
    private final boolean collisionBox;
    /** The block overrides {@code isFireSource} (Forge: fire on top of it never burns out). */
    private final boolean fireSource;
    private final boolean harvestRule;
    /** The block overrides getHarvestTool or getHarvestLevel: 1.12.2 asked them each time, the tags the game reads hold one answer. */
    private final boolean toolAsked;
    /** The block decides itself whether rays meet it (canCollideCheck, isCollidable), or is a fire, which none met. */
    private final boolean rayRule;
    /** The block overrides Forge's doesSideBlockRendering: it decides which faces of its neighbours are hidden. */
    private final boolean hidesSides;
    private final boolean replaceable;
    /** The block overrides isPassable: whether mobs walk through it is its own answer, not its collision shape's. */
    private final boolean passable;
    /** What the material said about a mob's way through, by metadata, kept because a path asks for many cells: 0 not asked yet, 1 open, 2 blocked, 3 the game's own rule. */
    private final byte[] walked = new byte[16];
    /** The block overrides Forge's isFertile: crops on its soil grow as on wet farmland. */
    private final boolean fertile;
    private final boolean lightValue;
    /** The block overrides getRenderType (EnumBlockRenderType.INVISIBLE: only a tile entity renderer or nothing draws it). */
    private final boolean renderType;
    private final boolean lightOpacity;
    /** The block overrides getUseNeighborBrightness: the answer may differ by state. */
    private final boolean neighborBrightness;
    private final boolean slipperiness;
    private final boolean dropsList;
    /** The mod overrides dropBlockAsItemWithChance (a crop's rare extra seed is spawned there, not in getDrops). */
    private final boolean dropWithChance;
    private final boolean pickBlock;
    private final boolean explosionResistance;
    private final boolean flammability;
    private final boolean fireSpread;
    private final boolean flammable;
    private final boolean sustainsPlants;
    private final boolean customExplosion;
    private final boolean redstoneConnect;
    private final boolean weakPowerCheck;
    private final boolean explosionDrops;
    private final boolean rainFill;
    private final boolean enchantBonus;
    /** The mod overrides Forge's isSideSolid / canPlaceTorchOnTop (see {@link org.kylebeep.legacyconnector.core.SolidFaces}). */
    private final boolean sideSolid, torchTop;
    private final boolean entityDestroy;
    private final boolean pathNode;
    private final boolean powerSource;
    private final boolean expDrop;
    /** The mod overrides Forge's {@code isToolEffective(type, state)}. */
    private final boolean ownToolRule;
    private final boolean weakPower;
    private final boolean strongPower;
    private final boolean landingEffects;
    private final boolean runningEffects;
    private final boolean neighborChange, observes;
    private final boolean weakChanges;
    private final boolean beaconColor;
    private final boolean selectedBox;
    private final boolean beaconBase;
    private final boolean validRotations;
    private final boolean localizedName;
    private final boolean turnsState;
    private final boolean mirrorsState;
    private int failures;
    private Read read;
    /** Set while legacy code computes a shape or breaking speed: the shim's defaults ask the modern block again, which must not recurse. */
    private static final ThreadLocal<boolean[]> IN_LEGACY_SHAPE = ThreadLocal.withInitial(() -> new boolean[1]);
    private static final ThreadLocal<boolean[]> IN_LEGACY_HARDNESS = ThreadLocal.withInitial(() -> new boolean[1]);

    Legacy1122BlockCore(Legacy1122Block host, Block legacy) {
        this(host, legacy, true);
    }

    /** @param initial false for a core published again by {@link #rebindAll} (the host's states are registered already) */
    private Legacy1122BlockCore(Legacy1122Block host, Block legacy, boolean initial) {
        this.host = host;
        this.block = (net.minecraft.world.level.block.Block) host;
        this.legacy = legacy;
        Class<?> W = World.class, P = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, S = IBlockState.class;
        this.activated = overrides(legacy, "onBlockActivated", W, P, S, EntityPlayer.class, EnumHand.class, EnumFacing.class, float.class, float.class, float.class);
        this.clicked = overrides(legacy, "onBlockClicked", W, P, EntityPlayer.class);
        this.added = overrides(legacy, "onBlockAdded", W, P, S);
        this.broken = overrides(legacy, "breakBlock", W, P, S);
        this.neighbor = overrides(legacy, "neighborChanged", S, W, P, Block.class, P);
        this.updateTick = overrides(legacy, "updateTick", W, P, S, Random.class);
        this.randomTick = updateTick || overrides(legacy, "randomTick", W, P, S, Random.class);
        this.displayTick = overrides(legacy, "randomDisplayTick", S, W, P, Random.class);
        this.placedBy = overrides(legacy, "onBlockPlacedBy", W, P, S, EntityLivingBase.class, legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class);
        this.harvested = overrides(legacy, "onBlockHarvested", W, P, S, EntityPlayer.class);
        this.playerDestroy = overrides(legacy, "onPlayerDestroy", W, P, S);
        this.collision = overrides(legacy, "onEntityCollision", W, P, S, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
        this.acceleration = legacy.getMaterialLegacy() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER
                && modDeclares(legacy.getClass(), "modifyAcceleration", W, P, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class,
                        legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.class);
        if (legacy.getMaterialLegacy() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.LAVA) org.kylebeep.legacyconnector.core.MaterialLava.known();
        this.walk = overrides(legacy, "onEntityWalk", W, P, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
        this.fallen = overrides(legacy, "onFallenUpon", W, P, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, float.class);
        this.landed = overrides(legacy, "onLanded", W, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
        this.underwater = legacy.getMaterialLegacy() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER
                && !(legacy instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.IFluidBlock)
                && !(legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid);
        this.soundType = overrides(legacy, "getSoundType", S, W, P, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
        // BlockBreakable's own rule is answered in skipRendering without the legacy view
        this.sideRendered = legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockBreakable
                ? LegacyOverrideLookup1122.declaredBelow(legacy.getClass(), java.util.Set.of(legacyconnector.v1_12_2.net.minecraft.block.BlockBreakable.class),
                        "shouldSideBeRendered", S, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class, P, EnumFacing.class)
                : overrides(legacy, "shouldSideBeRendered", S, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class, P, EnumFacing.class);
        this.event = overrides(legacy, "eventReceived", S, W, P, int.class, int.class);
        this.harvest = overrides(legacy, "harvestBlock", W, EntityPlayer.class, P, S, legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity.class,
                legacyconnector.v1_12_2.net.minecraft.item.ItemStack.class);
        this.removed = overrides(legacy, "removedByPlayer", S, W, P, EntityPlayer.class, boolean.class);
        this.comparator = overrides(legacy, "hasComparatorInputOverride", S);
        this.pickItem = overrides(legacy, "getItem", W, P, S);
        Class<?> BB = legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB.class;
        this.collisionList = overrides(legacy, "addCollisionBoxToList", S, W, P, BB, java.util.List.class, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class,
                boolean.class);
        this.pushReaction = overrides(legacy, "getPushReaction", S);
        this.relativeHardness = overrides(legacy, "getPlayerRelativeBlockHardness", S, EntityPlayer.class, W, P);
        this.positionHardness = overrides(legacy, "getBlockHardness", S, W, P);
        Class<?> A = legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class;
        // a 1.8 block that sets its bounds per position (setBlockBoundsBasedOnState) has world-dependent bounds like a 1.12 getBoundingBox override
        boolean byState = legacyconnector.v1_12_2.net.minecraft.block.Block.MCC_BOUNDS_BY_STATE.get(legacy.getClass());
        this.bounds = byState || overrides(legacy, "getBoundingBox", S, A, P);
        this.collisionBox = byState || legacyconnector.v1_12_2.net.minecraft.block.Block.MCC_COLLISION18.get(legacy.getClass()) || overrides(legacy, "getCollisionBoundingBox", S, A, P);
        this.fireSource = overrides(legacy, "isFireSource", W, P, legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.class);
        this.harvestRule = overrides(legacy, "canHarvestBlock", A, P, EntityPlayer.class);
        this.toolAsked = asksTool(legacy);
        this.rayRule = overrides(legacy, "canCollideCheck", S, boolean.class) || overrides(legacy, "isCollidable")
                || legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFire;
        if (rayRule) org.kylebeep.legacyconnector.core.RayPassed.Asked.some();
        if (overrides(legacy, "doesSideBlockRendering", S, A, P, EnumFacing.class)) {
            this.hidesSides = true;
            SidesAsked1122.some();
        } else {
            this.hidesSides = false;
        }
        Class<?> V = legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.class;
        this.tracedBoxes = collisionList && !bounds && overrides(legacy, "collisionRayTrace", S, W, P, V, V);
        this.rayTraced = !tracedBoxes && overrides(legacy, "collisionRayTrace", S, W, P, V, V);
        this.replaceable = overrides(legacy, "isReplaceable", A, P) || overrides(legacy, "getMaterial", S); // Block.isReplaceable asks the state's material
        this.fertile = overrides(legacy, "isFertile", W, P);
        this.passable = overrides(legacy, "isPassable", A, P);
        this.lightValue = positionalLight(legacy);
        // (a 1.8 block states its render type as a number: also without a tile entity base class, -1 or -2 is a block no model draws)
        this.renderType = overrides(legacy, "getRenderType", S) || overrides(legacy, "getRenderType") && Block.MCC_RENDER18.get(legacy.getClass());
        this.lightOpacity = overrides(legacy, "getLightOpacity", S, A, P);
        this.neighborBrightness = overrides(legacy, "getUseNeighborBrightness", S);
        this.slipperiness = overrides(legacy, "getSlipperiness", S, A, P, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
        this.dropWithChance = overrides(legacy, "dropBlockAsItemWithChance", W, P, S, float.class, int.class);
        this.dropsList = overrides(legacy, "getDrops", legacyconnector.v1_12_2.net.minecraft.util.NonNullList.class, A, P, S, int.class)
                || overrides(legacy, "getDrops", A, P, S, int.class);
        this.pickBlock = overrides(legacy, "getPickBlock", S, legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.class, W, P, EntityPlayer.class);
        this.powerSource = overrides(legacy, "canProvidePower", S);
        this.expDrop = overrides(legacy, "getExpDrop", S, A, P, int.class);
        this.ownToolRule = overrides(legacy, "isToolEffective", String.class, S);
        this.weakPower = overrides(legacy, "getWeakPower", S, A, P, EnumFacing.class);
        this.strongPower = overrides(legacy, "getStrongPower", S, A, P, EnumFacing.class);
        this.explosionResistance = ownResistance(legacy);
        Class<?> E = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
        this.flammability = overrides(legacy, "getFlammability", A, P, EnumFacing.class);
        this.fireSpread = overrides(legacy, "getFireSpreadSpeed", A, P, EnumFacing.class);
        this.flammable = overrides(legacy, "isFlammable", A, P, EnumFacing.class);
        this.sustainsPlants = overrides(legacy, "canSustainPlant", S, A, P, EnumFacing.class, legacyconnector.v1_12_2.net.minecraftforge.common.IPlantable.class);
        // Forge's onBlockExploded tells the block (onExplosionDestroy, onBlockDestroyedByExplosion): TNT that lights, a bomb that goes off with it
        Class<?> X = legacyconnector.v1_12_2.net.minecraft.world.Explosion.class;
        java.util.Set<Class<?>> base = java.util.Set.of(Block.class);
        this.customExplosion = overrides(legacy, "onBlockExploded", W, P, X) || LegacyOverrideLookup1122.declaredBelow(legacy.getClass(), base, "onExplosionDestroy", W, P, X)
                || LegacyOverrideLookup1122.declaredBelow(legacy.getClass(), base, "onBlockDestroyedByExplosion", W, P, X);
        this.redstoneConnect = overrides(legacy, "canConnectRedstone", S, A, P, EnumFacing.class);
        this.weakPowerCheck = overrides(legacy, "shouldCheckWeakPower", S, A, P, EnumFacing.class);
        this.explosionDrops = overrides(legacy, "canDropFromExplosion", legacyconnector.v1_12_2.net.minecraft.world.Explosion.class);
        this.validRotations = overrides(legacy, "getValidRotations", W, P);
        this.localizedName = overrides(legacy, "getLocalizedName");
        this.turnsState = overrides(legacy, "withRotation", IBlockState.class, legacyconnector.v1_12_2.net.minecraft.util.Rotation.class);
        this.mirrorsState = overrides(legacy, "withMirror", IBlockState.class, legacyconnector.v1_12_2.net.minecraft.util.Mirror.class);
        this.landingEffects = overrides(legacy, "addLandingEffects", S, legacyconnector.v1_12_2.net.minecraft.world.WorldServer.class, P, S, EntityLivingBase.class, int.class);
        this.runningEffects = overrides(legacy, "addRunningEffects", S, W, P, legacyconnector.v1_12_2.net.minecraft.entity.Entity.class);
        // (a mod's comparator inherits the game's)
        boolean comparator = legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRedstoneComparator;
        this.neighborChange = comparator || overrides(legacy, "onNeighborChange", A, P, P);
        this.observes = overrides(legacy, "observedNeighborChange", S, W, P, Block.class, P);
        this.weakChanges = comparator || overrides(legacy, "getWeakChanges", A, P);
        this.beaconColor = overrides(legacy, "getBeaconColorMultiplier", S, W, P, P);
        this.selectedBox = overrides(legacy, "getSelectedBoundingBox", S, W, P);
        this.beaconBase = overrides(legacy, "isBeaconBase", legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class, P, P);
        this.rainFill = overrides(legacy, "fillWithRain", W, P);
        this.enchantBonus = overrides(legacy, "getEnchantPowerBonus", W, P);
        this.sideSolid = overrides(legacy, "isSideSolid", S, A, P, EnumFacing.class);
        this.torchTop = overrides(legacy, "canPlaceTorchOnTop", S, A, P);
        this.entityDestroy = overrides(legacy, "canEntityDestroy", S, A, P, E);
        this.pathNode = overrides(legacy, "getAiPathNodeType", S, A, P) || overrides(legacy, "getAiPathNodeType", S, A, P, legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving.class)
                || legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockDoor || legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFenceGate;
        try {
            this.read = readNow();
        } catch (RuntimeException | LinkageError e) {
            // a getter that cannot answer yet: the block keeps what registration gave it
        }
        if (!initial) return;
        host.mcc$registerDefaultState(host.mcc$synced(block.getStateDefinition().any().setValue(META, 0)));
        synchronized (BY_LEGACY) {
            BY_LEGACY.computeIfAbsent(legacy, k -> new java.util.ArrayList<>(1)).add(host);
        }
    }

    // ------------------------------------------------------------------ registry overrides

    /** The hosts running each legacy block (a base block and its siblings): a registry override rebinds them all at once. */
    private static final java.util.Map<Block, java.util.List<Legacy1122Block>> BY_LEGACY = new java.util.IdentityHashMap<>();

    /**
     * A registry override (1.12's ForgeRegistry: a later registration under a taken name replaces the entry) put {@code replacement} where
     * {@code original} was: every host running the original publishes a core of the replacement (its overrides read again from its class).
     * The modern blocks, their states and ids stay as they are. Answers the hosts, empty when no host runs the original.
     */
    public static java.util.List<Legacy1122Block> rebindAll(Block original, Block replacement) {
        java.util.List<Legacy1122Block> hosts;
        synchronized (BY_LEGACY) {
            if (original == replacement) return java.util.List.of();
            hosts = BY_LEGACY.remove(original);
            if (hosts == null) return java.util.List.of();
            BY_LEGACY.computeIfAbsent(replacement, k -> new java.util.ArrayList<>(hosts.size())).addAll(hosts);
        }
        for (Legacy1122Block host : hosts) host.mcc$setCore(new Legacy1122BlockCore(host, replacement, false));
        return hosts;
    }

    /** The hosts running {@code legacy}; empty for a block no host runs. */
    public static java.util.List<Legacy1122Block> hostsOf(Block legacy) {
        synchronized (BY_LEGACY) {
            var hosts = BY_LEGACY.get(legacy);
            return hosts == null ? java.util.List.of() : new java.util.ArrayList<>(hosts);
        }
    }

    /**
     * After {@link #rebindAll}: writes what the replacement's constructor set (sound, hardness, resistance, slipperiness, light) into the modern
     * blocks and their states, and once the registries are frozen builds the states' caches again from the replacement's answers.
     */
    public static void refreshSwapped(java.util.List<Legacy1122Block> hosts) {
        boolean cachesBuilt = ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).frozen;
        for (Legacy1122Block host : hosts) {
            Legacy1122BlockCore core = host.mcc$core();
            try {
                core.refreshProperties();
                if (cachesBuilt) org.kylebeep.legacyconnector.util.StateCaches.rebuild(core.block);
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("Registry override of {}: its properties could not be read",
                        core.legacy.getClass().getName(), e);
            }
        }
    }

    /** What {@code BlockBridge1122.register} read of the legacy block's settable fields. */
    private record Read(Object sound, float hardness, float resistance, float slipperiness, int light) {
    }

    private Read readNow() {
        return new Read(legacy.getSoundType(), legacy.mcc$hardness(), legacy.mcc$resistance(), legacy.slipperiness, legacy.mcc$light());
    }

    /**
     * After the mods' postInit: a mod may register its block and set its hardness, resistance, sound, light or slipperiness afterwards (1.12 read
     * them on use). Only blocks whose values changed since registration are written, so nothing else adjusted on a modern block is undone.
     */
    public static void refreshChanged() {
        boolean cachesBuilt = ((net.minecraft.core.MappedRegistry<?>) net.minecraft.core.registries.BuiltInRegistries.BLOCK).frozen;
        java.util.List<Legacy1122Block> all;
        synchronized (BY_LEGACY) {
            all = BY_LEGACY.values().stream().flatMap(java.util.List::stream).toList();
        }
        int changed = 0;
        for (Legacy1122Block host : all) {
            Legacy1122BlockCore core = host.mcc$core();
            try {
                if (core.read == null || core.read.equals(core.readNow())) continue;
                core.refreshProperties();
                if (cachesBuilt) org.kylebeep.legacyconnector.util.StateCaches.rebuild(core.block);
                changed++;
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("The properties set after registration of {} could not be read",
                        core.legacy.getClass().getName(), e);
            }
        }
        if (changed > 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").info("Legacy blocks with properties set after registration: {} updated", changed);
    }

    /** The properties the registration read from the legacy block (BlockBridge1122.register), read again from the one now behind the host. */
    private void refreshProperties() {
        var properties = block.properties();
        var legacySound = legacy.getSoundType();
        if (legacySound != null) {
            var sound = legacySound.mcc$toModern();
            block.soundType = sound;
            properties.soundType = sound;
        }
        float hardness = legacy.mcc$hardness();
        float destroy = hardness < 0 ? -1.0F : hardness;
        // 1.12 kept three times the setResistance value and divided by five when an explosion asked (as at registration)
        float resistance = hardness < 0 ? 3600000.0F : legacy.mcc$resistance() / 5.0F;
        block.explosionResistance = resistance;
        properties.explosionResistance = resistance;
        block.friction = legacy.slipperiness;
        properties.friction = legacy.slipperiness;
        properties.destroyTime = destroy;
        int light = Math.min(15, Math.max(0, legacy.mcc$light()));
        properties.lightEmission = s -> light;
        for (BlockState state : block.getStateDefinition().getPossibleStates()) {
            state.destroySpeed = destroy;
            state.lightEmission = light;
        }
        read = readNow();
    }

    /**
     * Whether the block's or item's class declares the method below the base class: the mod's own classes and the shim's vanilla
     * subclasses (BlockFalling, BlockRotatedPillar, ...) count; Block, Item and ItemBlock themselves do not (their defaults are what
     * the modern game already does); synthesized vanilla classes only pass calls up, so they are looked through.
     */
    private static final ClassValue<Boolean> ASKS_TOOL = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return LegacyOverrideLookup1122.overrides(type, "getHarvestTool", IBlockState.class) || LegacyOverrideLookup1122.overrides(type, "getHarvestLevel", IBlockState.class);
        }
    };

    /** Whether a mod's class answers {@code getHarvestTool} or {@code getHarvestLevel} itself. */
    public static boolean asksTool(Block block) {
        return block != null && ASKS_TOOL.get(block.getClass());
    }

    /** BlockDynamicLiquid.canFlowInto: not into its own material or lava's, nor where isBlocked says so (doors, portals, structure voids, what blocks movement). */
    Boolean mcc$fluidProof(BlockState state, net.minecraft.world.level.material.Fluid fluid) {
        try {
            var material = state(state).getMaterial();
            return material == legacyconnector.v1_12_2.net.minecraft.block.material.Material.PORTAL
                    || material == legacyconnector.v1_12_2.net.minecraft.block.material.Material.STRUCTURE_VOID
                    || material == legacyconnector.v1_12_2.net.minecraft.block.material.Material.LAVA
                    || material == legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER && net.minecraft.world.level.material.Fluids.WATER.isSame(fluid)
                    || legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockDoor || material.blocksMovement();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getMaterial", legacy, e, null);
            return null;
        }
    }

    /** What BlockLiquid.checkForMixing and BlockDynamicLiquid.updateTick ask of the block beside or below lava. */
    boolean mcc$waterMaterial(BlockState state) {
        try {
            return state(state).getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.WATER;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getMaterial", legacy, e, null);
            return false;
        }
    }

    /** What Entity.isInLava asks of every block the entity is in. */
    boolean mcc$lavaMaterial(BlockState state) {
        try {
            return state(state).getMaterial() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.LAVA;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getMaterial", legacy, e, null);
            return false;
        }
    }

    /** Whether a ray trace goes through the block, by its own canCollideCheck. */
    boolean mcc$passedByRays(BlockState state, boolean liquids) {
        if (!rayRule) return false;
        try {
            return !legacy.canCollideCheck(state(state), liquids);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canCollideCheck", legacy, e, null);
            return false;
        }
    }

    boolean hidesSides() {
        return hidesSides;
    }

    /** The block has a shouldSideBeRendered of its own. */
    boolean sideRendered() {
        return sideRendered;
    }

    public static boolean overrides(Object obj, String name, Class<?>... params) {
        return LegacyOverrideLookup1122.overrides(obj.getClass(), name, params);
    }

    private static final java.util.Map<Class<?>, Boolean> OWN_LEAVES_ANSWER = new java.util.concurrent.ConcurrentHashMap<>();

    /** Whether a tree may grow into the hosted block at {@code pos}, when its class overrides {@code canBeReplacedByLeaves}; null: the modern tags decide. */
    public static Boolean mcc$leavesReplaceable(net.minecraft.world.level.LevelSimulatedReader reader, BlockPos pos) {
        if (!(reader instanceof net.minecraft.world.level.BlockGetter level)) return null;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof Legacy1122Block host)) return null;
        Block block = host.legacy();
        if (block == null || !OWN_LEAVES_ANSWER.computeIfAbsent(block.getClass(), c -> overrides(block, "canBeReplacedByLeaves", IBlockState.class,
                legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class))) return null;
        try {
            return block.canBeReplacedByLeaves(state(state), WorldBridge1122.access(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos));
        } catch (RuntimeException | LinkageError e) {
            return null; // asked for every leaf of every tree: no log line, the tags decide
        }
    }

    /** The states of every host: the metadata (a rail host adds its shape). Runs inside the Block constructor, before the core exists. */
    static void defineStates(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(META);
    }

    public Block legacy() {
        return legacy;
    }

    /** {@code IBlockState.useNeighborBrightness()}; asked for every block a chunk mesh looks at, so the state is only looked up for a block with an answer of its own. */
    public boolean mcc$usesNeighborBrightness(BlockState state) {
        try {
            return legacy.getUseNeighborBrightness(neighborBrightness || legacy.mcc$vanilla != null ? state(state) : null);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getUseNeighborBrightness", legacy, e, null);
            return false;
        }
    }

    /** The modern state of a metadata value (with what the host keeps beside it in line: a rail's shape). */
    public BlockState stateForMeta(int meta) {
        return host.mcc$synced(block.defaultBlockState().setValue(META, meta & 15));
    }

    @HostOverride
    public String getDescriptionId() {
        String named = legacy.getUnlocalizedName() + ".name", key = named;
        String readable = legacy.getUnlocalizedName();
        if (org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.placeholder(named)) {
            // blocks without a name all have one key: each goes by its id
            var id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getResourceKey(block).map(k -> k.location()).orElse(null);
            if (id == null) return named; // not registered yet
            key = net.minecraft.Util.makeDescriptionId("block", id);
            readable = id.getPath().replace('/', '_');
        }
        if (!aliased) {
            aliased = true;
            // 1.12 named a block in the world through its item stack (the item's key: an ItemBlock that adds the mod's namespace); a key no lang
            // file has falls back to that, the way the stack of the block is named
            org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.alias(key, () -> nameCandidates(named));
            // a block nothing names (no lang key, no item: a technical block) shows a readable name, never the raw key
            org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.fallbackText(key,
                    org.kylebeep.legacyconnector.v1_7_10.bridge.LegacyLang.readable(readable));
        }
        return key;
    }

    /**
     * The keys a 1.12 block with no text under its own key is named by, as 1.12's tools named it: its item's key (an ItemBlock that adds the
     * mod's namespace), its key with the registry namespace added (the same convention, for a block without an item: a double slab), its
     * pick item's key, and the key of what it is when picked up whole (Silk Touch: the lit state of an ore is called what the ore is).
     */
    private java.util.List<String> nameCandidates(String key) {
        java.util.List<String> keys = new java.util.ArrayList<>(3);
        var item = block.asItem();
        if (item != null && item != net.minecraft.world.item.Items.AIR) keys.add(item.getDescriptionId(new net.minecraft.world.item.ItemStack(item)));
        String ns = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(block).getNamespace();
        int dot = key.indexOf('.');
        if (dot > 0 && key.indexOf(':') < 0) {
            keys.add(key.substring(0, dot + 1) + ns + ":" + key.substring(dot + 1));
            keys.add(key.substring(0, dot + 1) + legacyNamespace() + ":" + key.substring(dot + 1));
        }
        try {
            var pick = legacy.getItem(null, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.ORIGIN, legacy.getDefaultState());
            var modern = pick == null || pick.isEmpty() ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(pick);
            if (modern != null && !modern.isEmpty() && modern.getItem() != item) keys.add(modern.getDescriptionId());
        } catch (RuntimeException | LinkageError e) {
            // a pick item that needs the world: not a candidate
        }
        try {
            var whole = legacy.mcc$silkTouchDrop(legacy.getDefaultState());
            var modern = whole == null || whole.isEmpty() ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(whole);
            if (modern != null && !modern.isEmpty() && modern.getItem() != item) keys.add(modern.getItem().getDescriptionId(modern));
        } catch (RuntimeException | LinkageError e) {
            // the mod's own code cannot answer without a world: not a candidate
        }
        return keys;
    }

    /** The block's legacy registry namespace (the mod id as the mod wrote it; the modern id may be lower-cased or renamed). */
    private String legacyNamespace() {
        try {
            var rn = legacy.getRegistryName();
            return rn == null ? "" : rn.getNamespace();
        } catch (RuntimeException | LinkageError e) {
            return "";
        }
    }

    private volatile boolean aliased;

    /**
     * The block's name as the game shows it (look-at overlays, the stats screen, commands). A block that overrides 1.12's
     * getLocalizedName (a name built from its own state or data) shows that; the rest keep the translated description id.
     */
    @HostOverride
    public net.minecraft.network.chat.MutableComponent getName() {
        if (localizedName) {
            try {
                String name = legacy.getLocalizedName();
                if (name != null) return net.minecraft.network.chat.Component.literal(name);
            } catch (RuntimeException | LinkageError e) {
                failure("getLocalizedName", e);
            }
        }
        return host.mcc$super$getName();
    }

    /** Forge's {@code addLandingEffects}: the block's own particles where an entity lands; true replaces the vanilla dust. */
    @HostOverride
    public boolean addLandingEffects(BlockState state, ServerLevel level, BlockPos pos, BlockState entityState, LivingEntity entity, int particles) {
        if (landingEffects) {
            try {
                if (world(level) instanceof legacyconnector.v1_12_2.net.minecraft.world.WorldServer ws
                        && legacy.addLandingEffects(state(state, level, pos), ws, pos(pos), state(entityState),
                                entity(entity) instanceof EntityLivingBase l ? l : null, particles)) return true;
            } catch (RuntimeException | LinkageError e) {
                failure("addLandingEffects", e);
            }
        }
        return host.mcc$super$addLandingEffects(state, level, pos, entityState, entity, particles);
    }

    /** Forge's {@code addRunningEffects}: the block's own particles under a running entity; true replaces the vanilla ones. */
    @HostOverride
    public boolean addRunningEffects(BlockState state, Level level, BlockPos pos, Entity entity) {
        if (runningEffects) {
            try {
                if (legacy.addRunningEffects(state(state, level, pos), world(level), pos(pos), entity(entity))) return true;
            } catch (RuntimeException | LinkageError e) {
                failure("addRunningEffects", e);
            }
        }
        return host.mcc$super$addRunningEffects(state, level, pos, entity);
    }

    /** Forge's {@code onNeighborChange}: a neighbour's tile entity changed (comparator output, inventories next to the block). */
    @HostOverride
    public void onNeighborChange(BlockState state, LevelReader level, BlockPos pos, BlockPos neighbor) {
        if (neighborChange) {
            try {
                legacy.onNeighborChange(WorldBridge1122.access(level), pos(pos), pos(neighbor));
                return;
            } catch (RuntimeException | LinkageError e) {
                failure("onNeighborChange", e);
            }
        }
        host.mcc$super$onNeighborChange(state, level, pos, neighbor);
    }

    /**
     * 1.12's {@code observedNeighborChange}: a neighbour's state changed, told apart from {@code neighborChanged} (a mod's own observers, crops and
     * detectors). The old world told all six neighbours on the server, where the modern one asks them for their shape; not while a chunk is made. It told the
     * blocks that stand in the world: the modern game also asks one that is about to be put there, whose tile entity does not exist yet.
     */
    @HostOverride
    protected BlockState updateShape(BlockState state, net.minecraft.core.Direction direction, BlockState neighbor, net.minecraft.world.level.LevelAccessor level,
            BlockPos pos, BlockPos neighborPos) {
        if (observes && level instanceof ServerLevel server && server.getBlockState(pos).is(state.getBlock())) {
            try {
                legacy.observedNeighborChange(state(state, server, pos), world(server), pos(pos), StatesBridge1122.toLegacy(neighbor).getBlock(), pos(neighborPos));
            } catch (RuntimeException | LinkageError e) {
                failure("observedNeighborChange", e);
            }
        }
        return host.mcc$super$updateShape(state, direction, neighbor, level, pos, neighborPos);
    }

    /** Forge's {@code getWeakChanges}: whether the block hears {@link #onNeighborChange} through a solid block next to it. */
    @HostOverride
    public boolean getWeakChanges(BlockState state, LevelReader level, BlockPos pos) {
        if (weakChanges) {
            try {
                return legacy.getWeakChanges(WorldBridge1122.access(level), pos(pos));
            } catch (RuntimeException | LinkageError e) {
                failure("getWeakChanges", e);
            }
        }
        return host.mcc$super$getWeakChanges(state, level, pos);
    }

    /** Forge's {@code getBeaconColorMultiplier}: the colour a beacon beam takes through the block (1.12: RGB floats, 1.21: an ARGB int). */
    @HostOverride
    public Integer getBeaconColorMultiplier(BlockState state, LevelReader level, BlockPos pos, BlockPos beaconPos) {
        if (beaconColor && level instanceof Level l) {
            try {
                float[] rgb = legacy.getBeaconColorMultiplier(state(state, l, pos), world(l), pos(pos), pos(beaconPos));
                if (rgb != null && rgb.length >= 3) return mcc$argb(rgb);
            } catch (RuntimeException | LinkageError e) {
                failure("getBeaconColorMultiplier", e);
            }
        }
        return host.mcc$super$getBeaconColorMultiplier(state, level, pos, beaconPos);
    }

    /**
     * The mod's {@code getSelectedBoundingBox} (world coordinates), when it has one: 1.12 drew the outline of the block under the cursor from
     * it, while clicks used the block's own bounds. Null when the mod keeps the default (the modern outline shape is already that).
     */
    public net.minecraft.world.phys.AABB mcc$selectedBox(BlockState state, Level level, BlockPos pos) {
        if (!selectedBox || level == null) return null;
        try {
            var box = legacy.getSelectedBoundingBox(state(state, level, pos), world(level), pos(pos));
            return box == null ? null : new net.minecraft.world.phys.AABB(box.minX, box.minY, box.minZ, box.maxX, box.maxY, box.maxZ);
        } catch (RuntimeException | LinkageError e) {
            failure("getSelectedBoundingBox", e);
            return null;
        }
    }

    /**
     * Forge's {@code isBeaconBase(world, pos, beacon)} at the block's real place, for the beacon's base scan; null when the block does not
     * override it (the beacon then asks the beacon base tag, as for any block).
     */
    public Boolean mcc$beaconBase(Level level, BlockPos pos, BlockPos beacon) {
        if (!beaconBase || level == null) return null;
        try {
            return legacy.isBeaconBase(world(level), pos(pos), pos(beacon));
        } catch (RuntimeException | LinkageError e) {
            failure("isBeaconBase", e);
            return null;
        }
    }

    /** The hardness a piston asks for, at the block's place as 1.12.2's {@code canPush} did (-1: it does not move); {@code modern} for a block that has one for all. */
    public static float pistonHardness(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos, float modern) {
        if (!(state.getBlock() instanceof Legacy1122Block host) || !(getter instanceof Level level)) return modern;
        Legacy1122BlockCore core = host.mcc$core();
        if (core == null || !core.positionHardness) return modern;
        try {
            return core.legacy.getBlockHardness(state(state), world(level), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            core.failure("getBlockHardness", e);
            return modern;
        }
    }

    /** 1.12's beam colour (red, green, blue from 0 to 1) as the opaque ARGB colour 1.21 mixes. */
    public static int mcc$argb(float[] rgb) {
        int r = Math.round(Math.max(0F, Math.min(1F, rgb[0])) * 255F);
        int g = Math.round(Math.max(0F, Math.min(1F, rgb[1])) * 255F);
        int b = Math.round(Math.max(0F, Math.min(1F, rgb[2])) * 255F);
        return 0xFF000000 | r << 16 | g << 8 | b;
    }

    // ------------------------------------------------------------------ helpers

    private static World world(Level level) {
        return WorldBridge1122.wrap(level);
    }

    private static legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos(BlockPos pos) {
        return legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos);
    }

    private static IBlockState state(BlockState state) {
        return StatesBridge1122.toLegacy(state);
    }

    private Boolean tileHeldProperties;
    private static final ThreadLocal<boolean[]> IN_ACTUAL = ThreadLocal.withInitial(() -> new boolean[1]);

    /**
     * Whether a state property outside the metadata is kept by the block's tile entity: the block has a tile entity, answers getActualState (which
     * reads the property back from it) and has a property that changes nothing in getMetaFromState (Colored Redstone's colour). 1.12 stored such a
     * property in the chunk's state; here only the metadata is stored.
     */
    private boolean tileHeldProperties() {
        Boolean known = tileHeldProperties;
        if (known != null) return known;
        boolean result = false;
        try {
            var base = legacy.getDefaultState();
            if (legacy.hasTileEntity(base) && overrides(legacy, "getActualState", IBlockState.class, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class)) {
                int meta = legacy.getMetaFromState(base);
                for (var property : legacy.getBlockState().getProperties()) {
                    boolean any = false;
                    for (Object value : property.getAllowedValues()) {
                        @SuppressWarnings({"unchecked", "rawtypes"})
                        IBlockState changed = base.withProperty((legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty) property, (Comparable) value);
                        if (legacy.getMetaFromState(changed) != meta) {
                            any = true;
                            break;
                        }
                    }
                    if (!any && property.getAllowedValues().size() > 1) {
                        result = true;
                        break;
                    }
                }
            }
        } catch (RuntimeException | LinkageError e) {
            result = false;
        }
        tileHeldProperties = result;
        return result;
    }

    /**
     * The legacy state handed to a world callback. For a block whose tile entity holds a state property (see {@link #tileHeldProperties}) it carries
     * that property: a repeater of Colored Redstone swapping to its powered block builds the new state from the one it is given, and a state
     * without the colour made a red repeater (the tile entity of the new block was created with the default colour).
     */
    private IBlockState state(BlockState state, Level level, BlockPos pos) {
        IBlockState legacyState = state(state);
        if (legacyState == null || level == null || !tileHeldProperties() || IN_ACTUAL.get()[0]) return legacyState;
        IN_ACTUAL.get()[0] = true;
        try {
            IBlockState actual = legacy.getActualState(legacyState, WorldBridge1122.access(level), pos(pos));
            return actual != null ? actual : legacyState;
        } catch (RuntimeException | LinkageError e) {
            return legacyState;
        } finally {
            IN_ACTUAL.get()[0] = false;
        }
    }

    /** Calls a server callback with the state (see {@link #state(BlockState, Level, BlockPos)}), which the world answers too while it runs. */
    private void handing(BlockState state, Level level, BlockPos pos, java.util.function.Consumer<IBlockState> callback) {
        IBlockState handed = state(state, level, pos);
        if (level == null || level.isClientSide || !tileHeldProperties()) callback.accept(handed);
        else org.kylebeep.legacyconnector.v1_12_2.bridge.HandedState1122.during(level, pos, state, handed, () -> callback.accept(handed));
    }

    private static EntityPlayer player(Player p) {
        return p != null && EntityBridge1122.wrap(p) instanceof EntityPlayer e ? e : null;
    }

    private static legacyconnector.v1_12_2.net.minecraft.entity.Entity entity(Entity e) {
        return EntityBridge1122.wrap(e);
    }

    /** Legacy code throwing in a world callback must not crash the server: logged a few times per block, then the call is skipped. */
    private void failure(String callback, Throwable e) {
        if (failures++ < 3) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").error("{} of {} threw; the call is skipped{}", callback, legacy.getClass().getName(),
                    failures == 3 ? " (further failures of this block are not logged)" : "", e);
        }
    }

    // ------------------------------------------------------------------ interaction

    /** A player's right click on a legacy block, a mod's own or one that took a game block's place; whether it took it. */
    public static boolean click(Block legacy, IBlockState legacyState, Level level, BlockPos pos, Player player, EntityPlayer legacyPlayer, InteractionHand hand,
            BlockHitResult hit) {
        Vec3 h = hit.getLocation();
        AutoCloseable aim = org.kylebeep.legacyconnector.core.ClickAim.begin(player, h);
        try {
            return org.kylebeep.legacyconnector.core.worldgen.LegacySearches.click(player, () -> legacy.onBlockActivated(world(level), pos(pos), legacyState, legacyPlayer,
                    hand == InteractionHand.OFF_HAND ? EnumHand.OFF_HAND : EnumHand.MAIN_HAND, EnumFacing.mcc$of(hit.getDirection()), (float) (h.x - pos.getX()),
                    (float) (h.y - pos.getY()), (float) (h.z - pos.getZ())));
        } finally {
            org.kylebeep.legacyconnector.core.ClickAim.end(aim);
        }
    }

    @HostOverride
    protected ItemInteractionResult useItemOn(net.minecraft.world.item.ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
            InteractionHand hand, BlockHitResult hit) {
        if (!activated) return host.mcc$super$useItemOn(stack, state, level, pos, player, hand, hit);
        EntityPlayer p = player(player);
        if (p == null) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        boolean done;
        try {
            done = click(legacy, state(state, level, pos), level, pos, player, p, hand, hit);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("useItemOn", legacy, e, null);
            failure("onBlockActivated", e);
            done = false;
        } finally {
            Stacks1122.flushViews();
        }
        return done ? ItemInteractionResult.sidedSuccess(level.isClientSide) : ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
    }

    @HostOverride
    protected void attack(BlockState state, Level level, BlockPos pos, Player player) {
        if (!clicked) return;
        try {
            legacy.onBlockClicked(world(level), pos(pos), player(player));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("attack", legacy, e, null);
            failure("onBlockClicked", e);
        } finally {
            Stacks1122.flushViews();
        }
    }

    // ------------------------------------------------------------------ lifecycle in the world

    /** A block whose {@code onBlockAdded} ran while its placement was only recorded, and the time that was: the replayed {@code onPlace} skips it once. */
    private record AddedNow(net.minecraft.resources.ResourceKey<Level> dimension, BlockPos pos, Legacy1122BlockCore core, long time) {}

    private static final java.util.Set<AddedNow> ADDED_NOW = java.util.concurrent.ConcurrentHashMap.newKeySet();

    /**
     * Forge's {@code Chunk.setBlockState} told a block with a tile entity at once that it was added, also while the placement by an item was recorded
     * ({@code captureBlockSnapshots}) to be allowed or taken back; only the others heard it afterwards. {@code onBlockPlacedBy} and the code after the
     * write rely on it. Called after a write; {@code before} is what stood there.
     */
    public static void addedWhileRecorded(net.minecraft.world.level.LevelAccessor access, BlockPos pos, BlockState before) {
        if (!(access instanceof ServerLevel level) || !level.captureBlockSnapshots) return;
        BlockState state = level.getBlockState(pos);
        if (!(state.getBlock() instanceof Legacy1122Block host) || before.is(state.getBlock())) return;
        Legacy1122BlockCore core = host.mcc$core();
        if (core == null || !core.added) return;
        var legacyState = state(state);
        try {
            if (!core.legacy.hasTileEntity(legacyState)) return;
            long now = level.getGameTime();
            ADDED_NOW.removeIf(a -> a.time != now); // placements that were taken back
            ADDED_NOW.add(new AddedNow(level.dimension(), pos.immutable(), core, now));
            core.legacy.onBlockAdded(world(level), pos(pos), legacyState);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onPlace", core.legacy, e, null);
            core.failure("onBlockAdded", e);
        }
    }

    @HostOverride
    protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean moving) {
        host.mcc$super$onPlace(state, level, pos, oldState, moving);
        if (!added || oldState.is(block) || !ADDED_NOW.isEmpty() && ADDED_NOW.remove(new AddedNow(level.dimension(), pos.immutable(), this, level.getGameTime()))) return;
        try {
            legacy.onBlockAdded(world(level), pos(pos), state(state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onPlace", legacy, e, null);
            failure("onBlockAdded", e);
        }
    }

    @HostOverride
    protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState newState, boolean moving) {
        // A tile entity block removed as "moving" is carried away whole (Create contraptions, Sable sub-levels copy its NBT); 1.12.2's
        // pistons never moved tile entities, so breakBlock meant destruction and would drop the inventory that also travels (a duplicate).
        boolean carried = moving && state.hasBlockEntity() && level.getBlockEntity(pos) instanceof Legacy1122BlockEntity;
        if (broken && !newState.is(block) && !carried && !org.kylebeep.legacyconnector.core.UnloadingChunk.swaps(level, pos)) {
            try {
                legacy.breakBlock(world(level), pos(pos), state(state));
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("onRemove", legacy, e, null);
                failure("breakBlock", e);
            }
        }
        if (keepsTileEntity(state, level, pos, newState)) return;
        host.mcc$super$onRemove(state, level, pos, newState, moving);
    }

    /** A block of a generator's run that is undone: 1.12.2's {@code Chunk.setBlockState} called {@code breakBlock} for every block that went. */
    void takenBack(net.minecraft.server.level.WorldGenRegion region, BlockPos pos, BlockState state) {
        if (!broken) return;
        org.kylebeep.legacyconnector.core.LegacyModLocks.generation(org.kylebeep.legacyconnector.core.LegacyModLocks.of(legacy), () -> {
            try {
                legacy.breakBlock(WorldBridge1122.wrap((net.minecraft.world.level.LevelAccessor) region), pos(pos), state(state));
            } catch (RuntimeException | LinkageError e) {
                failure("breakBlock", e);
            }
        });
    }

    /**
     * Forge's TileEntity.shouldRefresh: a tile entity that says so survives the change to another block and is hosted by it. Recreating it lost
     * what only the tile entity knew (the colour of a mod's repeater placed next to a power source, at its swap to the powered block).
     */
    private boolean keepsTileEntity(BlockState state, Level level, BlockPos pos, BlockState newState) {
        if (newState.is(block) || !state.hasBlockEntity() || !newState.hasBlockEntity()) return false;
        if (!(level.getBlockEntity(pos) instanceof Legacy1122BlockEntity host) || !host.getType().isValid(newState)) return false;
        // on the client its data may have arrived without anything having asked for the tile entity yet: in 1.12 it was there from the packet on
        var tile = level.isClientSide ? host.legacy() : host.mcc$legacyIfPresent();
        if (tile == null) return false;
        try {
            return !Legacy1122BlockEntity.replaces(tile, world(level), pos(pos), state(state), state(newState));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onRemove", legacy, e, null);
            failure("shouldRefresh", e);
            return false;
        }
    }

    /** The same question for the client, whose chunk drops the block entity of a changed block without {@code onRemove}; Forge's asked on both sides. */
    public static boolean keepsTileEntityOnClient(BlockState state, Level level, BlockPos pos, BlockState newState) {
        if (!(state.getBlock() instanceof Legacy1122Block block)) return false;
        Legacy1122BlockCore core = block.mcc$core();
        return core != null && core.keepsTileEntity(state, level, pos, newState);
    }

    @HostOverride
    protected void neighborChanged(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.block.Block neighborBlock, BlockPos from,
            boolean moving) {
        host.mcc$super$neighborChanged(state, level, pos, neighborBlock, from, moving);
        // what a legacy tile offers per side can depend on its neighbours: let cached capabilities (Create, pipes) re-ask
        if (!level.isClientSide && state.hasBlockEntity()) level.invalidateCapabilities(pos);
        // the changed tile entity stands behind a solid block: 1.12.2's updateComparatorOutputLevel called onNeighborChange there too, today's this
        if (weakChanges && org.kylebeep.legacyconnector.core.NeighbourUpdates.throughABlock(pos, from) && getWeakChanges(state, level, pos)) {
            onNeighborChange(state, level, pos, from);
            return;
        }
        if (!neighbor) return;
        try {
            handing(state, level, pos, s -> legacy.neighborChanged(s, world(level), pos(pos), StatesBridge1122.legacyBlock(neighborBlock.defaultBlockState()), pos(from)));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("neighborChanged", legacy, e, null);
            failure("neighborChanged", e);
        }
    }

    @HostOverride
    protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        if (!updateTick) return;
        World w = world(level);
        try {
            handing(state, level, pos, s -> legacy.updateTick(w, pos(pos), s, w.rand));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("tick", legacy, e, null);
            failure("updateTick", e);
        } finally {
            legacyconnector.v1_12_2.net.minecraft.block.BlockFalling.mcc$updateTickOver();
        }
    }

    @HostOverride
    protected boolean isRandomlyTicking(BlockState state) {
        return legacy.getTickRandomly() && randomTick;
    }

    @HostOverride
    protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        World w = world(level);
        try {
            handing(state, level, pos, s -> legacy.randomTick(w, pos(pos), s, w.rand));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("randomTick", legacy, e, null);
            failure("randomTick", e);
        } finally {
            legacyconnector.v1_12_2.net.minecraft.block.BlockFalling.mcc$updateTickOver(); // Block.randomTick is updateTick
        }
    }

    @HostOverride
    public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
        if (!displayTick) return;
        try {
            legacy.randomDisplayTick(state(state), world(level), pos(pos), new Random(random.nextLong()));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("animateTick", legacy, e, null);
            failure("randomDisplayTick", e);
        }
    }

    @HostOverride
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, net.minecraft.world.item.ItemStack stack) {
        host.mcc$super$setPlacedBy(level, pos, state, placer, stack);
        if (!placedBy) return;
        try {
            var p = placer == null ? null : entity(placer);
            legacy.onBlockPlacedBy(world(level), pos(pos), state(state), p instanceof EntityLivingBase l ? l : null, Stacks1122.view(stack));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("setPlacedBy", legacy, e, null);
            failure("onBlockPlacedBy", e);
        } finally {
            Stacks1122.flushViews();
        }
    }

    @HostOverride
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        // the mod's onBlockHarvested: see onDestroyedByPlayer
        return host.mcc$super$playerWillDestroy(level, pos, state, player);
    }

    @HostOverride
    public boolean onDestroyedByPlayer(BlockState state, Level level, BlockPos pos, Player player, boolean willHarvest,
            net.minecraft.world.level.material.FluidState fluid) {
        if (!removed) {
            // Forge's Block.removedByPlayer began with it, after the tool was told (ItemStack.onBlockDestroyed): the modern playerWillDestroy comes before that
            if (harvested) {
                try {
                    legacy.onBlockHarvested(world(level), pos(pos), state(state), player(player));
                } catch (RuntimeException | LinkageError e) {
                    LegacyCall.failed("onBlockHarvested", legacy, e, null);
                    failure("onBlockHarvested", e);
                }
            }
            return host.mcc$super$onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
        // the mod's removedByPlayer calls onBlockHarvested itself, as Forge's did
        try {
            return legacy.removedByPlayer(state(state), world(level), pos(pos), player(player), willHarvest);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onDestroyedByPlayer", legacy, e, null);
            failure("removedByPlayer", e);
            return host.mcc$super$onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
        }
    }

    @HostOverride
    public void destroy(LevelAccessor level, BlockPos pos, BlockState state) {
        host.mcc$super$destroy(level, pos, state);
        if (!playerDestroy || !(level instanceof Level l)) return;
        try {
            legacy.onPlayerDestroy(world(l), pos(pos), state(state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("destroy", legacy, e, null);
            failure("onPlayerDestroy", e);
        }
    }

    @HostOverride
    protected boolean triggerEvent(BlockState state, Level level, BlockPos pos, int id, int param) {
        boolean handled = host.mcc$super$triggerEvent(state, level, pos, id, param);
        if (!event) {
            // BlockContainer.eventReceived passed the event to the tile entity
            if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockContainer) {
                BlockEntity be = level.getBlockEntity(pos);
                return be != null && be.triggerEvent(id, param) || handled;
            }
            return handled;
        }
        try {
            return legacy.eventReceived(state(state), world(level), pos(pos), id, param) || handled;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("triggerEvent", legacy, e, null);
            failure("eventReceived", e);
            return handled;
        }
    }

    // ------------------------------------------------------------------ entities

    @HostOverride
    protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity) {
        try {
            if (!level.isClientSide && legacy.isBurning(world(level), pos(pos))) org.kylebeep.legacyconnector.core.BurningBlocks.touch(entity);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isBurning", legacy, e, null);
        }
        if (collision) {
            try {
                legacy.onEntityCollision(world(level), pos(pos), state(state), entity(entity));
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("entityInside", legacy, e, null);
                failure("onEntityCollision", e);
            }
        }
        if (acceleration) {
            // 1.12.2 asked every water block an entity was in (World.handleMaterialAcceleration); mods' fluids give their effects there. The push it
            // returns is left alone: the modern fluid moves the entity
            try {
                legacy.modifyAcceleration(world(level), pos(pos), entity(entity), legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d.ZERO);
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("modifyAcceleration", legacy, e, null);
                failure("modifyAcceleration", e);
            }
        }
    }

    /** Whether a class of the mod, below the layer's own, declares the method. */
    static boolean modDeclares(Class<?> cls, String name, Class<?>... params) {
        for (Class<?> c = cls; c != null && !c.getName().startsWith("legacyconnector."); c = c.getSuperclass()) {
            try {
                c.getDeclaredMethod(name, params);
                return true;
            } catch (NoSuchMethodException ignored) {
                // the next class up
            } catch (LinkageError e) {
                return false;
            }
        }
        return false;
    }

    @HostOverride
    public void stepOn(Level level, BlockPos pos, BlockState state, Entity entity) {
        if (!walk) {
            host.mcc$super$stepOn(level, pos, state, entity);
            return;
        }
        if (!org.kylebeep.legacyconnector.core.entity.Footsteps.walks(entity)) return; // canTriggerWalking() came first
        try {
            legacy.onEntityWalk(world(level), pos(pos), entity(entity));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("stepOn", legacy, e, null);
            failure("onEntityWalk", e);
        }
    }

    @HostOverride
    public void fallOn(Level level, BlockState state, BlockPos pos, Entity entity, float distance) {
        if (!fallen) {
            host.mcc$super$fallOn(level, state, pos, entity, distance);
            return;
        }
        try {
            legacy.onFallenUpon(world(level), pos(pos), entity(entity), distance);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("fallOn", legacy, e, null);
            failure("onFallenUpon", e);
            host.mcc$super$fallOn(level, state, pos, entity, distance);
        }
    }

    /**
     * A block of the water material that is no fluid block (underwater plants, corals): 1.12 counted it as water (entities swam in it, it
     * stood in the sea it was placed in); here it holds a water source, as a waterlogged block does, so water is drawn around it, entities
     * swim in it, and breaking it leaves the water behind instead of a hole the neighbouring plants fall into.
     */
    @HostOverride
    protected net.minecraft.world.level.material.FluidState getFluidState(BlockState state) {
        return underwater ? net.minecraft.world.level.material.Fluids.WATER.getSource(false) : host.mcc$super$getFluidState(state);
    }

    /** Forge's per-state {@code getSoundType(state, world, pos, entity)} (blocks whose sounds depend on their variant). */
    @HostOverride
    public net.minecraft.world.level.block.SoundType getSoundType(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
        if (!soundType || !(level instanceof Level l)) return host.mcc$super$getSoundType(state, level, pos, entity);
        try {
            var legacySound = legacy.getSoundType(state(state), world(l), pos(pos), entity == null ? null : entity(entity));
            if (legacySound != null) return legacySound.mcc$toModern();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getSoundType", legacy, e, null);
            failure("getSoundType", e);
        }
        return host.mcc$super$getSoundType(state, level, pos, entity);
    }

    /** {@code Block.onLanded}: what an entity's vertical motion becomes when it lands on the block (slime-like bouncing blocks). */
    @HostOverride
    public void updateEntityAfterFallOn(net.minecraft.world.level.BlockGetter getter, Entity entity) {
        if (!landed) {
            host.mcc$super$updateEntityAfterFallOn(getter, entity);
            return;
        }
        try {
            legacy.onLanded(world(entity.level()), entity(entity));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("updateEntityAfterFallOn", legacy, e, null);
            failure("onLanded", e);
            host.mcc$super$updateEntityAfterFallOn(getter, entity);
        }
    }

    // ------------------------------------------------------------------ vanilla base class rules: glass, ladders, bone meal

    /** BlockBreakable (glass, ice): the faces between two of the same block are not drawn (only the game's own glass asked for the same colour). */
    @HostOverride
    protected boolean skipRendering(BlockState state, BlockState adjacent, net.minecraft.core.Direction direction) {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockBreakable b && b.mcc$hidesSimilarNeighbours() && adjacent.is(block)) {
            return true;
        }
        if (sideRendered && !legacySideRendered(state, adjacent, direction)) return true;
        return host.mcc$super$skipRendering(state, adjacent, direction);
    }

    /**
     * The block's own {@code shouldSideBeRendered} for a face (translucent blocks that hide the faces between two of themselves: Candy World's
     * gummy blocks). The modern rule sees only the two states, so the legacy code is shown a view of just these two blocks; it can hide a face,
     * never draw one the modern occlusion culls.
     */
    private boolean legacySideRendered(BlockState state, BlockState adjacent, net.minecraft.core.Direction direction) {
        try {
            var getter = new TwoBlocks(state, adjacent, BlockPos.ZERO.relative(direction));
            return legacy.shouldSideBeRendered(state(state), org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.access(getter), pos(BlockPos.ZERO),
                    EnumFacing.byIndex(direction.get3DDataValue()));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("shouldSideBeRendered", legacy, e, null);
            failure("shouldSideBeRendered", e);
            return true;
        }
    }

    /** A block view of one block at the origin and one neighbour; air everywhere else. */
    private record TwoBlocks(BlockState self, BlockState neighbour, BlockPos neighbourPos) implements net.minecraft.world.level.BlockGetter {
        @Override
        public net.minecraft.world.level.block.entity.BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            if (pos.equals(BlockPos.ZERO)) return self;
            if (pos.equals(neighbourPos)) return neighbour;
            return net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        }

        @Override
        public net.minecraft.world.level.material.FluidState getFluidState(BlockPos pos) {
            return getBlockState(pos).getFluidState();
        }

        @Override
        public int getHeight() {
            return 384;
        }

        @Override
        public int getMinBuildHeight() {
            return -64;
        }
    }

    @HostOverride
    public boolean isLadder(BlockState state, LevelReader level, BlockPos pos, LivingEntity entity) {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLadder) return true;
        // Forge's Block.isLadder(state, world, pos, entity): mods override it on any block (ladders that are not BlockLadder)
        try {
            var living = entity == null ? null
                    : entity(entity) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLivingBase l ? l : null;
            if (legacy.isLadder(state(state), WorldBridge1122.access(level), pos(pos), living)) return true;
        } catch (RuntimeException | LinkageError e) {
            failure("isLadder", e);
        }
        return host.mcc$super$isLadder(state, level, pos, entity);
    }

    /** Forge's {@code isStickyBlock}: pistons drag the neighbours of a mod's slime-like block along. */
    @HostOverride
    public boolean isStickyBlock(BlockState state) {
        if (overrides(legacy, "isStickyBlock", legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class)) {
            try {
                return legacy.isStickyBlock(state(state));
            } catch (RuntimeException | LinkageError e) {
                failure("isStickyBlock", e);
            }
        }
        return host.mcc$super$isStickyBlock(state);
    }

    /** IGrowable blocks (crops, saplings): bone meal asks and grows them through the legacy code. */
    @HostOverride
    public boolean isValidBonemealTarget(LevelReader level, BlockPos pos, BlockState state) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.IGrowable g) || !(level instanceof Level l)) return false;
        try {
            return g.canGrow(world(l), pos(pos), state(state), l.isClientSide);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isValidBonemealTarget", legacy, e, null);
            failure("canGrow", e);
            return false;
        }
    }

    @HostOverride
    public boolean isBonemealSuccess(Level level, RandomSource random, BlockPos pos, BlockState state) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.IGrowable g)) return false;
        try {
            World w = world(level);
            return g.canUseBonemeal(w, w.rand, pos(pos), state(state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isBonemealSuccess", legacy, e, null);
            failure("canUseBonemeal", e);
            return false;
        }
    }

    @HostOverride
    public void performBonemeal(ServerLevel level, RandomSource random, BlockPos pos, BlockState state) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.IGrowable g)) return;
        try {
            World w = world(level);
            g.grow(w, w.rand, pos(pos), state(state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("performBonemeal", legacy, e, null);
            failure("grow", e);
        }
    }

    // ------------------------------------------------------------------ shape, pistons, breaking speed

    private final net.minecraft.world.phys.shapes.VoxelShape[] staticShapes = new net.minecraft.world.phys.shapes.VoxelShape[16];
    private final boolean[] staticKnown = new boolean[16];

    /** The legacy block's state-only bounds as a shape (null: none, keep the modern one). */
    private net.minecraft.world.phys.shapes.VoxelShape staticShape(BlockState state) {
        int m = state.getValue(META);
        if (staticKnown[m]) return staticShapes[m];
        net.minecraft.world.phys.shapes.VoxelShape shape = null;
        try {
            var b = legacy.mcc$staticBounds(state(state));
            if (b != null) {
                shape = b.minX <= 0 && b.minY <= 0 && b.minZ <= 0 && b.maxX >= 1 && b.maxY >= 1 && b.maxZ >= 1 ? net.minecraft.world.phys.shapes.Shapes.block()
                        : net.minecraft.world.phys.shapes.Shapes.box(Math.max(0, b.minX), Math.max(0, b.minY), Math.max(0, b.minZ), Math.min(1, b.maxX),
                                Math.min(1, b.maxY), Math.min(1, b.maxZ));
            }
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("staticShape", legacy, e, null);
            shape = null;
        }
        staticShapes[m] = shape;
        staticKnown[m] = true;
        return shape;
    }

    @HostOverride
    protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        if (context instanceof RayContext1122 trace && (rayTraced || tracedBoxes) && !IN_LEGACY_SHAPE.get()[0]) {
            var met = askedByTrace(trace, state, pos);
            if (met != null) return met;
        }
        Level level = levelOf(getter);
        if (tracedBoxes && level != null && !IN_LEGACY_SHAPE.get()[0] && level.getBlockState(pos).is(block)) {
            // the block is selected through its collision boxes (1.12 stairs: collisionRayTrace over each box), so they are its outline
            var b = collisionBoxes(state, level, pos, null);
            if (b instanceof org.kylebeep.legacyconnector.core.OwnBoxShape own) return own.clicked((from, to, at) -> clicked(own, state, level, at, from, to));
            if (b != null && !b.isEmpty()) return b;
        }
        if (rayTraced && level != null && !IN_LEGACY_SHAPE.get()[0] && level.getBlockState(pos).is(block)) {
            var b = sampledShape(state, level, pos);
            if (b != null) return b;
        }
        if (bounds && !IN_LEGACY_SHAPE.get()[0]) {
            var b = legacyBox(state, getter, pos, false);
            if (b != null) return level == null ? b : targeted(b, level, pos, context);
        }
        var s = staticShape(state);
        return s != null ? s : host.mcc$super$getShape(state, getter, pos, context);
    }

    /**
     * What an arrow, a thrown thing or a fireball of the game meets on its way through a block with a trace of its own: 1.12.2 traced their step with
     * {@code World.rayTraceBlocks}, which asked the block. Null when the block cannot be asked or its answer names no place in this cell.
     */
    private net.minecraft.world.phys.shapes.VoxelShape metInFlight(BlockState state, Level level, BlockPos pos, net.minecraft.world.entity.Entity flying) {
        var from = org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, flying.position());
        var to = org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, flying.position().add(flying.getDeltaMovement()));
        var start = org.kylebeep.legacyconnector.core.TraceContext.entry(pos, from, to);
        boolean[] guard = IN_LEGACY_SHAPE.get();
        guard[0] = true;
        try {
            var hit = legacy.collisionRayTrace(state(state), world(level), pos(pos),
                    new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(start.x, start.y, start.z),
                    new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(to.x, to.y, to.z));
            if (hit == null) return net.minecraft.world.phys.shapes.Shapes.empty();
            return hit.hitVec == null || hit.sideHit == null ? null : org.kylebeep.legacyconnector.core.TraceContext.behind(pos, hit.hitVec.mcc$modern(),
                    net.minecraft.core.Direction.from3DDataValue(hit.sideHit.getIndex()), to.subtract(from));
        } catch (RuntimeException | LinkageError e) {
            failure("collisionRayTrace", e);
            return null;
        } finally {
            guard[0] = false;
        }
    }

    /**
     * The block's own answer to a look from {@code eye} that the game says ended at {@code hit}, when it has more in it than such a result: an object of a mod's
     * class, the part that was hit. 1.12.2 kept the object the block made ({@code Minecraft.objectMouseOver}) and gave it to the highlight event,
     * {@code getPickBlock} and {@code addHitEffects}; mods cast it. Null otherwise.
     */
    public legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult ownHit(Level level, BlockHitResult hit, net.minecraft.world.phys.Vec3 eye) {
        BlockPos pos = hit.getBlockPos();
        var to = (rayTraced || tracedBoxes) && hit.getType() == net.minecraft.world.phys.HitResult.Type.BLOCK ? org.kylebeep.legacyconnector.core.TraceContext.through(eye, hit.getLocation()) : null;
        if (to == null) return null;
        boolean[] guard = IN_LEGACY_SHAPE.get();
        boolean before = guard[0];
        guard[0] = true;
        try {
            var from = org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, eye);
            to = org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, to);
            var start = org.kylebeep.legacyconnector.core.TraceContext.entry(pos, from, to);
            var own = legacy.collisionRayTrace(state(level.getBlockState(pos)), world(level), pos(pos), new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(start.x, start.y, start.z),
                    new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(to.x, to.y, to.z));
            if (own == null || own.typeOfHit != legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.Type.BLOCK || !pos(pos).equals(own.getBlockPos())) return null;
            return own.getClass() != legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult.class || own.subHit != -1 || own.hitInfo != null ? own : null;
        } catch (RuntimeException | LinkageError e) {
            failure("collisionRayTrace", e);
            return null;
        } finally {
            guard[0] = before;
        }
    }

    /** Where a line meets a block with turned boxes or slopes: 1.12.2 asked its {@code collisionRayTrace}, from where the line enters the cell. */
    private BlockHitResult clicked(org.kylebeep.legacyconnector.core.OwnBoxShape shape, BlockState state, Level level, BlockPos pos, net.minecraft.world.phys.Vec3 from,
            net.minecraft.world.phys.Vec3 to) {
        boolean[] guard = IN_LEGACY_SHAPE.get();
        guard[0] = true;
        try {
            var start = org.kylebeep.legacyconnector.core.TraceContext.entry(pos, from, to);
            var hit = legacy.collisionRayTrace(state(state), world(level), pos(pos), new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(start.x, start.y, start.z),
                    new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(to.x, to.y, to.z));
            if (hit == null) return null;
            if (hit.hitVec != null && hit.sideHit != null) {
                return new BlockHitResult(hit.hitVec.mcc$modern(), net.minecraft.core.Direction.from3DDataValue(hit.sideHit.getIndex()), pos, false);
            }
        } catch (RuntimeException | LinkageError e) {
            failure("collisionRayTrace", e);
        } finally {
            guard[0] = false;
        }
        return shape.clipBounds(from, to, pos);
    }

    /** The block's own {@code collisionRayTrace} for a mod's {@code World.rayTraceBlocks}; null when it failed (the block's box then stands). */
    private net.minecraft.world.phys.shapes.VoxelShape askedByTrace(RayContext1122 trace, BlockState state, BlockPos pos) {
        boolean[] guard = IN_LEGACY_SHAPE.get();
        guard[0] = true;
        try {
            return trace.ask(pos, (from, to) -> legacy.collisionRayTrace(state(state), trace.world, pos(pos),
                    new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(from.x, from.y, from.z),
                    new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(to.x, to.y, to.z)));
        } catch (RuntimeException | LinkageError e) {
            failure("collisionRayTrace", e);
            return null;
        } finally {
            guard[0] = false;
        }
    }

    /**
     * A box larger than the block's cell (each block of a multi-block answers the whole one) for a player's look: the click names the cell the look meets
     * the box in, see {@link org.kylebeep.legacyconnector.core.WholeBox}.
     */
    private net.minecraft.world.phys.shapes.VoxelShape targeted(net.minecraft.world.phys.shapes.VoxelShape shape, Level level, BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        if (shape.isEmpty() || !(context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext ec)
                || !(ec.getEntity() instanceof net.minecraft.world.entity.player.Player player)) return shape;
        var box = shape.bounds().move(pos);
        if (!org.kylebeep.legacyconnector.core.WholeBox.leaves(box, pos)) return shape;
        var eye = player.getEyePosition();
        var end = eye.add((level.isClientSide ? player.getViewVector(1.0F) : player.getLookAngle()).scale(player.blockInteractionRange() + 1.0));
        return org.kylebeep.legacyconnector.core.WholeBox.target(box, pos, org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, eye),
                org.kylebeep.legacyconnector.core.WorldPositions.toFrame(level, pos, end), met -> {
                    var other = level.getBlockState(met);
                    if (!other.is(block)) return false;
                    var its = legacyBox(other, level, met, false);
                    return its != null && !its.isEmpty() && org.kylebeep.legacyconnector.core.WholeBox.same(its.bounds().move(met), box);
                });
    }

    /**
     * The level behind a shape query: the level itself, or the chunk entity movement asks (BlockCollisions passes the chunk as the getter: the
     * mod's collision boxes were never asked while walking, and the empty-world bounds, a full cube for stairs, were walked against).
     */
    private static Level levelOf(net.minecraft.world.level.BlockGetter getter) {
        if (getter instanceof Level level) return level;
        // a chunk or a mod's own view of a level (Sable's ship collision): the level it reads (see LevelViews)
        return org.kylebeep.legacyconnector.core.LevelViews.of(getter) instanceof Level level ? level : null;
    }

    private static final int SAMPLES = 16;
    /** Sampled shapes by position for the client and the server world (a few ticks old at most: attachments change rarely, the outline is asked every frame). */
    private final java.util.concurrent.ConcurrentHashMap<Long, Sampled> sampledClient = new java.util.concurrent.ConcurrentHashMap<>();
    private final java.util.concurrent.ConcurrentHashMap<Long, Sampled> sampledServer = new java.util.concurrent.ConcurrentHashMap<>();

    // Blocks are registry singletons shared by every level. Identical position/state/tick values in two
    // dimensions need not have the same tile-dependent ray shape. A weak reference avoids retaining a closed world.
    private record Sampled(java.lang.ref.WeakReference<Level> level, long tick, BlockState state, net.minecraft.world.phys.shapes.VoxelShape shape) {}

    /** Whether a line's hits lie wholly in the next cell (the sampling rays start a quarter block outside): when the same block stands there, a part of a multiblock's box that cell answers for. */
    static boolean besideCell(double lo, double hi) {
        return hi <= 0.0005 && lo < -0.0005 || lo >= 0.9995 && hi > 1.0005;
    }

    /**
     * The shape a block that is selected by its own collisionRayTrace has: rays along the three axes from both sides, a 16 x 16 grid each, give the
     * voxels it hits between the entry and the exit of each line. The shape is kept for ten ticks. Null when the block never answers.
     */
    private net.minecraft.world.phys.shapes.VoxelShape sampledShape(BlockState state, Level level, BlockPos pos) {
        var cache = level.isClientSide ? sampledClient : sampledServer;
        long now = level.getGameTime();
        Long key = pos.asLong();
        Sampled old = cache.get(key);
        if (old != null && old.level.get() == level && old.state == state && now - old.tick < 10 && now >= old.tick) return old.shape;
        boolean[] guard = IN_LEGACY_SHAPE.get();
        guard[0] = true;
        net.minecraft.world.phys.shapes.VoxelShape shape = null;
        try {
            int n = SAMPLES;
            boolean[][][] grid = new boolean[n][n][n];
            boolean any = false, beside = false;
            var w = world(level);
            var lp = pos(pos);
            var ls = state(state);
            for (int axis = 0; axis < 3; axis++) {
                int a1 = (axis + 1) % 3, a2 = (axis + 2) % 3;
                for (int u = 0; u < n; u++) {
                    for (int v = 0; v < n; v++) {
                        double[] hit = new double[2];
                        boolean[] got = new boolean[2];
                        for (int dir = 0; dir < 2; dir++) {
                            double[] s0 = new double[3], e0 = new double[3];
                            s0[a1] = e0[a1] = (u + 0.5) / n;
                            s0[a2] = e0[a2] = (v + 0.5) / n;
                            s0[axis] = dir == 0 ? -0.25 : 1.25;
                            e0[axis] = dir == 0 ? 1.25 : -0.25;
                            var r = legacy.collisionRayTrace(ls, w, lp,
                                    new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(pos.getX() + s0[0], pos.getY() + s0[1], pos.getZ() + s0[2]),
                                    new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(pos.getX() + e0[0], pos.getY() + e0[1], pos.getZ() + e0[2]));
                            if (r == null || r.hitVec == null) continue;
                            double[] h = {r.hitVec.x - pos.getX(), r.hitVec.y - pos.getY(), r.hitVec.z - pos.getZ()};
                            hit[dir] = h[axis];
                            got[dir] = true;
                        }
                        if (!got[0] && !got[1]) continue;
                        // the line from the entry to the exit; one hit alone marks the voxel it is in
                        double lo = got[0] ? hit[0] : hit[1], hi = got[1] ? hit[1] : hit[0];
                        if (hi < lo) {
                            double t = lo;
                            lo = hi;
                            hi = t;
                        }
                        if (besideCell(lo, hi) && level.getBlockState(pos.relative(net.minecraft.core.Direction.Axis.VALUES[axis], lo < 0 ? -1 : 1)).is(block)) {
                            beside = true;
                            continue;
                        }
                        int i0 = Math.max(0, Math.min(n - 1, (int) Math.floor((lo + 0.0005) * n))), i1 = Math.max(0, Math.min(n - 1, (int) Math.floor((hi - 0.0005) * n)));
                        if (i1 < i0) i1 = i0;
                        for (int i = i0; i <= i1; i++) {
                            int[] c = new int[3];
                            c[axis] = i;
                            c[a1] = u;
                            c[a2] = v;
                            grid[c[0]][c[1]][c[2]] = true;
                            any = true;
                        }
                    }
                }
            }
            if (any) {
                List<net.minecraft.world.phys.shapes.VoxelShape> boxes = new ArrayList<>();
                double d = 1.0D / n;
                for (int y = 0; y < n; y++) {
                    for (int z = 0; z < n; z++) {
                        int x = 0;
                        while (x < n) {
                            if (!grid[x][y][z]) {
                                x++;
                                continue;
                            }
                            int start = x;
                            while (x < n && grid[x][y][z]) x++;
                            boxes.add(net.minecraft.world.phys.shapes.Shapes.box(start * d, y * d, z * d, x * d, (y + 1) * d, (z + 1) * d));
                        }
                    }
                }
                shape = net.minecraft.world.phys.shapes.Shapes.empty();
                shape = net.minecraft.world.phys.shapes.Shapes.or(shape, boxes.toArray(new net.minecraft.world.phys.shapes.VoxelShape[0])).optimize();
            } else if (beside) {
                shape = net.minecraft.world.phys.shapes.Shapes.empty(); // answered, but only next door
            }
        } catch (RuntimeException | LinkageError e) {
            failure("collisionRayTrace", e);
            shape = null;
        } finally {
            guard[0] = false;
        }
        if (cache.size() > 512) cache.clear();
        if (shape != null) cache.put(key, new Sampled(new java.lang.ref.WeakReference<>(level), now, state, shape));
        return shape;
    }

    /** A legacy block-relative box (getBoundingBox or getCollisionBoundingBox at the position) as a shape; null when it cannot be had. */
    private net.minecraft.world.phys.shapes.VoxelShape legacyBox(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos, boolean collision) {
        boolean[] guard = IN_LEGACY_SHAPE.get();
        guard[0] = true;
        try {
            var access = WorldBridge1122.access(getter);
            var ls = state(state);
            var b = collision ? legacy.getCollisionBoundingBox(ls, access, pos(pos)) : legacy.getBoundingBox(ls, access, pos(pos));
            if (b == null) return net.minecraft.world.phys.shapes.Shapes.empty();
            if (b.minX <= 0 && b.minY <= 0 && b.minZ <= 0 && b.maxX >= 1 && b.maxY >= 1 && b.maxZ >= 1 && b.maxX <= 1 && b.maxY <= 1 && b.maxZ <= 1) {
                return net.minecraft.world.phys.shapes.Shapes.block();
            }
            return collision ? org.kylebeep.legacyconnector.core.FlatBoxes.collision(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ)
                    : net.minecraft.world.phys.shapes.Shapes.create(b.minX, b.minY, b.minZ, b.maxX, b.maxY, b.maxZ);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("legacyBox", legacy, e, null);
            failure(collision ? "getCollisionBoundingBox" : "getBoundingBox", e);
            return null;
        } finally {
            guard[0] = false;
        }
    }

    /** See {@link Legacy1122Block#mayCollideBeyondCell}: collision boxes, or a bounding box standing for them, that the block's class works out itself. */
    boolean mayCollideBeyondCell() {
        return collisionList || collisionBox || bounds;
    }

    /** Several collision boxes (machines, pipes, frames): what the mod's addCollisionBoxToList adds for a mask around the block. */
    @HostOverride
    protected net.minecraft.world.phys.shapes.VoxelShape getCollisionShape(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos,
            net.minecraft.world.phys.shapes.CollisionContext context) {
        if (context instanceof RayContext1122 && (rayTraced || tracedBoxes) && !IN_LEGACY_SHAPE.get()[0]) {
            // ignoreBlockWithoutBoundingBox: 1.12 asked only whether there is a collision box, then traced the block as always
            var box = collisionBox ? legacyBox(state, getter, pos, true) : null;
            return box != null && box.isEmpty() ? box : getShape(state, getter, pos, context);
        }
        if (rayTraced && getter instanceof Level flown && org.kylebeep.legacyconnector.core.TraceContext.flies(context) && !IN_LEGACY_SHAPE.get()[0]) {
            var flying = ((net.minecraft.world.phys.shapes.EntityCollisionContext) context).getEntity();
            // arrows and fireballs left out blocks without a collision box, EntityThrowable asked for every block
            if (collisionBox && !(flying instanceof net.minecraft.world.entity.projectile.ThrowableProjectile)) {
                var box = legacyBox(state, getter, pos, true);
                if (box != null && box.isEmpty()) return box;
            }
            var met = metInFlight(state, flown, pos, flying);
            if (met != null) return met;
        }
        if (collisionBox && !collisionList && !IN_LEGACY_SHAPE.get()[0]) {
            var b = legacyBox(state, getter, pos, true);
            if (b != null) return b;
        }
        Level level = levelOf(getter);
        if (!collisionList || level == null || IN_LEGACY_SHAPE.get()[0]) return host.mcc$super$getCollisionShape(state, getter, pos, context);
        if (!level.getBlockState(pos).is(block)) {
            // a candidate state asked about before it is in the world (BlockItem.canPlace): 1.12 asked getCollisionBoundingBox then, never
            // addCollisionBoxToList, and the mod's tile entity does not exist yet (RFTools' shield blocks read it there)
            if (collisionBox) {
                var b = legacyBox(state, getter, pos, true);
                if (b != null) return b;
            }
            return host.mcc$super$getCollisionShape(state, getter, pos, context);
        }
        var query = org.kylebeep.legacyconnector.core.BoxQuery.at(pos, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB.class);
        if (query != null && ownBoxes(query, state, pos)) return net.minecraft.world.phys.shapes.Shapes.empty();
        var entity = context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext ec && ec.getEntity() != null ? entity(ec.getEntity()) : null;
        var shape = collisionBoxes(state, level, pos, entity);
        return shape != null ? shape : host.mcc$super$getCollisionShape(state, getter, pos, context);
    }

    /** A mod asks the world for the boxes in a box: the block puts its own into the list, as in 1.12.2. False when it failed. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private boolean ownBoxes(org.kylebeep.legacyconnector.core.BoxQuery query, BlockState state, BlockPos pos) {
        boolean[] guard = IN_LEGACY_SHAPE.get();
        List<Object> mine = new ArrayList<>();
        guard[0] = true;
        try {
            query.answer(() -> legacy.addCollisionBoxToList(state(state), (World) query.world, pos(pos), (legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB) query.mask,
                    (List) mine, (legacyconnector.v1_12_2.net.minecraft.entity.Entity) query.entity, false));
            query.boxes.addAll(mine);
            return true;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("collisionBoxes", legacy, e, null);
            failure("addCollisionBoxToList", e);
            return false;
        } finally {
            guard[0] = false;
        }
    }

    /**
     * What the mod's addCollisionBoxToList adds for a mask around the block, as one shape (null when it failed). The state given is the
     * stored one, so the call says it is not the actual state, as 1.12's World.getCollisionBoxes did (stairs and fences work out their
     * shape and connections from it).
     */
    private net.minecraft.world.phys.shapes.VoxelShape collisionBoxes(BlockState state, Level level, BlockPos pos,
            legacyconnector.v1_12_2.net.minecraft.entity.Entity entity) {
        List<legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB> boxes = new ArrayList<>();
        var mask = new legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB(pos.getX() - 1, pos.getY() - 1, pos.getZ() - 1, pos.getX() + 2,
                pos.getY() + 2, pos.getZ() + 2);
        boolean[] guard = IN_LEGACY_SHAPE.get();
        guard[0] = true;
        try {
            legacy.addCollisionBoxToList(state(state), world(level), pos(pos), mask, boxes, entity, false);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("collisionBoxes", legacy, e, null);
            failure("addCollisionBoxToList", e);
            return null;
        } finally {
            guard[0] = false;
        }
        boxes.removeIf(java.util.Objects::isNull);
        boolean own = false;
        var shape = new org.kylebeep.legacyconnector.core.BoxShapes();
        for (var b : boxes) {
            own |= OWN_BOXES.get(b.getClass());
            shape.add(b.minX - pos.getX(), b.minY - pos.getY(), b.minZ - pos.getZ(), b.maxX - pos.getX(), b.maxY - pos.getY(), b.maxZ - pos.getZ());
        }
        if (!own) return shape.shape();
        // a turned box or a slope: Entity.move asked each box how far the entity may go
        return org.kylebeep.legacyconnector.core.OwnBoxShape.of(shape.shape(), pos, (axis, other, by) -> {
            var box = legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB.mcc$of(other);
            double left = by;
            for (var b : boxes) {
                left = switch (axis) {
                    case X -> b.calculateXOffset(box, left);
                    case Y -> b.calculateYOffset(box, left);
                    case Z -> b.calculateZOffset(box, left);
                };
            }
            return left;
        });
    }

    private static final ClassValue<Boolean> OWN_BOXES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            return org.kylebeep.legacyconnector.core.OwnBoxShape.hasRules(type, legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB.class,
                    "calculateXOffset", "calculateYOffset", "calculateZOffset");
        }
    };

    @HostOverride
    public net.minecraft.world.level.material.PushReaction getPistonPushReaction(BlockState state) {
        if (!pushReaction) return host.mcc$super$getPistonPushReaction(state);
        try {
            var r = legacy.getPushReaction(state(state));
            return r == null ? host.mcc$super$getPistonPushReaction(state) : r.mcc$modern();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getPistonPushReaction", legacy, e, null);
            return host.mcc$super$getPistonPushReaction(state);
        }
    }

    /** See {@link org.kylebeep.legacyconnector.core.OwnToolRule}. */
    boolean rightTool(BlockState state, net.minecraft.world.item.ItemStack tool) {
        if (!ownToolRule) return false;
        try {
            var held = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.view(tool);
            for (String type : held.getItem().getToolClasses(held)) if (legacy.isToolEffective(type, state(state))) return true;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isToolEffective", legacy, e, null);
        }
        return false;
    }

    @HostOverride
    protected float getDestroyProgress(BlockState state, Player player, net.minecraft.world.level.BlockGetter getter, BlockPos pos) {
        boolean[] guard = IN_LEGACY_HARDNESS.get();
        if (relativeHardness && getter instanceof Level level && !guard[0]) {
            guard[0] = true;
            try {
                return legacy.getPlayerRelativeBlockHardness(state(state), player(player), world(level), pos(pos));
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getDestroyProgress", legacy, e, null);
                failure("getPlayerRelativeBlockHardness", e);
            } finally {
                guard[0] = false;
            }
        }
        if ((positionHardness || toolAsked || !SCRIPT_HARDNESS.isEmpty() && SCRIPT_HARDNESS.contains(legacy)) && getter instanceof Level level) {
            // 1.12's ForgeHooks.blockStrength: the block's own hardness at the position (a tree trunk's grows with its radius); the modern
            // state only knows one fixed destroy time
            try {
                float hardness = legacy.getBlockHardness(state(state), world(level), pos(pos));
                if (hardness < 0.0F) return 0.0F;
                Boolean hooked = hookedHarvest(state, level, pos, player);
                boolean harvests = hooked != null ? hooked : toolAsked ? canHarvestBlock(state, level, pos, player)
                        : net.neoforged.neoforge.event.EventHooks.doPlayerHarvestCheck(player, state, level, pos);
                return player.getDigSpeed(state, pos) / hardness / (harvests ? 30.0F : 100.0F);
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getDestroyProgress", legacy, e, null);
                failure("getBlockHardness", e);
            }
        }
        float progress = host.mcc$super$getDestroyProgress(state, player, getter, pos);
        // 1.12 chose the speed by ForgeHooks' rule; the game's progress was made with its own answer
        Boolean hooked = progress > 0.0F ? hookedHarvest(state, getter, pos, player) : null;
        return hooked == null ? progress : HarvestSpeed.of(progress, hooked, net.neoforged.neoforge.event.EventHooks.doPlayerHarvestCheck(player, state, getter, pos));
    }

    /**
     * Forge's {@code ForgeHooks.canHarvestBlock}, asked only when a mod's mixin added a handler to that class (without one it answers what the
     * game answers); null otherwise, or away from the block's own place in a level.
     */
    private Boolean hookedHarvest(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos, Player player) {
        if (player == null || !(getter instanceof Level level) || !MergedHandlers.in(legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.class)
                || level.getBlockState(pos) != state) return null;
        try {
            return legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.canHarvestBlock(legacy, player(player), world(level), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canHarvestBlock", legacy, e, null);
            failure("ForgeHooks.canHarvestBlock", e);
            return null;
        }
    }

    /** Forge's per-block rule of who gets the drops: IC2's cables are metal that any hand harvests. */
    @HostOverride
    public boolean canHarvestBlock(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos, Player player) {
        if (harvestRule) {
            try {
                return legacy.canHarvestBlock(WorldBridge1122.access(getter), pos(pos), player(player));
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("canHarvestBlock", legacy, e, null);
                failure("canHarvestBlock", e);
            }
        } else if (toolAsked) {
            try {
                EntityPlayer asking = player(player);
                Boolean own = asking == null ? null
                        : legacyconnector.v1_12_2.net.minecraftforge.common.ForgeHooks.mcc$toolHarvests(legacy, asking, WorldBridge1122.access(getter), pos(pos));
                if (own != null) return own;
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getHarvestTool", legacy, e, null);
                failure("getHarvestTool", e);
            }
        }
        Boolean hooked = hookedHarvest(state, getter, pos, player);
        return hooked != null ? hooked : host.mcc$super$canHarvestBlock(state, getter, pos, player);
    }

    /** Forge's {@code isFireSource}: fire on top of the block (peat, netherrack-likes) burns on without fuel. */
    @HostOverride
    public boolean isFireSource(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos, net.minecraft.core.Direction side) {
        if (!fireSource || !(level instanceof Level l)) return host.mcc$super$isFireSource(state, level, pos, side);
        try {
            return legacy.isFireSource(world(l), pos(pos), legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(side));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isFireSource", legacy, e, null);
            return false;
        }
    }

    // ------------------------------------------------------------------ Forge hooks the 1.7.10 adapter has too

    private static EnumFacing facing(net.minecraft.core.Direction d) {
        return d == null ? null : EnumFacing.mcc$of(d);
    }

    /** Forge's {@code getFlammability}: how easily fire burns the block away, by the block's own rule. */
    @HostOverride
    public int getFlammability(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.core.Direction direction) {
        if (!flammability) return host.mcc$super$getFlammability(state, level, pos, direction);
        try {
            return legacy.getFlammability(WorldBridge1122.access(level), pos(pos), facing(direction));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getFlammability", legacy, e, null);
            return 0;
        }
    }

    /** Forge's {@code getFireSpreadSpeed}: how easily fire spreads to the block. */
    @HostOverride
    public int getFireSpreadSpeed(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.core.Direction direction) {
        if (!fireSpread) return host.mcc$super$getFireSpreadSpeed(state, level, pos, direction);
        try {
            return legacy.getFireSpreadSpeed(WorldBridge1122.access(level), pos(pos), facing(direction));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getFireSpreadSpeed", legacy, e, null);
            return 0;
        }
    }

    @HostOverride
    public boolean isFlammable(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.core.Direction direction) {
        if (flammable) {
            try {
                return legacy.isFlammable(WorldBridge1122.access(level), pos(pos), facing(direction));
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("isFlammable", legacy, e, null);
                return false;
            }
        }
        return flammability ? getFlammability(state, level, pos, direction) > 0 : host.mcc$super$isFlammable(state, level, pos, direction);
    }

    /**
     * Forge's {@code canSustainPlant}: whether a plant grows on the block. A legacy plant is asked as itself; a modern plant (vanilla saplings, crops,
     * flowers) as the legacy plant type of its kind, so the soil's rule answers for it too.
     */
    @HostOverride
    public net.neoforged.neoforge.common.util.TriState canSustainPlant(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
            net.minecraft.core.Direction facing, BlockState plant) {
        if (!sustainsPlants) return host.mcc$super$canSustainPlant(state, level, pos, facing, plant);
        legacyconnector.v1_12_2.net.minecraftforge.common.IPlantable plantable;
        if (plant.getBlock() instanceof Legacy1122Block adapter) {
            if (!(adapter.legacy() instanceof legacyconnector.v1_12_2.net.minecraftforge.common.IPlantable p)) return host.mcc$super$canSustainPlant(state, level, pos, facing, plant);
            plantable = p;
        } else {
            plantable = ModernPlant.of(plant);
            if (plantable == null) return host.mcc$super$canSustainPlant(state, level, pos, facing, plant);
        }
        try {
            boolean ok = legacy.canSustainPlant(state(state), WorldBridge1122.access(level), pos(pos), facing(facing), plantable);
            return ok ? net.neoforged.neoforge.common.util.TriState.TRUE : net.neoforged.neoforge.common.util.TriState.FALSE;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canSustainPlant", legacy, e, null);
            return net.neoforged.neoforge.common.util.TriState.DEFAULT;
        }
    }

    /** A modern plant block seen as the 1.12 {@code IPlantable} a soil's {@code canSustainPlant} asks about. */
    private record ModernPlant(BlockState plant, legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType type)
            implements legacyconnector.v1_12_2.net.minecraftforge.common.IPlantable {
        static ModernPlant of(BlockState plant) {
            var block = plant.getBlock();
            if (block instanceof net.minecraft.world.level.block.NetherWartBlock) return new ModernPlant(plant, legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType.Nether);
            if (block instanceof net.minecraft.world.level.block.CropBlock || block instanceof net.minecraft.world.level.block.StemBlock) {
                return new ModernPlant(plant, legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType.Crop);
            }
            if (block instanceof net.minecraft.world.level.block.CactusBlock || block instanceof net.minecraft.world.level.block.DeadBushBlock) {
                return new ModernPlant(plant, legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType.Desert);
            }
            if (block instanceof net.minecraft.world.level.block.SugarCaneBlock) return new ModernPlant(plant, legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType.Beach);
            if (block instanceof net.minecraft.world.level.block.WaterlilyBlock) return new ModernPlant(plant, legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType.Water);
            if (block instanceof net.minecraft.world.level.block.MushroomBlock) return new ModernPlant(plant, legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType.Cave);
            if (block instanceof net.minecraft.world.level.block.BushBlock) return new ModernPlant(plant, legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType.Plains);
            return null;
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraftforge.common.EnumPlantType getPlantType(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world,
                legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            return type;
        }

        @Override
        public IBlockState getPlant(legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
            return state(plant);
        }
    }

    /** Forge's {@code onBlockExploded}: the block's own reaction to being blown up (a mod's bomb block, a block that leaves another behind). */
    @HostOverride
    public void onBlockExploded(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (!customExplosion) {
            host.mcc$super$onBlockExploded(state, level, pos, explosion);
            return;
        }
        try {
            World world = world(level);
            var source = explosion.getDirectSourceEntity();
            legacy.onBlockExploded(world, pos(pos),
                    legacyconnector.v1_12_2.net.minecraft.world.Explosion.mcc$of(world, source == null ? null : entity(source), explosion));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onBlockExploded", legacy, e, null);
            host.mcc$super$onBlockExploded(state, level, pos, explosion);
        }
    }

    /** Forge's {@code canDropFromExplosion}: whether the exploded block drops its items. */
    @HostOverride
    public boolean canDropFromExplosion(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (!explosionDrops || !(level instanceof Level l)) return host.mcc$super$canDropFromExplosion(state, level, pos, explosion);
        try {
            World world = world(l);
            var source = explosion.getDirectSourceEntity();
            return legacy.canDropFromExplosion(
                    legacyconnector.v1_12_2.net.minecraft.world.Explosion.mcc$of(world, source == null ? null : entity(source), explosion));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canDropFromExplosion", legacy, e, null);
            failure("canDropFromExplosion", e);
            return host.mcc$super$canDropFromExplosion(state, level, pos, explosion);
        }
    }

    /** Forge's {@code canConnectRedstone}: whether redstone dust connects to the block from that side (null: the diagonal checks above and below). */
    @HostOverride
    public boolean canConnectRedstone(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, @javax.annotation.Nullable net.minecraft.core.Direction direction) {
        if (!redstoneConnect) return host.mcc$super$canConnectRedstone(state, level, pos, direction);
        try {
            return legacy.canConnectRedstone(state(state), WorldBridge1122.access(level), pos(pos), facing(direction));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canConnectRedstone", legacy, e, null);
            failure("canConnectRedstone", e);
            return host.mcc$super$canConnectRedstone(state, level, pos, direction);
        }
    }

    /**
     * Forge's {@code shouldCheckWeakPower}: whether the strong power of the block's neighbours passes through it (a solid block does; a mod's
     * full-looking machine, glass or cable may say no, a part block yes).
     */
    @HostOverride
    public boolean shouldCheckWeakPower(BlockState state, net.minecraft.world.level.SignalGetter level, BlockPos pos, net.minecraft.core.Direction side) {
        if (!weakPowerCheck) return host.mcc$super$shouldCheckWeakPower(state, level, pos, side);
        try {
            return legacy.shouldCheckWeakPower(state(state), WorldBridge1122.access(level), pos(pos), facing(side));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("shouldCheckWeakPower", legacy, e, null);
            failure("shouldCheckWeakPower", e);
            return host.mcc$super$shouldCheckWeakPower(state, level, pos, side);
        }
    }

    /**
     * 1.12's {@code withRotation}: how the block's state turns with a structure, a schematic or a wrench (the modern rotate). A block that does
     * not override it keeps its state, as in 1.12.
     */
    @HostOverride
    public BlockState rotate(BlockState state, net.minecraft.world.level.block.Rotation rotation) {
        if (!turnsState || rotation == net.minecraft.world.level.block.Rotation.NONE || state.getBlock() != block) return host.mcc$super$rotate(state, rotation);
        try {
            IBlockState turned = legacy.withRotation(state(state), legacyconnector.v1_12_2.net.minecraft.util.Rotation.valueOf(rotation.name()));
            return sameBlock(state, turned);
        } catch (RuntimeException | LinkageError e) {
            failure("withRotation", e);
            return state;
        }
    }

    /** 1.12's {@code withMirror}: how the block's state mirrors with a structure (the modern mirror). */
    @HostOverride
    public BlockState mirror(BlockState state, net.minecraft.world.level.block.Mirror mirror) {
        if (!mirrorsState || mirror == net.minecraft.world.level.block.Mirror.NONE || state.getBlock() != block) return host.mcc$super$mirror(state, mirror);
        try {
            IBlockState turned = legacy.withMirror(state(state), legacyconnector.v1_12_2.net.minecraft.util.Mirror.valueOf(mirror.name()));
            return sameBlock(state, turned);
        } catch (RuntimeException | LinkageError e) {
            failure("withMirror", e);
            return state;
        }
    }

    /** The modern state of a turned legacy state of this block (the state itself when the turn changed block or nothing). */
    private BlockState sameBlock(BlockState state, IBlockState turned) {
        if (turned == null || turned.getBlock() != legacy) return state;
        BlockState modern = StatesBridge1122.toModern(turned);
        return modern != null && modern.getBlock() == block ? modern : state;
    }

    /**
     * Forge's {@code rotateBlock} for a modern wrench or rotation request at the block's place: a quarter turn about the vertical axis, done
     * by the mod's own code or Forge's default (which turns a {@code facing} property), as a 1.12 wrench turned it.
     */
    @HostOverride
    public BlockState rotate(BlockState state, LevelAccessor level, BlockPos pos, net.minecraft.world.level.block.Rotation rotation) {
        // rotate() is a query in the modern game (structure templates, schematics, Create contraptions and Sable ships ask it of virtual levels and of
        // states that are not at pos); the legacy method mutates the world. Run it only for the real server world, on its thread, for the state that
        // stands at pos; anything else gets the pure property rotation.
        if (rotation == net.minecraft.world.level.block.Rotation.NONE || level == null || level.getClass() != ServerLevel.class
                || !((ServerLevel) level).getServer().isSameThread() || ((ServerLevel) level).getBlockState(pos) != state) {
            return host.mcc$super$rotate(state, level, pos, rotation);
        }
        Level l = (Level) level;
        // Forge's getValidRotations: the facings the block can be turned to; none (null or empty) means it cannot be turned, which a
        // wrench asked before turning it
        if (validRotations && !rotatable(l, pos)) return state;
        try {
            World w = world(l);
            EnumFacing axis = facing(rotation == net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90 ? net.minecraft.core.Direction.DOWN : net.minecraft.core.Direction.UP);
            boolean turned = legacy.rotateBlock(w, pos(pos), axis);
            if (turned && rotation == net.minecraft.world.level.block.Rotation.CLOCKWISE_180) legacy.rotateBlock(w, pos(pos), axis);
            return turned ? l.getBlockState(pos) : state;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("rotateBlock", legacy, e, null);
            failure("rotateBlock", e);
            return state;
        }
    }

    /** The block's getValidRotations at its place names any facing (null or none: it cannot be turned there). */
    boolean rotatable(Level level, BlockPos pos) {
        try {
            EnumFacing[] valid = legacy.getValidRotations(world(level), pos(pos));
            return valid != null && valid.length > 0;
        } catch (RuntimeException | LinkageError e) {
            failure("getValidRotations", e);
            return true;
        }
    }

    /** Forge's {@code fillWithRain}: rain falling on the block (a mod's cauldron or barrel fills). */
    @HostOverride
    public void handlePrecipitation(BlockState state, Level level, BlockPos pos, net.minecraft.world.level.biome.Biome.Precipitation precipitation) {
        if (!rainFill || precipitation != net.minecraft.world.level.biome.Biome.Precipitation.RAIN) {
            host.mcc$super$handlePrecipitation(state, level, pos, precipitation);
            return;
        }
        try {
            legacy.fillWithRain(world(level), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("fillWithRain", legacy, e, null);
            failure("fillWithRain", e);
        }
    }

    /** Forge's {@code getEnchantPowerBonus}: a mod's bookshelf powers the enchanting table. */
    @HostOverride
    public float getEnchantPowerBonus(BlockState state, LevelReader level, BlockPos pos) {
        if (!enchantBonus || !(level instanceof Level l)) return host.mcc$super$getEnchantPowerBonus(state, level, pos);
        try {
            return legacy.getEnchantPowerBonus(world(l), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getEnchantPowerBonus", legacy, e, null);
            return 0.0F;
        }
    }

    /** The block's colour on maps, by state and place. */
    @HostOverride
    public net.minecraft.world.level.material.MapColor getMapColor(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
            net.minecraft.world.level.material.MapColor defaultColor) {
        try {
            var color = legacy.getMapColor(state(state), WorldBridge1122.access(level), pos(pos));
            return color == null ? defaultColor : color.mcc$modern();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getMapColor", legacy, e, null);
            return defaultColor;
        }
    }

    /** Forge's {@code canEntityDestroy}: whether the dragon or the wither may break the block. */
    @HostOverride
    public boolean canEntityDestroy(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, Entity entity) {
        if (!entityDestroy) return host.mcc$super$canEntityDestroy(state, level, pos, entity);
        try {
            return legacy.canEntityDestroy(state(state), WorldBridge1122.access(level), pos(pos), EntityBridge1122.wrap(entity));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canEntityDestroy", legacy, e, null);
            return true;
        }
    }

    /**
     * Mob pathing: the block's own {@code getAiPathNodeType}, and mods' doors and fence gates as doors and gates (villagers and zombies open
     * wooden doors, mobs walk through open gates), as the 1.7.10 adapter does.
     */
    @HostOverride
    public net.minecraft.world.level.pathfinder.PathType getBlockPathType(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
            @javax.annotation.Nullable net.minecraft.world.entity.Mob mob) {
        if (!pathNode && !passable) return mcc$pathByMaterial(state, level, pos, mob);
        try {
            var access = WorldBridge1122.access(level);
            IBlockState legacyState = state(state);
            var node = legacy.getAiPathNodeType(legacyState, access, pos(pos),
                    mob == null ? null : EntityBridge1122.wrap(mob) instanceof legacyconnector.v1_12_2.net.minecraft.entity.EntityLiving l ? l : null);
            if (node == null) {
                IBlockState actual = legacy.getActualState(legacyState, access, pos(pos));
                if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockDoor) {
                    boolean open = actual.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockDoor.OPEN);
                    if (open) return net.minecraft.world.level.pathfinder.PathType.DOOR_OPEN;
                    return legacy.getMaterialLegacy() == legacyconnector.v1_12_2.net.minecraft.block.material.Material.IRON
                            ? net.minecraft.world.level.pathfinder.PathType.DOOR_IRON_CLOSED : net.minecraft.world.level.pathfinder.PathType.DOOR_WOOD_CLOSED;
                }
                if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFenceGate) {
                    return actual.getValue(legacyconnector.v1_12_2.net.minecraft.block.BlockFenceGate.OPEN) ? net.minecraft.world.level.pathfinder.PathType.OPEN
                            : net.minecraft.world.level.pathfinder.PathType.FENCE;
                }
                var walked = passable ? walkable(legacy, access, pos(pos)) : null;
                if (walked != null) return walked;
                return mcc$pathByMaterial(state, level, pos, mob);
            }
            return switch (node.name()) {
                case "DANGER_CACTUS" -> net.minecraft.world.level.pathfinder.PathType.DANGER_OTHER;
                case "DAMAGE_CACTUS" -> net.minecraft.world.level.pathfinder.PathType.DAMAGE_OTHER;
                default -> net.minecraft.world.level.pathfinder.PathType.valueOf(node.name());
            };
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getAiPathNodeType", legacy, e, null);
            return host.mcc$super$getBlockPathType(state, level, pos, mob);
        }
    }

    /** WalkNodeProcessor.getPathNodeTypeRaw: a block of the lava material is lava, one without a fluid of today's game too. */
    private net.minecraft.world.level.pathfinder.PathType mcc$pathByMaterial(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos,
            net.minecraft.world.entity.Mob mob) {
        return org.kylebeep.legacyconnector.core.MaterialLava.isLava(state) ? net.minecraft.world.level.pathfinder.PathType.LAVA
                : host.mcc$super$getBlockPathType(state, level, pos, mob);
    }

    /** The last question about a block on a mob's path: 1.12.2 asked {@code isPassable} (its material), the modern game asks whether the collision box is a full cube. */
    @HostOverride
    protected boolean isPathfindable(BlockState state, net.minecraft.world.level.pathfinder.PathComputationType type) {
        if (type == net.minecraft.world.level.pathfinder.PathComputationType.LAND && !passable) { // one that looks at its place was asked before
            int meta = state.getValue(Legacy1122Block.META);
            if (walked[meta] == 0) {
                try {
                    walked[meta] = (byte) (state(state).getMaterial().isLiquid() ? 3 : legacy.isPassable(null, null) ? 1 : 2);
                } catch (RuntimeException | LinkageError e) {
                    LegacyCall.failed("isPassable", legacy, e, null);
                    walked[meta] = 3;
                }
            }
            if (walked[meta] != 3) return walked[meta] == 1;
        }
        return host.mcc$super$isPathfindable(state, type);
    }

    /** 1.12's last question about a block on a mob's path; a liquid was judged by its material before. */
    static net.minecraft.world.level.pathfinder.PathType walkable(Block legacy, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess level,
            legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos) {
        if (level.getBlockState(pos).getMaterial().isLiquid()) return null;
        return legacy.isPassable(level, pos) ? net.minecraft.world.level.pathfinder.PathType.OPEN : net.minecraft.world.level.pathfinder.PathType.BLOCKED;
    }

    /**
     * 1.12 asked {@code isTopSolid} (an opaque full cube by the block's own answers, not its collision box) where fire, torches and plants need a
     * solid top, so a block with a lower collision box (peat: 14/16) still carried fire. The modern check reads this shape, so such a block supports
     * as a full block.
     *
     * <p>What hangs on a side or underneath (vines, ladders, torches on a wall, the arms of fences and panes) asked {@code getBlockFaceShape}, which says
     * SOLID for every block that does not say otherwise, whatever its box: such a face is a whole one here. The top has questions of its own (rails, mobs).
     */
    @HostOverride
    protected net.minecraft.world.phys.shapes.VoxelShape getBlockSupportShape(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos) {
        if (collisionBox && !collisionList && !IN_LEGACY_SHAPE.get()[0]) {
            try {
                var ls = state(state);
                var box = legacyBox(state, getter, pos, true);
                if (box != null && !box.isEmpty() && box.max(net.minecraft.core.Direction.Axis.Y) < 1.0 && legacy.isTopSolid(ls)) {
                    return net.minecraft.world.phys.shapes.Shapes.block();
                }
            } catch (RuntimeException | LinkageError e) {
                // the default shape
            }
        }
        var shape = host.mcc$super$getBlockSupportShape(state, getter, pos);
        if (writtenFor == null) writtenFor = org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(legacy.getClass());
        if (net.minecraft.world.level.block.Block.isShapeFullBlock(shape)) return shape;
        return withSolidFaces(shape, solidFaces(state, getter, pos));
    }

    /** The version the mod was written for when it is hosted from an older one, else empty; null until asked. */
    private String writtenFor;

    /** The sides and the underside that hold what hangs on them in the mod's own version, a bit each ({@code Direction.get3DDataValue}). */
    private int solidFaces(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos) {
        boolean[] guard = IN_LEGACY_SHAPE.get();
        boolean before = guard[0];
        guard[0] = true; // a mod's answer may ask for the block's shape
        try {
            var access = WorldBridge1122.access(getter);
            var ls = state(state);
            var at = pos(pos);
            int faces = 0;
            for (var face : net.minecraft.core.Direction.values()) {
                if (face != net.minecraft.core.Direction.UP
                        && org.kylebeep.legacyconnector.v1_12_2.bridge.BlockFaces1122.holds(legacy, writtenFor, ls, access, at, facing(face))) {
                    faces |= 1 << face.get3DDataValue();
                }
            }
            return faces;
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed(writtenFor.isEmpty() ? "getBlockFaceShape" : "isSideSolid", legacy, e, null);
            return 0;
        } finally {
            guard[0] = before;
        }
    }

    private record Faced(net.minecraft.world.phys.shapes.VoxelShape shape, int faces, net.minecraft.world.phys.shapes.VoxelShape with) {}

    private volatile Faced faced;

    /** The shape with a thin plate on each of these faces. The last one is kept: a block mostly has one shape. */
    private net.minecraft.world.phys.shapes.VoxelShape withSolidFaces(net.minecraft.world.phys.shapes.VoxelShape shape, int faces) {
        if (faces == 0) return shape;
        var last = faced;
        if (last != null && last.shape() == shape && last.faces() == faces) return last.with();
        var with = shape;
        for (var face : net.minecraft.core.Direction.values()) {
            if ((faces >> face.get3DDataValue() & 1) == 0) continue;
            double x0 = face.getStepX() > 0 ? 0.9375 : 0, x1 = face.getStepX() < 0 ? 0.0625 : 1, y1 = face.getStepY() < 0 ? 0.0625 : 1;
            double z0 = face.getStepZ() > 0 ? 0.9375 : 0, z1 = face.getStepZ() < 0 ? 0.0625 : 1;
            with = net.minecraft.world.phys.shapes.Shapes.or(with, net.minecraft.world.phys.shapes.Shapes.box(x0, 0, z0, x1, y1, z1));
        }
        faced = new Faced(shape, faces, with);
        return with;
    }

    /** The mod's own {@code isSideSolid} at the place, or null when its class has none or it failed. */
    Boolean mcc$sideSolid(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos, net.minecraft.core.Direction face) {
        return sideSolid ? mcc$forgeSideSolid(state, getter, pos, face) : null;
    }

    /** Forge's {@code isSideSolid} at the place, the default included (a normal cube, a solid top, half a slab); null when it failed. */
    Boolean mcc$forgeSideSolid(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos, net.minecraft.core.Direction face) {
        if (face == null) return null;
        try {
            return legacy.isSideSolid(state(state), WorldBridge1122.access(getter), pos(pos), facing(face));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isSideSolid", legacy, e, null);
            return null;
        }
    }

    /**
     * Whether the block keeps a chest under it shut: Forge's {@code doesSideBlockChestOpening}, by default the solid bottom, which a block of power or a
     * see-through double slab has although no redstone goes through it; null when it failed.
     */
    Boolean mcc$shutsChest(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos) {
        try {
            return legacy.doesSideBlockChestOpening(state(state), WorldBridge1122.access(getter), pos(pos), EnumFacing.DOWN);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("doesSideBlockChestOpening", legacy, e, null);
            return null;
        }
    }

    /** 1.12.2's EntityFallingBlock told the block that it had landed (an anvil's sound, a mod's effect). */
    void mcc$landed(Level level, BlockPos pos, BlockState fallen, BlockState hit) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFalling falling)) return;
        try {
            falling.onEndFalling(world(level), pos(pos), state(fallen), StatesBridge1122.toLegacy(hit));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onEndFalling", legacy, e, null);
        }
    }

    void mcc$brokeFalling(Level level, BlockPos pos) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockFalling falling)) return;
        try {
            falling.onBroken(world(level), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("onBroken", legacy, e, null);
        }
    }

    /** The mod's answer to a block of the game that 1.12.2 had ({@code BlockAskers1122}). */
    Boolean mcc$holds(org.kylebeep.legacyconnector.core.SolidFaces.Asker asker, net.minecraft.world.level.block.Block who, BlockState state,
            net.minecraft.world.level.BlockGetter getter, BlockPos pos, net.minecraft.core.Direction face) {
        if (face == null) return null;
        if (writtenFor == null) writtenFor = org.kylebeep.legacyconnector.util.LegacyCallers.sourceVersion(legacy.getClass());
        if (!writtenFor.isEmpty() && !writtenFor.startsWith("1.12")) return null;
        boolean[] guard = IN_LEGACY_SHAPE.get();
        boolean before = guard[0];
        guard[0] = true; // a mod's answer may ask for the block's shape
        try {
            return org.kylebeep.legacyconnector.v1_12_2.bridge.BlockAskers1122.holds(asker, who, state(state), WorldBridge1122.access(getter), pos(pos), facing(face));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getBlockFaceShape", legacy, e, null);
            return null;
        } finally {
            guard[0] = before;
        }
    }

    /** Whether the mod's own {@code canPlaceTorchOnTop} lets a torch stand here. */
    boolean mcc$torchOnTop(BlockState state, net.minecraft.world.level.BlockGetter getter, BlockPos pos) {
        if (!torchTop) return false;
        try {
            return legacy.canPlaceTorchOnTop(state(state), WorldBridge1122.access(getter), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canPlaceTorchOnTop", legacy, e, null);
            return false;
        }
    }

    // ------------------------------------------------------------------ redstone

    @HostOverride
    protected boolean hasAnalogOutputSignal(BlockState state) {
        if (!comparator) return false;
        try {
            return legacy.hasComparatorInputOverride(state(state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("hasAnalogOutputSignal", legacy, e, null);
            return false;
        }
    }

    @HostOverride
    protected int getAnalogOutputSignal(BlockState state, Level level, BlockPos pos) {
        try {
            return legacy.getComparatorInputOverride(state(state), world(level), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getAnalogOutputSignal", legacy, e, null);
            failure("getComparatorInputOverride", e);
            return 0;
        }
    }

    // ------------------------------------------------------------------ drops

    /** The drops the legacy block gives at a position (its default rule unless the mod changed the parts it is made of). */
    public List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> legacyDrops(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos,
            IBlockState state, int fortune) {
        try {
            if (dropsList) {
                // Forge asked the List form, which by default fills through the NonNullList one: a mod may override either (IC2's machines
                // and cables override the List form, whose drops were never asked)
                var drops = legacy.getDrops(world, pos, state, fortune);
                return drops == null ? List.of() : drops;
            }
            return legacy.mcc$defaultDrops(state, fortune);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("legacyDrops", legacy, e, null);
            failure("getDrops", e);
            return List.of();
        }
    }

    @HostOverride
    protected List<net.minecraft.world.item.ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        try {
            return drops(legacy, state(state), params, dropWithChance, this::legacyDrops);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getDrops", legacy, e, null);
            failure("getDrops", e);
            return List.of();
        }
    }

    /** The mod's own list of drops at a place, asked with the tool's fortune. */
    @FunctionalInterface
    public interface DropList {
        List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> of(World world, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos pos, IBlockState state,
                int fortune);
    }

    /**
     * What a legacy block drops for the loot call: itself under silk touch where it says so, else its {@code list}, or, {@code withChance}, what its
     * {@code dropBlockAsItemWithChance} spawns.
     */
    public static List<net.minecraft.world.item.ItemStack> drops(Block legacy, IBlockState legacyState, LootParams.Builder params, boolean withChance, DropList list) {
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
        final int fortuneLevel = fortune;
        Float blast = params.getOptionalParameter(LootContextParams.EXPLOSION_RADIUS); // only where the game's own blocks lose drops too
        final float chance = blast == null || blast <= 1.0F ? 1.0F : 1.0F / blast; // 1.12's Explosion.doExplosionB, for each stack
        World w = WorldBridge1122.wrap(level);
        Entity breaker = params.getOptionalParameter(LootContextParams.THIS_ENTITY);
        List<legacyconnector.v1_12_2.net.minecraft.item.ItemStack> drops;
        if (silk && legacy.canSilkHarvest(w, pos(pos), legacyState, breaker instanceof Player p ? player(p) : null)) {
            drops = new ArrayList<>();
            drops.add(legacy.mcc$silkTouchDrop(legacyState));
        } else {
            // 1.12.2's harvestBlock named the player to getDrops through the block's harvesters
            EntityPlayer harvester = breaker instanceof Player p ? player(p) : null;
            if (harvester != null) Block.mcc$harvester(harvester);
            try {
                drops = withChance
                        ? Block.mcc$captureSpawns(legacy, () -> legacy.dropBlockAsItemWithChance(w, pos(pos), legacyState, chance, fortuneLevel))
                        : list.of(w, pos(pos), legacyState, fortune);
                if (!withChance && chance < 1.0F) drops = drops.stream().filter(s -> w.rand.nextFloat() <= chance).toList();
            } finally {
                if (harvester != null) Block.mcc$harvester(null);
            }
        }
        List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
        for (var s : drops) if (s != null && !s.isEmpty()) out.add(Stacks1122.toModern(s));
        return out;
    }

    /** A mod's own harvestBlock replaces the modern harvesting (exhaustion and drops), as in 1.12. */
    @HostOverride
    public void playerDestroy(Level level, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity, net.minecraft.world.item.ItemStack tool) {
        var te = blockEntity instanceof Legacy1122BlockEntity hosted ? hosted.legacy() : null;
        if (!harvest && !namesDrop(te)) {
            host.mcc$super$playerDestroy(level, player, pos, state, blockEntity, tool);
            return;
        }
        try {
            legacy.harvestBlock(world(level), player(player), pos(pos), state(state), te, Stacks1122.view(tool));
            if (level instanceof ServerLevel server) ownExperience(server, player, pos, state, blockEntity, tool);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("playerDestroy", legacy, e, null);
            failure("harvestBlock", e);
        } finally {
            Stacks1122.flushViews();
        }
    }

    /** See {@link org.kylebeep.legacyconnector.core.SilkExperience}. */
    Integer refusedSilkExperience(ServerLevel level, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity, net.minecraft.world.item.ItemStack tool) {
        if (!expDrop) return null;
        try {
            if (legacy.canSilkHarvest(world(level), pos(pos), state(state), player(player))) return null;
            return getExpDrop(state, level, pos, blockEntity, player, tool);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canSilkHarvest", legacy, e, null);
            return null;
        }
    }

    /** 1.12.2 dropped the experience after harvestBlock, whoever dropped the items: what the break event answered, by default the block's getExpDrop without silk touch. */
    private void ownExperience(ServerLevel level, Player player, BlockPos pos, BlockState state, BlockEntity blockEntity, net.minecraft.world.item.ItemStack tool) {
        World world = world(level);
        if (!level.getGameRules().getBoolean(net.minecraft.world.level.GameRules.RULE_DOBLOCKDROPS)) return; // 1.12.2's dropXpOnBlockBreak asked doTileDrops, 1.7.10's did not
        int exp = org.kylebeep.legacyconnector.core.BreakExperience.due(level, pos, () -> {
            if (!expDrop || org.kylebeep.legacyconnector.core.BreakExperience.silkTouch(level, tool)
                    && legacy.canSilkHarvest(world, pos(pos), state(state), player(player))) return 0;
            return getExpDrop(state, level, pos, blockEntity, player, tool);
        });
        if (exp > 0) legacy.dropXpOnBlockBreak(world, pos(pos), exp);
    }

    private boolean namesDrop(legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity te) {
        if (!(legacy instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockContainer container)) return false;
        try {
            return container.mcc$namesDrop(te);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("hasCustomName", te, e, null);
            return false;
        }
    }

    private Boolean subtypeItems;

    /** The block's item has several subtypes: the pick-block key gives the one of the clicked state (getItem: damageDropped), not the first. */
    private boolean hasSubtypeItems() {
        Boolean b = subtypeItems;
        if (b == null) {
            var item = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.itemOf(legacy);
            if (item == null) return false;
            subtypeItems = b = org.kylebeep.legacyconnector.v1_12_2.bridge.ItemBridge1122.variants(item).size() > 1;
        }
        return b;
    }

    @HostOverride
    public net.minecraft.world.item.ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state) {
        return cloneItemStack(level, pos, state, null, null);
    }

    /** Forge's pick-block with the player and the hit, which mods read (IC2 Classic's cables check whether the player sneaks). */
    @HostOverride
    public net.minecraft.world.item.ItemStack getCloneItemStack(BlockState state, net.minecraft.world.phys.HitResult target, LevelReader level,
            BlockPos pos, Player player) {
        return cloneItemStack(level, pos, state, target, player);
    }

    private net.minecraft.world.item.ItemStack cloneItemStack(LevelReader level, BlockPos pos, BlockState state, net.minecraft.world.phys.HitResult target,
            Player player) {
        if (pickBlock && level instanceof Level l) {
            try {
                var at = target != null ? target.getLocation() : net.minecraft.world.phys.Vec3.atCenterOf(pos);
                var side = target instanceof net.minecraft.world.phys.BlockHitResult b ? legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.mcc$of(b.getDirection())
                        : legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP;
                var hit = new legacyconnector.v1_12_2.net.minecraft.util.math.RayTraceResult(
                        new legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d(at.x, at.y, at.z), side, pos(pos));
                var own = player != null && target instanceof BlockHitResult met ? ownHit(l, met, player.getEyePosition()) : null;
                if (own != null) hit = own;
                var s = legacy.getPickBlock(state(state), hit, world(l), pos(pos), player == null ? null : player(player));
                if (s != null && !s.isEmpty()) return Stacks1122.toModern(s);
            } catch (RuntimeException | LinkageError | StackOverflowError e) { // a mod's two shapes of this method can call each other
                LegacyCall.failed("getPickBlock", legacy, e, null);
                failure("getPickBlock", e);
            }
        }
        if ((pickItem || hasSubtypeItems()) && level instanceof Level l) {
            try {
                var s = legacy.getItem(world(l), pos(pos), state(state));
                if (s != null && !s.isEmpty()) return Stacks1122.toModern(s);
            } catch (RuntimeException | LinkageError | StackOverflowError e) { // a mod's two shapes of this method can call each other
                LegacyCall.failed("getPickBlock", legacy, e, null);
                failure("getItem", e);
            }
        }
        return host.mcc$super$getCloneItemStack(level, pos, state);
    }

    // ------------------------------------------------------------------ hooks taking an IBlockAccess

    @HostOverride
    public boolean isFertile(BlockState state, net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos) {
        if (!fertile || !(level instanceof net.minecraft.world.level.Level world)) return host.mcc$super$isFertile(state, level, pos);
        try {
            return legacy.isFertile(world(world), pos(pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isFertile", legacy, e, null);
            return host.mcc$super$isFertile(state, level, pos);
        }
    }

    @HostOverride
    protected boolean canBeReplaced(BlockState state, net.minecraft.world.item.context.BlockPlaceContext context) {
        if (!replaceable) return host.mcc$super$canBeReplaced(state, context);
        try {
            return legacy.isReplaceable(world(context.getLevel()), pos(context.getClickedPos()));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("canBeReplaced", legacy, e, null);
            failure("isReplaceable", e);
            return host.mcc$super$canBeReplaced(state, context);
        }
    }

    /**
     * EnumBlockRenderType.INVISIBLE: the block's model is not drawn (invisible helper blocks, blocks drawn by their tile entity renderer).
     * ENTITYBLOCK_ANIMATED: 1.12's chunk renderer skipped it too, only the tile entity renderer draws it (animated plants drew their
     * static block model inside the moving one).
     */
    @HostOverride
    protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        if (!renderType) return host.mcc$super$getRenderShape(state);
        try {
            var type = legacy.getRenderType(state(state));
            if (type == legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.INVISIBLE) {
                return net.minecraft.world.level.block.RenderShape.INVISIBLE;
            }
            if (type == legacyconnector.v1_12_2.net.minecraft.util.EnumBlockRenderType.ENTITYBLOCK_ANIMATED) {
                return net.minecraft.world.level.block.RenderShape.ENTITYBLOCK_ANIMATED;
            }
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getRenderShape", legacy, e, null);
            failure("getRenderType", e);
        }
        return host.mcc$super$getRenderShape(state);
    }

    @HostOverride
    public int getLightEmission(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        if (!lightValue) return host.mcc$super$getLightEmission(state, level, pos);
        var view = org.kylebeep.legacyconnector.core.LightViews.forQuery(state, level, pos);
        if (view == null) return host.mcc$super$getLightEmission(state, level, pos);
        try {
            return Math.max(0, Math.min(15, legacy.getLightValue(state(state), WorldBridge1122.access(view), pos(pos))));
        } catch (RuntimeException | LinkageError | StackOverflowError e) {
            LegacyCall.failed("getLightEmission", legacy, e, null);
            failure("getLightValue", e);
            return host.mcc$super$getLightEmission(state, level, pos);
        }
    }

    /** A chunk being lit is searched for light sources by block state: one whose light the legacy code works out must say so. */
    @HostOverride
    public boolean hasDynamicLightEmission(BlockState state) {
        return lightValue || host.mcc$super$hasDynamicLightEmission(state);
    }

    /**
     * Whether the block works out its light itself, so the declared value ({@code setLightLevel}) does not say what it gives: it overrides
     * Forge's {@code getLightValue(state, world, pos)}, the 1.9+ {@code getLightValue(state)}, or 1.8.9's {@code getLightValue(world, pos)} or
     * {@code getLightValue()}.
     */
    static boolean positionalLight(Object block) {
        Class<?> S = IBlockState.class, A = legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class,
                P = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
        // Forge's fluid blocks work it out of the level, but only for a fluid that gives light
        if (block instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidBase fluid && !fluid.mcc$scalesLight()
                && !LegacyOverrideLookup1122.overridesBeforeConnectorBase(block.getClass(), "getLightValue", S, A, P)
                && !LegacyOverrideLookup1122.overridesBeforeConnectorBase(block.getClass(), "getLightValue", S)) return false;
        return overrides(block, "getLightValue", S, A, P) || overrides(block, "getLightValue", S)
                || overrides(block, "getLightValue", A, P) || overrides(block, "getLightValue");
    }

    /**
     * How much the block darkens the smooth light of the faces beside it: 1.12's {@code getAmbientOcclusionLightValue}, 0.2 for a normal cube and 1 for any
     * other block. The game's own answer goes by the collision shape asked without a world, a full cube for a block whose boxes only a world tells
     * (stairs): the slabs beside a mod's stairs were almost black.
     */
    @HostOverride
    protected float getShadeBrightness(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        try {
            return legacy.getAmbientOcclusionLightValue(state(state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getShadeBrightness", legacy, e, null);
            return host.mcc$super$getShadeBrightness(state, level, pos);
        }
    }

    /**
     * 1.12.2 dimmed light by the block's own light opacity alone ({@code World.getRawLight}; Block's constructor starts it with 255 for an opaque cube and 0
     * for every other block, Forge's fluids too, unless the mod set one). The game's default goes by the shape and the
     * fluid, so a full see-through block and a mod's water took light away.
     */
    @HostOverride
    protected int getLightBlock(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        if (!lightOpacity || level == net.minecraft.world.level.EmptyBlockGetter.INSTANCE && opacityByPlace(state)) {
            try {
                int own = legacy.getLightOpacity(state(state));
                // the game's answer costs the block's shape, and only counts for a block that takes all light
                return own < 15 ? ownLightBlock(15, own) : ownLightBlock(gameLightBlock(state, level, pos), own);
            } catch (RuntimeException | LinkageError e) {
                LegacyCall.failed("getLightBlock", legacy, e, null);
                return gameLightBlock(state, level, pos);
            }
        }
        var view = org.kylebeep.legacyconnector.core.LightViews.forQuery(state, level, pos);
        if (view == null) return gameLightBlock(state, level, pos);
        try {
            return Math.max(0, Math.min(15, legacy.getLightOpacity(state(state), WorldBridge1122.access(view), pos(pos))));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getLightBlock", legacy, e, null);
            failure("getLightOpacity", e);
            return gameLightBlock(state, level, pos);
        }
    }

    /** Whether it says by place how much light it takes, for a state with a tile entity; every other state's answer is kept with the state. */
    public boolean opacityByPlace(BlockState state) {
        return lightOpacity && state.hasBlockEntity();
    }

    /** The game's own answer, which goes by the block's shape: never through the level on a light thread ({@link org.kylebeep.legacyconnector.core.LightViews#forGame}). */
    private int gameLightBlock(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos) {
        return host.mcc$super$getLightBlock(state, org.kylebeep.legacyconnector.core.LightViews.forGame(state, level, pos), pos);
    }

    /**
     * What a block takes from the light by its own opacity, an opaque cube too: one the mod gave a smaller number lets light in. Stairs and half
     * slabs are opaque to light yet lit by their neighbours in 1.12.2 (useNeighborBrightness); as with the game's own, light passes the empty part of the cell ({@code game} is 0 for such a shape).
     */
    static int ownLightBlock(int game, int own) {
        if (own >= 15 && game == 0) return 0;
        return Math.max(0, Math.min(15, own));
    }

    @HostOverride
    public float getFriction(BlockState state, LevelReader level, BlockPos pos, Entity entity) {
        if (!slipperiness) return legacy.slipperiness; // read live, as in 1.12: a mod may change the field at any time
        try {
            return legacy.getSlipperiness(state(state), WorldBridge1122.access(level), pos(pos), entity == null ? null : entity(entity));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getFriction", legacy, e, null);
            failure("getSlipperiness", e);
            return host.mcc$super$getFriction(state, level, pos, entity);
        }
    }

    /** Whether the mod says how well the block resists an explosion by the place, the explosion or who exploded (either form; Forge's asks vanilla's). */
    public static boolean ownResistance(Block legacy) {
        Class<?> E = legacyconnector.v1_12_2.net.minecraft.entity.Entity.class;
        return overrides(legacy, "getExplosionResistance", World.class, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class, E,
                legacyconnector.v1_12_2.net.minecraft.world.Explosion.class) || overrides(legacy, "getExplosionResistance", E);
    }

    /** The legacy block's answer for this explosion. */
    public static float resistance(Block legacy, Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        World w = world(level);
        var source = explosion == null ? null : explosion.getDirectSourceEntity();
        var exploder = source == null ? null : entity(source);
        // the explosion math is the same in both versions: (resistance + 0.3) * 0.3 per step
        return legacy.getExplosionResistance(w, pos(pos), exploder, explosion == null ? null : legacyconnector.v1_12_2.net.minecraft.world.Explosion.mcc$of(w, exploder, explosion));
    }

    @HostOverride
    public float getExplosionResistance(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (!explosionResistance || !(level instanceof Level l)) return host.mcc$super$getExplosionResistance(state, level, pos, explosion);
        try {
            return resistance(legacy, l, pos, explosion);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getExplosionResistance", legacy, e, null);
            failure("getExplosionResistance", e);
            return host.mcc$super$getExplosionResistance(state, level, pos, explosion);
        }
    }

    // ------------------------------------------------------------------ redstone output (buttons, levers, mod emitters)

    @HostOverride
    protected boolean isSignalSource(BlockState state) {
        if (!powerSource) return host.mcc$super$isSignalSource(state);
        try {
            return legacy.canProvidePower(state(state));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isSignalSource", legacy, e, null);
            return false;
        }
    }

    @HostOverride
    protected int getSignal(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.core.Direction direction) {
        if (!weakPower) return host.mcc$super$getSignal(state, level, pos, direction);
        try {
            return Math.max(0, Math.min(15, legacy.getWeakPower(state(state), WorldBridge1122.access(level), pos(pos), EnumFacing.mcc$of(direction))));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getSignal", legacy, e, null);
            failure("getWeakPower", e);
            return 0;
        }
    }

    @HostOverride
    protected int getDirectSignal(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.core.Direction direction) {
        if (!strongPower) return host.mcc$super$getDirectSignal(state, level, pos, direction);
        try {
            return Math.max(0, Math.min(15, legacy.getStrongPower(state(state), WorldBridge1122.access(level), pos(pos), EnumFacing.mcc$of(direction))));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getDirectSignal", legacy, e, null);
            failure("getStrongPower", e);
            return 0;
        }
    }

    /** The experience a mod's block drops when broken (Forge's getExpDrop, with the tool's fortune). */
    @HostOverride
    public int getExpDrop(BlockState state, LevelAccessor level, BlockPos pos, BlockEntity blockEntity, Entity breaker, net.minecraft.world.item.ItemStack tool) {
        if (!expDrop) return host.mcc$super$getExpDrop(state, level, pos, blockEntity, breaker, tool);
        try {
            int fortune = 0;
            if (tool != null && !tool.isEmpty() && level instanceof Level l) {
                var enchants = l.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
                fortune = EnchantmentHelper.getItemEnchantmentLevel(enchants.getOrThrow(Enchantments.FORTUNE), tool);
            }
            return Math.max(0, legacy.getExpDrop(state(state), WorldBridge1122.access(level), pos(pos), fortune));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getExpDrop", legacy, e, null);
            failure("getExpDrop", e);
            return 0;
        }
    }

    // ------------------------------------------------------------------ beds (the game's side: core.HostedBeds)

    /** Forge's {@code isBed}: a sleeper stays asleep only in a block that says it is one. */
    @HostOverride
    public boolean isBed(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, @javax.annotation.Nullable LivingEntity sleeper) {
        try {
            return legacy.isBed(state(state), WorldBridge1122.access(level), pos(pos), entity(sleeper));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("isBed", legacy, e, null);
            return false;
        }
    }

    @HostOverride
    public net.minecraft.core.Direction getBedDirection(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
        try {
            return legacy.getBedDirection(state(state), WorldBridge1122.access(level), pos(pos)).mcc$modern();
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getBedDirection", legacy, e, null);
            return net.minecraft.core.Direction.NORTH;
        }
    }

    @HostOverride
    public void setBedOccupied(BlockState state, Level level, BlockPos pos, LivingEntity sleeper, boolean occupied) {
        try {
            legacy.setBedOccupied(world(level), pos(pos), sleeper instanceof Player p ? player(p) : null, occupied);
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("setBedOccupied", legacy, e, null);
        }
    }

    /** Forge's {@code getBedSpawnPosition}: where one gets up from the bed, or respawns by it; none when the way is blocked. */
    @HostOverride
    public java.util.Optional<net.minecraft.server.level.ServerPlayer.RespawnPosAngle> getRespawnPosition(BlockState state, net.minecraft.world.entity.EntityType<?> type,
            net.minecraft.world.level.LevelReader level, BlockPos pos, float yaw) {
        if (!isBed(state, level, pos, null)) return java.util.Optional.empty();
        try {
            var spot = legacy.getBedSpawnPosition(state(state), WorldBridge1122.access(level), pos(pos), null);
            if (spot == null) return java.util.Optional.empty();
            var at = net.minecraft.world.phys.Vec3.atBottomCenterOf(spot.mcc$modern());
            return java.util.Optional.of(net.minecraft.server.level.ServerPlayer.RespawnPosAngle.of(at.add(0, 0.1, 0), pos));
        } catch (RuntimeException | LinkageError e) {
            LegacyCall.failed("getBedSpawnPosition", legacy, e, null);
            return java.util.Optional.empty();
        }
    }
}
