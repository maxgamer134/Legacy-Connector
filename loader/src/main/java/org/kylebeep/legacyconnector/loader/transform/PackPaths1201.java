package org.kylebeep.legacyconnector.loader.transform;

import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * A mod's own {@code PackResources} (a built-in or generated pack, Berezka API's) answers for data under the 1.20.1 directory names. Its
 * {@code getResource} and {@code listResources} are renamed and replaced by bridges that translate the request and the listed locations
 * ({@code PackPaths1201} of the runtime); recipes they serve are converted to the 1.21.1 shape there.
 */
final class PackPaths1201 {
    static final String PACK = "net/minecraft/server/packs/PackResources";
    static final String HELPER = "org/kylebeep/legacyconnector/v1_20_1/migrate/PackPaths1201";
    static final String GET_DESC = "(Lnet/minecraft/server/packs/PackType;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/server/packs/resources/IoSupplier;";
    static final String LIST_DESC = "(Lnet/minecraft/server/packs/PackType;Ljava/lang/String;Ljava/lang/String;Lnet/minecraft/server/packs/PackResources$ResourceOutput;)V";
    static final String NAMESPACES_DESC = "(Lnet/minecraft/server/packs/PackType;)Ljava/util/Set;";
    static final String OUT = "Lnet/minecraft/server/packs/PackResources$ResourceOutput;";

    private PackPaths1201() {}

    static int apply(ClassNode node) {
        return apply(node, java.util.Map.of());
    }

