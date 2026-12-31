package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Calls old jars make that 1.21.1 answers in another way: the entity type with an alpha cut-off (1.15.2 to 1.16.5) and the reading of the options file (to 1.18.2). */
class AlphaRenderTypeRows1165Test implements Opcodes {
    private static final String TYPE = "net/minecraft/client/renderer/RenderType", DESC = "(Lnet/minecraft/resources/ResourceLocation;F)L" + TYPE + ";";

    /** The one call of a method that calls {@code owner.name desc}, after the migration of a jar of {@code version}. */
    private static String migrated(String version, int opcode, String owner, String name, String desc) {
        ClassNode types = cls("mod/OwnTypes", TYPE), user = cls("mod/User", "java/lang/Object");
        MethodNode m = new MethodNode(ACC_PUBLIC | ACC_STATIC, "use", "(Lnet/minecraft/client/Options;Lnet/minecraft/resources/ResourceLocation;)V", null, null);
        if (opcode == INVOKESTATIC) {
            m.visitVarInsn(ALOAD, 1);
            m.visitLdcInsn(0.5F);
        } else m.visitVarInsn(ALOAD, 0);
        m.visitMethodInsn(opcode, owner, name, desc, opcode == INVOKEINTERFACE);
        if (!desc.endsWith("V")) m.visitInsn(POP);
        m.visitInsn(RETURN);
        m.maxStack = 2;
        m.maxLocals = 2;
        user.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(types);
        h.add(user);
        Mc1201Migration.apply(user, h, Mc1201Tables.forSource(version));
        String found = null;
        for (var in : m.instructions) {
            if (!(in instanceof MethodInsnNode c)) continue;
            assertEquals(null, found, "one call");
            found = c.owner.substring(c.owner.lastIndexOf('/') + 1) + "." + c.name + c.desc;
        }
        return found;
    }

    private static ClassNode cls(String name, String sup) {
        ClassNode n = new ClassNode();
        n.version = V1_8;
        n.access = ACC_PUBLIC;
        n.name = name;
        n.superName = sup;
        return n;
    }

    @Test
    void theAlphaCutOffIsKept() {
        for (String version : new String[] {"1.15.2", "1.16.1", "1.16.5"}) {
            String name = version.equals("1.15.2") ? "entityAlpha" : "dragonExplosionAlpha";
            // a mod's collection of render types extends RenderType and calls it by its own name
            for (String owner : new String[] {TYPE, "mod/OwnTypes"}) {
                assertEquals("RenderTypes1165.dragonExplosionAlpha" + DESC, migrated(version, INVOKESTATIC, owner, name, DESC), version + " " + owner);
            }
        }
    }

    @Test
    void theOutlineKeepsItsCulling() {
        String desc = "(Lnet/minecraft/resources/ResourceLocation;Lnet/minecraft/client/renderer/RenderStateShard$CullStateShard;)L" + TYPE + ";";
        for (String version : new String[] {"1.16.1", "1.16.5"}) {
            for (String owner : new String[] {TYPE, "mod/OwnTypes"}) {
                assertEquals("RenderTypes1165.outline" + desc, migrated(version, INVOKESTATIC, owner, "outline", desc), version + " " + owner);
            }
        }
    }

    /** 1.18 dropped the entity filter of {@code noCollision}: each level type a mod calls it on reaches the helper (1.16 and 1.17). */
    @Test
    void theEntityFilterOfNoCollisionIsKept() {
        String world = "net/minecraft/world/level/", args = "Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/function/Predicate;)Z";
        for (String version : new String[] {"1.16.1", "1.16.5", "1.17.1"}) {
            for (String owner : new String[] {world + "Level", "net/minecraft/server/level/ServerLevel", "net/minecraft/client/multiplayer/ClientLevel",
                    world + "LevelReader", world + "LevelAccessor", world + "CollisionGetter", "net/minecraft/server/level/WorldGenRegion"}) {
                int opcode = owner.endsWith("Reader") || owner.endsWith("Accessor") || owner.endsWith("Getter") ? INVOKEINTERFACE : INVOKEVIRTUAL;
                assertEquals("Level1165.noCollision(L" + world + "CollisionGetter;" + args, migrated(version, opcode, owner, "noCollision", "(" + args),
                        version + " " + owner);
            }
        }
    }

    /** A mod's scattered piece saves what the game's own part of it saved: size and ground height (its super call was left out without a word). */
    @Test
    void aScatteredPieceSavesItsGroundHeight() {
        String piece = "net/minecraft/world/level/levelgen/structure/ScatteredFeaturePiece", tag = "Lnet/minecraft/nbt/CompoundTag;)V";
        for (String version : new String[] {"1.14.4", "1.15.2", "1.16.1", "1.16.5"}) {
            ClassNode mod = cls("mod/Piece", piece);
            MethodNode m = new MethodNode(ACC_PROTECTED, "saveMine", "(" + tag, null, null);
            m.visitVarInsn(ALOAD, 0);
            m.visitVarInsn(ALOAD, 1);
            m.visitMethodInsn(INVOKESPECIAL, piece, "addAdditionalSaveData", "(" + tag, false);
            m.visitInsn(RETURN);
            m.maxStack = 2;
            m.maxLocals = 2;
            mod.methods.add(m);
            Mc1201Hierarchy h = new Mc1201Hierarchy();
            h.add(mod);
            Mc1201Migration.apply(mod, h, Mc1201Tables.forSource(version));
            MethodInsnNode last = null;
            for (var in : m.instructions) if (in instanceof MethodInsnNode c && c.getOpcode() == INVOKESPECIAL) last = c;
            assertEquals(piece + ".addAdditionalSaveData(Lnet/minecraft/world/level/levelgen/structure/pieces/StructurePieceSerializationContext;" + tag,
                    last.owner + "." + last.name + last.desc, version);
        }
    }

    @Test
    void theOptionsFileIsReadAsOldGamesDid() {
        String options = "net/minecraft/client/Options";
        for (String version : new String[] {"1.13.2", "1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2"}) {
            assertEquals("OptionsFile.load(Lnet/minecraft/client/Options;)V", migrated(version, INVOKEVIRTUAL, options, "load", "()V"), version);
        }
        assertEquals("Options.load()V", migrated("1.19.2", INVOKEVIRTUAL, options, "load", "()V"), "1.19 limited the scale itself");
    }
}
