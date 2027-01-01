package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AnnotationNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.FieldNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** A member a mixin adds under a name 1.21.1's class has by now ({@link MixinAddedMembers1201}); the mixins are made here, the game's members are the real index. */
class MixinAddedMembers1201Test implements Opcodes {
    private static final String BLOCK = "net/minecraft/world/level/block/Block";
    private static final String ENTITY = "net/minecraft/world/entity/Entity";
    private static final String LIVING = "net/minecraft/world/entity/LivingEntity";
    private static final String PROPERTIES = "Lnet/minecraft/world/level/block/state/BlockBehaviour$Properties;";
    private static final String MIXIN = "Lorg/spongepowered/asm/mixin/";

    private final List<String> notes = new ArrayList<>();

    private static ClassNode type(String name, int access, String... interfaces) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = access;
        n.name = name;
        n.superName = "java/lang/Object";
        n.interfaces = new ArrayList<>(List.of(interfaces));
        return n;
    }

    private static ClassNode mixin(String name, String target, String... interfaces) {
        ClassNode n = type(name, ACC_PUBLIC, interfaces);
        AnnotationNode a = new AnnotationNode(MIXIN + "Mixin;");
        a.values = new ArrayList<>(List.of("value", new ArrayList<>(List.of(Type.getObjectType(target)))));
        n.invisibleAnnotations = new ArrayList<>(List.of(a));
        return n;
    }

    private static List<AnnotationNode> marks(String... names) {
        List<AnnotationNode> out = new ArrayList<>();
        for (String s : names) out.add(new AnnotationNode(MIXIN + s + ";"));
        return out;
    }

    private static FieldNode field(ClassNode n, String name, String desc, String... marks) {
        FieldNode f = new FieldNode(ACC_PRIVATE, name, desc, null, null);
        f.visibleAnnotations = marks(marks);
        n.fields.add(f);
        return f;
    }

    private static MethodNode method(ClassNode n, int access, String name, String desc, String... marks) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        m.visibleAnnotations = marks(marks);
        if ((access & ACC_ABSTRACT) == 0) {
            Type r = Type.getReturnType(desc);
            if (r.getSort() != Type.VOID) m.instructions.add(new InsnNode(r.getSort() == Type.FLOAT ? FCONST_0 : r.getSort() == Type.OBJECT ? ACONST_NULL : ICONST_0));
            m.instructions.add(new InsnNode(r.getOpcode(IRETURN)));
            m.maxLocals = 8;
            m.maxStack = 2;
        }
        n.methods.add(m);
        return m;
    }

    private static MethodInsnNode call(ClassNode n, int op, String owner, String name, String desc) {
        MethodNode m = method(n, ACC_PUBLIC, "caller" + n.methods.size(), "()V");
        MethodInsnNode c = new MethodInsnNode(op, owner, name, desc, op == INVOKEINTERFACE);
        m.instructions.insert(c);
        m.instructions.insert(new VarInsnNode(ALOAD, 0));
        return c;
    }

    /** Runs the pass; {@code srg}: "class.member" to the name the jar has for it. An unrelated SRG field makes the jar one of SRG names. */
    private int run(Map<String, String> srg, Set<String> gameNames, ClassNode... classes) {
        ClassNode other = mixin("m/Other", "net/minecraft/world/item/Item");
        field(other, "lc$none", "I", "Shadow");
        List<ClassNode> nodes = new ArrayList<>(List.of(classes));
        nodes.add(other);
        Map<String, byte[]> raw = new HashMap<>();
        for (ClassNode n : nodes) {
            Map<Object, String> kept = new HashMap<>();
            for (FieldNode f : n.fields) {
                kept.put(f, f.name);
                f.name = n == other ? "field_1_a" : srg.getOrDefault(n.name + "." + f.name, f.name);
            }
            for (MethodNode m : n.methods) {
                kept.put(m, m.name);
                m.name = srg.getOrDefault(n.name + "." + m.name, m.name);
            }
            ClassWriter w = new ClassWriter(0);
            n.accept(w);
            raw.put(n.name, w.toByteArray());
            for (FieldNode f : n.fields) f.name = kept.get(f);
            for (MethodNode m : n.methods) m.name = kept.get(m);
        }
        var names = MixinAddedMembers1201.RawNames.of(raw);
        assertTrue(names.srgNamed());
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        for (ClassNode n : nodes) {
            h.add(n);
            names.translated(n.name, n);
        }
        return MixinAddedMembers1201.apply(nodes, h, names, () -> gameNames, Map.of(), notes);
    }

    @Test
    void fieldNamedLikeOneOfAnAncestorOfTheTarget() {
        ClassNode block = mixin("m/BlockMixin", BLOCK);
        FieldNode f = field(block, "properties", PROPERTIES, "Unique");
        MethodNode get = method(block, ACC_PUBLIC, "ownProperties", "()" + PROPERTIES);
        FieldInsnNode read = new FieldInsnNode(GETFIELD, "m/BlockMixin", "properties", PROPERTIES);
        get.instructions.insert(read);
        // another mixin of the mod that means the added field, one that means the game's, an accessor, and a mixin that extends the first
        ClassNode second = mixin("m/Second", BLOCK);
        FieldNode shadow = field(second, "properties", PROPERTIES, "Shadow");
        ClassNode third = mixin("m/Third", BLOCK);
        FieldNode games = field(third, "properties", PROPERTIES, "Shadow");
        ClassNode accessor = mixin("m/Access", BLOCK);
        accessor.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        MethodNode getter = method(accessor, ACC_PUBLIC | ACC_ABSTRACT, "getProperties", "()" + PROPERTIES, "gen/Accessor");
        ClassNode sub = mixin("m/Sub", "net/minecraft/world/level/block/SlabBlock");
        sub.superName = "m/BlockMixin";
        MethodNode use = method(sub, ACC_PRIVATE, "use", "()V");
        FieldInsnNode inherited = new FieldInsnNode(GETFIELD, "m/Sub", "properties", PROPERTIES);
        use.instructions.insert(inherited);
        run(Map.of("m/Third.properties", "field_149771_c"), Set.of(), block, second, third, accessor, sub);
        String to = "properties$lc$BlockMixin";
        assertEquals(to, f.name);
        assertEquals(to, read.name);
        assertEquals(to, shadow.name);
        assertEquals("properties", games.name);
        assertEquals(List.of("value", to), getter.visibleAnnotations.get(0).values);
        assertEquals(to, inherited.name);
        assertTrue(notes.stream().anyMatch(n -> n.contains("BlockBehaviour")), notes.toString());
    }

    @Test
    void fieldWithoutAClashStays() {
        ClassNode block = mixin("m/BlockMixin", BLOCK);
        // the JVM finds a field by name and type
        FieldNode otherType = field(block, "properties", "I", "Unique");
        FieldNode free = field(block, "noSuchField", PROPERTIES, "Unique");
        FieldNode shadow = field(block, "properties", PROPERTIES, "Shadow");
        assertEquals(0, run(Map.of("m/BlockMixin.shadow", "x"), Set.of(), block));
        assertEquals("properties", otherType.name);
        assertEquals("noSuchField", free.name);
        assertEquals("properties", shadow.name);
    }

    @Test
    void privateMethodNamedLikeTheGamesAndAnOverrideWithItsSrgName() {
        ClassNode living = mixin("m/LivingMixin", LIVING);
        MethodNode own = method(living, ACC_PRIVATE, "baseTick", "()V");
        MethodInsnNode call = call(living, INVOKESPECIAL, "m/LivingMixin", "baseTick", "()V");
        ClassNode override = mixin("m/OverrideMixin", LIVING);
        MethodNode meant = method(override, ACC_PUBLIC, "baseTick", "()V");
        run(Map.of("m/OverrideMixin.baseTick", "func_70030_z"), Set.of("baseTick"), living, override);
        assertEquals("baseTick$lc$LivingMixin", own.name);
        assertEquals("baseTick$lc$LivingMixin", call.name);
        assertEquals("baseTick", meant.name);
    }

    @Test
    void duckMethodASubclassOfTheTargetHas() {
        ClassNode duck = type("m/Duck", ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT);
        method(duck, ACC_PUBLIC | ACC_ABSTRACT, "getMaxHealth", "()F");
        ClassNode entity = mixin("m/EntityMixin", ENTITY, "m/Duck");
        MethodNode m = method(entity, ACC_PUBLIC, "getMaxHealth", "()F");
        ClassNode user = type("m/User", ACC_PUBLIC);
        MethodInsnNode call = call(user, INVOKEINTERFACE, "m/Duck", "getMaxHealth", "()F");
        run(Map.of(), Set.of(), duck, entity, user);
        String to = "getMaxHealth$lc$Duck";
        assertEquals(to, m.name);
        assertEquals(to, call.name);
        MethodNode old = duck.methods.get(0), added = duck.methods.get(1);
        assertEquals("getMaxHealth", old.name);
        assertEquals(to, added.name);
        assertEquals(0, added.access & ACC_ABSTRACT);
        MethodInsnNode forwards = null;
        for (var in : added.instructions) if (in instanceof MethodInsnNode i) forwards = i;
        assertNotNull(forwards);
        assertEquals("getMaxHealth", forwards.name);
    }

    @Test
    void publicMethodsNotKnownToBeTheModsOwnStay() {
        ClassNode entity = mixin("m/EntityMixin", ENTITY);
        // Forge patched it into the class: maybe the override the mod meant
        MethodNode forge = method(entity, ACC_PUBLIC, "getPersistentData", "()Lnet/minecraft/nbt/CompoundTag;");
        MethodNode vanilla = method(entity, ACC_PUBLIC, "isSwimming", "()Z");
        MethodNode string = method(entity, ACC_PUBLIC, "toString", "()Ljava/lang/String;");
        run(Map.of(), Set.of("isSwimming"), entity);
        assertEquals("getPersistentData", forge.name);
        assertEquals("isSwimming$lc$EntityMixin", vanilla.name);
        assertEquals("toString", string.name);
        assertTrue(notes.stream().anyMatch(n -> n.contains("getPersistentData") && n.contains("left as it is")), notes.toString());
    }

    @Test
    void classMixinOfAClassThatIsAnInterfaceNow() {
        ClassNode tags = mixin("m/TagCollectionMixin", "org/kylebeep/legacyconnector/v1_17_1/migrate/TagCollection1171");
        field(tags, "registry", "Lnet/minecraft/core/Registry;", "Unique");
        Mixin1201.Stats st = new Mixin1201.Stats();
        st.source = "1.15.2";
        Mixin1201.apply(tags, Map.of(), new Mc1201Hierarchy().add(tags), Mc1201Tables.forSource("1.15.2"), st);
        assertTrue(st.droppedClasses.contains("m/TagCollectionMixin"), st.repair.notes.toString());
        assertTrue(st.dropped.get(0).contains("LegacyTagCollection1152"), st.dropped.toString());
        assertFalse(Mixin1201.isMixin(tags));
    }

    // ---- methods the layer puts back (E rows)

    private static final String ARMOR = "net/minecraft/client/renderer/entity/layers/HumanoidArmorLayer";
    private static final String RESOURCE = "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/entity/EquipmentSlot;"
            + "Ljava/lang/String;)Lnet/minecraft/resources/ResourceLocation;";
    private static final String MODEL = "(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IZLnet/minecraft/client/model/Model;"
            + "FFFLnet/minecraft/resources/ResourceLocation;)V";

    /** A mixin of the armor layer with its own plain copies of two Forge methods, called where it draws its own armour. */
    @Test
    void ownCopyOfAPutBackMethodGetsItsOwnName() {
        ClassNode layer = mixin("m/ArmorMixin", ARMOR);
        MethodNode texture = method(layer, ACC_PUBLIC, "getArmorResource", RESOURCE), model = method(layer, ACC_PRIVATE, "renderModel", MODEL);
        MethodInsnNode asks = call(layer, INVOKEVIRTUAL, "m/ArmorMixin", "getArmorResource", RESOURCE), draws = call(layer, INVOKEVIRTUAL, "m/ArmorMixin", "renderModel", MODEL);
        assertEquals(2, run(Map.of(), Set.of(), layer), notes.toString());
        assertEquals("getArmorResource$lc$ArmorMixin", texture.name);
        assertEquals(texture.name, asks.name);
        assertEquals("renderModel$lc$ArmorMixin", model.name);
        assertEquals(model.name, draws.name);
    }

    /** Mixins that mean the put-back method itself keep its name: an overwrite, an injection, a value modifier, a shadow, a copy that nothing calls. */
    @Test
    void whatMeansThePutBackMethodStays() {
        for (String mark : List.of("Overwrite", "Shadow", "injection/Inject")) {
            ClassNode layer = mixin("m/ArmorMixin", ARMOR);
            MethodNode m = method(layer, ACC_PUBLIC, "getArmorResource", RESOURCE, mark);
            MethodInsnNode c = call(layer, INVOKEVIRTUAL, "m/ArmorMixin", "getArmorResource", RESOURCE);
            assertEquals(0, run(Map.of(), Set.of(), layer), mark + notes);
            assertEquals("getArmorResource", m.name, mark);
            assertEquals("getArmorResource", c.name, mark);
        }
        ClassNode value = mixin("m/ArmorMixin", ARMOR);
        MethodNode m = method(value, ACC_PRIVATE, "getArmorResource", RESOURCE);
        m.visibleAnnotations.add(new AnnotationNode("Lcom/llamalad7/mixinextras/injector/ModifyReturnValue;"));
        call(value, INVOKEVIRTUAL, "m/ArmorMixin", "getArmorResource", RESOURCE);
        assertEquals(0, run(Map.of(), Set.of(), value), notes.toString());
        ClassNode plain = mixin("m/ArmorMixin", ARMOR);
        method(plain, ACC_PUBLIC, "getArmorResource", RESOURCE);
        assertEquals(0, run(Map.of(), Set.of(), plain), notes.toString());
    }

    /** What Forge declared in an interface is an answer the game asks the class for, also when the mod asks itself; {@code @Unique} says it is not. */
    @Test
    void anAnswerForgeAskedForStays() {
        String furnace = "net/minecraft/world/level/block/entity/AbstractFurnaceBlockEntity";
        ClassNode own = mixin("m/FurnaceMixin", furnace);
        MethodNode m = method(own, ACC_PUBLIC, "invalidateCaps", "()V");
        call(own, INVOKEVIRTUAL, "m/FurnaceMixin", "invalidateCaps", "()V");
        assertEquals(0, run(Map.of(), Set.of(), own), notes.toString());
        assertEquals("invalidateCaps", m.name);
        ClassNode unique = mixin("m/FurnaceMixin", furnace);
        MethodNode u = method(unique, ACC_PUBLIC, "invalidateCaps", "()V", "Unique");
        assertEquals(1, run(Map.of(), Set.of(), unique), notes.toString());
        assertEquals("invalidateCaps$lc$FurnaceMixin", u.name);
    }

    /** The rule holds for every method the layer puts back: called by the mod itself, a plain copy leaves the put-back alone unless its row says override. */
    @Test
    void everyPutBackMethodIsSafeFromACopy() throws Exception {
        int rows = 0, answers = 0;
        String table;
        try (var in = MixinAddedMembers1201.class.getResourceAsStream("/legacyconnector/forward/1.20.1/mixin-targets.tsv")) {
            table = new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
        }
        for (String line : table.split("\\R")) {
            String[] f = line.split("\t");
            if (!f[0].equals("E") || f[2].startsWith("lc$") || !McMembers1201.hasClass(f[1]) || McMembers1201.get(f[1]).methods().contains(f[2] + f[3])) continue;
            boolean isStatic = f[4].trim().equals("static"), override = line.contains(" override");
            ClassNode n = mixin("m/CopyMixin", f[1]);
            MethodNode m = method(n, isStatic ? ACC_PRIVATE | ACC_STATIC : ACC_PUBLIC, f[2], f[3]);
            call(n, isStatic ? INVOKESTATIC : INVOKEVIRTUAL, "m/CopyMixin", f[2], f[3]);
            run(Map.of(), Set.of(), n);
            assertEquals(override ? f[2] : f[2] + "$lc$CopyMixin", m.name, line);
            rows++;
            if (override) answers++;
        }
        assertTrue(rows > 100 && answers > 0, rows + " rows, " + answers + " answers");
    }
}
