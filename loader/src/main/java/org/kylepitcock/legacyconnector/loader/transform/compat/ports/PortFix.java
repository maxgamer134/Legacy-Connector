package org.kylepitcock.legacyconnector.loader.transform.compat.ports;

import org.kylepitcock.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.tree.ClassNode;

/**
 * One fix of one class of a mod. {@link #apply} must check the whole shape it changes before changing anything and return false (leaving
 * the class untouched) when the shape is not there, so another version of the mod is never half patched.
 */
public record PortFix(String owner, String note, Body body) {
    @FunctionalInterface
    public interface Body {
        boolean apply(ClassNode node, Asm asm);
    }

    public boolean apply(ClassNode node, LegacyVersion version) {
        return body.apply(node, new Asm(node, version));
    }

    /** {@code owner} in internal form, from a dotted or slashed name. */
    public static PortFix of(String owner, String note, Body body) {
        return new PortFix(owner.replace('.', '/'), note, body);
    }
}
