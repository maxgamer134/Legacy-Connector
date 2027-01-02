package org.kylebeep.legacyconnector.vb1_7_3;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import legacyconnector.vb1_7_3.net.minecraft.block.Block;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * The modern block of a b1.7.3 mod block. The legacy 4-bit metadata is one property {@link #META} (as for 1.12.2); hardness, resistance,
 * light, sound, opacity and collision come from the legacy block when it is registered, its bounds (set in its constructor) are the shape,
 * and its drops are asked from the legacy block ({@code getDroppedItemId/Count/Meta}), as b1.7.3's {@code dropStacks} did.
 */
public class LegacyB173Block extends net.minecraft.world.level.block.Block implements net.minecraft.world.level.block.BucketPickup,
        org.kylebeep.legacyconnector.core.DrawnWhole {
    public static final IntegerProperty META = IntegerProperty.create("meta", 0, 15);
    private static final Random RANDOM = new Random();

    private final Block legacy;
    private final VoxelShape shape;
    private int failures;

    public LegacyB173Block(Block legacy, Properties properties) {
        super(nativeProperties(legacy,properties));
        this.legacy = legacy;
        if(legacy.getRenderType()==14)BedsB173.install();
        if(legacy instanceof legacyconnector.vb1_7_3.net.minecraft.block.LiquidBlock&&legacy.material==legacyconnector.vb1_7_3.net.minecraft.block.material.Material.WATER)LegacyWaterB173.install();
        this.shape = shapeOf(legacy);
        this.ownHarvest = overrides(legacy, "afterBreak", World.class, legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity.class,
                int.class, int.class, int.class, int.class);
        this.ownBlastResistance = overrides(legacy, "getBlastResistance", legacyconnector.vb1_7_3.net.minecraft.entity.Entity.class);
        this.ownDrops = overrides(legacy, "dropStacks", World.class, int.class, int.class, int.class, int.class, float.class);
        registerDefaultState(stateDefinition.any().setValue(META, 0));
    }

    private static Properties nativeProperties(Block legacy,Properties properties){
        properties.dynamicShape();
        // Dynamic states have no native collision cache, so calculateSolid otherwise returns false.
        // Beta's material movement flag is independent of opacity, metadata and collision shape.
        // Keep native heightmaps/fluid solidity in that material lane without changing entity collisions.
        if(legacy.material!=null&&legacy.material.blocksMovement())properties.forceSolidOn();
        return properties;
    }

    private static VoxelShape shapeOf(Block legacy) {
        double x0 = legacy.minX, y0 = legacy.minY, z0 = legacy.minZ, x1 = legacy.maxX, y1 = legacy.maxY, z1 = legacy.maxZ;
        if (x0 <= 0 && y0 <= 0 && z0 <= 0 && x1 >= 1 && y1 >= 1 && z1 >= 1) return Shapes.block();
        // A box with no extent on any axis has no outline and cannot be targeted in Beta (a mod sets it to hide a block such as a portal).
        if (x1 <= x0 && y1 <= y0 && z1 <= z0) return Shapes.empty();
        if (x1 <= x0 || y1 <= y0 || z1 <= z0) return Shapes.block();
        return Shapes.box(Math.max(0, x0), Math.max(0, y0), Math.max(0, z0), Math.min(1, x1), Math.min(1, y1), Math.min(1, z1));
    }

    /** Beta's {@code isBlockNormalCube}: conducts redstone, suffocates, carries torches. By material and {@code isFullCube}, not by the collision box. */
    public boolean normalCube() {
        return normalCube(legacy);
    }

    static boolean normalCube(Block legacy) {
        try {
            return legacy != null && legacy.material != null && legacy.material.suffocates() && legacy.isFullCube();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    public Block legacy() {
        return legacy;
    }

    @Override public boolean isBed(BlockState state,net.minecraft.world.level.BlockGetter level,BlockPos pos,net.minecraft.world.entity.LivingEntity entity){return BedsB173.isBed(state);}
    @Override public net.minecraft.core.Direction getBedDirection(BlockState state,net.minecraft.world.level.LevelReader level,BlockPos pos){return BedsB173.direction(state.getValue(META));}
    @Override public void setBedOccupied(BlockState state,net.minecraft.world.level.Level level,BlockPos pos,net.minecraft.world.entity.LivingEntity entity,boolean occupied){
        if(BedsB173.isBed(state))level.setBlock(pos,state.setValue(META,BedsB173.occupied(state.getValue(META),occupied)),3);
    }
    @Override public java.util.Optional<net.minecraft.server.level.ServerPlayer.RespawnPosAngle> getRespawnPosition(BlockState state,net.minecraft.world.entity.EntityType<?> type,net.minecraft.world.level.LevelReader level,BlockPos pos,float yaw){
        if(!BedsB173.isBed(state))return java.util.Optional.empty();
        return net.minecraft.world.level.block.BedBlock.findStandUpPosition(type,level,pos,BedsB173.direction(state.getValue(META)),yaw)
                .map(p->net.minecraft.server.level.ServerPlayer.RespawnPosAngle.of(p,pos));
    }

    /** Native empty buckets (including stacked/creative buckets) execute the original Forge handler. */
    @Override public ItemStack pickupBlock(net.minecraft.world.entity.player.Player player,net.minecraft.world.level.LevelAccessor level,BlockPos pos,BlockState state){
        if(!(level instanceof net.minecraft.world.level.Level real))return ItemStack.EMPTY;
        return StacksB173.toModern(legacyconnector.vb1_7_3.net.minecraft.src.forge.MinecraftForge.fillCustomBucket(
                World.mcc$wrap(real),pos.getX(),pos.getY(),pos.getZ()));
    }
    @Override public java.util.Optional<net.minecraft.sounds.SoundEvent> getPickupSound(){
        return java.util.Optional.of(legacy.material==legacyconnector.vb1_7_3.net.minecraft.block.material.Material.LAVA
                ? net.minecraft.sounds.SoundEvents.BUCKET_FILL_LAVA:net.minecraft.sounds.SoundEvents.BUCKET_FILL);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
        builder.add(META);
    }

    /**
     * Render type -1 is drawn by the tile entity renderer (signs), not as a block model. Beta's renderer drew types 0 to 17 and asked ModLoader for the
     * others, so any other number without a mod's renderer (-2, an unregistered id) draws nothing either.
     */
    @Override public net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state){
        int type=legacy.getRenderType();
        return type<0||type>17&&!BlockRenderB173.hasRenderer(type)?net.minecraft.world.level.block.RenderShape.INVISIBLE:super.getRenderShape(state);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        if (ownRaycast() && context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext entityContext
                && entityContext.getEntity() instanceof net.minecraft.world.entity.player.Player player && level instanceof net.minecraft.world.level.Level l) {
            VoxelShape part = targetedPart(l, pos, player, false);
            if (part != null) return targeted(part, l, pos, context);
        }
        // Beta's empty bucket traced with liquids on (canCollideCheck(meta, true)): a mod fluid's source is hit, its flowing parts are not
        if (context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext entityContext
                && entityContext.getEntity() instanceof net.minecraft.world.entity.player.Player player
                && (player.getMainHandItem().is(net.minecraft.world.item.Items.BUCKET) || player.getOffhandItem().is(net.minecraft.world.item.Items.BUCKET))) {
            int meta = state.getValue(META);
            boolean[] liquid = {false};
            call("canCollideCheck", () -> liquid[0] = !legacy.hasCollision(meta, false) && legacy.hasCollision(meta, true));
            if (liquid[0]) return Shapes.block();
        }
        VoxelShape shape = queryShape(state,level,pos,false);
        return level instanceof net.minecraft.world.level.Level l ? targeted(shape, l, pos, context) : shape;
    }

    /**
     * A selection box larger than the block's cell (each block of a multi-block answers the whole one) for a player's look: the click names the cell the
     * look meets the box in, see {@link org.kylebeep.legacyconnector.core.WholeBox}.
     */
    private VoxelShape targeted(VoxelShape shape, net.minecraft.world.level.Level level, BlockPos pos, CollisionContext context) {
        if (shape.isEmpty() || !selectedBoxOverridden() || !(context instanceof net.minecraft.world.phys.shapes.EntityCollisionContext entityContext)
                || !(entityContext.getEntity() instanceof net.minecraft.world.entity.player.Player player)) return shape;
        var box = shape.bounds().move(pos);
        if (!org.kylebeep.legacyconnector.core.WholeBox.leaves(box, pos)) return shape;
        var eye = player.getEyePosition();
        var end = eye.add(player.getViewVector(1.0F).scale(player.blockInteractionRange() + 1.0));
        return org.kylebeep.legacyconnector.core.WholeBox.target(box, pos, eye, end, met -> {
            var other = level.getBlockState(met);
            if (!other.is(this)) return false;
            var its = queryShape(other, level, met, false);
            return !its.isEmpty() && org.kylebeep.legacyconnector.core.WholeBox.same(its.bounds().move(met), box);
        });
    }

    private Boolean selectedBoxOverridden;
    /** A block with its own {@code getSelectedBoundingBoxFromPool} (Block.getBoundingBox here). */
    private boolean selectedBoxOverridden() {
        Boolean own = selectedBoxOverridden;
        if (own == null) selectedBoxOverridden = own = overrides(legacy, "getBoundingBox", World.class, int.class, int.class, int.class);
        return own;
    }

    @Override
    public VoxelShape mcc$drawnWhole(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player) {
        if (legacy == null || !ownRaycast() || selectedBoxOverridden()) return null;
        return org.kylebeep.legacyconnector.core.DrawnWhole.differing(targetedPart(level, pos, player, true), targetedPart(level, pos, player, false));
    }

    private Boolean ownRaycast;
    /** A block with its own {@code collisionRayTrace} (a multipart block picks the part a ray meets and sets its bounds to it). */
    private boolean ownRaycast() {
        Boolean own = ownRaycast;
        if (own == null) ownRaycast = own = overrides(legacy, "raycast", World.class, int.class, int.class, int.class,
                legacyconnector.vb1_7_3.net.minecraft.util.math.Vec3d.class, legacyconnector.vb1_7_3.net.minecraft.util.math.Vec3d.class);
        return own;
    }

    /**
     * Beta outlined and targeted what the block's own raytrace hit along the player's look, with the bounds it left: the part looked at.
     * Empty when the ray meets no part (the native pick then goes on to what is behind), null when it cannot be asked. Where the bounds it left are not those
     * of the hit, the click goes by the hit; {@code drawn}: the outline, which went by the bounds all the same.
     */
    private VoxelShape targetedPart(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player, boolean drawn) {
        var eye = player.getEyePosition();
        var look = player.getViewVector(1.0F);
        double reach = player.blockInteractionRange() + 1.0;
        var from = legacyconnector.vb1_7_3.net.minecraft.util.math.Vec3d.create(eye.x, eye.y, eye.z);
        var to = legacyconnector.vb1_7_3.net.minecraft.util.math.Vec3d.create(eye.x + look.x * reach, eye.y + look.y * reach, eye.z + look.z * reach);
        synchronized (legacy) {
            double[] bounds = {legacy.minX, legacy.minY, legacy.minZ, legacy.maxX, legacy.maxY, legacy.maxZ};
            try (var views = EntityViewsB173.callbackScope()) {
                var hit = legacy.raycast(World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ(), from, to);
                if (hit == null) return Shapes.empty();
                // Beta drew getSelectedBoundingBoxFromPool after the trace: a block with its own (a pipe's core and arms) is outlined by it
                if (selectedBoxOverridden()) {
                    var selected = legacy.getBoundingBox(World.mcc$wrap(level), pos.getX(), pos.getY(), pos.getZ());
                    if (selected == null) return Shapes.empty();
                    return Shapes.create(selected.mcc$box().move(-pos.getX(), -pos.getY(), -pos.getZ()));
                }
                double minX = legacy.minX, minY = legacy.minY, minZ = legacy.minZ, maxX = legacy.maxX, maxY = legacy.maxY, maxZ = legacy.maxZ;
                if (maxX <= minX || maxY <= minY || maxZ <= minZ) return null;
                VoxelShape left = Shapes.box(Math.max(0, minX), Math.max(0, minY), Math.max(0, minZ), Math.min(1, maxX), Math.min(1, maxY), Math.min(1, maxZ));
                if (drawn) return left;
                VoxelShape part = org.kylebeep.legacyconnector.core.TraceContext.hitPart(pos, left, eye, eye.add(look.scale(reach)),
                        hit.pos == null ? null : new net.minecraft.world.phys.Vec3(hit.pos.x, hit.pos.y, hit.pos.z), hit.side);
                return part == null ? left : part;
            } catch (RuntimeException | LinkageError e) {
                return null;
            } finally {
                legacy.minX = bounds[0]; legacy.minY = bounds[1]; legacy.minZ = bounds[2]; legacy.maxX = bounds[3]; legacy.maxY = bounds[4]; legacy.maxZ = bounds[5];
            }
        }
    }
    /**
     * Beta's smooth light had no factor of its own: it averaged the brightness of the blocks around, read from the light inside each. A block that
     * lets no light in (stairs of a mod too, whose opacity is 255) was black there, unless it shone; every other one was as bright as the air.
     */
    @Override protected float getShadeBrightness(BlockState state,BlockGetter level,BlockPos pos) {
        return legacy==null?super.getShadeBrightness(state,level,pos):shade(Block.BLOCKS_LIGHT_OPACITY[legacy.id],Block.BLOCKS_LIGHT_LUMINANCE[legacy.id]);
    }
    static float shade(int opacity,int luminance) {
        return opacity>=15&&luminance<=0?0.2F:1.0F;
    }
    @Override protected int getLightBlock(BlockState state,BlockGetter level,BlockPos pos) {
        // Beta's opacity table is independent of the opaque-cube flag (glass and leaves may absorb one level).
        return legacy==null?super.getLightBlock(state,level,pos):Math.clamp(Block.BLOCKS_LIGHT_OPACITY[legacy.id],0,15);
    }
    @Override public net.minecraft.world.level.material.PushReaction getPistonPushReaction(BlockState state) {
        if(legacy==null)return super.getPistonPushReaction(state);
        return switch(legacy.getPistonBehavior()) {
            case 1 -> net.minecraft.world.level.material.PushReaction.DESTROY;
            case 2 -> net.minecraft.world.level.material.PushReaction.BLOCK;
            default -> net.minecraft.world.level.material.PushReaction.NORMAL;
        };
    }
    @Override protected VoxelShape getCollisionShape(BlockState state,BlockGetter level,BlockPos pos,CollisionContext context) {
        return queryShape(state,level,pos,true);
    }
    /**
     * The world a block-shape query is about, while the original code answers it. The query holds the block's lock (Beta blocks keep their
     * bounds in shared fields); original code that reads a tile entity through another world view (BuildCraft's pipes ask the game's world,
     * the server's in single player) must then read it here, never wait for the server thread, which may be waiting for this very lock.
     */
    private static final ThreadLocal<BlockGetter> SHAPE_LEVEL=new ThreadLocal<>();
    public static BlockGetter shapeQueryLevel(){return SHAPE_LEVEL.get();}

    private VoxelShape queryShape(BlockState state,BlockGetter level,BlockPos pos,boolean collision) {
        BlockGetter previousShapeLevel=SHAPE_LEVEL.get();SHAPE_LEVEL.set(level);
        try{return queryShapeLocked(state,level,pos,collision);}
        finally{if(previousShapeLevel==null)SHAPE_LEVEL.remove();else SHAPE_LEVEL.set(previousShapeLevel);}
    }

    private VoxelShape queryShapeLocked(BlockState state,BlockGetter level,BlockPos pos,boolean collision) {
        synchronized(legacy) {
            double[] bounds={legacy.minX,legacy.minY,legacy.minZ,legacy.maxX,legacy.maxY,legacy.maxZ};
            try {
                var world=new BlockQueryB173(level,pos,state);
                legacy.updateBoundingBox(world,pos.getX(),pos.getY(),pos.getZ());
                if(!collision && legacy.getRenderType()==2) {
                    return switch(state.getValue(META)) {
                        case 1 -> Shapes.box(0,0.2,0.35,0.3,0.8,0.65);
                        case 2 -> Shapes.box(0.7,0.2,0.35,1,0.8,0.65);
                        case 3 -> Shapes.box(0.35,0.2,0,0.65,0.8,0.3);
                        case 4 -> Shapes.box(0.35,0.2,0.7,0.65,0.8,1);
                        default -> Shapes.box(0.4,0,0.4,0.6,0.6,0.6);
                    };
                }
                // Beta targets (and so lets a player break) a block only when canCollideCheck(meta, false) holds: fluids and the like are not selectable.
                if(!collision && !legacy.hasCollision(state.getValue(META),false))return Shapes.empty();
                if(!collision && !(legacy instanceof legacyconnector.vb1_7_3.net.minecraft.block.StairsBlock)) {
                    VoxelShape outline=shapeOf(legacy);
                    // Beta outlines and targets a block by getBoundingBox (getSelectedBoundingBoxFromPool): none, or a box with no extent, hides it.
                    var selected=legacy.getBoundingBox(world,pos.getX(),pos.getY(),pos.getZ());
                    if(selected==null||selected.maxX<=selected.minX&&selected.maxY<=selected.minY&&selected.maxZ<=selected.minZ)return Shapes.empty();
                    // a block with its own selection box (a pipe: its core and connected arms) is outlined and targeted by that box, as Beta drew it
                    if(selectedBoxOverridden())return Shapes.create(selected.mcc$box().move(-pos.getX(),-pos.getY(),-pos.getZ()));
                    return outline;
                }
                var boxes=new ArrayList<legacyconnector.vb1_7_3.net.minecraft.util.math.Box>();
                legacy.addIntersectingBoundingBox(world,pos.getX(),pos.getY(),pos.getZ(),
                        legacyconnector.vb1_7_3.net.minecraft.util.math.Box.create(pos.getX()-2,pos.getY()-2,pos.getZ()-2,pos.getX()+3,pos.getY()+3,pos.getZ()+3),boxes);
                var result=new org.kylebeep.legacyconnector.core.BoxShapes();
                for(var b:boxes)result.add(b.mcc$box(),pos);
                return result.shape();
            } catch(RuntimeException | LinkageError e) { call("shape",()->{throw e;});return shape; }
            finally { legacy.minX=bounds[0];legacy.minY=bounds[1];legacy.minZ=bounds[2];legacy.maxX=bounds[3];legacy.maxY=bounds[4];legacy.maxZ=bounds[5]; }
        }
    }

    /** b1.7.3 glass ({@code BlockBreakable} built with {@code transparent} false) draws no faces against the same block. */
    @Override
    protected boolean skipRendering(BlockState state, BlockState adjacent, net.minecraft.core.Direction direction) {
        if (adjacent.is(this) && legacy instanceof legacyconnector.vb1_7_3.net.minecraft.block.TranslucentBlock t && !t.mcc$drawsFacesBetweenSame()) {
            return true;
        }
        return super.skipRendering(state, adjacent, direction);
    }

    // ------------------------------------------------------------------------------------------------- legacy callbacks

    private static final ThreadLocal<int[]> PLACED_SIDE = new ThreadLocal<>();
    private final boolean ownHarvest;
    private final boolean ownDrops;

    private boolean ownHarvest() {
        return ownHarvest;
    }

    private static boolean overrides(Block legacy, String name, Class<?>... params) {
        try {
            return Declared.publicOwner(legacy.getClass(), name, params) != Block.class;
        } catch (NoSuchMethodException | RuntimeException | LinkageError e) {
            return false;
        }
    }

    /** The legacy view of the level, also made the legacy client's current world (mods read {@code mc.theWorld}). */
    private static World view(net.minecraft.world.level.Level level) {
        World w = World.mcc$wrap(level);
        legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$use(w);
        return w;
    }

    /** The hosted block that a write of id and metadata removes and adds again: the same one with other metadata; else null. */
    public static LegacyB173Block placedAgain(BlockState previous, BlockState next) {
        return previous != next && next.getBlock() instanceof LegacyB173Block block && previous.is(block) && !previous.getValue(META).equals(next.getValue(META)) ? block : null;
    }

    public void mcc$removedFor(net.minecraft.world.level.Level level, BlockPos pos) {
        call("onBlockRemoval", () -> legacy.onBreak(view(level), pos.getX(), pos.getY(), pos.getZ()));
    }

    public void mcc$addedFor(net.minecraft.world.level.Level level, BlockPos pos) {
        call("onBlockAdded", () -> legacy.onPlaced(view(level), pos.getX(), pos.getY(), pos.getZ()));
    }

    /** Runs a legacy callback; failures are logged for the first few times per block and otherwise ignored, as a broken hook would be. */
    private void call(String what, Runnable action) {
        try (var views=EntityViewsB173.callbackScope()) {
            action.run();
        } catch (RuntimeException | LinkageError e) {
            CALLBACK_FAILURES.incrementAndGet();
            int n = failures++;
            if (n == 0) org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("{} of {} failed", what, legacy, e);
            else if (n < 3) org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("{} of {} failed: {}", what, legacy, e.toString());
        }
    }

    /** Failed legacy callbacks of all b1.7.3 blocks (the self test reports it). */
    public static final java.util.concurrent.atomic.AtomicInteger CALLBACK_FAILURES = new java.util.concurrent.atomic.AtomicInteger();

    @Override
    protected void onPlace(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState oldState, boolean moved) {
        super.onPlace(state, level, pos, oldState, moved);
        if (level.isClientSide || oldState.is(this)) return;
        if (addedEarly(level, pos)) return; // setPlacedBy already ran onBlockAdded, in Beta's order
        ADDED_BY_PLACE.put(level.dimension().location() + "@" + pos.asLong(), level.getGameTime());
        // NeoForge runs onPlace after the item's setPlacedBy (CommonHooks.onPlaceItemIntoWorld), where Beta ran onBlockAdded first: the
        // tile entity onBlockPlaced already configured (BuildCraft's engine orientation) must survive onBlockAdded making a fresh one.
        var host = level.getBlockEntity(pos) instanceof LegacyB173BlockEntity h ? h : null;
        var existing = host == null ? null : host.legacyIfPresent();
        call("onBlockAdded", () -> legacy.onPlaced(view(level), pos.getX(), pos.getY(), pos.getZ()));
        if (existing != null && host.legacyIfPresent() != existing && host.legacyIfPresent() != null
                && host.legacyIfPresent().getClass() == existing.getClass()) host.setLegacy(existing);
    }

    @Override
    protected void onRemove(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, BlockState newState, boolean moved) {
        if (!level.isClientSide && !newState.is(this)) {
            call("onBlockRemoval", () -> legacy.onBreak(view(level), pos.getX(), pos.getY(), pos.getZ()));
            // the block that onBlockAdded ran for is gone: a block placed here next (in the same tick) runs its own
            String key = level.dimension().location() + "@" + pos.asLong();
            ADDED_BY_PLACE.remove(key);
            ADDED_EARLY.remove(key);
        }
        super.onRemove(state, level, pos, newState, moved);
    }

    @Override
    protected void neighborChanged(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.level.block.Block neighbor,
            BlockPos neighborPos, boolean moved) {
        super.neighborChanged(state, level, pos, neighbor, neighborPos, moved);
        if (level.isClientSide) return;
        int neighborId = neighborId(neighbor,level.getBlockState(neighborPos));
        call("onNeighborBlockChange", () -> legacy.neighborUpdate(view(level), pos.getX(), pos.getY(), pos.getZ(), neighborId));
        if(legacy instanceof legacyconnector.vb1_7_3.net.minecraft.block.DoorBlock door && level.getBlockState(pos).is(this)
                && neighbor.defaultBlockState().isSignalSource()) {
            int y=pos.getY()-((level.getBlockState(pos).getValue(META)&8)!=0?1:0);
            call("door power",()->door.setOpen(view(level),pos.getX(),y,pos.getZ(),level.hasNeighborSignal(new BlockPos(pos.getX(),y,pos.getZ())) || level.hasNeighborSignal(new BlockPos(pos.getX(),y+1,pos.getZ()))));
        }
    }

    static int neighborId(net.minecraft.world.level.block.Block reportedSource,BlockState current) {
        // Modern setBlock reports the OLD block to its neighbours; Beta reported the newly placed id.
        // Keep explicit removal-source notifications (notably power sources) when the cell is now empty.
        int id=BlocksB173.legacyId(current.isAir()?reportedSource.defaultBlockState():current);
        // a liquid that reaches a cell notified its neighbours as the flowing block; it became the still one without a word when it settled
        return (id==9||id==11)&&!current.getFluidState().isEmpty()&&!current.getFluidState().isSource()?id-1:id;
    }

    @Override
    protected void tick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        World w = view(level);
        try { call("updateTick", () -> legacy.onTick(w, pos.getX(), pos.getY(), pos.getZ(), w.random)); }
        finally { EntityViewsB173.flush(); }
    }

    @Override
    protected void randomTick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, net.minecraft.util.RandomSource random) {
        tick(state,level,pos,random);
    }

    @Override
    public void animateTick(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.util.RandomSource random) {
        World w = view(level);
        call("randomDisplayTick", () -> legacy.randomDisplayTick(w, pos.getX(), pos.getY(), pos.getZ(), w.random));
    }

    @Override
    protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
            net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
        PlayerViewB173 view = PlayerViewB173.of(player);
        boolean[] used = new boolean[1];
        // The clicking player is the legacy client's player for this callback (mods read mc.thePlayer), even when not in the level's list yet.
        // A GUI the block opens (displayGuiScreen) must reach the server's menu path, as it does for an item use.
        Runnable activate = () -> { World w = view(level); try (var ctx = legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(w, view)) {
            used[0] = legacy.onUse(w, pos.getX(), pos.getY(), pos.getZ(), view); } };
        call("blockActivated", () -> {
            if (!level.isClientSide && player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) MenusB173.withActor(serverPlayer, activate);
            else activate.run();
        });
        if (legacy instanceof legacyconnector.vb1_7_3.net.minecraft.block.BlockWithEntity) {
            MenusB173.trace("right click on {} ({}) on the {} side: {}", legacy.getClass().getName(), state.getValue(META),
                    level.isClientSide ? "client" : "server", used[0] ? "used" : "not used");
        }
        if (!level.isClientSide) view.writeBack();
        return used[0] ? net.minecraft.world.InteractionResult.sidedSuccess(level.isClientSide) : net.minecraft.world.InteractionResult.PASS;
    }

    @Override
    protected void attack(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player) {
        super.attack(state, level, pos, player);
        if (level.isClientSide) return;
        PlayerViewB173 view = PlayerViewB173.of(player);
        World world=view(level);
        try(var context=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(world,view)){
            call("onBlockClicked", () -> legacy.onBlockBreakStart(world, pos.getX(), pos.getY(), pos.getZ(), view));
        }
        view.writeBack();
    }

    @Override
    public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        int side = context.getClickedFace().get3DDataValue();
        boolean[] ok = {true};
        call("canPlaceBlockOnSide", () -> ok[0] = legacy.canPlaceAt(view(context.getLevel()), pos.getX(), pos.getY(), pos.getZ(), side));
        if (!ok[0]) return null;
        PLACED_SIDE.set(new int[] {side});
        BlockState state = super.getStateForPlacement(context);
        // b1.7.3's ItemBlock set block and metadata in one go (getPlacedBlockMetadata of the stack's damage), so onBlockAdded and the tile
        // entity it makes see the subtype (Minefactory's translocator and crafter are metadata 7 and 8 of one block)
        if (state != null && context.getItemInHand().getItem() instanceof LegacyB173BlockItem) {
            int damage = LegacyB173BlockItem.damage(context.getItemInHand());
            int[] meta = {damage};
            var item = legacy.id >= 0 && legacy.id < legacyconnector.vb1_7_3.net.minecraft.item.Item.ITEMS.length
                    ? legacyconnector.vb1_7_3.net.minecraft.item.Item.ITEMS[legacy.id] : null;
            if (item != null) call("getPlacedBlockMetadata", () -> meta[0] = item.getPlacementMetadata(damage));
            state = state.setValue(META, meta[0] & 15);
        }
        return state;
    }

    private static final java.util.Map<String, Long> ADDED_BY_PLACE = new java.util.concurrent.ConcurrentHashMap<>();
    private static final java.util.Map<String, Long> ADDED_EARLY = new java.util.concurrent.ConcurrentHashMap<>();

    /** True once, for the onPlace that follows a setPlacedBy of the same position within the same tick or the next. */
    private static boolean addedEarly(net.minecraft.world.level.Level level, BlockPos pos) {
        Long at = ADDED_EARLY.remove(level.dimension().location() + "@" + pos.asLong());
        return at != null && level.getGameTime() - at <= 1;
    }

    @Override
    public void setPlacedBy(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer,
            ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        int[] side = PLACED_SIDE.get();
        PLACED_SIDE.remove();
        if (level.isClientSide) return;
        World w = view(level);
        PlayerViewB173 view = placer instanceof net.minecraft.world.entity.player.Player player ? PlayerViewB173.of(player) : null;
        // Beta placed blocks in single player: the placing player was Minecraft.thePlayer while the placement callbacks ran (a block that
        // faces its placer reads its yaw there), so they run in a context naming that player
        try (var context = view == null ? null : legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(w, view)) {
            // Beta ran onBlockAdded (which makes the tile entity of many blocks) before onBlockPlaced and onBlockPlacedBy; NeoForge runs onPlace after setPlacedBy
            Long placed = ADDED_BY_PLACE.remove(level.dimension().location() + "@" + pos.asLong());
            if ((placed == null || level.getGameTime() - placed > 1) && level.getBlockState(pos).is(this)) {
                ADDED_EARLY.put(level.dimension().location() + "@" + pos.asLong(), level.getGameTime());
                call("onBlockAdded", () -> legacy.onPlaced(view(level), pos.getX(), pos.getY(), pos.getZ()));
            }
            if (side != null) call("onBlockPlaced", () -> legacy.onPlaced(w, pos.getX(), pos.getY(), pos.getZ(), side[0]));
            if (view != null) {
                call("onBlockPlacedBy", () -> legacy.onPlaced(w, pos.getX(), pos.getY(), pos.getZ(), view));
                view.writeBack();
            }
        }
    }

    @Override
    public void stepOn(net.minecraft.world.level.Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.Entity entity) {
        super.stepOn(level, pos, state, entity);
        if (level.isClientSide && !ownPlayer(entity)) return;
        var view=EntityViewsB173.wrap(entity);
        World world=view(level);
        try(var context=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(world,view);var motion=PlayerMotionB173.clientDriven(entity)) {
            // flushed inside, while the server knows the player's client applies this motion itself
            try { call("onEntityWalking", () -> legacy.onSteppedOn(world, pos.getX(), pos.getY(), pos.getZ(), view)); }
            finally { EntityViewsB173.flush(); }
        }
    }

    /**
     * The client's own player: Beta's client ran a block's walking and collision callbacks for its player as that player moved (a conveyor
     * carries it, a trampoline bounces it), and the server's copy of those callbacks did not push the player.
     */
    private static boolean ownPlayer(net.minecraft.world.entity.Entity entity) {
        return entity instanceof net.minecraft.world.entity.player.Player player && player.isLocalPlayer();
    }

    @Override
    protected void entityInside(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.Entity entity) {
        super.entityInside(state, level, pos, entity);
        if (level.isClientSide) {
            if (legacy instanceof legacyconnector.vb1_7_3.net.minecraft.block.PortalBlock portal
                    && !entity.isPassenger() && !entity.isVehicle()
                    && net.neoforged.fml.loading.FMLEnvironment.dist.isClient())
                call("portalPresentation", () -> org.kylebeep.legacyconnector.vb1_7_3.client.DimensionClientB173.portalContact(entity,portal.getDimNumber()));
            if (!ownPlayer(entity) || legacy instanceof legacyconnector.vb1_7_3.net.minecraft.block.PortalBlock) return;
        }
        var view=EntityViewsB173.wrap(entity);
        World world=view(level);
        try(var context=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(world,view);var motion=PlayerMotionB173.clientDriven(entity)) {
            // flushed inside, while the server knows the player's client applies this motion itself
            try { call("onEntityCollidedWithBlock", () -> legacy.onEntityCollision(world, pos.getX(), pos.getY(), pos.getZ(), view)); }
            finally { EntityViewsB173.flush(); }
            if (view != null && view.slowed) {
                // Beta's web flag: the entity's next move is slowed, once
                view.slowed = false;
                entity.makeStuckInBlock(net.minecraft.world.level.block.Blocks.COBWEB.defaultBlockState(), new net.minecraft.world.phys.Vec3(0.25D, 0.05D, 0.25D));
            }
        }
    }

    @Override
    protected boolean isSignalSource(BlockState state) {
        try {
            return legacy.canEmitRedstonePower();
        } catch (RuntimeException | LinkageError e) {
            return false;
        }
    }

    @Override
    protected int getSignal(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.core.Direction direction) {
        if (!(level instanceof net.minecraft.world.level.Level l)) return 0;
        boolean[] on = new boolean[1];
        call("isPoweringTo", () -> on[0] = legacy.isEmittingRedstonePowerInDirection(view(l), pos.getX(), pos.getY(), pos.getZ(), direction.get3DDataValue()));
        return on[0] ? 15 : 0;
    }

    @Override
    protected int getDirectSignal(BlockState state, net.minecraft.world.level.BlockGetter level, BlockPos pos, net.minecraft.core.Direction direction) {
        if (!(level instanceof net.minecraft.world.level.Level l)) return 0;
        boolean[] on = new boolean[1];
        call("isIndirectlyPoweringTo", () -> on[0] = legacy.canTransferPowerInDirection(view(l), pos.getX(), pos.getY(), pos.getZ(), direction.get3DDataValue()));
        return on[0] ? 15 : 0;
    }

    private Boolean ownStrength;
    /** A block with its own mining speed (Beta's {@code blockStrength}, Forge's metadata or position forms: a multipart block answers for the part looked at). */
    private boolean ownStrength() {
        Boolean own = ownStrength;
        if (own == null) {
            var player = legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity.class;
            own = overrides(legacy, "getHardness", player) || overrides(legacy, "blockStrength", World.class, player, int.class, int.class, int.class)
                    || overrides(legacy, "blockStrength", player, int.class) || overrides(legacy, "canHarvestBlock", player, int.class)
                    || overrides(legacy, "getHardness", int.class);
            ownStrength = own;
        }
        return own;
    }

    @Override
    protected float getDestroyProgress(BlockState state, net.minecraft.world.entity.player.Player player, BlockGetter level, BlockPos pos) {
        if (!ownStrength() || !(level instanceof net.minecraft.world.level.Level l)) return super.getDestroyProgress(state, player, level, pos);
        float[] strength = {0F};
        PlayerViewB173 view = PlayerViewB173.of(player);
        World w = World.mcc$wrap(l);
        try (var context = legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(w, view)) {
            // Forge's PlayerController asked the position form, which reads the metadata there
            call("blockStrength", () -> strength[0] = legacy.blockStrength(w, view, pos.getX(), pos.getY(), pos.getZ()));
        }
        return strength[0];
    }

    /** Forge's {@code IConnectRedstone}: redstone dust beside the block connects as the block answers (Beta's direction from the dust: 0 south, 1 west, 2 north, 3 east, -1 above or below). */
    @Override
    public boolean canConnectRedstone(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.core.Direction direction) {
        if (!(legacy instanceof legacyconnector.vb1_7_3.net.minecraft.src.forge.IConnectRedstone connects) || !(level instanceof net.minecraft.world.level.Level l))
            return super.canConnectRedstone(state, level, pos, direction);
        int dir = direction == null ? -1 : switch (direction) {
            case SOUTH -> 0; case WEST -> 1; case NORTH -> 2; case EAST -> 3; default -> -1;
        };
        boolean[] connects0 = {false};
        call("canConnectRedstone", () -> connects0[0] = connects.canConnectRedstone(World.mcc$wrap(l), pos.getX(), pos.getY(), pos.getZ(), dir));
        return connects0[0];
    }

    /**
     * Forge's {@code IOverrideReplace}: the write that removes a broken block asks the block first, and a refused write reports
     * {@code getReplacedSuccess} (a multipart block keeps standing; its {@code harvestBlock} then removes only the part that was mined).
     */
    @Override
    public boolean onDestroyedByPlayer(BlockState state, net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.entity.player.Player player,
            boolean willHarvest, net.minecraft.world.level.material.FluidState fluid) {
        if (legacy instanceof legacyconnector.vb1_7_3.net.minecraft.src.forge.IOverrideReplace override && !level.isClientSide) {
            boolean[] refused = {false}, success = {true};
            World w = view(level);
            call("canReplaceBlock", () -> { if (!override.canReplaceBlock(w, pos.getX(), pos.getY(), pos.getZ(), 0)) { refused[0] = true; success[0] = override.getReplacedSuccess(); } });
            if (refused[0]) {
                playerWillDestroy(level, pos, state, player);
                // a creative player gets no harvest callback from the native game; Beta's harvestBlock is what takes the mined part away
                if (player.getAbilities().instabuild && ownHarvest()) {
                    PlayerViewB173 view = PlayerViewB173.of(player);
                    int meta = state.getValue(META);
                    try (var context = legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(w, view)) {
                        call("harvestBlock", () -> legacy.afterBreak(w, view, pos.getX(), pos.getY(), pos.getZ(), meta));
                    }
                    view.writeBack();
                }
                return success[0];
            }
        }
        return super.onDestroyedByPlayer(state, level, pos, player, willHarvest, fluid);
    }

    /** An explosion took the block: b1.7.3 told it once it was gone (an explosive lights its own charge there, a reactor goes up). */
    @Override
    public void wasExploded(net.minecraft.world.level.Level level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (!level.isClientSide) call("onBlockDestroyedByExplosion", () -> legacy.onDestroyedByExplosion(view(level), pos.getX(), pos.getY(), pos.getZ()));
    }

    private final boolean ownBlastResistance;

    /** A block that answers its resistance by what explodes ({@code getExplosionResistance(entity)}). */
    @Override
    public float getExplosionResistance(BlockState state, BlockGetter level, BlockPos pos, net.minecraft.world.level.Explosion explosion) {
        if (!ownBlastResistance) return super.getExplosionResistance(state, level, pos, explosion);
        float[] resistance = {super.getExplosionResistance(state, level, pos, explosion)};
        var source = explosion.getDirectSourceEntity();
        call("getExplosionResistance", () -> resistance[0] = legacy.getBlastResistance(source == null ? null : EntityViewsB173.wrap(source)));
        return resistance[0];
    }

    /**
     * A player broke the block: b1.7.3 then called {@code onBlockDestroyedByPlayer} and {@code harvestBlock}. A mod's own harvestBlock does
     * its drops itself (they replace the modern ones); otherwise the modern drops are the legacy block's ({@link #getDrops}).
     */
    @Override
    public void playerDestroy(net.minecraft.world.level.Level level, net.minecraft.world.entity.player.Player player, BlockPos pos, BlockState state,
            net.minecraft.world.level.block.entity.BlockEntity blockEntity, ItemStack tool) {
        int meta = state.getValue(META);
        World w = view(level);
        PlayerViewB173 view = PlayerViewB173.of(player);
        try(var context=legacyconnector.vb1_7_3.net.minecraft.client.Minecraft.mcc$context(w,view)){
            call("onBlockDestroyedByPlayer", () -> legacy.onMetadataChange(w, pos.getX(), pos.getY(), pos.getZ(), meta));
            if (ownHarvest()) {
                try(var award=StatisticsB173.nativeAward(player,net.minecraft.stats.Stats.BLOCK_MINED.get(this))){
                    call("harvestBlock", () -> legacy.afterBreak(w, view, pos.getX(), pos.getY(), pos.getZ(), meta));
                }
                view.writeBack();
                player.awardStat(net.minecraft.stats.Stats.BLOCK_MINED.get(this));
                player.causeFoodExhaustion(0.005F);
                return;
            }
            super.playerDestroy(level, player, pos, state, blockEntity, tool);
        }
    }

    /**
     * What the block drops: b1.7.3's {@code dropBlockAsItemWithChance}, a mod's own when it has one (IndustrialCraft's resin beside the rubber wood, a
     * plant that drops nothing). An explosion left each stack with a chance of 0.3.
     */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return org.kylebeep.legacyconnector.core.DropsHeard.heard(state, params, ownDrops(state, params), legacy, tile -> true);
    }

    private List<ItemStack> ownDrops(BlockState state, LootParams.Builder params) {
        int meta = state.getValue(META);
        float chance = params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.EXPLOSION_RADIUS) == null ? 1.0F : 0.3F;
        var origin = params.getOptionalParameter(net.minecraft.world.level.storage.loot.parameters.LootContextParams.ORIGIN);
        if (ownDrops && origin != null) {
            BlockPos pos = BlockPos.containing(origin);
            World w = view(params.getLevel());
            return World.mcc$collectDrops(() -> call("dropBlockAsItemWithChance", () -> legacy.dropStacks(w, pos.getX(), pos.getY(), pos.getZ(), meta, chance)));
        }
        List<ItemStack> out = new ArrayList<>(1);
        try {
            dropsOf(legacy, meta, chance, RANDOM, out);
        } catch (RuntimeException | LinkageError e) {
            if (failures++ < 3) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("Drops of {} failed: {}", legacy, e.toString());
            }
        }
        return out;
    }

    /** What the block's three drop methods answer, one stack per kind; {@code chance} is that of each item. */
    static void dropsOf(Block legacy, int meta, float chance, Random random, List<ItemStack> out) {
        int count = legacy.getDroppedItemCount(random);
        for (int i = 0; i < count; i++) {
            if (chance < 1.0F && random.nextFloat() > chance) continue;
            int id = legacy.getDroppedItemId(meta, random);
            if (id <= 0) continue;
            ItemStack stack = StacksB173.toModern(id, 1, legacy.getDroppedItemMeta(meta));
            if (stack.isEmpty()) continue;
            boolean merged = false;
            for (ItemStack s : out) {
                if (ItemStack.isSameItemSameComponents(s, stack) && s.getCount() < s.getMaxStackSize()) {
                    s.grow(1);
                    merged = true;
                    break;
                }
            }
            if (!merged) out.add(stack);
        }
    }
}
