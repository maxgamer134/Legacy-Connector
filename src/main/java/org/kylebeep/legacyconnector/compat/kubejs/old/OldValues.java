package org.kylebeep.legacyconnector.compat.kubejs.old;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.Dynamic;
import dev.latvian.mods.kubejs.util.RegistryAccessContainer;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.Wrapper;
import dev.latvian.mods.rhino.type.TypeInfo;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.SharedConstants;
import net.minecraft.core.component.predicates.DataComponentPredicate;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.nbt.TagParser;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.util.datafix.DataFixers;
import net.minecraft.util.datafix.fixes.References;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.neoforge.common.crafting.DataComponentIngredient;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ConventionTags1201;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201;

/**
 * Item, ingredient and fluid values in the forms old scripts wrote them: text with NBT ({@code minecraft:stick{Damage:1}}), {@code {item, count, nbt}},
 * {@code forge:} tags and ids that were renamed since. Only what is recognisably old is converted: an id or tag this game has, and every form 1.21.1
 * reads itself, is handed on as it came.
 */
final class OldValues {
    /** Data version of 1.20.1: older item NBT has the same shape for what scripts write. */
    private static final int DATA_VERSION = 3465;
    private static final Pattern STACK = Pattern.compile("^\\s*(?:(\\d+)\\s*x\\s+)?([a-z0-9_.\\-]+(?::[a-z0-9_./\\-]+)?)\\s*(\\{.*\\})?\\s*$", Pattern.DOTALL);
    private static final Pattern TAG = Pattern.compile("^(\\s*(?:\\d+\\s*x\\s+)?#)(forge:[a-z0-9_./\\-]+)\\s*$");
    private static final Map<String, String> RENAMED = Map.ofEntries(Map.entry("minecraft:grass", "minecraft:short_grass"),
            Map.entry("minecraft:grass_path", "minecraft:dirt_path"), Map.entry("minecraft:sign", "minecraft:oak_sign"),
            Map.entry("minecraft:scute", "minecraft:turtle_scute"), Map.entry("minecraft:zombie_pigman_spawn_egg", "minecraft:zombified_piglin_spawn_egg"));
    /** Stacks made from NBT forms: as an ingredient KubeJS 6 read them as the bare item. */
    private static final Set<ItemStack> FROM_NBT = Collections.newSetFromMap(Collections.synchronizedMap(new WeakHashMap<>()));

    private OldValues() {
    }

    static Object unwrap(Object o) {
        while (o instanceof Wrapper w) o = w.unwrap();
        return o;
    }

    /** An item id as this game has it: the id itself when it exists or nothing is known about it. */
    static String itemId(String id) {
        String full = id.indexOf(':') < 0 ? "minecraft:" + id : id;
        String now = RENAMED.get(full);
        Identifier asked = now == null ? null : Identifier.tryParse(full);
        return asked == null || BuiltInRegistries.ITEM.containsKey(asked) ? id : now;
    }

    /** A tag id: a {@code forge:} tag no item, block or fluid of this game has under that name, as its {@code c:} name; anything else as it came. */
    static String tagId(Context cx, String id) {
        if (!id.startsWith("forge:")) return id;
        Identifier asked = Identifier.tryParse(id);
        if (asked == null || tagExists(cx, asked)) return id;
        return ConventionTags1201.map(asked).toString();
    }

    private static boolean tagExists(Context cx, Identifier id) {
        RegistryAccessContainer registries = RegistryAccessContainer.of(cx);
        if (registries.cachedItemTags != null && registries.cachedItemTags.originalMap.containsKey(id)) return true;
        if (registries.cachedBlockTags != null && registries.cachedBlockTags.originalMap.containsKey(id)) return true;
        if (registries.cachedFluidTags != null && registries.cachedFluidTags.originalMap.containsKey(id)) return true;
        return BuiltInRegistries.ITEM.get(TagKey.create(Registries.ITEM, id)).isPresent();
    }

