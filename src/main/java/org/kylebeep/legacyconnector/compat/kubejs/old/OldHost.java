package org.kylebeep.legacyconnector.compat.kubejs.old;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.mojang.serialization.JsonOps;
import dev.latvian.mods.kubejs.block.state.BlockStatePredicate;
import dev.latvian.mods.kubejs.event.EventGroups;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.KubeEvent;
import dev.latvian.mods.kubejs.generator.KubeResourceGenerator;
import dev.latvian.mods.kubejs.item.ItemBuilder;
import dev.latvian.mods.kubejs.plugin.builtin.BuiltinKubeJSPlugin;
import dev.latvian.mods.kubejs.plugin.builtin.event.ServerEvents;
import dev.latvian.mods.kubejs.plugin.builtin.wrapper.IngredientWrapper;
import dev.latvian.mods.kubejs.plugin.builtin.wrapper.TextWrapper;
import dev.latvian.mods.kubejs.recipe.KubeRecipe;
import dev.latvian.mods.kubejs.recipe.RecipesKubeEvent;
import dev.latvian.mods.kubejs.recipe.schema.UnknownRecipeSchemaType;
import dev.latvian.mods.kubejs.registry.BuilderBase;
import dev.latvian.mods.kubejs.script.ScriptType;
import dev.latvian.mods.kubejs.util.RegistryAccessContainer;
import dev.latvian.mods.rhino.BaseFunction;
import dev.latvian.mods.rhino.Callable;
import dev.latvian.mods.rhino.Context;
import dev.latvian.mods.rhino.Scriptable;
import dev.latvian.mods.rhino.ScriptableObject;
import dev.latvian.mods.rhino.Undefined;
import dev.latvian.mods.rhino.type.TypeInfo;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.fluids.FluidStack;
import org.kylebeep.legacyconnector.v1_20_1.migrate.ItemStackNbt;
import org.kylebeep.legacyconnector.v1_20_1.migrate.PackPaths1201;

/** What old-scripts.js (as {@code LC}) asks of the Java side. Public for Rhino; scripts themselves never see it. */
public final class OldHost {
    /** What Rhino and JavaScript themselves ask an object for: never answered with a stand-in. */
    private static final Set<String> INTERNAL = Set.of("toString", "valueOf", "toJSON", "constructor", "prototype", "__proto__", "__parent__", "then", "length", "name",
            "hasOwnProperty", "equals", "hashCode", "iterator");

    private final OldScope scope;

    OldHost(OldScope scope) {
        this.scope = scope;
    }

    // ---- members, objects, events ---------------------------------------------------------------------------------------------------------------------

    /** Members a class no longer has: methods, getters and setters, each an object of functions. */
    public void add(Context cx, String types, Object methods, Object getters, Object setters) {
        define(cx, false, types, methods, getters, setters);
    }

    /** Members a class has with another meaning: these go first for an old script. */
    public void replace(Context cx, String types, Object methods, Object getters, Object setters) {
        define(cx, true, types, methods, getters, setters);
    }

    private void define(Context cx, boolean replaces, String types, Object... kinds) {
        for (String name : types.split(" ")) {
            Class<?> type;
            try {
                type = Class.forName(name, false, OldHost.class.getClassLoader());
            } catch (ClassNotFoundException | LinkageError e) {
                continue; // a client class on a server, or an addition of a KubeJS build this is not
            }
            for (int kind = 0; kind < kinds.length; kind++) {
                if (!(kinds[kind] instanceof Scriptable of) || Undefined.isUndefined(of)) continue;  // JavaScript's undefined is no Scriptable to Rhino's argument check
                for (Object id : of.getIds(cx)) {
                    String member = String.valueOf(id);
                    scope.members.put(replaces, kind, type, member, (Callable) of.get(cx, member, of));
                }
            }
        }
    }

    public Object answers(Object get) {
        return answers(get, null);
    }

    public Object answers(Object get, Object call) {
        return new Answers(scope.api, get instanceof Callable g ? g : null, call instanceof Callable c ? c : null);
    }

