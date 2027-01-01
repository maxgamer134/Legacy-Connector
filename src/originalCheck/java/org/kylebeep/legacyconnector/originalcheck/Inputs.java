package org.kylebeep.legacyconnector.originalcheck;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import java.util.function.Function;

/** Makes inputs for a parameter type: limits and awkward values first, random ones between them. The same seed gives the same inputs. */
final class Inputs {
    private static final String NBT = "net.minecraft.nbt.";
    private static final int[] INTS = {0, 1, -1, 2, -2, 3, 5, 6, 7, 15, 16, 17, -15, -16, -17, 31, 32, 63, 64, 255, 256, 1000, 65535, 65536, 30000000, -30000000, Integer.MAX_VALUE, Integer.MIN_VALUE};
    private static final double[] DOUBLES = {0, -0.0, 0.5, -0.5, 1, -1, 1.5, -1.5, 2, 1e-7, -1e-7, 0.999999, 15.999, Math.PI, -Math.PI, 90, 180, -180, 360, -540, 1e6, 3e7, -3e7, 1e12,
            Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.MAX_VALUE, Double.MIN_VALUE};
    private static final String[] STRINGS = {"", " ", "a", "stone", "Stone", "minecraft:stone", "Some Mod:Big Thing", "a:b:c", ":x", "x:", "\u00a7aGreen \u00a7lbold\u00a7r", "12", "-5", " 7 ", "1.5", "1e3", "0x10",
            "true", "NaN", "2147483648", "\u00fcml\u00e4ut \u6f22", "with \"quotes\" and \\", "line\nbreak", "tab\there", "{a:1b,b:[1,2],c:\"x\"}", "[]", "north", "NORTH", "red", "a\u0000b"};

    /** Members whose ints are sizes, places in a table or bit counts: the limits of int only fill the memory there, in both worlds. */
    private static final java.util.regex.Pattern SMALL = java.util.regex.Pattern.compile("IntIdentityHashBiMap|NonNullList\\.withSize|BitArray|Registry|ObjectIntIdentityMap|PacketBuffer"
            + "|Inventory(Basic|Crafting)|IntHashMap\\.<init>|NoiseGenerator|NoiseSampler|NibbleArray|PropertyInteger");
    /** Members that never end for a negative place. */
    private static final java.util.regex.Pattern NOT_NEGATIVE = java.util.regex.Pattern.compile("IntIdentityHashBiMap|Inventory(Basic|Crafting)|Registry|PropertyInteger|NoiseGenerator");

    /** What needs a running world: null, and only calls the original answers all the same are compared. */
    private static final java.util.regex.Pattern WORLDLY = java.util.regex.Pattern.compile("net\\.minecraft\\.(world\\.(World|WorldServer|Explosion|chunk\\.Chunk)|entity\\.(.*\\.)?(Entity|Inventory)\\w*"
            + "|tileentity\\.\\w+|inventory\\.Container|server\\..*|client\\..*|util\\.ITooltipFlag|stats\\..*)");
    /** Members that write into the list they are given. */
    private static final java.util.regex.Pattern FILLED = java.util.regex.Pattern.compile("\\.(addCollisionBox|getSub|addInformation|displayAll|addPotionTooltip|addCustomPotionEffectToList|addEnchantmentBooks)");
    /** Members that change their object: a registered one would stay changed for all later calls. */
    private static final java.util.regex.Pattern CHANGES = java.util.regex.Pattern.compile("\\.(set(?!BlockBounds(BasedOnState|ForItemRender))|disable|enable|add|register|genTerrainBlocks|genBiomeTerrain)\\w*\\(");

    private final Side original;
    final Registered registered;
    /** Set when null was given for something that needs a world. */
    boolean worldly;
    private boolean changes, subject, filled;
    private int turn;
    /** The item a member is called on. */
    private Expr holder;
    private boolean small, notNegative, noise, unit;
    private final Map<String, Function<Random, Expr>> own = new HashMap<>();
    private final Map<String, List<Object[]>> constructors = new HashMap<>();
    private final Map<String, List<Expr>> constants = new HashMap<>();

