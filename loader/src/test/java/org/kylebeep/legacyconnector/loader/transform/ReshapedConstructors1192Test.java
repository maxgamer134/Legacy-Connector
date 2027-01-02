package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;

/** Constructor and super calls 1.21.1 reshaped: each rewritten-in-place row must produce the arguments of the new shape. */
class ReshapedConstructors1192Test {
    private static void rewrites(String version, String owner, String name, String desc, String suffix) {
        var rule = Mc1201Tables.forSource(version).calls.get(owner + "." + name + desc + suffix);
        assertNotNull(rule, owner + "." + name + desc + suffix);
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "use", "()V", null, null);
        m.maxLocals = 1;
        m.maxStack = 12;
        MethodInsnNode call = new MethodInsnNode(Opcodes.INVOKESPECIAL, owner, name, desc, false);
        m.instructions.add(call);
        Mc1201Migration.rewriteInPlace(m, call, rule);
        assertEquals(rule.helperDesc(), call.desc);
        assertEquals(Type.getArgumentTypes(desc).length, java.util.stream.Stream.of(m.instructions.toArray())
                .filter(i -> i.getOpcode() >= Opcodes.ISTORE && i.getOpcode() <= Opcodes.ASTORE).count(), "every old argument is put away");
    }

    @Test
    void packsPlacementsBoatsAndDimensions() {
        String pack = "net/minecraft/server/packs/repository/Pack";
        String packOld = "(Ljava/lang/String;Lnet/minecraft/network/chat/Component;ZLjava/util/function/Supplier;"
                + "Lnet/minecraft/server/packs/metadata/pack/PackMetadataSection;Lnet/minecraft/server/packs/PackType;"
                + "Lnet/minecraft/server/packs/repository/Pack$Position;Lnet/minecraft/server/packs/repository/PackSource;)V";
        String spread = "net/minecraft/world/level/levelgen/structure/placement/RandomSpreadStructurePlacement";
        String spreadOld = "(IILnet/minecraft/world/level/levelgen/structure/placement/RandomSpreadType;ILnet/minecraft/core/Vec3i;)V";
        for (String version : new String[] {"1.18.2", "1.19.2"}) {
            for (String suffix : new String[] {"", "@special"}) {
                rewrites(version, pack, "<init>", packOld, suffix);
                rewrites(version, spread, "<init>", spreadOld, suffix);
            }
            rewrites(version, "net/minecraft/client/model/BoatModel", "<init>", "(Lnet/minecraft/client/model/geom/ModelPart;Z)V", "@special");
            rewrites(version, "net/minecraft/world/level/dimension/LevelStem", "<init>",
                    "(Lnet/minecraft/core/Holder;Lnet/minecraft/world/level/chunk/ChunkGenerator;Z)V", "");
            rewrites(version, "net/minecraft/network/protocol/game/ClientboundAddEntityPacket", "<init>",
                    "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/EntityType;ILnet/minecraft/core/BlockPos;)V", "");
            rewrites(version, "net/minecraft/world/level/block/DispenserBlock", "dispenseFrom",
                    "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/core/BlockPos;)V", "@special");
        }
    }

    @Test
    void goneStartUpChecksAndMovedMembersHaveHelpers() {
        var calls = Mc1201Tables.forSource("1.19.2").calls;
        for (String key : new String[] {"net/minecraft/data/worldgen/Pools.forceBootstrap()V", "net/minecraft/core/Registry.checkRegistry(Lnet/minecraft/core/Registry;)V",
                "net/minecraft/world/effect/MobEffectInstance.$set$noCounter(Z)V",
                "net/minecraft/client/player/LocalPlayer.canInteractWith(Lnet/minecraft/world/entity/Entity;D)Z"}) {
            assertNotNull(calls.get(key), key);
        }
    }
}
