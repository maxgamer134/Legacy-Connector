package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Mixins into Forge's own custom ingredients. On Forge 1.19.2/1.20.1 {@code CompoundIngredient}, {@code DifferenceIngredient},
 * {@code IntersectionIngredient}, {@code PartialNBTIngredient} and {@code StrictNBTIngredient} were {@code Ingredient} subclasses, and a mod mixed methods
 * into them (extending Forge's {@code AbstractIngredient}) that override an interface default the mod gives every {@code Ingredient}. On 1.21.1 such an
 * ingredient is a plain {@code Ingredient} carrying a NeoForge {@code ICustomIngredient}: the compound ones are records of the same fields, the NBT ones
 * a {@code DataComponentIngredient}. Mixin refused the mixins (their super class is not in the target's hierarchy), and the plain wrapper answered the
 * interface default instead of the mixed-in method.
 *
 * <ul>
 *   <li>{@link #retarget}: the mixin goes onto the class that carries the ingredient at runtime (the record, or {@code DataComponentIngredient} for a
 *       target the class table turned into {@code Ingredient}), re-parented to that class's super class, when every {@code @Shadow} field exists there
 *       with its type and none of its methods would replace one of the carrier's. The interfaces of the mod whose default methods it overrides are added to
 *       the mixin, so the carrier implements them.</li>
 *   <li>{@link #dispatch}: such an interface default first asks the custom part of a plain {@code Ingredient} (the layer's
 *       {@code IngredientClasses1201.customPart}), when that part implements the interface: the wrapper answers what the 1.20.1 subclass answered.</li>
 * </ul>
 */
final class IngredientMixins1201 {
    private IngredientMixins1201() {}

    static final String INGREDIENT = "net/minecraft/world/item/crafting/Ingredient";
    static final String CUSTOM = "net/neoforged/neoforge/common/crafting/ICustomIngredient";
    /** What Forge's NBT ingredients are at runtime (their class rows point at Ingredient, the factories at the data-component ingredient). */
    static final String NBT_CARRIER = "net/neoforged/neoforge/common/crafting/DataComponentIngredient";
    /** Forge's partial NBT ingredient made by the layer; its class row points at Ingredient too, so a mixin of either NBT ingredient goes onto every carrier. */
    static final String PARTIAL_CARRIER = "org/kylebeep/legacyconnector/v1_20_1/migrate/PartialNbtIngredient1201";
    /** Forge's strict NBT ingredient made by the layer, the third carrier. */
    static final String STRICT_CARRIER = "org/kylebeep/legacyconnector/v1_20_1/migrate/StrictNbtIngredient1201";
    private static final Set<String> BASES = Set.of("legacyconnector/v1_20_1/net/minecraftforge/common/crafting/AbstractIngredient",
            "net/minecraftforge/common/crafting/AbstractIngredient");
    private static final String SHADOW = "Lorg/spongepowered/asm/mixin/Shadow;";
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/Mixin;";
    private static final String HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/IngredientClasses1201";

    static boolean isIngredientBase(String name) {
        return name != null && BASES.contains(name);
    }

    /** The class that carries an ingredient of the (renamed) mixin target at runtime, or null when the target is no custom ingredient. */
    static String carrier(String target, Mc1201Hierarchy h) {
        if (INGREDIENT.equals(target)) return NBT_CARRIER;
        if (!h.isMinecraft(target)) return null;
        return h.supers(target).contains(CUSTOM) ? target : null;
    }

    /** Moves a mixin of a Forge custom ingredient onto its 1.21.1 carrier (see the class comment). Returns the reason it cannot, or null when it moved. */
    static String retarget(ClassNode node, AnnotationNode mixin, List<String> targets, Mc1201Hierarchy h) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0 || !isIngredientBase(node.superName) || targets.isEmpty()) return "not an ingredient mixin";
        Set<String> carriers = new LinkedHashSet<>();
        for (String t : targets) {
            String c = carrier(t, h);
            if (c == null) return "target " + t + " carries no custom ingredient in 1.21.1";
            carriers.add(c);
        }
        if (carriers.contains(NBT_CARRIER)) carriers.addAll(List.of(PARTIAL_CARRIER, STRICT_CARRIER));
        String sup = null;
        for (String c : carriers) {
            // a class of the layer: its super class is Object, as the data component ingredient's is
            if (c.equals(PARTIAL_CARRIER) || c.equals(STRICT_CARRIER)) continue;
            List<String> s = h.supers(c);
            String cs = s.isEmpty() ? null : s.get(0);
            if (cs == null || (sup != null && !sup.equals(cs))) return "carriers " + carriers + " have different super classes";
            sup = cs;
        }
        // @Shadow fields: present on every carrier with the same type
        for (FieldNode f : node.fields) {
            if (!annotated(f.invisibleAnnotations, f.visibleAnnotations)) continue;
            for (String c : carriers) {
                McMembers1201.Members m = McMembers1201.get(c);
                if (m == null || !m.fields().contains(f.name + ":" + f.desc)) return "@Shadow " + f.name + " is no field of " + c;
            }
        }
        // the mixin's own methods: none may replace one of the carrier's, and no call may go to the old super class (other than its constructor)
        for (MethodNode m : node.methods) {
            if (m.name.equals("<init>") || m.name.equals("<clinit>")) continue;
            if (annotated(m.invisibleAnnotations, m.visibleAnnotations)) return "@Shadow method " + m.name + " (the old parent's)";
            for (String c : carriers) {
                McMembers1201.Members cm = McMembers1201.get(c);
                if (cm != null && cm.methods().contains(m.name + m.desc)) return m.name + m.desc + " would replace " + c + "'s own";
            }
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL && isIngredientBase(mi.owner)) return "calls its old parent " + mi.name;
            }
        }
        // move it: targets, parent, constructor's super call
        List<Object> types = new ArrayList<>();
        for (String c : carriers) types.add(Type.getObjectType(c));
        List<Object> values = new ArrayList<>();
        for (int i = 0; mixin.values != null && i + 1 < mixin.values.size(); i += 2) {
            String key = (String) mixin.values.get(i);
            if (key.equals("value") || key.equals("targets")) continue;
            values.add(key);
            values.add(mixin.values.get(i + 1));
        }
        values.add(0, types);
        values.add(0, "value");
        mixin.values = values;
        String old = node.superName;
        node.superName = sup;
        for (MethodNode m : node.methods) {
            if (m.instructions == null) continue;
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof MethodInsnNode mi && mi.getOpcode() == Opcodes.INVOKESPECIAL && mi.name.equals("<init>") && mi.owner.equals(old)) {
                    mi.owner = sup;
                    mi.desc = "()V";
                }
            }
        }
        // the mod's interfaces whose defaults the mixin's methods override: the carrier implements them, so the plain wrapper can ask it (dispatch)
        if (node.interfaces == null) node.interfaces = new ArrayList<>();
        for (MethodNode m : node.methods) {
            if ((m.access & Opcodes.ACC_STATIC) != 0 || m.name.startsWith("<")) continue;
            for (ClassNode itf : h.modClasses()) {
                if ((itf.access & Opcodes.ACC_INTERFACE) == 0 || find(itf.invisibleAnnotations, MIXIN) || find(itf.visibleAnnotations, MIXIN)) continue;
                if (declaresDefault(itf, m.name, m.desc) && !node.interfaces.contains(itf.name)) node.interfaces.add(itf.name);
            }
        }
        return null;
    }

    /**
     * Interface {@code node} of the mod declares a default that a mixin of a Forge custom ingredient overrides: each such default first hands the call to
     * the custom part of a plain {@code Ingredient} that implements the interface. Returns the defaults changed.
     */
    static int dispatch(ClassNode node, Mc1201Hierarchy h) {
        if ((node.access & Opcodes.ACC_INTERFACE) == 0 || find(node.invisibleAnnotations, MIXIN) || find(node.visibleAnnotations, MIXIN)) return 0;
        int changed = 0;
        for (MethodNode m : node.methods) {
            if ((m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT | Opcodes.ACC_PRIVATE)) != 0 || m.name.startsWith("<") || m.instructions == null) continue;
            if (!overriddenByIngredientMixin(m.name, m.desc, h)) continue;
            InsnList pre = new InsnList();
            LabelNode own = new LabelNode();
            pre.add(new VarInsnNode(Opcodes.ALOAD, 0));
            pre.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "customPart", "(Ljava/lang/Object;)Ljava/lang/Object;", false));
            pre.add(new InsnNode(Opcodes.DUP));
            pre.add(new TypeInsnNode(Opcodes.INSTANCEOF, node.name));
            LabelNode pop = new LabelNode();
            pre.add(new JumpInsnNode(Opcodes.IFEQ, pop));
            pre.add(new TypeInsnNode(Opcodes.CHECKCAST, node.name));
            int slot = 1;
            for (Type a : Type.getArgumentTypes(m.desc)) {
                pre.add(new VarInsnNode(a.getOpcode(Opcodes.ILOAD), slot));
                slot += a.getSize();
            }
            pre.add(new MethodInsnNode(Opcodes.INVOKEINTERFACE, node.name, m.name, m.desc, true));
            pre.add(new InsnNode(Type.getReturnType(m.desc).getOpcode(Opcodes.IRETURN)));
            pre.add(pop);
            pre.add(new InsnNode(Opcodes.POP));
            pre.add(own);
            m.instructions.insert(pre);
            m.maxStack += 2 + slot;
            changed++;
        }
        return changed;
    }

    private static boolean overriddenByIngredientMixin(String name, String desc, Mc1201Hierarchy h) {
        for (ClassNode c : h.modClasses()) {
            // the cheap test first: this runs for every default method of every mod interface over every mod class, and few classes are mixins
            if (!find(c.invisibleAnnotations, MIXIN) && !find(c.visibleAnnotations, MIXIN)) continue;
            if (!isIngredientBase(c.superName) && !isCarrierMixin(c)) continue;
            for (MethodNode m : c.methods) if (m.name.equals(name) && m.desc.equals(desc) && (m.access & Opcodes.ACC_STATIC) == 0) return true;
        }
        return false;
    }

    /** A mixin already moved onto a carrier (its targets are custom ingredients). */
    private static boolean isCarrierMixin(ClassNode c) {
        AnnotationNode a = null;
        if (c.invisibleAnnotations != null) for (AnnotationNode x : c.invisibleAnnotations) if (MIXIN.equals(x.desc)) { a = x; break; }
        if (a == null || a.values == null) return false;
        for (int i = 0; i + 1 < a.values.size(); i += 2) {
            if (a.values.get(i + 1) instanceof List<?> l) for (Object o : l) {
                if (o instanceof Type t && (t.getInternalName().equals(NBT_CARRIER) || t.getInternalName().startsWith("net/neoforged/neoforge/common/crafting/")
                        && t.getInternalName().endsWith("Ingredient"))) return true;
            }
        }
        return false;
    }

    private static boolean declaresDefault(ClassNode itf, String name, String desc) {
        for (MethodNode m : itf.methods) {
            if (m.name.equals(name) && m.desc.equals(desc) && (m.access & (Opcodes.ACC_ABSTRACT | Opcodes.ACC_STATIC)) == 0) return true;
        }
        return false;
    }

    private static boolean annotated(List<AnnotationNode> a, List<AnnotationNode> b) {
        return find(a, SHADOW) || find(b, SHADOW);
    }

    private static boolean find(List<AnnotationNode> list, String desc) {
        if (list == null) return false;
        for (AnnotationNode a : list) if (desc.equals(a.desc)) return true;
        return false;
    }
}
