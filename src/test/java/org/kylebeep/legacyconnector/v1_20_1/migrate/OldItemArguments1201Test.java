package org.kylebeep.legacyconnector.v1_20_1.migrate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.mojang.brigadier.StringReader;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import java.util.stream.Stream;
import net.minecraft.commands.CommandBuildContext;
import net.minecraft.commands.arguments.item.ItemArgument;
import net.minecraft.commands.arguments.item.ItemPredicateArgument;
import net.minecraft.commands.synchronization.ArgumentTypeInfos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.GameForTests;
import org.kylebeep.legacyconnector.core.EnchantmentWorld;

/** The item arguments of a 1.20.1 mod's own command: an item with a data tag. */
class OldItemArguments1201Test {
    @BeforeAll
    static void boot() {
        GameForTests.boot();
    }

    @BeforeEach
    void enterWorld() {
        new EnchantmentWorld("minecraft:sharpness").join();
    }

    @AfterEach
    void leaveWorld() {
        EnchantmentWorld.leave();
    }

    private static CommandBuildContext context() {
        return CommandBuildContext.simple(new RegistryAccess.ImmutableRegistryAccess(Stream.concat(
                RegistryAccess.fromRegistryOfRegistries(BuiltInRegistries.REGISTRY).registries(), MigrateContext.registries().registries())), FeatureFlags.REGISTRY.allFlags());
    }

    private static ItemStack stack(StringReader reader) throws CommandSyntaxException {
        return OldItemArguments1201.item(context()).parse(reader).createItemStack(1, false);
    }

    @Test
    void theTagIsReadAndTheRestOfTheLineStays() throws Exception {
        StringReader reader = new StringReader("make diamond_sword{Damage:3,own:{a:\"} x\"}} 5");
        reader.setCursor(5);
        ItemStack sword = stack(reader);
        assertSame(Items.DIAMOND_SWORD, sword.getItem());
        assertEquals(3, sword.getDamageValue());
        assertEquals("} x", ItemStackNbt.getTag(sword).getCompound("own").getString("a"));
        assertEquals(" 5", reader.getRemaining());
    }

    @Test
    void plainItemsAndTodaysComponentsStay() throws Exception {
        assertSame(Items.STICK, stack(new StringReader("stick 5")).getItem());
        assertEquals(4, stack(new StringReader("minecraft:diamond_sword[damage=4]")).getDamageValue());
    }

    @Test
    void aMistakeLeavesTheReaderWhereTheItemBegan() {
        for (String line : new String[] {"x diamond_sword{Damage:", "x no_such_item{a:1}"}) {
            StringReader reader = new StringReader(line);
            reader.setCursor(2);
            assertThrows(CommandSyntaxException.class, () -> stack(reader), line);
            assertEquals(2, reader.getCursor(), line);
        }
    }

    @Test
    void aTestForAnItemAsksItsTag() throws Exception {
        ItemStack worn = new ItemStack(Items.DIAMOND_SWORD);
        worn.setDamageValue(3);
        var argument = OldItemArguments1201.itemPredicate(context());
        assertTrue(argument.parse(new StringReader("diamond_sword{Damage:3}")).test(worn));
        assertFalse(argument.parse(new StringReader("diamond_sword{Damage:4}")).test(worn));
        assertFalse(argument.parse(new StringReader("stick{Damage:3}")).test(worn));
        assertTrue(argument.parse(new StringReader("diamond_sword")).test(worn));
        assertFalse(argument.parse(new StringReader("diamond_sword{own:1}")).test(new ItemStack(Items.DIAMOND_SWORD)));
    }

    @Test
    void theParserModsCallReadsIt() throws Exception {
        EnchantmentWorld.leave(); // before any world: the game's own registries
        var result = ItemStackNbt.parseForItem(null, new StringReader("diamond_sword{Damage:3}"));
        assertEquals(3, new ItemStack(result.item(), 1, result.components()).getDamageValue());
    }

    @Test
    void theCommandTreeForAClientNamesTheGamesArgument() {
        assertSame(ArgumentTypeInfos.byClass(new ItemArgument(context())), ArgumentTypeInfos.byClass(OldItemArguments1201.item(context())));
        assertSame(ArgumentTypeInfos.byClass(new ItemPredicateArgument(context())), ArgumentTypeInfos.byClass(OldItemArguments1201.itemPredicate(context())));
    }
}
