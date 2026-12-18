package org.kylepitcock.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Forge's mod locator and naming function, which FML 4 removed, at stage D (every version that ends there): {@code ModFile.getLocator()} (a 1.16.5 resource
 * pack over its own jar) and {@code getProvider()} answer the layer's stand-in, and {@code FMLLoader.getNameFunction} (CodeChickenLib's ObfMapping) the
 * layer's function. The keys are the names after the class renames (the layer's facades {@code forgespi.locating.IModLocator} / {@code IModProvider}
 * take Forge's classes of those names).
 */
class ModLocatorAndNaming1201Test implements Opcodes {
    private static final String LOCATOR = "Llegacyconnector/v1_20_1/net/minecraftforge/forgespi/locating/IModLocator;";
    private static final String PROVIDER = "Llegacyconnector/v1_20_1/net/minecraftforge/forgespi/locating/IModProvider;";

    private static MethodInsnNode rewrite(String owner, String name, String desc, boolean itf, int receiverArgs) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = "test/Pack";
        n.superName = "java/lang/Object";
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "call", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        if (receiverArgs > 0) m.instructions.add(new VarInsnNode(ALOAD, 0));
        else m.instructions.add(new LdcInsnNode("srg"));
        MethodInsnNode call = new MethodInsnNode(receiverArgs > 0 ? (itf ? INVOKEINTERFACE : INVOKEVIRTUAL) : INVOKESTATIC, owner, name, desc, itf);
        m.instructions.add(call);
        m.instructions.add(new InsnNode(ARETURN));
        n.methods.add(m);
        assertEquals(1, ForgeApiRewrites1201.apply(n));
        return (MethodInsnNode) m.instructions.get(1);
    }

    @Test
    void aModFilesLocatorIsTheStandIn() {
        MethodInsnNode c = rewrite("net/neoforged/fml/loading/moddiscovery/ModFile", "getLocator", "()" + LOCATOR, false, 1);
        assertEquals(INVOKESTATIC, c.getOpcode());
        assertEquals("legacyconnector/v1_20_1/Early1201.modFileLocator(Lnet/neoforged/fml/loading/moddiscovery/ModFile;)" + LOCATOR, c.owner + "." + c.name + c.desc);
    }

    @Test
    void theInterfaceCallAndTheProviderOf119AreTheStandInToo() {
        MethodInsnNode c = rewrite("net/neoforged/neoforgespi/locating/IModFile", "getLocator", "()" + LOCATOR, true, 1);
        assertEquals("legacyconnector/v1_20_1/Early1201.modFileLocator(Lnet/neoforged/neoforgespi/locating/IModFile;)" + LOCATOR, c.owner + "." + c.name + c.desc);
        assertEquals(false, c.itf);
        // 1.19 / 1.20: getProvider() answered the locator's parent type
        c = rewrite("net/neoforged/fml/loading/moddiscovery/ModFile", "getProvider", "()" + PROVIDER, false, 1);
        assertEquals("legacyconnector/v1_20_1/Early1201.modFileProvider(Lnet/neoforged/fml/loading/moddiscovery/ModFile;)" + PROVIDER, c.owner + "." + c.name + c.desc);
        c = rewrite("net/neoforged/neoforgespi/locating/IModFile", "getProvider", "()" + PROVIDER, true, 1);
        assertEquals("legacyconnector/v1_20_1/Early1201.modFileProvider(Lnet/neoforged/neoforgespi/locating/IModFile;)" + PROVIDER, c.owner + "." + c.name + c.desc);
    }

    @Test
    void forgesLocatorTypesAreTheLayersFacades() {
        java.util.Map<String, org.kylepitcock.legacyconnector.loader.shim.ClassInfo> classes = new java.util.HashMap<>();
        for (String s : new String[] {"IModLocator", "IModProvider"}) classes.put("legacyconnector/v1_20_1/net/minecraftforge/forgespi/locating/" + s, null);
        Forge1201Transformer t = new Forge1201Transformer(new org.kylepitcock.legacyconnector.loader.shim.ShimIndex(classes));
        assertEquals(LOCATOR.substring(1, LOCATOR.length() - 1), t.mapClass("net/minecraftforge/forgespi/locating/IModLocator"));
        assertEquals(PROVIDER.substring(1, PROVIDER.length() - 1), t.mapClass("net/minecraftforge/forgespi/locating/IModProvider"));
        // the mod file itself stays FML's
        assertEquals("net/neoforged/neoforgespi/locating/IModFile", t.mapClass("net/minecraftforge/forgespi/locating/IModFile"));
    }

    @Test
    void theNameFunctionIsTheLayers() {
        MethodInsnNode c = rewrite("net/neoforged/fml/loading/FMLLoader", "getNameFunction", "(Ljava/lang/String;)Ljava/util/Optional;", false, 0);
        assertEquals("legacyconnector/v1_20_1/Early1201.nameFunction(Ljava/lang/String;)Ljava/util/Optional;", c.owner + "." + c.name + c.desc);
    }
}
