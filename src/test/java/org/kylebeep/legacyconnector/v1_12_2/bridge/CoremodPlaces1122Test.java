package org.kylebeep.legacyconnector.v1_12_2.bridge;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.util.Arrays;
import java.util.List;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesRender1122;
import org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSites;

/**
 * Methods many 1.12.2 coremods patch have a place for the hooks at their start and end: the place asks for the key the hook list gives such a hook (the loader's
 * {@code CoremodPlaceKeys1122Test} makes those keys), offers what the hook takes and only takes hooks that answer what the place can use.
 */
class CoremodPlaces1122Test {
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "BLOCK_CHANGING|world/World.func_180501_a(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/block/state/IBlockState;I)Z#after:aload 1|World BlockPos IBlockState int|void",
        "ITEM_ENTITY_HURT|entity/item/EntityItem.func_70097_a(Lnet/minecraft/util/DamageSource;F)Z#after:aload 0|EntityItem DamageSource float|boolean",
        "PLAYER_TICK_START|entity/player/EntityPlayer.func_70071_h_()V#head|EntityPlayer|void",
        "PLAYER_TICK_END|entity/player/EntityPlayer.func_70071_h_()V#tail|EntityPlayer|void",
        "PLAYER_SIZE_UPDATED|entity/player/EntityPlayer.func_184808_cD()V#tail|EntityPlayer|void",
        "PLAYER_EYE_HEIGHT|entity/player/EntityPlayer.func_70047_e()F#after:aload 0|EntityPlayer|Float",
        "PLAYER_EYE_HEIGHT_CHANGED|entity/player/EntityPlayer.func_70047_e()F#tail|EntityPlayer float|float",
    })
    void thePlaceTakesTheHook(String site, String key, String offered, String answer) throws Exception {
        check((CoremodSites.Site) CoremodSitesMore1122.class.getField(site).get(null), key, offered, answer);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "BIPED_ANGLES|client/model/ModelBiped.func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V#after:putfield net/minecraft/client/model/ModelRenderer.field_78795_f F"
                + "|ModelBiped Entity float float float float float float|",
        "BIPED_ANGLES|client/model/ModelBiped.func_78087_a(FFFFFFLnet/minecraft/entity/Entity;)V#after:getfield net/minecraft/client/model/ModelBiped.field_178720_f "
                + "Lnet/minecraft/client/model/ModelRenderer;|ModelBiped Entity float float float float float float|",
        "ITEM_QUADS_DRAWN|client/renderer/RenderItem.func_180454_a(Lnet/minecraft/item/ItemStack;Lnet/minecraft/client/renderer/block/model/IBakedModel;)V#after:invokespecial "
                + "net/minecraft/client/renderer/RenderItem.func_191961_a(Lnet/minecraft/client/renderer/block/model/IBakedModel;Lnet/minecraft/item/ItemStack;)V|ItemStack IBakedModel|void",
    })
    void theDrawingPlaceTakesTheHook(String site, String key, String offered, String answer) throws Exception {
        check((CoremodSites.Site) CoremodSitesRender1122.class.getField(site).get(null), key, offered, answer);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "SCALED|client/renderer/entity/RenderLivingBase.func_188322_c(Lnet/minecraft/entity/EntityLivingBase;F)F#tail|float EntityLivingBase|float",
        "PLAYER_TURNED|client/renderer/entity/RenderPlayer.func_77043_a(Lnet/minecraft/client/entity/AbstractClientPlayer;FFF)V#tail|RenderPlayer AbstractClientPlayer float|",
        "PLAYER_PARTS|client/renderer/entity/RenderPlayer.func_177137_d(Lnet/minecraft/client/entity/AbstractClientPlayer;)V#tail|RenderPlayer AbstractClientPlayer|",
        "RENDERER|client/renderer/entity/RenderManager.func_78713_a(Lnet/minecraft/entity/Entity;)Lnet/minecraft/client/renderer/entity/Render;#tail|Render Entity|Render",
    })
    void theBodyPlaceTakesTheHook(String site, String key, String offered, String answer) throws Exception {
        check((CoremodSites.Site) org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesBodies1122.class.getField(site).get(null), key, offered, answer);
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "GLINT_RED|client/renderer/entity/layers/LayerArmorBase.func_188364_a(Lnet/minecraft/client/renderer/entity/RenderLivingBase;Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/client/model/ModelBase;FFFFFFF)V#after:ldc 0.38|float EntityLivingBase|float",
        "GLINT_BLUE|client/renderer/entity/layers/LayerArmorBase.func_188364_a(Lnet/minecraft/client/renderer/entity/RenderLivingBase;Lnet/minecraft/entity/EntityLivingBase;Lnet/minecraft/client/model/ModelBase;FFFFFFF)V#after:ldc 0.608|float EntityLivingBase|float",
    })
    void theGlintPlaceTakesTheHook(String site, String key, String offered, String answer) throws Exception {
        check((CoremodSites.Site) org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesPictures1122.class.getField(site).get(null), key, offered, answer);
    }

    /** Whether a hand goes down is asked of the hook in ForgeHooksClient, and whether an empty one is drawn of the hook in ItemRenderer: the two belong together. */
    @org.junit.jupiter.api.Test
    void theHandPlacesTakeTheHooks() throws Exception {
        var place = org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.REEQUIP;
        assertEquals(List.of("net/minecraftforge/client/ForgeHooksClient.shouldCauseReequipAnimation(Lnet/minecraft/item/ItemStack;Lnet/minecraft/item/ItemStack;I)Z"
                + "#replace:func_77973_b()Lnet/minecraft/item/Item;"), Arrays.asList((String[]) read(place, "keys")));
        assertEquals(List.of("ItemStack", "ItemStack", "int"), Arrays.stream((Class<?>[]) read(place, "offered")).map(Class::getSimpleName).toList());
        assertEquals(boolean.class, read(place, "result"));
        check(org.kylebeep.legacyconnector.v1_12_2.client.CoremodSitesR8A1122.EMPTY_HAND, "client/renderer/ItemRenderer.func_187457_a(Lnet/minecraft/client/entity/"
                + "AbstractClientPlayer;FFLnet/minecraft/util/EnumHand;FLnet/minecraft/item/ItemStack;F)V#after:iload 8", "boolean ItemStack", "boolean");
    }

    /** A hook that keeps a slot locked is asked for the clicks in the game's own windows and for the drop key too. */
    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "SLOT_CLICK|inventory/Container.func_184996_a(IILnet/minecraft/inventory/ClickType;Lnet/minecraft/entity/player/EntityPlayer;)Lnet/minecraft/item/ItemStack;#head"
                + "|Container int int ClickType EntityPlayer|boolean",
        "DROP_HELD|entity/player/EntityPlayer.func_71040_bB(Z)Lnet/minecraft/entity/item/EntityItem;#after:aload 0|EntityPlayer boolean|boolean",
    })
    void theClickPlaceTakesTheHook(String site, String key, String offered, String answer) throws Exception {
        check((CoremodSites.Site) CoremodSitesClicks.class.getField(site).get(null), key, offered, answer);
        if (site.equals("DROP_HELD")) {
            check(org.kylebeep.legacyconnector.v1_7_10.bridge.CoremodSitesWorld.DROP_HELD, key, offered, answer);
        }
    }

    /** 1.12.2 asked every player for its eye height, a mod's own that never joined the world too. */
    @org.junit.jupiter.api.Test
    void aPlayerOutsideTheWorldHasEyes() throws ReflectiveOperationException {
        org.kylebeep.legacyconnector.GameForTests.boot();
        var player = org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.level.ServerPlayer.class);
        assertEquals(false, CoremodSitesMore1122.made(player), "its constructor asks");
        org.kylebeep.legacyconnector.Allocated.set(player, net.minecraft.world.entity.player.Player.class, "inventory", new net.minecraft.world.entity.player.Inventory(player));
        org.kylebeep.legacyconnector.Allocated.set(player, net.minecraft.world.entity.player.Player.class, "inventoryMenu",
                org.kylebeep.legacyconnector.Allocated.of(net.minecraft.world.inventory.InventoryMenu.class));
        assertEquals(false, CoremodSitesMore1122.made(player), "still in its constructor");
        org.kylebeep.legacyconnector.Allocated.set(player, net.minecraft.server.level.ServerPlayer.class, "gameMode",
                org.kylebeep.legacyconnector.Allocated.of(net.minecraft.server.level.ServerPlayerGameMode.class));
        assertTrue(CoremodSitesMore1122.made(player));
        assertEquals(false, player.isAddedToLevel());
    }

    private static void check(CoremodSites.Site s, String key, String offered, String answer) throws Exception {
        String[] keys = (String[]) read(s, "keys");
        assertTrue(Arrays.asList(keys).contains("net/minecraft/" + key), () -> Arrays.toString(keys));
        assertEquals(List.of(offered.split(" ")), Arrays.stream((Class<?>[]) read(s, "offered")).map(Class::getSimpleName).toList());
        Class<?> result = (Class<?>) read(s, "result");
        assertEquals(answer, result == null ? null : result.getSimpleName());
    }

    private static Object read(CoremodSites.Site s, String name) throws ReflectiveOperationException {
        Field f = CoremodSites.Site.class.getDeclaredField(name);
        f.setAccessible(true);
        return f.get(s);
    }
}
