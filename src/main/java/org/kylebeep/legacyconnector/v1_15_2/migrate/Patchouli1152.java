package org.kylebeep.legacyconnector.v1_15_2.migrate;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.UnaryOperator;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.Ingredient;
import org.kylebeep.legacyconnector.v1_19_2.migrate.Gui1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PatchouliCompat;
import vazkii.patchouli.api.IComponentRenderContext;
import vazkii.patchouli.api.IVariable;
import vazkii.patchouli.api.IVariableProvider;
import vazkii.patchouli.api.PatchouliAPI;

/**
 * Patchouli's API of 1.14.4 and 1.15.2, where every variable of a page was a string, against the installed 1.21.1 build, where it is a JSON value. An item
 * stack or ingredient a mod turns into a string here is that JSON as text, so it comes back whole; the strings of the mods' book files are read by Patchouli.
 */
public final class Patchouli1152 {
    private Patchouli1152() {
    }

    /** A string of 1.15 as a variable: JSON objects and lists are read, any other text stays text. */
    public static IVariable variable(String value) {
        if (value == null) return null;
        if (value.startsWith("{") || value.startsWith("[")) {
            try {
                return PatchouliCompat.wrap(JsonParser.parseString(value));
            } catch (JsonParseException e) {
                return IVariable.wrap(value, PatchouliCompat.registries());
            }
        }
        return IVariable.wrap(value, PatchouliCompat.registries());
    }

    /** A variable as 1.15 mods read it. */
    public static String string(IVariable value) {
        if (value == null) return null;
        JsonElement json = value.unwrap();
        return json == null || json.isJsonNull() ? "" : json.isJsonPrimitive() ? json.getAsString() : json.toString();
    }

    public static Object get(IVariableProvider provider, String key) {
        return string(PatchouliCompat.get(provider, key));
    }

    /** {@code onVariablesAvailable(Function<String, String>)}: the lookup of a component. */
    public static Function<String, String> lookup(UnaryOperator<IVariable> lookup) {
        return key -> string(lookup.apply(variable(key)));
    }

    public static String serializeItemStack(PatchouliAPI.IPatchouliAPI api, ItemStack stack) {
        return string(PatchouliCompat.from(stack));
    }

    public static String serializeItemStackList(PatchouliAPI.IPatchouliAPI api, List<ItemStack> stacks) {
        List<IVariable> all = new ArrayList<>();
        for (ItemStack stack : stacks) all.add(PatchouliCompat.from(stack));
        return string(PatchouliCompat.wrapList(all));
    }

    public static String serializeIngredient(PatchouliAPI.IPatchouliAPI api, Ingredient ingredient) {
        return string(PatchouliCompat.from(ingredient));
    }

    public static ItemStack deserializeItemStack(PatchouliAPI.IPatchouliAPI api, String value) {
        return variable(value).as(ItemStack.class);
    }

    public static List<ItemStack> deserializeItemStackList(PatchouliAPI.IPatchouliAPI api, String value) {
        List<ItemStack> stacks = new ArrayList<>();
        for (IVariable stack : PatchouliCompat.asListOrSingleton(variable(value))) stacks.add(stack.as(ItemStack.class));
        return stacks;
    }

    public static Ingredient deserializeIngredient(PatchouliAPI.IPatchouliAPI api, String value) {
        return variable(value).as(Ingredient.class);
    }

    public static void renderItemStack(IComponentRenderContext context, int x, int y, int mouseX, int mouseY, ItemStack stack) {
        context.renderItemStack(Gui1192.frameGraphics(), x, y, mouseX, mouseY, stack);
    }

    public static void renderIngredient(IComponentRenderContext context, int x, int y, int mouseX, int mouseY, Ingredient ingredient) {
        context.renderIngredient(Gui1192.frameGraphics(), x, y, mouseX, mouseY, ingredient);
    }

    /** The font itself; 1.16 answers the book's style, which the glyphs of a vanilla font do not carry. */
    public static net.minecraft.client.gui.Font getFont(IComponentRenderContext context) {
        return net.minecraft.client.Minecraft.getInstance().font;
    }

    public static ItemStack getBookStack(PatchouliAPI.IPatchouliAPI api, String book) {
        return api.getBookStack(Identifier.parse(book));
    }
}
