package org.kylebeep.legacyconnector.compat.jei;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.subtypes.UidContext;
import mezz.jei.api.registration.IModIngredientRegistration;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.TooltipFlag;

/**
 * Ingredient types a 1.12.2 plugin registers for its own objects (gases, essentia, ...): each becomes a modern JEI ingredient type whose
 * helper and renderer call the legacy ones, so the ingredients show in recipe slots, tooltips and the ingredient list.
 */
final class ModIngredientTypes {
    private static final org.slf4j.Logger LOG = org.slf4j.LoggerFactory.getLogger("LegacyConnector/JEI1122");

    private ModIngredientTypes() {}

    /** A bridged type: the modern type and renderer of a legacy ingredient class. */
    record Bridged<V>(Class<V> cls, IIngredientType<V> type, IIngredientRenderer<V> renderer) {}

    private static final Map<Class<?>, Bridged<?>> BRIDGED = new ConcurrentHashMap<>();

    static Bridged<?> of(Class<?> cls) {
        return cls == null ? null : BRIDGED.get(cls);
    }

    static Collection<Bridged<?>> all() {
        return BRIDGED.values();
    }

    static void clear() {
        BRIDGED.clear();
        Jei1122Host.OWN_TYPES.clear();
    }

    record LegacyType<V>(Class<V> cls) implements IIngredientType<V> {
        @Override
        public Class<? extends V> getIngredientClass() {
            return cls;
        }
    }

    private static String sanitize(String s) {
        String out = s == null ? "" : s.toLowerCase(java.util.Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_");
        return out.isEmpty() ? "unknown" : out;
    }

    @SuppressWarnings("unchecked")
    static <V> void register(IModIngredientRegistration registration, Class<?> rawClass,
            legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientHelper<V> helper,
            legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<V> renderer, Collection<V> all) {
        Class<V> cls = (Class<V>) rawClass;
        var type = new LegacyType<>(cls);
        var modernHelper = new Helper<>(type, helper);
        var modernRenderer = new Renderer<>(renderer);
        List<V> list = all == null ? new ArrayList<>() : new ArrayList<>(all);
        Codec<V> codec = Codec.STRING.comapFlatMap(id -> {
            for (V v : list) if (id.equals(helper.getUniqueId(v))) return DataResult.success(v);
            return DataResult.error(() -> "Unknown " + cls.getSimpleName() + " " + id);
        }, helper::getUniqueId);
        try {
            registration.register(type, list, modernHelper, modernRenderer, codec);
            BRIDGED.put(cls, new Bridged<>(cls, type, modernRenderer));
            Jei1122Host.OWN_TYPES.add(cls);
            LOG.info("1.12.2 JEI ingredient type {}: {} ingredients", cls.getName(), list.size());
        } catch (RuntimeException e) {
            LOG.warn("JEI refused the 1.12.2 ingredient type {}: {}", cls.getName(), e.toString());
        }
    }

    static final class Helper<V> implements IIngredientHelper<V> {
        private final IIngredientType<V> type;
        private final legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientHelper<V> legacy;

        Helper(IIngredientType<V> type, legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientHelper<V> legacy) {
            this.type = type;
            this.legacy = legacy;
        }

        @Override
        public IIngredientType<V> getIngredientType() {
            return type;
        }

        @Override
        public String getDisplayName(V ingredient) {
            return legacy.getDisplayName(ingredient);
        }

        @Override
        public String getUniqueId(V ingredient, UidContext context) {
            return legacy.getUniqueId(ingredient);
        }

        @Override
        public String getWildcardId(V ingredient) {
            return legacy.getWildcardId(ingredient);
        }

        @Override
        public String getDisplayModId(V ingredient) {
            // a mod id written with capitals is not the one the game's list of mods has
            return org.kylebeep.legacyconnector.core.CreatorMods.modern(legacy.getDisplayModId(ingredient), org.kylebeep.legacyconnector.v1_12_2.UnitIds1122::modernModId,
                    mod -> org.kylebeep.legacyconnector.core.LegacyMods.find(mod) != null);
        }

        /** What cheat mode gives for it. */
        @Override
        public net.minecraft.world.item.ItemStack getCheatItemStack(V ingredient) {
            var stack = legacy.getCheatItemStack(ingredient);
            return stack == null || stack.isEmpty() ? net.minecraft.world.item.ItemStack.EMPTY : org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(stack);
        }

        @Override
        public ResourceLocation getResourceLocation(V ingredient) {
            return ResourceLocation.fromNamespaceAndPath(sanitize(legacy.getModId(ingredient)), sanitize(legacy.getResourceId(ingredient)));
        }

        @Override
        public V copyIngredient(V ingredient) {
            return legacy.copyIngredient(ingredient);
        }

        @Override
        public boolean isValidIngredient(V ingredient) {
            return legacy.isValidIngredient(ingredient);
        }

        @Override
        public String getErrorInfo(V ingredient) {
            return ingredient == null ? "null" : legacy.getErrorInfo(ingredient);
        }
    }

    static final class Renderer<V> implements IIngredientRenderer<V> {
        private final legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<V> legacy;
        private final int width, height;

        Renderer(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<V> legacy) {
            this(legacy, 16, 16);
        }

        Renderer(legacyconnector.v1_12_2.mezz.jei.api.ingredients.IIngredientRenderer<V> legacy, int width, int height) {
            this.legacy = legacy;
            this.width = width;
            this.height = height;
        }

        /** The renderer in a slot, which says how large its ingredient is drawn and may bring a renderer of its own. */
        @SuppressWarnings("unchecked")
        Renderer<V> in(Jei1122Host.Placed slot) {
            var drawn = slot.drawnAs(new Jei1122Host.OwnType(slot.cls, null, legacy, List.of())).renderer();
            return new Renderer<V>(drawn, Math.max(1, slot.width()), Math.max(1, slot.height()));
        }

        @Override
        public void render(GuiGraphics graphics, V ingredient) {
            Jei1122Host.drawOwn(legacy, graphics, ingredient);
        }

        @Override
        public List<Component> getTooltip(V ingredient, TooltipFlag flag) {
            return Jei1122Host.tooltipOfOwn(legacy, ingredient, flag.isAdvanced());
        }

        @Override
        public int getWidth() {
            return width;
        }

        @Override
        public int getHeight() {
            return height;
        }
    }
}
