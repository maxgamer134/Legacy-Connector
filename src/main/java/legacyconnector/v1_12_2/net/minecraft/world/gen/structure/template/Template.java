package legacyconnector.v1_12_2.net.minecraft.world.gen.structure.template;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.entity.Entity;
import legacyconnector.v1_12_2.net.minecraft.entity.EntityList;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityPainting;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import legacyconnector.v1_12_2.net.minecraft.tileentity.TileEntity;
import legacyconnector.v1_12_2.net.minecraft.util.Mirror;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import legacyconnector.v1_12_2.net.minecraft.util.Rotation;
import legacyconnector.v1_12_2.net.minecraft.util.math.BlockPos;
import legacyconnector.v1_12_2.net.minecraft.util.math.AxisAlignedBB;
import legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d;
import legacyconnector.v1_12_2.net.minecraft.world.World;
import legacyconnector.v1_12_2.net.minecraft.world.gen.structure.StructureBoundingBox;

/**
 * A 1.12.2 structure template (the {@code .nbt} format of structure blocks). Vanilla blocks of the palette are also upgraded to their
 * modern states by the game's data fixer, so stairs, logs and slabs keep their properties when placed; mod blocks are read through
 * their own state containers. Placement mirrors, rotates, applies the processor and integrity, and fills tile entities from the
 * template's data. Template entities retain their position, orientation and data through placement.
 */
public class Template {
    private static final java.util.Set<String> ENTITY_FAILURES = java.util.concurrent.ConcurrentHashMap.newKeySet();
    private final List<BlockInfo> blocks = new ArrayList<>();
    private final List<EntityInfo> entities = new ArrayList<>();
    private BlockPos size = BlockPos.ORIGIN;
    private String author = "?";

    public Template() {
    }

    public BlockPos getSize() {
        return size;
    }

    public void setAuthor(String authorIn) {
        this.author = authorIn;
    }

    public String getAuthor() {
        return author;
    }

    /** Copies a region of the world into the template (blocks and tile entity data; air is skipped when asked). */
    public void takeBlocksFromWorld(World worldIn, BlockPos startPos, BlockPos endPos, boolean takeEntities, Block toIgnore) {
        if (endPos.getX() < 1 || endPos.getY() < 1 || endPos.getZ() < 1) return;
        BlockPos end = startPos.add(endPos).add(-1, -1, -1);
        blocks.clear();
        // vanilla's order, which placement follows: full blocks, then blocks with tile entities, then the rest (torches, plants: what needs support)
        List<BlockInfo> withTiles = new ArrayList<>();
        List<BlockInfo> partial = new ArrayList<>();
        for (BlockPos.MutableBlockPos p : BlockPos.getAllInBoxMutable(startPos, end)) {
            BlockPos rel = p.subtract(startPos);
            IBlockState state = worldIn.getBlockState(p);
            if (toIgnore != null && toIgnore == state.getBlock()) continue;
            TileEntity te = worldIn.getTileEntity(p);
            NBTTagCompound tag = null;
            if (te != null) {
                tag = te.writeToNBT(new NBTTagCompound());
                tag.removeTag("x");
                tag.removeTag("y");
                tag.removeTag("z");
            }
            var modern = worldIn.mcc$access() == null ? null : worldIn.mcc$access().getBlockState(new net.minecraft.core.BlockPos(p.getX(), p.getY(), p.getZ()));
            BlockInfo info = new BlockInfo(rel, state, tag);
            info.mcc$modern = modern;
            if (tag != null) withTiles.add(info);
            else if (!state.isFullBlock() && !state.isFullCube()) partial.add(info);
            else blocks.add(info);
        }
        blocks.addAll(withTiles);
        blocks.addAll(partial);
        size = endPos;
        entities.clear();
        if (takeEntities) takeEntitiesFromWorld(worldIn, startPos, end.add(1, 1, 1));
    }

    private void takeEntitiesFromWorld(World world, BlockPos start, BlockPos end) {
        for (Object candidate : world.getEntitiesWithinAABB(Entity.class, new AxisAlignedBB(start, end))) {
            if (!(candidate instanceof Entity entity) || entity instanceof EntityPlayer) continue;
            Vec3d relative = new Vec3d(Entity.mcc$get$posX(entity) - start.getX(), Entity.mcc$get$posY(entity) - start.getY(),
                    Entity.mcc$get$posZ(entity) - start.getZ());
            NBTTagCompound data = new NBTTagCompound();
            entity.writeToNBTOptional(data);
            BlockPos anchor = entity instanceof EntityPainting painting ? painting.getHangingPosition().subtract(start) : new BlockPos(relative);
            entities.add(new EntityInfo(relative, anchor, data));
        }
    }

    /** Positions of the template's data structure blocks (their custom name), transformed to the placement. */
    public Map<BlockPos, String> getDataBlocks(BlockPos pos, PlacementSettings placementIn) {
        Map<BlockPos, String> out = new HashMap<>();
        StructureBoundingBox box = placementIn.getBoundingBox();
        for (BlockInfo info : blocks) {
            boolean structureBlock = info.mcc$modern != null ? info.mcc$modern.is(net.minecraft.world.level.block.Blocks.STRUCTURE_BLOCK)
                    : info.blockState != null && info.blockState.getBlock() != null && "structure_block".equals(path(info.blockState.getBlock()));
            if (!structureBlock || info.tileentityData == null) continue;
            String mode = info.tileentityData.getString("mode");
            if (!"DATA".equals(mode)) continue;
            BlockPos at = transformedBlockPos(placementIn, info.pos).add(pos);
            if (box == null || box.isVecInside(at)) out.put(at, info.tileentityData.getString("metadata"));
        }
        return out;
    }

