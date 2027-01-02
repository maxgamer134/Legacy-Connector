package org.kylebeep.legacyconnector.loader.transform;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Handle;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.InvokeDynamicInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;
import org.objectweb.asm.tree.VarInsnNode;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/** What kept run-time code calls keeps its code when it all works in the game; an emptied method answering an array answers an empty one (#853). */
class DatagenCalledAtRunTime1201Test implements Opcodes {
    private static final String SOUND = "net/neoforged/neoforge/common/data/SoundDefinition$Sound";
    private static final String DEFINITION = "net/neoforged/neoforge/common/data/SoundDefinition";
    private static final String BUILDER = "m/registry/SoundBuilder";
    // like DatagenCounterparts1201, which answers for the game's classes only
    private static final Predicate<AbstractInsnNode> HOST_HAS_ALL = in -> !(in instanceof TypeInsnNode t && t.desc.startsWith("m/"));
    private static final Predicate<AbstractInsnNode> HOST_HAS_CLASSES_ONLY = in -> in instanceof TypeInsnNode;

    private static ClassNode cls(String name) {
        ClassNode n = new ClassNode();
        n.version = V17;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = "java/lang/Object";
        return n;
    }

    private static MethodNode method(ClassNode n, int access, String name, String desc, AbstractInsnNode... code) {
        MethodNode m = new MethodNode(access, name, desc, null, null);
        for (AbstractInsnNode in : code) m.instructions.add(in);
        m.maxStack = 4;
        m.maxLocals = 4;
        n.methods.add(m);
        return m;
    }

    private static InvokeDynamicInsnNode reference(String sam, String samDesc, String factory, int tag, String owner, String name, String desc, String instantiated) {
        Handle bsm = new Handle(H_INVOKESTATIC, "java/lang/invoke/LambdaMetafactory", "metafactory", "()V", false);
        return new InvokeDynamicInsnNode(sam, factory, bsm, Type.getMethodType(samDesc), new Handle(tag, owner, name, desc, false), Type.getMethodType(instantiated));
    }

    /** The shape of a sound list: {@code map(this::make).toArray(Sound[]::new)}, then the varargs builder step. */
    private static ClassNode soundBuilder() {
        ClassNode n = cls(BUILDER);
        method(n, ACC_PUBLIC, "sounds", "([Ljava/lang/String;)V",
                reference("apply", "(I)Ljava/lang/Object;", "()Ljava/util/function/IntFunction;", H_INVOKESTATIC, BUILDER, "lambda$array$0",
                        "(I)[L" + SOUND + ";", "(I)[L" + SOUND + ";"),
                new InsnNode(ACONST_NULL), new TypeInsnNode(CHECKCAST, "[L" + SOUND + ";"), new InsnNode(POP), new InsnNode(RETURN));
        method(n, ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, "lambda$array$0", "(I)[L" + SOUND + ";",
                new VarInsnNode(ILOAD, 0), new TypeInsnNode(ANEWARRAY, SOUND), new InsnNode(ARETURN));
        return n;
    }

    private static List<Integer> opcodes(ClassNode n, String name) {
        MethodNode m = n.methods.stream().filter(x -> x.name.equals(name)).findFirst().orElse(null);
        assertNotNull(m, name);
        List<Integer> out = new ArrayList<>();
        for (AbstractInsnNode in : m.instructions) out.add(in.getOpcode());
        return out;
    }

    private static Datagen1201.Stats apply(Predicate<AbstractInsnNode> host, ClassNode... nodes) {
        return Datagen1201.apply(List.of(nodes), s -> false, s -> false, s -> false, s -> false, host);
    }

    @Test
    void anArrayGeneratorKeptCodeHandsOnKeepsItsCode() {
        ClassNode n = soundBuilder();
        Datagen1201.Stats stats = apply(HOST_HAS_ALL, n);
        assertEquals(List.of(ILOAD, ANEWARRAY, ARETURN), opcodes(n, "lambda$array$0"));
        assertEquals(0, stats.methods);
    }

    /** What runs through it too: the builder step it calls, and what that one hands on, whatever their signatures name. */
    @Test
    void methodsReachedThroughEachOtherKeepTheirCode() {
        ClassNode n = soundBuilder();
        method(n, ACC_PUBLIC, "event", "()V", new VarInsnNode(ALOAD, 0), new InsnNode(ACONST_NULL),
                new MethodInsnNode(INVOKEVIRTUAL, BUILDER, "sound", "(L" + SOUND + ";)V"), new InsnNode(RETURN));
        method(n, ACC_PUBLIC, "sound", "(L" + SOUND + ";)V", new VarInsnNode(ALOAD, 1),
                reference("get", "()Ljava/lang/Object;", "(L" + SOUND + ";)Ljava/util/function/Supplier;", H_INVOKESTATIC, BUILDER, "lambda$sound$1",
                        "(L" + SOUND + ";)L" + SOUND + ";", "()L" + SOUND + ";"),
                new InsnNode(POP), new InsnNode(RETURN));
        method(n, ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, "lambda$sound$1", "(L" + SOUND + ";)L" + SOUND + ";", new VarInsnNode(ALOAD, 0), new InsnNode(ARETURN));
        apply(HOST_HAS_ALL, n);
        assertEquals(List.of(ALOAD, INVOKEDYNAMIC, POP, RETURN), opcodes(n, "sound"));
        assertEquals(List.of(ALOAD, ARETURN), opcodes(n, "lambda$sound$1"));
    }