    /** An event group: the old names from {@code old} (functions), the others the group's own handlers with the old script's function guarded. */
    public Object group(Context cx, String name, Object natively, Scriptable old) {
        Map<?, ?> handlers = natively instanceof Map<?, ?> m ? m : Map.of();
        Map<String, Object> made = new HashMap<>();
        return new Answers(scope.api, (Direct) (c, s, t, args) -> {
            String event = String.valueOf(args[0]);
            if (INTERNAL.contains(event)) return Scriptable.NOT_FOUND;
            Object mine = old == null ? Scriptable.NOT_FOUND : old.get(c, event, old);
            if (mine != Scriptable.NOT_FOUND) return mine;
            return made.computeIfAbsent(event, e -> {
                if (handlers.keySet().contains(e) && handlers.get(e) instanceof EventHandler h) return new Listen(h);
                return new Unknown(name + "." + e);
            });
        }, null);
    }

    /** A lambda as Rhino's Callable. */
    interface Direct extends Callable {
        @Override
        Object call(Context cx, Scriptable scope, Scriptable thisObj, Object[] args);
    }

    /** {@code Group.event(handler)}, {@code Group.event(target, handler)}: called from the script itself, so KubeJS notes the script's own line. */
    private final class Listen extends BaseFunction {
        private final EventHandler handler;

        Listen(EventHandler handler) {
            super(OldHost.this.scope.api, null);
            this.handler = handler;
        }

        @Override
        public Object call(Context cx, Scriptable callScope, Scriptable thisObj, Object[] args) {
            Object[] mine = args.clone();
            for (int i = 0; i < mine.length; i++) if (mine[i] instanceof BaseFunction f) mine[i] = OldHost.this.scope.guard(f);
            return handler.call(cx, callScope, thisObj, mine);
        }
    }

    /** An event nothing here has: said once, the rest of the script goes on. */
    private final class Unknown extends BaseFunction {
        private final String event;

        Unknown(String event) {
            super(OldHost.this.scope.api, null);
            this.event = event;
        }

        @Override
        public Object call(Context cx, Scriptable callScope, Scriptable thisObj, Object[] args) {
            OldHost.this.scope.say(OldScope.position(cx), event + " does not exist here (the event was removed, or its add-on is not installed)");
            return Undefined.INSTANCE;
        }
    }

    public Object guard(Object handler) {
        return scope.guard(handler);
    }

    /** Says once, with the calling script's line, what could not be carried over. */
    public void say(Context cx, String what) {
        String where = null;
        try {
            throw new dev.latvian.mods.rhino.EvaluatorException(cx, "");
        } catch (RuntimeException here) {
            // the first line outside old-scripts.js
            if (here instanceof dev.latvian.mods.rhino.RhinoException r) {
                for (var e : r.getScriptStack()) {
                    if (OldScope.PRELUDE.equals(e.fileName)) continue;
                    where = e.fileName + ":" + e.lineNumber;
                    break;
                }
            }
        }
        scope.say(where, what);
    }

    static boolean answersAnything(Object java) {
        return java instanceof KubeEvent || java instanceof BuilderBase<?> || java instanceof KubeRecipe;
    }

    /** A call an event or builder does not know: said once with its line, and the script goes on (a builder can still be chained). */
    static Object noSuchCall(OldScope scope, Object java, String name) {
        if (INTERNAL.contains(name)) return null;
        return new BaseFunction(scope.api, null) {
            @Override
            public Object call(Context cx, Scriptable callScope, Scriptable thisObj, Object[] args) {
                if (java instanceof KubeRecipe r && RecipeForms.then(scope.host, cx, r, name, args)) return thisObj;
                String on = java instanceof KubeRecipe r ? "recipe " + r.type : java.getClass().getSimpleName();
                scope.say(OldScope.position(cx), "'" + name + "' of " + on + " does not exist in this version; the call is left out");
                return java instanceof KubeEvent ? Undefined.INSTANCE : thisObj;
            }
        };
    }

    // ---- values ------------------------------------------------------------------------------------------------------------------------------------------

    public String type() {
        return scope.cx.getType().name;
    }

    /** {@code global}: one map for all files of all types, writable everywhere as it was. */
    public Object global() {
        return BuiltinKubeJSPlugin.GLOBAL;
    }

    public String tag(Context cx, String id) {
        return id.startsWith("#") ? "#" + OldValues.tagId(cx, id.substring(1)) : OldValues.tagId(cx, id);
    }

