package org.kylebeep.legacyconnector.loader.transform;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.lang.model.SourceVersion;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.analysis.Analyzer;
import org.objectweb.asm.tree.analysis.AnalyzerException;
import org.objectweb.asm.tree.analysis.Frame;
import org.objectweb.asm.tree.analysis.SourceInterpreter;
import org.objectweb.asm.tree.analysis.SourceValue;

/**
 * Forge 1.20.1 added enum constants at run time ({@code IExtensibleEnum.create}: {@code Rarity.create}, {@code MobCategory.create},
 * {@code GrassColorModifier.create}, ...). NeoForge 1.21.1 only extends an enum from a declaration the mod ships ({@code enumExtensions} in its
 * {@code neoforge.mods.toml}), read before the enum class loads. This pass writes that declaration for the translated jar: every call of a layer
 * helper that stands for such a {@code create} (the call tables point the old calls at it) whose constant name is a string constant becomes one
 * declared constant. Its constructor arguments are placeholders that NeoForge accepts (an id of -1, a name prefixed by the mod id, null, zero); when
 * the mod's code runs the call, the helper finds the declared constant by its field name and writes the mod's real arguments into it (its exact
 * serialized name, colour, tint function, caps, counts...), so the constant behaves as the mod's own did on Forge.
 * <p>
 * The constant name argument at the call site is rewritten to the declared field name, which is the mod's name, prefixed by the mod id when it does not
 * already start with it (NeoForge's rule). A call that takes its name from an enum of the mod ({@code create(Mine.X.name(), ...)}, usually in a loop
 * over its {@code values()}) declares one constant per constant of that enum. Any other computed name cannot be declared; the helper then reports it.
 * <p>
 * {@code valueOf(String)} of these enums is asked with the mod's own names, so it goes through the layer too ({@code EnumBind.valueOf}).
 */
public final class EnumExtensions1201 {
    private EnumExtensions1201() {}

    /** Where the declaration lives in the translated jar. */
    public static final String RESOURCE = "META-INF/legacyconnector/enumextensions.json";

    /**
     * The mod's own constant names the pass rewrote ({@code enum TAB field TAB name}, one per line): code that reads the constant's {@code name()}
     * (a rarity's name in a registry name, say) gets the name the mod passed, not the declared field (EnumBind.originalName).
     */
    public static final String NAMES = "META-INF/legacyconnector/enum-names.tsv";

    /**
     * One layer helper standing for a Forge {@code create}: its owner, name and descriptor, the argument that is the constant name, the enum it
     * extends and the NeoForge constructor used, with its placeholder arguments as JSON ({@code "@name"} = a name parameter: mod id + ":" + the lower
     * case constant name, which the helper replaces by the mod's own serialized name).
     */
    record Spec(String owner, String name, String desc, int nameArg, int keyArg, String enumName, String ctor, List<String> params) {}

    private static final String MIGRATE = "org/kylebeep/legacyconnector/v1_20_1/migrate/";
    /** A parameter list given by a method of the layer ({@code (int index, Class<?> type) -> Object}) rather than as constants: the method name is appended. */
    static final String PLACEHOLDERS_METHOD = "{\"class\": \"" + MIGRATE + "EnumPlaceholders1201\", \"method\": \"";

