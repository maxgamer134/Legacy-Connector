package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.tree.ClassNode;

/** Classes as the loader's pass for the Forge versions hands them on, for tests of other packages. */
public final class TranslatedForTests {
    private TranslatedForTests() {}

    public static byte[] bytes(String version, ClassNode node) {
        Mc1201Migration.apply(node, new Mc1201Hierarchy().add(node), Mc1201Tables.forSource(version));
        InterfaceFlags.apply(node, owner -> {
            if (!owner.startsWith("org/kylebeep/")) return null;
            try {
                return Class.forName(owner.replace('/', '.'), false, TranslatedForTests.class.getClassLoader()).isInterface();
            } catch (ClassNotFoundException e) {
                return null;
            }
        });
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_FRAMES | ClassWriter.COMPUTE_MAXS) {
            @Override
            protected String getCommonSuperClass(String a, String b) {
                return "java/lang/Object";
            }
        };
        node.accept(w);
        return w.toByteArray();
    }
}