    public String item(String id) {
        return OldValues.itemId(id);
    }

    /** Whether the second or third argument of {@code Item.of} is NBT and not 1.21.1's components. */
    public boolean isNbt(Context cx, Object o) {
        Object v = OldValues.unwrap(o);
        if (v instanceof CompoundTag) return true;
        if (v instanceof CharSequence s) return s.toString().trim().startsWith("{") && OldValues.nbt(s.toString().trim()) != null;
        if (!(v instanceof Map<?, ?> map) || map.isEmpty()) return false;
        for (Object key : map.keySet()) {
            Identifier id = Identifier.tryParse(String.valueOf(key));
            if (id == null || !BuiltInRegistries.DATA_COMPONENT_TYPE.containsKey(id)) return true;
        }
        return false;
    }

    public ItemStack stack(Context cx, ItemStack base, int count, Object nbt) {
        CompoundTag tag = OldValues.nbtOf(cx, nbt);
        return OldValues.stack(cx, BuiltInRegistries.ITEM.getKey(base.getItem()).toString(), count, tag);
    }

    public CompoundTag nbt(ItemStack stack) {
        return ItemStackNbt.getTag(stack);
    }

    public void setNbt(Context cx, ItemStack stack, Object nbt) {
        ItemStack made = stack(cx, stack, stack.getCount(), nbt);
        stack.applyComponents(made.getComponentsPatch());
    }

    public Ingredient nbtIngredient(ItemStack stack, boolean strict) {
        return OldValues.nbtIngredient(stack, strict);
    }

    public Ingredient itemOnly(ItemStack stack) {
        return Ingredient.of(stack.getItem());
    }

    /** The JSON an old {@code toJson()} gave. */
    public JsonElement toJson(Context cx, Object o) {
        return json(cx, o);
    }

    /** A script's value as JSON, with stacks, ingredients and fluids in it in the shape recipes of 1.20.1 had. */
    private JsonElement json(Context cx, Object value) {
        Object o = OldValues.unwrap(value);
        if (o == null || Undefined.isUndefined(o)) return JsonNull.INSTANCE;
        if (o instanceof JsonElement e) return e;
        if (o instanceof Chanced c) {
            JsonElement out = json(cx, c.item());
            out.getAsJsonObject().addProperty("chance", c.chance());
            return out;
        }
        if (o instanceof ItemStack s) {
            JsonObject out = new JsonObject();
            out.addProperty("item", BuiltInRegistries.ITEM.getKey(s.getItem()).toString());
            out.addProperty("count", s.getCount());
            CompoundTag nbt = ItemStackNbt.getTag(s);
            if (nbt != null && !nbt.isEmpty()) out.addProperty("nbt", nbt.toString());
            return out;
        }
        if (o instanceof FluidStack f) {
            JsonObject out = new JsonObject();
            out.addProperty("fluid", BuiltInRegistries.FLUID.getKey(f.getFluid()).toString());
            out.addProperty("amount", f.getAmount());
            return out;
        }
        if (o instanceof Ingredient i) return Ingredient.CODEC.encodeStart(RegistryAccessContainer.of(cx).json(), i).result().orElse(JsonNull.INSTANCE);
        if (o instanceof net.neoforged.neoforge.common.crafting.SizedIngredient s) {
            JsonElement inner = json(cx, s.ingredient());
            if (inner instanceof JsonObject object) object.addProperty("count", s.count());
            return inner;
        }
        if (o instanceof List<?> list) {
            JsonArray out = new JsonArray();
            for (Object e : list) out.add(json(cx, e));
            return out;
        }
        if (o instanceof Map<?, ?> map) {
            JsonObject out = new JsonObject();
            for (var e : map.entrySet()) if (!Undefined.isUndefined(e.getValue())) out.add(String.valueOf(e.getKey()), json(cx, e.getValue()));
            return out;
        }
        if (o instanceof Boolean b) return new JsonPrimitive(b);
        if (o instanceof Number n) return new JsonPrimitive(n.doubleValue() == Math.rint(n.doubleValue()) && Math.abs(n.doubleValue()) < 1e15 ? (Number) n.longValue() : n);
        return o instanceof CharSequence || o instanceof Identifier ? new JsonPrimitive(o.toString())
                : (JsonElement) cx.jsToJava(o, TypeInfo.of(JsonElement.class));
    }

