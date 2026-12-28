package org.kylebeep.legacyconnector.v1_19_2.migrate;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import vazkii.patchouli.api.BookDrawScreenEvent;
import vazkii.patchouli.api.IComponentRenderContext;
import vazkii.patchouli.api.PatchouliAPI;
import vazkii.patchouli.api.TriPredicate;

/** Patchouli's API of 1.16.5 to 1.19.2 against the installed 1.21.1 build (rows: {@code lib-*.tsv} of those stages). */
public final class Patchouli1192 {
    private Patchouli1192() {
    }

    public static void renderItemStack(IComponentRenderContext context, PoseStack pose, int x, int y, int mouseX, int mouseY, ItemStack stack) {
        context.renderItemStack(Gui1192.graphics(pose), x, y, mouseX, mouseY, stack);
    }

    public static void renderIngredient(IComponentRenderContext context, PoseStack pose, int x, int y, int mouseX, int mouseY, Ingredient ingredient) {
        context.renderIngredient(Gui1192.graphics(pose), x, y, mouseX, mouseY, ingredient);
    }

    public static PoseStack getPoseStack(BookDrawScreenEvent event) {
        return Gui1192.pose(event.getGraphics());
    }

    /** {@code IStateMatcher.getDisplayedState(int)}: the tick count, a long since 1.18. */
    public static int ticks(long ticks) {
        return (int) ticks;
    }

    /** {@code IStateMatcher.getStatePredicate()}, a Forge type in 1.16.5. */
    public static TriPredicate<BlockGetter, BlockPos, BlockState> statePredicate(
            net.neoforged.neoforge.common.util.TriPredicate<BlockGetter, BlockPos, BlockState> old) {
        return old == null ? null : old::test;
    }

    /** {@code PatchouliAPI.instance}. */
    public static PatchouliAPI.IPatchouliAPI api() {
        return PatchouliAPI.get();
    }

    /** {@code reloadBookContents()}: gone from the API in 1.17, the books' own registry still does it (client only, as the old method). */
    public static void reloadBookContents(PatchouliAPI.IPatchouliAPI api) {
        if (!net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()) return;
        try {
            Class<?> books = Class.forName("vazkii.patchouli.client.book.ClientBookRegistry", true, api.getClass().getClassLoader());
            books.getMethod("reload").invoke(books.getField("INSTANCE").get(null));
        } catch (ReflectiveOperationException e) {
            com.mojang.logging.LogUtils.getLogger().warn("Legacy Connector: Patchouli's books could not be read again", e);
        }
    }
}