    Inputs(Side original) {
        this.original = original;
        this.registered = new Registered(original);
        nbt();
        own.put("java.util.Random", r -> Expr.random(r.nextInt(1000)));
        own.put("java.util.UUID", r -> Expr.of(r.nextInt(6) == 0 ? new UUID(0, 0) : new UUID(r.nextLong(), r.nextLong())));
        own.put("java.lang.String", r -> Expr.of(string(r)));
        own.put("java.lang.CharSequence", own.get("java.lang.String"));
        own.put("java.lang.Object", r -> switch (r.nextInt(4)) { case 0 -> Expr.of(null); case 1 -> Expr.of(r.nextInt(5)); default -> Expr.of(string(r)); });
        own.put("java.lang.Comparable", r -> Expr.of(string(r)));
        own.put("java.lang.Integer", r -> make("int", r));
        own.put("java.lang.Boolean", r -> make("boolean", r));
        own.put("com.mojang.authlib.GameProfile", r -> Expr.of(new com.mojang.authlib.GameProfile(new UUID(r.nextLong(), 5), "Player" + r.nextInt(9))));
        own.put("com.google.gson.JsonObject", r -> { String j = json(r); return Expr.expr(j, s -> com.google.gson.JsonParser.parseString(j).getAsJsonObject()); });
        own.put("com.google.gson.JsonArray", r -> { String j = r.nextBoolean() ? "[]" : "[1,\"a\"]"; return Expr.expr(j, s -> com.google.gson.JsonParser.parseString(j).getAsJsonArray()); });
        own.put("com.google.gson.JsonElement", r -> { String j = r.nextInt(3) == 0 ? "[1,\"a\"]" : r.nextInt(3) == 0 ? "\"7\"" : json(r); return Expr.expr(j, s -> com.google.gson.JsonParser.parseString(j)); });
        for (String t : new String[] {"net.minecraft.util.text.ITextComponent", "net.minecraft.util.IChatComponent"}) own.put(t, r -> component(t, r));
        // their constructors without a seed or an id draw one, another in each world
        for (String t : new String[] {"Improved", "Simplex"}) {
            String type = "net.minecraft.world.gen.NoiseGenerator" + t;
            own.put(type, r -> Expr.create(type, new String[] {"java.util.Random"}, Expr.random(r.nextInt(1000))));
        }
        own.put("net.minecraft.entity.ai.attributes.AttributeModifier", r -> Expr.create("net.minecraft.entity.ai.attributes.AttributeModifier",
                new String[] {"java.util.UUID", "java.lang.String", "double", "int"}, make("java.util.UUID", r), Expr.of("a" + string(r)), make("double", r), Expr.of(r.nextInt(3))));
        filled();
        game();
        String vector = "net.minecraft.util.Vec3", box = "net.minecraft.util.AxisAlignedBB"; // 1.7.10 makes them through a factory
        String[] three = {"double", "double", "double"}, six = {"double", "double", "double", "double", "double", "double"};
        own.put(vector, r -> Expr.call(vector, "createVectorHelper", three, make("double", r), make("double", r), make("double", r)));
        own.put(box, r -> Expr.call(box, "getBoundingBox", six, make("double", r), make("double", r), make("double", r), make("double", r), make("double", r), make("double", r)));
        String math = "net.minecraft.util.math.", noises = math + "noise."; // Beta 1.7.3 has the same factories under other names
        if (original.has(math + "Vec3d") && !original.has("net.minecraft.util.EnumFacing")) {
            own.put(math + "Vec3d", r -> Expr.call(math + "Vec3d", "create", three, make("double", r), make("double", r), make("double", r)));
            own.put(math + "Box", r -> Expr.call(math + "Box", "create", six, make("double", r), make("double", r), make("double", r), make("double", r), make("double", r), make("double", r)));
            betaNbt();
            for (String type : new String[] {"PerlinNoiseSampler", "SimplexNoiseSampler"}) {
                own.put(noises + type, r -> Expr.create(noises + type, new String[] {"java.util.Random"}, Expr.random(r.nextInt(1000))));
            }
        }
        String hit = "net.minecraft.util.MovingObjectPosition";
        own.put(hit, r -> Expr.create(hit, new String[] {"int", "int", "int", "int", vector}, make("int", r), make("int", r), make("int", r), make("int", r), make(vector, r)));
        String names = "net.minecraft.util.RegistryNamespaced";
        own.put(names, r -> {
            Expr e = Expr.create(names, new String[0]);
            for (int i = r.nextInt(5); i > 0; i--) e = e.then("addObject", new String[] {"int", "java.lang.String", "java.lang.Object"}, Expr.of(i * 3), Expr.of("key" + i), Expr.of(STRINGS[i]));
            return e;
        });
        // one for no entry at all never ends or divides by zero, in the original
        own.put("net.minecraft.util.IntIdentityHashBiMap", r -> Expr.create("net.minecraft.util.IntIdentityHashBiMap", new String[] {"int"}, Expr.of(2 + r.nextInt(40))));
        String properties = "net.minecraft.block.properties.Property";
        String[] name = {"java.lang.String"};
        own.put(properties + "Bool", r -> Expr.call(properties + "Bool", "create", name, Expr.of(string(r))));
        own.put(properties + "Direction", r -> Expr.call(properties + "Direction", "create", name, Expr.of(string(r))));
        own.put(properties + "Integer", r -> {
            int low = r.nextInt(4);
            return Expr.call(properties + "Integer", "create", new String[] {"java.lang.String", "int", "int"}, Expr.of(string(r)), Expr.of(low), Expr.of(low + 1 + r.nextInt(14)));
        });
        own.put("net.minecraft.network.PacketBuffer", r -> {
            byte[] b = new byte[r.nextInt(24)];
            r.nextBytes(b);
            if (b.length > 0 && r.nextBoolean()) b[0] = (byte) r.nextInt(8);
            return Expr.expr("PacketBuffer" + Arrays.toString(b), s -> s.type("net.minecraft.network.PacketBuffer").getConstructor(io.netty.buffer.ByteBuf.class)
                    .newInstance(io.netty.buffer.Unpooled.buffer().writeBytes(b)));
        });
    }