    private static String path(Block block) {
        var name = block.getRegistryName();
        return name == null ? "" : name.getPath();
    }

    public BlockPos calculateConnectedPos(PlacementSettings placementIn, BlockPos p_186262_2_, PlacementSettings p_186262_3_, BlockPos p_186262_4_) {
        BlockPos a = transformedBlockPos(placementIn, p_186262_2_);
        BlockPos b = transformedBlockPos(p_186262_3_, p_186262_4_);
        return a.subtract(b);
    }

    public static BlockPos transformedBlockPos(PlacementSettings placementIn, BlockPos pos) {
        return getTransformedPos(pos, placementIn.getMirror(), placementIn.getRotation());
    }

    private record Trial(Template template, BlockPos pos, boolean generating) {}
    private static final java.util.Queue<Trial> TRIAL = new java.util.concurrent.ConcurrentLinkedQueue<>();

    /** Trial only: how much of the buildings written since the start stands in the world, per piece of a chunk; a position counts for the last building there. */
    public static String mcc$trial(net.minecraft.server.level.ServerLevel level) {
        var want = new it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap<Object[]>();
        int n = 0, gen = 0;
        for (Trial t : TRIAL) {
            if (Math.abs((t.pos.getX() >> 4) - 100) > 7 || Math.abs((t.pos.getZ() >> 4) - 100) > 7) continue;
            n++;
            if (t.generating) gen++;
            for (BlockInfo info : t.template.blocks) {
                var state = info.mcc$modern != null ? info.mcc$modern : info.blockState == null ? null : org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(info.blockState);
                if (state == null) continue;
                BlockPos at = info.pos.add(t.pos);
                want.put(net.minecraft.core.BlockPos.asLong(at.getX(), at.getY(), at.getZ()), new Object[] {state, t, n});
            }
        }
        var parts = new java.util.TreeMap<String, int[]>();
        int air = 0, airOk = 0, own = 0, ownOk = 0, low = 0, lowOk = 0, unloaded = 0;
        for (var e : want.long2ObjectEntrySet()) {
            var p = net.minecraft.core.BlockPos.of(e.getLongKey());
            var chunk = level.getChunkSource().getChunkNow(p.getX() >> 4, p.getZ() >> 4);
            if (chunk == null || level.isOutsideBuildHeight(p)) { unloaded++; continue; }
            if (p.getY() < 0) { low++; continue; }
            var state = (net.minecraft.world.level.block.state.BlockState) e.getValue()[0];
            var is = chunk.getBlockState(p);
            boolean mod = state.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockHostBase;
            if (!state.isAir() && !mod) continue;
            boolean ok = state.isAir() ? is.isAir() : is.is(state.getBlock());
            if (state.isAir()) { air++; if (ok) airOk++; } else { own++; if (ok) ownOk++; }
            var t = (Trial) e.getValue()[1];
            int[] part = parts.computeIfAbsent(e.getValue()[2] + " at " + t.pos + " gen=" + t.generating + " chunk " + (p.getX() >> 4) + "," + (p.getZ() >> 4), k -> new int[2]);
            part[0]++;
            if (ok) part[1]++;
        }
        int whole = 0;
        var gone = new java.util.ArrayList<String>();
        for (var e : parts.entrySet()) {
            int[] c = e.getValue();
            if (c[0] < 200) continue;
            if (c[1] * 2 >= c[0]) whole++;
            else gone.add(e.getKey() + " " + c[1] + "/" + c[0]);
        }
        for (var e : parts.entrySet()) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Trial").info("piece {} {} of {}", e.getKey(), e.getValue()[1], e.getValue()[0]);
        return "buildings=" + n + " generating=" + gen + " pieces=" + whole + " gone=" + gone.size() + " air " + airOk + "/" + air + " own blocks " + ownOk + "/" + own + " below 0 " + lowOk + "/" + low
                + " not loaded " + unloaded + " | " + String.join("; ", gone.subList(0, Math.min(3, gone.size())));
    }

    public void addBlocksToWorldChunk(World worldIn, BlockPos pos, PlacementSettings placementIn) {
        placementIn.setBoundingBox(null);
        addBlocksToWorld(worldIn, pos, placementIn);
    }

    public void addBlocksToWorld(World worldIn, BlockPos pos, PlacementSettings placementIn) {
        addBlocksToWorld(worldIn, pos, new BlockRotationProcessor(pos, placementIn), placementIn, 2);
    }

    public void addBlocksToWorld(World worldIn, BlockPos pos, PlacementSettings placementIn, int flags) {
        addBlocksToWorld(worldIn, pos, new BlockRotationProcessor(pos, placementIn), placementIn, flags);
    }

