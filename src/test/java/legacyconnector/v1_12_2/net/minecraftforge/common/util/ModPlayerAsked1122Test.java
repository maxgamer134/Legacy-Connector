package legacyconnector.v1_12_2.net.minecraftforge.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.authlib.GameProfile;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import legacyconnector.v1_12_2.net.minecraft.init.MobEffects;
import legacyconnector.v1_12_2.net.minecraft.potion.PotionEffect;
import legacyconnector.v1_12_2.net.minecraft.world.WorldServer;
import net.minecraft.core.BlockPos;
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
import testmod1122.Machine1122;

/** A machine's player of a mod's own class is asked what the game asks of a player: 1.12.2 called these methods on that very object. */
class ModPlayerAsked1122Test {
    private static final BlockPos CHEST = new BlockPos(1, 70, 1), TABLE = new BlockPos(2, 70, 1), SIGN = new BlockPos(3, 70, 1), COMMANDS = new BlockPos(4, 70, 1);
    private final GameProfile profile = new GameProfile(new UUID(7, 9), "Operator");
    private BlocksLevel level;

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
        Allocated.set(modern, net.minecraft.world.entity.LivingEntity.class, "attributes",
                new net.minecraft.world.entity.ai.attributes.AttributeMap(net.minecraft.world.entity.player.Player.createAttributes().build()));
        var inventory = new net.minecraft.world.entity.player.Inventory(modern);
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "inventory", inventory);
        var own = new net.minecraft.world.inventory.InventoryMenu(inventory, true, modern);
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "inventoryMenu", own);
        modern.containerMenu = own;
        // the connection of every fake player, which sends nothing
        modern.connection = (net.minecraft.server.network.ServerGamePacketListenerImpl) Allocated.of(
                Class.forName("net.neoforged.neoforge.common.util.FakePlayer$FakePlayerNetHandler"));
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "abilities", new net.minecraft.world.entity.player.Abilities());
        Allocated.set(modern, net.minecraft.world.entity.player.Player.class, "foodData", new net.minecraft.world.food.FoodData());
        Allocated.set(modern, net.minecraft.server.level.ServerPlayer.class, "server", level.getServer());
        var mode = Allocated.of(net.minecraft.server.level.ServerPlayerGameMode.class);
        Allocated.set(mode, net.minecraft.server.level.ServerPlayerGameMode.class, "gameModeForPlayer", net.minecraft.world.level.GameType.SURVIVAL);
        Allocated.set(modern, net.minecraft.server.level.ServerPlayer.class, "gameMode", mode);
        // an open chest tells of its lid and looks again a moment later
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "blockEvents", new it.unimi.dsi.fastutil.objects.ObjectLinkedOpenHashSet<>());
        Allocated.set(level, net.minecraft.server.level.ServerLevel.class, "blockTicks", new net.minecraft.world.ticks.LevelTicks<net.minecraft.world.level.block.Block>(
                chunk -> true, () -> net.minecraft.util.profiling.InactiveProfiler.INSTANCE));
        players().put(level, new HashMap<>(Map.of(profile, modern)));
        java.util.function.BiFunction<net.minecraft.server.level.ServerLevel, GameProfile, net.neoforged.neoforge.common.util.FakePlayer> made = (l, p) -> modern;
        before = placing(made);
    }

    @AfterEach
    void forget() throws Exception {
        players().remove(level);
        placing(before);
    }

    private Machine1122.Operator operator() {
        return new Machine1122.Operator((WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level), profile);
    }

    private static net.minecraft.server.level.ServerPlayer modern(FakePlayer player) {
        return (net.minecraft.server.level.ServerPlayer) player.mcc$entity;
    }

    @Test
    void theGamesChestAndCraftingTable() {
        var mods = operator();
        var chest = (ChestBlockEntity) level.getBlockEntity(CHEST);
        PlayerCalls.Asked.clicking(CHEST, () -> modern(mods).openMenu(chest));
        assertEquals(List.of("chest 27"), mods.asked);
        mods.asked.clear();
        PlayerCalls.Asked.clicking(TABLE, () -> modern(mods).openMenu(new SimpleMenuProvider((id, inv, p) -> null, net.minecraft.network.chat.Component.empty())));
        assertEquals(List.of("window minecraft:crafting_table"), mods.asked);
    }

    /** The mod's override calls its super: that opens what the game's player opens, and the override is not asked again. */
    @Test
    void anOverrideThatPassesItOnIsAskedOnce() {
        var mods = operator();
        mods.passesOn = true;
        var chest = (ChestBlockEntity) level.getBlockEntity(CHEST);
        PlayerCalls.Asked.clicking(CHEST, () -> modern(mods).openMenu(chest));
        assertEquals(List.of("chest 27"), mods.asked);
        assertEquals(63, ((net.minecraft.world.inventory.ChestMenu) modern(mods).containerMenu).slots.size());
        mods.asked.clear();
        modern(mods).openTextEdit((SignBlockEntity) level.getBlockEntity(SIGN), true);
        assertEquals(List.of("sign"), mods.asked);
    }

    @Test
    void signsAndCommandBlocks() {
        var mods = operator();
        modern(mods).openTextEdit((SignBlockEntity) level.getBlockEntity(SIGN), true);
        modern(mods).openCommandBlock((CommandBlockEntity) level.getBlockEntity(COMMANDS));
        var horse = new net.minecraft.world.entity.animal.horse.Horse(net.minecraft.world.entity.EntityType.HORSE, level);
        modern(mods).openHorseInventory(horse, horse.getInventory());
        assertEquals(List.of("sign", "command block", "horse 2"), mods.asked);
        mods.asked.clear();
        assertFalse(modern(mods).canUseGameMasterBlocks());
        modern(mods).getAbilities().instabuild = true;
        assertFalse(modern(mods).canUseGameMasterBlocks());
        mods.commands = true;
        assertTrue(modern(mods).canUseGameMasterBlocks());
        assertEquals(List.of("may 2", "may 2"), mods.asked, "creative mode comes first");
    }

    @Test
    void aSpectatorByTheModsWord() {
        var mods = operator();
        assertFalse(modern(mods).isSpectator());
        mods.spectates = true;
        assertTrue(modern(mods).isSpectator());
    }

    @Test
    void aClassWithoutOverridesOpensTheChest() {
        var plain = new Machine1122.Plain((WorldServer) org.kylebeep.legacyconnector.v1_12_2.bridge.WorldBridge1122.wrap(level), profile);
        assertTrue(modern(plain).openMenu((ChestBlockEntity) level.getBlockEntity(CHEST)).isPresent());
        assertEquals(63, ((net.minecraft.world.inventory.ChestMenu) modern(plain).containerMenu).slots.size());
    }

    /** EntityLivingBase.addPotionEffect asked isPotionApplicable first. */
    @Test
    void anEffectTheModRefuses() {
        var mods = operator();
        mods.takesPotions = false;
        mods.addPotionEffect(new PotionEffect(MobEffects.SPEED, 200, 0));
        assertEquals(List.of("potion"), mods.asked);
        assertTrue(modern(mods).getActiveEffects().isEmpty());
    }

    /** setDead: the mod's player is dead for whoever asks, though nothing took it out of a world. */
    @Test
    void aPlayerTheModEnded() throws Exception {
        var mods = operator();
        mods.setDead();
        assertTrue(legacyconnector.v1_12_2.net.minecraft.entity.Entity.mcc$get$isDead(mods));
        assertFalse(mods.isEntityAlive());

        // Forge's own list gives another one for that profile
        assertSame(modern(mods), LegacyFakePlayers.get(level, profile));
        Allocated.set(modern(mods), net.minecraft.world.entity.Entity.class, "removalReason", net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
        var next = Allocated.of(LegacyFakePlayers.Own.class);
        var placing = LegacyFakePlayers.class.getDeclaredField("placing");
        placing.setAccessible(true);
        Object before = placing.get(null);
        java.util.function.BiFunction<net.minecraft.server.level.ServerLevel, GameProfile, net.neoforged.neoforge.common.util.FakePlayer> made = (l, p) -> next;
        placing.set(null, made);
        try {
            assertSame(next, LegacyFakePlayers.get(level, profile));
            assertSame(next, LegacyFakePlayers.get(level, profile));
        } finally {
            placing.set(null, before);
        }
    }
}