    private void game() {
        for (String t : new String[] {"net.minecraft.block.state.IBlockState", "net.minecraft.block.state.IBlockProperties"}) own.put(t, r -> registered.state(r, turn++));
        own.put("net.minecraft.world.IBlockAccess", r -> registered.view(r.nextInt(50)));
        String stack = "net.minecraft.item.ItemStack", item = "net.minecraft.item.Item";
        own.put(stack, r -> {
            // an item is asked about its own stacks
            Expr i = holder != null && r.nextInt(8) > 0 ? registered.held(holder) : null;
            if (i == null) i = registered.pickHeld(item, r.nextInt(3) == 0 ? turn++ : r.nextInt(1 << 20));
            // the layer turns a potion's number (1.8.9) into the tag 1.12.2 has for it, so none is asked for here
            int meta = r.nextInt(3) > 0 || i.show().endsWith(":potion") ? 0 : r.nextInt(16);
            Expr e = Expr.create(stack, new String[] {item, "int", "int"}, i, Expr.of(r.nextInt(6) == 0 ? r.nextInt(70) : 1 + r.nextInt(3)), Expr.of(meta));
            return r.nextInt(3) > 0 ? e : e.then("setTagCompound", new String[] {NBT + "NBTTagCompound"}, make(NBT + "NBTTagCompound", r));
        });
        String attributes = "net.minecraft.entity.ai.attributes.", ranged = attributes + "RangedAttribute", instance = attributes + "ModifiableAttributeInstance";
        for (String t : new String[] {"AttributeMap", "ServersideAttributeMap"}) own.put(attributes + t, r -> Expr.create(attributes + t, new String[0]));
        own.put(attributes + "AbstractAttributeMap", own.get(attributes + "AttributeMap"));
        own.put(attributes + "BaseAttributeMap", own.get(attributes + "ServersideAttributeMap"));
        own.put(attributes + "IAttribute", r -> {
            double low = r.nextInt(50), high = 50 + r.nextInt(50);
            return Expr.create(ranged, new String[] {attributes + "IAttribute", "java.lang.String", "double", "double", "double"}, Expr.of(null), Expr.of("generic." + string(r)),
                    Expr.of((low + high) / 2), Expr.of(low), Expr.of(high));
        });
        own.put(instance, r -> {
            String map = attributes + (original.has(attributes + "AttributeMap") ? "AbstractAttributeMap" : "BaseAttributeMap");
            Expr e = Expr.create(instance, new String[] {map, attributes + "IAttribute"}, make(map, r), make(attributes + "IAttribute", r));
            if (r.nextBoolean()) e = e.then("setBaseValue", new String[] {"double"}, make("double", r));
            for (int i = r.nextInt(4); i > 0; i--) e = e.then("applyModifier", new String[] {attributes + "AttributeModifier"}, make(attributes + "AttributeModifier", r));
            return e;
        });
        // 1.7.10: a number that is an effect; the others only show that the original looks nothing up before it needs it
        if (original.has("net.minecraft.potion.Potion") && !original.has("net.minecraft.potion.PotionType")) {
            String effect = "net.minecraft.potion.PotionEffect";
            own.put(effect, r -> Expr.create(effect, new String[] {"int", "int", "int", "boolean"}, Expr.of(1 + r.nextInt(23)), Expr.of(r.nextInt(3) == 0 ? r.nextInt(40000) : r.nextInt(200)),
                    Expr.of(r.nextInt(6)), Expr.of(r.nextBoolean())));
        }
        String tab = "net.minecraft.world.WorldType", biome = "net.minecraft.world.biome.BiomeGenBase", ingredient = "net.minecraft.item.crafting.Ingredient", property = "net.minecraft.block.properties.PropertyEnum";
        own.put(tab, r -> Expr.constant(tab, new String[] {"DEFAULT", "FLAT", "LARGE_BIOMES", "AMPLIFIED"}[r.nextInt(4)]));
        if (original.has(biome)) own.put(biome, r -> subject ? null : Expr.call(biome, "getBiome", new String[] {"int"}, Expr.of(r.nextInt(40))));
        own.put(ingredient, r -> {
            Expr[] stacks = new Expr[1 + r.nextInt(3)];
            for (int i = 0; i < stacks.length; i++) stacks[i] = make(stack, r);
            return Expr.call(ingredient, "fromStacks", new String[] {stack + "[]"}, Expr.array(stack, stacks));
        });
        own.put(property, r -> Expr.call(property, "create", new String[] {"java.lang.String", "java.lang.Class"}, Expr.of("facing"), make("java.lang.Class", r)));
        own.put("java.lang.Class", r -> Expr.expr("EnumFacing.class", side -> side.type("net.minecraft.util.EnumFacing")));
        own.put("java.lang.Enum", r -> make("net.minecraft.util.EnumFacing", r));
        own.put("java.lang.Long", r -> make("long", r));
        for (String[] one : new String[][] {{"FurnaceRecipes", "smelting"}, {"FurnaceRecipes", "instance"}, {"CraftingManager", "getInstance"}}) {
            String type = "net.minecraft.item.crafting." + one[0];
            try {
                original.type(type).getMethod(one[1]);
                own.put(type, r -> Expr.call(type, one[1], new String[0]));
            } catch (ReflectiveOperationException e) {
                // the other version's name
            }
        }
        own.put("java.util.Map", r -> {
            boolean numbers = original.has("net.minecraft.potion.PotionHelper") && !original.has("net.minecraft.potion.PotionType");
            Expr[] k = new Expr[r.nextInt(4)], v = new Expr[k.length];
            for (int i = 0; i < k.length; i++) {
                k[i] = numbers ? Expr.of(new int[] {0, 1, 7, 16, 32, 34, 35, 48}[r.nextInt(8)]) : make("net.minecraft.enchantment.Enchantment", r);
                if (k[i] == null) return null;
                v[i] = Expr.of(1 + r.nextInt(5));
            }
            return Expr.expr("map" + Expr.show(k) + Expr.show(v), side -> {
                Map<Object, Object> m = new java.util.LinkedHashMap<>();
                for (int i = 0; i < k.length; i++) m.put(k[i].in(side), v[i].in(side));
                return m;
            });
        });
        String grid = "net.minecraft.inventory.InventoryCrafting";
        own.put(grid, r -> {
            worldly = true;
            // without a container: the slot is filled before the container is told, which both do without
            int size = 2 + r.nextInt(2);
            Expr e = Expr.create(grid, new String[] {"net.minecraft.inventory.Container", "int", "int"}, Expr.of(null), Expr.of(size), Expr.of(size));
            int one = r.nextInt(1 << 20);
            for (int k = 0; k < size * size; k++) if (r.nextInt(3) > 0) {
                Expr s = Expr.create(stack, new String[] {item, "int", "int"}, registered.pickHeld(item, r.nextInt(4) == 0 ? r.nextInt(1 << 20) : one), Expr.of(1), Expr.of(0));
                int slot = k;
                Expr before = e;
                e = Expr.expr(before.show() + "[" + slot + "]=" + s.show(), side -> {
                    Object g = before.in(side);
                    var m = side.type(grid).getMethod("setInventorySlotContents", int.class, side.type(stack));
                    m.setAccessible(true);
                    Object value = s.in(side);
                    try {
                        Expr.invoke(() -> m.invoke(g, slot, value));
                    } catch (NullPointerException x) {
                        // the missing container
                    }
                    return g;
                });
            }
            return e;
        });
    }

