package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;
import legacyconnector.vb1_7_3.net.minecraft.item.ArmorItem;
import legacyconnector.vb1_7_3.net.minecraft.item.Item;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.registries.BuiltInRegistries;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class ArmorMaterialEntryB173Test {
    @BeforeAll static void bootstrap() throws Exception {NativeStackComponentsB173Test.bootstrap();}
    @Test void theMaterialOfBetaArmorIsRegistered(){
        VanillaB173.modernItem(298,0);
        var armor=assertInstanceOf(ArmorItem.class,Item.ITEMS[298]);
        var registry=(MappedRegistry<?>)BuiltInRegistries.ARMOR_MATERIAL;
        registry.unfreeze();
        try{
            var first=ArmorMaterialsB173.material(armor);var second=ArmorMaterialsB173.material(armor);
            for(var held:java.util.List.of(first,second)){
                assertNotNull(held.getKey(),"the material has no key");
                assertSame(held.value(),BuiltInRegistries.ARMOR_MATERIAL.get(held.getKey()));
            }
            assertNotEquals(first.getKey(),second.getKey());
        }finally{registry.freeze();}
    }
}
