package legacyconnector.v1_12_2.net.minecraft.entity.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.util.math.Rotations;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.Level;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;

/** The game's armour stand, written into and read from a mod's own tag. */
class ArmorStandKeys1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    private static final class AStand extends ArmorStand implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        AStand(Level level) {
            super(EntityType.ARMOR_STAND, level);
        }

        @Override
        public Object legacyconnector$slot1710() {
            return view;
        }

        @Override
        public void legacyconnector$setSlot1710(Object value) {
            view = value;
        }
    }

    @Test
    void aStandComesBack() throws ReflectiveOperationException {
        var modern = new AStand(BlocksLevel.of(Map.of()));
        modern.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET));
        modern.setHeadPose(new net.minecraft.core.Rotations(10, 20, 30));
        var view = new EntityArmorStand(modern) {};
        var tag = new NBTTagCompound();
        view.writeEntityToNBT(tag);
        assertEquals(4, tag.getTagList("ArmorItems", 10).tagCount());
        assertEquals(2, tag.getTagList("HandItems", 10).tagCount());
        assertFalse(tag.hasKey("Marker"), "only a marker says so");
        assertTrue(tag.getCompoundTag("Pose").hasKey("Head"));
        assertFalse(tag.getCompoundTag("Pose").hasKey("LeftArm"), "as every stand holds it");
        tag.setBoolean("Small", true);
        tag.setBoolean("ShowArms", true);
        tag.setBoolean("NoBasePlate", true);
        tag.setInteger("DisabledSlots", 5);
        var back = new AStand(BlocksLevel.of(Map.of()));
        var read = new EntityArmorStand(back) {};
        read.readEntityFromNBT(tag);
        assertTrue(back.isSmall());
        assertTrue(back.showArms());
        assertTrue(back.showBasePlate());
        assertFalse(back.isMarker());
        assertEquals(new Rotations(10, 20, 30), read.getHeadRotation());
        assertEquals(new Rotations(-10, 0, -10), read.getLeftArmRotation());
        assertEquals(net.minecraft.world.item.Items.IRON_HELMET, back.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).getItem());
        var again = new NBTTagCompound();
        read.writeEntityToNBT(again);
        assertEquals(5, again.getInteger("DisabledSlots"));
    }

    /** A mod's own stand is hosted by a modern mob, which writes into the same tag before it and reads that tag before it. */
    private static EntityArmorStand ownStand(net.minecraft.world.entity.Mob host) {
        var stand = new EntityArmorStand((legacyconnector.v1_12_2.net.minecraft.world.World) null) {};
        stand.mcc$entity = host;
        return stand;
    }

    private static net.minecraft.world.entity.Mob host() throws ReflectiveOperationException {
        return new net.minecraft.world.entity.animal.pig.Pig(EntityType.PIG, BlocksLevel.of(Map.of()));
    }

    private static net.minecraft.world.item.ItemStack worn() {
        var worn = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_HELMET);
        worn.setDamageValue(7);
        return worn;
    }

    @Test
    void aModsOwnStandKeepsWhatItWears() throws ReflectiveOperationException {
        var head = net.minecraft.world.entity.EquipmentSlot.HEAD;
        var hand = net.minecraft.world.entity.EquipmentSlot.OFFHAND;
        var first = host();
        first.setItemSlot(head, worn());
        first.setItemSlot(hand, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 5));
        var modern = new net.minecraft.nbt.CompoundTag();
        first.addAdditionalSaveData(modern);
        var armor = modern.get("ArmorItems").copy();
        var hands = modern.get("HandItems").copy();
        ownStand(first).mcc$writeEntityToNBT(new NBTTagCompound(modern));
        assertEquals(armor, modern.get("ArmorItems"), "the host's list, which the host reads");
        assertEquals(hands, modern.get("HandItems"));
        var second = host();
        second.readAdditionalSaveData(modern);
        ownStand(second).mcc$readEntityFromNBT(new NBTTagCompound(modern));
        assertTrue(net.minecraft.world.item.ItemStack.matches(worn(), second.getItemBySlot(head)), "worn, with its damage");
        assertEquals(5, second.getItemBySlot(hand).getCount());
    }

    @Test
    void aStandOfAnOlderWorldStaysAsTheModMadeIt() throws ReflectiveOperationException {
        var second = host();
        second.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, worn());
        var old = new net.minecraft.nbt.CompoundTag();
        second.addAdditionalSaveData(old);
        assertFalse(old.contains("DisabledSlots"));
        var stand = ownStand(second);
        var chosen = new NBTTagCompound();
        chosen.setBoolean("Small", true);
        chosen.setBoolean("ShowArms", true);
        chosen.setInteger("DisabledSlots", 9);
        stand.readEntityFromNBT(chosen); // a mod's own tag: read as 1.12.2 read it
        assertTrue(stand.isSmall());
        stand.mcc$readEntityFromNBT(new NBTTagCompound(old));
        assertTrue(stand.isSmall());
        assertTrue(stand.getShowArms());
        assertTrue(net.minecraft.world.item.ItemStack.matches(worn(), second.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)));
        var saved = new net.minecraft.nbt.CompoundTag();
        stand.mcc$writeEntityToNBT(new NBTTagCompound(saved));
        assertEquals(9, saved.getIntOr("DisabledSlots", 0));
    }

    /** A mod copies what the layer saved into a tag of its own: the present game's shape is read there too. */
    @Test
    void thePresentShapeInAModsTag() throws ReflectiveOperationException {
        var first = host();
        first.setItemSlot(net.minecraft.world.entity.EquipmentSlot.HEAD, worn());
        var modern = new net.minecraft.nbt.CompoundTag();
        first.addAdditionalSaveData(modern);
        var second = host();
        ownStand(second).readEntityFromNBT(new NBTTagCompound(modern));
        assertTrue(net.minecraft.world.item.ItemStack.matches(worn(), second.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)));
    }

    private static net.minecraft.nbt.CompoundTag parsed(String text) throws Exception {
        return net.minecraft.nbt.TagParser.parseCompoundFully(text);
    }

    private static final String OLD_ITEMS = "HandItems:[{id:\"minecraft:apple\",Count:5b,Damage:0s},{}],ArmorItems:[{},{},{},{id:\"minecraft:iron_helmet\",Count:1b,Damage:7s}]";

    /** What the host does with a tag a mod gives to readFromNBT: its own part first, then the stand's. */
    private static EntityArmorStand loaded(net.minecraft.world.entity.Mob host, String text) throws Exception {
        var tag = parsed(text);
        host.readAdditionalSaveData(tag);
        var stand = ownStand(host);
        stand.mcc$readEntityFromNBT(new NBTTagCompound(tag));
        return stand;
    }

    @Test
    void itemsOfAnOldTagKeepCountAndDamage() throws Exception {
        var host = host();
        loaded(host, "{" + OLD_ITEMS + "}");
        assertEquals(5, host.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND).getCount());
        assertTrue(net.minecraft.world.item.ItemStack.matches(worn(), host.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)));
        var game = new AStand(BlocksLevel.of(Map.of()));
        new EntityArmorStand(game) {}.readFromNBT(new NBTTagCompound(parsed("{" + OLD_ITEMS + "}")));
        assertEquals(5, game.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND).getCount());
        assertTrue(net.minecraft.world.item.ItemStack.matches(worn(), game.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD)));
    }

    /** 1.12.2 reads every key by itself; none of them at all is a world from before the layer wrote them. */
    @Test
    void someOfTheKeysAreEnough() throws Exception {
        var stand = loaded(host(), "{ShowArms:1b,Small:1b}");
        assertTrue(stand.getShowArms());
        assertTrue(stand.isSmall());
        assertFalse(stand.hasNoBasePlate());
        assertEquals(new Rotations(10, 20, 30), loaded(host(), "{Pose:{Head:[10f,20f,30f]}}").getHeadRotation());
    }
}
