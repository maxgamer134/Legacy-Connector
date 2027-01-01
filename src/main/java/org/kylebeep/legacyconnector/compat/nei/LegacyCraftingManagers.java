package org.kylebeep.legacyconnector.compat.nei;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import legacyconnector.v1_7_10.codechicken.nei.NEIServerUtils;
import legacyconnector.v1_7_10.codechicken.nei.PositionedStack;
import legacyconnector.v1_7_10.codechicken.nei.recipe.TemplateRecipeHandler;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.CraftingManager;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.IRecipe;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapedRecipes;
import legacyconnector.v1_7_10.net.minecraft.item.crafting.ShapelessRecipes;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapedOreRecipe;
import legacyconnector.v1_7_10.net.minecraftforge.oredict.ShapelessOreRecipe;
import net.neoforged.fml.ModList;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Legacy mods' own crafting tables. A mod with a special workbench copied vanilla's {@code CraftingManager}: a class holding a list of
 * {@code IRecipe}s, a {@code findMatchingRecipe(InventoryCrafting, World)} lookup and a {@code getRecipeList()} (often a bigger grid). Many
 * never had an NEI handler, so their recipes were only in their manuals. Each such manager becomes an NEI recipe handler here (and through
 * the NEI bridge a JEI or EMI category): the recipes on a grid as big as the biggest one, the mod's machine as catalyst (matched by name).
 * A manager an NEI handler of the mod already reads is left to that handler.
 */
public final class LegacyCraftingManagers {
    private static final Logger LOG = LoggerFactory.getLogger("LegacyConnector/CraftingManagers");
    /** {@code (InventoryCrafting, World) -> ItemStack}, under any package (the shim's or a 1.6.4 one). */
    private static final Pattern LOOKUP = Pattern.compile("\\(L[^;]*/inventory/InventoryCrafting;L[^;]*/world/World;\\)L[^;]*/item/ItemStack;");
    private static final String LIST = "Ljava/util/List;";
    /** A recipe holder's lookup: it is handed the list to search ({@code findMatchingRecipe(List, InventoryCrafting, World)}). */
    private static final Pattern LIST_LOOKUP = Pattern.compile("\\(Ljava/util/(Array)?List;L[^;]*/inventory/InventoryCrafting;L[^;]*/world/World;\\)L[^;]*/item/ItemStack;");
    private static boolean registered;

    private LegacyCraftingManagers() {}

    /** Finds the managers and registers their handlers (once, from {@link NeiBridge#loadConfigs()}). */
    static synchronized void register() {
        if (registered) return;
        registered = true;
        long start = System.nanoTime();
        List<byte[]> handlerBytes = null;
        int scanned = 0;
        List<String> found = new ArrayList<>();
        List<Class<?>> machines = new ArrayList<>();
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        for (var file : ModList.get().getModFiles()) {
            if (!mayHoldManagers(file)) continue;
            for (var data : file.getFile().getScanResult().getClasses()) {
                String name = data.clazz().getClassName();
                if (name.startsWith("net.minecraft.") || name.startsWith("legacyconnector.") || name.startsWith("org.kylebeep.")
                        || name.startsWith("java")) continue;
                String simple = name.substring(name.lastIndexOf('.') + 1).toLowerCase(Locale.ROOT);
                if (!simple.contains("craft") && !simple.contains("recipe") && !simple.contains("manager")) continue;
                byte[] bytes;
                try {
                    java.nio.file.Path p = file.getFile().findResource(name.replace('.', '/') + ".class");
                    if (!java.nio.file.Files.isRegularFile(p)) continue;
                    bytes = java.nio.file.Files.readAllBytes(p);
                } catch (Exception e) {
                    continue;
                }
                scanned++;
                int kind = looksLikeManager(bytes);
                if (kind == 0) {
                    if (LegacyMachineRecipes.looksLikeMachine(bytes)) {
                        try {
                            machines.add(Class.forName(name, true, loader));
                        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                            LOG.debug("Machine recipes {} could not be loaded: {}", name, e.toString());
                        }
                    }
                    continue;
                }
                try {
                    Class<?> type = Class.forName(name, true, loader);
                    if (kind == 2) {
                        if (handlerBytes == null) handlerBytes = handlerBytes();
                        if (readByHandler(type, handlerBytes)) continue;
                        registerHolder(type, found);
                        continue;
                    }
                    List<?> recipes = recipeList(type);
                    if (recipes == null || recipes.isEmpty()) continue;
                    if (CraftingManager.getInstance().mcc$isGames(recipes)) continue; // vanilla's own list: JEI has it
                    if (handlerBytes == null) handlerBytes = handlerBytes();
                    if (readByHandler(type, handlerBytes)) {
                        LOG.debug("{} has an NEI handler of its own", name);
                        continue;
                    }
                    Handler h = new Handler(type);
                    if (h.specs().isEmpty()) continue;
                    NeiBridge.registerCraftingHandler(h);
                    found.add(name + " (" + h.specs().size() + " recipes, " + h.grid + "x" + h.grid + ")");
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LOG.debug("Crafting manager {} could not be read: {}", name, e.toString());
                }
            }
        }
        if (!machines.isEmpty()) {
            // a mod that ships NEI handlers shows its machines there
            java.util.Set<Object> modsWithHandlers = new java.util.HashSet<>();
            for (TemplateRecipeHandler h : NeiBridge.templateHandlers()) {
                String n = NeiHandlers.ownClass(h).getName();
                if (!n.startsWith("org.kylebeep.") && !n.startsWith("legacyconnector.")) modsWithHandlers.add(LegacyMachineRecipes.modOf(NeiHandlers.ownClass(h)));
            }
            LegacyMachineRecipes.register(machines, modsWithHandlers, found);
        }
        LOG.info("{} legacy crafting manager(s) shown as recipe categories ({} classes looked at, {} ms): {}", found.size(), scanned,
                (System.nanoTime() - start) / 1_000_000L, found);
    }

