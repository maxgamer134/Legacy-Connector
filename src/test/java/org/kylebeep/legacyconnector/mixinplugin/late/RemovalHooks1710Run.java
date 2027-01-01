package org.kylebeep.legacyconnector.mixinplugin.late;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.block.Block;
import legacyconnector.v1_7_10.net.minecraft.block.material.Material;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer;
import legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayerMP;
import legacyconnector.v1_7_10.net.minecraft.server.management.ItemInWorldManager;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayerGameMode;
import net.minecraft.world.level.GameType;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.data.TestComponents;
import org.kylebeep.legacyconnector.util.RegistryAsItWas;
import org.kylebeep.legacyconnector.v1_7_10.adapter.LegacyBlockAdapter;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesBreaking;
import org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge;
import org.kylebeep.legacyconnector.v1_7_10.bridge.HookAt;

/** Prints what happens, in order, when a player breaks a block. */
public final class RemovalHooks1710Run {
    private RemovalHooks1710Run() {}

    static final List<String> TOLD = new ArrayList<>();
    static World here;
    static boolean goes = true;

    public static class Hooks {
        public static void start(ItemInWorldManager manager, int x, int y, int z) {
            TOLD.add("start " + x + " " + y + " " + z + (manager.theWorld == here ? " here" : " elsewhere"));
        }

        public static void end(ItemInWorldManager manager, int x, int y, int z) {
            TOLD.add("end " + x + " " + y + " " + z + (manager.theWorld == here ? " here" : " elsewhere"));
        }

        public static void harvestStart() {
            TOLD.add("harvest starts");
        }

        public static void harvestEnd() {
            TOLD.add("harvest done");
        }
    }

    static class Parts extends Block {
        Parts() {
            super(Material.wood);
        }

        @Override
        public boolean removedByPlayer(World world, EntityPlayer player, int x, int y, int z, boolean willHarvest) {
            TOLD.add("removed");
            return goes;
        }

        @Override
        public void harvestBlock(World world, EntityPlayer player, int x, int y, int z, int meta) {
            TOLD.add("harvested");
        }
    }

    private static final BlockPos AT = new BlockPos(2, 70, 3);

    private static void broken(String what, AServerPlayer player, BlocksLevel level, GameType type) throws Exception {
        TOLD.clear();
        ServerPlayerGameMode mode = player.gameMode;
        Allocated.set(mode, ServerPlayerGameMode.class, "level", level);
        Allocated.set(mode, ServerPlayerGameMode.class, "player", player);
        Allocated.set(mode, ServerPlayerGameMode.class, "gameModeForPlayer", type);
        here = World.mcc$wrap(level);
        mode.destroyBlock(AT);
        System.out.println(what + ": " + String.join(", ", TOLD));
    }

    public static void main(String[] args) throws Exception {
        GameForTests.boot();
        GameForTests.living();
        TestComponents.bindLegacyMeta();
        var blocks = RegistryAsItWas.open(BuiltInRegistries.BLOCK);
        try {
            var state = LegacyBlockAdapter.create(new Parts()).block().defaultBlockState();
            var level = BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData().writable();
            var other = BlocksLevel.of(Map.of(AT, state)).withServer().withWorldData().writable();
            var player = AServerPlayer.of(level, GameType.SURVIVAL);
            broken("no hook", player, level, GameType.SURVIVAL);
            String at = "(Lnet/minecraft/server/management/ItemInWorldManager;III)V";
            HookAt.with(CoremodSitesBreaking.REMOVE_START, Hooks.class, "start", at, "", () -> HookAt.with(CoremodSitesBreaking.REMOVE_END, Hooks.class, "end", at, "",
                    () -> HookAt.with(CoremodSitesBreaking.HARVEST_START, Hooks.class, "harvestStart", "()V", "",
                            () -> HookAt.with(CoremodSitesBreaking.HARVEST_END, Hooks.class, "harvestEnd", "()V", "", () -> {
                                broken("survival", player, level, GameType.SURVIVAL);
                                goes = false;
                                broken("refused", player, level, GameType.SURVIVAL);
                                goes = true;
                                broken("creative", player, level, GameType.CREATIVE);
                                EntityPlayerMP.mcc$get$theItemInWorldManager((EntityPlayerMP) EntityBridge.wrap(player)).theWorld = World.mcc$wrap(other);
                                broken("other world", player, level, GameType.SURVIVAL);
                            }))));
        } finally {
            blocks.restore();
        }
    }
}
