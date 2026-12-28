package org.kylebeep.legacyconnector.v1_20_1.migrate;

import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemPacket;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.fml.loading.FMLEnvironment;

/** The packets of a use click as mods build them themselves, in their older constructor forms. */
public final class UsePackets1201 {
    private UsePackets1201() {
    }

    /**
     * Up to 1.18.2 {@code (hand, hit)}. 1.19 added the number of the client's block prediction the packet belongs to. This one belongs to none (the mod
     * changes blocks itself, as the old client did), which the game writes as 0 (its own {@code ServerboundPlayerActionPacket} constructor without the number):
     * the server's answer then ends no prediction.
     */
    public static ServerboundUseItemOnPacket useItemOn(InteractionHand hand, BlockHitResult hit) {
        return new ServerboundUseItemOnPacket(hand, hit, 0);
    }

    /** Up to 1.18.2 {@code (hand)}. */
    public static ServerboundUseItemPacket useItem(InteractionHand hand) {
        return useItem(hand, 0);
    }

    /**
     * 1.19 to 1.20.1 {@code (hand, sequence)}. 1.21 added the rotation of the player, to which the server turns them before the item is used: the client's player
     * has it, as in {@code MultiPlayerGameMode.useItem}. Without a client's player (a mod that builds the packet on a server) it is 0.
     */
    public static ServerboundUseItemPacket useItem(InteractionHand hand, int sequence) {
        Player player = FMLEnvironment.getDist().isClient() ? OnClient.player() : null;
        return player == null ? new ServerboundUseItemPacket(hand, sequence, 0, 0) : new ServerboundUseItemPacket(hand, sequence, player.getYRot(), player.getXRot());
    }

    private static final class OnClient {
        static Player player() {
            Minecraft minecraft = Minecraft.getInstance();
            return minecraft == null ? null : minecraft.player;
        }
    }
}
