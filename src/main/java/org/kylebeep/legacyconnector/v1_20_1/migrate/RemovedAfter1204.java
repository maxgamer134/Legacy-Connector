package org.kylebeep.legacyconnector.v1_20_1.migrate;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import java.util.Optional;
import legacyconnector.v1_20_1.ForgeApiTail1201;
import legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.PlayPayloadContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.item.crafting.ShapedRecipePattern;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** What jars of 1.20.2 to 1.20.4 call that later releases changed (mc-calls rows of the changed- folders). */
public final class RemovedAfter1204 {
    private RemovedAfter1204() {}

    /** The type registries took a {@code Codec} until 1.20.5; a codec built from a record already is a map codec underneath. */
    public static <A> MapCodec<A> mapCodec(Codec<A> codec) {
        return codec instanceof MapCodec.MapCodecCodec<A> map ? map.codec() : codec.fieldOf("value");
    }

    /** NeoForge 20.x's sleeping time question, answered as Forge 1.20.1's is. */
    public static boolean onSleepingTimeCheck(Player player, Optional<BlockPos> sleepingLocation) {
        return ForgeApiTail1201.fireSleepingTimeCheck(player, sleepingLocation);
    }

    /** 1.20.2's shaped recipe took the size and ingredients that are the pattern since 1.20.3. */
    public static ShapedRecipePattern pattern(int width, int height, NonNullList<Ingredient> ingredients) {
        return new ShapedRecipePattern(width, height, ingredients, Optional.empty());
    }

    /** NeoForge 20.4 had the packet handler and the work handler on every payload context, not only the play one. */
    public static legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.IPacketHandler packetHandler(IPayloadContext context) {
        return new PlayPayloadContext(context).packetHandler();
    }

    public static legacyconnector.v1_20_4.net.neoforged.neoforge.network.handling.ISynchronizedWorkHandler workHandler(IPayloadContext context) {
        return new PlayPayloadContext(context).workHandler();
    }
}