    /** How many calls it takes to ask everything registered at least twice. */
    int calls(String receiver, int usual) {
        if (receiver == null) return usual;
        String of = receiver.contains(".IBlock") ? "net.minecraft.block.Block" : receiver;
        return registered.kind(of).isEmpty() ? usual : Math.max(usual, 2 * registered.keys(of).size());
    }

    /** Objects with something in them; an empty map or style answers nothing. */
    private void filled() {
        String map = "net.minecraft.util.IntHashMap";
        own.put(map, r -> {
            Expr e = Expr.create(map, new String[0]);
            for (int i = r.nextInt(30); i > 0; i--) e = e.then("addKey", new String[] {"int", "java.lang.Object"}, Expr.of(r.nextInt(3) == 0 ? r.nextInt() : r.nextInt(40)), Expr.of(string(r)));
            return e;
        });
        String registry = "net.minecraft.util.registry.Registry";
        String[] pair = {"java.lang.Object", "java.lang.Object"};
        own.put(registry + "Simple", r -> {
            Expr e = Expr.create(registry + "Simple", new String[0]);
            for (int i = r.nextInt(5); i > 0; i--) e = e.then("putObject", pair, Expr.of(string(r)), Expr.of("value " + i));
            return e;
        });
        own.put(registry + "Namespaced", r -> {
            Expr e = Expr.create(registry + "Namespaced", new String[0]);
            for (int i = r.nextInt(5); i > 0; i--) e = e.then("register", new String[] {"int", "java.lang.Object", "java.lang.Object"}, Expr.of(i * 3), Expr.of("key" + i), Expr.of(STRINGS[i]));
            return e;
        });
        String list = "net.minecraft.util.NonNullList";
        own.put(list, r -> filled ? Expr.call(list, "create", new String[0]) : Expr.call(list, "withSize", new String[] {"int", "java.lang.Object"}, Expr.of(r.nextInt(6)), Expr.of(string(r))));
        for (String text : new String[] {"net.minecraft.util.text.", "net.minecraft.util."}) {
            boolean old = text.endsWith("util.");
            String style = text + (old ? "ChatStyle" : "Style"), colour = text + (old ? "EnumChatFormatting" : "TextFormatting");
            own.put(style, r -> {
                Expr e = Expr.create(style, new String[0]);
                if (r.nextInt(4) == 0) return e;
                if (r.nextBoolean()) e = e.then("setColor", new String[] {colour}, Expr.constant(colour, new String[] {"RED", "BLUE", "BLACK", "WHITE"}[r.nextInt(4)]));
                for (String flag : new String[] {"setBold", "setItalic", "setStrikethrough", "setUnderlined", "setObfuscated"}) {
                    if (r.nextInt(3) == 0) e = e.then(flag, new String[] {"java.lang.Boolean"}, Expr.of(r.nextBoolean()));
                }
                if (!old && r.nextInt(3) == 0) e = e.then("setInsertion", new String[] {"java.lang.String"}, Expr.of(string(r)));
                return e;
            });
        }
    }

