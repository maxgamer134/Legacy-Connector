package org.kylebeep.legacyconnector.loader.transform;

import java.nio.charset.StandardCharsets;
import java.util.Set;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.LdcInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/**
 * Coremods that start Mixin themselves ({@code MixinBootstrap.init()}, {@code Mixins.addConfiguration(...)} in the plugin's constructor or {@code injectData}):
 * where the plugins run, before the translation, there is no Mixin to start. A jar's own copy refused its class loader ("wrong classloader") and a jar without
 * a copy lacked the class; either way the plugin failed and its transformers were lost. The start does nothing here, and a config is only noted
 * ({@link StagedMixins}): those a jar carries are registered by its translation ({@link LegacyMixinConfigs}), as for the mods whose booter library calls Mixin
 * for them. A plugin that reaches
 * {@code Mixins} by reflection (it runs without Mixin too) finds the same class under that name: Mixin itself would register the untranslated config.
 */
final class CoremodMixinBootstrap {
    private static final String BOOTSTRAP = "org/spongepowered/asm/launch/MixinBootstrap";
    private static final String EXTRAS = "com/llamalad7/mixinextras/MixinExtrasBootstrap";
    private static final String MIXINS = "org/spongepowered/asm/mixin/Mixins";
    private static final String MIXINS_BY_NAME = "org.spongepowered.asm.mixin.Mixins";
    private static final String ENVIRONMENT = "org/spongepowered/asm/mixin/MixinEnvironment";
    private static final String LAUNCH_SERVICE = "org/spongepowered/asm/service/mojang/MixinServiceLaunchWrapper";
    private static final String SOURCE = "Lorg/spongepowered/asm/mixin/extensibility/IMixinConfigSource;";
    private static final Set<String> CONFIG_CALLS = Set.of("addConfiguration(Ljava/lang/String;)V", "addConfigurations([Ljava/lang/String;)V",
            "addConfiguration(Ljava/lang/String;" + SOURCE + ")V", "addConfigurations([Ljava/lang/String;" + SOURCE + ")V");

    private CoremodMixinBootstrap() {}

    static byte[] quiet(byte[] bytes) {
        String text = new String(bytes, StandardCharsets.ISO_8859_1);
        if (!text.contains(BOOTSTRAP) && !text.contains(EXTRAS) && !text.contains(MIXINS) && !text.contains(MIXINS_BY_NAME) && !text.contains(ENVIRONMENT) && !text.contains(LAUNCH_SERVICE)) return bytes;
        ClassReader reader = new ClassReader(bytes);
        String own = reader.getClassName();
        boolean service = own.equals(LAUNCH_SERVICE);
        if (!service && (own.startsWith("org/spongepowered/") || own.startsWith("com/llamalad7/mixinextras/"))) return bytes;
        ClassNode node = new ClassNode();
        reader.accept(node, 0);
        boolean changed = false;
        for (MethodNode method : node.methods) changed |= service ? skipCheck(method) : quiet(method);
        if (!changed) return bytes;
        ClassWriter writer = new ClassWriter(0);
        node.accept(writer);
        return writer.toByteArray();
    }

    /** A jar's own copy compares the class loader it is in with LaunchWrapper's; the rest of it (reading classes, its phases) works in this one. */
    private static boolean skipCheck(MethodNode method) {
        if (!method.name.equals("checkEnv") || !method.desc.endsWith(")V") || (method.access & Opcodes.ACC_ABSTRACT) != 0) return false;
        method.instructions.clear();
        method.tryCatchBlocks.clear();
        method.localVariables = null;
        method.instructions.add(new InsnNode(Opcodes.RETURN));
        return true;
    }

    private static boolean quiet(MethodNode method) {
        boolean changed = false;
        for (AbstractInsnNode insn : method.instructions.toArray()) {
            if (insn instanceof LdcInsnNode text && MIXINS_BY_NAME.equals(text.cst)) {
                text.cst = StagedMixins.class.getName();
                changed = true;
            }
            if (!(insn instanceof MethodInsnNode call)) continue;
            int pops;
            if (call.getOpcode() == Opcodes.INVOKESTATIC && call.name.equals("init") && call.desc.equals("()V") && (call.owner.equals(BOOTSTRAP) || call.owner.equals(EXTRAS))) {
                pops = 0;
            } else if (call.getOpcode() == Opcodes.INVOKESTATIC && call.owner.equals(MIXINS) && CONFIG_CALLS.contains(call.name + call.desc)) {
                if (call.desc.contains(SOURCE)) method.instructions.insertBefore(call, new InsnNode(Opcodes.POP));
                call.owner = StagedMixins.class.getName().replace('.', '/');
                call.desc = call.desc.replace(SOURCE, "");
                changed = true;
                continue;
            } else if (call.getOpcode() == Opcodes.INVOKEVIRTUAL && call.owner.equals(ENVIRONMENT) && call.name.equals("setObfuscationContext")) {
                pops = 2;
                // the usual form, MixinEnvironment.getDefaultEnvironment().setObfuscationContext("searge"): a jar without a copy of Mixin has no such class
                AbstractInsnNode text = before(call), get = text == null ? null : before(text);
                if (text instanceof LdcInsnNode && get instanceof MethodInsnNode g && g.getOpcode() == Opcodes.INVOKESTATIC && g.owner.equals(ENVIRONMENT) && g.desc.startsWith("()")) {
                    method.instructions.remove(text);
                    method.instructions.remove(get);
                    pops = 0;
                }
            } else {
                continue;
            }
            if (pops == 0) method.instructions.remove(call);
            else method.instructions.set(call, new InsnNode(pops == 1 ? Opcodes.POP : Opcodes.POP2));
            changed = true;
        }
        return changed;
    }

    private static AbstractInsnNode before(AbstractInsnNode insn) {
        AbstractInsnNode p = insn.getPrevious();
        while (p != null && p.getOpcode() < 0) p = p.getType() == AbstractInsnNode.LABEL || p.getType() == AbstractInsnNode.LINE ? p.getPrevious() : null;
        return p;
    }
}
