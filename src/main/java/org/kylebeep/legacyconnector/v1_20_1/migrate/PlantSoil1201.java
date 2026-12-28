package org.kylebeep.legacyconnector.v1_20_1.migrate;

import legacyconnector.v1_20_1.net.minecraftforge.common.IPlantable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.util.TriState;
import org.kylebeep.legacyconnector.mixinplugin.LegacyHookTargets;

/**
 * Up to 1.20.1 Forge patched {@code canSustainPlant(state, level, pos, facing, plantable)} into {@code Block}, and a mod's mixin there let a plant stand on a
 * block of its choice. NeoForge's method of that name is inherited from an interface and answers yes, no or "as the plant says". {@code Block} has the old one
 * back ({@code BlockSoilLegacy1201Mixin}); when a translated mixin hooks it, NeoForge's question to a block without an answer
 * of its own goes through it ({@code BlockStateSoilLegacy1201Mixin}). Only an answer the hook gave or changed
 * counts: otherwise the plant decides, as in 1.21.1.
 */
public final class PlantSoil1201 {
    private PlantSoil1201() {}

    /** The put-back method of one block, with every hook on it. */
    public interface Old {
        boolean canSustainPlant(BlockState state, BlockGetter level, BlockPos pos, Direction facing, IPlantable plantable);

        /** {@code Block}'s own method of the above, with every hook on it, for a block that overrides it: what the override's {@code super} call runs. */
        default boolean legacyconnector$blockSoil(BlockState state, BlockGetter level, BlockPos pos, Direction facing, IPlantable plantable) {
            return body(state, level, pos, facing, plantable);
        }
    }

    /** 0 not asked yet, 1 nobody hooks the method, 2 a translated mixin does. */
    private static byte path;

    /** Whether a translated mixin hooks the put-back; decided once, when the first plant asks. */
    public static boolean hooked() {
        byte p = path;
        if (p == 0) path = p = LegacyHookTargets.hooked("net/minecraft/world/level/block/Block", "canSustainPlant",
                "(Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction;"
                        + "Llegacyconnector/v1_20_1/net/minecraftforge/common/IPlantable;)Z") ? (byte) 2 : (byte) 1;
        return p == 2;
    }

    /** {@code super.canSustainPlant(...)} of a mod's block below Minecraft's {@code Block}: the hooks see that block too, as they did in Forge. */
    public static boolean superCall(Object block, BlockState state, BlockGetter level, BlockPos pos, Direction facing, IPlantable plantable) {
        return hooked() && block instanceof Old old ? old.legacyconnector$blockSoil(state, level, pos, facing, plantable) : body(state, level, pos, facing, plantable);
    }

    /** What the put-back's own body answered while a question goes through it. */
    private static final class Question {
        boolean reached;
        boolean answer;
    }

    /** Per thread: world generation asks from its workers. */
    private static final ThreadLocal<Question> ASKED = new ThreadLocal<>();

    /** NeoForge's question, asked of the old method. */
    public static TriState ask(Old old, BlockState state, BlockGetter level, BlockPos pos, Direction facing, BlockState plant) {
        Question outer = ASKED.get(); // a hook may ask about another block itself
        Question question = new Question();
        ASKED.set(question);
        try {
            boolean answer = old.canSustainPlant(state, level, pos, facing, MiddleCompat.plantable(plant));
            return question.reached && question.answer == answer ? TriState.DEFAULT : MiddleCompat.triState(answer);
        } finally {
            if (outer == null) ASKED.remove();
            else ASKED.set(outer);
        }
    }

    /** The body of the put-back: Forge's rules by plant type. */
    public static boolean body(BlockState state, BlockGetter level, BlockPos pos, Direction facing, IPlantable plantable) {
        boolean answer = MiddleCompat.defaultCanSustainPlant(state, level, pos, facing, plantable);
        Question question = ASKED.get();
        if (question != null) {
            question.reached = true;
            question.answer = answer;
        }
        return answer;
    }
}
