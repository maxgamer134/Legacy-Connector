package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.List;
import java.util.Map;
import legacyconnector.v1_12_2.net.minecraft.item.ItemStack;
import legacyconnector.v1_12_2.net.minecraft.util.ResourceLocation;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.core.crossversion.CrossVersion;
import org.kylebeep.legacyconnector.util.OpenItemRegistry;

/**
 * A 1.12.2 mod reads the ore dictionary's items of a 1.7.10 mod by registry name and asks whether their names can be translated (Pyrotech's ore list):
 * the item is found as Forge's one registry found it, and its key is the one its own mod gave it, per subtype.
 */
class OtherVersionsNames1122Test {
    private static final String MOD = "othernames1122";
    private static Item copper, tin, plain, asked, unnamed, named, modern, tagged;

    /** Stands for an item another version's mod registered: its key is that mod's. */
    private static final class Named extends Item {
        private final String key;

        Named(String key) {
            super(new Item.Properties());
            this.key = key;
        }

        @Override
        public String getDescriptionId() {
            return key;
        }

        @Override
        public String getDescriptionId(net.minecraft.world.item.ItemStack stack) {
            return key;
        }
    }

    private static Item add(String path, Item item) {
        return Registry.register(BuiltInRegistries.ITEM, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(MOD, path), item);
    }

    @BeforeAll
    static void boot() throws Exception {
        net.neoforged.fml.loading.LoadingModList.of(List.of(), List.of(), List.of(), List.of(), Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();
        net.minecraft.server.Bootstrap.bootStrap();
        org.kylebeep.legacyconnector.core.data.TestComponents.bindLegacyMeta();
        var open = OpenItemRegistry.open();
        try {
            copper = add("ore", new Named("item.ore.copper.name"));
            tin = add("ore_1", new Named("item.ore.tin.name"));
            asked = add("asked", new Named("item.asked.name"));
            modern = add("modern", new Item(new Item.Properties()));
            unnamed = add("part", new Named("item." + MOD + ".part")); // what a 1.7.10 mod's item without a text says
            named = add("part_1", new Named("item.part.gear.name"));
            tagged = add("tagged", new Item(new Item.Properties()) {
                @Override public String getDescriptionId(net.minecraft.world.item.ItemStack stack) {
                    return stack.has(net.minecraft.core.component.DataComponents.CUSTOM_DATA) ? "item.tagged.full.name" : "item.tagged.empty.name";
                }
            });
            plain = add("held", new Item(new Item.Properties()));
        } finally {
            open.restore();
        }
        CrossVersion.registerStates(MOD, new CrossVersion.States() {
            @Override public int meta(Object state) { return 0; }
            @Override public Object modern(Object block, int meta) { return null; }
            @Override public boolean owns(Item item) { return item == copper || item == tin || item == asked || item == unnamed || item == named || item == tagged; }
            @Override public boolean hasSubtypes(Item item) { return true; }
            @Override public int damage(net.minecraft.world.item.ItemStack stack) { return stack.getItem() == tin || stack.getItem() == named ? 1 : 0; }
            @Override public net.minecraft.world.item.ItemStack withDamage(net.minecraft.world.item.ItemStack stack, int damage) {
                if (stack.getItem() == unnamed || stack.getItem() == named) return new net.minecraft.world.item.ItemStack(damage == 1 ? named : unnamed, stack.getCount());
                return stack.getItem() == asked || stack.getItem() == tagged ? stack : new net.minecraft.world.item.ItemStack(damage == 1 ? tin : copper, stack.getCount());
            }
        });
    }

    @Test
    void anItemOfAnotherVersionIsFoundByName() {
        var found = Registries1122.ITEMS.getValue(new ResourceLocation(MOD, "ore"));
        assertNotNull(found);
        assertSame(Vanilla1122.itemForModern(copper), found, "the item the ore dictionary hands out");
        assertSame(tin, Stacks1122.toModern(new ItemStack(found, 1, 1)).getItem());
        assertNull(Registries1122.ITEMS.getValue(new ResourceLocation(MOD, "ore_1")), "a subtype is no item of its own for the mod");
        assertNull(Registries1122.ITEMS.getValue(new ResourceLocation(MOD, "nothing")));
    }

    /** Worlds of builds from before the number tables have the numbers of the order in which things joined: a question that let nothing join there may not now. */
    @Test
    void askingByNameLetsNothingJoin() {
        var name = new ResourceLocation(MOD, "asked");
        var before = List.copyOf(Registries1122.ITEMS.getKeys());
        var found = Registries1122.ITEMS.getValue(name);
        assertNotNull(found);
        assertSame(found, Registries1122.ITEMS.getValue(name), "the same object each time");
        assertEquals(before, List.copyOf(Registries1122.ITEMS.getKeys()));
        int number = Registries1122.ITEMS.getID(found);
        assertEquals(Numbers1122.MODERN + BuiltInRegistries.ITEM.getId(asked), number, "its number is that of the modern item, whoever asked first");
        assertSame(found, Vanilla1122.itemForModern(asked), "and it stays the same object once it has joined");
    }

    @Test
    void anItemOfANativeModKeepsItsMadeUpKey() {
        var found = Registries1122.ITEMS.getValue(new ResourceLocation(MOD, "modern"));
        assertSame(Vanilla1122.itemForModern(modern), found);
        assertEquals("item." + MOD + ".modern", found.getUnlocalizedName());
    }

    /** The first kind has no text: who asks for it first takes nothing from the kinds that have one. */
    @Test
    void aKindWithoutATextLeavesTheOthersTheirs() {
        var item = Vanilla1122.itemForModern(unnamed);
        assertNotNull(new ItemStack(item, 1, 0).toString());
        assertEquals("item." + MOD + ".part", item.getUnlocalizedName());
        assertEquals("item." + MOD + ".part", item.getTranslationKey(new ItemStack(item, 1, 0)));
        assertEquals("item.part.gear", item.getTranslationKey(new ItemStack(item, 1, 1)));
    }

    @Test
    void anItemNamedByItsDataSaysSo() {
        var item = Vanilla1122.itemForModern(tagged);
        var stack = new ItemStack(item, 1, 0);
        assertEquals("item.tagged.empty", item.getTranslationKey(stack));
        var tag = new legacyconnector.v1_12_2.net.minecraft.nbt.NBTTagCompound();
        tag.setString("fluid", "water");
        stack.setTagCompound(tag);
        assertEquals("item.tagged.full", item.getTranslationKey(stack));
    }

    @Test
    void itsKeyIsTheOneItsModGaveIt() {
        var item = Vanilla1122.itemForModern(copper);
        assertEquals("item.ore.copper", item.getUnlocalizedName());
        assertEquals("item.ore.copper", item.getTranslationKey(new ItemStack(item, 1, 0)));
        assertEquals("item.ore.tin", item.getTranslationKey(new ItemStack(item, 1, 1)));
        assertEquals("item.ore.copper", item.getUnlocalizedName(new ItemStack(item, 1, 32767)), "any subtype");
    }

    @Test
    void otherItemsKeepTheirKeys() {
        assertEquals("item." + MOD + ".held", Vanilla1122.itemForModern(plain).getUnlocalizedName());
        assertEquals("item.stick", legacyconnector.v1_12_2.net.minecraft.init.Items.STICK.getUnlocalizedName());
    }
}