    public void addBlocksToWorld(World worldIn, BlockPos pos, ITemplateProcessor templateProcessor, PlacementSettings placementIn, int flags) {
        if ((blocks.isEmpty() && (placementIn.getIgnoreEntities() || entities.isEmpty()))
                || size.getX() < 1 || size.getY() < 1 || size.getZ() < 1) return;
        if (size.getX() >= 16) TRIAL.add(new Trial(this, pos, !mcc$liveThread(worldIn.mcc$access())));
        Block replaced = placementIn.getReplacedBlock();
        StructureBoundingBox box = placementIn.getBoundingBox();
        var access = worldIn.mcc$access();
        for (BlockInfo info : blocks) {
            BlockPos at = transformedBlockPos(placementIn, info.pos).add(pos);
            BlockInfo processed = templateProcessor != null ? templateProcessor.processBlock(worldIn, at, info) : info;
            if (processed == null) continue;
            Block block = processed.blockState == null ? null : processed.blockState.getBlock();
            if (replaced != null && replaced == block) continue;
            // a processor's new BlockInfo has no modern state, so the legacy block decides too
            if (placementIn.getIgnoreStructureBlock() && (block == legacyconnector.v1_12_2.net.minecraft.init.Blocks.STRUCTURE_BLOCK
                    || processed.mcc$modern != null && processed.mcc$modern.is(net.minecraft.world.level.block.Blocks.STRUCTURE_BLOCK))) continue;
            if (box != null && !box.isVecInside(at)) continue;
            if (processed.tileentityData != null) clearForReplacement(worldIn, at);
            boolean placed;
            if (processed.mcc$modern != null && processed.blockState == info.blockState && access != null) {
                // the vanilla state, turned like the placement, straight into the modern world
                var state = processed.mcc$modern.mirror(modernMirror(placementIn.getMirror())).rotate(modernRotation(placementIn.getRotation()));
                placed = worldIn.mcc$setModernState(at, state, flags);
                if (placed) worldIn.mcc$templateLeaf(at, processed.blockState, state);
            } else {
                IBlockState state = turned(processed.blockState, placementIn);
                placed = state != null && worldIn.setBlockState(at, state, flags);
            }
            if (placed && processed.tileentityData != null) fillTileEntity(worldIn, at, processed.tileentityData, placementIn);
        }
        notifyPlaced(worldIn, pos, placementIn, replaced, box);
        if (!placementIn.getIgnoreEntities()) addEntitiesToWorld(worldIn, pos, placementIn.getMirror(), placementIn.getRotation(), box);
    }

    /**
     * Vanilla 1.12.2, before a template block with tile data replaces a block that has a tile entity: the old inventory is emptied and a
     * barrier written without updates (flag 4), so the old block drops nothing and its tile entity goes. Written like the template's own
     * blocks ({@link World#mcc$setModernState}), so a generation region gets it the same way.
     */
    private static void clearForReplacement(World world, BlockPos at) {
        TileEntity old = world.getTileEntity(at);
        if (old == null) return;
        if (old instanceof legacyconnector.v1_12_2.net.minecraft.inventory.IInventory inventory) inventory.clear();
        else if (old.mcc$host instanceof net.minecraft.world.Container container) container.clearContent();
        world.mcc$setModernState(at, net.minecraft.world.level.block.Blocks.BARRIER.defaultBlockState(), 4);
    }

    /**
     * Vanilla 1.12.2's second pass: each template block inside the box notifies its neighbours and its tile entity is marked changed. What a block of
     * the game did when a neighbour told it (half a door or bed broke, a torch without its wall fell) or worked out when it was looked at (fences, panes,
     * stairs) is in its shape update today, so the neighbours get that as well, each once. Only
     * on the level's own thread with a live level: in a generation region (or a level read from a generator thread) the modern game does
     * no neighbour updates either, and the region's chunks are saved as generated. Positions whose neighbours are not loaded are skipped,
     * so no chunk is loaded for an update.
     */
    private void notifyPlaced(World world, BlockPos origin, PlacementSettings placement, Block replaced, StructureBoundingBox box) {
        if (!mcc$liveThread(world.mcc$access())) {
            if (world.mcc$access() instanceof net.minecraft.server.level.WorldGenRegion) tellInRegion(world, origin, placement, replaced, box);
            return;
        }
        var level = (net.minecraft.world.level.Level) world.mcc$access();
        var shaped = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (BlockInfo info : blocks) {
            Block block = info.blockState == null ? null : info.blockState.getBlock();
            if (block == null || replaced != null && replaced == block) continue;
            BlockPos at = transformedBlockPos(placement, info.pos).add(origin);
            if (box != null && !box.isVecInside(at)) continue;
            var p = new net.minecraft.core.BlockPos(at.getX(), at.getY(), at.getZ());
            if (!level.hasChunksAt(p.offset(-1, 0, -1), p.offset(1, 0, 1))) continue;
            world.notifyNeighborsRespectDebug(at, block, false);
            for (var side : net.minecraft.core.Direction.values()) shape(level, p.relative(side), shaped);
            if (info.tileentityData != null) {
                TileEntity te = world.getTileEntity(at);
                if (te != null) te.markDirty();
            }
        }
    }

    /**
     * 1.12's second pass ran in a generation region too. The game tells nobody there, so each block of the template looks itself: a door that another part
     * of the building cut in two, a plant without ground or half a bed goes, and a vine loses the sides that hang on nothing.
     */
    private void tellInRegion(World world, BlockPos origin, PlacementSettings placement, Block replaced, StructureBoundingBox box) {
        for (BlockInfo info : blocks) {
            Block block = info.blockState == null ? null : info.blockState.getBlock();
            if (block == null || replaced != null && replaced == block) continue;
            BlockPos at = transformedBlockPos(placement, info.pos).add(origin);
            if (box != null && !box.isVecInside(at)) continue;
            world.mcc$tellDoors(at);
            org.kylebeep.legacyconnector.core.NeighbourUpdates.toldInRegion(world.mcc$access(), new net.minecraft.core.BlockPos(at.getX(), at.getY(), at.getZ()));
        }
    }