    /** NBT as text, right and wrong. */
    private static final String[] TAGS = {"{}", "{a:1b}", "{a:1,b:2s,c:3L,d:1.5f,e:2.5d,f:0.5}", "{a:[1,2,3]}", "{a:[I;1,2,3]}", "{a:[B;1b,2b]}", "{a:[L;1L]}", "{a:{b:{c:\"x y\"}}}", "{\"a b\":1}", "{a:text}",
            "{a:\"with \\\"quotes\\\"\"}", "{a:true,b:false}", "{a:[{b:1},{b:2}]}", "{a:-5,b:+7,c:1e3}", "{a:1", "a:1}", "{a}", "{a:}", "{a:[1,\"x\"]}", "{ a : 1 , b : 2 }", "{a:1}x", "{a:'x'}", "{a:128b}", "{a:[]}",
            "{0:\"x\",1:\"y\"}", "{a:minecraft:stone}", "{id:\"minecraft:stone\",Count:1b,Damage:0s}", "{a:[0:1,1:2]}", "{a:\"\"}", "{a:99999999999}", "[1,2]", "{a:1,}", "{a:.5}", "{a:5.}", "{:1}"};

    void own(String type, Function<Random, Expr> maker) {
        own.put(type, maker);
    }

    static String string(Random r) {
        return STRINGS[r.nextInt(STRINGS.length)];
    }

