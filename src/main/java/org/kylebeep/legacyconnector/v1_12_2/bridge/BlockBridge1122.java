package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.material.Material;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import org.kylebeep.legacyconnector.core.Ids;
import org.kylebeep.legacyconnector.core.registry.AbsentNames;
import org.kylebeep.legacyconnector.core.registry.LegacyRegistrar;
import org.kylebeep.legacyconnector.core.registry.SharedIdentityMap;
import org.kylebeep.legacyconnector.util.Declared;
import org.kylebeep.legacyconnector.v1_12_2.UnitIds1122;
import org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block;

/** Turns 1.12.2 blocks registered through {@code RegistryEvent.Register<Block>} into modern blocks. */
public final class BlockBridge1122 {

    /** Whether the block's own class (not Block or BlockContainer) overrides hasTileEntity(IBlockState) or createTileEntity. */
    private static boolean decidesTileEntity(legacyconnector.v1_12_2.net.minecraft.block.Block block) {
        try {
            Class<?> has = Declared.publicOwner(block.getClass(), "hasTileEntity", legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class);
            Class<?> create = Declared.publicOwner(block.getClass(), "createTileEntity", legacyconnector.v1_12_2.net.minecraft.world.World.class, legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class);
            return !isBase(has) || !isBase(create);
        } catch (NoSuchMethodException | LinkageError e) {
            return false;
        }
    }

    private static boolean isBase(Class<?> c) {
        return c == legacyconnector.v1_12_2.net.minecraft.block.Block.class || c == legacyconnector.v1_12_2.net.minecraft.block.BlockContainer.class;
    }

    private static final SharedIdentityMap<Block, net.minecraft.world.level.block.Block> MODERN = new SharedIdentityMap<>();
    /** The keys of {@link #MODERN} as they were registered (the map's own order is another one at every start, and more blocks are made by going through them). */
    private static final java.util.List<Block> ORDER = new java.util.ArrayList<>();

    private BlockBridge1122() {}

    static ResourceLocation modernId(legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation name) {
        return ResourceLocation.fromNamespaceAndPath(UnitIds1122.modernModId(name.getNamespace()), Ids.normalizePath(name.getPath()).replace('/', '_'));
    }