    /** The shape update of a block of the game (a mod's own block hears of its neighbour as 1.12.2 told it), unless it had it in this pass. */
    private static void shape(net.minecraft.world.level.Level level, net.minecraft.core.BlockPos at, it.unimi.dsi.fastutil.longs.LongSet done) {
        if (level.isOutsideBuildHeight(at) || !done.add(at.asLong())) return;
        var state = level.getBlockState(at);
        if (state.isAir() || state.getBlock() instanceof org.kylebeep.legacyconnector.v1_12_2.adapter.Legacy1122BlockHostBase
                || state.getBlock() instanceof net.minecraft.world.level.block.ObserverBlock) return; // the pass told no observers
        var next = net.minecraft.world.level.block.Block.updateFromNeighbourShapes(state, level, at);
        if (next != state) net.minecraft.world.level.block.Block.updateOrDestroy(state, next, level, at, 3);
    }

    /** Whether block updates may run on {@code access} from this thread: a level (not a generation region), on its own thread. */
    static boolean mcc$liveThread(net.minecraft.world.level.LevelAccessor access) {
        if (!(access instanceof net.minecraft.world.level.Level level)) return false;
        if (level instanceof net.minecraft.server.level.ServerLevel server) return server.getServer().isSameThread();
        return true;
    }

    /** Places the original template entity data using the legacy entity factory and its orientation callbacks. */
    public void addEntitiesToWorld(World world, BlockPos origin, Mirror mirror, Rotation rotation, StructureBoundingBox box) {
        if (org.kylebeep.legacyconnector.core.worldgen.LegacyStructureFiles.trial()) return;
        for (EntityInfo entry : entities) {
            try {
                if (box != null && !box.isVecInside(getTransformedPos(entry.blockPos, mirror, rotation).add(origin))) continue;
                Vec3d at = transformedVec3d(entry.pos, mirror, rotation)
                        .add(origin.getX(), origin.getY(), origin.getZ());
                NBTTagCompound data = entry.entityData.copy();
                data.setTag("Pos", doubleList(at.x, at.y, at.z));
                // Supply the same fresh UUID in both representations: 1.12 saved UUIDMost/UUIDLeast,
                // while the host entity reads the modern int-array UUID.
                java.util.UUID uuid = java.util.UUID.randomUUID();
                data.setUniqueId("UUID", uuid);
                data.mcc$modern().putUUID("UUID", uuid);
                Entity entity = EntityList.createEntityFromNBT(data, world);
                if (entity == null) continue;
                float yaw = entity.getMirroredYaw(mirror) + Entity.mcc$get$rotationYaw(entity) - entity.getRotatedYaw(rotation);
                entity.setLocationAndAngles(at.x, at.y, at.z, yaw, Entity.mcc$get$rotationPitch(entity));
                world.spawnEntity(entity);
            } catch (RuntimeException | LinkageError e) {
                String key = entry.entityData.getString("id") + ':' + e.getClass().getName();
                if (ENTITY_FAILURES.add(key)) org.slf4j.LoggerFactory.getLogger("LegacyConnector/Structures")
                        .warn("Template entity {} failed and was skipped: {}", key, e.toString());
            }
        }
    }

    private static Vec3d transformedVec3d(Vec3d pos, Mirror mirror, Rotation rotation) {
        double x = pos.x, z = pos.z;
        if (mirror == Mirror.LEFT_RIGHT) z = 1.0D - z;
        else if (mirror == Mirror.FRONT_BACK) x = 1.0D - x;
        return switch (rotation) {
            case COUNTERCLOCKWISE_90 -> new Vec3d(z, pos.y, 1.0D - x);
            case CLOCKWISE_90 -> new Vec3d(1.0D - z, pos.y, x);
            case CLOCKWISE_180 -> new Vec3d(1.0D - x, pos.y, 1.0D - z);
            default -> new Vec3d(x, pos.y, z);
        };
    }

