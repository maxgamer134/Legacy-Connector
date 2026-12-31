package legacyconnector.v1_12_2.mezz.jei.plugins.vanilla.anvil;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.mezz.jei.api.gui.IGuiIngredient;
import legacyconnector.v1_12_2.mezz.jei.api.ingredients.VanillaTypes;
import legacyconnector.v1_12_2.mezz.jei.util.ErrorUtil;
import legacyconnector.v1_12_2.mezz.jei.util.Log;
import legacyconnector.v1_12_2.net.minecraft.client.Minecraft;
import legacyconnector.v1_12_2.net.minecraft.client.gui.Gui;
import legacyconnector.v1_12_2.net.minecraft.client.resources.I18n;
import legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer;
import legacyconnector.v1_12_2.net.minecraft.inventory.ContainerRepair;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import org.kylebeep.legacyconnector.v1_12_2.bridge.EntityBridge1122;

/** JEI 4's (1.12.2) anvil recipe: shown as a modern anvil recipe when it is added to JEI's anvil category. */
public class AnvilRecipeWrapper implements legacyconnector.v1_12_2.mezz.jei.api.recipe.IRecipeWrapper {
    private final List<List<ItemStack>> inputs;
    private final List<List<ItemStack>> output;

    public AnvilRecipeWrapper(List<ItemStack> leftInput, List<ItemStack> rightInputs, List<ItemStack> outputs) {
        this.inputs = List.of(leftInput, rightInputs);
        this.output = Collections.singletonList(outputs);
    }

    /** The slots of the page shown last; null while the recipe is on a page of the viewer's own, which draws the cost itself. */
    private Map<Integer, ? extends IGuiIngredient<ItemStack>> shown;
    private ItemStack lastLeft, lastRight;
    private int lastCost;

    void mcc$shown(Map<Integer, ? extends IGuiIngredient<ItemStack>> slots) {
        shown = slots;
    }

    /** The levels the two shown stacks cost. */
    @Override
    public void drawInfo(Minecraft minecraft, int recipeWidth, int recipeHeight, int mouseX, int mouseY) {
        var slots = shown;
        if (slots == null) return;
        ItemStack left = slots.get(0).getDisplayedIngredient(), right = slots.get(1).getDisplayedIngredient();
        if (left == null || right == null) return;
        if (lastLeft == null || lastRight == null || !ItemStack.areItemStacksEqual(lastLeft, left) || !ItemStack.areItemStacksEqual(lastRight, right)) {
            lastCost = Client.findLevelsCost(left, right);
            lastLeft = left;
            lastRight = right;
        }
        if (lastCost == 0) return;
        String text = I18n.format("container.repair.cost", lastCost < 0 ? "err" : Integer.toString(lastCost));
        int color = Client.tooDear(lastCost) ? 0xFFFF6060 : 0xFF80FF20, shadow = 0xFF000000 | (color & 0xFCFCFC) >> 2;
        var font = minecraft.fontRenderer;
        int width = font.getStringWidth(text), x = recipeWidth - 2 - width, y = 27;
        if (font.getUnicodeFlag()) {
            Gui.drawRect(x - 2, y - 2, x + width + 2, y + 10, 0xFF000000);
            Gui.drawRect(x - 1, y - 1, x + width + 1, y + 9, 0xFF3B3B3B);
        } else {
            font.drawString(text, x + 1, y, shadow);
            font.drawString(text, x, y + 1, shadow);
            font.drawString(text, x + 1, y + 1, shadow);
        }
        font.drawString(text, x, y, color);
    }

    /** Apart, so that a server which makes or reads a recipe never loads the client's player. */
    @net.neoforged.api.distmarker.OnlyIn(net.neoforged.api.distmarker.Dist.CLIENT)
    private static final class Client {
        static boolean tooDear(int cost) {
            var player = net.minecraft.client.Minecraft.getInstance().player;
            return player != null && (cost >= 40 || cost > player.experienceLevel) && !player.getAbilities().instabuild;
        }

        /** What an anvil asks for the two; -1 when it cannot be asked. */
        static int findLevelsCost(ItemStack left, ItemStack right) {
            var modern = net.minecraft.client.Minecraft.getInstance().player;
            if (modern == null || !(EntityBridge1122.wrap(modern) instanceof EntityPlayer player)) return -1;
            try {
                var anvil = new ContainerRepair(new InventoryPlayer(player), player.getEntityWorld(), player);
                anvil.inventorySlots.get(0).putStack(left);
                anvil.inventorySlots.get(1).putStack(right);
                return anvil.maximumCost;
            } catch (RuntimeException e) {
                Log.get().error("Could not get anvil level cost for: ({} and {}).", ErrorUtil.getItemStackInfo(left), ErrorUtil.getItemStackInfo(right), e);
                return -1;
            }
        }
    }

    @Override
    public void getIngredients(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredients ingredients) {
        ingredients.setInputLists(VanillaTypes.ITEM, inputs);
        ingredients.setOutputLists(VanillaTypes.ITEM, output);
    }

    public List<ItemStack> mcc$left() {
        return inputs.get(0);
    }

    public List<ItemStack> mcc$right() {
        return inputs.get(1);
    }

    public List<ItemStack> mcc$outputs() {
        return output.get(0);
    }
}
