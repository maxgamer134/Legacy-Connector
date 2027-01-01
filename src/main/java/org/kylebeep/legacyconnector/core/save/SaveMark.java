package org.kylebeep.legacyconnector.core.save;

import java.util.Arrays;
import java.util.List;
import java.util.stream.IntStream;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.IntArrayTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * What {@code level.dat} says about the form of the layer's saved data. {@code Number}: the highest number that wrote the world. {@code WrittenBy}: lower
 * numbers that wrote it since, so that parts may be in an older form again. {@code Path}: the steps taken. Neither Minecraft's {@code DataVersion} nor the
 * version of a mod has to do with it.
 *
 * @param damaged there is a mark that cannot be read; {@code number} is 0 then
 * @param writtenBy in rising order
 * @param tag as it was in the file, null without one; never changed
 */
public record SaveMark(boolean damaged, int number, List<Integer> writtenBy, Tag tag) {
    public static final String KEY = "legacyconnector_save";
    /** A mark that could not be read stays in the file under this name. */
    static final String UNREADABLE = KEY + "_unreadable";
    static final String NUMBER = "Number", WRITTEN_BY = "WrittenBy", PATH = "Path";
    /** Steps kept in {@link #PATH}; the oldest go first. */
    static final int KEPT = 64;

    static SaveMark read(CompoundTag root) {
        Tag tag = root.get(KEY);
        if (tag == null) return new SaveMark(false, 0, List.of(), null); // from before the numbers; never taken for a newer one
        SaveMark broken = new SaveMark(true, 0, List.of(), tag);
        if (!(tag instanceof CompoundTag mark) || !(mark.get(NUMBER) instanceof IntTag number) || number.getAsInt() < 0) return broken;
        if (!mark.contains(WRITTEN_BY)) return new SaveMark(false, number.getAsInt(), List.of(), tag);
        if (!(mark.get(WRITTEN_BY) instanceof IntArrayTag by)) return broken;
        for (int n : by.getAsIntArray()) if (n < 0 || n >= number.getAsInt()) return broken;
        return new SaveMark(false, number.getAsInt(), Arrays.stream(by.getAsIntArray()).sorted().distinct().boxed().toList(), tag);
    }

    boolean missing() {
        return tag == null;
    }

    /** The oldest form a part of the data may have. */
    int start() {
        return writtenBy.isEmpty() ? number : Math.min(number, writtenBy.get(0));
    }

    /** The mark of a world whose data is in the form of {@code target} now. */
    CompoundTag raised(int target, List<SaveStep> taken) {
        CompoundTag out = base();
        out.putInt(NUMBER, target);
        out.remove(WRITTEN_BY);
        if (taken.isEmpty()) return out;
        ListTag path = out.get(PATH) instanceof ListTag old && (old.isEmpty() || old.getElementType() == Tag.TAG_COMPOUND) ? old : new ListTag();
        for (SaveStep step : taken) {
            CompoundTag line = new CompoundTag();
            line.putString("Step", step.id());
            line.putInt("From", step.from());
            line.putInt("To", step.to());
            path.add(line);
        }
        while (path.size() > KEPT) path.remove(0);
        out.put(PATH, path);
        return out;
    }

    /** The mark of a newer world that this build writes all the same: the number stays, so that the newer build knows what its data went through. */
    CompoundTag alsoWrittenBy(int number) {
        CompoundTag out = base();
        out.putIntArray(WRITTEN_BY, IntStream.concat(writtenBy.stream().mapToInt(Integer::intValue), IntStream.of(number)).sorted().distinct().toArray());
        return out;
    }

    /** With what a later build may have written beside the parts known here. */
    private CompoundTag base() {
        return damaged || tag == null ? new CompoundTag() : ((CompoundTag) tag).copy();
    }

    static CompoundTag of(int number) {
        CompoundTag out = new CompoundTag();
        out.putInt(NUMBER, number);
        return out;
    }

    /** Says that nobody could tell the number: read as {@link #damaged}. */
    static CompoundTag unknown() {
        return new CompoundTag();
    }
}