    // ---- recipes -----------------------------------------------------------------------------------------------------------------------------------------

    /**
     * {@code event.custom(json)}. A recipe 1.21.1 reads as written is added as written; the data converter's version is taken only when it does not, or when
     * the JSON has NBT or a Forge id in it. Null when nothing here knows the type (said once per type).
     */
    public KubeRecipe custom(Context cx, RecipesKubeEvent event, Object value) {
        if (!(json(cx, value) instanceof JsonObject json) || !json.has("type")) {
            say(cx, "event.custom needs an object with a type");
            return null;
        }
        if (json.get("type").getAsString().replace("minecraft:", "").equals("smithing")) {
            // 1.19.4 and before: no template. An empty one is a recipe the smithing table takes with that slot empty.
            json.addProperty("type", "minecraft:smithing_transform");
            json.add("template", new JsonArray());
            JsonObject now = OldValues.convert("recipes", json);
            now.add("template", new JsonArray());
            return asWritten(cx, event, now);
        }
        String type = json.get("type").getAsString();
        Identifier id = Identifier.tryParse(type);
        JsonObject now = json;
        if (id == null || !BuiltInRegistries.RECIPE_SERIALIZER.containsKey(id) || onlyOld(cx, json) || !reads(cx, id, json)) {
            JsonObject converted = OldValues.convert("recipes", json.deepCopy());
            Identifier to = converted.has("type") && converted.get("type").isJsonPrimitive() ? Identifier.tryParse(converted.get("type").getAsString()) : null;
            if (to == null || !BuiltInRegistries.RECIPE_SERIALIZER.containsKey(to)) {
                say(cx, "no installed mod has the recipe type " + type + "; its recipes are left out");
                return null;
            }
            now = converted;
        }
        return event.custom(cx, now);
    }

    /** A recipe with the JSON as it is, past the checks of KubeJS's description of the type (it refuses an empty ingredient, the game does not). */
    private static KubeRecipe asWritten(Context cx, RecipesKubeEvent event, JsonObject json) {
        Identifier id = Identifier.parse(json.get("type").getAsString());
        var type = new UnknownRecipeSchemaType(event.recipeSchemaStorage.namespaces.get(id.getNamespace()), id, BuiltInRegistries.RECIPE_SERIALIZER.getValue(id));
        var function = new dev.latvian.mods.kubejs.recipe.RecipeTypeFunction(event, type);
        return event.addRecipe(type.schema.deserialize(dev.latvian.mods.kubejs.script.SourceLine.of(cx), function, null, json), true);
    }

    /** Whether the recipe's own description has a call of this name: KubeJS looks there only after the Java object, where old scripts' names are asked. */
    static boolean recipeHas(KubeRecipe recipe, String name) {
        for (var value : recipe.getRecipeComponentValues()) if (value.key.getValidFunctionNames().contains(name)) return true;
        return recipe.type.schemaType.schema.functions.containsKey(name);
    }

    /** {@code f.apply(self, args)}: KubeJS's own function objects have no {@code apply}. */
    public Object call(Context cx, Object f, Object self, Object args) {
        return ((Callable) f).call(cx, scope.api, self instanceof Scriptable s ? s : cx.toObject(self, scope.api), list(args));
    }

    /** NBT or a {@code forge:} id anywhere in a recipe: 1.21.1 ignores the one and finds nothing for the other. */
    private static boolean onlyOld(Context cx, JsonElement e) {
        if (e instanceof JsonArray a) {
            for (JsonElement c : a) if (onlyOld(cx, c)) return true;
        } else if (e instanceof JsonObject o) {
            if (o.has("nbt") && (o.has("item") || o.has("id") || o.has("fluid"))) return true;
            for (JsonElement c : o.asMap().values()) if (onlyOld(cx, c)) return true;
        } else if (e.isJsonPrimitive() && e.getAsJsonPrimitive().isString()) {
            String s = e.getAsString();
            if (s.startsWith("#")) s = s.substring(1);
            return s.startsWith("forge:") && !OldValues.tagId(cx, s).equals(s) || !OldValues.itemId(s).equals(s);
        }
        return false;
    }

