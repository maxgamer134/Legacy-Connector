package org.kylebeep.legacyconnector.originalcheck.modern;

import java.io.IOException;
import java.lang.reflect.Constructor;
import java.lang.reflect.Executable;
import java.lang.reflect.Field;
import java.lang.reflect.Member;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Label;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/**
 * Runs beside the original (1.16.5, 1.20.1 with Forge, as its installer leaves it) and writes a small mod that calls every member a mod can reach without a
 * world: inputs made from the original's own constants and constructors, each call tried here first. The loader translates that mod like any other, and
 * {@link Answers} asks it on both sides. Every member gets a row, also the ones that are not called, with the reason.
 *
 * <p>{@code Plan <version> <names: id, readable> <left out> <jar list> <calls.jar> <index.tsv> <members.tsv> [class name pattern]}</p>
 */
public final class Plan {
    private static final int TRIES = 24, CASES = 4;
    private final Set<String> lacking = new java.util.HashSet<>();
    private static final Pattern GAME = Pattern.compile("net\\.minecraft(forge)?\\..*");
    /** What a getter is not called that does something, or that answers another thing each time. */
    private static final Pattern DOES = Pattern.compile("(normali[sz]e|generateHash|create|make|build|copy|split|remove|add|set|open|save|load|write|read|clear|reset|spawn|kill|drop|tick|close|stop|start|update|refresh|"
            + "serialize|poll|pop|push|clone|hashCode|next|iterator|spliterator|random|finish|run|apply|init|register|freeze|send|join|notify|wait|get(Random|Class$|Next|Codec))\\w*|\\w*OrCreate\\w*|\\w*(Codec|CODEC|Random|Lazy)");
    private static final Pattern TEXT = Pattern.compile("net\\.minecraft\\.(nbt\\..*(Tag|NBT)|(resources|util)\\.(ResourceLocation|ResourceKey|RegistryKey)|tags\\.TagKey|.*\\.BlockState)");

    private final Map<String, String> names = new HashMap<>();
    private final Map<Pattern, String> leftOut = new LinkedHashMap<>();
    private final List<String> index = new ArrayList<>(), rows = new ArrayList<>();
    private final Map<String, byte[]> jar = new TreeMap<>();
    private final ExecutorService runner = Executors.newCachedThreadPool(r -> {
        Thread t = new Thread(null, r, "try", 4 << 20);
        t.setDaemon(true);
        return t;
    });
    private Inputs inputs;
    private int count, broken;

    public static void main(String[] args) throws Exception {
        var out = System.out;
        int code = 0;
        try {
            Start.side("original", args[0]);
            out.println("plan: " + new Plan().run(args));
        } catch (Throwable e) {
            e.printStackTrace(out);
            code = 3;
        }
        out.flush();
        Runtime.getRuntime().halt(code);
    }

