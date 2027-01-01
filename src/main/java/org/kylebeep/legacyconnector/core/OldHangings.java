package org.kylebeep.legacyconnector.core;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.decoration.Painting;

/**
 * Item frames and paintings in a save. 1.7.10 wrote the block behind ({@code TileX}...) and the side as {@code Direction} and {@code Dir}, and turned the item
 * in quarters; 1.12.2 wrote the block it is in and the side as {@code Facing}, numbered as the four horizontal ones. Today's frame numbers {@code Facing} as all
 * six sides, and a painting says {@code facing}. A frame of today always says whether it is {@code Fixed}, which none did before.
 */
public final class OldHangings {
    /** Beside the old keys: the side and the turn the old version has no word for. With the turn there, {@code ItemRotation} counts quarters in any save. */
    private static final String SIDE = "LegacyConnectorSide", TURN = "LegacyConnectorTurn";

    private OldHangings() {}

    /** What today's save says: the block the old version would name, and the side. */
    public record Today(BlockPos tile, Direction side) {
        /** The side as the old version knows it; on the floor or the ceiling it knew none. */
        public Direction horizontal() {
            return side.getAxis().isHorizontal() ? side : Direction.SOUTH;
        }
    }

    /** {@code tag} when today's game saved it, else null. {@code behind}: the old version names the block it hangs on. */
    public static Today today(CompoundTag tag, boolean behind) {
        if (!isToday(tag)) return null;
        Direction side = frame(tag) ? Direction.from3DDataValue(tag.getInt("Facing")) : Direction.from2DDataValue(tag.getInt("facing"));
        BlockPos at = tile(tag);
        return new Today(behind ? at.relative(side.getOpposite()) : at, side);
    }

    private static boolean frame(CompoundTag tag) {
        return tag.contains("Fixed", Tag.TAG_ANY_NUMERIC) && tag.contains("Facing", Tag.TAG_ANY_NUMERIC);
    }

    private static boolean isToday(CompoundTag tag) {
        return frame(tag) || tag.contains("facing", Tag.TAG_ANY_NUMERIC);
    }

    private static BlockPos tile(CompoundTag tag) {
        return new BlockPos(tag.getInt("TileX"), tag.getInt("TileY"), tag.getInt("TileZ"));
    }

    /** The floor or the ceiling, when it is there; else null. */
    public static Direction flat(CompoundTag tag) {
        Direction side = frame(tag) ? Direction.from3DDataValue(tag.getInt("Facing")) : tag.contains(SIDE, Tag.TAG_ANY_NUMERIC) ? Direction.from3DDataValue(tag.getInt(SIDE)) : null;
        return side != null && side.getAxis().isVertical() ? side : null;
    }

    public static void saveFlat(CompoundTag tag, Direction flat) {
        tag.putByte(SIDE, (byte) flat.get3DDataValue());
    }

    /** The item's turn in eighths, or -1 when only quarters are known. */
    public static int eighths(CompoundTag tag) {
        if (!quarters(tag)) return frame(tag) ? tag.getInt("ItemRotation") & 7 : -1;
        int quarters = tag.getInt("ItemRotation") & 3, turn = tag.getInt(TURN) & 7;
        return turn >> 1 == quarters ? turn : quarters * 2; // a mod turned it
    }

    /** Whether {@code ItemRotation} counts quarters beside today's keys: written for a mod of 1.7.10, which up to 0.6.3 got its {@code Direction} without the exact turn. */
    private static boolean quarters(CompoundTag tag) {
        return tag.contains(TURN, Tag.TAG_ANY_NUMERIC) || frame(tag) && tag.contains("Direction", Tag.TAG_ANY_NUMERIC);
    }

    public static void saveEighths(CompoundTag tag, int eighths) {
        tag.putByte(TURN, (byte) eighths);
    }

    /** The data as the present game reads it: the tag itself for anything else and when it is today's. */
    public static CompoundTag present(Entity entity, CompoundTag tag) {
        boolean frame = entity instanceof ItemFrame;
        if (!frame && !(entity instanceof Painting)) return tag;
        if (isToday(tag)) {
            if (!frame || !quarters(tag)) return tag;
            CompoundTag out = tag.copy();
            out.putByte("ItemRotation", (byte) eighths(tag));
            out.remove(TURN);
            return out;
        }
        boolean behind = tag.contains("Direction", Tag.TAG_ANY_NUMERIC) || tag.contains("Dir", Tag.TAG_ANY_NUMERIC);
        if (!behind && !tag.contains("Facing", Tag.TAG_ANY_NUMERIC)) return tag;
        int number = tag.getInt("Facing");
        if (tag.contains("Direction", Tag.TAG_ANY_NUMERIC)) number = tag.getInt("Direction");
        else if (behind) number = (tag.getInt("Dir") & 1) == 0 ? tag.getInt("Dir") ^ 2 : tag.getInt("Dir");
        Direction flat = frame ? flat(tag) : null;
        Direction side = flat != null ? flat : Direction.from2DDataValue(number);
        CompoundTag out = new CompoundTag();
        for (String key : tag.getAllKeys()) out.put(key, tag.get(key));
        if (frame) out.putByte("Facing", (byte) side.get3DDataValue());
        else out.putByte("facing", (byte) side.get2DDataValue());
        if (tag.contains("TileX", Tag.TAG_ANY_NUMERIC)) {
            BlockPos at = behind ? tile(tag).relative(side) : tile(tag);
            out.putInt("TileX", at.getX());
            out.putInt("TileY", at.getY());
            out.putInt("TileZ", at.getZ());
            // the old versions went by the block alone; today's refuses one far from its position
            ListTag pos = tag.getList("Pos", Tag.TAG_DOUBLE);
            if (pos.size() != 3 || !BlockPos.containing(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2)).closerThan(at, 15.0D)) {
                ListTag near = new ListTag();
                near.add(DoubleTag.valueOf(at.getX() + 0.5D));
                near.add(DoubleTag.valueOf(at.getY() + 0.5D));
                near.add(DoubleTag.valueOf(at.getZ() + 0.5D));
                out.put("Pos", near);
            }
        }
        if (frame && behind && tag.contains("ItemRotation", Tag.TAG_ANY_NUMERIC)) {
            int eighths = eighths(tag);
            out.putByte("ItemRotation", (byte) (eighths >= 0 ? eighths : (tag.getInt("ItemRotation") & 3) * 2));
        }
        return out;
    }
}
