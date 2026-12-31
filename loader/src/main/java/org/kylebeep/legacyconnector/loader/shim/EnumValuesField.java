package org.kylebeep.legacyconnector.loader.shim;

import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

/**
 * The array a compiler keeps an enum's constants in ({@code $VALUES}, Eclipse's {@code ENUM$VALUES}). Forge's EnumHelper replaces it while the game runs.
 * Java takes a static final field for a constant in the code it compiles, so a {@code values()} called often before kept answering the old array, without
 * the constants added since. The field is not final here.
 */
public final class EnumValuesField {
    private EnumValuesField() {}

    /** Takes the final flag off the array of an enum; whether anything changed. */
    public static boolean open(ClassNode node) {
        if ((node.access & Opcodes.ACC_ENUM) == 0) return false;
        String array = "[L" + node.name + ";";
        boolean changed = false;
        for (FieldNode f : node.fields) {
            int wanted = Opcodes.ACC_STATIC | Opcodes.ACC_FINAL;
            if ((f.access & wanted) != wanted || !f.desc.equals(array) || (f.access & Opcodes.ACC_SYNTHETIC) == 0 && !f.name.equals("$VALUES")) continue;
            f.access &= ~Opcodes.ACC_FINAL;
            changed = true;
        }
        return changed;
    }
}
