package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import legacyconnector.v1_12_2.net.minecraft.block.Block;
import legacyconnector.v1_12_2.net.minecraft.block.BlockBookshelf;
import legacyconnector.v1_12_2.net.minecraft.item.Item;
import legacyconnector.v1_12_2.net.minecraft.item.ItemBook;
import org.junit.jupiter.api.Test;

/** A coremod changed a getter of a 1.12.2 class: which classes answer with the change, and that the modern game asks them. */
class CoremodGetters1122Test {
    private static CoremodGetters1122.Getter getter(String prefix, String method, Map<String, Set<String>> changed) {
        return new CoremodGetters1122.Getter(prefix, method, List.copyOf(changed.keySet()), c -> changed.getOrDefault(c, Set.of()));
    }

    @Test
    void onlyTheChangedClassAnswers() {
        var book = getter("net/minecraft/item/", "getItemEnchantability/0", Map.of("net/minecraft/item/ItemBook", Set.of("getItemEnchantability/0")));
        assertTrue(book.any());
        assertTrue(book.of(ItemBook.class));
        assertFalse(book.of(Item.class));
    }

    @Test
    void aSubclassWithItsOwnGetterKeepsIt() {
        var all = getter("net/minecraft/block/", "quantityDropped/1", Map.of("net/minecraft/block/Block", Set.of("quantityDropped/1")));
        assertTrue(all.of(Block.class));
        assertFalse(all.of(BlockBookshelf.class));
    }

    @Test
    void anotherMethodOrPackageIsNoChange() {
        assertFalse(getter("net/minecraft/item/", "getItemEnchantability/0", Map.of("net/minecraft/item/ItemBook", Set.of("getItemEnchantability/1"))).any());
        assertFalse(getter("net/minecraft/item/", "quantityDropped/1", Map.of("net/minecraft/block/Block", Set.of("quantityDropped/1"))).any());
        assertFalse(CoremodGetters1122.JUMP.any()); // no coremod in this run
    }

    /** The loader's list names methods with code before their returns beside the replaced ones. */
    @Test
    void codeBeforeTheReturnCounts() {
        org.kylebeep.legacyconnector.core.swap.SwapLists.read("1.12.2", "ends\tnet/minecraft/item/ItemBook\t-\ttestOnlyGetter/0\t-");
        assertTrue(CoremodGetters1122.getter("net/minecraft/item/", "testOnlyGetter/0").of(ItemBook.class));
        assertFalse(CoremodGetters1122.getter("net/minecraft/item/", "testOnlyGetter/1").any());
    }

    @Test
    void theJumpKeepsWhatTheGameAdds() {
        assertEquals(0.52F, CoremodGetters1122.jumpPower(0.42F, 1.0F, 1.0F, 0.52F));
        assertEquals(1.1F, CoremodGetters1122.jumpPower(1.0F, 1.0F, 1.0F, 0.52F), 1.0E-6F);
        assertEquals(0.5F, CoremodGetters1122.jumpPower(1.0F, 1.0F, 0.5F, 0.21F), 1.0E-6F);
    }

    @Test
    void theModernGameAsks() throws Exception {
        String mixins = Files.readString(Path.of("src/main/resources/legacyconnector.mixins.json"));
        assertTrue(mixins.contains("\"LivingEntityJumpHook1122Mixin\""));
        String helper = Files.readString(Path.of("src/main/java/org/kylebeep/legacyconnector/mixin/EnchantmentHelperHookMixin.java"));
        assertTrue(helper.contains("CoremodGetters1122.enchantability(stack, value)"));
        assertTrue(Files.readString(Path.of("src/main/java/org/kylebeep/legacyconnector/v1_12_2/bridge/CoremodSites1122.java")).contains("CoremodGetters1122.register(gameBus)"));
    }
}