    private static boolean reads(Context cx, Identifier type, JsonObject json) {
        try {
            RecipeSerializer<?> serializer = BuiltInRegistries.RECIPE_SERIALIZER.getValue(type);
            return serializer.codec().codec().parse(RegistryAccessContainer.of(cx).json(), json).result().isPresent();
        } catch (RuntimeException e) {
            return false;
        }
    }

    /** {@code modifyResult(callback)}: KubeJS 2101 takes an id there and runs the listeners of that id. */
    public String onResult(Context cx, Object callback) {
        String id = "legacyconnector_" + Integer.toHexString(System.identityHashCode(callback)) + "_" + RESULTS++;
        Guard g = scope.guard(callback);
        ServerEvents.MODIFY_RECIPE_RESULT.listenJava(ScriptType.SERVER, id,
                event -> scope.cx.callSync(g, scope.api, scope.api, new Object[] {scope.cx.javaToJS(event, scope.api)}));
        return id;
    }

    private static int RESULTS;

    // ---- data and assets ---------------------------------------------------------------------------------------------------------------------------------

    /** A file a script writes under its old path, into today's folder and shape. {@code side} is {@code data} or {@code assets}. */
    public void file(Context cx, KubeResourceGenerator out, String side, String id, Object content) {
        Identifier at = Identifier.parse(id);
        boolean text = OldValues.unwrap(content) instanceof CharSequence;
        String path = text || at.getPath().endsWith(".json") ? at.getPath() : at.getPath() + ".json";
        byte[] bytes = (text ? content.toString() : json(cx, content).toString()).getBytes(StandardCharsets.UTF_8);
        for (var e : PackPaths1201.convertFile(side + "/" + at.getNamespace() + "/" + path, bytes).entrySet()) {
            String[] parts = e.getKey().split("/", 3);
            if (parts.length == 3) out.text(Identifier.fromNamespaceAndPath(parts[1], parts[2]), new String(e.getValue(), StandardCharsets.UTF_8));
        }
    }

    /** A data file a startup script asks for (world generation): written into KubeJS's data pack at each server load. */
    public void later(Context cx, String id, Object content) {
        OldData.STARTUP.put(Identifier.parse(id), json(cx, content));
    }

    public void forgetLater() {
        OldData.STARTUP.clear();
    }

    /** A loot table handler: called with the tables as they are read, see {@link OldData.Tables}. */
    public void loot(Object handler) {
        Guard g = scope.guard(handler);
        OldData.LOOT.add(tables -> scope.cx.callSync(g, scope.api, scope.api, new Object[] {scope.cx.javaToJS(tables, scope.api)}));
    }

    public void forgetLoot() {
        OldData.LOOT.clear();
    }

    /** A loot table a script built with 1.20.1's functions, in today's shape. */
    public JsonObject lootJson(Context cx, Object table) {
        return json(cx, table) instanceof JsonObject o ? OldValues.convert("loot_tables", o) : new JsonObject();
    }

    public boolean registered(String registry, String id) {
        var r = BuiltInRegistries.REGISTRY.getValue(Identifier.parse(registry));
        Identifier key = Identifier.tryParse(id);
        return r != null && key != null && r.containsKey(key);
    }

    // ---- classes -----------------------------------------------------------------------------------------------------------------------------------------

    // ---- what a value is, and its parts --------------------------------------------------------------------------------------------------------------

    public Object[] list(Object o) {
        Object v = OldValues.unwrap(o);
        if (v == null || Undefined.isUndefined(v)) return new Object[0];
        if (v instanceof Collection<?> c) return c.toArray();
        if (v instanceof Object[] a) return a;
        return new Object[] {o};
    }

    public boolean isList(Object o) {
        Object v = OldValues.unwrap(o);
        return v instanceof Collection<?> || v instanceof Object[];
    }

    public boolean isMap(Object o) {
        return OldValues.unwrap(o) instanceof Map<?, ?> m && !(m instanceof Callable);
    }

    public boolean isJava(Object o) {
        return o != null && !Undefined.isUndefined(o) && !(o instanceof Scriptable) && !(o instanceof CharSequence) && !(o instanceof Number) && !(o instanceof Boolean);
    }

