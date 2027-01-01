package legacyconnector.v1_20_1;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Map;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.Capability;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ForgeCapabilities;
import legacyconnector.v1_20_1.net.minecraftforge.common.capabilities.ICapabilityProvider;
import legacyconnector.v1_20_1.net.minecraftforge.common.util.LazyOptional;
import legacyconnector.v1_20_1.net.minecraftforge.event.AttachCapabilitiesEvent;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.items.IItemHandler;
import net.neoforged.neoforge.items.ItemStackHandler;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.AServerPlayer;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The items a living entity shows by side, as Forge's LivingEntity and Player answered from 1.13.2 to 1.20.1. */
class EquipmentBySide1201Test {
    private static final Direction[] AROUND = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private Player player;
    private Zombie zombie;

    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        NeoForge.EVENT_BUS.start();
    }

    @BeforeEach
    void entities() throws ReflectiveOperationException {
        var level = BlocksLevel.of(Map.of());
        player = AServerPlayer.of(level, GameType.SURVIVAL);
        zombie = new Zombie(EntityType.ZOMBIE, level);
    }

    private static LazyOptional<IItemHandler> asked(LivingEntity of, Direction side) {
        return Caps1201.getCapability(of, ForgeCapabilities.ITEM_HANDLER, side);
    }

    private static IItemHandler from(LivingEntity of, Direction side) {
        return asked(of, side).resolve().orElseThrow();
    }

    private static Item in(IItemHandler handler, int slot) {
        return handler.getStackInSlot(slot).getItem();
    }

    @Test
    void aPlayerShowsMainSlotsAboveAndBelowAndWhatIsWornAround() {
        var inventory = player.getInventory();
        inventory.setItem(7, new ItemStack(Items.APPLE));
        inventory.setItem(36, new ItemStack(Items.IRON_BOOTS));
        inventory.setItem(38, new ItemStack(Items.ELYTRA));
        inventory.setItem(40, new ItemStack(Items.TORCH));
        for (var side : AROUND) {
            assertEquals(5, from(player, side).getSlots(), side + "");
            assertEquals(Items.IRON_BOOTS, in(from(player, side), 0));
            assertEquals(Items.ELYTRA, in(from(player, side), 2));
            assertEquals(Items.TORCH, in(from(player, side), 4));
        }
        for (var side : new Direction[] {Direction.UP, Direction.DOWN}) {
            assertEquals(36, from(player, side).getSlots(), side + "");
            assertEquals(Items.APPLE, in(from(player, side), 7));
        }
        assertEquals(41, from(player, null).getSlots());
        assertEquals(Items.ELYTRA, in(from(player, null), 38));
    }

    @Test
    void whatIsPutInBySideLandsInItsSlot() {
        assertTrue(from(player, Direction.EAST).insertItem(4, new ItemStack(Items.TORCH, 3), false).isEmpty());
        assertEquals(3, player.getInventory().getItem(40).getCount());
        assertTrue(from(player, Direction.NORTH).insertItem(2, new ItemStack(Items.IRON_CHESTPLATE), false).isEmpty());
        assertEquals(Items.IRON_CHESTPLATE, player.getInventory().getItem(38).getItem());
        assertEquals(1, from(player, Direction.NORTH).insertItem(3, new ItemStack(Items.DIAMOND), false).getCount(), "no helmet");
    }

    @Test
    void aMobShowsItsHandsAboveAndBelowAndItsArmourAround() {
        zombie.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.SHIELD));
        zombie.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        assertEquals(2, from(zombie, Direction.DOWN).getSlots());
        assertEquals(Items.SHIELD, in(from(zombie, Direction.UP), 1));
        for (var side : AROUND) {
            assertEquals(4, from(zombie, side).getSlots(), side + "");
            assertEquals(Items.IRON_HELMET, in(from(zombie, side), 3));
        }
        assertEquals(6, from(zombie, null).getSlots());
        assertEquals(Items.SHIELD, in(from(zombie, null), 1));
        assertEquals(Items.IRON_HELMET, in(from(zombie, null), 5));
    }

    /** A mod's own creature that answers some capabilities itself and passes the rest on. */
    @Test
    void theSuperCallOfAModsOwnCreatureIsAnsweredToo() {
        assertEquals(4, Caps1201.superGetCapability(zombie, ForgeCapabilities.ITEM_HANDLER, Direction.WEST).resolve().orElseThrow().getSlots());
        assertEquals(6, Caps1201.superGetCapability(zombie, ForgeCapabilities.ITEM_HANDLER).resolve().orElseThrow().getSlots());
        assertFalse(Caps1201.superGetCapability(zombie, ForgeCapabilities.ENERGY, Direction.WEST).isPresent());
    }

    @Test
    void oneHandleForAllSidesOfAKind() {
        for (LivingEntity living : new LivingEntity[] {player, zombie}) {
            for (var side : AROUND) assertSame(asked(living, Direction.NORTH), asked(living, side), side + "");
            assertSame(asked(living, Direction.UP), asked(living, Direction.DOWN));
            assertSame(asked(living, null), asked(living, null));
            assertNotSame(asked(living, Direction.UP), asked(living, Direction.NORTH));
        }
    }

    @Test
    void theHandlesEndWithTheEntity() {
        var around = asked(zombie, Direction.NORTH);
        assertTrue(around.isPresent());
        Caps1201.invalidate(zombie);
        assertFalse(around.isPresent());
    }

    /** Forge asked the entity's own items before what mods attached, and only that once it was dead. */
    @Test
    void anAttachedHandlerAnswersOnlyForTheDead() {
        var bag = new ItemStackHandler(3);
        NeoForge.EVENT_BUS.addListener((AttachCapabilitiesEvent<?> e) -> {
            if (e.getObject() == zombie) e.addCapability(ResourceLocation.fromNamespaceAndPath("lctest", "bag"), new ICapabilityProvider() {
                @Override
                public <T> LazyOptional<T> getCapability(Capability<T> cap, Direction side) {
                    return cap == (Object) ForgeCapabilities.ITEM_HANDLER ? LazyOptional.of(() -> bag).cast() : LazyOptional.empty();
                }
            });
        });
        assertEquals(2, from(zombie, Direction.UP).getSlots());
        assertEquals(4, from(zombie, Direction.NORTH).getSlots());
        assertEquals(6, from(zombie, null).getSlots());
        zombie.setHealth(0);
        assertSame(bag, from(zombie, Direction.UP));
        assertSame(bag, from(zombie, null));
        player.setHealth(0);
        assertFalse(asked(player, Direction.UP).isPresent(), "nothing attached");
    }
}
