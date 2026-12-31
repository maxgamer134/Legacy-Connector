package org.kylebeep.legacyconnector.loader.transform;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/** Level, player and entity members of 1.14 and 1.15 that later versions reshaped (batch 22): each call of the old shape finds its row, also through a subclass. */
class WorldMembers1152Test {
    private static final String MC = "net/minecraft/";
    private static final String LEVEL = MC + "world/level/Level", BLOCKS = MC + "world/level/block/", PLAYER = MC + "world/entity/player/Player";
    private static final String POS = "Lnet/minecraft/core/BlockPos;", STATE = "Lnet/minecraft/world/level/block/state/BlockState;";
    private static final String DIM = "Lorg/kylebeep/legacyconnector/v1_15_2/migrate/LegacyDimensionType1152;";
    private static final List<String> OLD = List.of("1.14.4", "1.15.2");

    private static ClassNode node(String superName) {
        ClassNode node = new ClassNode();
        node.version = Opcodes.V1_8;
        node.access = Opcodes.ACC_PUBLIC;
        node.name = "mod/Own";
        node.superName = superName;
        return node;
    }

    private static List<String> migrated(String source, ClassNode node, MethodNode m) {
        m.maxStack = 12;
        m.maxLocals = 12;
        node.methods.add(m);
        Mc1201Hierarchy h = new Mc1201Hierarchy();
        h.add(node);
        Mc1201Migration.apply(node, h, Mc1201Tables.forSource(source));
        return Arrays.stream(m.instructions.toArray()).filter(i -> i instanceof MethodInsnNode)
                .map(i -> ((MethodInsnNode) i).owner.replaceAll(".*/", "") + "." + ((MethodInsnNode) i).name).toList();
    }