    public boolean isStack(Object o) {
        return OldValues.unwrap(o) instanceof ItemStack;
    }

    public boolean isIngredient(Object o) {
        return OldValues.unwrap(o) instanceof Ingredient;
    }

    public String[] keys(Object o) {
        return OldValues.unwrap(o) instanceof Map<?, ?> m ? m.keySet().stream().map(String::valueOf).toArray(String[]::new) : new String[0];
    }

    public List<Object> newList() {
        return new ArrayList<>();
    }

    public List<Object> listOf(Object o) {
        return new ArrayList<>(java.util.Arrays.asList(list(o)));
    }

    public Map<Object, Object> newMap() {
        return new LinkedHashMap<>();
    }

    public List<String> ids(String registry) {
        var r = BuiltInRegistries.REGISTRY.getValue(Identifier.parse(registry));
        return r == null ? List.of() : r.keySet().stream().map(Identifier::toString).sorted().toList();
    }

    public List<String> groups() {
        return List.copyOf(EventGroups.ALL.get().map().keySet());
    }

    /** A name an event made here does not have. */
    public Object missing(String name) {
        return INTERNAL.contains(name) ? null : new BaseFunction(scope.api, null) {
            @Override
            public Object call(Context cx, Scriptable callScope, Scriptable thisObj, Object[] args) {
                scope.say(OldScope.position(cx), "'" + name + "' of this event does not exist in this version; the call is left out");
                return Undefined.INSTANCE;
            }
        };
    }

    public Object server() {
        return net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
    }

    public Object client() throws ReflectiveOperationException {
        return Class.forName("net.minecraft.client.Minecraft").getMethod("getInstance").invoke(null);
    }

    public boolean key(String which) {
        return Keys.down(which);
    }

    /** Client classes stay out of this one's own code. */
    private static final class Keys {
        static boolean down(String which) {
            return switch (which) {
                case "shift" -> net.minecraft.client.gui.screens.Screen.hasShiftDown();
                case "ctrl" -> net.minecraft.client.gui.screens.Screen.hasControlDown();
                default -> net.minecraft.client.gui.screens.Screen.hasAltDown();
            };
        }
    }

    /** Lets a script edit a tooltip as the list of anything it used to be; what it leaves there becomes text again. */
    public void lines(Context cx, List<Component> lines, Object handler) {
        List<Object> edited = new ArrayList<>(lines);
        scope.guard(handler).call(cx, scope.api, scope.api, new Object[] {cx.javaToJS(edited, scope.api)});
        List<Component> now = new ArrayList<>();
        for (Object o : edited) now.add(TextWrapper.wrap(cx, o));
        lines.clear();
        lines.addAll(now);
    }

    public String textJson(Component text) {
        return Component.Serializer.toJson(text, net.minecraft.core.HolderLookup.Provider.create(java.util.stream.Stream.empty()));
    }

    public String nbtText(Context cx, Object nbt) {
        CompoundTag tag = OldValues.nbtOf(cx, nbt);
        return tag == null ? "{}" : tag.toString();
    }

    public Chanced chanced(ItemStack stack, double chance) {
        return new Chanced(stack, chance);
    }

    public CompoundTag liveNbt(ItemStack stack) {
        return ItemStackNbt.hasTag(stack) ? ItemStackNbt.getOrCreateTag(stack) : null;
    }

    public boolean sameNbt(ItemStack a, ItemStack b) {
        return ItemStackNbt.compareNbt(ItemStackNbt.getTag(a), ItemStackNbt.getTag(b), false);
    }

    public CompoundTag saved(ItemStack stack) {
        return ItemStackNbt.save(stack, new CompoundTag());
    }

    public List<String> tagsOf(ItemStack stack) {
        return stack.getTags().map(t -> t.location().toString()).toList();
    }

    public boolean inTag(Context cx, ItemStack stack, String tag) {
        return stack.is(TagKey.create(Registries.ITEM, Identifier.parse(plainTag(cx, tag))));
    }

    public boolean blockInTag(Context cx, BlockState state, String tag) {
        return state.is(TagKey.create(Registries.BLOCK, Identifier.parse(plainTag(cx, tag))));
    }

