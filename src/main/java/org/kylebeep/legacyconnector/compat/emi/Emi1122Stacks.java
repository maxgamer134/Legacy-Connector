package org.kylebeep.legacyconnector.compat.emi;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.emi.emi.api.neoforge.NeoForgeEmiStack;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.material.Fluid;
import net.neoforged.neoforge.fluids.FluidStack;
import org.kylebeep.legacyconnector.compat.jei.Jei1122Host;
import org.kylebeep.legacyconnector.v1_12_2.bridge.FluidBridge1122;
import org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122;

/** EMI's stacks for what 1.12.2 plugins name, and back: items, fluids and the mods' own ingredient types. */
final class Emi1122Stacks {
    private Emi1122Stacks() {}

    /** The mods' own types that are listed, by their class. */
    static final Map<Class<?>, Jei1122Host.OwnType> TYPES = new ConcurrentHashMap<>();

    /** The EMI stack of one of the viewer's stacks ({@link Jei1122Host.Placed#stacks}); empty for what EMI cannot hold. */
    static EmiStack of(Object modern) {
        if (modern instanceof ItemStack s) return EmiStack.of(s);
        if (modern instanceof FluidStack f) return NeoForgeEmiStack.of(f);
        var type = typeOf(modern);
        return type == null ? EmiStack.EMPTY : new Own(type, modern);
    }

    static List<EmiStack> of(List<?> modern) {
        List<EmiStack> out = new ArrayList<>();
        for (Object o : modern) out.add(of(o));
        return out;
    }

