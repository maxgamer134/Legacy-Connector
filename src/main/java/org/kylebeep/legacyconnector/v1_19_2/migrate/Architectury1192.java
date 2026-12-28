package org.kylebeep.legacyconnector.v1_19_2.migrate;

import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

/**
 * Architectury 6 (1.19.2) calls a 1.19.2 mod makes, served by the native Architectury of 1.21.1 (13.x). Architectury renamed {@code Registries} to
 * {@code RegistrarManager} in 1.19.3 with the same members (class rows in {@code forward/1.19.2/lib-classes.tsv}). Its 1.19.2 creative tab factory
 * returned a creative tab of 1.19.2, which 13.x no longer makes; the layer's 1.19.2 tab stands in.
 */
public final class Architectury1192 {
    private Architectury1192() {}

    /**
     * {@code CreativeTabRegistry.create(Identifier, Supplier<ItemStack>)}: on Forge, Architectury 6 made
     * {@code new CreativeModeTab("<namespace>.<path>")} with the supplier as its icon. This makes the same tab.
     */
    public static LegacyCreativeModeTab1192 createTab(Identifier id, Supplier<ItemStack> icon) {
        return new LegacyCreativeModeTab1192(String.format("%s.%s", id.getNamespace(), id.getPath())) {
            @Override
            public ItemStack makeIcon() {
                return icon.get();
            }
        };
    }
}