    private static String plainTag(Context cx, String tag) {
        return OldValues.tagId(cx, tag.startsWith("#") ? tag.substring(1) : tag);
    }

    public CompoundTag fluidNbt(FluidStack stack) {
        var data = stack.get(DataComponents.CUSTOM_DATA);
        return data == null ? null : data.copyTag();
    }

    public FluidStack fluidWithNbt(Context cx, FluidStack stack, Object nbt) {
        FluidStack out = stack.copy();
        CompoundTag tag = OldValues.nbtOf(cx, nbt);
        if (tag != null) out.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        return out;
    }

    public List<FluidStack> allFluids() {
        return BuiltInRegistries.FLUID.stream().filter(f -> f != Fluids.EMPTY && f.isSource(f.defaultFluidState())).map(f -> new FluidStack(f, 1000)).toList();
    }

    public void explode(Level level, Entity by, double x, double y, double z, float strength, boolean fire, String mode) {
        level.explode(by, x, y, z, strength, fire, mode.equals("none") ? Level.ExplosionInteraction.NONE
                : mode.equals("mob") ? Level.ExplosionInteraction.MOB : mode.equals("tnt") ? Level.ExplosionInteraction.TNT : Level.ExplosionInteraction.BLOCK);
    }

    public ItemBuilder attribute(ItemBuilder item, String attribute, String name, double amount, String operation) {
        var holder = BuiltInRegistries.ATTRIBUTE.get(Identifier.parse(attribute)).orElse(null);
        if (holder == null) {
            scope.say(OldScope.position(scope.cx), "no attribute " + attribute);
            return item;
        }
        AttributeModifier.Operation op = switch (operation.toLowerCase(Locale.ROOT)) {
            case "multiply_base", "add_multiplied_base" -> AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
            case "multiply_total", "add_multiplied_total" -> AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL;
            default -> AttributeModifier.Operation.ADD_VALUE;
        };
        Identifier id = Identifier.fromNamespaceAndPath(item.id.getNamespace(), name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_./-]", "_"));
        ItemAttributeModifiers before = item.itemAttributeModifiers == null ? ItemAttributeModifiers.EMPTY : item.itemAttributeModifiers;
        item.itemAttributeModifiers = before.withModifierAdded(holder, new AttributeModifier(id, amount, op), EquipmentSlotGroup.ANY);
        return item;
    }

    public List<String> blockIds(BlockStatePredicate blocks) {
        return blocks.getBlockIds().stream().map(Identifier::toString).toList();
    }

    /** A block state written {@code mod:block[axis=y]}, as the JSON world generation files have; the block need not be registered yet. */
    public Map<String, Object> stateJson(Object state) {
        Object v = OldValues.unwrap(state);
        String s = v instanceof BlockState b ? net.minecraft.commands.arguments.blocks.BlockStateParser.serialize(b)
                : v instanceof net.minecraft.world.level.block.Block b ? BuiltInRegistries.BLOCK.getKey(b).toString() : String.valueOf(v);
        int at = s.indexOf('[');
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("Name", Identifier.parse(at < 0 ? s : s.substring(0, at)).toString());
        if (at >= 0) {
            Map<String, Object> properties = new LinkedHashMap<>();
            for (String p : s.substring(at + 1, s.length() - 1).split(",")) {
                String[] kv = p.split("=", 2);
                if (kv.length == 2) properties.put(kv[0].trim(), kv[1].trim());
            }
            out.put("Properties", properties);
        }
        return out;
    }

