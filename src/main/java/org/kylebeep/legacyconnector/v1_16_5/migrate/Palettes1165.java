package org.kylebeep.legacyconnector.v1_16_5.migrate;

import java.util.Map;
import java.util.function.Function;
import net.minecraft.core.IdMapper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.chunk.HashMapPalette;

/**
 * 1.16's {@code HashMapPalette} kept the functions that turn its values into NBT and back ({@code new HashMapPalette(registry, bits, resize, reader,
 * writer)}) and read and wrote itself as a list of compounds ({@code read(ListTag)}, {@code write(ListTag)}); 1.18 dropped both (chunk sections are
 * codecs). Mods used it to save their own block grids (Create's contraptions, map mods' caches). 1.21.1's palette does the indexing; the functions
 * are kept beside it here.
 */
public final class Palettes1165 {
    private Palettes1165() {
    }

    private record Codecs(Function<CompoundTag, ?> reader, Function<Object, CompoundTag> writer) {
    }

    private static final Map<HashMapPalette<?>, Codecs> CODECS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());

    /** 1.21.1's {@code HashMapPalette(registry, bits, resize)}; the resize callback's type is package-private, so the constructor is found by handle. */
    private static final java.lang.invoke.MethodHandle NEW;

    static {
        try {
            Class<?> resize = Class.forName("net.minecraft.world.level.chunk.PaletteResize");
            NEW = java.lang.invoke.MethodHandles.privateLookupIn(HashMapPalette.class, java.lang.invoke.MethodHandles.lookup()).findConstructor(HashMapPalette.class,
                    java.lang.invoke.MethodType.methodType(void.class, net.minecraft.core.IdMap.class, int.class, resize));
        } catch (ReflectiveOperationException e) {
            throw new ExceptionInInitializerError(e);
        }
    }

    /** {@code new HashMapPalette(registry, bits, resize, reader, writer)} (the resize callback as Object: its 1.21.1 type is package-private). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static HashMapPalette<?> hashMapPalette(IdMapper registry, int bits, Object resize, Function reader, Function writer) {
        HashMapPalette<?> palette;
        try {
            palette = (HashMapPalette<?>) NEW.invoke(registry, bits, resize);
        } catch (Throwable t) {
            throw t instanceof RuntimeException r ? r : new IllegalStateException(t);
        }
        CODECS.put(palette, new Codecs(reader, writer));
        return palette;
    }

    /** {@code palette.read(list)}: the list's values, in its order, become the palette's ids 0, 1, ... (1.16 added each one). */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public static void read(HashMapPalette palette, ListTag list) {
        Codecs codecs = CODECS.get(palette);
        if (codecs == null) throw new IllegalStateException("Legacy Connector: read(ListTag) of a palette made without its NBT functions");
        for (int i = 0; i < list.size(); i++) palette.idFor(codecs.reader().apply(list.getCompoundOrEmpty(i)));
    }

    /** {@code palette.write(list)}: each value, in id order, as the compound its writer makes. */
    public static void write(HashMapPalette<?> palette, ListTag list) {
        Codecs codecs = CODECS.get(palette);
        if (codecs == null) throw new IllegalStateException("Legacy Connector: write(ListTag) of a palette made without its NBT functions");
        for (int i = 0; i < palette.getSize(); i++) {
            Tag tag = codecs.writer().apply(palette.valueFor(i));
            list.add(tag);
        }
    }

    /**
     * {@code palette.read(list)} called through 1.16's palette interface: a hash palette made with its NBT functions reads as above. 1.16's other
     * palettes (linear, the registry's) were never read from a list by mods; such a call leaves the palette as it is.
     */
    @SuppressWarnings("rawtypes")
    public static void readPalette(net.minecraft.world.level.chunk.Palette palette, ListTag list) {
        if (palette instanceof HashMapPalette hash && CODECS.containsKey(hash)) {
            read(hash, list);
            return;
        }
        if (!otherPaletteNoted) {
            otherPaletteNoted = true;
            org.slf4j.LoggerFactory.getLogger(Palettes1165.class).warn("A 1.16 mod read a palette list into a {}; left unchanged",
                    palette == null ? "null palette" : palette.getClass().getSimpleName());
        }
    }

    private static volatile boolean otherPaletteNoted;

    /**
     * 1.16's {@code container.read(paletteList, longs)} (a section's block states from chunk NBT, as a map mod reads region files): 1.16 stored the states
     * used as compounds and the blocks as indexes into that list, packed in {@code max(4, ceillog2(size))} bits per block without spanning longs. That is
     * exactly the {@code {palette, data}} form 1.21.1's section codec reads, so the codec decodes it and the container takes its 4096 states.
     */
    @SuppressWarnings("unchecked")
    public static void readContainer(net.minecraft.world.level.chunk.PalettedContainer<?> container, ListTag palette, long[] data) {
        CompoundTag tag = new CompoundTag();
        tag.put("palette", palette);
        if (data != null) tag.putLongArray("data", data);
        var codec = net.minecraft.world.level.chunk.PalettedContainer.codecRW(net.minecraft.world.level.block.Block.BLOCK_STATE_REGISTRY,
                net.minecraft.world.level.block.state.BlockState.CODEC, net.minecraft.world.level.chunk.PalettedContainer.Strategy.SECTION_STATES,
                net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
        var decoded = codec.parse(net.minecraft.nbt.NbtOps.INSTANCE, tag).getOrThrow(message -> new IllegalArgumentException(
                "Legacy Connector: a 1.16 block palette and data that do not decode: " + message));
        var states = (net.minecraft.world.level.chunk.PalettedContainer<net.minecraft.world.level.block.state.BlockState>) container;
        for (int y = 0; y < 16; y++)
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++) states.getAndSetUnchecked(x, y, z, decoded.get(x, y, z));
    }
}