    private static String json(Random r) {
        String[] v = {"1", "-2.5", "\"text\"", "true", "null", "[1,2]", "{\"b\":3}", "\"12\""};
        return "{\"a\":" + v[r.nextInt(v.length)] + ",\"name\":" + v[r.nextInt(v.length)] + ",\"12\":" + v[r.nextInt(v.length)] + "}";
    }

    private Expr component(String type, Random r) {
        String text = type.endsWith("IChatComponent") ? "net.minecraft.util.ChatComponentText" : "net.minecraft.util.text.TextComponentString";
        String[] one = {"java.lang.String"};
        Expr e = Expr.create(text, one, Expr.of(string(r)));
        if (r.nextInt(3) == 0) {
            String style = type.endsWith("IChatComponent") ? "net.minecraft.util.ChatStyle" : "net.minecraft.util.text.Style";
            e = e.then(type.endsWith("IChatComponent") ? "setChatStyle" : "setStyle", new String[] {style}, make(style, r));
        }
        for (int i = r.nextInt(3); i > 0; i--) e = e.then("appendText", one, Expr.of(string(r)));
        return e;
    }

    private void nbt() {
        Map<String, String> plain = Map.of("Byte", "byte", "Short", "short", "Int", "int", "Long", "long", "Float", "float", "Double", "double", "String", "java.lang.String",
                "ByteArray", "byte[]", "IntArray", "int[]");
        plain.forEach((k, p) -> own.put(NBT + "NBTTag" + k, r -> Expr.create(NBT + "NBTTag" + k, new String[] {p}, make(p, r))));
        own.put(NBT + "NBTTagCompound", r -> compound(r, 2));
        own.put(NBT + "NBTTagList", r -> list(r, 2));
        own.put(NBT + "NBTBase", r -> tag(r, 2));
        own.put(NBT + "NBTBase$NBTPrimitive", r -> tag(r, 0));
        own.put(NBT + "NBTPrimitive", r -> tag(r, 0));
    }

    /** Beta's: one method to write each kind, and lists without a check. */
    private void betaNbt() {
        String element = NBT + "NbtElement", compound = NBT + "NbtCompound", list = NBT + "NbtList";
        String[] kinds = {"Byte", "Short", "Int", "Long", "Float", "Double", "String", "ByteArray"}, types = {"byte", "short", "int", "long", "float", "double", "java.lang.String", "byte[]"};
        for (int i = 0; i < kinds.length; i++) {
            String[] type = {types[i]};
            String kind = NBT + "Nbt" + kinds[i];
            own.put(kind, r -> Expr.create(kind, type, make(type[0], r)));
        }
        own.put(element, r -> make(NBT + "Nbt" + kinds[r.nextInt(kinds.length)], r));
        own.put(list, r -> {
            Expr e = Expr.create(list, new String[0]);
            String kind = r.nextInt(5) == 0 ? compound : NBT + "Nbt" + kinds[r.nextInt(kinds.length)];
            for (int i = r.nextInt(4); i > 0; i--) e = e.then("add", new String[] {element}, make(kind, r));
            return e;
        });
        own.put(compound, r -> {
            Expr e = Expr.create(compound, new String[0]);
            for (int i = r.nextInt(4); i > 0; i--) {
                int k = r.nextInt(kinds.length + 1);
                e = k == kinds.length ? e.then("put", new String[] {"java.lang.String", element}, make("java.lang.String", r), make(r.nextBoolean() ? list : compound, r))
                        : e.then("put" + kinds[k], new String[] {"java.lang.String", types[k]}, make("java.lang.String", r), make(types[k], r));
            }
            return e;
        });
    }

    private Expr tag(Random r, int depth) {
        String[] kinds = {"Byte", "Short", "Int", "Long", "Float", "Double", "String", "ByteArray", "IntArray", "Compound", "List"};
        String k = kinds[r.nextInt(depth == 0 ? 6 : kinds.length)];
        return k.equals("Compound") ? compound(r, depth) : k.equals("List") ? list(r, depth) : make(NBT + "NBTTag" + k, r);
    }

    private Expr compound(Random r, int depth) {
        String[] put = {"java.lang.String", NBT + "NBTBase"};
        Expr e = Expr.create(NBT + "NBTTagCompound", new String[0]);
        for (int i = r.nextInt(4); i > 0; i--) e = e.then("setTag", put, Expr.of(string(r)), tag(r, depth - 1));
        return e;
    }