    /** The features of vanilla world generation that place an ore block. */
    public List<String> oreFeatures(String block) {
        String ore = block.replace("minecraft:", "").replace("deepslate_", "");
        List<String> paths = switch (ore) {
            case "coal_ore" -> List.of("ore_coal_upper", "ore_coal_lower");
            case "iron_ore" -> List.of("ore_iron_upper", "ore_iron_middle", "ore_iron_small");
            case "copper_ore" -> List.of("ore_copper", "ore_copper_large");
            case "gold_ore" -> List.of("ore_gold", "ore_gold_extra", "ore_gold_lower");
            case "redstone_ore" -> List.of("ore_redstone", "ore_redstone_lower");
            case "diamond_ore" -> List.of("ore_diamond", "ore_diamond_medium", "ore_diamond_large", "ore_diamond_buried");
            case "lapis_ore" -> List.of("ore_lapis", "ore_lapis_buried");
            case "emerald_ore" -> List.of("ore_emerald");
            case "nether_gold_ore" -> List.of("ore_gold_nether", "ore_gold_deltas");
            case "nether_quartz_ore" -> List.of("ore_quartz_nether", "ore_quartz_deltas");
            case "ancient_debris" -> List.of("ore_ancient_debris_large", "ore_debris_small");
            case "granite" -> List.of("ore_granite_upper", "ore_granite_lower");
            case "diorite" -> List.of("ore_diorite_upper", "ore_diorite_lower");
            case "andesite" -> List.of("ore_andesite_upper", "ore_andesite_lower");
            case "tuff", "dirt", "gravel", "clay", "magma_block", "soul_sand", "blackstone", "infested_stone" -> List.of(switch (ore) {
                case "magma_block" -> "ore_magma";
                case "infested_stone" -> "ore_infested";
                default -> "ore_" + ore;
            });
            default -> List.of();
        };
        return paths.stream().map(p -> "minecraft:" + p).toList();
    }

    // ---- recipe types without a description --------------------------------------------------------------------------------------------------------------

    public JsonElement ingredientJson(Context cx, Object o) {
        return Ingredient.CODEC.encodeStart(RegistryAccessContainer.of(cx).json(), IngredientWrapper.wrap(cx, OldValues.ingredient(cx, o, scope.callingBefore119(cx)))).getOrThrow();
    }

    /** Whether an installed KubeJS or add-on describes the arguments of this recipe type. */
    public boolean hasSchema(RecipesKubeEvent event, String id) {
        Identifier type = Identifier.tryParse(id);
        if (type == null) return false;
        var ns = event.recipeSchemaStorage.namespaces.get(type.getNamespace());
        var schema = ns == null ? null : ns.get(type.getPath());
        return schema != null && !(schema instanceof UnknownRecipeSchemaType);
    }

    /** The type a function of event.recipes makes, or null for a namespace. */
    public String recipeType(Object function) {
        return function instanceof dev.latvian.mods.kubejs.recipe.RecipeTypeFunction f ? f.idString : null;
    }

    public JsonObject recipeForm(String id) {
        return RecipeForms.get(id);
    }

    public KubeRecipe formed(Context cx, RecipesKubeEvent event, JsonObject form, Object args) {
        JsonObject json = new RecipeForms(this, cx).json(form, list(args));
        KubeRecipe recipe = custom(cx, event, json);
        RecipeForms.made(recipe, form);
        return recipe;
    }

    JsonElement plainJson(Context cx, Object o) {
        return json(cx, o);
    }

    // ---- files written later -----------------------------------------------------------------------------------------------------------------------------

    public void asset(Context cx, String id, Object content) {
        OldData.ASSETS.put(Identifier.parse(id + ".json"), json(cx, content));
    }

    private static Map<String, String> classNames;

    /** The 1.21.1 name of a class an old script loads: its own when it exists, else the loader's rename tables. */
    static synchronized String className(String name) {
        if (OldHost.class.getClassLoader().getResource(name.replace('.', '/') + ".class") != null) return name;
        if (classNames == null) {
            classNames = new HashMap<>();
            for (String table : List.of("mc-classes", "forge-curated-renames", "forge-event-renames", "forge-fml-renames")) read(table);
        }
        String now = classNames.get(name.replace('.', '/'));
        return now == null ? name : now.replace('/', '.');
    }

    private static void read(String table) {
        try {
            Class<?> loader = Class.forName("org.kylebeep.legacyconnector.loader.resource.DataConverter1201", false, OldHost.class.getClassLoader());
            try (InputStream in = loader.getResourceAsStream("/legacyconnector/forward/1.20.1/" + table + ".tsv")) {
                if (in == null) return;
                BufferedReader r = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8));
                for (String line; (line = r.readLine()) != null; ) {
                    String[] f = line.split("\t");
                    if (!line.startsWith("#") && f.length >= 2) classNames.putIfAbsent(f[0], f[1]);
                }
            }
        } catch (IOException | ClassNotFoundException e) {
            // the class is then reported missing by KubeJS itself
        }
    }
}