    /** The EMI stack of a legacy ingredient; an enchantment stands for its book, as in JEI 4. */
    static EmiStack ofLegacy(Object legacy) {
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.item.ItemStack s) return s.isEmpty() ? EmiStack.EMPTY : of(Stacks1122.toModern(s));
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraftforge.fluids.FluidStack f) {
            var modern = FluidBridge1122.toModern(f);
            return modern == null || modern.isEmpty() ? EmiStack.EMPTY : of(modern);
        }
        if (legacy instanceof legacyconnector.v1_12_2.net.minecraft.enchantment.EnchantmentData data) return of(Jei1122Host.enchantedBook(data));
        return legacy == null ? EmiStack.EMPTY : of(legacy);
    }

    private static Jei1122Host.OwnType typeOf(Object value) {
        if (value == null) return null;
        var type = TYPES.get(value.getClass());
        if (type != null) return type;
        for (var t : TYPES.values()) if (t.cls().isInstance(value)) return t;
        return null;
    }

    /** What EMI holds in the viewer's own terms (item stack, fluid stack, the mod's object), or null. */
    static Object modern(EmiIngredient ingredient) {
        if (ingredient == null || ingredient.isEmpty()) return null;
        EmiStack stack = ingredient.getEmiStacks().get(0);
        if (stack instanceof Own own) return own.value;
        if (stack.getKey() instanceof Fluid fluid) {
            return new FluidStack(fluid.builtInRegistryHolder(), (int) Math.max(1L, Math.min(Integer.MAX_VALUE, stack.getAmount())), stack.getComponentChanges());
        }
        ItemStack item = stack.getItemStack();
        return item.isEmpty() ? null : item;
    }

    /** The slots of an EMI recipe in the viewer's own terms, without the empty ones. */
    static List<List<Object>> slots(List<? extends EmiIngredient> slots) {
        List<List<Object>> out = new ArrayList<>();
        for (var slot : slots) {
            var stacks = slot(slot);
            if (!stacks.isEmpty()) out.add(stacks);
        }
        return out;
    }

    static List<Object> slot(EmiIngredient slot) {
        List<Object> out = new ArrayList<>();
        for (EmiStack s : slot.getEmiStacks()) {
            Object modern = modern(s);
            if (modern != null) out.add(modern);
        }
        return out;
    }

    /** The legacy ingredient of what EMI holds, or null. */
    static Object legacy(EmiIngredient ingredient) {
        Object modern = modern(ingredient);
        return modern == null ? null : Jei1122Host.legacyIngredient(modern);
    }

    /** What two stacks of one ingredient share: EMI's key of a mod's own type. */
    record Key(Class<?> cls, String id) {}

    /** An ingredient of a mod's own type: named, drawn and described by the mod's own helper and renderer. */
    static final class Own extends EmiStack {
        final Jei1122Host.OwnType type;
        final Object value;
        private final Key key;

        @SuppressWarnings("unchecked")
        Own(Jei1122Host.OwnType type, Object value) {
            this.type = type;
            this.value = value;
            this.key = new Key(type.cls(), String.valueOf(type.helper().getUniqueId(value)));
            this.amount = 1;
        }

        @Override
        public EmiStack copy() {
            Own out = new Own(type, value);
            out.setAmount(amount);
            out.setChance(chance);
            out.setRemainder(getRemainder().copy());
            out.comparison = comparison;
            return out;
        }

        @Override
        public boolean isEmpty() {
            return false;
        }

        @Override
        public DataComponentPatch getComponentChanges() {
            return DataComponentPatch.EMPTY;
        }

        @Override
        public Object getKey() {
            return key;
        }

        @SuppressWarnings("unchecked")
        @Override
        public ResourceLocation getId() {
            return ResourceLocation.fromNamespaceAndPath(clean(type.helper().getModId(value), "[^a-z0-9_.-]"), clean(type.helper().getResourceId(value), "[^a-z0-9_./-]"));
        }

        private static String clean(String s, String not) {
            String out = s == null ? "" : s.toLowerCase(Locale.ROOT).replaceAll(not, "_");
            return out.isEmpty() ? "unknown" : out;
        }

        /** EMI's cheat mode gives this. */
        @Override
        public ItemStack getItemStack() {
            return type.cheatStack(value);
        }

        @SuppressWarnings("unchecked")
        @Override
        public Component getName() {
            return Component.literal(String.valueOf(type.helper().getDisplayName(value)));
        }

        @Override
        public List<Component> getTooltipText() {
            return text(type);
        }

        private List<Component> text(Jei1122Host.OwnType type) {
            var mc = Minecraft.getInstance();
            List<Component> out = new ArrayList<>(type.tooltip(value, mc != null && mc.options.advancedItemTooltips));
            if (out.isEmpty()) out.add(getName());
            return out;
        }

        @Override
        public List<ClientTooltipComponent> getTooltip() {
            return tooltip(type);
        }

        /** The tooltip in a slot that describes the ingredient in its own way. */
        List<ClientTooltipComponent> tooltip(Jei1122Host.OwnType type) {
            List<ClientTooltipComponent> out = new ArrayList<>();
            for (Component line : text(type)) out.add(ClientTooltipComponent.create(line.getVisualOrderText()));
            out.addAll(super.getTooltip());
            return out;
        }

        @Override
        public void render(GuiGraphics graphics, int x, int y, float delta, int flags) {
            if ((flags & RENDER_ICON) != 0) type.draw(graphics, value, x, y);
            if ((flags & RENDER_REMAINDER) != 0) dev.emi.emi.api.render.EmiRender.renderRemainderIcon(this, graphics, x, y);
        }
    }

    /** EMI's saved bookmarks: the ingredient's own id, found again among the listed ones. */
    static final EmiIngredientSerializer<Own> SERIALIZER = new EmiIngredientSerializer<>() {
        @Override
        public String getType() {
            return "legacyconnector:jei1122";
        }

        @SuppressWarnings("unchecked")
        @Override
        public EmiIngredient deserialize(JsonElement element) {
            if (!element.isJsonObject()) return EmiStack.EMPTY;
            JsonObject o = element.getAsJsonObject();
            if (!o.has("class") || !o.has("id")) return EmiStack.EMPTY;
            String cls = o.get("class").getAsString(), id = o.get("id").getAsString();
            for (var type : TYPES.values()) {
                if (!type.cls().getName().equals(cls)) continue;
                for (Object v : type.all()) if (id.equals(type.helper().getUniqueId(v))) return new Own(type, v);
            }
            return EmiStack.EMPTY;
        }

        @Override
        public JsonElement serialize(Own stack) {
            JsonObject o = new JsonObject();
            o.addProperty("type", getType());
            o.addProperty("class", stack.key.cls().getName());
            o.addProperty("id", stack.key.id());
            return o;
        }
    };
}
