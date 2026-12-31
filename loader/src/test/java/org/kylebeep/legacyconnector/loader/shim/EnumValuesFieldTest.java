package org.kylebeep.legacyconnector.loader.shim;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.loader.transform.EnumLookups;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldNode;

/** The array behind values() is not final in the shim and in mods, so compiled code reads the one EnumHelper put there. */
class EnumValuesFieldTest {
    enum Sample {
        A, B;

        static final Sample[] OWN = {B};
    }

    private static ClassNode sample() throws Exception {
        ClassNode node = new ClassNode();
        new ClassReader(Sample.class.getName()).accept(node, 0);
        return node;
    }

    private static boolean isFinal(ClassNode node, String name) {
        FieldNode field = node.fields.stream().filter(f -> f.name.equals(name)).findFirst().orElseThrow();
        return (field.access & Opcodes.ACC_FINAL) != 0;
    }

    @Test
    void onlyTheCompilersArrayIsOpened() throws Exception {
        ClassNode node = sample();
        assertTrue(isFinal(node, "$VALUES"));
        assertTrue(EnumValuesField.open(node));
        assertFalse(isFinal(node, "$VALUES"));
        assertTrue(isFinal(node, "OWN"));
        assertTrue(isFinal(node, "A"));
        assertFalse(EnumValuesField.open(node), "a second time there is nothing to do");
    }

    @Test
    void theShimsEnumsAreOpened() throws Exception {
        ClassNode node = sample();
        assertTrue(ShimAccessWidener.widen(node));
        assertFalse(isFinal(node, "$VALUES"));
    }

    @Test
    void aModsEnumsAreOpened() throws Exception {
        ClassNode node = sample();
        assertEquals(1, EnumLookups.apply(Map.of(node.name, node)), "the lookup in its own valueOf, as before");
        assertFalse(isFinal(node, "$VALUES"));
    }
}
