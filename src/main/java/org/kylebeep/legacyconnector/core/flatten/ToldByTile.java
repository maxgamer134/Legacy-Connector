package org.kylebeep.legacyconnector.core.flatten;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.AbstractSkullBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.WallSkullBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Up to 1.12 one block was every head, every bed and every filled flower pot, and its tile entity said which. Today each is a block of its own: what
 * old code tells the tile entity changes the block.
 */
public final class ToldByTile {
    /** By the old numbers of the kinds: on the floor, on a wall. */
    private static final Block[][] HEADS = {{Blocks.SKELETON_SKULL, Blocks.SKELETON_WALL_SKULL}, {Blocks.WITHER_SKELETON_SKULL, Blocks.WITHER_SKELETON_WALL_SKULL},
            {Blocks.ZOMBIE_HEAD, Blocks.ZOMBIE_WALL_HEAD}, {Blocks.PLAYER_HEAD, Blocks.PLAYER_WALL_HEAD}, {Blocks.CREEPER_HEAD, Blocks.CREEPER_WALL_HEAD},
            {Blocks.DRAGON_HEAD, Blocks.DRAGON_WALL_HEAD}, {Blocks.PIGLIN_HEAD, Blocks.PIGLIN_WALL_HEAD}}; // the last ones came later: 1.12 ends with 5, 1.7.10 with 4

    private ToldByTile() {}

    /** An old tile entity that says which block of today stands there. One that waits for its block (past the land being generated) is in no world yet. */
    public interface OfBlock {
        /** Says what the block says: asking for the tile of a block changes nothing. */
        void mcc$from(BlockState state);

        /** The block it names where {@code now} stands, or the same state. */
        BlockState mcc$told(BlockState now);
    }

    /**
     * What stands after old code wrote {@code then} over the same old block without taking its tile entity away: 1.7.10's setBlockMetadataWithNotify (a pot
     * gets its plant first and the plant's damage as metadata next), 1.12.2's setBlockState with the same block. What the tile said stays.
     */
    public static BlockState stays(BlockState before, BlockState then) {
        if (before.getBlock() instanceof FlowerPotBlock a && then.getBlock() instanceof FlowerPotBlock b) return a.getEmptyPot() == b.getEmptyPot() ? before : then;
        if (before.getBlock() instanceof net.minecraft.world.level.block.NoteBlock && then.getBlock() == before.getBlock()) return before;
        if (before.getBlock() instanceof BedBlock bed && then.getBlock() instanceof BedBlock) return bed(then, bed.getColor().getId());
        Block stand = VanillaFlattening.standIn(before.getBlock());
        if (stand != null && then.is(stand)) {
            // the block that reads as the one written: what stands there is that already. A pumpkin without a face has none to turn either
            if (VanillaFlattening.legacyKey(before) == VanillaFlattening.legacyKey(then)) return before;
            BlockState same = before.getBlock().withPropertiesOf(then);
            return before.is(Blocks.PUMPKIN) || VanillaFlattening.legacyKey(same) == VanillaFlattening.legacyKey(then) ? same : then;
        }
        int kind = headKind(before);
        return kind < 0 || headKind(then) < 0 ? then : head(then, kind, before.hasProperty(SkullBlock.ROTATION) ? before.getValue(SkullBlock.ROTATION) : 0);
    }

    /** The old number of a head's kind, -1 for what is no head of the game's. */
    public static int headKind(BlockState state) {
        for (int kind = 0; kind < HEADS.length; kind++) if (state.is(HEADS[kind][0]) || state.is(HEADS[kind][1])) return kind;
        return -1;
    }

    /** Whether the block keeps what an old tile entity held with no block entity of its own today: a flower pot, a note block. */
    public static boolean alone(BlockState state) {
        return state.getBlock() instanceof FlowerPotBlock || state.getBlock() instanceof net.minecraft.world.level.block.NoteBlock;
    }

    /** Whether what stands where {@code then} is written may have to stay ({@link #stays}): the old block was, or is today, more than one. */
    public static boolean several(BlockState then) {
        return then.hasBlockEntity() || alone(then) || VanillaFlattening.standsForOthers(then.getBlock());
    }

    /** The note block at that pitch (0 to 24), or the same state when it is none. */
    public static BlockState note(BlockState now, int note) {
        var key = net.minecraft.world.level.block.NoteBlock.NOTE;
        return now.hasProperty(key) ? now.setValue(key, Math.max(0, Math.min(24, note))) : now;
    }

    /** A head of that kind where {@code now} stands: turned that far on the floor, facing as before on a wall. The same state when it is no head, or no such kind. */
    public static BlockState head(BlockState now, int kind, int turn) {
        if (!(now.getBlock() instanceof AbstractSkullBlock) || kind < 0 || kind >= HEADS.length) return now;
        if (now.hasProperty(WallSkullBlock.FACING)) return HEADS[kind][1].defaultBlockState().setValue(WallSkullBlock.FACING, now.getValue(WallSkullBlock.FACING));
        return HEADS[kind][0].defaultBlockState().setValue(SkullBlock.ROTATION, turn & 15);
    }