    static net.minecraft.world.phys.Vec3 ownOffset(Block block, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter getter,
            net.minecraft.core.BlockPos pos) {
        try {
            var ls = StatesBridge1122.toLegacy(state);
            var at = ls == null ? null : block.getOffset(ls, WorldBridge1122.access(getter), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos));
            return at == null ? net.minecraft.world.phys.Vec3.ZERO : new net.minecraft.world.phys.Vec3(at.x, at.y, at.z);
        } catch (RuntimeException | LinkageError e) {
            return net.minecraft.world.phys.Vec3.ZERO; // drawn in the middle of its place
        }
    }

    static boolean fullBright(Block block, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter getter,
            net.minecraft.core.BlockPos pos) {
        try {
            var ls = StatesBridge1122.toLegacy(state);
            return ls != null && block.getPackedLightmapCoords(ls, WorldBridge1122.access(getter), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos)) == 15728880;
        } catch (RuntimeException | LinkageError e) {
            return false; // drawn in the light around it
        }
    }

    /**
     * The material said what 1.12.2 asked a material for (water flows in, no suffocation, not solid ground); what stops an entity was the block's
     * collision box alone, the whole bounding box unless its class answered another one. Hosts ask a class that does.
     */
    static void solidity(BlockBehaviour.Properties p, Block block, Material m) {
        if (m == null) return;
        if (m.blocksMovement()) {
            // the modern game goes by the size of the collision box and takes a block whose shape is asked for each time (dynamicShape) for not solid: a thin or
            // moving block was no ground, height maps left it out, and water washed it away
            p.forceSolidOn();
            return;
        }
        p.forceSolidOff();
        Class<?> state = legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class;
        Class<?> pos = legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class;
        boolean answers = Block.MCC_COLLISION18.get(block.getClass()) || Block.MCC_BOUNDS_BY_STATE.get(block.getClass())
                || Legacy1122Block.overrides(block, "getCollisionBoundingBox", state, legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class, pos)
                || Legacy1122Block.overrides(block, "addCollisionBoxToList", state, legacyconnector.v1_12_2.net.minecraft.world.World.class, pos,
                        legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB.class, java.util.List.class,
                        legacyconnector.v1_12_2.net.minecraft.entity.Entity.class, boolean.class);
        if (answers) p.noCollission();
    }

    /** The colour of the block's default state on maps; the host asks the block for each state in the world. */
    static net.minecraft.world.level.material.MapColor mapColor(Block block, Material m) {
        legacyconnector.v1_12_2.net.minecraft.block.material.MapColor color = null;
        try {
            color = block.getMapColor(block.getDefaultState(), null, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.ORIGIN);
        } catch (RuntimeException | LinkageError e) {
            // a block that reads the world for it
        }
        if (color == null && m != null) color = m.getMaterialMapColor();
        return color == null ? net.minecraft.world.level.material.MapColor.STONE : color.mcc$modern();
    }

    static void register(Block block) {
        var id = modernId(block.getRegistryName());
        if ("minecraft".equals(id.getNamespace()) && BuiltInRegistries.BLOCK.containsKey(id)) {
            // a mod that replaces a vanilla block (Colored Redstone's dust is "minecraft:redstone_wire"): 1.12 let the registry hand out its object
            // under the vanilla name; the modern vanilla block stays, and the mod's block lives next to it under an id of the layer's own
            var alias = ResourceLocation.fromNamespaceAndPath("legacyconnector", "minecraft_" + id.getPath());
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").info("{} replaces the vanilla block {}: registered as {}", block.getClass().getName(), id, alias);
            id = alias;
        }
        var legacySound = block.getSoundType();
        // a mod-made sound type (its own events, volume and pitch) keeps them; the material's sounds only stand in when the block has none
        BlockBehaviour.Properties p = org.kylebeep.legacyconnector.core.host.HostProperties.block().sound(legacySound != null ? legacySound.mcc$toModern() : sound(block.getMaterialLegacy()));
        float hardness = block.mcc$hardness();
        if (hardness < 0) p.strength(-1.0F, 3600000.0F);
        // 1.12 kept three times the setResistance value and divided by five when an explosion asked (stone: 30 -> 6, modern stone 6)
        else p.strength(hardness, block.mcc$resistance() / 5.0F);
        int light = block.mcc$light();
        if (light > 0) p.lightLevel(s -> light);
        if (block.slipperiness != 0.6F) p.friction(block.slipperiness);
        Material m = block.getMaterialLegacy();
        boolean opaque = m == null || m.isOpaque();
        if (opaque && Legacy1122Block.overrides(block, "isOpaqueCube", legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class)) {
            // a block of an opaque material that says it is no opaque cube (a tile entity renderer or a custom model draws it): it lets light through
            // (an opaque block made the light at its own position 0, and its renderer drew black)
            try {
                opaque = block.isOpaqueCube(block.getDefaultState());
            } catch (RuntimeException | LinkageError e) {
                // keeps the material's answer
            }
        }
        if (!opaque) p.noOcclusion();
        solidity(p, block, m);
        p.mapColor(mapColor(block, m));
        // suffocation and the client's push out of blocks: 1.12 asked causesSuffocation (a full cube of a solid material); the modern rule (a full
        // collision box) is cached from the block's empty-world bounds, a full cube for stairs, so players standing on Techguns' stairs were
        // pushed off them
        net.minecraft.world.level.block.state.BlockBehaviour.StatePredicate suffocates = (state, getter, pos) -> {
            if (!state.blocksMotion() || !state.isCollisionShapeFullBlock(getter, pos)) return false;
            try {
                var ls = StatesBridge1122.toLegacy(state);
                return ls == null || block.causesSuffocation(ls);
            } catch (RuntimeException | LinkageError e) {
                return true;
            }
        };
        p.isSuffocating(suffocates).isViewBlocking(suffocates);
        // a block that answers getPackedLightmapCoords with full light is drawn in it whatever the light around (magma, glowing ores)
        if (Legacy1122Block.overrides(block, "getPackedLightmapCoords", legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class,
                legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class)) {
            p.emissiveRendering((state, getter, pos) -> fullBright(block, state, getter, pos));
        }
        // 1.12: rock, iron and the like drop nothing without the right tool (Forge's canHarvestBlock; the tags of ToolTags1122 say which tool)
        if (m != null && !m.isToolNotRequired()) p.requiresCorrectToolForDrops();
        if (m != null) {
            p.pushReaction(m.mcc$pushReaction());
            if (m.getCanBurn()) p.ignitedByLava();
            if (m.isReplaceable()) p.replaceable();
        }
        // plants a little off the middle of their place: the modern offset is 1.12's to the digit
        var offset = block.getOffsetType();
        if (offset != null && offset != Block.EnumOffsetType.NONE) {
            p.offsetType(offset == Block.EnumOffsetType.XYZ ? BlockBehaviour.OffsetType.XYZ : BlockBehaviour.OffsetType.XZ).dynamicShape();
        }
        // a mod's own answer may change after this (a config, a resource pack): 1.12.2 asked at every position, and the shim's getOffset does
        // (the game refuses a block that has an offset and a collision box when its shape is not dynamic, whatever the answer is now)
        if (Legacy1122Block.overrides(block, "getOffsetType")) {
            p.offsetFunction = (state, getter, pos) -> ownOffset(block, state, getter, pos);
            p.dynamicShape();
        }
        if (Legacy1122Block.overrides(block, "getOffset", legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState.class,
                legacyconnector.v1_12_2.net.minecraft.world.IBlockAccess.class, legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.class)) {
            // a place of its own: the renderer asked the block for it at every position
            p.offsetFunction = (state, getter, pos) -> ownOffset(block, state, getter, pos);
            p.dynamicShape();
        }
        boolean entity = hasTileEntity(block);
        // a fluid block (Forge's BlockFluidBase or a mod's BlockLiquid): a liquid the modern fluid of its Forge fluid is bound to later (FluidBridge1122)
        boolean fluid = !entity && (block instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidBase
                || block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid);
        // a BlockFluidBase that is not its fluid's own block (a plant or fixture that is that fluid, as underwater plants subclassing the
        // mod's water block): a solid block holding the fluid, as kelp and seagrass hold water (FluidBridge1122 binds the fluid state);
        // only the fluid's own block is the collisionless, replaceable liquid
        boolean holder = fluid && fluidHolder(block);
        var spawn = creatureSpawnHook(block);
        if (spawn != null) p.isValidSpawn((state, level, pos, type) -> canCreatureSpawn(block, spawn, state, level, pos, type));
        else if (!fluid) p.isValidSpawn((state, level, pos, type) -> solidTop(block, state, level, pos));
        // Block.isNormalCube: opaque material, full cube, no power source. The modern game takes every full collision box, glass too, for a conductor
        if (!fluid) p.isRedstoneConductor((state, level, pos) -> normalCube(block, state, level, pos));
        if (fluid && !holder) p.liquid().noCollission().replaceable().pushReaction(net.minecraft.world.level.material.PushReaction.DESTROY);
        // a mod's track (a legacy BlockRailBase) is a modern rail (Legacy1122RailBlock): minecarts ride it, other mods see a rail
        boolean track = !fluid && block instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase;
        net.minecraft.world.level.block.Block modern;
        if (fluid) {
            modern = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122FluidBlock(block, p);
        } else if (track) {
            modern = entity ? new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityRailBlock(block, p)
                    : new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122RailBlock(block, p);
        } else if ((modern = org.kylebeep.legacyconnector.v1_12_2.compat.fluidlogged.FluidloggedBridge1122.host(block, p, entity)) != null) {
            // a block of the bridged 1.12.2 waterlogging API: a modern waterloggable block (compat/fluidlogged)
        } else if (entity) {
            modern = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityBlock(block, p);
        } else {
            modern = new org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122PlainBlock(block, p);
        }
        if (LegacyRegistrar.register(BuiltInRegistries.BLOCK, id, modern) != modern) {
            // a duplicate name: the block never became a modern block, so its states must never be placed (StatesBridge1122.toModern answers air)
            block.mcc$modern = null;
            return;
        }
        if (modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityHost eb) TileEntityBridge1122.addBlock(eb);
        block.mcc$modern = modern;
        legacyconnector.v1_12_2.net.minecraft.block.BlockFire.mcc$registered(block, null);
        synchronized (MODERN) {
            if (MODERN.put(block, modern) == null) ORDER.add(block);
        }
        ItemBridge1122.blockRegistered(block);
    }

    /**
     * A registry override (Forge 1.12's ForgeRegistry on a registry that allows overrides): {@code replacement} was registered under the name
     * of {@code original}. As in 1.12 the replacement becomes the block of that name: the modern block made for the original (its id, states
     * and saved worlds) now runs the replacement's code; the original's item becomes the replacement's (Forge's BlockCallbacks.onAdd).
     * The original object keeps answering its modern block, so legacy code that captured it before the override places the replacement.
     */
    static void adoptOverride(Block original, Block replacement) {
        var log = org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks");
        String by = legacyconnector.v1_12_2.net.minecraftforge.registries.IForgeRegistryEntry.Impl.mcc$activeModId();
        net.minecraft.world.level.block.Block modern;
        synchronized (MODERN) {
            modern = MODERN.get(original);
        }
        if (!(modern instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block host)) {
            // the original never became a modern block of the layer's (a failed registration): the replacement registers as a new block
            log.info("Registry override: {} of {} replaces {} under {}; the first had no modern block, so it is registered as a new one",
                    replacement.getClass().getName(), by, original.getClass().getName(), replacement.getRegistryName());
            register(replacement);
            return;
        }
        // lock order: the item bridge's lock is never taken inside MODERN's (ItemBridge1122 asks modern() while it holds its own)
        var hosts = org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.rebindAll(original, replacement);
        synchronized (MODERN) {
            MODERN.remove(original);
            boolean known = MODERN.put(replacement, modern) != null;
            // it takes the original's place; a mod's equals must not decide which block is meant
            for (int i = ORDER.size() - 1; i >= 0; i--) {
                if (ORDER.get(i) != original) continue;
                if (known) ORDER.remove(i);
                else ORDER.set(i, replacement);
            }
        }
        replacement.mcc$modern = modern;
        legacyconnector.v1_12_2.net.minecraft.block.BlockFire.mcc$registered(replacement, original);
        ItemBridge1122.adoptBlock(original, replacement);
        org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockCore.refreshSwapped(hosts);
        log.info("Registry override: {} now runs {} in place of {} (by {}; {} modern block(s))", BuiltInRegistries.BLOCK.getKey(modern),
                replacement.getClass().getName(), original.getClass().getName(), by, hosts.size());
        String limits = hostLimits(modern, original, replacement);
        if (limits != null) log.warn("Registry override of {}: the modern block was made for {}, so {}", BuiltInRegistries.BLOCK.getKey(modern),
                original.getClass().getName(), limits);
    }

    /**
     * What a modern block made for {@code original} cannot do for {@code replacement} (its kind was chosen at registration): null when
     * nothing.
     */
    static String hostLimits(net.minecraft.world.level.block.Block host, Block original, Block replacement) {
        java.util.List<String> lost = new java.util.ArrayList<>();
        boolean te = hasTileEntity(replacement);
        if (te && !(host instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122EntityHost)) lost.add("its tile entities are not created (the first block had none)");
        boolean rail = replacement instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockRailBase;
        if (rail != host instanceof net.minecraft.world.level.block.BaseRailBlock) lost.add(rail ? "it is no modern rail" : "it stays a modern rail");
        boolean fluid = replacement instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidBase
                || replacement instanceof legacyconnector.v1_12_2.net.minecraft.block.BlockLiquid;
        if (fluid != host instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122FluidBlock) lost.add(fluid ? "it is no modern liquid" : "it stays a modern liquid");
        if (original.getMaterialLegacy() != replacement.getMaterialLegacy()) {
            lost.add("its material properties (occlusion, collision, replaceable, push reaction, required tool) stay the first block's");
        }
        return lost.isEmpty() ? null : String.join("; ", lost);
    }

    /** Whether the legacy block has tile entities (in any of its metadata states, or decided by its own class). */
    private static boolean hasTileEntity(Block block) {
        boolean entity = false;
        try {
            entity = block.hasTileEntity(block.getDefaultState());
        } catch (RuntimeException | LinkageError e) {
            // a block that cannot answer before it has a world has no tile entity
        }
        if (!entity) {
            // hasTileEntity(state) may depend on the state (a spring that has one only as oil, a tap only when attached): the block is an
            // entity block when ANY of its metadata states has one (newBlockEntity then answers per state)
            for (int meta = 1; meta < 16 && !entity; meta++) {
                try {
                    entity = block.hasTileEntity(block.getStateFromMeta(meta));
                } catch (RuntimeException | LinkageError e) {
                    break;
                }
            }
        }
        // a block that learns its tile entity after registration (a library's block registered first and handed its tile class in a setup
        // call afterwards) answers false here: when its own class decides hasTileEntity or creates tile entities itself it is an entity block
        // all the same (newBlockEntity still asks it per state, so states without a tile entity get no host)
        if (!entity) entity = decidesTileEntity(block);
        return entity;
    }

    /** A Forge fluid block of a fluid whose own block is another block: it holds the fluid instead of being it. */
    private static boolean fluidHolder(Block block) {
        if (!(block instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.BlockFluidBase base)) return false;
        try {
            var f = base.getFluid();
            var own = f == null ? null : f.getBlock();
            return own != null && own != block;
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The legacy blocks registered so far (mods', not vanilla's), in the order they were registered. */
    public static java.util.List<Block> modBlocks() {
        synchronized (MODERN) {
            return new java.util.ArrayList<>(ORDER);
        }
    }

    /** A block whose modern block another version registered (a hybrid block's view, {@link HybridBlock1122}). */
    static void bindModern(Block block, net.minecraft.world.level.block.Block modern) {
        synchronized (MODERN) {
            if (MODERN.put(block, modern) == null) ORDER.add(block);
        }
    }

    public static net.minecraft.world.level.block.Block modern(Block block) {
        var known = AbsentNames.closed() ? MODERN.published(block) : null;
        if (known != null) return known;
        synchronized (MODERN) {
            return MODERN.get(block);
        }
    }

    /**
     * The mod's own Forge {@code canCreatureSpawn(state, world, pos, placementType)} (its last parameter is a synthesized enum, so it is
     * found by name), or null when the block keeps the modern rule (a sturdy top face).
     */
    private static java.lang.invoke.MethodHandle creatureSpawnHook(Block block) {
        for (Class<?> c = block.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            String name = c.getName();
            if (name.startsWith("legacyconnector.") || name.startsWith("legacyconnector_synth.")) return null;
            var hook = org.kylebeep.legacyconnector.util.OwnMethods.own(c, m -> m.name().equals("canCreatureSpawn") && m.count() == 4 && m.returns(boolean.class));
            if (hook != null) return hook;
        }
        return null;
    }

    private static int spawnFailures, cubeFailures;

    /** Forge's default {@code canCreatureSpawn}: the block's own solid top. The modern rule wants a full top face, which glass and leaves have as well. */
    private static boolean solidTop(Block block, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level,
            net.minecraft.core.BlockPos pos) {
        try {
            return block.isSideSolid(StatesBridge1122.toLegacy(state), WorldBridge1122.access(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos),
                    legacyconnector.v1_12_2.net.minecraft.util.EnumFacing.UP);
        } catch (RuntimeException | LinkageError e) {
            if (spawnFailures++ < 3) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("isSideSolid of {} failed; the modern spawn rule applies", block.getClass().getName(), e);
            }
            return state.isFaceSturdy(level, pos, net.minecraft.core.Direction.UP) && state.getLightEmission(level, pos) < 14;
        }
    }

    /** Forge's positional {@code isNormalCube}, by which {@code World.isBlockNormalCube} answered; a modern block conducts or not. */
    public static boolean normalCube(net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (state.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122Block) {
            try {
                var legacy = StatesBridge1122.toLegacy(state);
                if (legacy != null) return legacy.getBlock().isNormalCube(legacy, WorldBridge1122.access(level), legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos));
            } catch (RuntimeException | LinkageError e) {
                if (cubeFailures++ < 3) {
                    org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("isNormalCube of {} at a position failed; the rule of its state applies", state, e);
                }
            }
        }
        return state.isRedstoneConductor(level, pos);
    }

    private static boolean normalCube(Block block, net.minecraft.world.level.block.state.BlockState state, net.minecraft.world.level.BlockGetter level,
            net.minecraft.core.BlockPos pos) {
        try {
            return block.isNormalCube(StatesBridge1122.toLegacy(state));
        } catch (RuntimeException | LinkageError e) {
            if (cubeFailures++ < 3) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("isNormalCube of {} failed; the modern rule applies", block.getClass().getName(), e);
            }
            return state.isCollisionShapeFullBlock(level, pos);
        }
    }

    /** Asks the legacy block whether a mob of this type may spawn on it, with the 1.12 placement type of the entity type. */
    private static boolean canCreatureSpawn(Block block, java.lang.invoke.MethodHandle hook, net.minecraft.world.level.block.state.BlockState state,
            net.minecraft.world.level.BlockGetter level, net.minecraft.core.BlockPos pos, net.minecraft.world.entity.EntityType<?> type) {
        try {
            var placement = net.minecraft.world.entity.SpawnPlacements.getPlacementType(type);
            String legacy = placement == net.minecraft.world.entity.SpawnPlacementTypes.IN_WATER ? "IN_WATER"
                    : placement == net.minecraft.world.entity.SpawnPlacementTypes.NO_RESTRICTIONS ? "IN_AIR" : "ON_GROUND";
            Object legacyType = null;
            Object[] constants = hook.type().parameterType(4).getEnumConstants();
            if (constants != null) for (Object c : constants) if (((Enum<?>) c).name().equals(legacy)) legacyType = c;
            return (Boolean) org.kylebeep.legacyconnector.util.OwnMethods.invoke(hook, block, StatesBridge1122.toLegacy(state), WorldBridge1122.access(level),
                    legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos.mcc$of(pos), legacyType);
        } catch (RuntimeException | LinkageError e) {
            if (spawnFailures++ < 3) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Blocks").warn("canCreatureSpawn of {} failed; the modern rule applies", block.getClass().getName(), e);
            }
            return state.isFaceSturdy(level, pos, net.minecraft.core.Direction.UP) && state.getLightEmission(level, pos) < 14;
        }
    }

    private static SoundType sound(Material m) {
        if (m == null) return SoundType.STONE;
        if (m == Material.WOOD) return SoundType.WOOD;
        if (m == Material.GROUND || m == Material.CLAY) return SoundType.GRAVEL;
        if (m == Material.GRASS || m == Material.PLANTS || m == Material.LEAVES || m == Material.VINE) return SoundType.GRASS;
        if (m == Material.SAND) return SoundType.SAND;
        if (m == Material.GLASS || m == Material.ICE || m == Material.PACKED_ICE) return SoundType.GLASS;
        if (m == Material.IRON || m == Material.ANVIL) return SoundType.METAL;
        if (m == Material.CLOTH || m == Material.CARPET) return SoundType.WOOL;
        if (m == Material.SNOW || m == Material.CRAFTED_SNOW) return SoundType.SNOW;
        return SoundType.STONE;
    }
}
