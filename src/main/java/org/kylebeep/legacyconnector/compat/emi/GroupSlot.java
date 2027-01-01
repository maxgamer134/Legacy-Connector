package org.kylebeep.legacyconnector.compat.emi;

import dev.emi.emi.api.render.EmiRender;
import dev.emi.emi.api.render.EmiTooltipComponents;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import org.kylebeep.legacyconnector.compat.nei.NeiBridge;
import org.kylebeep.legacyconnector.compat.nei.RecipeGroupName;

/**
 * The item or the result of a grouped page, looking like EMI's own slot of a tag: the group's mark in the corner, the item changing, and in the
 * tooltip the group's name and all its items. Both slots of a page ask the same {@code shown}, so they always hold the item and the result of one
 * recipe. EMI's own tag slot would show the tag's plain items: a result's added data, and an item the page has no recipe for, need the page's own stacks.
 */
final class GroupSlot extends PageSlot {
    private final List<EmiStack> stacks;
    private final IntSupplier shown;
    private final RecipeGroupName name;

    /** {@code whole}: what EMI takes the stacks for (a tag when it has just these), which a click or key on the slot opens. */
    GroupSlot(EmiIngredient whole, NeiBridge.Recipe recipe, NeiBridge.Slot slot, List<EmiStack> stacks, IntSupplier shown, RecipeGroupName name, int x, int y) {
        super(whole, recipe, slot, x, y);
        this.stacks = stacks;
        this.shown = shown;
        this.name = name;
    }

    @Override
    public void drawStack(GuiGraphics draw, int mouseX, int mouseY, float delta) {
        Bounds b = getBounds();
        int left = b.x() + (b.width() - 16) / 2, top = b.y() + (b.height() - 16) / 2;
        stacks.get(shown.getAsInt()).render(draw, left, top, delta);
        EmiRender.renderTagIcon(getStack(), draw, left, top);
    }

    @Override
    protected net.minecraft.world.item.ItemStack shown() {
        return stacks.get(shown.getAsInt()).getItemStack();
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(int mouseX, int mouseY) {
        List<ClientTooltipComponent> out = new ArrayList<>();
        out.add(EmiTooltipComponents.of(name.title()));
        if (name.whole()) out.add(EmiTooltipComponents.of(Component.literal("#" + name.tag()).withStyle(ChatFormatting.DARK_GRAY)));
        else if (name.part() != null) out.add(EmiTooltipComponents.of(name.part().copy().withStyle(ChatFormatting.DARK_GRAY)));
        if (name.whole()) EmiTooltipComponents.appendModName(out, name.tag().getNamespace());
        out.add(EmiTooltipComponents.getIngredientTooltipComponent(stacks));
        // the stack shown now, with what the recipe added to it, as EMI's lists end
        out.addAll(stacks.get(shown.getAsInt()).getTooltip());
        addSlotTooltip(out);
        return out;
    }
}