    private static List<String> call(String source, int opcode, String owner, String name, String desc) {
        MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "f", "()V", null, null);
        m.instructions.add(new MethodInsnNode(opcode, owner, name, desc, opcode == Opcodes.INVOKEINTERFACE));
        m.instructions.add(new InsnNode(Opcodes.RETURN));
        return migrated(source, node("java/lang/Object"), m);
    }

    private static void rows(List<String> sources, String to, int opcode, String owner, String name, String desc) {
        for (String source : sources) assertTrue(call(source, opcode, owner, name, desc).contains(to), source + " " + owner + "." + name + desc + " -> " + call(source, opcode, owner, name, desc));
    }

    @Test
    void levels() {
        String collisions = "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Ljava/util/Set;)Ljava/util/stream/Stream;";
        rows(OLD, "WorldMembers1152.sharedSpawnPos", Opcodes.INVOKEINTERFACE, MC + "world/level/LevelAccessor", "getSharedSpawnPos", "()" + POS);
        rows(OLD, "WorldMembers1152.entityCollisions", Opcodes.INVOKEVIRTUAL, LEVEL, "getEntityCollisions", collisions);
        rows(OLD, "WorldMembers1152.entityCollisions", Opcodes.INVOKEINTERFACE, MC + "world/level/LevelReader", "getEntityCollisions", collisions);
        rows(OLD, "WorldMembers1152.findNearestMapFeature", Opcodes.INVOKEVIRTUAL, MC + "server/level/ServerLevel", "findNearestMapFeature", "(Ljava/lang/String;" + POS + "IZ)" + POS);
        rows(OLD, "WorldMembers1152.setDayTime", Opcodes.INVOKEINTERFACE, MC + "world/level/storage/LevelData", "setDayTime", "(J)V");
        rows(List.of("1.14.4", "1.15.2", "1.16.5"), "WorldMembers1152.topBlockState", Opcodes.INVOKEVIRTUAL, LEVEL, "getTopBlockState", "(" + POS + ")" + STATE);
        rows(List.of("1.14.4", "1.15.2", "1.16.5"), "WorldMembers1152.onPlantGrow", Opcodes.INVOKEVIRTUAL, BLOCKS + "state/BlockState", "onPlantGrow",
                "(Lnet/minecraft/world/level/LevelAccessor;" + POS + POS + ")V");
        rows(OLD, "WorldMembers1152.spawnMobsForChunkGeneration", Opcodes.INVOKESTATIC, MC + "world/level/NaturalSpawner", "spawnMobsForChunkGeneration",
                "(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/world/level/biome/Biome;IILjava/util/Random;)V");
        rows(OLD, "WorldMembers1152.dropResources", Opcodes.INVOKESTATIC, BLOCKS + "Block", "dropResources",
                "(" + STATE + "Lorg/kylebeep/legacyconnector/v1_19_2/migrate/LegacyLootContextBuilder1192;)V");
        rows(List.of("1.14.4"), "WorldMembers1152.chestContainer", Opcodes.INVOKESTATIC, BLOCKS + "ChestBlock", "getContainer",
                "(" + STATE + "Lnet/minecraft/world/level/Level;" + POS + "Z)Lnet/minecraft/world/Container;");
        rows(List.of("1.14.4"), "CollisionContext.isDescending", Opcodes.INVOKEINTERFACE, MC + "world/phys/shapes/CollisionContext", "isSneaking", "()Z");
    }

    @Test
    void entitiesAndPlayers() {
        for (String player : List.of(PLAYER, MC + "server/level/ServerPlayer")) {
            rows(OLD, "WorldMembers1152.setInLava", Opcodes.INVOKEVIRTUAL, player, "setInLava", "()V");
            rows(OLD, "WorldMembers1152.setRespawnPosition", Opcodes.INVOKEVIRTUAL, player, "setRespawnPosition", "(" + POS + "ZZ)V");
            rows(List.of("1.14.4"), "WorldMembers1152.setRespawnPosition", Opcodes.INVOKEVIRTUAL, player, "setRespawnPosition", "(" + POS + "Z)V");
            rows(List.of("1.14.4"), "WorldMembers1152.setSpawnPoint", Opcodes.INVOKEVIRTUAL, player, "setSpawnPoint", "(" + POS + "Z" + DIM + ")V");
            rows(OLD, player.replaceAll(".*/", "") + ".hasCorrectToolForDrops", Opcodes.INVOKEVIRTUAL, player, "canDestroy", "(" + STATE + ")Z");
        }
        rows(OLD, "WorldMembers1152.setSpawnPoint", Opcodes.INVOKEVIRTUAL, PLAYER, "setSpawnPoint", "(" + POS + "ZZ" + DIM + ")V");
        rows(OLD, "WorldMembers1152.attributes", Opcodes.INVOKEVIRTUAL, MC + "world/entity/ai/attributes/AttributeMap", "getAttributes", "()Ljava/util/Collection;");
        rows(OLD, "WorldMembers1152.spawn", Opcodes.INVOKEVIRTUAL, MC + "world/entity/EntityType", "spawn", "(Lnet/minecraft/world/level/Level;Lnet/minecraft/nbt/CompoundTag;"
                + "Lnet/minecraft/network/chat/Component;L" + PLAYER + ";" + POS + "Lnet/minecraft/world/entity/MobSpawnType;ZZ)Lnet/minecraft/world/entity/Entity;");
        rows(List.of("1.14.4"), "WorldMembers1152.shouldSetSpawn", Opcodes.INVOKEVIRTUAL, "net/neoforged/neoforge/event/entity/player/PlayerWakeUpEvent", "shouldSetSpawn", "()Z");
        List<String> all = List.of("1.14.4", "1.15.2", "1.16.5", "1.17.1", "1.18.2", "1.19.2", "1.20.1");
        String mob = "Lnet/minecraft/world/entity/Mob;";
        rows(all, "EventHooks.getMaxSpawnClusterSize", Opcodes.INVOKESTATIC, "net/neoforged/neoforge/event/EventHooks", "getMaxSpawnPackSize", "(" + mob + ")I");
        rows(all, "ItemStack.onAnimalArmorTick", Opcodes.INVOKEVIRTUAL, MC + "world/item/ItemStack", "onHorseArmorTick", "(Lnet/minecraft/world/level/Level;" + mob + ")V");
        rows(OLD, "WorldMembers1152.canEntityDespawn", Opcodes.INVOKESTATIC, "net/neoforged/neoforge/event/EventHooks", "canEntityDespawn",
                "(" + mob + ")Llegacyconnector/v1_20_1/net/minecraftforge/eventbus/api/Event$Result;");
    }

    @Test
    void textsPotionsAndPackets() {
        String text = "Lnet/minecraft/network/chat/Component;";
        String serializer = MC + "network/chat/Component$Serializer";
        rows(OLD, "Text1152.toJson", Opcodes.INVOKESTATIC, serializer, "toJson", "(" + text + ")Ljava/lang/String;");
        rows(OLD, "Text1152.toJsonTree", Opcodes.INVOKESTATIC, serializer, "toJsonTree", "(" + text + ")Lcom/google/gson/JsonElement;");
        rows(OLD, "WorldMembers1152.hoverValue", Opcodes.INVOKEVIRTUAL, MC + "network/chat/HoverEvent", "getValue", "()" + text);
        rows(OLD, "ClientMembers1152.message", Opcodes.INVOKEVIRTUAL, MC + "client/GuiMessage", "getMessage", "()" + text);
        rows(OLD, "Language.getOrDefault", Opcodes.INVOKEVIRTUAL, MC + "locale/Language", "getElement", "(Ljava/lang/String;)Ljava/lang/String;");
        String migrate = "org/kylebeep/legacyconnector/v1_20_1/migrate/";
        rows(OLD, "WorldMembers1152.addCustomEffects", Opcodes.INVOKESTATIC, migrate + "LegacyPotionUtils", "getCustomEffects", "(Lnet/minecraft/nbt/CompoundTag;Ljava/util/List;)V");
        rows(OLD, "Criteria1152.conditions", Opcodes.INVOKEVIRTUAL, migrate + "LegacyCriterionInstance", "serializeToJson", "()Lcom/google/gson/JsonElement;");
        rows(List.of("1.14.4", "1.15.2", "1.16.5", "1.17.1"), "ClientMembers1152.particleIcon", Opcodes.INVOKEVIRTUAL, MC + "client/renderer/ItemModelShaper", "getParticleIcon",
                "(Lnet/minecraft/world/item/ItemStack;)Lnet/minecraft/client/renderer/texture/TextureAtlasSprite;");
        String registry = MC + "core/MappedRegistry";
        for (String source : OLD) {
            MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "()L" + registry + ";", null, null);
            m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, registry));
            m.instructions.add(new InsnNode(Opcodes.DUP));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, registry, "<init>", "()V", false));
            m.instructions.add(new InsnNode(Opcodes.ARETURN));
            assertEquals(List.of("WorldMembers1152.newRegistry"), migrated(source, node("java/lang/Object"), m), source);
        }
        for (String source : List.of("1.14.4", "1.15.2", "1.16.5")) {
            String packet = MC + "network/protocol/game/ServerboundMovePlayerPacket";
            MethodNode m = new MethodNode(Opcodes.ACC_STATIC, "f", "()L" + packet + ";", null, null);
            m.instructions.add(new org.objectweb.asm.tree.TypeInsnNode(Opcodes.NEW, packet));
            m.instructions.add(new InsnNode(Opcodes.DUP));
            m.instructions.add(new InsnNode(Opcodes.ICONST_1));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, packet, "<init>", "(Z)V", false));
            m.instructions.add(new InsnNode(Opcodes.ARETURN));
            assertEquals(List.of("ClientMembers1152.onGround"), migrated(source, node("java/lang/Object"), m), source);
        }
    }

    /** A falling block's own onLand is called by the game, with its super call kept. */
    @Test
    void aFallingBlockThatLanded() {
        String old = "(Lnet/minecraft/world/level/Level;" + POS + STATE + STATE + ")V";
        String now = old.replace(")V", "Lnet/minecraft/world/entity/item/FallingBlockEntity;)V");
        for (String source : OLD) for (String parent : List.of("FallingBlock", "AnvilBlock")) {
            ClassNode node = node(BLOCKS + parent);
            MethodNode m = new MethodNode(Opcodes.ACC_PUBLIC, "onLand", old, null, null);
            for (int i = 0; i < 5; i++) m.instructions.add(new VarInsnNode(Opcodes.ALOAD, i));
            m.instructions.add(new MethodInsnNode(Opcodes.INVOKESPECIAL, BLOCKS + parent, "onLand", old, false));
            m.instructions.add(new InsnNode(Opcodes.RETURN));
            migrated(source, node, m);
            MethodInsnNode sup = null;
            for (var in : m.instructions) if (in instanceof MethodInsnNode call && call.name.equals("onLand")) sup = call;
            assertTrue(sup != null && sup.getOpcode() == Opcodes.INVOKESPECIAL && sup.desc.equals(now), source + " " + parent);
            assertTrue(node.methods.stream().anyMatch(x -> x.name.equals("onLand") && x.desc.equals(now)), source + " " + parent);
        }
    }
}
