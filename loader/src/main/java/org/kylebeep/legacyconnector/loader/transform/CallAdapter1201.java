package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Reconnects a call whose exact signature the 1.21.1 side (Minecraft, NeoForge or an installed native library) no longer has to the method of the same
 * name that took its place, when the two differ only in ways that keep the meaning:
 * <ul>
 *   <li>a parameter or return type became a supertype or subtype (a cast where it narrows; a wrong object then fails as a ClassCastException);</li>
 *   <li>a value became an {@code Optional} or the layer's Forge {@code LazyOptional}, or the reverse (wrapped / unwrapped);</li>
 *   <li>a result or field became a holder of the value ({@code DeferredHolder}, any {@code Supplier}): its {@code get()} is read;</li>
 *   <li>a primitive widened ({@code int} to {@code long}, {@code float} to {@code double}, ...);</li>
 *   <li>the registry provider was added as a parameter (1.20.5: saving, loading, codecs);</li>
 *   <li>a {@code ResourceLocation} parameter was dropped (1.20.2: a recipe's id; no other type is ever left out: the value would be lost without a
 *       trace), or the result became {@code void} where the old one answered the receiver (fluent builders);</li>
 *   <li>a registry value became its {@code Holder} or the reverse (1.20.5: effects, attributes, enchantments), a plain buffer became the registry-aware
 *       one (stream codecs), or a boolean result became {@code void} (the call answers false, reported like every reconnection).</li>
 * </ul>
 * Unlike a stand-in, the call keeps working. It is written where it stands: the arguments go to fresh locals and are loaded back converted, so the call keeps
 * the access the mod's own code had (protected methods, {@code super} calls) and no stack map frame changes (the inserted code has no branches). The
 * candidate is taken only when exactly one plan has the lowest cost; anything else stays a stand-in. A field the 1.21.1 side declares under the same name
 * with another type is read and written the same way ({@link #fieldConv}). Every version reaches 1.21.1 through this last step,
 * so the reconnection works for mods of every source version.
 */
final class CallAdapter1201 implements Opcodes {
    private CallAdapter1201() {
    }

    static final String LAZY = "legacyconnector/v1_20_1/net/minecraftforge/common/util/LazyOptional";
    static final String OPTIONAL = "java/util/Optional";
    static final String PROVIDER = "net/minecraft/core/HolderLookup$Provider";
    static final String SUPPLIER = "java/util/function/Supplier";
    static final String CONTEXT = Mc1201Tables.HELPER_PACKAGE + "MigrateContext";
    static final String HOLDER = "net/minecraft/core/Holder";
    static final String HOLDERS = Mc1201Tables.HELPER_PACKAGE + "HolderCompat";
    static final String BUF = "net/minecraft/network/FriendlyByteBuf";
    private static final String DROPPABLE = "Lnet/minecraft/resources/ResourceLocation;";
    /** 1.20.1's {@code ArmorMaterial}: an interface then, a record in a registry now, so a holder of it is turned into the stand-in and back. */
    static final String ARMOR = Mc1201Tables.HELPER_PACKAGE + "LegacyArmorMaterial";
    private static final String ARMOR_COMPAT = Mc1201Tables.HELPER_PACKAGE + "ArmorCompat";
    private static final String TAG_MODIFIER = "net/minecraft/world/level/levelgen/structure/templatesystem/rule/blockentity/RuleBlockEntityModifier";
    static final String REGISTRY_BUF = "net/minecraft/network/RegistryFriendlyByteBuf";

    /** What the adapter needs to know about the 1.21.1 side. */
    interface Lookup {
        /** Descriptors of the methods called {@code name} that {@code owner} declares or inherits (constructors: declares), static ones marked by a leading '!'. */
        Collection<String> candidates(String owner, String name);

        /** True when a value of class {@code from} may be used where {@code to} is expected (null-safe; unknown classes answer false). */
        boolean assignable(String from, String to);
    }

    /** One argument of the new call: taken from old argument {@code from} (converted by {@code conv}), or the provider ({@code from} = -1). */
    record Arg(int from, Conv conv) {
    }

    /** A conversion between two types and its cost (0: none needed). */
    enum Conv {
        SAME(0), CAST(2), WRAP_OPTIONAL(1), UNWRAP_OPTIONAL(2), WRAP_LAZY(1), UNWRAP_LAZY(2), LAZY_FROM_OPTIONAL(2), OPTIONAL_FROM_LAZY(2),
        I2L(1), I2F(1), I2D(1), L2F(1), L2D(1), F2D(1), DISCARD(1), FLUENT(2), PROVIDER(1), NARROW(3), UNWRAP_SUPPLIER(2),
        TO_HOLDER(2), UNWRAP_HOLDER(2), HOLDER_SUPPLIER(2), REGISTRY_BUF(1), FALSE_RESULT(4), TAG_MODIFIER(2);

        final int cost;

        Conv(int cost) {
            this.cost = cost;
        }
    }

    /** A way to call {@code desc} for a call written against {@code oldDesc}. */
    record Plan(String desc, List<Arg> args, Conv ret, int cost, String change, String name) {
        Plan(String desc, List<Arg> args, Conv ret, int cost, String change) {
            this(desc, args, ret, cost, change, null);
        }
    }

    /**
     * The cheapest unique plan for the call, or null (none, or two equally cheap ones with different targets). A getter that has no method of its name
     * left is also tried under its record accessor name, the way Minecraft turned classes into records ({@code getScale()} -> {@code scale()},
     * {@code isLocked()} -> {@code locked()}, authlib's {@code getId()} -> {@code id()}).
     */
    static Plan plan(MethodInsnNode call, Lookup lookup) {
        Plan p = plan(call, call.name, false, lookup);
        if (p != null) return p;
        String accessor = accessorName(call.name);
        if (accessor == null || Type.getArgumentTypes(call.desc).length != 0 || call.getOpcode() == INVOKESTATIC) return null;
        p = plan(call, accessor, true, lookup);
        if (p == null) return null;
        return new Plan(p.desc, p.args, p.ret, p.cost + 1, "renamed to the record accessor " + accessor + "()" + (p.change.equals("types converted") ? "" : "; " + p.change), accessor);
    }

    /** {@code getFoo} / {@code isFoo} -> {@code foo}; null for any other name. */
    static String accessorName(String name) {
        int cut = name.startsWith("get") ? 3 : name.startsWith("is") ? 2 : -1;
        if (cut < 0 || name.length() <= cut || !Character.isUpperCase(name.charAt(cut))) return null;
        return Character.toLowerCase(name.charAt(cut)) + name.substring(cut + 1);
    }

    private static Plan plan(MethodInsnNode call, String name, boolean sameDescAllowed, Lookup lookup) {
        boolean wantStatic = call.getOpcode() == INVOKESTATIC;
        boolean ctor = name.equals("<init>");
        Plan best = null;
        boolean tie = false;
        for (String cand : lookup.candidates(call.owner, name)) {
            boolean isStatic = cand.startsWith("!");
            String d = isStatic ? cand.substring(1) : cand;
            if (isStatic != wantStatic || (!sameDescAllowed && d.equals(call.desc))) continue;
            Plan p = d.equals(call.desc) ? new Plan(d, List.of(), Conv.SAME, 0, "types converted") : plan(call.desc, d, ctor, !wantStatic && !ctor, call.owner, lookup);
            if (p == null) continue;
            if (best == null || p.cost < best.cost) {
                best = p;
                tie = false;
            } else if (p.cost == best.cost && !p.desc.equals(best.desc)) tie = true;
        }
        return tie ? null : best;
    }

    static Plan plan(String oldDesc, String newDesc, boolean ctor, boolean instance, String owner, Lookup lookup) {
        Type[] o = Type.getArgumentTypes(oldDesc), n = Type.getArgumentTypes(newDesc);
        Type oRet = Type.getReturnType(oldDesc), nRet = Type.getReturnType(newDesc);
        Conv ret = ctor ? Conv.SAME : retConv(nRet, oRet, instance, owner, lookup);
        if (ret == null) return null;
        Plan best = null;
        if (n.length == o.length) best = aligned(o, n, -1, -1, lookup);
        else if (n.length == o.length + 1) {
            for (int k = 0; k < n.length; k++) {
                if (!n[k].getDescriptor().equals("L" + PROVIDER + ";")) continue;
                Plan p = aligned(o, n, k, -1, lookup);
                if (p != null && (best == null || p.cost < best.cost)) best = p;
            }
        } else if (n.length == o.length - 1 && n.length > 0) { // a target that takes nothing at all would swallow everything the call said
            Plan only = null;
            int found = 0;
            for (int k = 0; k < o.length; k++) {
                // any other value left out would change what the call does with nobody told (a hoe's speed, a hit's entity): that stays unresolved
                if (!o[k].getDescriptor().equals(DROPPABLE)) continue;
                Plan p = aligned(o, n, -1, k, lookup);
                if (p == null) continue;
                found++;
                if (only == null || p.cost < only.cost) only = p;
            }
            best = found == 1 ? only : null; // dropping is only taken when exactly one parameter can go
        }
        if (best == null) return null;
        int cost = best.cost + ret.cost;
        String change = best.change;
        if (ret == Conv.FALSE_RESULT) change += "; the method no longer answers: the call answers false";
        else if (ret == Conv.UNWRAP_HOLDER || ret == Conv.TO_HOLDER) change += "; result " + (ret == Conv.UNWRAP_HOLDER ? "unwrapped from" : "wrapped in") + " its Holder";
        return new Plan(newDesc, best.args, ret, cost, change);
    }

    /** Pairs old and new arguments in order, with the provider inserted at {@code provider} or old argument {@code drop} left out. */
    private static Plan aligned(Type[] o, Type[] n, int provider, int drop, Lookup lookup) {
        List<Arg> args = new ArrayList<>();
        int cost = provider >= 0 ? Conv.PROVIDER.cost : drop >= 0 ? 3 : 0;
        int oi = 0;
        for (int ni = 0; ni < n.length; ni++) {
            if (ni == provider) {
                args.add(new Arg(-1, Conv.PROVIDER));
                continue;
            }
            if (oi == drop) oi++;
            Conv c = argConv(o[oi], n[ni], lookup);
            if (c == null) return null;
            args.add(new Arg(oi, c));
            cost += c.cost;
            oi++;
        }
        String change = provider >= 0 ? "provider added" : drop >= 0 ? "parameter " + (drop + 1) + " (" + o[drop].getClassName() + ") dropped" : "types converted";
        return new Plan(null, args, Conv.SAME, cost, change);
    }

    /** How a value of the old argument type becomes the new parameter type. */
    static Conv argConv(Type from, Type to, Lookup lookup) {
        if (from.equals(to)) return Conv.SAME;
        Conv p = primitive(from, to);
        if (p != null) return p;
        if (!ref(from) || !ref(to)) return null;
        String f = name(from), t = name(to);
        if (t.equals("java/lang/Object") || lookup.assignable(f, t)) return Conv.SAME;
        if (t.equals(OPTIONAL) && f.equals(LAZY)) return Conv.OPTIONAL_FROM_LAZY;
        if (t.equals(LAZY) && f.equals(OPTIONAL)) return Conv.LAZY_FROM_OPTIONAL;
        if (t.equals(OPTIONAL)) return Conv.WRAP_OPTIONAL;
        if (t.equals(LAZY)) return Conv.WRAP_LAZY;
        // the block entity tag of a processor rule became an object that changes the tag (1.20): the optional held the tag, not that object
        if (f.equals(OPTIONAL) && t.equals(TAG_MODIFIER)) return Conv.TAG_MODIFIER;
        if (f.equals(OPTIONAL)) return Conv.UNWRAP_OPTIONAL;
        if (f.equals(LAZY)) return Conv.UNWRAP_LAZY;
        // the buffer became registry-aware (1.20.5 stream codecs): the same bytes, seen with the registries
        if (t.equals(REGISTRY_BUF) && f.equals(BUF)) return Conv.REGISTRY_BUF;
        // a registry value became its Holder (effects, attributes, enchantments, potions: 1.20.5), or the reverse
        if (t.equals(HOLDER) && registryValue(f) && !lookup.assignable(f, HOLDER)) return Conv.TO_HOLDER;
        // a supplier of a registry value became the value's holder: a supplier of it again, not the value
        if (f.equals(HOLDER) && t.equals(SUPPLIER)) return Conv.HOLDER_SUPPLIER;
        if (f.equals(HOLDER) && (!standIn(t) || t.equals(ARMOR))) return Conv.UNWRAP_HOLDER;
        if (f.equals("java/lang/Object") || lookup.assignable(t, f)) return Conv.NARROW; // the new parameter is a subtype of what the mod passes
        return null;
    }

    /** How the new method's result becomes what the old call left on the stack. */
    static Conv retConv(Type from, Type to, boolean instance, String owner, Lookup lookup) {
        if (from.equals(to)) return Conv.SAME;
        if (to.getSort() == Type.VOID) return from.getSort() == Type.VOID ? Conv.SAME : Conv.DISCARD;
        if (from.getSort() == Type.VOID) {
            // a fluent method that no longer answers its receiver: the receiver is the result
            if (instance && ref(to) && (name(to).equals(owner) || lookup.assignable(owner, name(to)))) return Conv.FLUENT;
            // a hook whose answer was dropped (1.20.1 EventHooks.onPistonMovePost answered "cancelled" for an event nobody can cancel): false
            return to.getSort() == Type.BOOLEAN ? Conv.FALSE_RESULT : null;
        }
        Conv p = primitive(from, to);
        if (p != null) return p;
        if (!ref(from) || !ref(to)) return null;
        String f = name(from), t = name(to);
        if (t.equals("java/lang/Object") || lookup.assignable(f, t)) return Conv.SAME;
        if (t.equals(OPTIONAL) && f.equals(LAZY)) return Conv.OPTIONAL_FROM_LAZY;
        if (t.equals(LAZY) && f.equals(OPTIONAL)) return Conv.LAZY_FROM_OPTIONAL;
        if (t.equals(OPTIONAL)) return Conv.WRAP_OPTIONAL;
        if (t.equals(LAZY)) return Conv.WRAP_LAZY;
        if (f.equals(OPTIONAL)) return Conv.UNWRAP_OPTIONAL;
        if (f.equals(LAZY)) return Conv.UNWRAP_LAZY;
        if (lookup.assignable(t, f)) return Conv.CAST; // the new method answers a supertype: the old call's type is cast back
        // a supplier of a registry value became the value's holder: a supplier of it again, not the value
        if (f.equals(HOLDER) && t.equals(SUPPLIER)) return Conv.HOLDER_SUPPLIER;
        if (f.equals(HOLDER) && (!standIn(t) || t.equals(ARMOR))) return Conv.UNWRAP_HOLDER;
        if (t.equals(HOLDER) && registryValue(f)) return Conv.TO_HOLDER;
        // the value became a holder of it (a registry entry is a DeferredHolder in 1.21.1): the holder's get() is the old value
        if (!f.equals(SUPPLIER) && lookup.assignable(f, SUPPLIER)) return Conv.UNWRAP_SUPPLIER;
        return null;
    }

    private static Conv primitive(Type from, Type to) {
        int f = from.getSort(), t = to.getSort();
        if (f == Type.INT || f == Type.SHORT || f == Type.BYTE || f == Type.CHAR) {
            if (t == Type.LONG) return Conv.I2L;
            if (t == Type.FLOAT) return Conv.I2F;
            if (t == Type.DOUBLE) return Conv.I2D;
            if (t == Type.INT) return Conv.SAME;
        }
        if (f == Type.LONG && t == Type.FLOAT) return Conv.L2F;
        if (f == Type.LONG && t == Type.DOUBLE) return Conv.L2D;
        if (f == Type.FLOAT && t == Type.DOUBLE) return Conv.F2D;
        return null;
    }

    /** A layer stand-in type ({@code LegacyEnchantment}...): a holder's value is the 1.21.1 object, which no cast turns into the stand-in. */
    private static boolean standIn(String internalName) {
        return internalName.startsWith("org/kylebeep/") || internalName.startsWith("legacyconnector/");
    }

    /**
     * A type whose values a registry may hold (a Minecraft class outside the id and tag types, or the stand-ins of enchantments and armor materials): only such a value is
     * wrapped into a Holder, never a name or a key that merely looks up one.
     */
    private static boolean registryValue(String internalName) {
        if (internalName.equals(Mc1201Tables.HELPER_PACKAGE + "LegacyEnchantment") || internalName.equals(ARMOR)) return true;
        return internalName.startsWith("net/minecraft/") && !internalName.startsWith("net/minecraft/resources/") && !internalName.startsWith("net/minecraft/tags/")
                && !internalName.equals(HOLDER) && !internalName.startsWith("net/minecraft/core/Holder");
    }

    private static boolean ref(Type t) {
        return t.getSort() == Type.OBJECT || t.getSort() == Type.ARRAY;
    }

    private static String name(Type t) {
        return t.getSort() == Type.ARRAY ? t.getDescriptor() : t.getInternalName();
    }

    /**
     * Rewrites {@code call} in {@code m} to {@code plan}. The receiver (if any) stays on the stack; the old arguments are stored in fresh locals and loaded
     * back in the new order, converted.
     */
    static void apply(MethodNode m, MethodInsnNode call, Plan plan) {
        Type[] o = Type.getArgumentTypes(call.desc);
        Type[] n = Type.getArgumentTypes(plan.desc);
        Type oRet = Type.getReturnType(call.desc);
        int[] slot = new int[o.length];
        int next = m.maxLocals;
        for (int i = 0; i < o.length; i++) {
            slot[i] = next;
            next += o[i].getSize();
        }
        InsnList before = new InsnList();
        for (int i = o.length - 1; i >= 0; i--) before.add(new VarInsnNode(o[i].getOpcode(ISTORE), slot[i]));
        if (plan.ret == Conv.FLUENT) before.add(new InsnNode(DUP)); // the receiver, kept as the result
        for (int j = 0; j < n.length; j++) {
            Arg a = plan.args.get(j);
            if (a.from < 0) {
                before.add(new MethodInsnNode(INVOKESTATIC, CONTEXT, "provider", "()L" + PROVIDER + ";", false));
                continue;
            }
            before.add(new VarInsnNode(o[a.from].getOpcode(ILOAD), slot[a.from]));
            if (a.conv == Conv.TO_HOLDER && o[a.from].getSort() == Type.OBJECT && o[a.from].getInternalName().equals(ARMOR)) {
                // an item being made registers its material, a question about one does not (ArmorCompat)
                before.add(new MethodInsnNode(INVOKESTATIC, ARMOR_COMPAT, call.name.equals("<init>") ? "holder" : "lookup", "(L" + ARMOR + ";)L" + HOLDER + ";", false));
                continue;
            }
            convert(before, a.conv, n[j]);
        }
        InsnList after = new InsnList();
        if (plan.ret == Conv.DISCARD) discard(after, Type.getReturnType(plan.desc));
        else convert(after, plan.ret, oRet);
        m.instructions.insertBefore(call, before);
        m.instructions.insert(call, after);
        call.desc = plan.desc;
        if (plan.name != null) call.name = plan.name;
        m.maxLocals = next;
        int width = 2;
        for (Type t : n) width += t.getSize();
        m.maxStack = Math.max(m.maxStack, 0) + width + 2;
    }

    private static void convert(InsnList out, Conv c, Type target) {
        switch (c) {
            case SAME, FLUENT, PROVIDER -> {
            }
            case CAST, NARROW -> out.add(new TypeInsnNode(CHECKCAST, target.getSort() == Type.ARRAY ? target.getDescriptor() : target.getInternalName()));
            case WRAP_OPTIONAL -> out.add(new MethodInsnNode(INVOKESTATIC, OPTIONAL, "ofNullable", "(Ljava/lang/Object;)Ljava/util/Optional;", false));
            case WRAP_LAZY -> out.add(new MethodInsnNode(INVOKESTATIC, LAZY, "ofNullable", "(Ljava/lang/Object;)L" + LAZY + ";", false));
            case UNWRAP_OPTIONAL -> {
                out.add(new InsnNode(ACONST_NULL));
                out.add(new MethodInsnNode(INVOKEVIRTUAL, OPTIONAL, "orElse", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                out.add(new TypeInsnNode(CHECKCAST, target.getSort() == Type.ARRAY ? target.getDescriptor() : target.getInternalName()));
            }
            case UNWRAP_LAZY -> {
                out.add(new InsnNode(ACONST_NULL));
                out.add(new MethodInsnNode(INVOKEVIRTUAL, LAZY, "orElse", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                out.add(new TypeInsnNode(CHECKCAST, target.getSort() == Type.ARRAY ? target.getDescriptor() : target.getInternalName()));
            }
            case LAZY_FROM_OPTIONAL -> {
                out.add(new InsnNode(ACONST_NULL));
                out.add(new MethodInsnNode(INVOKEVIRTUAL, OPTIONAL, "orElse", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
                out.add(new MethodInsnNode(INVOKESTATIC, LAZY, "ofNullable", "(Ljava/lang/Object;)L" + LAZY + ";", false));
            }
            case UNWRAP_SUPPLIER -> {
                out.add(new MethodInsnNode(INVOKEINTERFACE, SUPPLIER, "get", "()Ljava/lang/Object;", true));
                out.add(new TypeInsnNode(CHECKCAST, target.getSort() == Type.ARRAY ? target.getDescriptor() : target.getInternalName()));
            }
            case OPTIONAL_FROM_LAZY -> out.add(new MethodInsnNode(INVOKEVIRTUAL, LAZY, "resolve", "()Ljava/util/Optional;", false));
            case I2L -> out.add(new InsnNode(Opcodes.I2L));
            case I2F -> out.add(new InsnNode(Opcodes.I2F));
            case I2D -> out.add(new InsnNode(Opcodes.I2D));
            case L2F -> out.add(new InsnNode(Opcodes.L2F));
            case L2D -> out.add(new InsnNode(Opcodes.L2D));
            case F2D -> out.add(new InsnNode(Opcodes.F2D));
            case TO_HOLDER -> out.add(new MethodInsnNode(INVOKESTATIC, HOLDERS, "holderOf", "(Ljava/lang/Object;)L" + HOLDER + ";", false));
            case UNWRAP_HOLDER -> {
                if (target.getSort() == Type.OBJECT && target.getInternalName().equals(ARMOR)) {
                    out.add(new MethodInsnNode(INVOKESTATIC, ARMOR_COMPAT, "material", "(L" + HOLDER + ";)L" + ARMOR + ";", false));
                    return;
                }
                out.add(new MethodInsnNode(INVOKESTATIC, HOLDERS, "valueOf", "(L" + HOLDER + ";)Ljava/lang/Object;", false));
                out.add(new TypeInsnNode(CHECKCAST, target.getSort() == Type.ARRAY ? target.getDescriptor() : target.getInternalName()));
            }
            case HOLDER_SUPPLIER -> out.add(new MethodInsnNode(INVOKESTATIC, HOLDERS, "supplier", "(Ljava/lang/Object;)L" + SUPPLIER + ";", false));
            case REGISTRY_BUF -> out.add(new MethodInsnNode(INVOKESTATIC, CONTEXT, "registryBuf", "(L" + BUF + ";)L" + REGISTRY_BUF + ";", false));
            case TAG_MODIFIER -> out.add(new MethodInsnNode(INVOKESTATIC, "org/kylebeep/legacyconnector/v1_16_5/world/Processors1165", "tagModifier",
                    "(L" + OPTIONAL + ";)L" + TAG_MODIFIER + ";", false));
            case FALSE_RESULT -> out.add(new InsnNode(ICONST_0));
            case DISCARD -> throw new IllegalStateException("a discarded result is handled by apply");
        }
    }

    /**
     * The conversion for a field the 1.21.1 side declares under the same name with another type: a read converts the new type to the old, a write the
     * old to the new. Null when the types do not convert (only casts, wraps, unwraps and widenings: a field has no provider or fluent form).
     */
    static Conv fieldConv(Type oldType, Type newType, boolean read, Lookup lookup) {
        Conv c = read ? retConv(newType, oldType, false, null, lookup) : argConv(oldType, newType, lookup);
        return c == null || c == Conv.DISCARD || c == Conv.FLUENT || c == Conv.PROVIDER || c == Conv.FALSE_RESULT ? null : c;
    }

    /** Rewrites a field instruction to the field's new type; the value is converted right after a read or right before a write. */
    static void applyField(MethodNode m, org.objectweb.asm.tree.FieldInsnNode fi, String newDesc, Conv c) {
        applyField(m, fi, newDesc, c, Type.getType(fi.desc));
    }

    /**
     * What a read of a field leaves for the mod. A library's enum of materials or the like had constants of its own type; when they became holders
     * ({@code Holder<ArmorMaterial> COPPER}), what they hold ({@code held}, null: not known) is no longer of that type, and the mod goes on with the
     * interface the enum had.
     */
    static Type readAs(Type oldType, String held, Lookup lookup) {
        if (held == null || oldType.getSort() != Type.OBJECT) return oldType;
        String old = oldType.getInternalName();
        if (held.equals("net/minecraft/world/item/ArmorMaterial")) return old.startsWith("net/minecraft/") ? oldType : Type.getObjectType(ARMOR);
        return lookup.assignable(held, old) || lookup.assignable(old, held) ? oldType : Type.getObjectType(held);
    }

    /** As above; {@code readAs} is the type a read leaves ({@link #readAs}). */
    static void applyField(MethodNode m, org.objectweb.asm.tree.FieldInsnNode fi, String newDesc, Conv c, Type readAs) {
        boolean read = fi.getOpcode() == GETFIELD || fi.getOpcode() == GETSTATIC;
        Type newType = Type.getType(newDesc);
        InsnList l = new InsnList();
        convert(l, c, read ? readAs : newType);
        if (read) m.instructions.insert(fi, l);
        else m.instructions.insertBefore(fi, l);
        fi.desc = newDesc;
        m.maxStack += 2;
    }

    /** {@link Conv#DISCARD} needs the size of what the new method answers; done here so {@link #convert} stays per value. */
    static void discard(InsnList out, Type newRet) {
        out.add(new InsnNode(newRet.getSize() == 2 ? POP2 : POP));
    }
}