    /** The value for {@code ItemWrapper.wrap}: a stack when it was written in an old form, else {@code from}. */
    static Object item(Context cx, Object from) {
        Object o = unwrap(from);
        if (o instanceof Chanced c) return c.item();
        if (o instanceof CharSequence cs) {
            String s = cs.toString();
            Matcher m = STACK.matcher(s);
            if (!m.matches()) return from;
            String id = itemId(m.group(2));
            CompoundTag nbt = m.group(3) == null ? null : nbt(m.group(3));
            if (m.group(3) != null && (nbt == null || areComponents(nbt))) return from;
            if (nbt == null) return id.equals(m.group(2)) ? from : (m.group(1) == null ? "" : m.group(1) + "x ") + id;
            return stack(cx, id, m.group(1) == null ? 1 : Integer.parseInt(m.group(1)), nbt);
        }
        Map<?, ?> map = map(cx, o);
        if (map == null || map.containsKey("id") || !(unwrap(map.get("item")) instanceof CharSequence id)) return from;
        Object count = unwrap(map.containsKey("count") ? map.get("count") : map.get("amount"));
        return stack(cx, itemId(id.toString()), count instanceof Number n ? n.intValue() : 1, nbtOf(cx, map.get("nbt")));
    }

    /** The value for {@code IngredientWrapper.wrap}: an ingredient or a text in today's spelling when it was written in an old form, else {@code from}. */
    static Object ingredient(Context cx, Object from, boolean matchesNbt) {
        Object o = unwrap(from);
        if (o instanceof Chanced c) o = from = c.item();
        if (o instanceof ItemStack stack) return FROM_NBT.contains(stack) ? ingredientOf(stack, matchesNbt) : from;
        if (o instanceof CharSequence cs) {
            String s = cs.toString();
            Matcher tag = TAG.matcher(s);
            if (tag.matches()) return tag.group(1) + tagId(cx, tag.group(2));
            Object item = item(cx, s);
            return item instanceof ItemStack stack ? ingredientOf(stack, matchesNbt) : item == (Object) s ? from : item;
        }
        Map<?, ?> map = map(cx, o);
        if (map == null) return from;
        Object type = unwrap(map.get("type"));
        if (type != null) return type.toString().startsWith("forge:") ? convertedIngredient(cx, o, from) : from;
        if (unwrap(map.get("tag")) instanceof CharSequence tag) {
            String now = tagId(cx, tag.toString());
            return now.contentEquals(tag) ? from : "#" + now;
        }
        if (map.containsKey("item")) {
            Object item = item(cx, o);
            return item instanceof ItemStack stack && FROM_NBT.contains(stack) ? ingredientOf(stack, matchesNbt) : item;
        }
        return from;
    }