    private Expr list(Random r, int depth) {
        Expr e = Expr.create(NBT + "NBTTagList", new String[0]);
        long kind = r.nextLong();
        for (int i = r.nextInt(4); i > 0; i--) {
            // one kind of element per list, as the old game demands (now and then another, which it refuses)
            Random k = new Random(kind);
            Expr t = r.nextInt(12) == 0 ? tag(r, depth - 1) : tag(k, depth - 1);
            e = e.then("appendTag", new String[] {NBT + "NBTBase"}, t);
        }
        return e;
    }

    /** The next inputs are for this member. */
    void member(String key) {
        turn = 0;
        holder = null;
        changes = CHANGES.matcher(key).find();
        small = SMALL.matcher(key).find();
        notNegative = NOT_NEGATIVE.matcher(key).find();
        unit = key.contains("locateBiome") || key.contains("Biome.getBiome(double"); // a temperature and a rainfall
        noise = key.contains("NoiseGenerator") || key.contains("NoiseSampler");
        // few keys, so that a compound often has the one that is asked for
        if (key.contains(".NbtCompound.")) own.put("java.lang.String", r -> Expr.of(STRINGS[r.nextInt(4)]));
        else own.put("java.lang.String", key.contains("JsonToNBT") ? r -> Expr.of(TAGS[r.nextInt(TAGS.length)]) : r -> Expr.of(string(r)));
        // what the lists of this member hold
        String element = key.contains("WeightedRandom") ? "net.minecraft.util.WeightedRandom$Item" : key.contains("NBTTagByteArray") ? "byte" : key.contains("NBTTagIntArray") ? "int"
                : key.contains("PropertyDirection") || key.contains("PropertyEnum") ? "net.minecraft.util.EnumFacing" : key.contains("ShapelessRecipes") ? "net.minecraft.item.ItemStack"
                : key.contains("PotionUtils.") || key.contains("PotionHelper.") ? "net.minecraft.potion.PotionEffect" : null;
        filled = FILLED.matcher(key).find();
        for (String t : new String[] {"java.util.List", "java.util.Collection"}) {
            if (filled) own.put(t, r -> Expr.list());
            else if (element == null) own.remove(t);
            else own.put(t, r -> {
                Expr[] e = new Expr[r.nextInt(5)];
                for (int i = 0; i < e.length; i++) e[i] = element.endsWith("$Item") ? Expr.create(element, new String[] {"int"}, Expr.of(r.nextInt(20))) : make(element, r);
                return Expr.list(e);
            });
        }
    }

    /** The object a member is called on, or null when none can be made: a new one for a member that changes it. */
    Expr receiver(String type, Random r) {
        subject = changes;
        holder = null;
        try {
            // nothing but the fixed sources is public
            if (changes && type.equals("net.minecraft.util.DamageSource")) return Expr.create(type, new String[] {"java.lang.String"}, Expr.of(string(r)));
            // one for the whole game; the tables of a new one are the game's own again
            if (changes && type.equals("net.minecraft.item.crafting.FurnaceRecipes")) return Expr.create(type, new String[0]);
            Expr out = make(type, r);
            if (out != null && registered.kind(type).equals("net.minecraft.item.Item")) holder = out;
            return out;
        } finally {
            subject = false;
        }
    }

    /** An input for a parameter of this type, or null when none can be made. */
    Expr make(String type, Random r) {
        return make(type, r, 0);
    }

