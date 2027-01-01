package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodNode;

/** A mod's pack class gets the 1.20.1 folder-name bridges also when it reaches PackResources through the mod's own types (a scripting mod's data packs). */
class PackPathsBridge1201Test implements Opcodes {
    private static ClassNode pack(String name, int access, String superName, String... interfaces) {
        ClassNode n = new ClassNode();
        n.name = name;
        n.access = access;
        n.superName = superName;
        n.interfaces = new java.util.ArrayList<>(List.of(interfaces));
        MethodNode get = new MethodNode(ACC_PUBLIC, "getResource", PackPaths1201.GET_DESC, null, null);
        get.instructions.add(new InsnNode(ACONST_NULL));
        get.instructions.add(new InsnNode(ARETURN));
        MethodNode list = new MethodNode(ACC_PUBLIC, "listResources", PackPaths1201.LIST_DESC, null, null);
        list.instructions.add(new InsnNode(RETURN));
        n.methods.add(get);
        n.methods.add(list);
        return n;
    }

    private static List<String> names(ClassNode n) {
        return n.methods.stream().map(m -> m.name).toList();
    }

    @Test
    void anAbstractPackBehindTheModsOwnInterfaceIsBridged() {
        // an abstract generated pack implements the mod's own pack interface, which extends PackResources
        Map<String, String[]> own = Map.of("m/OwnPackInterface", new String[] {"java/lang/Object", PackPaths1201.PACK});
        ClassNode n = pack("m/GeneratedPack", ACC_PUBLIC | ACC_ABSTRACT, "java/lang/Object", "m/OwnPackInterface");
        assertEquals(2, PackPaths1201.apply(n, own));
        assertTrue(names(n).containsAll(List.of("mcc$getResource0", "mcc$listResources0", "getResource", "listResources")), names(n).toString());
    }

    @Test
    void theNamespacesAPackListsGoThroughTheHelper() {
        ClassNode n = pack("m/TagPack", ACC_PUBLIC, "java/lang/Object", PackPaths1201.PACK);
        MethodNode own = new MethodNode(ACC_PUBLIC, "getNamespaces", PackPaths1201.NAMESPACES_DESC, null, null);
        own.instructions.add(new InsnNode(ACONST_NULL));
        own.instructions.add(new InsnNode(ARETURN));
        n.methods.add(own);
        assertEquals(3, PackPaths1201.apply(n, Map.of()));
        assertEquals("namespaces", ((org.objectweb.asm.tree.MethodInsnNode) own.instructions.get(1)).name);
        assertEquals(ARETURN, own.instructions.get(2).getOpcode());
    }

    @Test
    void thePackOfAnOlderVersionListsItsNamespacesThroughTheHelperToo() {
        // 1.19.2: getResource answers an InputStream and listResources a collection; their own bridges come later
        ClassNode n = new ClassNode();
        n.name = "m/OldPack";
        n.access = ACC_PUBLIC;
        n.superName = "java/lang/Object";
        n.interfaces = new java.util.ArrayList<>(List.of(PackPaths1201.PACK));
        MethodNode get = new MethodNode(ACC_PUBLIC, "getResource",
                "(Lnet/minecraft/server/packs/PackType;Lnet/minecraft/resources/ResourceLocation;)Ljava/io/InputStream;", null, null);
        get.instructions.add(new InsnNode(ACONST_NULL));
        get.instructions.add(new InsnNode(ARETURN));
        MethodNode list = new MethodNode(ACC_PUBLIC, "getResources",
                "(Lnet/minecraft/server/packs/PackType;Ljava/lang/String;Ljava/lang/String;Ljava/util/function/Predicate;)Ljava/util/Collection;", null, null);
        list.instructions.add(new InsnNode(ACONST_NULL));
        list.instructions.add(new InsnNode(ARETURN));
        MethodNode own = namespaces();
        n.methods.addAll(List.of(get, list, own));
        assertEquals(1, PackPaths1201.apply(n, Map.of()));
        assertEquals("namespaces", ((org.objectweb.asm.tree.MethodInsnNode) own.instructions.get(1)).name);
        assertEquals(List.of("getResource", "getResources", "getNamespaces"), names(n));
    }

    @Test
    void aPackThatOnlyListsItsNamespacesGoesThroughTheHelper() {
        // the rest comes from the mod's own abstract pack
        Map<String, String[]> own = Map.of("m/BasePack", new String[] {"java/lang/Object", PackPaths1201.PACK});
        ClassNode n = new ClassNode();
        n.name = "m/OnlyNamespaces";
        n.access = ACC_PUBLIC;
        n.superName = "m/BasePack";
        MethodNode namespaces = namespaces();
        n.methods.add(namespaces);
        assertEquals(1, PackPaths1201.apply(n, own));
        assertEquals("namespaces", ((org.objectweb.asm.tree.MethodInsnNode) namespaces.instructions.get(1)).name);
    }

    private static MethodNode namespaces() {
        MethodNode m = new MethodNode(ACC_PUBLIC, "getNamespaces", PackPaths1201.NAMESPACES_DESC, null, null);
        m.instructions.add(new InsnNode(ACONST_NULL));
        m.instructions.add(new InsnNode(ARETURN));
        return m;
    }

    @Test
    void aPackBelowAVanillaPackClassIsAskedByBothNames() {
        // filled by the mod's code (the old names), or over its own translated jar (today's): the helper asks for both
        ClassNode n = pack("m/JarPack", ACC_PUBLIC, "net/minecraft/server/packs/AbstractPackResources");
        assertEquals(2, PackPaths1201.apply(n, Map.of()));
        MethodNode get = n.methods.stream().filter(m -> m.name.equals("getResource")).findFirst().orElseThrow();
        assertTrue(java.util.Arrays.stream(get.instructions.toArray()).anyMatch(i -> i instanceof org.objectweb.asm.tree.MethodInsnNode c
                && c.owner.equals(PackPaths1201.HELPER) && c.name.equals("get")));
    }

    @Test
    void aMixinOfTheGamesPackIsNoPack() {
        ClassNode n = pack("m/mixin/PackMixin", ACC_PUBLIC | ACC_ABSTRACT, "net/minecraft/server/packs/AbstractPackResources");
        n.invisibleAnnotations = List.of(new org.objectweb.asm.tree.AnnotationNode("Lorg/spongepowered/asm/mixin/Mixin;"));
        assertEquals(0, PackPaths1201.apply(n, Map.of()));
    }
}
