package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.datafixers.util.Pair;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.VarHandle;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.gui.screens.inventory.LoomScreen;
import net.minecraft.core.Holder;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import org.kylebeep.legacyconnector.util.Declared;

/**
 * 1.19-1.20.4's {@code LoomScreen.resultBannerPatterns}: the result's layers as {@code Pair<Holder<BannerPattern>, DyeColor>}, the base layer first (in
 * the result item's colour), as {@code BannerBlockEntity.createPatterns} built them; 1.21.1 keeps the result's {@code BannerPatternLayers} without the
 * base. A mixin's shadow of it (Supplementaries draws the loom preview of a flag from it) reads this list; null when the loom has no result, as before.
 */
public final class LegacyLoomScreen1201 {
    private LegacyLoomScreen1201() {}

    private static final VarHandle RESULT = handle();

    private static VarHandle handle() {
        try {
            return MethodHandles.privateLookupIn(LoomScreen.class, MethodHandles.lookup()).findVarHandle(LoomScreen.class, "resultBannerPatterns", BannerPatternLayers.class);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    public static List<Pair<Holder<BannerPattern>, DyeColor>> resultBannerPatterns(LoomScreen screen) {
        if (screen == null || RESULT == null || !(RESULT.get(screen) instanceof BannerPatternLayers layers)) return null;
        List<Pair<Holder<BannerPattern>, DyeColor>> out = new ArrayList<>(Round9Compat.createPatterns(baseColor(screen.getMenu().getResultSlot().getItem()), null));
        for (BannerPatternLayers.Layer layer : layers.layers()) out.add(Pair.of(layer.pattern(), layer.color()));
        return out;
    }

    /** The result's base colour: a banner's own, else a {@code getColor()} the item answers with a dye colour (a mod's banner-like item), else white. */
    private static DyeColor baseColor(ItemStack stack) {
        if (stack.getItem() instanceof BannerItem banner) return banner.getColor();
        try {
            if (Declared.publicMethod(stack.getItem().getClass(), "getColor").invoke(stack.getItem()) instanceof DyeColor color) return color;
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {
            // no colour method: white, the banner default
        }
        return DyeColor.WHITE;
    }
}