    private Expr make(String type, Random r, int depth) {
        Function<Random, Expr> maker = own.get(type);
        if (maker != null) return maker.apply(r);
        if (WORLDLY.matcher(type).matches()) {
            worldly = true;
            return Expr.of(null);
        }
        if (Side.isGame(type) && !type.endsWith("[]")) {
            List<Expr> all = constants.computeIfAbsent("registered " + type, t -> { List<Expr> c = registered.constants(type); return c == null ? List.of() : c; });
            if (!all.isEmpty() && !(subject && depth == 0)) return all.get(r.nextInt(all.size()));
            if (!registered.kind(type).isEmpty() && !(subject && depth == 0)) return registered.pick(type, depth == 0 ? turn++ : r.nextInt(1 << 20));
            if (type.equals("net.minecraft.block.Block")) return Expr.create(type, new String[] {"net.minecraft.block.material.Material"}, make("net.minecraft.block.material.Material", r, 1));
        }
        switch (type) {
            case "int": return Expr.of(integer(r));
            case "long": return Expr.of(r.nextInt(3) == 0 ? r.nextLong() : r.nextInt(3) == 0 ? (r.nextBoolean() ? Long.MAX_VALUE : Long.MIN_VALUE) : (long) integer(r));
            case "short": return Expr.of((short) integer(r));
            case "byte": return Expr.of((byte) integer(r));
            case "char": return Expr.of(r.nextInt(3) == 0 ? "\u00a7\u0000\n\u007f \u00ff".charAt(r.nextInt(6)) : (char) (32 + r.nextInt(100)));
            case "boolean": return Expr.of(r.nextBoolean());
            case "double": return Expr.of(real(r));
            case "float": return Expr.of((float) real(r));
            default: break;
        }
        // the noise generators write into an array large enough, or make one when there is none
        if (noise && type.equals("double[]")) return r.nextInt(3) == 0 ? Expr.of(null) : Expr.expr("double[512]", x -> new double[512]);
        if (type.endsWith("[]")) {
            Expr[] e = new Expr[new int[] {0, 1, 3, 4, 16}[r.nextInt(5)]];
            for (int i = 0; i < e.length; i++) if ((e[i] = make(type.substring(0, type.length() - 2), r, depth + 1)) == null) return null;
            return Expr.array(type.substring(0, type.length() - 2), e);
        }
        if (!Side.isGame(type) || depth > 5) return null;
        List<Expr> named = constants(type);
        if (!named.isEmpty()) return named.get(r.nextInt(named.size()));
        List<Object[]> all = constructors(type);
        int start = all.isEmpty() ? 0 : r.nextInt(all.size());
        for (int attempt = 0; attempt < all.size(); attempt++) {
            Object[] c = all.get((start + attempt) % all.size());
            boolean outer = small;
            small |= SMALL.matcher(type + ".<init>").find();
            Expr[] args = arguments((String[]) c[0], r, depth + 1);
            small = outer;
            if (args != null) return Expr.create(type, (String[]) c[0], args);
        }
        return null;
    }

    Expr[] arguments(String[] types, Random r, int depth) {
        Expr[] out = new Expr[types.length];
        for (int i = 0; i < out.length; i++) if ((out[i] = make(types[i], r, depth)) == null) return null;
        return out;
    }

    private int integer(Random r) {
        if (noise) return 1 + r.nextInt(7);
        if (small) return r.nextInt(10) == 0 && !notNegative ? -1 : r.nextInt(r.nextBoolean() ? 6 : 65);
        return switch (r.nextInt(4)) { case 0 -> r.nextInt(); case 1, 2 -> r.nextInt(201) - 100; default -> INTS[r.nextInt(INTS.length)]; };
    }

    private double real(Random r) {
        if (unit) return r.nextInt(3) == 0 ? r.nextInt(64) / 63.0 : r.nextDouble();
        return switch (r.nextInt(5)) { case 0 -> r.nextGaussian() * 1e5; case 1 -> r.nextGaussian(); case 2, 3 -> r.nextGaussian() * 100; default -> DOUBLES[r.nextInt(DOUBLES.length)]; };
    }

    private List<Expr> constants(String type) {
        return constants.computeIfAbsent(type, t -> {
            List<Expr> out = new ArrayList<>();
            try {
                Class<?> c = original.type(t);
                if (c.isEnum()) for (Field f : c.getFields()) if (f.isEnumConstant()) out.add(Expr.constant(t, f.getName()));
            } catch (ClassNotFoundException e) {
                // not in this version
            }
            return out;
        });
    }

    private List<Object[]> constructors(String type) {
        return constructors.computeIfAbsent(type, t -> {
            List<Object[]> out = new ArrayList<>();
            try {
                Class<?> c = original.type(t);
                if (Modifier.isAbstract(c.getModifiers())) return out;
                for (Constructor<?> k : c.getConstructors()) {
                    String[] p = Arrays.stream(k.getParameterTypes()).map(original::nameOf).toArray(String[]::new);
                    if (!Arrays.asList(p).contains(t)) out.add(new Object[] {p});
                }
                out.sort(java.util.Comparator.comparing(a -> String.join(",", (String[]) a[0])));
            } catch (ClassNotFoundException e) {
                // not in this version
            }
            return out;
        });
    }
}