    /** The bed in that colour (0 white to 15 black), or the same state when it is no bed. */
    public static BlockState bed(BlockState now, int color) {
        if (!(now.getBlock() instanceof BedBlock) || color < 0 || color > 15) return now;
        return BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(DyeColor.byId(color).getName() + "_bed")).withPropertiesOf(now);
    }

    /** The pot with that plant, empty for null or for what no pot holds; the same state when it is no pot. */
    public static BlockState pot(BlockState now, Block plant) {
        if (!(now.getBlock() instanceof FlowerPotBlock pot)) return now;
        FlowerPotBlock empty = pot.getEmptyPot();
        var full = plant == null || plant == Blocks.AIR ? null : empty.getFullPotsView().get(BuiltInRegistries.BLOCK.getKey(plant));
        return full == null || full.get() == Blocks.AIR ? empty.defaultBlockState() : full.get().defaultBlockState();
    }

    /**
     * Puts the block there, telling no neighbour (a bed's other half gets its colour next), and answers its block entity. A chunk that is still generated
     * keeps the block entity of the old block; it is the new one's from then on.
     */
    public static BlockEntity put(LevelAccessor level, BlockPos pos, BlockState then) {
        if (org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(level, pos).getBlockState(pos) != then) org.kylebeep.legacyconnector.core.LateWrites.set(level, pos, then, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        BlockEntity tile = org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(level, pos).getBlockEntity(pos);
        if (tile != null && tile.getBlockState() != then && tile.getType().isValid(then)) tile.setBlockState(then);
        return tile;
    }

    /**
     * What a tile entity without a block entity of its own (a note, a pot's plant) says is written into the block that stands there now, telling no neighbour.
     * A mod's own thread hands it to the server's, in the order it wrote; a chunk that is gone by then is not loaded again, and a server that has stopped
     * writes nothing.
     */
    public static void change(LevelAccessor level, BlockPos pos, java.util.function.UnaryOperator<BlockState> says) {
        if (level == null || pos == null) return;
        LevelAccessor at = org.kylebeep.legacyconnector.core.worldgen.KeptLand.live(level, pos);
        if (at instanceof net.minecraft.server.level.ServerLevel server && !server.getServer().isSameThread()) {
            BlockPos there = pos.immutable();
            // a stopped server runs what it is handed at once, on this very thread
            server.getServer().execute(() -> { if (server.getServer().isSameThread()) write(server, there, says); });
            return;
        }
        write(at, pos, says);
    }

    private static void write(LevelAccessor at, BlockPos pos, java.util.function.UnaryOperator<BlockState> says) {
        BlockState now = org.kylebeep.legacyconnector.core.worldgen.KeptLand.state(at, pos), then = now == null ? null : says.apply(now);
        if (then != now) put(at, pos, then);
    }

    /** Puts the block there that the tile entity names; the block entity that stands there then. */
    public static BlockEntity place(LevelAccessor level, BlockPos pos, OfBlock says) {
        var land = org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(level, pos);
        BlockState now = land.getBlockState(pos), then = says.mcc$told(now);
        return then == now ? land.getBlockEntity(pos) : put(level, pos, then);
    }

    /**
     * Writes a head's kind, turn and owner into the game's one; its block entity from now on, or the same when nothing could be written. A head of another
     * kind keeps what the first one held (its name, its sound); one that is no longer in the world is left alone.
     */
    public static SkullBlockEntity head(LevelAccessor level, SkullBlockEntity skull, int kind, int turn, com.mojang.authlib.GameProfile owner) {
        if (level == null && skull.getLevel() == null && kind == 3 && owner != null) org.kylebeep.legacyconnector.core.PlacedHead.owner(skull, owner); // in no world: for a save
        if (level == null || level.isClientSide()) return skull;
        BlockPos pos = skull.getBlockPos();
        var land = org.kylebeep.legacyconnector.core.worldgen.KeptLand.at(level, pos);
        BlockState now = land.getBlockState(pos);
        if (!(now.getBlock() instanceof AbstractSkullBlock) || skull.isRemoved() && land.getBlockEntity(pos) != skull) return skull;
        BlockState then = head(now, kind, turn);
        var held = then.is(now.getBlock()) ? null : skull.saveWithoutMetadata(level.registryAccess());
        if (!(put(level, pos, then) instanceof SkullBlockEntity head)) return skull;
        if (held != null && head != skull) {
            held.remove("profile");
            head.loadWithComponents(held, level.registryAccess());
        }
        var had = head.getOwnerProfile();
        if (kind == 3 && owner != null && (had == null || !names(had.gameProfile(), owner))) org.kylebeep.legacyconnector.core.PlacedHead.owner(head, owner);
        return head;
    }

    /** Whether {@code owner} says nothing new: the same profile, or the same player without the skin that {@code had} knows. */
    private static boolean names(com.mojang.authlib.GameProfile had, com.mojang.authlib.GameProfile owner) {
        return had == owner || owner.getProperties().isEmpty() && java.util.Objects.equals(had.getId(), owner.getId()) && java.util.Objects.equals(had.getName(), owner.getName());
    }
}