    static final List<Spec> SPECS = List.of(
            new Spec(MIGRATE + "RoundCompat", "createGrassColorModifier",
                    "(Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/world/level/biome/BiomeSpecialEffects$GrassColorModifier$ColorModifier;)Lnet/minecraft/world/level/biome/BiomeSpecialEffects$GrassColorModifier;",
                    0, 1, "net/minecraft/world/level/biome/BiomeSpecialEffects$GrassColorModifier",
                    "(Ljava/lang/String;Lnet/minecraft/world/level/biome/BiomeSpecialEffects$GrassColorModifier$ColorModifier;)V", List.of("@name", "null")),
            new Spec(MIGRATE + "RoundCompat", "createRarity", "(Ljava/lang/String;Lnet/minecraft/ChatFormatting;)Lnet/minecraft/world/item/Rarity;",
                    0, -1, "net/minecraft/world/item/Rarity", "(ILjava/lang/String;Ljava/util/function/UnaryOperator;)V", List.of("-1", "@name", "null")),
            new Spec(MIGRATE + "RoundCompat", "createRarityStyled", "(Ljava/lang/String;Ljava/util/function/UnaryOperator;)Lnet/minecraft/world/item/Rarity;",
                    0, -1, "net/minecraft/world/item/Rarity", "(ILjava/lang/String;Ljava/util/function/UnaryOperator;)V", List.of("-1", "@name", "null")),
            new Spec(MIGRATE + "RoundCompat", "createMobCategory", "(Ljava/lang/String;Ljava/lang/String;IZZI)Lnet/minecraft/world/entity/MobCategory;",
                    0, 1, "net/minecraft/world/entity/MobCategory", "(Ljava/lang/String;IZZI)V", List.of("@name", "0", "false", "false", "0")),
            // Forge 31's form without the despawn distance
            new Spec("org/kylebeep/legacyconnector/v1_15_2/migrate/Mobs1152", "createMobCategory",
                    "(Ljava/lang/String;Ljava/lang/String;IZZ)Lnet/minecraft/world/entity/MobCategory;",
                    0, 1, "net/minecraft/world/entity/MobCategory", "(Ljava/lang/String;IZZI)V", List.of("@name", "0", "false", "false", "0")),
            new Spec(MIGRATE + "RoundCompat", "createRaiderType", "(Ljava/lang/String;Lnet/minecraft/world/entity/EntityType;[I)Lnet/minecraft/world/entity/raid/Raid$RaiderType;",
                    0, -1, "net/minecraft/world/entity/raid/Raid$RaiderType", "(Ljava/util/function/Supplier;[I)V", List.of("null", "null")),
            // PathType is not extensible in NeoForge 1.21.1: RoundCompat.createPathType picks the vanilla type of the same malus
            new Spec(MIGRATE + "RoundCompat", "createDisplayContext",
                    "(Ljava/lang/String;Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/world/item/ItemDisplayContext;)Lnet/minecraft/world/item/ItemDisplayContext;",
                    0, -1, "net/minecraft/world/item/ItemDisplayContext", "(ILjava/lang/String;Ljava/lang/String;)V", List.of("-1", "@name", "null")),
            // Forge 36 to 43's form without a fallback
            new Spec(MIGRATE + "RoundCompat", "createDisplayContext",
                    "(Ljava/lang/String;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/world/item/ItemDisplayContext;",
                    0, -1, "net/minecraft/world/item/ItemDisplayContext", "(ILjava/lang/String;Ljava/lang/String;)V", List.of("-1", "@name", "null")),
            new Spec(MIGRATE + "DroppedMembers1201", "createFireworkShape",
                    "(Ljava/lang/String;ILjava/lang/String;)Lnet/minecraft/world/item/component/FireworkExplosion$Shape;",
                    0, -1, "net/minecraft/world/item/component/FireworkExplosion$Shape", "(ILjava/lang/String;)V", List.of("-1", "@name")),
            new Spec(MIGRATE + "ClientCompat", "createArmPose",
                    "(Ljava/lang/String;ZLnet/neoforged/neoforge/client/IArmPoseTransformer;)Lnet/minecraft/client/model/HumanoidModel$ArmPose;",
                    0, -1, "net/minecraft/client/model/HumanoidModel$ArmPose", "(ZLnet/neoforged/neoforge/client/IArmPoseTransformer;)V",
                    // NeoForge's ArmPose constructor refuses a null transformer: the arguments come from a placeholder method instead of constants
                    List.of(PLACEHOLDERS_METHOD + "armPose\"}")));

    /** A declared constant. */
    public record Entry(String enumName, String field, String ctor, List<String> params) {}

    /** The outcome for one jar. */
    public static final class Result {
        public final List<Entry> entries = new ArrayList<>();
        /** Calls whose constant name is not a string constant: the helper reports them at run time. */
        public final List<String> unresolved = new ArrayList<>();
        /** enum TAB field -> the mod's constant name, for the constants whose name the pass rewrote. */
        public final Map<String, String> renamed = new LinkedHashMap<>();
    }