    /** One that uses what the game does not have is still emptied, but answers an array of the length asked for, not null. */
    @Test
    void anEmptiedArrayGeneratorAnswersAnArray() {
        ClassNode n = soundBuilder();
        n.methods.remove(1);
        method(n, ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, "lambda$array$0", "(I)[L" + SOUND + ";",
                new MethodInsnNode(INVOKESTATIC, SOUND, "gone", "()V"), new VarInsnNode(ILOAD, 0), new TypeInsnNode(ANEWARRAY, SOUND), new InsnNode(ARETURN));
        apply(HOST_HAS_CLASSES_ONLY, n);
        assertEquals(List.of(ILOAD, ANEWARRAY, ARETURN), opcodes(n, "lambda$array$0"));
    }

    /** A class the game does not have cannot be made an array of. */
    @Test
    void anArrayOfAMissingClassStaysNull() {
        ClassNode n = soundBuilder();
        apply(in -> false, n);
        assertEquals(List.of(ACONST_NULL, ARETURN), opcodes(n, "lambda$array$0"));
    }

    @Test
    void anEmptiedMethodAnsweringAnArrayOfTheJarsClassAnswersAnEmptyOne() {
        ClassNode n = cls("m/Types");
        method(n, ACC_PUBLIC | ACC_STATIC, "all", "(Lnet/neoforged/neoforge/data/event/GatherDataEvent;)[Lm/Types;", new InsnNode(ACONST_NULL), new InsnNode(ARETURN));
        apply(in -> false, n);
        assertEquals(List.of(ICONST_0, ANEWARRAY, ARETURN), opcodes(n, "all"));
    }

    /** A method using a provider of the jar, or taking the generator's event, is the generator's, whoever calls it. */
    @Test
    void generatorCodeStaysEmptied() {
        ClassNode provider = cls("m/data/SoundProvider");
        provider.superName = "net/neoforged/neoforge/common/data/SoundDefinitionsProvider";
        ClassNode n = cls("m/Main");
        String event = "(Lnet/neoforged/neoforge/data/event/GatherDataEvent;)V";
        method(n, ACC_PUBLIC | ACC_STATIC, "init", "(Ljava/lang/Object;)V",
                reference("accept", "(Ljava/lang/Object;)V", "()Ljava/util/function/Consumer;", H_INVOKESTATIC, "m/Main", "gather", event, event),
                new InsnNode(POP), new VarInsnNode(ALOAD, 0),
                new MethodInsnNode(INVOKESTATIC, "m/Main", "add", "(L" + SOUND + ";)V"), new InsnNode(RETURN));
        method(n, ACC_STATIC, "gather", "(Lnet/neoforged/neoforge/data/event/GatherDataEvent;)V", new InsnNode(ICONST_0), new InsnNode(POP), new InsnNode(RETURN));
        method(n, ACC_STATIC, "add", "(L" + SOUND + ";)V", new TypeInsnNode(NEW, "m/data/SoundProvider"), new InsnNode(POP), new InsnNode(RETURN));
        apply(HOST_HAS_ALL, provider, n);
        assertEquals(List.of(RETURN), opcodes(n, "gather"));
        assertEquals(List.of(RETURN), opcodes(n, "add"));
    }

    /** A call through an interface of the jar reaches what implements it, as a class and as a lambda. */
    @Test
    void anInterfaceCallReachesItsImplementations() {
        String desc = "(L" + SOUND + ";)V";
        ClassNode api = cls("m/Api");
        api.access = ACC_PUBLIC | ACC_INTERFACE | ACC_ABSTRACT;
        method(api, ACC_PUBLIC | ACC_ABSTRACT, "use", desc);
        ClassNode impl = cls("m/Impl");
        impl.interfaces = new ArrayList<>(List.of("m/Api"));
        method(impl, ACC_PUBLIC, "use", desc, new InsnNode(ICONST_0), new InsnNode(POP), new InsnNode(RETURN));
        ClassNode main = cls("m/Main");
        method(main, ACC_PUBLIC | ACC_STATIC, "run", "(Lm/Api;)V",
                reference("use", desc, "()Lm/Api;", H_INVOKESTATIC, "m/Main", "lambda$run$0", desc, desc), new InsnNode(POP),
                new VarInsnNode(ALOAD, 0), new InsnNode(ACONST_NULL), new MethodInsnNode(INVOKEINTERFACE, "m/Api", "use", desc, true), new InsnNode(RETURN));
        method(main, ACC_PRIVATE | ACC_STATIC | ACC_SYNTHETIC, "lambda$run$0", desc, new InsnNode(ICONST_1), new InsnNode(POP), new InsnNode(RETURN));
        apply(HOST_HAS_ALL, api, impl, main);
        assertEquals(List.of(ICONST_0, POP, RETURN), opcodes(impl, "use"));
        assertEquals(List.of(ICONST_1, POP, RETURN), opcodes(main, "lambda$run$0"));
    }

    /** {@code definition::with} in run-time code: the game's method where it has it, the stub that does nothing where it does not. */
    @Test
    void aReferenceToADataMethodTheGameHasStays() {
        for (boolean has : new boolean[] {true, false}) {
            ClassNode n = cls(BUILDER);
            MethodNode m = method(n, ACC_PUBLIC, "collect", "()V", new InsnNode(ACONST_NULL),
                    reference("accept", "(Ljava/lang/Object;)V", "(L" + DEFINITION + ";)Ljava/util/function/Consumer;", H_INVOKEVIRTUAL, DEFINITION, "with",
                            "(L" + SOUND + ";)L" + DEFINITION + ";", "(L" + SOUND + ";)V"),
                    new InsnNode(POP), new InsnNode(RETURN));
            apply(has ? HOST_HAS_ALL : HOST_HAS_CLASSES_ONLY, n);
            for (AbstractInsnNode in : m.instructions) {
                if (in instanceof InvokeDynamicInsnNode d) assertEquals(has ? DEFINITION : BUILDER, ((Handle) d.bsmArgs[1]).getOwner());
            }
        }
    }
}
