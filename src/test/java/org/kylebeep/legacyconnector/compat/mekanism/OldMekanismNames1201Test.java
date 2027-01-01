package org.kylebeep.legacyconnector.compat.mekanism;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.CapabilityManager;
import legacyconnector.v1_20_1.net.minecraftforge.registries.IForgeRegistry;
import mekanism.api.MekanismAPI;
import mekanism.api.chemical.Chemical;
import mekanism.api.chemical.ChemicalStack;
import net.minecraft.core.Registry;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.kylebeep.legacyconnector.loader.LegacyVersion;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;

/**
 * Mods' calls into Mekanism with the names in their jars, translated as a jar is and then run: with the 1.21.1 build of the library, and without any. The
 * calls are those of a reactor mod's coolant port (it asks for the gas capability in a static initialiser) and of a scripting add-on's builders.
 */
class OldMekanismNames1201Test implements Opcodes {
    private static final String CHEMICAL = "mekanism/api/chemical/", RL = "Lnet/minecraft/resources/ResourceLocation;";
    private static final String CAPABILITIES = "net/minecraftforge/common/capabilities/";
    private static final String[][] HANDLERS = {{"gas", "IGasHandler"}, {"infuse", "IInfusionHandler"}, {"pigment", "IPigmentHandler"}, {"slurry", "ISlurryHandler"}};

    @TempDir
    Path dir;

    @BeforeAll
    static void bootstrap() throws Exception {
        OldMod.bootstrap();
    }

    private Map<String, byte[]> translate(LegacyVersion source, Map<String, byte[]> classes) throws Exception {
        return OldMod.translate(dir, source, classes);
    }

    /** {@code class Port { static final Capability<H> CAP = CapabilityManager.get(new CapabilityToken<H>() {}); }}. */
    private static Map<String, byte[]> port(String name, String handler) {
        ClassWriter token = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        token.visit(V17, ACC_SUPER, name + "$1", "L" + CAPABILITIES + "CapabilityToken<L" + handler + ";>;", CAPABILITIES + "CapabilityToken", null);
        token.visitOuterClass(name, null, null);
        token.visitInnerClass(name + "$1", null, null, 0);
        var init = token.visitMethod(0, "<init>", "()V", null, null);
        init.visitVarInsn(ALOAD, 0);
        init.visitMethodInsn(INVOKESPECIAL, CAPABILITIES + "CapabilityToken", "<init>", "()V", false);
        init.visitInsn(RETURN);
        init.visitMaxs(0, 0);

        ClassWriter port = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        port.visit(V17, ACC_PUBLIC | ACC_SUPER, name, null, "java/lang/Object", null);
        port.visitInnerClass(name + "$1", null, null, 0);
        port.visitField(ACC_PUBLIC | ACC_STATIC | ACC_FINAL, "CAP", "L" + CAPABILITIES + "Capability;", "L" + CAPABILITIES + "Capability<L" + handler + ";>;", null);
        var clinit = port.visitMethod(ACC_STATIC, "<clinit>", "()V", null, null);
        clinit.visitTypeInsn(NEW, name + "$1");
        clinit.visitInsn(DUP);
        clinit.visitMethodInsn(INVOKESPECIAL, name + "$1", "<init>", "()V", false);
        clinit.visitMethodInsn(INVOKESTATIC, CAPABILITIES + "CapabilityManager", "get", "(L" + CAPABILITIES + "CapabilityToken;)L" + CAPABILITIES + "Capability;", false);
        clinit.visitFieldInsn(PUTSTATIC, name, "CAP", "L" + CAPABILITIES + "Capability;");
        clinit.visitInsn(RETURN);
        clinit.visitMaxs(0, 0);
        Map<String, byte[]> classes = new LinkedHashMap<>();
        classes.put(name, port.toByteArray());
        classes.put(name + "$1", token.toByteArray());
        return classes;
    }

    /** Runs with no capability known for the layer's four types, and leaves those that were known to the tests after it. */
    private static void withoutKnownCapabilities(org.junit.jupiter.api.function.Executable test) throws Throwable {
        var field = CapabilityManager.class.getDeclaredField("CAPABILITIES");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var all = (Map<String, Capability<?>>) field.get(null);
        Map<String, Capability<?>> known = new HashMap<>();
        for (String[] h : HANDLERS) {
            String type = "org/kylebeep/legacyconnector/compat/mekanism/" + h[1];
            Capability<?> cap = all.remove(type);
            if (cap != null) known.put(type, cap);
        }
        try {
            test.execute();
        } finally {
            for (String[] h : HANDLERS) all.remove("org/kylebeep/legacyconnector/compat/mekanism/" + h[1]);
            all.putAll(known);
        }
    }

    private Capability<?> capability(LegacyVersion source, String[] handler, boolean library) throws Exception {
        Map<String, byte[]> mod = translate(source, port("reactor/" + handler[1] + "Port", CHEMICAL + handler[0] + "/" + handler[1]));
        Class<?> port = Class.forName("reactor." + handler[1] + "Port", true, new OldMod.Loader(mod, library));
        return (Capability<?>) port.getField("CAP").get(null);
    }

