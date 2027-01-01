package org.kylebeep.legacyconnector.compat.emi;

import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.recipe.handler.EmiCraftContext;
import dev.emi.emi.api.recipe.handler.EmiRecipeHandler;
import dev.emi.emi.api.recipe.handler.StandardRecipeHandler;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferError;
import legacyconnector.v1_12_2.mezz.jei.api.recipe.transfer.IRecipeTransferInfo;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.Slot;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Kind;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host.Recipe;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Transfer;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Transfer.Basic;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Transfer.Entry;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Transfer.Handler;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Transfer.Info;
import org.kylebeep.legacyconnector.v1_12_2.gui.LegacyMenu1122;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * EMI's fill button for 1.12.2 containers: slot ranges a plugin registered are filled by EMI itself, a plugin's own handler does its own work
 * and says what is missing.
 */
final class Emi1122Fill implements EmiRecipeHandler<LegacyMenu1122> {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/EMI1122");
    /** The colour EMI marks missing ingredients with. */
    private static final int MISSING = 0x44FF0000;
    /** How long a handler's answer is kept: EMI asks several times a frame. */
    private static final long KEPT_MILLIS = 250;

    private final Emi1122Host host;

    Emi1122Fill(Emi1122Host host) {
        this.host = host;
    }

    // ------------------------------------------------------------------ which registration

    /** The registration for the recipe and the container; null when there is none. */
    private Entry entryOf(EmiRecipe recipe, LegacyMenu1122 menu) {
        if (menu == null || menu.legacy() == null) return null;
        String uid = uidOf(recipe);
        if (uid == null) return null;
        try {
            Entry e = Jei1122Transfer.find(host.transfers(), menu.legacy(), uid);
            return e instanceof Handler && legacyOf(recipe) == null ? null : e;
        } catch (RuntimeException | LinkageError ex) {
            LOG.debug("1.12.2 JEI transfer registration failed: {}", ex.toString());
            return null;
        }
    }

    private EmiRecipe asked;
    private Recipe legacy;

    /** What a plugin's own handler is given: JEI 4's recipe, also for one on a page of EMI's own; null when it cannot be one. */
    private Recipe legacyOf(EmiRecipe recipe) {
        if (recipe instanceof Emi1122Recipe own) return own.recipe;
        if (asked != recipe) {
            String uid = uidOf(recipe);
            legacy = uid == null ? null : host.legacyOf(recipe, uid);
            asked = recipe;
        }
        return legacy;
    }

    private static String uidOf(EmiRecipe recipe) {
        if (recipe instanceof Emi1122Recipe own) return own.recipe.category().uid;
        for (var e : Emi1122Host.vanillaCategories().entrySet()) if (e.getValue() == recipe.getCategory()) return e.getKey();
        return null;
    }

    private static LegacyMenu1122 open() {
        var screen = EmiApi.getHandledScreen();
        return screen != null && screen.getMenu() instanceof LegacyMenu1122 menu ? menu : null;
    }

    @Override
    public boolean supportsRecipe(EmiRecipe recipe) {
        return entryOf(recipe, open()) != null;
    }

    // ------------------------------------------------------------------ slot ranges

    /** The slots of a registration as EMI asks for them. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private record Slots(Entry entry) implements StandardRecipeHandler<LegacyMenu1122> {
        @Override
        public List<Slot> getCraftingSlots(LegacyMenu1122 menu) {
            if (entry instanceof Basic b) return Jei1122Transfer.range(menu, b.recipeStart(), b.recipeCount());
            IRecipeTransferInfo info = ((Info) entry).info();
            return Jei1122Transfer.slots(menu, info.getRecipeSlots(menu.legacy()));
        }

        /** Where the ingredients come from; what already lies in the crafting slots counts, as in EMI's own handlers. */
        @Override
        public List<Slot> getInputSources(LegacyMenu1122 menu) {
            Set<Slot> out = new LinkedHashSet<>(getCraftingSlots(menu));
            if (entry instanceof Basic b) out.addAll(Jei1122Transfer.range(menu, b.inventoryStart(), b.inventoryCount()));
            else out.addAll(Jei1122Transfer.slots(menu, ((IRecipeTransferInfo) ((Info) entry).info()).getInventorySlots(menu.legacy())));
            return List.copyOf(out);
        }

