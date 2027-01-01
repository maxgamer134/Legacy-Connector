package org.kylebeep.legacyconnector.mixin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.Type;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.FieldInsnNode;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.TypeInsnNode;

/** The places the mixins of the old rules of a hit, a mob's type, a bird's drag and a parry name are there once, with the meaning the mixin gives them. */
class OldRuleMixinTargets1201Test {
    private static ClassNode game(String name) throws IOException {
        try (var in = OldRuleMixinTargets1201Test.class.getClassLoader().getResourceAsStream(name + ".class")) {
            ClassNode node = new ClassNode();
            new ClassReader(in).accept(node, ClassReader.SKIP_DEBUG);
            return node;
        }
    }

    /** How often the method's code has an instruction of this text ({@code name + desc} of a call, {@code name} of a field, a type test's class). */
    private static int count(String owner, String method, String wanted) throws IOException {
        int found = 0;
        for (var m : game("net/minecraft/world/" + (owner.startsWith("pathfinder/") ? "level/" : owner.startsWith("inventory/") || owner.startsWith("level/") ? "" : "entity/") + owner).methods) {
            if (!m.name.equals(method)) continue;
            for (AbstractInsnNode i : m.instructions) {
                String text = i instanceof MethodInsnNode c ? c.name + c.desc : i instanceof FieldInsnNode f ? f.name
                        : i instanceof TypeInsnNode t && t.getOpcode() == org.objectweb.asm.Opcodes.INSTANCEOF ? Type.getObjectType(t.desc).getClassName() : "";
                if (text.equals(wanted)) found++;
            }
        }
        return found;
    }

    private static final String IS = "is(Lnet/minecraft/tags/TagKey;)Z";

    @Test
    void aHitPushesInOnePlace() throws IOException {
        assertEquals(1, count("LivingEntity", "hurt", "knockback(DDD)V"));
        assertEquals(1, count("LivingEntity", "hurt", "indicateDamage(DD)V"));
        assertEquals(1, count("LivingEntity", "hurt", "NO_KNOCKBACK"));
    }

    @Test
    void aMenuAsksItsDistanceOnce() throws IOException {
        assertEquals(1, count("inventory/AbstractContainerMenu", "lambda$stillValid$0", "canInteractWithBlock(Lnet/minecraft/core/BlockPos;D)Z"));
    }

    /** On land and in the air. */
    @Test
    void theWayThroughABlockAsksItsShapeTwice() throws IOException {
        assertEquals(2, count("level/block/state/BlockBehaviour", "isPathfindable",
                "isCollisionShapeFullBlock(Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;)Z"));
    }

    @Test
    void theTypeTagsAreAskedOnce() throws IOException {
        assertEquals(1, count("boss/wither/WitherBoss", "lambda$static$0", "WITHER_FRIENDS"));
        assertEquals(1, count("boss/wither/WitherBoss", "lambda$static$0", IS));
        assertEquals(1, count("boss/wither/WitherBoss", "hurt", "WITHER_FRIENDS"));
        assertEquals(1, count("animal/Pufferfish", "lambda$static$0", "NOT_SCARY_FOR_PUFFERFISH"));
        assertEquals(1, count("animal/Pufferfish", "lambda$static$0", IS));
        assertEquals(1, count("monster/AbstractIllager", "isAlliedTo", "ILLAGER_FRIENDS"));
        assertEquals(1, count("monster/AbstractIllager", "isAlliedTo", IS));
    }

    @Test
    void aBirdsDragIsTheFirstOfTwoTests() throws IOException {
        assertEquals(2, count("LivingEntity", "travel", "net.minecraft.world.entity.animal.FlyingAnimal"));
        assertEquals(1, count("LivingEntity", "isBlocking", "canPerformAction(Lnet/neoforged/neoforge/common/ItemAbility;)Z"));
    }

    @Test
    void eyesSeatsAndSizesAreFilledInWhereTheyAreRead() throws IOException {
        String size = "getDimensions(Lnet/minecraft/world/entity/Pose;)Lnet/minecraft/world/entity/EntityDimensions;";
        String event = "(Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/entity/Pose;Lnet/minecraft/world/entity/EntityDimensions;)Lnet/neoforged/neoforge/event/entity/EntityEvent$Size;";
        assertEquals(1, count("Entity", "<init>", "getEntitySizeForge" + event));
        assertEquals(1, count("Entity", "refreshDimensions", size));
        assertEquals(1, count("Entity", "fixupDimensions", size));
        assertEquals(1, count("Entity", "getEyeHeight", size));
        String vec = "Lnet/minecraft/world/phys/Vec3;", entity = "Lnet/minecraft/world/entity/Entity;";
        assertEquals(1, count("Entity", "getPassengerAttachmentPoint", "getDefaultPassengerAttachmentPoint(" + entity + entity + "Lnet/minecraft/world/entity/EntityAttachments;)" + vec));
        assertEquals(1, count("Entity", "positionRider", "getVehicleAttachmentPoint(" + entity + ")" + vec));
        // the classes with an answer of their own that the two shared mixins name
        for (String c : new String[] {"vehicle/Boat", "vehicle/AbstractMinecart", "animal/horse/Llama", "animal/camel/Camel", "monster/Slime", "monster/Strider"}) {
            assertEquals(1, game("net/minecraft/world/entity/" + c).methods.stream().filter(m -> m.name.equals("getPassengerAttachmentPoint")).count(), c);
        }
        for (String c : new String[] {"animal/Chicken", "animal/Cow", "animal/Fox", "animal/Panda", "animal/Turtle", "animal/horse/AbstractChestedHorse", "animal/horse/Horse", "animal/horse/Llama",
                "animal/horse/SkeletonHorse", "animal/horse/ZombieHorse", "monster/Phantom", "monster/Slime", "monster/Zombie", "monster/ZombifiedPiglin", "monster/piglin/Piglin"}) {
            assertEquals(1, game("net/minecraft/world/entity/" + c).methods.stream().filter(m -> m.name.equals("getDefaultDimensions")).count(), c);
        }
    }

    @Test
    void whatClimbsAsksTheStepHeightWhereForgeAskedIt() throws IOException {
        String step = "maxUpStep()F";
        assertTrue(count("Entity", "collide", step) > 0);
        assertEquals(1, count("ai/control/MoveControl", "tick", step));
        assertEquals(1, count("pathfinder/WalkNodeEvaluator", "getNeighbors", step));
        assertEquals(1, count("pathfinder/WalkNodeEvaluator", "getMobJumpHeight", step));
        assertEquals(1, count("pathfinder/AmphibiousNodeEvaluator", "getNeighbors", step));
    }

    @Test
    void aDamagePredicateTestsItsTagsInOnePlace() throws IOException {
        int found = 0;
        for (var m : game("net/minecraft/advancements/critereon/DamageSourcePredicate").methods) {
            if (!m.name.equals("matches") || !m.desc.startsWith("(Lnet/minecraft/server/level/ServerLevel;")) continue;
            for (AbstractInsnNode i : m.instructions) if (i instanceof MethodInsnNode c && (c.name + c.desc).equals("matches(Lnet/minecraft/core/Holder;)Z")) found++;
        }
        assertEquals(1, found);
    }
}
