package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandles;
import java.lang.reflect.InvocationTargetException;
import java.util.List;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.projectile.Arrow;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.v1_19_2.migrate.ChangedDamage1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.DamageKinds1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyDamageSource1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyEntityDamageSource1192;
import org.kylebeep.legacyconnector.v1_19_2.migrate.LegacyIndirectEntityDamageSource1192;
import org.kylebeep.legacyconnector.v1_20_1.migrate.DamageRules1201;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.JumpInsnNode;
import org.objectweb.asm.tree.LabelNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

/** What a mod up to 1.19.2 asks about the class of a damage source is answered for the game's own sources as 1.19.2 did. */
class DamageKinds1192Test {
    private static HolderLookup.RegistryLookup<DamageType> types;
    private static Entity zombie, arrow;
    private static Class<?> mod;

    /** A mod's own sources: no class of the game, and never one. */
    public static class OwnPlain extends LegacyDamageSource1192 {
        public OwnPlain() {
            super("damage_kinds_own");
        }
    }

    public static class OwnEntity extends LegacyEntityDamageSource1192 {
        public OwnEntity(Entity e) {
            super("damage_kinds_own_entity", e);
        }
    }

    @BeforeAll
    static void boot() throws Exception {
        GameForTests.boot();
        types = VanillaRegistries.createLookup().lookupOrThrow(Registries.DAMAGE_TYPE);
        var f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
        f.setAccessible(true);
        var unsafe = (sun.misc.Unsafe) f.get(null);
        zombie = (Entity) unsafe.allocateInstance(Zombie.class);
        arrow = (Entity) unsafe.allocateInstance(Arrow.class);
        mod = mod();
    }

    private static DamageSource source(ResourceKey<DamageType> type, Entity direct, Entity causing) {
        return new DamageSource(types.getOrThrow(type), direct, causing);
    }

