package legacyconnector.v1_7_10.net.minecraftforge.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_7_10.net.minecraft.potion.Potion;
import legacyconnector.v1_7_10.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_7_10.net.minecraft.world.World;
import legacyconnector.v1_7_10.net.minecraft.world.WorldServer;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.entity.CommandBlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.LegacyFakePlayers;
import org.kylebeep.legacyconnector.core.PlayerCalls;
import testmod1710.Machine1710;

/** A machine's player of a mod's own class is asked what the game asks of a player: 1.7.10 called these methods on that very object. */
class ModPlayerAsked1710Test {
    private static final BlockPos CHEST = new BlockPos(1, 70, 1), TABLE = new BlockPos(2, 70, 1), SIGN = new BlockPos(3, 70, 1), COMMANDS = new BlockPos(4, 70, 1);
    private final GameProfile profile = new GameProfile(new UUID(7, 11), "Operator");
    private BlocksLevel level;
    private Machine1710.Operator mods;

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> players() throws ReflectiveOperationException {
        var field = LegacyFakePlayers.class.getDeclaredField("PLAYERS");
        field.setAccessible(true);
        return (Map<Object, Object>) field.get(null);
    }

    /** The players made for {@code new FakePlayer}: a test has no server to make one in. */
    private static Object placing(Object now) throws ReflectiveOperationException {
        var field = LegacyFakePlayers.class.getDeclaredField("placing");
        field.setAccessible(true);
        Object before = field.get(null);
        field.set(null, now);
        return before;
    }

    private Object before;

    @BeforeEach
    void world() throws Exception {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        level = BlocksLevel.withTiles(new HashMap<>(Map.of(CHEST, Blocks.CHEST.defaultBlockState(), TABLE, Blocks.CRAFTING_TABLE.defaultBlockState(),
                SIGN, Blocks.OAK_SIGN.defaultBlockState(), COMMANDS, Blocks.COMMAND_BLOCK.defaultBlockState())), false).withWorldData();
        var modern = Allocated.of(LegacyFakePlayers.Own.class);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "level", level);
        Allocated.set(modern, net.minecraft.world.entity.Entity.class, "passengers", com.google.common.collect.ImmutableList.of());
        Allocated.set(modern, net.minecraft.world.entity.LivingEntity.class, "activeEffects", new HashMap<>());
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(modern));
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "abilities", new net.minecraft.world.entity.player.Abilities());
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "foodData", new net.minecraft.world.food.FoodData());
        Allocated.set(modern, ServerPlayer.class, "server", level.getServer());
        players().put(level, new HashMap<>(Map.of(profile, modern)));
        java.util.function.BiFunction<net.minecraft.server.level.ServerLevel, GameProfile, net.neoforged.neoforge.common.util.FakePlayer> made = (l, p) -> modern;
        before = placing(made);
        mods = new Machine1710.Operator((WorldServer) World.mcc$wrap(level), profile);
    }

    @AfterEach
    void forget() throws Exception {
        players().remove(level);
        placing(before);
    }

    private ServerPlayer modern() {
        return (ServerPlayer) mods.mcc$entity;
    }

    @Test
    void theGamesChestAndCraftingTable() {
        var chest = (ChestBlockEntity) level.getBlockEntity(CHEST);
        PlayerCalls.Asked.clicking(CHEST, () -> modern().openMenu(chest));
        PlayerCalls.Asked.clicking(TABLE, () -> modern().openMenu(new SimpleMenuProvider((id, inv, p) -> null, net.minecraft.network.chat.Component.empty())));
        assertEquals(List.of("chest 27", "workbench 2"), mods.asked);
    }

    /** 1.7.10 opened both through one method. */
    @Test
    void signsAndCommandBlocks() {
        modern().openTextEdit((SignBlockEntity) level.getBlockEntity(SIGN), true);
        assertTrue(modern().canUseGameMasterBlocks(), "the block asked nobody");
        modern().openCommandBlock((CommandBlockEntity) level.getBlockEntity(COMMANDS));
        assertEquals(List.of("edit TileEntitySign", "edit TileEntityCommandBlock"), mods.asked);
    }

    /** EntityLivingBase.addPotionEffect asked isPotionApplicable first. */
    @Test
    void anEffectTheModRefuses() {
        mods.addPotionEffect(new PotionEffect(Potion.moveSpeed.id, 200, 0));
        assertEquals(List.of("potion"), mods.asked);
        assertTrue(modern().getActiveEffects().isEmpty());
    }
}