    private static void fillTileEntity(World world, BlockPos at, NBTTagCompound data, PlacementSettings settings) {
        TileEntity te = world.getTileEntity(at);
        if (te != null) {
            NBTTagCompound tag = data.copy();
            tag.setInteger("x", at.getX());
            tag.setInteger("y", at.getY());
            tag.setInteger("z", at.getZ());
            try {
                te.readFromNBT(tag);
                dispatch(te, "mirror", "(Llegacyconnector/v1_12_2/net/minecraft/util/Mirror;)V", settings.getMirror());
                dispatch(te, "rotate", "(Llegacyconnector/v1_12_2/net/minecraft/util/Rotation;)V", settings.getRotation());
            } catch (RuntimeException | LinkageError e) {
                org.slf4j.LoggerFactory.getLogger("LegacyConnector/Structures").debug("Template tile entity data at {} failed: {}", at, e.toString());
            }
            return;
        }
        // a vanilla container: its loot table (item lists are in the 1.12 format)
        if (data.hasKey("LootTable") && world.mcc$access() != null) {
            var be = world.mcc$access().getBlockEntity(new net.minecraft.core.BlockPos(at.getX(), at.getY(), at.getZ()));
            if (be instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity c) {
                String id = data.getString("LootTable");
                if (net.minecraft.resources.ResourceLocation.tryParse(id) != null) c.setLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                        legacyconnector.v1_12_2.net.minecraft.world.storage.loot.LootTableList.mcc$game(new legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation(id))), data.getLong("LootTableSeed"));
            }
        }
    }

    private static void dispatch(Object target, String name, String desc, Object arg) {
        try {
            org.kylebeep.legacyconnector.core.synth.Synth.dispatch(target, name, desc, new Object[] {arg});
        } catch (Throwable e) {
            // the tile entity keeps its orientation
        }
    }

    private static final String STATE = "Llegacyconnector/v1_12_2/net/minecraft/block/state/IBlockState;";

    private static IBlockState turned(IBlockState state, PlacementSettings settings) {
        if (state == null) return null;
        if (settings.getMirror() != Mirror.NONE) state = transform(state, "withMirror", "Llegacyconnector/v1_12_2/net/minecraft/util/Mirror;", settings.getMirror());
        if (settings.getRotation() != Rotation.NONE) state = transform(state, "withRotation", "Llegacyconnector/v1_12_2/net/minecraft/util/Rotation;", settings.getRotation());
        return state;
    }

    private static IBlockState transform(IBlockState state, String name, String argDesc, Object arg) {
        try {
            // a plain virtual call: it reaches a mod block's own override and the shim's (BlockStairs turns its facing); the synthesized
            // dispatcher skips the shim's classes, so stairs of structures (Atum's pyramid) stayed unturned while their positions turned
            Block block = state.getBlock();
            IBlockState turned = name.equals("withRotation") ? block.withRotation(state, (Rotation) arg)
                    : name.equals("withMirror") ? block.withMirror(state, (Mirror) arg) : null;
            if (turned != null) return turned;
            Object own = org.kylebeep.legacyconnector.core.synth.Synth.dispatch(block, name, "(" + STATE + argDesc + ")" + STATE, new Object[] {state, arg});
            if (own instanceof IBlockState s) return s;
        } catch (Throwable e) {
            // unchanged
        }
        return state;
    }

    static net.minecraft.world.level.block.Rotation modernRotation(Rotation r) {
        if (r == null) return net.minecraft.world.level.block.Rotation.NONE;
        return switch (r) {
            case CLOCKWISE_90 -> net.minecraft.world.level.block.Rotation.CLOCKWISE_90;
            case CLOCKWISE_180 -> net.minecraft.world.level.block.Rotation.CLOCKWISE_180;
            case COUNTERCLOCKWISE_90 -> net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90;
            default -> net.minecraft.world.level.block.Rotation.NONE;
        };
    }

    static net.minecraft.world.level.block.Mirror modernMirror(Mirror m) {
        if (m == null) return net.minecraft.world.level.block.Mirror.NONE;
        return switch (m) {
            case LEFT_RIGHT -> net.minecraft.world.level.block.Mirror.LEFT_RIGHT;
            case FRONT_BACK -> net.minecraft.world.level.block.Mirror.FRONT_BACK;
            default -> net.minecraft.world.level.block.Mirror.NONE;
        };
    }

    public BlockPos transformedSize(Rotation rotationIn) {
        switch (rotationIn) {
            case COUNTERCLOCKWISE_90:
            case CLOCKWISE_90:
                return new BlockPos(size.getZ(), size.getY(), size.getX());
            default:
                return size;
        }
    }

    private static BlockPos getTransformedPos(BlockPos pos, Mirror mirrorIn, Rotation rotationIn) {
        int i = pos.getX();
        int j = pos.getY();
        int k = pos.getZ();
        boolean flag = true;
        switch (mirrorIn) {
            case LEFT_RIGHT:
                k = -k;
                break;
            case FRONT_BACK:
                i = -i;
                break;
            default:
                flag = false;
        }
        switch (rotationIn) {
            case COUNTERCLOCKWISE_90:
                return new BlockPos(k, j, -i);
            case CLOCKWISE_90:
                return new BlockPos(-k, j, i);
            case CLOCKWISE_180:
                return new BlockPos(-i, j, -k);
            default:
                return flag ? new BlockPos(i, j, k) : pos;
        }
    }

    public BlockPos getZeroPositionWithTransform(BlockPos p_189961_1_, Mirror p_189961_2_, Rotation p_189961_3_) {
        return getZeroPositionWithTransform(p_189961_1_, p_189961_2_, p_189961_3_, getSize().getX(), getSize().getZ());
    }

    public static BlockPos getZeroPositionWithTransform(BlockPos p_191157_0_, Mirror p_191157_1_, Rotation p_191157_2_, int p_191157_3_, int p_191157_4_) {
        --p_191157_3_;
        --p_191157_4_;
        int i = p_191157_1_ == Mirror.FRONT_BACK ? p_191157_3_ : 0;
        int j = p_191157_1_ == Mirror.LEFT_RIGHT ? p_191157_4_ : 0;
        BlockPos blockpos = p_191157_0_;
        switch (p_191157_2_) {
            case COUNTERCLOCKWISE_90:
                blockpos = p_191157_0_.add(j, 0, p_191157_3_ - i);
                break;
            case CLOCKWISE_90:
                blockpos = p_191157_0_.add(p_191157_4_ - j, 0, i);
                break;
            case CLOCKWISE_180:
                blockpos = p_191157_0_.add(p_191157_3_ - i, 0, p_191157_4_ - j);
                break;
            case NONE:
                blockpos = p_191157_0_.add(i, 0, j);
                break;
            default:
        }
        return blockpos;
    }

    // ------------------------------------------------------------------ NBT

    public NBTTagCompound writeToNBT(NBTTagCompound nbt) {
        List<IBlockState> palette = new ArrayList<>();
        NBTTagList blockList = new NBTTagList();
        for (BlockInfo info : blocks) {
            int idx = palette.indexOf(info.blockState);
            if (idx < 0) {
                idx = palette.size();
                palette.add(info.blockState);
            }
            NBTTagCompound b = new NBTTagCompound();
            b.setTag("pos", intList(info.pos.getX(), info.pos.getY(), info.pos.getZ()));
            b.setInteger("state", idx);
            if (info.tileentityData != null) b.setTag("nbt", info.tileentityData);
            blockList.appendTag(b);
        }
        NBTTagList paletteList = new NBTTagList();
        for (IBlockState state : palette) {
            NBTTagCompound s = new NBTTagCompound();
            var name = state == null || state.getBlock() == null ? null : state.getBlock().getRegistryName();
            s.setString("Name", name == null ? "minecraft:air" : name.toString());
            if (state != null && !state.getProperties().isEmpty()) {
                NBTTagCompound props = new NBTTagCompound();
                for (var e : state.getProperties().entrySet()) props.setString(e.getKey().getName(), nameOf(e.getKey(), e.getValue()));
                s.setTag("Properties", props);
            }
            paletteList.appendTag(s);
        }
        nbt.setTag("palette", paletteList);
        nbt.setTag("blocks", blockList);
        NBTTagList entityList = new NBTTagList();
        for (EntityInfo e : entities) {
            NBTTagCompound entry = new NBTTagCompound();
            entry.setTag("pos", doubleList(e.pos.x, e.pos.y, e.pos.z));
            entry.setTag("blockPos", intList(e.blockPos.getX(), e.blockPos.getY(), e.blockPos.getZ()));
            entry.setTag("nbt", e.entityData);
            entityList.appendTag(entry);
        }
        nbt.setTag("entities", entityList);
        nbt.setTag("size", intList(size.getX(), size.getY(), size.getZ()));
        nbt.setString("author", author);
        nbt.setInteger("DataVersion", 1343);
        var fixer = legacyconnector.v1_12_2.net.minecraftforge.common.util.CompoundDataFixer.INSTANCE;
        if (fixer.mcc$active()) fixer.writeVersionData(nbt);
        return nbt;
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String nameOf(IProperty property, Comparable value) {
        return property.getName(value);
    }

    private static NBTTagList intList(int... values) {
        NBTTagList list = new NBTTagList();
        for (int v : values) list.appendTag(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagInt(v));
        return list;
    }

    private static NBTTagList doubleList(double... values) {
        NBTTagList list = new NBTTagList();
        for (double value : values) list.appendTag(new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagDouble(value));
        return list;
    }

    public void read(NBTTagCompound compound) {
        blocks.clear();
        entities.clear();
        NBTTagList sizeList = compound.getTagList("size", 3);
        size = sizeList.tagCount() >= 3 ? new BlockPos(sizeList.mcc$modern().getInt(0), sizeList.mcc$modern().getInt(1), sizeList.mcc$modern().getInt(2)) : BlockPos.ORIGIN;
        author = compound.getString("author");
        NBTTagList palette = compound.getTagList("palette", 10);
        List<IBlockState> legacyStates = new ArrayList<>();
        for (int i = 0; i < palette.tagCount(); i++) legacyStates.add(mcc$state(palette.getCompoundTagAt(i)));
        List<net.minecraft.world.level.block.state.BlockState> modernStates = modernPalette(compound, palette.tagCount());
        for (int i = 0; modernStates != null && i < palette.tagCount(); i++) {
            // an entry an earlier build of the layer wrote names our metadata, which the game's upgrade does not know
            NBTTagCompound entry = palette.getCompoundTagAt(i);
            if (legacyStates.get(i) == null || !entry.hasKey("Properties", 10)) continue;
            IBlockState saved = org.kylebeep.legacyconnector.v1_12_2.bridge.EarlierMeta1122.read(legacyStates.get(i).getBlock(), entry.getCompoundTag("Properties"));
            if (saved != null) modernStates.set(i, org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toModern(saved));
        }
        NBTTagList blockList = compound.getTagList("blocks", 10);
        for (int i = 0; i < blockList.tagCount(); i++) {
            NBTTagCompound b = blockList.getCompoundTagAt(i);
            NBTTagList p = b.getTagList("pos", 3);
            BlockPos pos = new BlockPos(p.mcc$modern().getInt(0), p.mcc$modern().getInt(1), p.mcc$modern().getInt(2));
            int idx = b.getInteger("state");
            IBlockState state = idx >= 0 && idx < legacyStates.size() ? legacyStates.get(idx) : null;
            NBTTagCompound nbt = b.hasKey("nbt") ? b.getCompoundTag("nbt") : null;
            BlockInfo info = new BlockInfo(pos, state, nbt);
            String name = idx >= 0 && idx < palette.tagCount() ? mcc$lower(palette.getCompoundTagAt(idx).getString("Name")) : "";
            if (modernStates != null && idx >= 0 && idx < modernStates.size() && (name.startsWith("minecraft:") || name.indexOf(':') < 0)) {
                info.mcc$modern = modernStates.get(idx);
                // a head, a bed's colour, a banner's, a pot's plant, a note: the tile entity said it, the block is it today
                var told = org.kylebeep.legacyconnector.v1_12_2.bridge.StructurePalette1122.told(palette.getCompoundTagAt(idx).mcc$modern(), nbt == null ? null : nbt.mcc$modern());
                if (told != null) info.mcc$modern = told;
            }
            // a name no block has is air (NBTUtil.readBlockState asks the registry, whose default is air), and air is placed like any block
            if (state == null && info.mcc$modern == null) info.mcc$modern = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            if (state == null) info.blockState = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(info.mcc$modern);
            blocks.add(info);
        }
        mergeDoorHalves();
        NBTTagList entityList = compound.getTagList("entities", 10);
        for (int i = 0; i < entityList.tagCount(); i++) {
            NBTTagCompound entry = entityList.getCompoundTagAt(i);
            NBTTagList pos = entry.getTagList("pos", 6);
            NBTTagList blockPos = entry.getTagList("blockPos", 3);
            if (pos.tagCount() < 3 || blockPos.tagCount() < 3 || !entry.hasKey("nbt", 10)) continue;
            entities.add(new EntityInfo(new Vec3d(pos.getDoubleAt(0), pos.getDoubleAt(1), pos.getDoubleAt(2)),
                    new BlockPos(blockPos.mcc$modern().getInt(0), blockPos.mcc$modern().getInt(1), blockPos.mcc$modern().getInt(2)),
                    entry.getCompoundTag("nbt")));
        }
    }

    /**
     * After reading a file of today's game: the blocks as an old mod knows them, in the order 1.12.2 saved them, which says what a random number of the
     * placement decides. Full blocks came first, then those with a tile entity, then the rest, each by z, y and x. A flower pot had a tile entity then, a bed none.
     * The mansion's leaves were marked as never decaying, and where a marker calls allays today there was air.
     */
    void mcc$asSavedThen(boolean airFirst) {
        blocks.replaceAll(info -> {
            if (info.tileentityData == null || !"Group of Allays".equals(info.tileentityData.getString("metadata"))) return info;
            var air = new BlockInfo(info.pos, info.blockState, null);
            air.mcc$modern = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
            return air;
        });
        Map<BlockInfo, Integer> group = new java.util.IdentityHashMap<>();
        for (BlockInfo info : blocks) {
            info.mcc$modern = org.kylebeep.legacyconnector.core.flatten.OldLeaves.lasting(info.mcc$modern);
            info.blockState = org.kylebeep.legacyconnector.v1_12_2.bridge.StatesBridge1122.toLegacy(info.mcc$modern);
            var today = info.mcc$modern.getBlock();
            boolean tile = info.tileentityData != null && !(today instanceof net.minecraft.world.level.block.BedBlock)
                    || today instanceof net.minecraft.world.level.block.FlowerPotBlock;
            boolean first = info.mcc$modern.isAir() ? airFirst : info.blockState.isFullBlock() || info.blockState.isFullCube();
            group.put(info, tile ? 1 : first ? 0 : 2);
        }
        blocks.sort(java.util.Comparator.<BlockInfo>comparingInt(group::get).thenComparingInt(b -> b.pos.getZ()).thenComparingInt(b -> b.pos.getY())
                .thenComparingInt(b -> b.pos.getX()));
    }

    /** The blocks in the order they are placed. */
    List<BlockInfo> mcc$blocks() {
        return java.util.Collections.unmodifiableList(blocks);
    }

    /**
     * 1.12.2 stores a door's state in two halves of the metadata: the lower block has facing and open, the upper block hinge and powered, and
     * a template (saved from the raw block states) holds each half with the other half's properties at their defaults. A modern door has all
     * four on both halves, so the halves of every vanilla door in the template are combined: facing/open from the lower, hinge/powered from the
     * upper. Without it a building's doors came out half open, with mismatched hinges (#339).
     */
    private void mergeDoorHalves() {
        Map<BlockPos, BlockInfo> at = new HashMap<>();
        for (BlockInfo info : blocks) if (info.mcc$modern != null && info.mcc$modern.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) at.put(info.pos, info);
        for (BlockInfo lower : at.values()) {
            var ls = lower.mcc$modern;
            if (ls.getValue(net.minecraft.world.level.block.DoorBlock.HALF) != net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) continue;
            BlockInfo upper = at.get(lower.pos.up());
            if (upper == null || upper.mcc$modern.getBlock() != ls.getBlock()
                    || upper.mcc$modern.getValue(net.minecraft.world.level.block.DoorBlock.HALF) != net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER) continue;
            var us = upper.mcc$modern;
            var hinge = us.getValue(net.minecraft.world.level.block.DoorBlock.HINGE);
            var powered = us.getValue(net.minecraft.world.level.block.DoorBlock.POWERED);
            lower.mcc$modern = ls.setValue(net.minecraft.world.level.block.DoorBlock.HINGE, hinge).setValue(net.minecraft.world.level.block.DoorBlock.POWERED, powered);
            upper.mcc$modern = us.setValue(net.minecraft.world.level.block.DoorBlock.FACING, ls.getValue(net.minecraft.world.level.block.DoorBlock.FACING))
                    .setValue(net.minecraft.world.level.block.DoorBlock.OPEN, ls.getValue(net.minecraft.world.level.block.DoorBlock.OPEN));
        }
    }

    /** A palette entry as a legacy state: the block by name, with the properties its state container knows. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static IBlockState mcc$state(NBTTagCompound entry) {
        String name = entry.getString("Name");
        if (name.isEmpty()) return null;
        Block block = Block.getBlockFromName(name);
        if (block == null) return null;
        IBlockState state = block.getDefaultState();
        if (state == null || !entry.hasKey("Properties")) return state;
        NBTTagCompound props = entry.getCompoundTag("Properties");
        IBlockState saved = org.kylebeep.legacyconnector.v1_12_2.bridge.EarlierMeta1122.read(block, props);
        if (saved != null) return saved;
        var container = block.getBlockState();
        for (String key : props.getKeySet()) {
            IProperty property = container == null ? null : container.getProperty(key);
            if (property == null) continue;
            com.google.common.base.Optional value = property.parseValue(props.getString(key));
            if (value.isPresent()) {
                try {
                    state = state.withProperty(property, (Comparable) value.get());
                } catch (RuntimeException e) {
                    // keep the state without it
                }
            }
        }
        return state;
    }

    /** 1.12.2's ResourceLocation wrote every name in small letters; the modern one refuses others. */
    private static String mcc$lower(String name) {
        return name.toLowerCase(java.util.Locale.ROOT);
    }

    /**
     * The palette upgraded by the modern data fixer (1.12.2 is data version 1343), or null when that fails; a name that cannot be one is air. Null in it: the
     * fixer knows a block only with its properties ({@code minecraft:planks} alone, which the old game read as the block's default state) and left the old name.
     */
    private static List<net.minecraft.world.level.block.state.BlockState> modernPalette(NBTTagCompound compound, int count) {
        try {
            // the palette alone: the blocks of a big structure need no upgrade here
            var tag = new net.minecraft.nbt.CompoundTag();
            var names = compound.mcc$modern().getList("palette", 10).copy();
            for (int i = 0; i < names.size(); i++) {
                var entry = names.getCompound(i);
                if (entry.contains("Name", 8)) entry.putString("Name", mcc$lower(entry.getString("Name")));
            }
            tag.put("palette", names);
            int version = compound.mcc$modern().contains("DataVersion") ? compound.mcc$modern().getInt("DataVersion") : 1343;
            tag.putInt("DataVersion", version);
            var fixed = org.kylebeep.legacyconnector.core.flatten.FixerGuard.run("a structure of 1.12.2",
                    () -> net.minecraft.util.datafix.DataFixTypes.STRUCTURE.updateToCurrentVersion(net.minecraft.util.datafix.DataFixers.getDataFixer(), tag, version), () -> null);
            if (fixed == null) return null;
            var list = fixed.getList("palette", 10);
            if (list.size() != count) return null;
            List<net.minecraft.world.level.block.state.BlockState> out = new ArrayList<>();
            var blocks = net.minecraft.core.registries.BuiltInRegistries.BLOCK.asLookup();
            for (int i = 0; i < list.size(); i++) {
                var entry = list.getCompound(i);
                var id = net.minecraft.resources.ResourceLocation.tryParse(entry.getString("Name"));
                boolean name = id != null;
                out.add(name && !net.minecraft.core.registries.BuiltInRegistries.BLOCK.containsKey(id) ? null : name ? leaves(net.minecraft.nbt.NbtUtils.readBlockState(blocks, entry), entry) : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            }
            return out;
        } catch (RuntimeException e) {
            return null;
        }
    }

    /** The upgrade leaves 1.12.2's {@code decayable} on a leaf's entry, a property the modern leaf does not have. */
    private static net.minecraft.world.level.block.state.BlockState leaves(net.minecraft.world.level.block.state.BlockState state, net.minecraft.nbt.CompoundTag entry) {
        if ("false".equals(entry.getCompound("Properties").getString("decayable"))) state = org.kylebeep.legacyconnector.core.flatten.OldLeaves.lasting(state);
        return org.kylebeep.legacyconnector.core.flatten.OldLeaves.written(state);
    }

    /** One block of a template. */
    public static class BlockInfo {
        public final BlockPos pos;
        public IBlockState blockState;
        public final NBTTagCompound tileentityData;
        /** The modern state of a vanilla palette entry (keeps the properties legacy vanilla wrappers do not model). */
        public net.minecraft.world.level.block.state.BlockState mcc$modern;

        public BlockInfo(BlockPos posIn, IBlockState stateIn, NBTTagCompound compoundIn) {
            this.pos = posIn;
            this.blockState = stateIn;
            this.tileentityData = compoundIn;
        }
    }

    /** Vanilla's default processor: integrity (random removal) and the replaced block. */
    public static class BlockRotationProcessor implements ITemplateProcessor {
        private final float chance;
        private final Random random;

        public BlockRotationProcessor(BlockPos pos, PlacementSettings settings) {
            this.chance = settings.getIntegrity();
            this.random = settings.getRandom(pos);
        }

        @Override
        public BlockInfo processBlock(World worldIn, BlockPos pos, BlockInfo blockInfoIn) {
            return chance < 1.0F && random.nextFloat() > chance ? null : blockInfoIn;
        }
    }

    /** The name of a template file inside a mod jar ({@code assets/<ns>/structures/<path>.nbt}). */
    static String resourcePath(ResourceLocation id) {
        return "/assets/" + org.kylebeep.legacyconnector.v1_12_2.UnitIds1122.own(id.getNamespace()) + "/structures/" + id.getPath() + ".nbt";
    }

    /** An entity saved in a template: exact position, block position and its NBT. */
    public static class EntityInfo {
        public final legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d pos;
        public final BlockPos blockPos;
        public final NBTTagCompound entityData;

        public EntityInfo(legacyconnector.v1_12_2.net.minecraft.util.math.Vec3d vecIn, BlockPos posIn, NBTTagCompound compoundIn) {
            this.pos = vecIn;
            this.blockPos = posIn;
            this.entityData = compoundIn;
        }
    }
}
