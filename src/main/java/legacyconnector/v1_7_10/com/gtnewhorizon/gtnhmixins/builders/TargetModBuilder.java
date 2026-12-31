package legacyconnector.v1_7_10.com.gtnewhorizon.gtnhmixins.builders;

import java.io.IOException;
import java.io.InputStream;
import java.util.Set;
import java.util.function.Predicate;

/**
 * GTNH Mixins' {@code TargetModBuilder}: what identifies a target mod. A coremod class or a mod id among the loaded ones, or a class file that can be read; a
 * test of that class (its version in {@code @Mod}) decides as well when there is one.
 */
public class TargetModBuilder implements ITargetMod {
    private String modId;
    private String targetClass;
    private String coreModClass;
    private Predicate<Object> classNodeTest;
    private boolean foundTargetClass;

    public TargetModBuilder() {}

    public TargetModBuilder setCoreModClass(String coreModClass) {
        this.coreModClass = coreModClass;
        return this;
    }

    public TargetModBuilder setModId(String modId) {
        this.modId = modId;
        return this;
    }

    public TargetModBuilder setTargetClass(String targetClass) {
        this.targetClass = targetClass;
        return this;
    }

    @SuppressWarnings("unchecked")
    public TargetModBuilder setClassNodeTest(Predicate<?> test) {
        this.classNodeTest = (Predicate<Object>) test;
        return this;
    }

    public TargetModBuilder testModID(String id) {
        return testModAnnotation(id::equals, null, null);
    }

    public TargetModBuilder testModVersion(String id, String version) {
        return testModAnnotation(id::equals, null, version::equals);
    }

    public TargetModBuilder testModVersion(String id, Predicate<String> test) {
        return testModAnnotation(id::equals, null, test);
    }

    public TargetModBuilder testModAnnotation(Predicate<String> id, Predicate<String> name, Predicate<String> version) {
        return setClassNodeTest(node -> modAnnotation((org.objectweb.asm.tree.ClassNode) node, id, name, version));
    }

    private static boolean modAnnotation(org.objectweb.asm.tree.ClassNode node, Predicate<String> id, Predicate<String> name, Predicate<String> version) {
        if (node.visibleAnnotations == null) return false;
        for (var a : node.visibleAnnotations) {
            if (!a.desc.endsWith("cpw/mods/fml/common/Mod;")) continue;
            return value(a, "modid", id) && value(a, "name", name) && value(a, "version", version);
        }
        return false;
    }

    private static boolean value(org.objectweb.asm.tree.AnnotationNode a, String key, Predicate<String> test) {
        if (test == null) return true;
        for (int i = 0; a.values != null && i + 1 < a.values.size(); i += 2) if (key.equals(a.values.get(i))) return test.test(String.valueOf(a.values.get(i + 1)));
        return test.test(""); // a value the annotation leaves out is tested as an empty one
    }

    @Override
    public TargetModBuilder getBuilder() {
        return this;
    }

    protected boolean isTargetPresent(Set<String> loadedCoreMods, Set<String> loadedMods) {
        if (coreModClass != null && loadedCoreMods.contains(coreModClass)) return true;
        if (modId != null && loadedMods.contains(modId)) return true;
        if (targetClass == null) return false;
        if (foundTargetClass) return true;
        String file = targetClass.replace('.', '/') + ".class";
        ClassLoader context = Thread.currentThread().getContextClassLoader();
        try (InputStream mods = context == null ? null : context.getResourceAsStream(file);
                InputStream in = mods != null ? mods : TargetModBuilder.class.getClassLoader().getResourceAsStream(file)) {
            if (in == null) return false;
            if (classNodeTest != null) {
                var node = new org.objectweb.asm.tree.ClassNode();
                new org.objectweb.asm.ClassReader(in).accept(node, 0);
                if (!classNodeTest.test(node)) return false;
            }
            return foundTargetClass = true;
        } catch (IOException | LinkageError | ClassCastException e) {
            return false;
        }
    }
}
