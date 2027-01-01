package org.kylebeep.legacyconnector.v1_12_2.bridge;

import java.util.ArrayList;
import java.util.Collection;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.properties.IProperty;
import legacyconnector.v1_12_2.net.minecraft.block.properties.PropertyInteger;
import legacyconnector.v1_12_2.net.minecraft.block.state.IBlockState;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;

/**
 * The property {@code meta} that most of the game's blocks had up to 0.6.3, in what mods saved: {@code hay_block[meta=4]} was a hay bale on its side. The blocks
 * have 1.12.2's own properties now. A mod that reads its data asks the block's container for a property by the saved name; for this one name it gets this
 * property, and a state with it is the state of that metadata. No block lists it (but see {@link #keys}) and no state's text has it, so nothing is saved with it again.
 */
public final class EarlierMeta1122 extends PropertyInteger {
    private static final String NAME = "meta";
    private static final EarlierMeta1122 META = new EarlierMeta1122();

    private EarlierMeta1122() {
        super(NAME, 0, 15);
    }

    /** What the container of a block that has no property of that name answers: null, as ever, but for the old name on one of the game's blocks. */
    public static IProperty<?> asked(Block block, String name) {
        return NAME.equals(name) && block != null && block.getRegistryName() != null && "minecraft".equals(block.getRegistryName().getNamespace()) ? META : null;
    }

    /**
     * The properties of a state for a mod that looks each of them up in a saved tag (the loader's {@code SavedStateReaders1122} calls this): this one first, when the
     * block does not have one of that name, so a property the tag has as well wins.
     */
    public static Collection<IProperty<?>> keys(IBlockState state) {
        Collection<IProperty<?>> keys = state.getPropertyKeys();
        if (!(asked(state.getBlock(), NAME) instanceof EarlierMeta1122 meta)) return keys;
        for (IProperty<?> key : keys) if (NAME.equals(key.getName())) return keys;
        var out = new ArrayList<IProperty<?>>(keys.size() + 1);
        out.add(meta);
        out.addAll(keys);
        return out;
    }

    /** The state of that metadata; the default state for a number the block never had. */
    public IBlockState state(Block block, Object meta) {
        try {
            IBlockState state = StatesBridge1122.stateOfMeta(block, (Integer) meta);
            if (state != null) return state;
        } catch (RuntimeException e) {
            // 1.12.2 throws for some numbers as well
        }
        return block.getDefaultState();
    }

    /** The state that saved {@code Properties} mean when they are of that time; null when they are not. */
    public static IBlockState read(Block block, NBTTagCompound properties) {
        String saved = properties.getString(NAME);
        if (saved.isEmpty() || !(block.getBlockState().getProperty(NAME) instanceof EarlierMeta1122 meta)) return null;
        var number = meta.parseValue(saved);
        return number.isPresent() ? meta.state(block, number.get()) : null;
    }
}
