package org.kylebeep.legacyconnector.v1_12_2.entity;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.entity.item.EntityMinecartContainer;
import legacyconnector.v1_12_2.net.minecraft.init.Items;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound;
import legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagList;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.horse.Donkey;
import net.minecraft.world.entity.animal.horse.Horse;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.vehicle.MinecartChest;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.BlocksLevel;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.OldStackTags;

/** The stacks of the game's own entities, when a mod saves one into a tag and loads it, or loads one from a tag its version wrote. */
class OldStacks1122Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
        GameForTests.living();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
    }

    /** The mixin that gives entities their view slot is not applied in a unit test. */
    private static final class Viewed extends MinecartChest implements org.kylebeep.legacyconnector.core.perf.LegacySlot {
        private Object view;

        Viewed(net.minecraft.world.level.Level level) {
            super(EntityType.CHEST_MINECART, level);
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

    /** What the layer shows a mod for the game's chest cart. */
    private static final class Cart extends EntityMinecartContainer {
        final MinecartChest chest;

        Cart(MinecartChest chest) {
            super(chest);
            this.chest = chest;
        }

        @Override
        public Type getType() {
            return Type.CHEST;
        }

        @Override
        public int getSizeInventory() {
            return 27;
        }

        @Override
        public String getGuiID() {
            return "minecraft:chest";
        }

        @Override
        public legacyconnector.v1_12_2.net.minecraft.inventory.Container createContainer(legacyconnector.v1_12_2.net.minecraft.entity.player.InventoryPlayer inventory,
                legacyconnector.v1_12_2.net.minecraft.entity.player.EntityPlayer player) {
            return null;
        }

        static Cart make() throws ReflectiveOperationException {
            return new Cart(new Viewed(BlocksLevel.of(Map.of())));
        }
    }

    private static net.minecraft.world.item.ItemStack modernSword(int damage) {
        var sword = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
        sword.setDamageValue(damage);
        return sword;
    }

    private static void isFull(Cart cart) {
        var sword = cart.chest.getItem(0);
        assertSame(net.minecraft.world.item.Items.IRON_SWORD, sword.getItem());
        assertEquals(7, sword.getDamageValue());
        var diamonds = cart.chest.getItem(26);
        assertSame(net.minecraft.world.item.Items.DIAMOND, diamonds.getItem());
        assertEquals(33, diamonds.getCount());
        assertEquals("mine", diamonds.get(DataComponents.CUSTOM_NAME) == null ? null : diamonds.get(DataComponents.CUSTOM_NAME).getString());
        int stacks = 0;
        for (int i = 0; i < 27; i++) if (!cart.chest.getItem(i).isEmpty()) stacks++;
        assertEquals(2, stacks);
    }

    /** A mod that carries a cart away (a crane, a jar, a dimension of its own) writes it into a tag and makes it again from there. */
    @Test
    void aChestCartKeepsItsContents() throws Exception {
        var cart = Cart.make();
        cart.chest.setItem(0, modernSword(7));
        var diamonds = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 33);
        diamonds.set(DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("mine"));
        cart.chest.setItem(26, diamonds);
        var tag = new NBTTagCompound();
        cart.writeToNBT(tag);
        isFull(cart);
        assertEquals(2, tag.getTagList("Items", 10).tagCount());
        var entry = tag.getTagList("Items", 10).getCompoundTagAt(1);
        assertEquals(26, entry.getByte("Slot"));
        ItemStack read = new ItemStack(entry);
        assertSame(Items.DIAMOND, read.getItem(), "a mod reads the entry itself");
        assertEquals(33, read.getCount());
        var back = Cart.make();
        back.readFromNBT(tag);
        isFull(back);
    }

    private static NBTTagCompound old(ItemStack stack, int slot) {
        var tag = stack.writeToNBT(new NBTTagCompound());
        assertTrue(tag.hasKey("Count") && tag.hasKey("Damage"), "the shape of the old version: " + tag);
        if (slot >= 0) tag.setByte("Slot", (byte) slot);
        return tag;
    }

    private static NBTTagList list(NBTTagCompound... entries) {
        var list = new NBTTagList();
        for (var entry : entries) list.appendTag(entry);
        return list;
    }

    @Test
    void aCartFromATagOfTheOldVersion() throws Exception {
        var diamonds = new ItemStack(Items.DIAMOND, 33);
        diamonds.setStackDisplayName("mine");
        var tag = new NBTTagCompound();
        tag.setTag("Items", list(old(new ItemStack(Items.IRON_SWORD, 1, 7), 0), old(diamonds, 26)));
        var back = Cart.make();
        back.readFromNBT(tag);
        isFull(back);
        assertTrue(tag.getTagList("Items", 10).getCompoundTagAt(0).hasKey("Count"), "the mod's tag is not changed");
    }

    private static CompoundTag present(net.minecraft.world.entity.Entity entity, NBTTagCompound tag) {
        return OldStackTags.present(entity, tag.mcc$modern(), old -> org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.toModern(new ItemStack(new NBTTagCompound(old))), old -> new legacyconnector.v1_12_2.net.minecraft.village.MerchantRecipeList(new NBTTagCompound(old)).mcc$toModern());
    }

    private static net.minecraft.world.item.ItemStack stack(net.minecraft.world.entity.Entity entity, CompoundTag tag) {
        return net.minecraft.world.item.ItemStack.parseOptional(entity.registryAccess(), tag);
    }

    /** The old versions counted the saddle and the armour as the first two slots of a horse. */
    @Test
    void aDonkeyKeepsItsChestAndAHorseItsGear() throws Exception {
        var level = BlocksLevel.of(Map.of());
        var tag = new NBTTagCompound();
        tag.setBoolean("ChestedHorse", true);
        tag.setBoolean("Tame", true);
        tag.setTag("Items", list(old(new ItemStack(Items.IRON_SWORD, 1, 7), 2), old(new ItemStack(Items.DIAMOND, 33), 16)));
        tag.setTag("SaddleItem", old(new ItemStack(Items.SADDLE), -1));
        var donkey = new Donkey(EntityType.DONKEY, level);
        donkey.readAdditionalSaveData(present(donkey, tag));
        var saved = new CompoundTag();
        donkey.addAdditionalSaveData(saved);
        var items = saved.getList("Items", 10);
        assertEquals(2, items.size());
        assertEquals(0, items.getCompound(0).getByte("Slot"));
        assertEquals(7, stack(donkey, items.getCompound(0)).getDamageValue());
        assertEquals(14, items.getCompound(1).getByte("Slot"));
        assertEquals(33, stack(donkey, items.getCompound(1)).getCount());
        assertTrue(donkey.isSaddled());

        tag = new NBTTagCompound();
        tag.setBoolean("Tame", true);
        tag.setTag("ArmorItem", old(new ItemStack(Items.DIAMOND_HORSE_ARMOR), -1));
        var horse = new Horse(EntityType.HORSE, level);
        var now = present(horse, tag);
        assertSame(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR, stack(horse, now.getCompound("body_armor_item")).getItem());
        assertEquals(2F, now.getFloat("body_armor_drop_chance"));
    }

    @Test
    void aVillagerKeepsItsTrades() throws Exception {
        var villager = new Villager(EntityType.VILLAGER, BlocksLevel.of(Map.of()).withWorldData());
        var recipe = new NBTTagCompound();
        recipe.setTag("buy", old(new ItemStack(Items.EMERALD, 5), -1));
        recipe.setTag("sell", old(new ItemStack(Items.IRON_SWORD, 1, 7), -1));
        recipe.setInteger("uses", 2);
        recipe.setInteger("maxUses", 9);
        var offers = new NBTTagCompound();
        offers.setTag("Recipes", list(recipe));
        var tag = new NBTTagCompound();
        tag.setTag("Offers", offers);
        var read = net.minecraft.world.item.trading.MerchantOffers.CODEC.parse(villager.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                present(villager, tag).get("Offers")).getOrThrow();
        assertEquals(1, read.size());
        assertEquals(5, read.get(0).getCostA().getCount());
        assertEquals(7, read.get(0).getResult().getDamageValue());
        assertEquals(2, read.get(0).getUses());
        assertEquals(9, read.get(0).getMaxUses());
    }

    @Test
    void whatIsNotOldIsLeftAlone() throws Exception {
        var cart = Cart.make();
        var tag = new CompoundTag();
        tag.putString("other", "x");
        assertSame(tag, present(cart.chest, new NBTTagCompound(tag)));
        var frame = new NBTTagCompound();
        frame.setTag("Item", old(new ItemStack(Items.IRON_SWORD, 1, 7), -1));
        frame.setInteger("ItemRotation", 3);
        var now = present(cart.chest, frame);
        assertEquals(7, stack(cart.chest, now.getCompound("Item")).getDamageValue());
        assertEquals(3, now.getInt("ItemRotation"));
        assertSame(now, present(cart.chest, new NBTTagCompound(now)), "converted once");
    }

    /** A mod reads a player's file and puts what it finds there into something else (a grave, a cart, a backpack). */
    @Test
    void entriesOfAPlayersFileElsewhere() throws Exception {
        var registries = org.kylebeep.legacyconnector.v1_12_2.bridge.Stacks1122.registries();
        var player = new CompoundTag();
        player.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        player.putInt("playerGameType", 0);
        var items = new net.minecraft.nbt.ListTag();
        items.add(modernSword(7).save(registries));
        items.add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND, 5).save(registries));
        for (int i = 0; i < 2; i++) items.getCompound(i).putByte("Slot", (byte) i);
        player.put("Inventory", items);
        var bytes = new java.io.ByteArrayOutputStream();
        net.minecraft.nbt.NbtIo.writeCompressed(player, bytes);
        var read = legacyconnector.v1_12_2.net.minecraft.nbt.CompressedStreamTools.readCompressed(new java.io.ByteArrayInputStream(bytes.toByteArray())).getTagList("Inventory", 10);
        read.getCompoundTagAt(1).setByte("Count", (byte) 33);
        var tag = new NBTTagCompound();
        tag.setTag("Items", read);
        var cart = Cart.make();
        cart.readFromNBT(tag);
        assertEquals(7, cart.chest.getItem(0).getDamageValue());
        assertSame(net.minecraft.world.item.Items.IRON_SWORD, cart.chest.getItem(0).getItem());
        assertSame(net.minecraft.world.item.Items.DIAMOND, cart.chest.getItem(1).getItem());
        assertEquals(33, cart.chest.getItem(1).getCount());
        assertEquals(33, read.getCompoundTagAt(1).getByte("Count"), "the mod's tag is not changed");
    }
}