    @Test
    void withoutTheLibraryAModThatAsksForItsHandlersLoads() throws Throwable {
        for (LegacyVersion source : new LegacyVersion[] {LegacyVersion.V1_20_1, LegacyVersion.V1_18_2}) {
            withoutKnownCapabilities(() -> {
                for (String[] handler : HANDLERS) {
                    Capability<?> cap = capability(source, handler, false);
                    assertNotNull(cap, handler[1]);
                    assertFalse(cap.isRegistered(), handler[1]);
                    assertNull(cap.mcc$block, handler[1]);
                }
            });
        }
    }

    @Test
    void withTheLibraryTheSameModGetsItsCapability() throws Throwable {
        withoutKnownCapabilities(() -> {
            for (String[] handler : HANDLERS) {
                Capability<?> cap = capability(LegacyVersion.V1_18_2, handler, true);
                assertTrue(cap.isRegistered(), handler[1]);
                assertEquals(CHEMICAL + handler[0] + "/" + handler[1], cap.getName());
                assertNotNull(cap.mcc$block, handler[1]);
            }
        });
    }

    /** {@code static X plain() { return new X(XBuilder.builder()); }} and the same with a texture, for the four kinds. */
    private static byte[] types(String name) {
        ClassWriter w = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        w.visit(V17, ACC_PUBLIC | ACC_SUPER, name, null, "java/lang/Object", null);
        for (String type : new String[] {"gas/Gas", "infuse/InfuseType", "pigment/Pigment", "slurry/Slurry"}) {
            String made = CHEMICAL + type, builder = made + "Builder", method = type.substring(0, type.indexOf('/'));
            for (boolean texture : new boolean[] {false, true}) {
                var m = w.visitMethod(ACC_PUBLIC | ACC_STATIC, method, "(" + (texture ? RL : "") + ")L" + made + ";", null, null);
                m.visitTypeInsn(NEW, made);
                m.visitInsn(DUP);
                if (texture) m.visitVarInsn(ALOAD, 0);
                // a slurry had no builder() without a texture
                m.visitMethodInsn(INVOKESTATIC, builder, type.startsWith("slurry") && !texture ? "clean" : "builder", "(" + (texture ? RL : "") + ")L" + builder + ";", false);
                m.visitMethodInsn(INVOKESPECIAL, made, "<init>", "(L" + builder + ";)V", false);
                m.visitInsn(ARETURN);
                m.visitMaxs(0, 0);
            }
        }
        return w.toByteArray();
    }

    @Test
    void aChemicalAModMakesKeepsTheKindOfItsBuilder() throws Exception {
        for (LegacyVersion source : new LegacyVersion[] {LegacyVersion.V1_20_1, LegacyVersion.V1_18_2}) {
            String name = "addon/Types" + source.name();
            Class<?> types = Class.forName(name.replace('/', '.'), true, new OldMod.Loader(translate(source, Map.of(name, types(name))), true));
            String[] kinds = {"gas", "infuse", "pigment", "slurry"}, keys = {"gasName", "infuseTypeName", "pigmentName", "slurryName"};
            IForgeRegistry<?>[] registries = {MekanismCompat.gasRegistry(), MekanismCompat.infuseTypeRegistry(), MekanismCompat.pigmentRegistry(), MekanismCompat.slurryRegistry()};
            // pictures anywhere, also where another kind has its own
            ResourceLocation[] textures = {null, ResourceLocation.parse("addon:block/any"), ResourceLocation.parse("mekanism:liquid/liquid"), ResourceLocation.parse("mekanism:pigment/base")};
            for (int k = 0; k < kinds.length; k++) {
                for (int t = 0; t < textures.length; t++) {
                    Chemical made = (Chemical) (t == 0 ? types.getMethod(kinds[k]).invoke(null) : types.getMethod(kinds[k], ResourceLocation.class).invoke(null, textures[t]));
                    String what = source + " " + kinds[k] + " " + textures[t];
                    ResourceLocation id = ResourceLocation.fromNamespaceAndPath("lctest", "old_" + source.name().toLowerCase(java.util.Locale.ROOT) + "_" + kinds[k] + t);
                    Registry.register(MekanismAPI.CHEMICAL_REGISTRY, id, made);
                    assertEquals(ChemicalKind.values()[k], ChemicalKind.of(made), what);
                    if (t > 0) assertEquals(textures[t], made.getIcon(), what);
                    for (int r = 0; r < registries.length; r++) assertEquals(r == k, registries[r].containsKey(id), what + " in registry " + r);
                    CompoundTag saved = ChemicalCompat.write(new ChemicalStack(made, 5), new CompoundTag());
                    assertEquals(id.toString(), saved.getString(keys[k]), what);
                }
            }
        }
    }
}