    /** The value for {@code FluidWrapper.wrap}: {@code {fluid, amount, nbt}} under today's keys. */
    static Object fluid(Context cx, Object from) {
        Map<?, ?> map = map(cx, unwrap(from));
        if (map == null || map.containsKey("id") || !(unwrap(map.get("fluid")) instanceof CharSequence id)) return from;
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id.toString());
        Object amount = unwrap(map.get("amount"));
        out.put("amount", amount instanceof Number n ? n.intValue() : 1000);
        return out;
    }

    private static Map<?, ?> map(Context cx, Object o) {
        return o instanceof Map<?, ?> m ? m : o instanceof JsonObject ? cx.optionalMapOf(o) : null;
    }

    static Ingredient ingredientOf(ItemStack stack, boolean matchesNbt) {
        return matchesNbt && !stack.getComponentsPatch().isEmpty() ? nbtIngredient(stack, false) : Ingredient.of(stack.getItem());
    }

    /** {@code stack.weakNBT()} and {@code stack.strongNBT()}: the item with at least these components, or with exactly these. */
    static Ingredient nbtIngredient(ItemStack stack, boolean strict) {
        if (stack.getComponentsPatch().isEmpty() && !strict) return Ingredient.of(stack.getItem());
        if (strict) return DataComponentIngredient.of(true, stack);
        DataComponentPredicate.Builder some = DataComponentPredicate.builder();
        for (var e : stack.getComponentsPatch().entrySet()) if (e.getValue().isPresent()) expect(some, e.getKey(), e.getValue().get());
        return DataComponentIngredient.of(false, some.build(), stack.getItem());
    }

    @SuppressWarnings("unchecked")
    private static <T> void expect(DataComponentPredicate.Builder out, net.minecraft.core.component.DataComponentType<T> type, Object value) {
        out.expect(type, (T) value);
    }

    /** Whether a compound after an item id is 1.21.1's own component form ({@code {"minecraft:damage": 5}}). */
    private static boolean areComponents(CompoundTag tag) {
        if (tag.isEmpty()) return false;
        for (String key : tag.keySet()) {
            Identifier id = key.indexOf(':') < 0 ? null : Identifier.tryParse(key);
            if (id == null || !BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(id)) return false;
        }
        return true;
    }

    static CompoundTag nbt(String text) {
        try {
            return TagParser.parseCompoundFully(text);
        } catch (CommandSyntaxException e) {
            return null;
        }
    }

    static CompoundTag nbtOf(Context cx, Object o) {
        Object v = unwrap(o);
        if (v == null || dev.latvian.mods.rhino.Undefined.isUndefined(v)) return null;
        if (v instanceof CompoundTag t) return t;
        if (v instanceof CharSequence s) return nbt(s.toString());
        return (CompoundTag) cx.jsToJava(v, TypeInfo.of(CompoundTag.class));
    }

    /**
     * An item with 1.20.1 NBT, through Minecraft's own data fixer (the one that upgrades a world's items), so vanilla keys become components and a mod's
     * keys stay as custom data. An unknown item is an error like any unknown item in a script.
     */
    static ItemStack stack(Context cx, String id, int count, CompoundTag nbt) {
        Identifier key = Identifier.tryParse(id);
        if (key == null || !BuiltInRegistries.ITEM.containsKey(key)) throw new IllegalArgumentException("Item with ID " + id + " does not exist!");
        ItemStack plain = new ItemStack(BuiltInRegistries.ITEM.getValue(key), count);
        if (nbt == null || nbt.isEmpty()) return plain;
        CompoundTag old = new CompoundTag();
        old.putString("id", key.toString());
        old.putByte("Count", (byte) 1);
        old.put("tag", nbt.copy());
        ItemStack made = null;
        try {
            Tag now = DataFixers.getDataFixer().update(References.ITEM_STACK, new Dynamic<>(NbtOps.INSTANCE, old), DATA_VERSION,
                    SharedConstants.getCurrentVersion().dataVersion().version()).getValue();
            made = org.kylebeep.legacyconnector.core.OldStacks.parse(RegistryAccessContainer.of(cx).access(), now).orElse(null);
        } catch (RuntimeException notFixed) {
            // kept as custom data below
        }
        if (made == null || made.isEmpty()) {
            made = plain;
            made.set(DataComponents.CUSTOM_DATA, CustomData.of(nbt.copy()));
        }
        made.setCount(count);
        FROM_NBT.add(made);
        return made;
    }

    // ---- JSON ---------------------------------------------------------------------------------------------------------------------------------------

    /** A Forge ingredient object ({@code type: "forge:partial_nbt"}...) through the data converter, as the ingredient of a recipe is. */
    private static Object convertedIngredient(Context cx, Object o, Object from) {
        if (!(cx.jsToJava(o, TypeInfo.of(JsonObject.class)) instanceof JsonObject json)) return from;
        JsonObject recipe = new JsonObject();
        recipe.addProperty("type", "minecraft:stonecutting");
        recipe.add("ingredient", json);
        recipe.addProperty("result", "minecraft:stone");
        recipe.addProperty("count", 1);
        JsonElement now = convert("recipes", recipe).get("ingredient");
        return now == null ? from : now;
    }

    /** A data file's JSON in its old folder ({@code recipes}, {@code loot_tables}...), as the loader converts it in a jar. */
    static JsonObject convert(String folder, JsonObject json) {
        byte[] in = json.toString().getBytes(StandardCharsets.UTF_8);
        for (byte[] out : PackPaths1201.convertFile("data/kubejs/" + folder + "/script.json", in).values()) {
            JsonElement e = JsonParser.parseString(new String(out, StandardCharsets.UTF_8));
            if (e.isJsonObject()) return e.getAsJsonObject();
        }
        return json;
    }
}
