package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

class ModConfigSubclass1201Test {
    private static final String MOD_CONFIG = "net/neoforged/fml/config/ModConfig";
    private static final String LEGACY = "legacyconnector/v1_20_1/net/minecraftforge/fml/config/LegacyModConfig";

    @Test
    void subclassMovesAndItsUsesFollow() {
        ClassNode cfg = new ClassNode();
        cfg.version = Opcodes.V17;
        cfg.name = "mod/MyConfig";
        cfg.superName = MOD_CONFIG;
        MethodNode init = new MethodNode(Opcodes.ACC_PUBLIC, "<init>", "()V", null, null);
        init.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        init.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, MOD_CONFIG, "<init>", "()V", false));
        init.instructions.add(new InsnNode(Opcodes.RETURN));
        cfg.methods.add(init);

        ClassNode user = new ClassNode();
        user.version = Opcodes.V17;
        user.name = "mod/Helper";
        user.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "register", "(Lnet/neoforged/fml/ModContainer;Ljava/lang/Object;)Z", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        m.instructions.add(new TypeInsnNode(Opcodes.INSTANCEOF, "mod/MyConfig"));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, "org/kylebeep/legacyconnector/v1_20_1/migrate/RoundCompat", "addConfig",
                "(Lnet/neoforged/fml/ModContainer;L" + MOD_CONFIG + ";)V", false));
        m.instructions.add(new InsnNode(Opcodes.ICONST_1));
        m.instructions.add(new InsnNode(Opcodes.IRETURN));
        user.methods.add(m);

        List<ClassNode> nodes = new ArrayList<>(List.of(cfg, user));
        assertEquals(1, ModConfigSubclass1201.apply(nodes));
        assertEquals(LEGACY, cfg.superName);
        assertEquals(LEGACY, ((MethodInsnNode) init.instructions.get(1)).owner);
        List<String> calls = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.owner + "." + mi.name);
        assertEquals(List.of(LEGACY + ".wrapperOf", LEGACY + ".addTo"), calls);
    }

    /** A config class that overrides Forge's methods: its super calls stay super calls, from the override and from any other method. */
    @Test
    void superCallsOfGetConfigDataAndSaveReachTheStandIn() {
        String data = "()Lcom/electronwill/nightconfig/core/CommentedConfig;";
        ClassNode cfg = new ClassNode();
        cfg.version = Opcodes.V17;
        cfg.name = "mod/EarlyConfig";
        cfg.superName = MOD_CONFIG;
        MethodNode get = new MethodNode(Opcodes.ACC_PUBLIC, "getConfigData", data, null, null);
        MethodNode save = new MethodNode(Opcodes.ACC_PUBLIC, "save", "()V", null, null);
        MethodNode writeNow = new MethodNode(Opcodes.ACC_PUBLIC, "writeNow", "()V", null, null);
        for (MethodNode m : List.of(get, save, writeNow)) {
            boolean reads = m == get;
            m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, MOD_CONFIG, reads ? "getConfigData" : "save", m.desc, false));
            m.instructions.add(new InsnNode(reads ? Opcodes.ARETURN : Opcodes.RETURN));
            m.maxStack = m.maxLocals = 1;
            cfg.methods.add(m);
        }
        // someone else's question goes through the helper, which asks the mod's object
        ClassNode user = new ClassNode();
        user.version = Opcodes.V17;
        user.name = "mod/Reader";
        user.superName = "java/lang/Object";
        MethodNode read = new MethodNode(Opcodes.ACC_STATIC, "read", "(L" + MOD_CONFIG + ";)Ljava/lang/Object;", null, null);
        read.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        read.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, MOD_CONFIG, "getConfigData", data, false));
        read.instructions.add(new InsnNode(Opcodes.ARETURN));
        read.maxStack = read.maxLocals = 1;
        user.methods.add(read);

        List<ClassNode> nodes = new ArrayList<>(List.of(cfg, user));
        for (ClassNode n : nodes) Mc1201Migration.apply(n, new Mc1201Hierarchy());
        assertEquals(1, ModConfigSubclass1201.apply(nodes));
        for (MethodNode m : List.of(get, save, writeNow)) {
            List<String> calls = new ArrayList<>();
            for (AbstractInsnNode in : m.instructions) if (in instanceof MethodInsnNode mi) calls.add(mi.getOpcode() + " " + mi.owner + "." + mi.name + mi.desc);
            assertEquals(List.of(Opcodes.INVOKESPECIAL + " " + LEGACY + "." + (m == get ? "getConfigData" : "save") + m.desc), calls, m.name);
        }
        List<String> asked = new ArrayList<>();
        for (AbstractInsnNode in : read.instructions) if (in instanceof MethodInsnNode mi) asked.add(mi.owner + "." + mi.name);
        // the parameter takes any config object now and is converted first
        assertEquals(List.of(LEGACY + ".modConfigOf", "org/kylebeep/legacyconnector/v1_20_1/migrate/RoundCompat.getConfigData"), asked);
    }

    @Test
    void configEventFactoriesTakeAnyConfigObject() {
        String event = "legacyconnector/v1_20_1/net/minecraftforge/fml/config/IConfigEvent";
        ClassNode user = new ClassNode();
        user.version = Opcodes.V17;
        user.name = "mod/PreLoad";
        user.superName = "java/lang/Object";
        MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "fire", "(Ljava/lang/Object;)Ljava/lang/Object;", null, null);
        m.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        m.instructions.add(new MethodInsnNode(Opcodes.INVOKESTATIC, event, "loading", "(L" + MOD_CONFIG + ";)L" + event + ";", true));
        m.instructions.add(new InsnNode(Opcodes.ARETURN));
        user.methods.add(m);
        assertEquals(0, ModConfigSubclass1201.apply(new ArrayList<>(List.of(user))));
        assertEquals("(Ljava/lang/Object;)L" + event + ";", ((MethodInsnNode) m.instructions.get(1)).desc);
    }

    /** ResourcefulConfig: a lambda hands the mod's own config object to the jar's static copy of Forge's {@code setupConfigFile(ModConfig, Path, ConfigFormat)}. */
    @Test
    void ownStaticMethodsWithAConfigParameterTakeTheMovedSubclass() {
        ClassNode cfg = new ClassNode();
        cfg.version = Opcodes.V17;
        cfg.name = "mod/Loader$ModCfg";
        cfg.superName = MOD_CONFIG;
        String oldDesc = "(L" + MOD_CONFIG + ";Ljava/nio/file/Path;)Z";
        ClassNode loader = new ClassNode();
        loader.version = Opcodes.V17;
        loader.name = "mod/Loader";
        loader.superName = "java/lang/Object";
        MethodNode setup = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC, "setupConfigFile", oldDesc, null, null);
        setup.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        setup.instructions.add(new MethodInsnNode(Opcodes.INVOKEVIRTUAL, MOD_CONFIG, "getFileName", "()Ljava/lang/String;", false));
        setup.instructions.add(new InsnNode(Opcodes.POP));
        setup.instructions.add(new InsnNode(Opcodes.ICONST_1));
        setup.instructions.add(new InsnNode(Opcodes.IRETURN));
        loader.methods.add(setup);
        MethodNode lambda = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "lambda$forceLoad$0", "(Lmod/Loader$ModCfg;Ljava/nio/file/Path;)Z", null, null);
        lambda.instructions.add(new VarInsnNode(Opcodes.ALOAD, 0));
        lambda.instructions.add(new VarInsnNode(Opcodes.ALOAD, 1));
        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESTATIC, "mod/Loader", "setupConfigFile", oldDesc, false);
        lambda.instructions.add(call);
        lambda.instructions.add(new InsnNode(Opcodes.IRETURN));
        loader.methods.add(lambda);
        // a public instance method may override another class's: it keeps its descriptor
        MethodNode open = new MethodNode(Opcodes.ACC_PUBLIC, "onLoad", "(L" + MOD_CONFIG + ";)V", null, null);
        open.instructions.add(new InsnNode(Opcodes.RETURN));
        loader.methods.add(open);

        assertEquals(1, ModConfigSubclass1201.apply(new ArrayList<>(List.of(cfg, loader))));
        String newDesc = "(Ljava/lang/Object;Ljava/nio/file/Path;)Z";
        assertEquals(newDesc, setup.desc);
        assertEquals(newDesc, call.desc);
        MethodInsnNode convert = (MethodInsnNode) setup.instructions.get(1);
        assertEquals(LEGACY + ".modConfigOf(Ljava/lang/Object;)L" + MOD_CONFIG + ";", convert.owner + "." + convert.name + convert.desc);
        assertEquals(Opcodes.ASTORE, setup.instructions.get(2).getOpcode());
        assertEquals("(L" + MOD_CONFIG + ";)V", open.desc);
    }

    @Test
    void ownFactoryReturningTheMovedSubclassReturnsTheFmlConfig() {
        ClassNode cfg = new ClassNode();
        cfg.version = Opcodes.V17;
        cfg.name = "lib/OwnModConfig";
        cfg.superName = MOD_CONFIG;
        ClassNode holder = new ClassNode();
        holder.version = Opcodes.V17;
        holder.name = "lib/ConfigHolder";
        holder.superName = "java/lang/Object";
        // private static ModConfig lambda$bake$0(...): new OwnModConfig(...), return it
        MethodNode factory = new MethodNode(Opcodes.ACC_PRIVATE | Opcodes.ACC_STATIC | Opcodes.ACC_SYNTHETIC, "lambda$bake$0", "()L" + MOD_CONFIG + ";", null, null);
        factory.instructions.add(new TypeInsnNode(Opcodes.NEW, "lib/OwnModConfig"));
        factory.instructions.add(new InsnNode(Opcodes.DUP));
        factory.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, "lib/OwnModConfig", "<init>", "()V", false));
        factory.instructions.add(new InsnNode(Opcodes.ARETURN));
        holder.methods.add(factory);
        MethodNode other = new MethodNode(Opcodes.ACC_PUBLIC, "name", "()Ljava/lang/Object;", null, null);
        other.instructions.add(new InsnNode(Opcodes.ACONST_NULL));
        other.instructions.add(new InsnNode(Opcodes.ARETURN));
        holder.methods.add(other);

        assertEquals(1, ModConfigSubclass1201.apply(new ArrayList<>(List.of(cfg, holder))));
        AbstractInsnNode beforeReturn = factory.instructions.getLast().getPrevious();
        MethodInsnNode convert = (MethodInsnNode) beforeReturn;
        assertEquals(LEGACY + ".modConfigOf(Ljava/lang/Object;)L" + MOD_CONFIG + ";", convert.owner + "." + convert.name + convert.desc);
        // a method returning anything else is untouched
        assertEquals(2, other.instructions.size());
    }
}