    /** The field name NeoForge accepts for the mod's constant name: the name itself when it starts with the mod id (any case), else MODID_name. */
    public static String fieldName(String modId, String name) {
        String field = name.toLowerCase(Locale.ROOT).startsWith(modId.toLowerCase(Locale.ROOT)) ? name : modId.toUpperCase(Locale.ROOT) + "_" + name;
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < field.length(); i++) {
            char c = field.charAt(i);
            out.append(i == 0 ? (Character.isJavaIdentifierStart(c) ? c : '_') : (Character.isJavaIdentifierPart(c) ? c : '_'));
        }
        String id = out.toString();
        return SourceVersion.isKeyword(id) ? id + "_" : id;
    }

    /**
     * Finds the helper calls in the jar's classes, rewrites their constant name to the declared field name (the class bytes in {@code classes} are
     * replaced) and returns the constants to declare.
     */
    public static Result apply(Map<String, byte[]> classes, String modId) {
        Result result = new Result();
        Map<String, Entry> seen = new LinkedHashMap<>();
        // static methods and constructors of the jar that pass their own String parameter on as the constant name ("make(name, modifier)", an item's
        // constructor that makes its rarity): their callers name the constants
        Map<String, Wrapper> wrappers = new LinkedHashMap<>();
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            byte[] bytes = e.getValue();
            if (!mentionsHelper(bytes)) continue;
            ClassNode node = new ClassNode();
            new ClassReader(bytes).accept(node, 0);
            boolean changed = false;
            for (MethodNode m : node.methods) {
                if (m.instructions == null || m.instructions.size() == 0 || !callsHelper(m)) continue;
                Frame<SourceValue>[] frames;
                try {
                    frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, m);
                } catch (AnalyzerException ex) {
                    result.unresolved.add(node.name + "." + m.name + ": " + ex.getMessage());
                    continue;
                }
                // the mod's enum names that become constant names: the call then asks for the field this mod declared
                Set<MethodInsnNode> named = new LinkedHashSet<>();
                for (int i = 0; i < m.instructions.size(); i++) {
                    if (!(m.instructions.get(i) instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKESTATIC) continue;
                    Spec spec = spec(call);
                    if (spec == null) continue;
                    Frame<SourceValue> frame = frames[i];
                    if (frame == null) continue;   // unreachable code
                    int argCount = Type.getArgumentTypes(call.desc).length;
                    SourceValue nameValue = frame.getStack(frame.getStackSize() - argCount + spec.nameArg());
                    LdcInsnNode ldc = nameValue.insns.size() == 1 && nameValue.insns.iterator().next() instanceof LdcInsnNode l && l.cst instanceof String ? l : null;
                    if (ldc == null) {
                        MethodInsnNode own = ownEnumName(classes, nameValue);
                        if (own != null) {
                            for (String constant : enumConstants(classes.get(own.owner + ".class"))) {
                                String field = fieldName(modId, constant);
                                List<String> params = new ArrayList<>();
                                for (String p : spec.params()) params.add(p.equals("@name") ? quote(modId + ":" + constant.toLowerCase(Locale.ROOT)) : p);
                                seen.putIfAbsent(spec.enumName() + "." + field, new Entry(spec.enumName(), field, spec.ctor(), params));
                                if (!field.equals(constant)) result.renamed.putIfAbsent(spec.enumName() + "\t" + field, constant);
                            }
                            named.add(own);
                            continue;
                        }
                        int param = passedParameter(m, nameValue);
                        boolean unchanged = param >= 0;
                        if (param < 0) param = nameParameter(m);
                        if (param >= 0) wrappers.put(node.name + "." + m.name + m.desc, new Wrapper(spec, param, node.name + "." + m.name, unchanged));
                        else result.unresolved.add(node.name + "." + m.name + ": " + spec.name() + " with a computed constant name");
                        continue;
                    }
                    AbstractInsnNode after = ldc.getNext();
                    if (after != null && after.getOpcode() >= Opcodes.DUP && after.getOpcode() <= Opcodes.DUP2_X2) {
                        // the same string feeds another use too: rewriting it would change that use
                        result.unresolved.add(node.name + "." + m.name + ": " + spec.name() + " whose constant name is also used elsewhere");
                        continue;
                    }
                    String field = fieldName(modId, (String) ldc.cst);
                    if (!SourceVersion.isIdentifier(field)) {
                        result.unresolved.add(node.name + "." + m.name + ": constant name '" + ldc.cst + "'");
                        continue;
                    }
                    // the mod's own serialized name when it is a constant NeoForge accepts (prefixed by the mod id): the enum's codec knows it from the
                    // start; anything else is a placeholder the helper replaces by the mod's name when the call runs
                    String key = modId + ":" + ((String) ldc.cst).toLowerCase(Locale.ROOT);
                    if (spec.keyArg() >= 0) {
                        SourceValue keyValue = frame.getStack(frame.getStackSize() - argCount + spec.keyArg());
                        if (keyValue.insns.size() == 1 && keyValue.insns.iterator().next() instanceof LdcInsnNode k && k.cst instanceof String own
                                && own.startsWith(modId + ":")) key = own;
                    }
                    List<String> params = new ArrayList<>();
                    for (String p : spec.params()) params.add(p.equals("@name") ? quote(key) : p);
                    seen.putIfAbsent(spec.enumName() + "." + field, new Entry(spec.enumName(), field, spec.ctor(), params));
                    if (!field.equals(ldc.cst)) {
                        result.renamed.putIfAbsent(spec.enumName() + "\t" + field, (String) ldc.cst);
                        // the constant may be shared with other uses: a fresh instruction feeds only this call
                        m.instructions.set(ldc, new LdcInsnNode(field));
                        changed = true;
                    }
                }
                for (MethodInsnNode own : named) {
                    AbstractInsnNode after = own.getNext();
                    // the same string feeds another use too: EnumBind.declared finds the constant by the mod's name
                    if (after != null && after.getOpcode() >= Opcodes.DUP && after.getOpcode() <= Opcodes.DUP2_X2) continue;
                    InsnList field = new InsnList();
                    field.add(new LdcInsnNode(modId));
                    field.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BIND, "field", "(Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;", false));
                    m.instructions.insert(own, field);
                    m.maxStack++;
                    changed = true;
                }
            }
            if (changed) {
                ClassWriter w = new ClassWriter(0);   // no jump or local changes: frames stay valid
                node.accept(w);
                e.setValue(w.toByteArray());
            }
        }
        // a caller that passes its own parameter on (a subclass constructor calling super(name, ...)) is a wrapper for its callers in turn
        java.util.Set<String> done = new java.util.HashSet<>();
        for (Map<String, Wrapper> next = wrappers; !next.isEmpty(); ) {
            done.addAll(next.keySet());
            Map<String, Wrapper> outer = new LinkedHashMap<>();
            declareThroughWrappers(classes, modId, next, outer, seen, result);
            outer.keySet().removeAll(done);
            next = outer;
        }
        result.entries.addAll(seen.values());
        return result;
    }

    private static final String BIND = MIGRATE + "EnumBind";
    private static final String VALUE_OF = "(Ljava/lang/String;Ljava/lang/Class;Ljava/lang/String;)Ljava/lang/Enum;";

    /** The call {@code X.name()} of an enum X in the jar that {@code value} is, or null. */
    private static MethodInsnNode ownEnumName(Map<String, byte[]> classes, SourceValue value) {
        if (value.insns.size() != 1 || !(value.insns.iterator().next() instanceof MethodInsnNode call) || call.getOpcode() != Opcodes.INVOKEVIRTUAL
                || !call.name.equals("name") || !call.desc.equals("()Ljava/lang/String;")) return null;
        return enumConstants(classes.get(call.owner + ".class")).isEmpty() ? null : call;
    }

    /** The names of an enum class's constants, in their order; empty for any other class. */
    static List<String> enumConstants(byte[] bytes) {
        List<String> names = new ArrayList<>();
        if (bytes == null) return names;
        ClassNode node = new ClassNode();
        new ClassReader(bytes).accept(node, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG);
        if (!"java/lang/Enum".equals(node.superName)) return names;
        for (org.objectweb.asm.tree.FieldNode f : node.fields) if ((f.access & Opcodes.ACC_ENUM) != 0) names.add(f.name);
        return names;
    }

    /**
     * {@code valueOf(String)} of an enum the mods extend, called or taken as a method reference: a mod asks with the name it (or another mod) passed to
     * {@code create}, and the constant is declared under another field name. Returns how many places changed.
     */
    static int lookups(Map<String, byte[]> classes, String modId) {
        Set<String> enums = new LinkedHashSet<>();
        for (Spec s : SPECS) enums.add(s.enumName());
        int places = 0;
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            String text = new String(e.getValue(), StandardCharsets.ISO_8859_1);
            if (!text.contains("valueOf") || enums.stream().noneMatch(text::contains)) continue;
            ClassNode node = new ClassNode();
            new ClassReader(e.getValue()).accept(node, 0);
            Map<String, MethodNode> bodies = new LinkedHashMap<>();
            int before = places;
            for (MethodNode m : node.methods) {
                if (m.instructions == null) continue;
                boolean called = false;
                for (AbstractInsnNode in : m.instructions.toArray()) {
                    if (in instanceof MethodInsnNode call && call.getOpcode() == Opcodes.INVOKESTATIC && enums.contains(call.owner) && isValueOf(call.owner, call.name, call.desc)) {
                        m.instructions.insertBefore(call, lookup(call.owner, modId));
                        m.instructions.remove(call);
                        called = true;
                        places++;
                    } else if (in instanceof InvokeDynamicInsnNode made) {
                        for (int a = 0; a < made.bsmArgs.length; a++) {
                            if (!(made.bsmArgs[a] instanceof Handle h) || h.getTag() != Opcodes.H_INVOKESTATIC || !enums.contains(h.getOwner())
                                    || !isValueOf(h.getOwner(), h.getName(), h.getDesc())) continue;
                            MethodNode body = bodies.computeIfAbsent(h.getOwner(), owner -> lookupMethod(owner, modId));
                            made.bsmArgs[a] = new Handle(Opcodes.H_INVOKESTATIC, node.name, body.name, body.desc, (node.access & Opcodes.ACC_INTERFACE) != 0);
                            places++;
                        }
                    }
                }
                if (called) m.maxStack += 2;
            }
            if (places == before) continue;
            node.methods.addAll(bodies.values());
            ClassWriter w = new ClassWriter(0);   // no jump or local changes: frames stay valid
            node.accept(w);
            e.setValue(w.toByteArray());
        }
        return places;
    }

    private static boolean isValueOf(String owner, String name, String desc) {
        return name.equals("valueOf") && desc.equals("(Ljava/lang/String;)L" + owner + ";");
    }

    /** With the name on the stack: {@code (Owner) EnumBind.valueOf(name, Owner.class, modId)}. */
    private static InsnList lookup(String owner, String modId) {
        InsnList code = new InsnList();
        code.add(new LdcInsnNode(Type.getObjectType(owner)));
        code.add(new LdcInsnNode(modId));
        code.add(new MethodInsnNode(Opcodes.INVOKESTATIC, BIND, "valueOf", VALUE_OF, false));
        code.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.CHECKCAST, owner));
        return code;
    }

    private static MethodNode lookupMethod(String owner, String modId) {
        MethodNode m = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC,
                "mcc$valueOf$" + owner.substring(owner.lastIndexOf('/') + 1), "(Ljava/lang/String;)L" + owner + ";", null, null);
        m.instructions.add(new org.objectweb.asm.tree.VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(lookup(owner, modId));
        m.instructions.add(new org.objectweb.asm.tree.InsnNode(Opcodes.ARETURN));
        m.maxStack = 3;
        m.maxLocals = 1;
        return m;
    }

    /**
     * A static method or constructor of the jar whose String parameter {@code param} becomes the constant name of a helper call it makes, as it came in
     * ({@code unchanged}) or perhaps with something added.
     */
    record Wrapper(Spec spec, int param, String where, boolean unchanged) {}

    /**
     * The index of the String parameter a static method passes on as the constant name (it is the method's only String parameter and the method
     * reads it), or -1. The name may be changed on the way ({@code prefix(name).toString()}): the constants are declared under the caller's constant,
     * and {@code EnumBind.declared} finds them by the namespaced name the helper is handed at run time.
     */
    static int nameParameter(MethodNode m) {
        if ((m.access & Opcodes.ACC_STATIC) == 0 || (m.access & Opcodes.ACC_SYNTHETIC) != 0) return -1;
        Type[] args = Type.getArgumentTypes(m.desc);
        int found = -1, slot = 0, foundSlot = -1;
        for (int i = 0; i < args.length; i++) {
            if (args[i].getDescriptor().equals("Ljava/lang/String;")) {
                if (found >= 0) return -1;
                found = i;
                foundSlot = slot;
            }
            slot += args[i].getSize();
        }
        if (found < 0) return -1;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.VarInsnNode v && v.getOpcode() == Opcodes.ALOAD && v.var == foundSlot) return found;
        }
        return -1;
    }

    /** The index of the method's String parameter that {@code value} is, as it came in, or -1. */
    static int passedParameter(MethodNode m, SourceValue value) {
        boolean isStatic = (m.access & Opcodes.ACC_STATIC) != 0;
        if (!isStatic && !m.name.equals("<init>") || value.insns.size() != 1
                || !(value.insns.iterator().next() instanceof org.objectweb.asm.tree.VarInsnNode load) || load.getOpcode() != Opcodes.ALOAD) return -1;
        for (AbstractInsnNode in : m.instructions) {
            if (in instanceof org.objectweb.asm.tree.VarInsnNode v && v.getOpcode() == Opcodes.ASTORE && v.var == load.var) return -1;
        }
        Type[] args = Type.getArgumentTypes(m.desc);
        for (int i = 0, slot = isStatic ? 0 : 1; i < args.length; slot += args[i++].getSize()) {
            if (slot == load.var) return args[i].getDescriptor().equals("Ljava/lang/String;") ? i : -1;
        }
        return -1;
    }

    private static Wrapper called(AbstractInsnNode in, Map<String, Wrapper> wrappers) {
        if (!(in instanceof MethodInsnNode call)) return null;
        boolean known = call.getOpcode() == Opcodes.INVOKESTATIC || call.getOpcode() == Opcodes.INVOKESPECIAL && call.name.equals("<init>");
        return known ? wrappers.get(call.owner + "." + call.name + call.desc) : null;
    }

    /** The wrapper a lambda or method reference runs, or null. */
    private static Wrapper lambda(AbstractInsnNode in, Map<String, Wrapper> wrappers) {
        if (!(in instanceof InvokeDynamicInsnNode made) || !made.bsm.getOwner().equals("java/lang/invoke/LambdaMetafactory")
                || !(made.bsmArgs[1] instanceof org.objectweb.asm.Handle body)) return null;
        boolean known = body.getTag() == Opcodes.H_INVOKESTATIC || body.getTag() == Opcodes.H_NEWINVOKESPECIAL;
        return known ? wrappers.get(body.getOwner() + "." + body.getName() + body.getDesc()) : null;
    }

    /**
     * The name a lambda is handed when it runs, as far as the code shows it: the one string constant in the call that takes the lambda, as in
     * {@code register("name", (name, properties) -> new ModItem(name, properties))}. Null when there is none or more than one.
     */
    private static SourceValue nameBesideLambda(MethodNode m, Frame<SourceValue>[] frames, AbstractInsnNode lambda) {
        for (int i = 0; i < m.instructions.size(); i++) {
            if (!(m.instructions.get(i) instanceof MethodInsnNode call) || frames[i] == null) continue;
            int argCount = Type.getArgumentTypes(call.desc).length;
            boolean takes = false;
            SourceValue name = null;
            int names = 0;
            for (int a = 0; a < argCount; a++) {
                SourceValue value = frames[i].getStack(frames[i].getStackSize() - argCount + a);
                if (value.insns.size() != 1) continue;
                AbstractInsnNode from = value.insns.iterator().next();
                if (from == lambda) takes = true;
                else if (from instanceof LdcInsnNode l && l.cst instanceof String) {
                    name = value;
                    names++;
                }
            }
            if (takes) return names == 1 ? name : null;
        }
        return null;
    }

    /**
     * Declares one constant per call of a wrapper with a string constant as its name; a call that passes the caller's own parameter makes the caller a
     * wrapper ({@code outer}), any other computed name stays unresolved.
     */
    private static void declareThroughWrappers(Map<String, byte[]> classes, String modId, Map<String, Wrapper> wrappers, Map<String, Wrapper> outer,
            Map<String, Entry> seen, Result result) {
        for (Map.Entry<String, byte[]> e : classes.entrySet()) {
            String text = new String(e.getValue(), StandardCharsets.ISO_8859_1);
            boolean mentions = false;
            for (String key : wrappers.keySet()) {
                String owner = key.substring(0, key.lastIndexOf('.', key.indexOf('(')));
                if (text.contains(owner)) { mentions = true; break; }
            }
            if (!mentions) continue;
            ClassNode node = new ClassNode();
            new ClassReader(e.getValue()).accept(node, 0);
            for (MethodNode m : node.methods) {
                if (m.instructions == null || m.instructions.size() == 0) continue;
                boolean calls = false;
                for (AbstractInsnNode in : m.instructions) {
                    if (called(in, wrappers) != null || lambda(in, wrappers) != null) { calls = true; break; }
                }
                if (!calls) continue;
                Frame<SourceValue>[] frames;
                try {
                    frames = new Analyzer<>(new SourceInterpreter()).analyze(node.name, m);
                } catch (AnalyzerException ex) {
                    result.unresolved.add(node.name + "." + m.name + ": " + ex.getMessage());
                    continue;
                }
                for (int i = 0; i < m.instructions.size(); i++) {
                    AbstractInsnNode in = m.instructions.get(i);
                    Wrapper w = called(in, wrappers);
                    if (w == null) w = lambda(in, wrappers);
                    Frame<SourceValue> frame = frames[i];
                    if (w == null || frame == null) continue;
                    // a lambda's first parameters are the values it was made with, the others come from whoever runs it
                    int argCount = Type.getArgumentTypes(in instanceof MethodInsnNode call ? call.desc : ((InvokeDynamicInsnNode) in).desc).length;
                    SourceValue value = w.param() < argCount ? frame.getStack(frame.getStackSize() - argCount + w.param()) : nameBesideLambda(m, frames, in);
                    if (value == null) {
                        result.unresolved.add(node.name + "." + m.name + ": " + w.spec().name() + " through " + w.where() + ", run by a lambda whose name is not in sight");
                        continue;
                    }
                    String constant = value.insns.size() == 1 && value.insns.iterator().next() instanceof LdcInsnNode l && l.cst instanceof String c ? c : null;
                    String field = constant == null ? null : fieldName(modId, constant);
                    int passed = constant == null ? passedParameter(m, value) : -1;
                    if (passed >= 0) {
                        outer.put(node.name + "." + m.name + m.desc, new Wrapper(w.spec(), passed, node.name + "." + m.name, w.unchanged()));
                        continue;
                    }
                    if (field == null || !SourceVersion.isIdentifier(field)) {
                        result.unresolved.add(node.name + "." + m.name + ": " + w.spec().name() + " through " + w.where() + " with a computed constant name");
                        continue;
                    }
                    String key = constant.contains(":") ? constant.toLowerCase(Locale.ROOT) : modId + ":" + constant.toLowerCase(Locale.ROOT);
                    List<String> params = new ArrayList<>();
                    for (String p : w.spec().params()) params.add(p.equals("@name") ? quote(key) : p);
                    seen.putIfAbsent(w.spec().enumName() + "." + field, new Entry(w.spec().enumName(), field, w.spec().ctor(), params));
                    // the helper is handed the mod's own name at run time: EnumBind.declared finds the constant by it
                    if (w.unchanged() && !field.equals(constant)) result.renamed.putIfAbsent(w.spec().enumName() + "\t" + field, constant);
                }
            }
        }
    }

    /** The declaration file (NeoForge's enum extension format). */
    public static String json(List<Entry> entries) {
        StringBuilder out = new StringBuilder("{\n  \"entries\": [\n");
        for (int i = 0; i < entries.size(); i++) {
            Entry e = entries.get(i);
            // ArmPose's extension constructor rejects null callbacks before the legacy create call can bind its real callback.
            String parameters = e.enumName().equals("net/minecraft/client/model/HumanoidModel$ArmPose")
                    ? "{\"class\": \"" + MIGRATE + "ClientArmPoseParameters1201\", \"method\": \"parameter\"}"
                    : "[" + String.join(", ", e.params()) + "]";
            out.append("    {\"enum\": ").append(quote(e.enumName())).append(", \"name\": ").append(quote(e.field()))
                    .append(", \"constructor\": ").append(quote(e.ctor())).append(", \"parameters\": ").append(parameters).append("}")
                    .append(i + 1 < entries.size() ? ",\n" : "\n");
        }
        return out.append("  ]\n}\n").toString();
    }

    /** The constants as a JSON array, or a single method reference object as it is. */
    static String parameters(List<String> params) {
        if (params.size() == 1 && params.get(0).startsWith("{")) return params.get(0);
        return "[" + String.join(", ", params) + "]";
    }

    private static final Pattern MODS_BLOCK = Pattern.compile("(?m)^\\s*\\[\\[mods\\]\\]\\s*(?:#.*)?$");   // "[[mods]] #mandatory": the template's trailing comment
    private static final Pattern MOD_ID = Pattern.compile("(?m)^\\s*modId\\s*=\\s*[\"']([^\"']+)[\"']");

    /** The first mod id the toml declares (the mod the declaration belongs to), or null. */
    public static String firstModId(String toml) {
        Matcher block = MODS_BLOCK.matcher(toml);
        if (!block.find()) return null;
        Matcher id = MOD_ID.matcher(toml);
        return id.find(block.end()) ? id.group(1) : null;
    }

    /** Adds {@code enumExtensions} to the first {@code [[mods]]} block (replacing one the jar had: a 1.20.1 jar had none). */
    public static String withDeclaration(String toml) {
        Matcher block = MODS_BLOCK.matcher(toml);
        if (!block.find()) return toml;
        String line = "enumExtensions=\"" + RESOURCE + "\"";
        Matcher existing = Pattern.compile("(?m)^\\s*enumExtensions\\s*=.*$").matcher(toml);
        if (existing.find()) return toml.substring(0, existing.start()) + line + toml.substring(existing.end());
        return toml.substring(0, block.end()) + "\n" + line + toml.substring(block.end());
    }

    /** Runs the pass on a translated jar's classes and resources (no-op without helper calls). */
    public static Result apply(Map<String, byte[]> classes, Map<String, byte[]> resources) {
        byte[] tomlBytes = resources.get("META-INF/neoforge.mods.toml");
        if (tomlBytes == null) return new Result();
        String toml = new String(tomlBytes, StandardCharsets.UTF_8);
        String modId = firstModId(toml);
        if (modId == null) return new Result();
        Result result = apply(classes, modId);
        lookups(classes, modId);
        if (!result.entries.isEmpty()) {
            resources.put(RESOURCE, json(result.entries).getBytes(StandardCharsets.UTF_8));
            resources.put("META-INF/neoforge.mods.toml", withDeclaration(toml).getBytes(StandardCharsets.UTF_8));
        }
        if (!result.renamed.isEmpty()) resources.put(NAMES, names(result.renamed).getBytes(StandardCharsets.UTF_8));
        return result;
    }

    /** The {@link #NAMES} file: {@code enum TAB field TAB name} per line. */
    static String names(Map<String, String> renamed) {
        StringBuilder out = new StringBuilder();
        for (Map.Entry<String, String> e : renamed.entrySet()) out.append(e.getKey()).append('\t').append(e.getValue()).append('\n');
        return out.toString();
    }

    private static Spec spec(MethodInsnNode call) {
        for (Spec s : SPECS) if (s.owner().equals(call.owner) && s.name().equals(call.name) && s.desc().equals(call.desc)) return s;
        return null;
    }

    private static boolean callsHelper(MethodNode m) {
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode call && spec(call) != null) return true;
        return false;
    }

    private static boolean mentionsHelper(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        for (Spec s : SPECS) if (text.contains(s.name())) return true;
        return false;
    }

    private static String quote(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