    /**
     * Whether a mod file can hold a legacy crafting manager: a manager is written against the shim's crafting classes, so only a jar the loader
     * translated for a shim-hosted version can have one. A native mod and a jar whose every mod is hosted in place (1.13 and newer) are not read:
     * in a large modern pack the scan read thousands of their classes from the jars on the render thread while JEI started (about 7 s for no
     * result). A translated jar with a mod the layer has no record of (a legacy library) is still read.
     */
    private static boolean mayHoldManagers(net.neoforged.neoforgespi.language.IModFileInfo file) {
        if (!org.kylebeep.legacyconnector.core.pack.ModernizedTextures.isTranslated(file.getFile().getFilePath())) return false;
        if (file.getMods().isEmpty()) return true;
        for (var info : file.getMods()) {
            var record = org.kylebeep.legacyconnector.core.LegacyMods.find(info.getModId());
            if (record == null || !org.kylebeep.legacyconnector.core.LegacyMods.hostedInPlace(record.version)) return true;
        }
        return false;
    }

    /** A crafting lookup ({@code (InventoryCrafting, World) -> ItemStack}) and a recipe list (a getter or a static field). */
    private static int looksLikeManager(byte[] bytes) {
        boolean[] seen = new boolean[4];
        new ClassReader(bytes).accept(new ClassVisitor(Opcodes.ASM9) {
            @Override
            public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
                // an IRecipe itself has the lookup's shape (matches / getCraftingResult take the grid), never a list of them
                if ((access & Opcodes.ACC_INTERFACE) != 0) seen[2] = true;
                if (interfaces != null) for (String i : interfaces) if (i.endsWith("/item/crafting/IRecipe")) seen[2] = true;
            }

            @Override
            public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
                if ((access & Opcodes.ACC_STATIC) != 0 && (LIST.equals(descriptor) || "Ljava/util/ArrayList;".equals(descriptor))) seen[1] = true;
                return null;
            }

            @Override
            public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
                if (LOOKUP.matcher(descriptor).matches()) seen[0] = true;
                if ((access & Opcodes.ACC_STATIC) != 0 && LIST_LOOKUP.matcher(descriptor).matches()) seen[3] = true;
                if (("()" + LIST).equals(descriptor)) seen[1] = true;
                return null;
            }
        }, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
        if (seen[2] || !seen[1]) return 0;
        return seen[0] ? 1 : seen[3] ? 2 : 0;
    }

    /**
     * A recipe holder: a class keeping several static recipe lists (one per table: a faction's or a tier's workbench) and a static lookup
     * that is handed one of them. Each list of recipes becomes a category of its own, titled after the field.
     */
    private static void registerHolder(Class<?> type, List<String> found) throws IllegalAccessException {
        java.util.Set<Object> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        // every recipe once, with the lists (tables) holding it: one handler per set of tables, so a recipe several tables share shows once
        Map<String, Spec> byKey = new java.util.LinkedHashMap<>();
        Map<String, List<Field>> holders = new HashMap<>();
        for (Field f : type.getDeclaredFields()) {
            if (!Modifier.isStatic(f.getModifiers()) || !List.class.isAssignableFrom(f.getType())) continue;
            f.setAccessible(true);
            if (!(f.get(null) instanceof List<?> l) || l.isEmpty() || !holdsRecipes(l) || !seen.add(l)) continue;
            if (CraftingManager.getInstance().mcc$isGames(l)) continue;
            for (Spec s : readSpecs(type, l)) {
                String key = exactKey(s);
                byKey.putIfAbsent(key, s);
                List<Field> in = holders.computeIfAbsent(key, k -> new ArrayList<>());
                if (!in.contains(f)) in.add(f);
            }
        }
        Map<List<Field>, List<Spec>> groups = new java.util.LinkedHashMap<>();
        for (var e : byKey.entrySet()) groups.computeIfAbsent(holders.get(e.getKey()), k -> new ArrayList<>()).add(e.getValue());
        for (var g : groups.entrySet()) {
            Handler h = new Handler(type, List.copyOf(g.getKey()), List.copyOf(g.getValue()));
            NeiBridge.registerCraftingHandler(h);
            found.add(type.getName() + "." + h.mcc$ownerPart() + " (" + h.specs().size() + " recipes, " + h.grid + "x" + h.grid + ")");
        }
    }

    /** A recipe exactly: its shape, cells in order and result (two tables' copies of one recipe have the same key). */
    static String exactKey(Spec s) {
        StringBuilder b = new StringBuilder().append(s.width()).append('x').append(s.height()).append(':');
        for (Object c : s.cells()) {
            if (c == null) b.append('_');
            else if (c instanceof ItemStack st) b.append(stackKey(st));
            else if (c instanceof java.util.Collection<?> options) {
                Object first = options.isEmpty() ? null : options.iterator().next();
                b.append('L').append(first instanceof ItemStack st ? stackKey(st) : String.valueOf(first));
            } else b.append(c);
            b.append(',');
        }
        return b.append('=').append(stackKey(s.output())).append('x').append(ItemStack.mcc$get$stackSize(s.output())).toString();
    }

    /** The manager's recipe list: its getter (static, or on the instance it keeps), else its static list field. */
    private static List<?> recipeList(Class<?> type) throws ReflectiveOperationException {
        Object instance = null;
        for (Field f : type.getDeclaredFields()) {
            if (Modifier.isStatic(f.getModifiers()) && f.getType() == type) {
                f.setAccessible(true);
                instance = f.get(null);
                if (instance != null) break;
            }
        }
        if (instance == null) {
            for (Method m : type.getDeclaredMethods()) {
                if (Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 0 && m.getReturnType() == type) {
                    m.setAccessible(true);
                    instance = m.invoke(null);
                    if (instance != null) break;
                }
            }
        }
        List<?> best = null;
        for (Method m : type.getDeclaredMethods()) {
            if (m.getParameterCount() != 0 || !List.class.isAssignableFrom(m.getReturnType())) continue;
            boolean isStatic = Modifier.isStatic(m.getModifiers());
            if (!isStatic && instance == null) continue;
            m.setAccessible(true);
            Object list = m.invoke(isStatic ? null : instance);
            if (list instanceof List<?> l && holdsRecipes(l) && (best == null || m.getName().toLowerCase(Locale.ROOT).contains("recipe"))) best = l;
        }
        if (best != null) return best;
        for (Field f : type.getDeclaredFields()) {
            if (!List.class.isAssignableFrom(f.getType())) continue;
            boolean isStatic = Modifier.isStatic(f.getModifiers());
            if (!isStatic && instance == null) continue;
            f.setAccessible(true);
            if (f.get(isStatic ? null : instance) instanceof List<?> l && holdsRecipes(l)) return l;
        }
        return null;
    }

    private static boolean holdsRecipes(List<?> list) {
        for (Object o : list) return o instanceof IRecipe;
        return false;
    }

    /** The class files of the registered NEI handlers (with their nested classes, where recipes are often loaded). */
    private static List<byte[]> handlerBytes() {
        List<byte[]> out = new ArrayList<>();
        for (TemplateRecipeHandler h : NeiBridge.templateHandlers()) {
            Class<?> type = NeiHandlers.ownClass(h);
            if (type.getName().startsWith("org.kylebeep.") || type.getName().startsWith("legacyconnector.")) continue;
            List<Class<?>> classes = new ArrayList<>(List.of(type));
            try {
                classes.addAll(List.of(type.getDeclaredClasses()));
            } catch (RuntimeException | LinkageError e) {
                // the handler alone
            }
            for (Class<?> c : classes) {
                try (var in = c.getClassLoader() == null ? null : c.getClassLoader().getResourceAsStream(c.getName().replace('.', '/') + ".class")) {
                    if (in != null) out.add(in.readAllBytes());
                } catch (Exception e) {
                    // skip
                }
            }
        }
        return out;
    }

    /** Whether an NEI handler of a mod names the manager (its class name in the handler's constant pool). */
    private static boolean readByHandler(Class<?> manager, List<byte[]> handlers) {
        byte[] needle = manager.getName().replace('.', '/').getBytes(StandardCharsets.UTF_8);
        for (byte[] b : handlers) if (indexOf(b, needle) >= 0) return true;
        return false;
    }

    private static int indexOf(byte[] hay, byte[] needle) {
        outer:
        for (int i = 0; i + needle.length <= hay.length; i++) {
            for (int j = 0; j < needle.length; j++) if (hay[i + j] != needle[j]) continue outer;
            return i;
        }
        return -1;
    }

    // ------------------------------------------------------------------ recipes as grids

    /** One recipe: its cells (row by row, {@code width} wide; null = empty) and result. */
    record Spec(int width, int height, Object[] cells, ItemStack output) {}

    /** A recipe of any class as a grid: the vanilla and ore dictionary classes, else a mod's own class read by its fields. */
    static Spec spec(Object recipe) {
        if (!(recipe instanceof IRecipe r)) return null;
        ItemStack out;
        try {
            out = r.getRecipeOutput();
        } catch (RuntimeException | LinkageError e) {
            return null;
        }
        if (out == null) return null;
        if (recipe instanceof ShapedRecipes s) return shaped(s.recipeWidth, s.recipeHeight, s.recipeItems, out);
        if (recipe instanceof ShapelessRecipes s) return shapeless(s.recipeItems, out);
        if (recipe instanceof ShapelessOreRecipe s) return shapeless(s.getInput(), out);
        if (recipe instanceof ShapedOreRecipe s) {
            int[] size = dimensions(s);
            return size == null ? null : shaped(size[0], size[1], s.getInput(), out);
        }
        // a mod's own recipe class: int fields named width/height, a cell array, else a list of ingredients (shapeless)
        int[] size = dimensions(recipe);
        Object[] cells = null;
        List<?> list = null;
        for (Class<?> c = recipe.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers())) continue;
                try {
                    if (cells == null && f.getType().isArray() && !f.getType().getComponentType().isPrimitive()) {
                        f.setAccessible(true);
                        cells = (Object[]) f.get(recipe);
                    } else if (list == null && List.class.isAssignableFrom(f.getType())) {
                        f.setAccessible(true);
                        list = (List<?>) f.get(recipe);
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    // next field
                }
            }
        }
        if (size != null && cells != null) return shaped(size[0], size[1], cells, out);
        if (list != null) return shapeless(list, out);
        if (cells != null) return shapeless(java.util.Arrays.asList(cells), out);
        return null;
    }

    /** The recipe's int width and height fields (any visibility, the first of each up the class tree). */
    private static int[] dimensions(Object recipe) {
        Integer w = null;
        Integer h = null;
        for (Class<?> c = recipe.getClass(); c != null && c != Object.class; c = c.getSuperclass()) {
            for (Field f : c.getDeclaredFields()) {
                if (Modifier.isStatic(f.getModifiers()) || f.getType() != int.class) continue;
                String n = f.getName().toLowerCase(Locale.ROOT);
                try {
                    if (w == null && n.contains("width")) {
                        f.setAccessible(true);
                        w = f.getInt(recipe);
                    } else if (h == null && n.contains("height")) {
                        f.setAccessible(true);
                        h = f.getInt(recipe);
                    }
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    // next field
                }
            }
        }
        return w == null || h == null || w <= 0 || h <= 0 ? null : new int[] {w, h};
    }

    private static Spec shaped(int w, int h, Object[] items, ItemStack out) {
        if (items == null || w <= 0 || h <= 0) return null;
        Object[] cells = new Object[w * h];
        System.arraycopy(items, 0, cells, 0, Math.min(items.length, cells.length));
        return new Spec(w, h, cells, out);
    }

    private static Spec shapeless(Collection<?> items, ItemStack out) {
        if (items == null || items.isEmpty()) return null;
        int side = (int) Math.ceil(Math.sqrt(items.size()));
        Object[] cells = items.toArray();
        return new Spec(side, (items.size() + side - 1) / side, java.util.Arrays.copyOf(cells, side * ((items.size() + side - 1) / side)), out);
    }

    // ------------------------------------------------------------------ the handler

    private static final Map<Object, List<Spec>> SPECS = new HashMap<>();
    /** Each holder list's table, looked up once (empty: no block is named after the list). */
    private static final Map<Field, java.util.Optional<net.minecraft.world.item.ItemStack>> STATIONS = new java.util.concurrent.ConcurrentHashMap<>();

    /** A list's recipes as grids, without the copies of the game's crafting table recipes a table that also crafts those keeps. */
    static List<Spec> readSpecs(Class<?> manager, List<?> recipes) {
        List<Spec> out = new ArrayList<>();
        if (recipes == null) return out;
        int mirrored = 0;
        for (Object r : new ArrayList<>(recipes)) {
            Spec s = spec(r);
            if (s == null || s.width() > 7 || s.height() > 7) continue;
            // tables that also craft everything the game's table does copy its recipes into their own list: those are already shown as
            // crafting recipes, the category keeps the table's own
            if (isGameCopy(s)) {
                mirrored++;
                continue;
            }
            out.add(s);
        }
        if (mirrored > 0) LOG.info("Crafting manager {}: {} copies of crafting table recipes left out of its category", manager.getName(), mirrored);
        return out;
    }

    /** The game's crafting table recipes: by result, each recipe's cells (as {@link #cells}). Built once. */
    private static Map<String, List<List<String>>> gameTable;

    private static Map<String, List<List<String>>> gameTable() {
        if (gameTable != null) return gameTable;
        Map<String, List<List<String>>> table = new HashMap<>();
        try {
            for (Object r : new ArrayList<>(CraftingManager.getInstance().getRecipeList())) {
                Spec s = spec(r);
                if (s != null) table.computeIfAbsent(result(s), k -> new ArrayList<>()).add(cells(s));
            }
        } catch (RuntimeException | LinkageError e) {
            LOG.debug("Crafting table recipes could not be read: {}", e.toString());
        }
        return gameTable = table;
    }

    /**
     * Whether a recipe copies one of the game's crafting table: the same result and ingredients, in any order. An ore dictionary entry
     * that was still empty when the mod copied the recipe (its own snapshot of the list) stands for any ore entry of the game's recipe.
     */
    static boolean isGameCopy(Spec s) {
        List<List<String>> candidates = gameTable().get(result(s));
        if (candidates == null) return false;
        List<String> mine = cells(s);
        for (List<String> theirs : candidates) {
            if (theirs.size() != mine.size()) continue;
            List<String> left = new ArrayList<>(theirs);
            int open = 0;
            for (String c : mine) {
                if (c.equals(EMPTY_ORE)) open++;
                else if (!left.remove(c)) {
                    open = -1;
                    break;
                }
            }
            if (open < 0) continue;
            int ores = 0;
            for (String c : left) if (c.startsWith("L")) ores++;
            if (ores == left.size() && left.size() == open) return true;
        }
        return false;
    }

    private static final String EMPTY_ORE = "L?";

    private static String result(Spec s) {
        return stackKey(s.output()) + "x" + ItemStack.mcc$get$stackSize(s.output());
    }

    /** A recipe's ingredients, sorted (an ore dictionary entry by its first stack, {@link #EMPTY_ORE} when it has none). */
    static List<String> cells(Spec s) {
        List<String> cells = new ArrayList<>();
        for (Object c : s.cells()) {
            if (c == null) continue;
            if (c instanceof ItemStack st) cells.add(stackKey(st));
            else if (c instanceof java.util.Collection<?> options) {
                // an ore dictionary entry by its first stack: lists are fresh views, and a copy made at a mod's init holds a snapshot
                // that later registrations have grown past (entries are only ever appended)
                Object first = options.isEmpty() ? null : options.iterator().next();
                cells.add(first == null ? EMPTY_ORE : "L" + (first instanceof ItemStack st ? stackKey(st) : String.valueOf(first)));
            } else cells.add(String.valueOf(c));
        }
        java.util.Collections.sort(cells);
        return cells;
    }

    /** A recipe's result and ingredients (in any order). */
    static String key(Spec s) {
        return result(s) + "=" + String.join(",", cells(s));
    }

    private static String stackKey(ItemStack st) {
        return st.getItem() == null ? "-" : System.identityHashCode(st.getItem()) + ":" + st.getItemDamage();
    }

    /** An NEI handler over one manager's recipes (one class for every manager; NEI and JEI tell them apart by {@link NeiBridge.Owned}). */
    public static final class Handler extends TemplateRecipeHandler implements NeiBridge.Owned {
        private static final String TEXTURE = "textures/gui/container/crafting_table.png";
        final Class<?> manager;
        /** For a holder of several lists: the lists (one per table) that all hold this handler's recipes (empty: the manager's one list). */
        final List<Field> lists;
        /** A holder's recipes, read at registration (null: read from the manager). */
        private final List<Spec> fixed;
        private List<net.minecraft.world.item.ItemStack> stations;
        final int grid;

        Handler(Class<?> manager) {
            this(manager, List.of(), null);
        }

        Handler(Class<?> manager, List<Field> lists, List<Spec> fixed) {
            this.manager = manager;
            this.lists = lists;
            this.fixed = fixed;
            int g = 3;
            for (Spec s : specs()) g = Math.max(g, Math.max(s.width(), s.height()));
            this.grid = Math.min(g, 7);
        }

        List<Spec> specs() {
            if (fixed != null) return fixed;
            synchronized (SPECS) {
                List<Spec> known = SPECS.get(manager);
                if (known != null) return known;
                List<Spec> out;
                try {
                    out = readSpecs(manager, recipeList(manager));
                } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
                    LOG.warn("Recipes of crafting manager {} could not be read: {}", manager.getName(), e.toString());
                    out = List.of();
                }
                SPECS.put(manager, out);
                return out;
            }
        }

        @Override
        public Class<?> mcc$ownerClass() {
            return manager;
        }

        @Override
        public String mcc$ownerPart() {
            if (lists.isEmpty()) return null;
            List<String> names = new ArrayList<>();
            for (Field f : lists) names.add(f.getName());
            return String.join("+", names);
        }

        /** A holder's tables: the block each of its lists is named after (lists no block is named after are not a table's). */
        @Override
        public List<net.minecraft.world.item.ItemStack> mcc$stations() {
            if (lists.isEmpty()) return null;
            if (stations != null) return stations;
            List<net.minecraft.world.item.ItemStack> out = new ArrayList<>();
            java.util.Set<net.minecraft.world.item.Item> seen = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
            for (Field f : lists) {
                net.minecraft.world.item.ItemStack st = STATIONS.computeIfAbsent(f, k -> java.util.Optional.ofNullable(
                        NeiBridge.station(manager, listTitle(k), k.getName()))).orElse(null);
                if (st != null && seen.add(st.getItem())) out.add(st);
            }
            return stations = List.copyOf(out);
        }

        @Override
        public TemplateRecipeHandler newInstance() {
            return new Handler(manager, lists, fixed);
        }

        /** A list's name as a table's ("elvenRecipes": "Elven Crafting"). */
        static String listTitle(Field f) {
            return title(f.getName());
        }

        private static String title(String name) {
            String simple = name.replaceAll("(?i)(crafting)?(manager|handler|registry|recipes?)$", "");
            String words = simple.replaceAll("([a-z0-9])([A-Z])", "$1 $2").trim();
            if (!words.isEmpty()) words = Character.toUpperCase(words.charAt(0)) + words.substring(1);
            return words.isEmpty() ? "Crafting" : words + " Crafting";
        }

        private int x0() {
            return grid == 3 ? 25 : 3;
        }

        private int y0() {
            return grid == 3 ? 6 : 3;
        }

        private int resultX() {
            return grid == 3 ? 119 : x0() + grid * 18 + 30;
        }

        private int resultY() {
            return grid == 3 ? 24 : y0() + (grid * 18 - 18) / 2;
        }

        @Override
        public String getRecipeName() {
            return title(lists.size() == 1 ? lists.get(0).getName() : manager.getSimpleName());
        }

        @Override
        public String getGuiTexture() {
            return TEXTURE;
        }

        @Override
        public String getOverlayIdentifier() {
            return "legacyconnector_crafting_" + NeiBridge.keyName(this).toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]", "_");
        }

        @Override
        public int recipiesPerPage() {
            return grid > 3 ? 1 : 2;
        }

        @Override
        public void loadCraftingRecipes(String outputId, Object... results) {
            if (getOverlayIdentifier().equals(outputId)) {
                for (Spec s : specs()) arecipes.add(new Cached(s));
            } else if ("item".equals(outputId) && results.length > 0 && results[0] instanceof ItemStack wanted) {
                for (Spec s : specs()) if (NEIServerUtils.areStacksSameTypeCrafting(s.output(), wanted)) arecipes.add(new Cached(s));
            }
        }

        @Override
        public void loadUsageRecipes(String inputId, Object... ingredients) {
            if (!"item".equals(inputId) || ingredients.length == 0 || !(ingredients[0] instanceof ItemStack used)) return;
            for (Spec s : specs()) {
                Cached c = new Cached(s);
                if (c.contains(c.ingredients, used)) {
                    c.setIngredientPermutation(c.ingredients, used);
                    arecipes.add(c);
                }
            }
        }

        /** The 3x3 table is the crafting table's own picture; a bigger grid is drawn from its slot, arrow and result frame. */
        @Override
        public void drawBackground(legacyconnector.v1_7_10.codechicken.nei.forge.GuiContainerManager gui, int recipe) {
            if (grid == 3) {
                super.drawBackground(gui, recipe);
                return;
            }
            legacyconnector.v1_7_10.org.lwjgl.opengl.GL11.glColor4f(1.0F, 1.0F, 1.0F, 1.0F);
            mcc$changeTexture(TEXTURE);
            for (int y = 0; y < grid; y++) {
                for (int x = 0; x < grid; x++) mcc$drawTexturedModalRect(x0() + x * 18 - 1, y0() + y * 18 - 1, 29, 16, 18, 18);
            }
            mcc$drawTexturedModalRect(x0() + grid * 18 + 3, resultY() + 1, 90, 35, 22, 15);
            mcc$drawTexturedModalRect(resultX() - 5, resultY() - 5, 119, 30, 26, 26);
        }

        final class Cached extends CachedRecipe {
            final List<PositionedStack> ingredients = new ArrayList<>();
            final PositionedStack result;

            Cached(Spec s) {
                result = new PositionedStack(s.output(), resultX(), resultY(), false);
                // a smaller recipe sits in the grid's corner, as it would be placed
                for (int y = 0; y < s.height(); y++) {
                    for (int x = 0; x < s.width(); x++) {
                        Object cell = s.cells()[y * s.width() + x];
                        if (cell == null || cell instanceof Collection<?> c && c.isEmpty()) continue;
                        PositionedStack stack = new PositionedStack(legacyconnector.v1_7_10.codechicken.nei.NEIServerUtils.mcc$stacks(cell), x0() + x * 18, y0() + y * 18, true);
                        if (stack.items.length == 0) continue;
                        stack.setMaxSize(1);
                        ingredients.add(stack);
                    }
                }
            }

            @Override
            public List<PositionedStack> getIngredients() {
                return getCycledIngredients(cycleticks / 20, ingredients);
            }

            @Override
            public PositionedStack getResult() {
                return result;
            }
        }
    }
}
