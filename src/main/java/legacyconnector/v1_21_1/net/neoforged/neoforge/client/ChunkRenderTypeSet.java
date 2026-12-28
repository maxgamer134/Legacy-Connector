package legacyconnector.v1_21_1.net.neoforged.neoforge.client;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.renderer.rendertype.RenderType;

/** The set of block layers a model draws in, as NeoForge had it for Minecraft 1.21.1. */
public class ChunkRenderTypeSet implements Iterable<RenderType> {
    private static final ChunkRenderTypeSet NONE = new ChunkRenderTypeSet(0);
    private static final ChunkRenderTypeSet ALL = new ChunkRenderTypeSet((1 << RenderTypeHelper.LAYERS.size()) - 1);

    private final int bits;

    private ChunkRenderTypeSet(int bits) {
        this.bits = bits;
    }

    private static ChunkRenderTypeSet ofBits(int bits) {
        return bits == 0 ? NONE : bits == ALL.bits ? ALL : new ChunkRenderTypeSet(bits);
    }

    public static ChunkRenderTypeSet none() {
        return NONE;
    }

    public static ChunkRenderTypeSet all() {
        return ALL;
    }

    public static ChunkRenderTypeSet of(RenderType... types) {
        return of(Arrays.asList(types));
    }

    public static ChunkRenderTypeSet of(Collection<RenderType> types) {
        int bits = 0;
        for (RenderType type : types) {
            int index = RenderTypeHelper.LAYERS.indexOf(type);
            if (index < 0) throw new IllegalArgumentException("Not a render type of the world's blocks: " + type);
            bits |= 1 << index;
        }
        return ofBits(bits);
    }

    public static ChunkRenderTypeSet union(ChunkRenderTypeSet... sets) {
        return union((Iterable<ChunkRenderTypeSet>) Arrays.asList(sets));
    }

    public static ChunkRenderTypeSet union(Collection<ChunkRenderTypeSet> sets) {
        return union((Iterable<ChunkRenderTypeSet>) sets);
    }

    public static ChunkRenderTypeSet union(Iterable<ChunkRenderTypeSet> sets) {
        int bits = 0;
        for (ChunkRenderTypeSet set : sets) bits |= set.bits;
        return ofBits(bits);
    }

    public static ChunkRenderTypeSet intersection(ChunkRenderTypeSet... sets) {
        return intersection((Iterable<ChunkRenderTypeSet>) Arrays.asList(sets));
    }

    public static ChunkRenderTypeSet intersection(Collection<ChunkRenderTypeSet> sets) {
        return intersection((Iterable<ChunkRenderTypeSet>) sets);
    }

    public static ChunkRenderTypeSet intersection(Iterable<ChunkRenderTypeSet> sets) {
        int bits = ALL.bits;
        for (ChunkRenderTypeSet set : sets) bits &= set.bits;
        return ofBits(bits);
    }

    public boolean isEmpty() {
        return bits == 0;
    }

    public boolean contains(RenderType type) {
        int index = RenderTypeHelper.LAYERS.indexOf(type);
        return index >= 0 && (bits & 1 << index) != 0;
    }

    @Override
    public Iterator<RenderType> iterator() {
        return asList().iterator();
    }

    public List<RenderType> asList() {
        List<RenderType> list = new ArrayList<>(3);
        for (int i = 0; i < RenderTypeHelper.LAYERS.size(); i++) {
            if ((bits & 1 << i) != 0) list.add(RenderTypeHelper.LAYERS.get(i));
        }
        return List.copyOf(list);
    }
}