    private String run(String[] args) throws IOException {
        for (String line : Files.readAllLines(Path.of(args[1]))) {
            String[] p = line.split("\t");
            if (p.length == 2) names.put(p[0], p[1]);
        }
        for (String line : Files.readAllLines(Path.of(args[2]))) {
            String[] p = line.split("\t");
            if (!line.startsWith("#") && p.length == 3 && (p[0].equals("*") || p[0].equals(args[0]))) leftOut.put(Pattern.compile(p[1]), p[2]);
        }
        lacking.addAll(Files.readAllLines(Path.of(args[2]).resolveSibling("lacking-inputs-modern.txt")));
        List<Class<?>> game = classes(Path.of(args[3]));
        inputs = new Inputs(game.stream().filter(c -> reason(c.getName()) == null).toList(), this::readable, e -> reason(name(e)) == null && !lacking.contains(token(e)) && !generatesData(e.getDeclaringClass()) && !busOnly(e));
        constants(game);
        kinds(game);
        String asked = args.length > 7 ? args[7] : ".*";
        java.util.function.Predicate<String> only = asked.startsWith("@") ? org.kylebeep.legacyconnector.originalcheck.OriginalCheck.named(asked)
                : Pattern.compile(asked).asMatchPredicate();
        int called = 0;
        for (Class<?> c : game) {
            if (!only.test(c.getName())) continue;
            List<Member> members = new ArrayList<>();
            try {
                members.addAll(Arrays.asList(c.getDeclaredFields()));
                members.addAll(Arrays.asList(c.getDeclaredConstructors()));
                members.addAll(Arrays.asList(c.getDeclaredMethods()));
            } catch (LinkageError e) {
                rows.add(c.getName() + "\t\t\tnot readable without the client\t" + e);
                continue;
            }
            members.sort(java.util.Comparator.comparing(Object::toString));
            for (Member m : members) {
                if (m.isSynthetic() || Modifier.isPrivate(m.getModifiers()) || (m.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED)) == 0) continue;
                String desc = m instanceof Field f ? Type.getDescriptor(f.getType()) : m instanceof Method k ? Type.getMethodDescriptor(k) : Type.getConstructorDescriptor((Constructor<?>) m);
                String id = m instanceof Constructor<?> ? "<init>" : m.getName();
                String[] status;
                try {
                    status = member(c, m, c.getName() + "\t" + id + "\t" + desc);
                } catch (RuntimeException | LinkageError e) {
                    if (++broken <= 10) e.printStackTrace(System.out);
                    status = new String[] {"not called", "the plan failed: " + String.valueOf(e).replaceAll("[\\t\\r\\n]", " ")};
                }
                if (status[0].equals("called")) called++;
                rows.add(c.getName() + "\t" + id + "\t" + desc + "\t" + status[0] + "\t" + status[1].replaceAll("[\\t\\r\\n]", " "));
            }
        }
        if (called == 0) throw new IOException("no member can be called (" + rows.size() + " members of the classes asked for)");
        jar.put("original/calls/Fn.class", resource("original/calls/Fn.class"));
        jar.put("pack.mcmeta", "{\"pack\":{\"pack_format\":15,\"description\":\"calls\"}}".getBytes());
        jar.put("META-INF/mods.toml", ("modLoader=\"javafml\"\nloaderVersion=\"[1,)\"\nlicense=\"MIT\"\n[[mods]]\nmodId=\"originalcalls\"\nversion=\"1\"\ndisplayName=\"Calls\"\n"
                + "[[dependencies.originalcalls]]\nmodId=\"minecraft\"\nmandatory=true\nversionRange=\"[" + args[0] + "]\"\nordering=\"NONE\"\nside=\"BOTH\"\n").getBytes());
        try (var zip = new ZipOutputStream(Files.newOutputStream(Path.of(args[4])))) {
            for (var e : jar.entrySet()) {
                zip.putNextEntry(new ZipEntry(e.getKey()));
                zip.write(e.getValue());
            }
        }
        Files.write(Path.of(args[5]), index);
        Files.write(Path.of(args[6]), rows);
        return called + " of " + rows.size() + " members called, " + index.size() + " lines";
    }

    private static byte[] resource(String name) throws IOException {
        try (var in = Plan.class.getClassLoader().getResourceAsStream(name)) {
            return in.readAllBytes();
        }
    }

    private String readable(String id) {
        return names.getOrDefault(id, id);
    }

    private String name(Executable e) {
        return e.getDeclaringClass().getName() + "." + (e instanceof Constructor<?> ? "<init>" : readable(e.getName()));
    }

    /** Why a class ("a.B") or member ("a.B.name") is left out, or null. */
    /**
     * A method that touches these is taken for data generation by the layer and does nothing in a game (Datagen1201): their own members are asked, but a call of
     * another class would be emptied with them.
     */
    private static boolean generatesData(Class<?> c) {
        return c.getName().matches("net\\.minecraft\\.data\\.((advancements|info|loot|metadata|models|recipes|registries|structures|tags)\\..*|DataProvider.*|DataGenerator.*|CachedOutput|HashCache.*|PackOutput.*)|net\\.minecraftforge\\.(common\\.data|client\\.model\\.generators)\\..*")
                && !c.getName().matches("net\\.minecraft\\.data\\.(registries\\.VanillaRegistries|recipes\\.(RecipeCategory|(Crafting|Shaped|Shapeless|SimpleCooking|SingleItem|SmithingTransform|SmithingTrim|Special)?RecipeBuilder))");
    }

    /** An event's constructor without arguments beside its real one. */
    private static boolean busOnly(java.lang.reflect.Executable e) {
        if (!(e instanceof Constructor<?> c) || c.getParameterCount() > 0 || c.getDeclaringClass().getDeclaredConstructors().length < 2) return false;
        for (Class<?> k = c.getDeclaringClass(); k != null; k = k.getSuperclass()) if (k.getName().equals("net.minecraftforge.eventbus.api.Event")) return true;
        return false;
    }

    /** How a call shows the member: what the layer lacks is asked for itself, but is no input for others (lacking-inputs-modern.txt). */
    private String token(java.lang.reflect.Executable e) {
        String owner = e.getDeclaringClass().getSimpleName();
        return e instanceof Constructor<?> ? "new " + owner : (Modifier.isStatic(e.getModifiers()) ? owner : "") + "." + readable(e.getName());
    }

    private String reason(String name) {
        for (var e : leftOut.entrySet()) if (e.getKey().matcher(name).matches()) return e.getValue();
        return null;
    }

    private List<Class<?>> classes(Path list) throws IOException {
        Set<String> found = new TreeSet<>();
        for (String line : Files.readAllLines(list)) {
            if (!line.endsWith(".jar")) continue;
            try (ZipFile zip = new ZipFile(line.trim())) {
                for (var e : Collections.list(zip.entries())) {
                    String n = e.getName();
                    if (n.endsWith(".class") && !n.startsWith("META-INF/")) n = n.substring(0, n.length() - 6).replace('/', '.');
                    else continue;
                    if (GAME.matcher(n).matches()) found.add(n);
                }
            }
        }
        List<Class<?>> out = new ArrayList<>();
        for (String n : found) {
            try {
                Class<?> c = Class.forName(n, false, Plan.class.getClassLoader());
                boolean named = !c.isAnonymousClass() && !c.isSynthetic();
                Inputs.open(c);
                // one type that is not there makes the whole class unreadable
                int members = c.getDeclaredFields().length + c.getDeclaredConstructors().length + c.getDeclaredMethods().length;
                if (named && members >= 0) out.add(c);
            } catch (Throwable e) {
                rows.add(n + "\t\t\tnot readable without the client\t" + String.valueOf(e).replaceAll("[\\t\\r\\n]", " "));
            }
        }
        if (out.isEmpty()) throw new IOException("no class of the game in " + list);
        return out;
    }

    // ---- what both sides know by name

    private void constants(List<Class<?>> game) {
        for (Class<?> c : game) {
            if (!Inputs.open(c) || reason(c.getName()) != null) continue;
            if (c.isEnum()) {
                names(c);
                continue;
            }
            List<Field> all = new ArrayList<>();
            int foreign = 0;
            try {
                for (Field f : c.getDeclaredFields()) {
                    int m = f.getModifiers();
                    if (!Modifier.isPublic(m) || !Modifier.isStatic(m) || !Modifier.isFinal(m) && !Modifier.isTransient(m) || f.isEnumConstant() || f.getType().isPrimitive() || !GAME.matcher(f.getType().getName()).matches()) continue;
                    all.add(f);
                    if (f.getType() != c) foreign++;
                }
            } catch (LinkageError e) {
                continue;
            }
            all.sort(java.util.Comparator.comparing(Field::getName));
            for (Field f : all) {
                Expr e = Expr.field(f, readable(f.getName()));
                Object v;
                try {
                    v = e.value().get();
                } catch (Throwable t) {
                    continue;
                }
                if (v == null || v instanceof Enum<?>) continue;
                if (!generatesData(c) && !lacking.contains(c.getSimpleName() + "." + readable(f.getName()))) inputs.constant(f, e);
                // the one empty stack of the whole game: a call that writes on it would change every later answer
                if (f.getType() == c && readable(f.getName()).equals("EMPTY") && c.getSimpleName().matches("(Item|Fluid)Stack")) {
                    String type = "original/calls/K" + index.size();
                    ClassWriter w = type(type);
                    MethodVisitor m = method(w, "get", "()Ljava/lang/Object;");
                    e.code().write(m);
                    end(m, w, type);
                    index.add("guard\t" + type.replace('/', '.') + "\t" + e.show());
                }
                // a holder of many things of one kind (blocks, items, sounds): known by name; a value with an equals of its own is described instead
                if (foreign < 4 || described(v.getClass())) continue;
                String type = "original/calls/K" + index.size();
                ClassWriter w = type(type);
                MethodVisitor m = method(w, "get", "()Ljava/lang/Object;");
                e.code().write(m);
                end(m, w, type);
                index.add("constant\t" + type.replace('/', '.') + "\t" + e.show());
            }
        }
    }

    /** The constants of an enumeration under the names the mod calls them by: today's game gave some of them others. */
    private void names(Class<?> c) {
        List<Expr> all = new ArrayList<>();
        StringBuilder names = new StringBuilder();
        for (Field f : c.getDeclaredFields()) {
            if (!f.isEnumConstant()) continue;
            all.add(Expr.field(f, f.getName()));
            names.append(names.isEmpty() ? "" : " ").append(f.getName());
        }
        if (all.isEmpty()) return;
        String type = "original/calls/K" + index.size();
        ClassWriter w = type(type);
        MethodVisitor m = method(w, "get", "()Ljava/lang/Object;");
        Expr.array(Object.class, all).code().write(m);
        end(m, w, type);
        index.add("enum\t" + type.replace('/', '.') + "\t" + names);
    }

    private static boolean described(Class<?> c) {
        try {
            return c.getMethod("equals", Object.class).getDeclaringClass() != Object.class || TEXT.matcher(c.getName()).matches();
        } catch (NoSuchMethodException | LinkageError e) {
            return true;
        }
    }

    private void kinds(List<Class<?>> game) {
        List<Class<?>> sorted = new ArrayList<>(game.stream().filter(c -> Inputs.open(c) && !c.isEnum() && !c.isAnnotation() && reason(c.getName()) == null).toList());
        Map<Class<?>, Integer> depth = new HashMap<>();
        for (Class<?> c : sorted) depth.put(c, c.isInterface() ? Inputs.above(c).size() - 1000 : Inputs.above(c).size());
        sorted.sort(java.util.Comparator.<Class<?>>comparingInt(c -> -depth.get(c)).thenComparing(Class::getName));
        for (Class<?> c : sorted) {
            Map<String, Method> getters = new TreeMap<>();
            if (c.isInterface()) continue;
            try {
                if (TEXT.matcher(c.getName()).matches()) {
                    getters.put("toString", Object.class.getMethod("toString"));
                } else {
                    for (Method m : c.getMethods()) {
                        String n = readable(m.getName());
                        if (Modifier.isStatic(m.getModifiers()) || m.getParameterCount() > 0 || m.isSynthetic() || m.getDeclaringClass() == Object.class || !Inputs.open(m.getDeclaringClass())) continue;
                        if (n.equals("toString") || DOES.matcher(n).matches() || !says(m.getReturnType()) || reason(name(m)) != null) continue;
                        getters.putIfAbsent(n, m);
                    }
                }
            } catch (LinkageError | NoSuchMethodException e) {
                continue;
            }
            List<Map.Entry<String, Method>> all = new ArrayList<>(getters.entrySet());
            if (all.size() > 24) all = all.subList(0, 24);
            String type = "original/calls/V" + index.size();
            ClassWriter w = type(type);
            MethodVisitor m = method(w, "is", "(Ljava/lang/Object;)Z");
            m.visitVarInsn(Opcodes.ALOAD, 0);
            m.visitTypeInsn(Opcodes.INSTANCEOF, Type.getInternalName(c));
            m.visitInsn(Opcodes.IRETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
            m = method(w, "get", "(ILjava/lang/Object;)Ljava/lang/Object;");
            for (int i = 0; i < all.size(); i++) {
                Method k = all.get(i).getValue();
                Label next = new Label();
                m.visitVarInsn(Opcodes.ILOAD, 0);
                m.visitLdcInsn(i);
                m.visitJumpInsn(Opcodes.IF_ICMPNE, next);
                m.visitVarInsn(Opcodes.ALOAD, 1);
                // asked of the class itself, as javac writes it for a mod that holds one: a parent class may be another one today
                m.visitTypeInsn(Opcodes.CHECKCAST, Type.getInternalName(Expr.seenAs(k.getDeclaringClass(), c)));
                Expr.instruction(m, k, c);
                if (k.getReturnType().isPrimitive()) Expr.box(m, k.getReturnType());
                m.visitInsn(Opcodes.ARETURN);
                m.visitLabel(next);
                m.visitFrame(Opcodes.F_SAME, 0, null, 0, null);
            }
            m.visitInsn(Opcodes.ACONST_NULL);
            end(m, w, type);
            index.add("kind\t" + type.replace('/', '.') + "\t" + c.getSimpleName() + "\t" + String.join(" ", all.stream().map(Map.Entry::getKey).toList()));
        }
    }

    /** A return type that can be written down: plain values, constants, and values of the game. */
    private static boolean says(Class<?> c) {
        return c != void.class && (c.isPrimitive() || c == String.class || c.isEnum() || c.getName().startsWith("java.lang.") && c != Object.class && c != Class.class || GAME.matcher(c.getName()).matches());
    }

    // ---- the calls

    private String[] member(Class<?> c, Member m, String key) {
        String name = c.getName() + "." + (m instanceof Constructor<?> ? "<init>" : readable(m.getName()));
        String why = reason(name);
        if (why == null) why = reason(c.getName());
        if (why != null) return new String[] {"left out", why};
        if (Inputs.unseeded(m)) return new String[] {"left out", "chance without a seed: another answer at each start"};
        if (!Inputs.open(c)) return new String[] {"not called", "the class is not public"};
        if (!Modifier.isPublic(m.getModifiers()) || m instanceof Constructor<?> && Modifier.isAbstract(c.getModifiers())) return below(c, m, key);
        if (m instanceof Constructor<?> k0 && busOnly(k0)) return new String[] {"left out", "the event bus's own constructor, which it makes its first object with: no mod calls it"};
        if (m instanceof Field f && inlined(f)) return new String[] {"left out", "a constant: its value is written into the mod's own code"};
        if (m instanceof Field f && f.isEnumConstant()) return emit(key, "", Collections.singletonList(new Expr[] {null, Expr.field(f, f.getName())}));
        inputs.random = new Random(key.hashCode());
        boolean isStatic = Modifier.isStatic(m.getModifiers()) || m instanceof Constructor<?>;
        Map<String, Expr[]> good = new LinkedHashMap<>();
        Set<String> asked = new LinkedHashSet<>();
        String thrown = null;
        int tries = m instanceof Executable e && e.getParameterCount() == 0 && isStatic || m instanceof Field && isStatic ? 1 : TRIES;
        for (int i = 0; i < tries && good.size() < CASES; i++) {
            Expr on = isStatic ? null : inputs.make(c, 0);
            if (!isStatic && on == null) {
                if (i > 2 && asked.isEmpty()) return new String[] {"needs a world", "no " + c.getSimpleName() + " can be made without one"};
                continue;
            }
            Expr call;
            if (m instanceof Field f) {
                call = new Expr(f.getType(), (on == null ? c.getSimpleName() : on.show()) + "." + readable(f.getName()), () -> f.get(on == null ? null : on.value().get()), w -> w.visitFieldInsn(
                        on == null ? Opcodes.GETSTATIC : Opcodes.GETFIELD, Type.getInternalName(c), f.getName(), Type.getDescriptor(f.getType())));
            } else {
                Executable e = (Executable) m;
                List<Expr> args = inputs.all(Inputs.types(e), 0);
                if (args == null) {
                    if (i > 2 && asked.isEmpty()) return new String[] {"needs a world", "no input for " + Arrays.stream(e.getParameterTypes()).map(Class::getSimpleName).toList()};
                    continue;
                }
                call = e instanceof Constructor<?> k ? Expr.make(k, args) : Expr.call((Method) e, readable(e.getName()), on, args);
                if (on != null) call = new Expr(call.type(), call.show(), call.value(), w -> {
                    Expr.write(w, e.getParameterTypes(), args);
                    Expr.instruction(w, (Method) e, on.type());
                });
            }
            if (!asked.add(call.show())) continue;
            Expr tried = call;
            var work = runner.submit(() -> {
                try {
                    tried.value().get();
                    return null;
                } catch (Throwable t) {
                    return t;
                }
            });
            try {
                Throwable t = work.get(3, TimeUnit.SECONDS);
                if (t == null) good.put(call.show(), new Expr[] {on, call});
                else if (thrown == null) thrown = t.toString();
            } catch (java.util.concurrent.TimeoutException e) {
                work.cancel(true);
                return new String[] {"not called", "has no end without a world"};
            } catch (InterruptedException | java.util.concurrent.ExecutionException e) {
                throw new IllegalStateException(e);
            }
        }
        if (good.isEmpty()) return asked.isEmpty() ? new String[] {"needs a world", "no input"} : new String[] {"needs a world", "the original throws for every input: " + thrown};
        return emit(key, m instanceof Method k && k.getReturnType() == void.class ? "void" : "", good.values());
    }

    /** A protected member, or the constructor of an abstract class: a mod reaches it from a class of its own below {@code c}, so each call gets one. */
    private String[] below(Class<?> c, Member m, String key) {
        if (Modifier.isFinal(c.getModifiers())) return new String[] {"not called", "protected in a final class"};
        if (Modifier.isAbstract(m.getModifiers())) return new String[] {"not called", "protected and without code"};
        boolean isStatic = Modifier.isStatic(m.getModifiers());
        List<Constructor<?>> makers = new ArrayList<>();
        if (m instanceof Constructor<?> k) makers.add(k);
        else if (!isStatic) for (Constructor<?> k : c.getDeclaredConstructors()) {
            if ((k.getModifiers() & (Modifier.PUBLIC | Modifier.PROTECTED)) != 0 && !k.isSynthetic() && !Inputs.unseeded(k) && reason(c.getName() + ".<init>") == null) makers.add(k);
        }
        if (makers.isEmpty() && !isStatic) return new String[] {"not called", "protected: no class can stand below its own"};
        makers.sort(java.util.Comparator.comparing(Object::toString));
        inputs.random = new Random(key.hashCode());
        Set<String> asked = new LinkedHashSet<>();
        String thrown = null;
        int good = 0;
        int tries = isStatic && (m instanceof Field || ((Executable) m).getParameterCount() == 0) ? 1 : TRIES;
        for (int i = 0; i < tries && good < CASES; i++) {
            Constructor<?> maker = isStatic ? null : makers.get(i % makers.size());
            List<Expr> first = maker == null ? List.of() : inputs.all(Inputs.types(maker), 0);
            List<Expr> args = m instanceof Method k ? inputs.all(Inputs.types(k), 0) : List.of();
            if (first == null || args == null) {
                if (i > 2 && i >= makers.size() && asked.isEmpty()) return new String[] {"needs a world", "no input for " + (args == null ? Arrays.toString(Inputs.types((Method) m)) : maker)};
                continue;
            }
            String made = "new " + c.getSimpleName() + Expr.show(first) + "{}";
            String show = m instanceof Constructor<?> ? made : (isStatic ? c.getSimpleName() : made) + "." + readable(m.getName()) + (m instanceof Method ? Expr.show(args) : "");
            if (!asked.add(show)) continue;
            String type = "original/calls/C" + count;
            byte[] code;
            try {
                code = classBelow(type, c, maker, first, m, args);
            } catch (RuntimeException | LinkageError e) {
                thrown = e.toString();
                continue;
            }
            var work = runner.submit(() -> {
                try {
                    new ClassLoader(Plan.class.getClassLoader()) {
                        Class<?> define() {
                            return defineClass(type.replace('/', '.'), code, 0, code.length);
                        }
                    }.define().getMethod("c0", Object[].class).invoke(null, (Object) new Object[1]);
                    return null;
                } catch (java.lang.reflect.InvocationTargetException t) {
                    return t.getCause();
                } catch (Throwable t) {
                    return t;
                }
            });
            try {
                Throwable t = work.get(3, TimeUnit.SECONDS);
                if (t != null) {
                    if (thrown == null) thrown = t.toString();
                    continue;
                }
            } catch (java.util.concurrent.TimeoutException e) {
                work.cancel(true);
                return new String[] {"not called", "has no end without a world"};
            } catch (InterruptedException | java.util.concurrent.ExecutionException e) {
                throw new IllegalStateException(e);
            }
            count++;
            good++;
            jar.put(type + ".class", code);
            index.add("case\t" + type.replace('/', '.') + "\t0\t" + (m instanceof Method k && k.getReturnType() == void.class ? "void" : "") + "\t" + key + "\t" + show.replaceAll("[\\t\\r\\n]", " "));
        }
        if (good == 0) return asked.isEmpty() ? new String[] {"needs a world", "no input"} : new String[] {"needs a world", "the original throws for every input: " + thrown};
        return new String[] {"called", good + ""};
    }

    private static byte[] classBelow(String type, Class<?> c, Constructor<?> maker, List<Expr> first, Member member, List<Expr> args) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_SUPER, type, null, Type.getInternalName(c), null);
        if (maker != null) {
            MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "<init>", Type.getConstructorDescriptor(maker), null, new String[] {"java/lang/Throwable"});
            m.visitCode();
            m.visitVarInsn(Opcodes.ALOAD, 0);
            int at = 1;
            for (Class<?> p : maker.getParameterTypes()) {
                m.visitVarInsn(Type.getType(p).getOpcode(Opcodes.ILOAD), at);
                at += Type.getType(p).getSize();
            }
            m.visitMethodInsn(Opcodes.INVOKESPECIAL, Type.getInternalName(c), "<init>", Type.getConstructorDescriptor(maker), false);
            m.visitInsn(Opcodes.RETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
        }
        MethodVisitor m = method(w, "c0", "([Ljava/lang/Object;)Ljava/lang/Object;");
        if (maker != null) {
            m.visitTypeInsn(Opcodes.NEW, type);
            m.visitInsn(Opcodes.DUP);
            Expr.write(m, maker.getParameterTypes(), first);
            m.visitMethodInsn(Opcodes.INVOKESPECIAL, type, "<init>", Type.getConstructorDescriptor(maker), false);
            m.visitVarInsn(Opcodes.ASTORE, 1);
            if (!(member instanceof Constructor<?>)) {
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitInsn(Opcodes.ICONST_0);
                m.visitVarInsn(Opcodes.ALOAD, 1);
                m.visitInsn(Opcodes.AASTORE);
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, "original/calls/Fn", "seen", "([Ljava/lang/Object;)V", false);
            }
            m.visitVarInsn(Opcodes.ALOAD, 1);
        }
        boolean isStatic = Modifier.isStatic(member.getModifiers());
        Class<?> answer = Object.class;
        if (member instanceof Field f) {
            answer = f.getType();
            m.visitFieldInsn(isStatic ? Opcodes.GETSTATIC : Opcodes.GETFIELD, type, f.getName(), Type.getDescriptor(answer));
        } else if (member instanceof Method k) {
            answer = k.getReturnType();
            Expr.write(m, k.getParameterTypes(), args);
            m.visitMethodInsn(isStatic ? Opcodes.INVOKESTATIC : Opcodes.INVOKEVIRTUAL, type, k.getName(), Type.getMethodDescriptor(k), false);
        }
        if (answer.isPrimitive()) Expr.box(m, answer);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        return w.toByteArray();
    }

    private final Map<Class<?>, Set<String>> constants = new HashMap<>();

    private boolean inlined(Field f) {
        if (!Modifier.isStatic(f.getModifiers()) || !Modifier.isFinal(f.getModifiers()) || !f.getType().isPrimitive() && f.getType() != String.class) return false;
        return constants.computeIfAbsent(f.getDeclaringClass(), c -> {
            Set<String> names = new java.util.HashSet<>();
            try (var in = c.getResourceAsStream("/" + Type.getInternalName(c) + ".class")) {
                if (in != null) new org.objectweb.asm.ClassReader(in).accept(new org.objectweb.asm.ClassVisitor(Opcodes.ASM9) {
                    @Override
                    public org.objectweb.asm.FieldVisitor visitField(int access, String name, String desc, String signature, Object value) {
                        if (value != null) names.add(name);
                        return null;
                    }
                }, org.objectweb.asm.ClassReader.SKIP_CODE);
            } catch (IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
            return names;
        }).contains(f.getName());
    }

    private String[] emit(String key, String kind, java.util.Collection<Expr[]> calls) {
        return emit(key, kind, new ArrayList<>(calls), true);
    }

    private String[] emit(String key, String kind, List<Expr[]> calls, boolean keep) {
        String type = "original/calls/C" + count++;
        ClassWriter w = type(type);
        for (int i = 0; i < calls.size(); i++) {
            Expr on = calls.get(i)[0], call = calls.get(i)[1];
            MethodVisitor m = method(w, "c" + i, "([Ljava/lang/Object;)Ljava/lang/Object;");
            if (on != null) {
                Class<?> owner = Expr.seenAs(owner(key, on.type()), on.type());
                on.write(m, owner);
                m.visitVarInsn(Opcodes.ASTORE, 1);
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitInsn(Opcodes.ICONST_0);
                m.visitVarInsn(Opcodes.ALOAD, 1);
                m.visitInsn(Opcodes.AASTORE);
                m.visitVarInsn(Opcodes.ALOAD, 0);
                m.visitMethodInsn(Opcodes.INVOKESTATIC, "original/calls/Fn", "seen", "([Ljava/lang/Object;)V", false);
                m.visitVarInsn(Opcodes.ALOAD, 1);
            }
            call.code().write(m);
            if (call.type().isPrimitive()) Expr.box(m, call.type());
            m.visitInsn(Opcodes.ARETURN);
            m.visitMaxs(0, 0);
            m.visitEnd();
            index.add("case\t" + type.replace('/', '.') + "\t" + i + "\t" + kind + "\t" + key + "\t" + call.show().replaceAll("[\\t\\r\\n]", " "));
        }
        w.visitEnd();
        jar.put(type + ".class", w.toByteArray());
        return new String[] {"called", calls.size() + ""};
    }

    private static Class<?> owner(String key, Class<?> made) {
        String name = key.substring(0, key.indexOf('\t'));
        for (Class<?> up : Inputs.above(made)) if (up.getName().equals(name)) return up;
        try {
            return Class.forName(name, false, Plan.class.getClassLoader());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException(e);
        }
    }

    private static ClassWriter type(String name) {
        // no frames: only the getters branch, and they write theirs
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(Opcodes.V1_8, Opcodes.ACC_PUBLIC | Opcodes.ACC_FINAL | Opcodes.ACC_SUPER, name, null, "java/lang/Object", null);
        return w;
    }

    private static MethodVisitor method(ClassWriter w, String name, String desc) {
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, desc, null, new String[] {"java/lang/Throwable"});
        m.visitCode();
        return m;
    }

    private void end(MethodVisitor m, ClassWriter w, String type) {
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(0, 0);
        m.visitEnd();
        w.visitEnd();
        jar.put(type + ".class", w.toByteArray());
    }
}
