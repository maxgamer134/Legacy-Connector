package org.kylebeep.legacyconnector.v1_19_2.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.TypeInsnNode;

/**
 * The {@code expr} and {@code rewrap} flags of mixin-targets.tsv. Every {@code expr<p>=} flag of an M row of mixin-targets.tsv against the 1.21.1 bytecode: the new method makes the named call (or object) at least
 * {@code ordinal + 1} times, and its value has the type of old parameter {@code p}, so a {@code @ModifyVariable} of that parameter converted to a
 * {@code @ModifyExpressionValue} of it finds its point and keeps its handler's shape.
 */
class ExpressionMixinTargets1201Test {
    @Test
    void eachExpressionIsInTheNewMethodWithTheOldParametersType() throws Exception {
        int checked = 0;
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mixin-targets.tsv"))) {
            if (!l.startsWith("M\t")) continue;
            String[] row = l.split("\t", -1);
            if (row.length < 8 || row[7].isBlank()) continue;
            for (String flag : row[7].split(",")) {
                if (!flag.startsWith("expr")) continue;
                int eq = flag.indexOf('=');
                int p = Integer.parseInt(flag.substring(4, eq));
                String[] parts = flag.substring(eq + 1).split("@", -1);
                assertEquals(3, parts.length, flag);
                Type oldType = Type.getArgumentTypes(row[3])[p];
                Type valueType = parts[0].equals("NEW") ? Type.getObjectType(parts[1]) : Type.getReturnType(parts[1].substring(parts[1].indexOf('(')));
                assertEquals(oldType, valueType, row[1] + "." + row[2] + " " + flag);
                MethodNode m = method(row[1], row[2], row[4]);
                int found = 0;
                for (AbstractInsnNode insn : m.instructions) {
                    if (parts[0].equals("NEW") ? insn instanceof TypeInsnNode t && t.getOpcode() == Opcodes.NEW && t.desc.equals(parts[1])
                            : insn instanceof MethodInsnNode mi && ("L" + mi.owner + ";" + mi.name + mi.desc).equals(parts[1])) found++;
                }
                assertTrue(found > Integer.parseInt(parts[2]), row[1] + "." + row[2] + " has " + found + " of " + parts[1]);
                checked++;
            }
        }
        assertFalse(checked == 0, "no expr flags");
    }

    /**
     * Every {@code rewrap<p>=} flag: the helper exists as {@code static (NewType, OldType) -> NewType}, with the type of the new parameter the argmap
     * rebuilds old parameter {@code p} from, and a value the handler leaves alone gives the new parameter back unchanged.
     */
    @Test
    void eachRewrapHelperTakesTheNewParameterAndTheOldValue() throws Exception {
        int checked = 0;
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mixin-targets.tsv"))) {
            if (!l.startsWith("M\t")) continue;
            String[] row = l.split("\t", -1);
            if (row.length < 8 || row[7].isBlank()) continue;
            for (String flag : row[7].split(",")) {
                if (!flag.startsWith("rewrap")) continue;
                int eq = flag.indexOf('=');
                // rewrapSelf<p>=: the same, with the target instance (as Object) as the helper's first parameter
                boolean self = flag.startsWith("rewrapSelf");
                int p = Integer.parseInt(flag.substring(self ? 10 : 6, eq));
                String tok = row[5].split(",")[p].trim();
                int at = tok.indexOf('@');
                assertTrue(at > 0, row[1] + "." + row[2] + " " + flag + ": parameter " + p + " is not rebuilt by a helper");
                int n = Integer.parseInt(tok.substring(at + 1));
                Type now = Type.getArgumentTypes(row[4])[n];
                Type was = Type.getArgumentTypes(row[3])[p];
                String helper = flag.substring(eq + 1);
                Class<?> owner = owner(helper);
                String name = helper.substring(helper.lastIndexOf('.') + 1);
                java.lang.reflect.Method m = self ? owner.getMethod(name, Object.class, classOf(now), classOf(was))
                        : owner.getMethod(name, classOf(now), classOf(was));
                assertTrue(java.lang.reflect.Modifier.isStatic(m.getModifiers()), flag);
                assertEquals(now.getClassName(), m.getReturnType().getName(), flag);
                checked++;
            }
        }
        assertFalse(checked == 0, "no rewrap flags");
    }

    /** The class of a helper as the loader reads the row: a path is the whole name, else it is one of the 1.20.1 stage's. */
    private static Class<?> owner(String helper) throws ClassNotFoundException {
        String name = helper.substring(0, helper.lastIndexOf('.'));
        return Class.forName(name.contains("/") ? name.replace('/', '.') : "org.kylebeep.legacyconnector.v1_20_1.migrate." + name);
    }

    /** A helper is found by its full path as well as by its short name, and a wrong name of either kind is not. */
    @Test
    void aHelperIsFoundByPathOrShortNameAndAWrongOneIsNot() throws Exception {
        assertEquals("org.kylebeep.legacyconnector.v1_16_5.migrate.Misc1165", owner("org/kylebeep/legacyconnector/v1_16_5/migrate/Misc1165.withStrength").getName());
        assertEquals("org.kylebeep.legacyconnector.v1_20_1.migrate.MiscCompat", owner("MiscCompat.any").getName());
        assertThrows(ClassNotFoundException.class, () -> owner("org/kylebeep/legacyconnector/v1_16_5/migrate/NoSuchHelper.withStrength"));
        assertThrows(ClassNotFoundException.class, () -> owner("org/kylebeep/legacyconnector/v1_20_1/migrate/Misc1165.withStrength"), "the right class in the wrong place");
        assertThrows(ClassNotFoundException.class, () -> owner("Misc1165.withStrength"), "a short name is one of the 1.20.1 stage's");
    }

    /** Every {@code answer<p>=} flag: the helper exists as {@code static (OldType read, OldType answer) -> void}. */
    @Test
    void eachAnswerHelperTakesTheReadValueAndTheAnswer() throws Exception {
        int checked = 0;
        for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mixin-targets.tsv"))) {
            if (!l.startsWith("M\t")) continue;
            String[] row = l.split("\t", -1);
            if (row.length < 8 || row[7].isBlank()) continue;
            for (String flag : row[7].split(",")) {
                if (!flag.startsWith("answer")) continue;
                int eq = flag.indexOf('=');
                int p = Integer.parseInt(flag.substring(6, eq));
                assertTrue(row[5].split(",")[p].trim().indexOf('@') > 0, row[1] + "." + row[2] + " " + flag + ": parameter " + p + " is not rebuilt by a helper");
                Type was = Type.getArgumentTypes(row[3])[p];
                String helper = flag.substring(eq + 1);
                Class<?> owner = owner(helper);
                java.lang.reflect.Method m = owner.getMethod(helper.substring(helper.lastIndexOf('.') + 1), classOf(was), classOf(was));
                assertTrue(java.lang.reflect.Modifier.isStatic(m.getModifiers()), flag);
                assertEquals(void.class, m.getReturnType(), flag);
                checked++;
            }
        }
        assertFalse(checked == 0, "no answer flags");
    }

    @Test
    void aReplacedLootingLevelMovesTheDropRollOfThatDeathOnly() {
        var looting = org.kylebeep.legacyconnector.v1_20_1.migrate.DeathLooting1201.class;
        org.kylebeep.legacyconnector.v1_20_1.migrate.DeathLooting1201.begin(null, null);
        try {
            int read = org.kylebeep.legacyconnector.v1_20_1.migrate.DeathLooting1201.read();
            assertEquals(0, read, "no killer: no looting");
            org.kylebeep.legacyconnector.v1_20_1.migrate.DeathLooting1201.answer(read, 3);
            assertEquals(3, org.kylebeep.legacyconnector.v1_20_1.migrate.DeathLooting1201.read(), "a later handler reads the replaced level");
            org.kylebeep.legacyconnector.v1_20_1.migrate.DeathLooting1201.answer(3, 5);
            assertEquals(5, org.kylebeep.legacyconnector.v1_20_1.migrate.DeathLooting1201.delta());
        } finally {
            org.kylebeep.legacyconnector.v1_20_1.migrate.DeathLooting1201.end();
        }
        assertEquals(0, org.kylebeep.legacyconnector.v1_20_1.migrate.DeathLooting1201.delta(), "the next death starts over");
        assertNotNull(looting);
    }

    @Test
    void aReplacedCameraPoseGoesBackIntoTheFrustumMatrix() throws ReflectiveOperationException {
        var renderThread = com.mojang.blaze3d.systems.RenderSystem.class.getDeclaredField("renderThread");
        renderThread.setAccessible(true);
        Object other = renderThread.get(null); // another test of the same JVM may have named its own thread
        renderThread.set(null, Thread.currentThread());
        try {
            cameraPoseThereAndBack();
        } finally {
            renderThread.set(null, other);
        }
    }

    private static void cameraPoseThereAndBack() {
        org.joml.Matrix4f frustum = new org.joml.Matrix4f().rotateY(0.5F);
        com.mojang.blaze3d.vertex.PoseStack read = org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetClientCompat.cameraPose(frustum);
        assertEquals(frustum, read.last().pose(), "the stack holds the camera pose");
        assertTrue(frustum == org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetClientCompat.withCameraPose(frustum, read), "unchanged: the same matrix");
        read.last().pose().rotateX(0.25F);
        org.joml.Matrix4f answer = org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetClientCompat.withCameraPose(frustum, read);
        assertEquals(new org.joml.Matrix4f().rotateY(0.5F).rotateX(0.25F), answer);
        assertEquals(new org.joml.Matrix4f().rotateY(0.5F), frustum, "the game's matrix is not changed in place");
    }

    @Test
    void aReplacedChannelOrPartialTickGoesBackIntoWhatCarriesIt() {
        int argb = 0x80C04020;
        assertEquals(argb, org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.withAlpha(argb,
                org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.colorAlpha(argb)), "unchanged");
        assertEquals(0x00C04020, org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.withAlpha(argb, 0F));
        assertEquals(0x80FF4020, org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.withRed(argb, 1F));
        assertEquals(0x80C08020, org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.withGreen(argb, 0.5F + 0.5F / 255));
        assertEquals(0x80C040FF, org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetCompat.withBlue(argb, 2F), "clamped");
        net.minecraft.client.DeltaTracker frame = new net.minecraft.client.DeltaTracker() {
            @Override
            public float getGameTimeDeltaTicks() {
                return 0.3F;
            }

            @Override
            public float getGameTimeDeltaPartialTick(boolean runsNormally) {
                return runsNormally ? 0.7F : 0.25F;
            }

            @Override
            public float getRealtimeDeltaTicks() {
                return 0.4F;
            }
        };
        assertTrue(frame == org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetClientCompat.withPartialTick(frame, 0.25F), "unchanged: the same tracker");
        net.minecraft.client.DeltaTracker slow = org.kylebeep.legacyconnector.v1_20_1.migrate.MixinTargetClientCompat.withPartialTick(frame, 0.5F);
        assertEquals(0.5F, slow.getGameTimeDeltaPartialTick(true));
        assertEquals(0.5F, slow.getGameTimeDeltaPartialTick(false));
        assertEquals(0.3F, slow.getGameTimeDeltaTicks(), "the frame's tick delta stays");
        assertEquals(0.4F, slow.getRealtimeDeltaTicks());
    }

    private static Class<?> classOf(Type t) throws ClassNotFoundException {
        return switch (t.getSort()) {
            case Type.INT -> int.class;
            case Type.FLOAT -> float.class;
            case Type.LONG -> long.class;
            case Type.DOUBLE -> double.class;
            case Type.BOOLEAN -> boolean.class;
            case Type.BYTE -> byte.class;
            case Type.SHORT -> short.class;
            case Type.CHAR -> char.class;
            default -> Class.forName(RENAMED.getOrDefault(t.getInternalName(), t.getInternalName()).replace('/', '.'), false,
                    ExpressionMixinTargets1201Test.class.getClassLoader());
        };
    }

    /** The class renames of mc-classes.tsv: a row names the 1.20.1 type ({@code Enchantment}), the translated handler holds the layer's ({@code LegacyEnchantment}). */
    private static final java.util.Map<String, String> RENAMED = renamed();

    private static java.util.Map<String, String> renamed() {
        java.util.Map<String, String> out = new java.util.HashMap<>();
        try {
            for (String l : Files.readAllLines(Path.of("loader/src/main/resources/legacyconnector/forward/1.20.1/mc-classes.tsv"))) {
                if (l.isBlank() || l.startsWith("#")) continue;
                String[] c = l.split("	");
                if (c.length >= 2 && !c[1].isBlank()) out.put(c[0].trim(), c[1].trim());
            }
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        return out;
    }

    private static MethodNode method(String owner, String name, String desc) throws Exception {
        ClassNode node = new ClassNode();
        try (InputStream in = ExpressionMixinTargets1201Test.class.getClassLoader().getResourceAsStream(owner + ".class")) {
            assertNotNull(in, owner);
            new ClassReader(in).accept(node, 0);
        }
        List<MethodNode> found = new ArrayList<>();
        for (MethodNode m : node.methods) if (m.name.equals(name) && m.desc.equals(desc)) found.add(m);
        assertEquals(1, found.size(), owner + "." + name + desc);
        return found.get(0);
    }
}