        @Override
        public boolean supportsRecipe(EmiRecipe recipe) {
            return true;
        }

        boolean canHandle(LegacyMenu1122 menu) {
            return !(entry instanceof Info i) || ((IRecipeTransferInfo) i.info()).canHandle(menu.legacy());
        }
    }

    /** A recipe with its item inputs slot by slot, empty ones included: EMI puts input {@code i} into crafting slot {@code i}, as JEI 4 did. */
    private record Filling(EmiRecipe of, List<EmiIngredient> inputs) implements EmiRecipe {
        @Override public EmiRecipeCategory getCategory() { return of.getCategory(); }
        @Override public ResourceLocation getId() { return of.getId(); }
        @Override public List<EmiIngredient> getInputs() { return inputs; }
        @Override public List<EmiStack> getOutputs() { return of.getOutputs(); }
        @Override public int getDisplayWidth() { return of.getDisplayWidth(); }
        @Override public int getDisplayHeight() { return of.getDisplayHeight(); }
        @Override public void addWidgets(WidgetHolder widgets) { of.addWidgets(widgets); }
    }

    private static EmiRecipe filling(EmiRecipe recipe) {
        if (!(recipe instanceof Emi1122Recipe own)) return recipe;
        if (own.filling == null) {
            List<EmiIngredient> in = new ArrayList<>();
            for (var p : own.recipe.category().layoutOf(own.recipe, null).placed()) {
                if (p.input && p.kind == Kind.ITEM) in.add(p.stacks.isEmpty() ? EmiStack.EMPTY : EmiIngredient.of(Emi1122Stacks.of(p.stacks)));
            }
            own.filling = new Filling(own, in);
        }
        return own.filling;
    }

    @Override
    public EmiPlayerInventory getInventory(AbstractContainerScreen<LegacyMenu1122> screen) {
        LegacyMenu1122 menu = screen.getMenu();
        Set<Slot> from = new LinkedHashSet<>();
        for (Entry e : host.transfers()) {
            try {
                if (!(e instanceof Handler) && Jei1122Transfer.accepts(e, menu.legacy())) from.addAll(new Slots(e).getInputSources(menu));
            } catch (RuntimeException | LinkageError ex) {
                LOG.debug("1.12.2 JEI transfer slots failed: {}", ex.toString());
            }
        }
        var player = Minecraft.getInstance().player;
        for (Slot s : menu.slots) if (player != null && s.container == player.getInventory()) from.add(s);
        return new EmiPlayerInventory(from.stream().map(s -> EmiStack.of(s.getItem())).toList());
    }

    private static EmiPlayerInventory inventory(Slots slots, LegacyMenu1122 menu) {
        return new EmiPlayerInventory(slots.getInputSources(menu).stream().map(s -> EmiStack.of(s.getItem())).toList());
    }

    // ------------------------------------------------------------------ a plugin's own handler

    private EmiRecipe answeredFor;
    private long answeredAt;
    private IRecipeTransferError answer;

    /** What the plugin's handler says when it is only asked. */
    private IRecipeTransferError ask(Handler h, EmiRecipe recipe, LegacyMenu1122 menu) {
        long now = System.currentTimeMillis();
        if (answeredFor != recipe || now - answeredAt > KEPT_MILLIS) {
            answer = run(h, recipe, menu, false, false);
            answeredFor = recipe;
            answeredAt = now;
        }
        return answer;
    }

    private IRecipeTransferError run(Handler h, EmiRecipe recipe, LegacyMenu1122 menu, boolean max, boolean move) {
        try {
            return Jei1122Transfer.run(h.handler(), menu, legacyOf(recipe), Minecraft.getInstance().player, max, move);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("1.12.2 JEI transfer of {} failed: {}", h.uid(), e.toString());
            return new Jei1122Transfer.Error(IRecipeTransferError.Type.INTERNAL, null, List.of());
        }
    }

    /** JEI 4 left the button on for an error that only tells something. */
    private static boolean allows(IRecipeTransferError error) {
        return error == null || error.getType() == IRecipeTransferError.Type.COSMETIC;
    }

    // ------------------------------------------------------------------ EMI's questions

    @Override
    public boolean canCraft(EmiRecipe recipe, EmiCraftContext<LegacyMenu1122> context) {
        LegacyMenu1122 menu = context.getScreenHandler();
        Entry entry = entryOf(recipe, menu);
        try {
            if (entry instanceof Handler h) return allows(ask(h, recipe, menu));
            if (entry == null) return false;
            Slots slots = new Slots(entry);
            EmiRecipe filling = filling(recipe);
            return slots.canHandle(menu) && filling.getInputs().size() <= slots.getCraftingSlots(menu).size() && inventory(slots, menu).canCraft(filling);
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("1.12.2 JEI transfer of {} failed: {}", entry.uid(), e.toString());
            return false;
        }
    }

    @Override
    public boolean craft(EmiRecipe recipe, EmiCraftContext<LegacyMenu1122> context) {
        LegacyMenu1122 menu = context.getScreenHandler();
        Entry entry = entryOf(recipe, menu);
        if (entry == null) return false;
        if (entry instanceof Handler h) {
            answeredFor = null;
            boolean moved = allows(run(h, recipe, menu, context.getAmount() > 1, true));
            if (moved) Minecraft.getInstance().setScreen(context.getScreen());
            return moved;
        }
        Slots slots = new Slots(entry);
        return slots.craft(filling(recipe), new EmiCraftContext<>(context.getScreen(), inventory(slots, menu), context.getType(), context.getDestination(), context.getAmount()));
    }

    @Override
    public List<ClientTooltipComponent> getTooltip(EmiRecipe recipe, EmiCraftContext<LegacyMenu1122> context) {
        if (entryOf(recipe, context.getScreenHandler()) instanceof Handler h) {
            var error = ask(h, recipe, context.getScreenHandler());
            String text = error == null ? "" : Jei1122Transfer.message(error);
            List<ClientTooltipComponent> out = new ArrayList<>();
            if (!text.isBlank()) for (String line : text.split("\n")) out.add(ClientTooltipComponent.create(Component.literal(line).getVisualOrderText()));
            if (!out.isEmpty() || allows(error)) return out;
        }
        return EmiRecipeHandler.super.getTooltip(recipe, context);
    }

    /** Marks what is missing, while the button is pointed at. */
    @Override
    public void render(EmiRecipe recipe, EmiCraftContext<LegacyMenu1122> context, List<Widget> widgets, GuiGraphics graphics) {
        LegacyMenu1122 menu = context.getScreenHandler();
        Entry entry = entryOf(recipe, menu);
        if (entry == null) return;
        List<Emi1122Slot> items = new ArrayList<>();
        for (Widget w : widgets) if (w instanceof Emi1122Slot s && s.isItem()) items.add(s);
        if (entry instanceof Handler h) {
            var missing = ask(h, recipe, menu) instanceof Jei1122Transfer.Error e ? e.slots() : List.<Integer>of();
            for (Emi1122Slot s : items) if (missing.contains(s.index())) mark(s.getBounds(), graphics);
            if (recipe instanceof Emi1122Recipe || recipe.getCategory() != dev.emi.emi.api.recipe.VanillaEmiRecipeCategories.CRAFTING) return;
            int number = 0; // the grid comes first on EMI's page; JEI 4 counted it from one
            for (Widget w : widgets) if (w instanceof dev.emi.emi.api.widget.SlotWidget s && ++number <= 9 && missing.contains(number)) mark(s.getBounds(), graphics);
            return;
        }
        var inventory = inventory(new Slots(entry), menu);
        EmiRecipe filling = filling(recipe);
        if (!(recipe instanceof Emi1122Recipe)) {
            StandardRecipeHandler.renderMissing(recipe, inventory, widgets, graphics);
            return;
        }
        List<Boolean> there = inventory.getCraftAvailability(filling);
        items.removeIf(s -> !s.isInput());
        for (int i = 0; i < items.size() && i < there.size(); i++) {
            if (!there.get(i) && !filling.getInputs().get(i).isEmpty()) mark(items.get(i).getBounds(), graphics);
        }
    }

    private static void mark(Bounds b, GuiGraphics graphics) {
        graphics.fill(b.x(), b.y(), b.x() + b.width(), b.y() + b.height(), MISSING);
    }
}