    /** The questions as a mod's compiler wrote them, after the class map, through the pass. */
    private static Class<?> mod() throws Exception {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V17;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = DamageKinds1192Test.class.getPackageName().replace('.', '/') + "/DamageKindsMod";
        node.superName = "java/lang/Object";
        int n = 0;
        for (String type : List.of(DamageKinds1192Pass.ENTITY, DamageKinds1192Pass.INDIRECT)) {
            String kind = n++ == 0 ? "Entity" : "Indirect";
            add(node, "is" + kind, "(Ljava/lang/Object;)Z", new VarInsnNode(Opcodes.ALOAD, 0), new TypeInsnNode(Opcodes.INSTANCEOF, type), new InsnNode(Opcodes.IRETURN));
            add(node, "to" + kind, "(Ljava/lang/Object;)Ljava/lang/Object;", new VarInsnNode(Opcodes.ALOAD, 0), new TypeInsnNode(Opcodes.CHECKCAST, type), new InsnNode(Opcodes.ARETURN));
        }
        // Class c = o.getClass(); return c.equals(DamageSource.class) ? 1 : c == EntityDamageSource.class ? 2 : c.equals(IndirectEntityDamageSource.class) ? 3 : 0;
        LabelNode two = new LabelNode(), three = new LabelNode(), none = new LabelNode();
        add(node, "exact", "(Ljava/lang/Object;)I", new VarInsnNode(Opcodes.ALOAD, 0), getClassCall(), new VarInsnNode(Opcodes.ASTORE, 1),
                new VarInsnNode(Opcodes.ALOAD, 1), new LdcInsnNode(Type.getObjectType(DamageKinds1192Pass.PLAIN)), equals(), new JumpInsnNode(Opcodes.IFEQ, two),
                new InsnNode(Opcodes.ICONST_1), new InsnNode(Opcodes.IRETURN), two,
                new VarInsnNode(Opcodes.ALOAD, 1), new LdcInsnNode(Type.getObjectType(DamageKinds1192Pass.ENTITY)), new JumpInsnNode(Opcodes.IF_ACMPNE, three),
                new InsnNode(Opcodes.ICONST_2), new InsnNode(Opcodes.IRETURN), three,
                new VarInsnNode(Opcodes.ALOAD, 1), new LdcInsnNode(Type.getObjectType(DamageKinds1192Pass.INDIRECT)), equals(), new JumpInsnNode(Opcodes.IFEQ, none),
                new InsnNode(Opcodes.ICONST_3), new InsnNode(Opcodes.IRETURN), none, new InsnNode(Opcodes.ICONST_0), new InsnNode(Opcodes.IRETURN));
        // Class c = o.getClass(); return c == DamageSource.class ? null : c;  (the class itself is used too: it stays the object's own)
        LabelNode other = new LabelNode();
        add(node, "used", "(Ljava/lang/Object;)Ljava/lang/Object;", new VarInsnNode(Opcodes.ALOAD, 0), getClassCall(), new VarInsnNode(Opcodes.ASTORE, 1),
                new VarInsnNode(Opcodes.ALOAD, 1), new LdcInsnNode(Type.getObjectType(DamageKinds1192Pass.PLAIN)), new JumpInsnNode(Opcodes.IF_ACMPNE, other),
                new InsnNode(Opcodes.ACONST_NULL), new InsnNode(Opcodes.ARETURN), other, new VarInsnNode(Opcodes.ALOAD, 1), new InsnNode(Opcodes.ARETURN));
        String entity = "L" + DamageKinds1192Pass.ENTITY + ";", plain = "L" + DamageKinds1192Pass.PLAIN + ";";
        // return ((EntityDamageSource) o).isThorns();
        add(node, "thorns", "(Ljava/lang/Object;)Z", new VarInsnNode(Opcodes.ALOAD, 0), new TypeInsnNode(Opcodes.CHECKCAST, DamageKinds1192Pass.ENTITY),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, DamageKinds1192Pass.ENTITY, "isThorns", "()Z", false), new InsnNode(Opcodes.IRETURN));
        // EntityDamageSource s = (EntityDamageSource) o; return s.setThorns().bypassArmor();  (the second call as its row makes it)
        add(node, "change", "(Ljava/lang/Object;)Ljava/lang/Object;", new VarInsnNode(Opcodes.ALOAD, 0), new TypeInsnNode(Opcodes.CHECKCAST, DamageKinds1192Pass.ENTITY),
                new VarInsnNode(Opcodes.ASTORE, 1), new VarInsnNode(Opcodes.ALOAD, 1),
                new MethodInsnNode(Opcodes.INVOKEVIRTUAL, DamageKinds1192Pass.ENTITY, "setThorns", "()" + entity, false),
                new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_19_2/migrate/Damage1192", "bypassArmor", "(" + plain + ")" + plain, false),
                new InsnNode(Opcodes.ARETURN));
        LabelNode noAttack = new LabelNode();
        add(node, "copy", "(" + plain + ")Ljava/lang/String;", new VarInsnNode(Opcodes.ALOAD, 0), new TypeInsnNode(Opcodes.INSTANCEOF, DamageKinds1192Pass.ENTITY),
                new JumpInsnNode(Opcodes.IFEQ, noAttack), new VarInsnNode(Opcodes.ALOAD, 0), new TypeInsnNode(Opcodes.CHECKCAST, DamageKinds1192Pass.ENTITY),
                new MethodInsnNode(Opcodes.INVOKESTATIC, node.name, "copy", "(" + entity + ")Ljava/lang/String;", false), new InsnNode(Opcodes.ARETURN),
                noAttack, new LdcInsnNode("plain"), new InsnNode(Opcodes.ARETURN));
        add(node, "copy", "(" + entity + ")Ljava/lang/String;", new LdcInsnNode("entity"), new InsnNode(Opcodes.ARETURN));
        DamageKinds1192Pass.apply(node);
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String a, String b) {
                return "java/lang/Object";
            }
        };
        node.accept(w);
        return MethodHandles.lookup().defineClass(w.toByteArray());
    }

    private static MethodInsnNode getClassCall() {
        return new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "getClass", "()Ljava/lang/Class;", false);
    }

    private static MethodInsnNode equals() {
        return new MethodInsnNode(Opcodes.INVOKEVIRTUAL, "java/lang/Object", "equals", "(Ljava/lang/Object;)Z", false);
    }

    private static void add(ClassNode node, String name, String desc, AbstractInsnNode... code) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC | Opcodes.ACC_STATIC, name, desc, null, null);
        for (AbstractInsnNode i : code) m.instructions.add(i);
        m.maxStack = 3;
        m.maxLocals = 2;
        node.methods.add(m);
    }

    private static Object ask(String question, Object source) throws Throwable {
        try {
            return mod.getMethod(question, question.equals("copy") ? DamageSource.class : Object.class).invoke(null, source);
        } catch (InvocationTargetException e) {
            throw e.getCause();
        }
    }

    private static void is(int kind, DamageSource s) throws Throwable {
        String name = s.getMsgId() + " " + s.getClass().getSimpleName();
        assertEquals(kind >= 2, ask("isEntity", s), name + " instanceof EntityDamageSource");
        assertEquals(kind == 3, ask("isIndirect", s), name + " instanceof IndirectEntityDamageSource");
        assertEquals(kind, ask("exact", s), name + ": exactly of class");
    }

    @Test
    void theGamesOwnSources() throws Throwable {
        is(1, source(DamageTypes.FALL, null, null));
        is(2, source(DamageTypes.MOB_ATTACK, zombie, zombie));
        is(2, source(DamageTypes.THORNS, zombie, zombie));
        is(3, source(DamageTypes.ARROW, arrow, zombie));
        is(3, source(DamageTypes.ARROW, arrow, null));
        is(3, source(DamageTypes.UNATTRIBUTED_FIREBALL, arrow, arrow));
        // a guardian's ray: sent by the one it comes from
        is(3, source(DamageTypes.INDIRECT_MAGIC, zombie, zombie));
        is(1, source(DamageTypes.EXPLOSION, arrow, null));
        is(2, source(DamageTypes.PLAYER_EXPLOSION, arrow, zombie));
    }

    /** AbstractArrow and ThrownTrident name themselves as the attacker then, in 1.16.5 as today. */
    @Test
    void anArrowNobodyShotIsNoBlow() throws Throwable {
        is(3, source(DamageTypes.ARROW, arrow, arrow));
        is(3, source(DamageTypes.TRIDENT, arrow, arrow));
        assertSame(arrow, DamageKinds1192.getEntity(source(DamageTypes.ARROW, arrow, arrow)));
    }

    /** Constants without an entity up to 1.19.2; today's game names the falling block. */
    @Test
    void whatFallsIsNoAttacker() throws Throwable {
        for (var type : List.of(DamageTypes.FALLING_ANVIL, DamageTypes.FALLING_BLOCK, DamageTypes.FALLING_STALACTITE)) {
            DamageSource s = source(type, arrow, arrow);
            is(1, s);
            assertNull(DamageKinds1192.getEntity(s));
            assertNull(DamageKinds1192.getDirectEntity(s));
            assertNull(DamageKinds1192.getSourcePosition(s));
        }
    }

    @Test
    void theEntitiesOfTheOthers() {
        DamageSource shot = source(DamageTypes.ARROW, arrow, zombie), blown = source(DamageTypes.PLAYER_EXPLOSION, arrow, zombie);
        assertSame(zombie, DamageKinds1192.getEntity(shot));
        assertSame(arrow, DamageKinds1192.getDirectEntity(shot));
        assertSame(zombie, DamageKinds1192.getEntity(blown));
        assertSame(zombie, DamageKinds1192.getDirectEntity(blown));
        assertNull(DamageKinds1192.getDirectEntity(source(DamageTypes.EXPLOSION, arrow, null)));
        DamageSource own = new LegacyIndirectEntityDamageSource1192("anvil", arrow, zombie);
        assertSame(zombie, DamageKinds1192.getEntity(own));
        assertSame(arrow, DamageKinds1192.getDirectEntity(own));
    }

    @Test
    void theModsSources() throws Throwable {
        is(1, new LegacyDamageSource1192("damage_kinds_plain"));
        is(2, new LegacyEntityDamageSource1192("damage_kinds_entity", zombie));
        is(3, new LegacyIndirectEntityDamageSource1192("damage_kinds_indirect", arrow, zombie));
        // a class of the mod's own is none of the three, and still an EntityDamageSource when it extends it
        assertEquals(0, ask("exact", new OwnPlain()));
        assertEquals(false, ask("isEntity", new OwnPlain()));
        assertEquals(0, ask("exact", new OwnEntity(zombie)));
        assertEquals(true, ask("isEntity", new OwnEntity(zombie)));
        assertEquals(false, ask("isIndirect", new OwnEntity(zombie)));
    }

    @Test
    void theCastGivesTheSourceItself() throws Throwable {
        DamageSource shot = source(DamageTypes.ARROW, arrow, zombie), hit = source(DamageTypes.MOB_ATTACK, zombie, zombie);
        assertSame(shot, ask("toIndirect", shot));
        assertSame(shot, ask("toEntity", shot));
        assertSame(hit, ask("toEntity", hit));
        OwnEntity own = new OwnEntity(zombie);
        assertSame(own, ask("toEntity", own));
        assertNull(ask("toEntity", null));
        assertThrows(ClassCastException.class, () -> ask("toEntity", source(DamageTypes.FALL, null, null)));
        assertThrows(ClassCastException.class, () -> ask("toIndirect", hit));
        assertThrows(ClassCastException.class, () -> ask("toEntity", "no source"));
    }

    /** A source of the game as the mixin makes it. */
    static final class Kept extends DamageSource implements ChangedDamage1192 {
        private int changed;

        Kept(ResourceKey<DamageType> type, Entity direct, Entity causing) {
            super(types.getOrThrow(type), direct, causing);
        }

        @Override public int lc$changed() { return changed; }

        @Override public void lc$changed(int flags) { changed = flags; }

        @Override public boolean is(TagKey<DamageType> tag) { return DamageRules1201.is(this, tag, super.is(tag)); }
    }

    @Test
    void whatTheModChangesIsOnTheGamesSource() throws Throwable {
        Kept hit = new Kept(DamageTypes.MOB_ATTACK, zombie, zombie), other = new Kept(DamageTypes.MOB_ATTACK, zombie, zombie);
        assertEquals(false, ask("thorns", hit));
        assertSame(hit, ask("change", hit));
        assertEquals(true, ask("thorns", hit));
        assertTrue(hit.is(DamageTypeTags.BYPASSES_ARMOR));
        assertTrue(hit.is(DamageTypeTags.BYPASSES_SHIELD));
        assertFalse(hit.is(DamageTypeTags.BYPASSES_INVULNERABILITY));
        assertFalse(hit.is(DamageTypeTags.IS_FIRE));
        assertFalse(other.is(DamageTypeTags.BYPASSES_ARMOR), "only this source, not all of its type");
        assertEquals(false, ask("thorns", other));
        assertEquals(true, ask("thorns", source(DamageTypes.THORNS, zombie, zombie)));
        var bypasses = net.minecraft.advancements.critereon.TagPredicate.is(DamageTypeTags.BYPASSES_ARMOR);
        assertTrue(DamageRules1201.matches(bypasses, hit, false), "asked by an enchantment or a predicate");
        assertFalse(DamageRules1201.matches(bypasses, other, false));
        // the mod's own source keeps them in its fields, through its own methods
        OwnEntity own = new OwnEntity(zombie);
        ask("change", own);
        assertTrue(own.isThorns() && own.isBypassArmor());
    }

    /** {@code copy(DamageSource)} calls {@code copy(EntityDamageSource)} for an attack: two methods still. */
    @Test
    void anOverloadForTheOldClassStaysAnother() throws Throwable {
        assertEquals("entity", ask("copy", source(DamageTypes.MOB_ATTACK, zombie, zombie)));
        assertEquals("plain", ask("copy", source(DamageTypes.FALL, null, null)));
    }

    @Test
    void nullAndOtherObjects() throws Throwable {
        assertEquals(false, ask("isEntity", null));
        assertEquals(false, ask("isIndirect", null));
        assertEquals(false, ask("isEntity", "no source"));
        assertEquals(0, ask("exact", "no source"));
        assertThrows(NullPointerException.class, () -> DamageKinds1192.classOf(null));
    }

    @Test
    void aClassUsedOtherwiseStaysTheObjectsOwn() throws Throwable {
        LegacyDamageSource1192 s = new LegacyDamageSource1192("damage_kinds_used");
        assertSame(LegacyDamageSource1192.class, ask("used", s));
    }
}
