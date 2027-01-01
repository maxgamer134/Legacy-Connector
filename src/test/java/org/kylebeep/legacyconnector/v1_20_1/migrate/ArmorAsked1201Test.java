package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.invoke.MethodHandles;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.GameForTests;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;

/** A mod's piece whose {@code getMaterial()} names another material than it was made with: the game draws and sounds what it names. */
class ArmorAsked1201Test {
    /** What the piece below answers; set by each test, since naming a material here would load the game before it is started. */
    public static LegacyArmorMaterial answer;

    private static ArmorItem own;

    /** {@code getMaterial()} with the old return type, which Java source cannot declare beside the game's. */
    @BeforeAll
    static void piece() throws ReflectiveOperationException {
        GameForTests.boot();
        String test = Type.getInternalName(ArmorAsked1201Test.class), material = Type.getDescriptor(LegacyArmorMaterial.class);
        ClassWriter w = new ClassWriter(0);
        w.visit(Opcodes.V21, Opcodes.ACC_PUBLIC, test + "Piece", null, Type.getInternalName(ArmorItem.class), null);
        MethodVisitor m = w.visitMethod(Opcodes.ACC_PUBLIC, "getMaterial", "()" + material, null, null);
        m.visitCode();
        m.visitFieldInsn(Opcodes.GETSTATIC, test, "answer", material);
        m.visitInsn(Opcodes.ARETURN);
        m.visitMaxs(1, 1);
        m.visitEnd();
        w.visitEnd();
        own = (ArmorItem) Allocated.of(MethodHandles.lookup().defineClass(w.toByteArray()));
        Allocated.set(own, ArmorItem.class, "material", ArmorMaterials.IRON);
    }

    @Test
    void theMaterialAPieceNamesIsTheOneAsked() {
        answer = LegacyArmorMaterials.GOLD;
        assertTrue(ArmorCompat.hasOwnMaterial(own));
        assertSame(ArmorMaterials.GOLD, ArmorCompat.askedHolder(own));
        answer = LegacyArmorMaterials.IRON;
        assertSame(ArmorMaterials.IRON, ArmorCompat.askedHolder(own));
        answer = null;
        assertSame(ArmorMaterials.IRON, ArmorCompat.askedHolder(own), "nothing named: what it was made with");
    }

    @Test
    void anotherPieceKeepsItsOwn() {
        ArmorItem helmet = (ArmorItem) Items.DIAMOND_HELMET;
        assertFalse(ArmorCompat.hasOwnMaterial(helmet));
        assertSame(ArmorMaterials.DIAMOND, ArmorCompat.askedHolder(helmet));
    }
}