    /**
     * {@code ownSupers}: the jar's own classes to their super class and interfaces. A pack reaches {@code PackResources} through the mod's own types too
     * (a scripting mod: its abstract generated pack implements the mod's own pack interface, which extends {@code PackResources}; it serves
     * a modpack's data folder in the 1.20.1 layout, so a recipe the pack empties to remove it stayed, and its recipes were not seen).
     * A pack on one of the game's own pack classes ({@code AbstractPackResources}: a pack filled in memory, or one over the mod's own jar, whose files
     * the loader has moved to the 1.21.1 folders) is asked by the old name and then by today's ({@link #STANDS_ON}).
     */
    static int apply(ClassNode node, java.util.Map<String, String[]> ownSupers) {
        if ((node.access & Opcodes.ACC_INTERFACE) != 0) return 0;
        int kind = kind(node, ownSupers);
        // a mixin that names the game's pack class as its parent changes the game's pack: it is none itself
        if (kind == 0 || kind == STANDS_ON && Mixin1201.isMixin(node)) return 0;
        MethodNode get = find(node, "getResource", GET_DESC);
        MethodNode list = find(node, "listResources", LIST_DESC);
        int n = 0;
        MethodNode namespaces = find(node, "getNamespaces", NAMESPACES_DESC);
        if (namespaces != null) {
            // what it answers, with Forge's own namespace when it listed the mods; also for a pack whose getResource has an older version's shape
            for (org.objectweb.asm.tree.AbstractInsnNode r : namespaces.instructions.toArray()) {
                if (r.getOpcode() == Opcodes.ARETURN) {
                    namespaces.instructions.insertBefore(r, new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "namespaces", "(Ljava/util/Set;)Ljava/util/Set;", false));
                }
            }
            n++;
        }
        if (get != null) {
            get.name = "mcc$getResource0";
            get.access = (get.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PRIVATE;
            MethodNode b = new MethodNode(Opcodes.ACC_PUBLIC, "getResource", GET_DESC, null, null);
            if (kind == STANDS_ON) {
                askBoth(node, b, "mcc$getResource0", GET_DESC, "Getter", "get");
            } else {
                InsnList i = b.instructions;
                i.add(new VarInsnNode(Opcodes.ALOAD, 0));
                i.add(new VarInsnNode(Opcodes.ALOAD, 1));
                i.add(new VarInsnNode(Opcodes.ALOAD, 1));
                i.add(new VarInsnNode(Opcodes.ALOAD, 2));
                i.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "location",
                        "(Lnet/minecraft/server/packs/PackType;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/resources/ResourceLocation;", false));
                i.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, "mcc$getResource0", GET_DESC, false));
                // the content: a recipe the mod wrote in the 1.20.1 shape is handed out in the 1.21.1 one
                i.add(new VarInsnNode(Opcodes.ALOAD, 1));
                i.add(new VarInsnNode(Opcodes.ALOAD, 2));
                i.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "content", "(Lnet/minecraft/server/packs/resources/IoSupplier;"
                        + "Lnet/minecraft/server/packs/PackType;Lnet/minecraft/resources/ResourceLocation;)Lnet/minecraft/server/packs/resources/IoSupplier;", false));
                i.add(new org.objectweb.asm.tree.InsnNode(Opcodes.ARETURN));
                b.maxStack = 4;
                b.maxLocals = 3;
            }
            node.methods.add(b);
            n++;
        }
        if (list != null) {
            list.name = "mcc$listResources0";
            list.access = (list.access & ~(Opcodes.ACC_PUBLIC | Opcodes.ACC_PROTECTED)) | Opcodes.ACC_PRIVATE;
            MethodNode b = new MethodNode(Opcodes.ACC_PUBLIC, "listResources", LIST_DESC, null, null);
            if (kind == STANDS_ON) {
                askBoth(node, b, "mcc$listResources0", LIST_DESC, "Lister", "list");
            } else {
                InsnList i = b.instructions;
                i.add(new VarInsnNode(Opcodes.ALOAD, 0));
                i.add(new VarInsnNode(Opcodes.ALOAD, 1));
                i.add(new VarInsnNode(Opcodes.ALOAD, 2));
                i.add(new VarInsnNode(Opcodes.ALOAD, 1));
                i.add(new VarInsnNode(Opcodes.ALOAD, 3));
                i.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "path", "(Lnet/minecraft/server/packs/PackType;Ljava/lang/String;)Ljava/lang/String;", false));
                // the listing in the spelling the caller asked for: a legacy caller asking "recipes" strips that prefix from what it gets
                i.add(new VarInsnNode(Opcodes.ALOAD, 1));
                i.add(new VarInsnNode(Opcodes.ALOAD, 3));
                i.add(new VarInsnNode(Opcodes.ALOAD, 4));
                i.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, "output",
                        "(Lnet/minecraft/server/packs/PackType;Ljava/lang/String;" + OUT + ")" + OUT, false));
                i.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, node.name, "mcc$listResources0", LIST_DESC, false));
                i.add(new org.objectweb.asm.tree.InsnNode(Opcodes.RETURN));
                b.maxStack = 7;
                b.maxLocals = 5;
            }
            node.methods.add(b);
            n++;
        }
        return n;
    }

    /** {@code return PackPaths1201.get(this::mcc$getResource0, type, location)}, and the same for a listing. */
    private static void askBoth(ClassNode node, MethodNode b, String own, String desc, String type, String helper) {
        String shape = "L" + HELPER + "$" + type + ";";
        InsnList i = b.instructions;
        i.add(new VarInsnNode(Opcodes.ALOAD, 0));
        Type method = Type.getMethodType(desc);
        i.add(new InvokeDynamicInsnNode(helper, "(L" + node.name + ";)" + shape, METAFACTORY, method,
                new Handle(Opcodes.H_INVOKESPECIAL, node.name, own, desc, false), method));
        int args = method.getArgumentTypes().length;
        for (int a = 1; a <= args; a++) i.add(new VarInsnNode(Opcodes.ALOAD, a));
        i.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HELPER, helper, "(" + shape + desc.substring(1), false));
        i.add(new org.objectweb.asm.tree.InsnNode(method.getReturnType() == Type.VOID_TYPE ? Opcodes.RETURN : Opcodes.ARETURN));
        b.maxStack = b.maxLocals = args + 1;
    }

    private static final Handle METAFACTORY = new Handle(Opcodes.H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory",
            "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodType;"
                    + "Ljava/lang/invoke/MethodHandle;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;", false);

    /** The pack classes of the game, of Forge and of the layer that mods' packs extend, by their names before and after this jar's renames. */
    private static final java.util.Set<String> PACK_CLASSES = java.util.Set.of("net/minecraft/server/packs/AbstractPackResources",
            "net/minecraft/server/packs/PathPackResources", "net/minecraft/server/packs/FilePackResources", "net/minecraft/server/packs/VanillaPackResources",
            "net/minecraftforge/resource/PathPackResources", "net/minecraftforge/resource/DelegatingPackResources",
            "legacyconnector/v1_20_1/net/minecraftforge/resource/PathPackResources",
            "legacyconnector/v1_20_1/net/minecraftforge/resource/DelegatingPackResources",
            "org/kylebeep/legacyconnector/v1_20_1/migrate/LegacyPathPackResources",
            "org/kylebeep/legacyconnector/v1_19_2/migrate/LegacyAbstractPackResources1192",
            "org/kylebeep/legacyconnector/v1_16_5/migrate/FolderPackResources1165");
    private static final int IMPLEMENTS = 1;
    private static final int STANDS_ON = 2;

    /** 0 no pack, {@link #IMPLEMENTS} a pack of the mod's own making, {@link #STANDS_ON} one that extends a pack class of the game. */
    private static int kind(ClassNode node, java.util.Map<String, String[]> ownSupers) {
        int kind = 0;
        java.util.ArrayDeque<String> todo = new java.util.ArrayDeque<>(node.interfaces);
        if (node.superName != null) todo.add(node.superName);
        java.util.Set<String> seen = new java.util.HashSet<>();
        while (!todo.isEmpty()) {
            String t = todo.poll();
            if (PACK_CLASSES.contains(t)) return STANDS_ON;
            if (t.equals(PACK)) kind = IMPLEMENTS;
            if (!seen.add(t)) continue;
            String[] up = ownSupers.get(t);
            if (up != null) java.util.Collections.addAll(todo, up);
        }
        return kind;
    }

    private static MethodNode find(ClassNode node, String name, String desc) {
        for (MethodNode m : node.methods) {
            if (m.name.equals(name) && m.desc.equals(desc) && (m.access & (Opcodes.ACC_STATIC | Opcodes.ACC_ABSTRACT)) == 0) return m;
        }
        return null;
    }
}
