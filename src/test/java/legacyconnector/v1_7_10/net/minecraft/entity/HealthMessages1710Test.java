package legacyconnector.v1_7_10.net.minecraft.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import legacyconnector.v1_7_10.net.minecraft.entity.monster.EntityCreeper;
import legacyconnector.v1_7_10.net.minecraft.entity.passive.EntityPig;
import legacyconnector.v1_7_10.net.minecraft.inventory.Container;
import legacyconnector.v1_7_10.net.minecraft.inventory.IInventory;
import legacyconnector.v1_7_10.net.minecraft.inventory.InventoryCrafting;
import legacyconnector.v1_7_10.net.minecraft.inventory.Slot;
import legacyconnector.v1_7_10.net.minecraft.item.ItemStack;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.Allocated;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** Steps of 1.7.10's living entities, containers and crafting grids that go through a method a mod may have replaced. */
class HealthMessages1710Test {
    @BeforeAll
    static void boot() {
        GameForTests.living();
    }

    private static final class Pig extends EntityPig {
        List<String> sounds = new ArrayList<>();

        Pig() {
            super((legacyconnector.v1_7_10.net.minecraft.world.World) null);
        }

        @Override
        public String getHurtSound() {
            return "test:ouch";
        }

        @Override
        public void playSound(String name, float volume, float pitch) {
            sounds.add(name + " " + volume);
        }
    }

    @Test
    void theHurtMessageAndABrokenToolAreHeardThroughPlaySound() {
        var pig = new Pig();
        pig.handleHealthUpdate((byte) 2);
        assertEquals(List.of("test:ouch 1.0"), pig.sounds);
        pig.renderBrokenItemStack(ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Items.STICK)));
        assertEquals("random.break 0.8", pig.sounds.get(1));
    }

    @Test
    void whatAModWritesInACreepersWatcherReachesTheCreeper() throws Exception {
        var creeper = new net.minecraft.world.entity.monster.Creeper(EntityType.CREEPER, BlocksLevel.of(Map.of()).withWorldData());
        var view = (EntityCreeper) org.kylebeep.legacyconnector.v1_7_10.bridge.EntityBridge.wrap(creeper);
        var watcher = view.getDataWatcher();
        assertEquals(-1, watcher.getWatchableObjectByte(16), "a creeper at rest");
        watcher.updateObject(17, (byte) 1);
        assertTrue(creeper.isPowered());
        assertEquals(1, watcher.getWatchableObjectByte(17));
        watcher.updateObject(17, (byte) 0);
        assertFalse(creeper.isPowered());
        watcher.updateObject(16, (byte) 1);
        assertEquals(1, creeper.getSwellDir());
        watcher.updateObject(18, (byte) 1);
        assertTrue(creeper.isIgnited());
    }

    public static class Bench extends Container {
        final List<String> put = new ArrayList<>();

        @Override
        public boolean canInteractWith(legacyconnector.v1_7_10.net.minecraft.entity.player.EntityPlayer player) {
            return true;
        }

        @Override
        public void putStackInSlot(int index, ItemStack stack) {
            put.add("one by one"); // 1.7.10 did not go this way for all of them
        }

        @Override
        public Slot getSlot(int index) {
            return new Slot((IInventory) null, index, 0, 0) {
                @Override
                public void putStack(ItemStack stack) {
                    put.add(index + " " + stack);
                }
            };
        }
    }

    @Test
    void aContainerFillsTheSlotsItAnswers() {
        var bench = new Bench();
        bench.putStacksInSlots(new ItemStack[] {null, null});
        assertEquals(List.of("0 null", "1 null"), bench.put);
    }

    @Test
    void aGridIsReadByRowAndColumn() {
        var grid = new InventoryCrafting(new Bench(), 2, 2) {
            @Override
            public ItemStack getStackInRowAndColumn(int column, int row) {
                return column == 1 && row == 0 ? ItemStack.mcc$wrap(new net.minecraft.world.item.ItemStack(Items.STICK)) : null;
            }
        };
        var input = grid.mcc$craftingInput();
        assertEquals(1, input.size());
        assertEquals(Items.STICK, input.getItem(0).getItem());
    }
}
