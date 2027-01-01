package org.kylebeep.legacyconnector.compat.multipart;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Predicate;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.init.Blocks;

/**
 * Microblocks of Forge Multipart (1.12.2) in worlds and item stacks that an earlier build of the layer saved. The mod names a material by the text of its block
 * state. Up to 0.6.3 most of the game's blocks had one property of ours, the metadata, so a cover of glass was saved as {@code minecraft:glass[meta=0]} and a hay
 * bale on its side as {@code minecraft:hay_block[meta=4]}; today they have the properties 1.12.2 gave them. The mod's own list of renamed materials, which it asks
 * first wherever it looks for a name, reads the old names on: each becomes the name of the state the same metadata stands for.
 *
 * <p>A material the mod registers without metadata is the block's default state, which is not always the state of metadata 0: the purpur pillar's lies on its side
 * in 1.12.2. Up to 0.6.3 both had the text {@code [meta=0]}; it means the one the mod has in its list, which is complete here (it takes none after the init step).
 */
public final class MultipartSaves1122 {
    private MultipartSaves1122() {}

    public static void afterPostInit(Class<?> mod) {
        try {
            var loader = mod.getClassLoader();
            var rename = Class.forName("codechicken.microblock.MicroMaterialRegistry", true, loader).getMethod("remapName", String.class, String.class);
            var lookup = rename.getDeclaringClass().getMethod("getMaterial", String.class);
            var key = Class.forName("codechicken.microblock.BlockMicroMaterial", true, loader).getMethod("materialKey", IBlockState.class);
            renames(vanilla(), state -> (String) call(key, state), name -> call(lookup, name) != null, (saved, now) -> call(rename, saved, now));
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/Compat").warn("Microblocks of the game's blocks that an earlier build saved may come back as stone: {}", e.toString());
        }
    }

    private static Object call(java.lang.reflect.Method method, Object... args) {
        try {
            return method.invoke(null, args);
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException(e);
        }
    }

    /** The blocks a mod finds in {@code Blocks}. */
    static List<Block> vanilla() {
        var out = new ArrayList<Block>();
        for (var field : Blocks.class.getFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || !Block.class.isAssignableFrom(field.getType())) continue;
            try {
                if (field.get(null) instanceof Block block && block.getRegistryName() != null) out.add(block);
            } catch (IllegalAccessException e) {
                throw new IllegalStateException(e);
            }
        }
        return out;
    }

    /** {@code key}: the mod's own way to write a state, which puts the value's {@code toString} where the state's text has the property's name for it; {@code known}: a material has that name. */
    static void renames(List<Block> blocks, Function<IBlockState, String> key, Predicate<String> known, BiConsumer<String, String> to) {
        for (Block block : blocks) {
            for (int meta = 0; meta < 16; meta++) {
                IBlockState state;
                try {
                    state = block.getStateFromMeta(meta);
                } catch (RuntimeException e) {
                    state = null; // a number the block never had; 1.12.2 throws for some of them as well
                }
                if (state == null) state = block.getDefaultState();
                String saved = block.getRegistryName() + "[meta=" + meta + "]", now = key.apply(state);
                if (meta == 0 && !known.test(now)) {
                    String whole = key.apply(block.getDefaultState());
                    if (known.test(whole)) now = whole;
                }
                if (!saved.equals(now)) to.accept(saved, now);
            }
        }
    }
}
