package org.kylebeep.legacyconnector.vb1_7_3;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.registry.ArmorMaterialEntries;

/** ModLoader armor texture prefixes become native armor-material layers using the original PNG bytes. */
public final class ArmorMaterialsB173 {
    private static boolean installed;
    private ArmorMaterialsB173(){}
    static synchronized void install(){
        if(installed)return;installed=true;
        org.kylebeep.legacyconnector.core.pack.GeneratedPack.addContributor((pack,out)->{
            if(pack!=net.minecraft.server.packs.PackType.CLIENT_RESOURCES)return;
            for(var item:ContentB173.items())if(item instanceof legacyconnector.vb1_7_3.net.minecraft.item.ArmorItem armor
                    &&armor.mcc$modern instanceof LegacyB173ArmorItem){
                String prefix=prefix(armor);
                var owner=armor.mcc$owner instanceof LegacyModRecord mod?mod:null;
                var asset=asset(owner==null?"legacyconnector":owner.modernId,prefix);
                for(int layer=1;layer<=2;layer++){
                    String original="armor/"+prefix+"_"+layer+".png";
                    java.nio.file.Path source=null;
                    if(owner!=null){var path=owner.container.getModInfo().getOwningFile().getFile().findResource(original.split("/"));if(Files.isRegularFile(path))source=path;}
                    if(source==null)for(var mod:org.kylebeep.legacyconnector.core.LegacyMods.all())if(PlatformB173.VERSION.equals(mod.version)){
                        var path=mod.container.getModInfo().getOwningFile().getFile().findResource(original.split("/"));if(Files.isRegularFile(path)){source=path;break;}
                    }
                    if(source!=null){var file=source;var texture=texture(asset,layer);out.put("assets/"+texture.getNamespace()+"/"+texture.getPath(),()->{
                        try{return Files.readAllBytes(file);}catch(java.io.IOException error){throw new java.io.UncheckedIOException(error);}
                    });}
                }
            }
        });
    }
    private static final Map<LegacyModRecord,List<String>> OWN_NAMES=new java.util.concurrent.ConcurrentHashMap<>();
    /** The armor names of the mod's own copy of the player renderer by render index (the loader reads them, BetaDeobfuscator.ARMOR_NAMES); empty without one. */
    static List<String> ownNames(LegacyModRecord mod){
        if(mod==null||mod.container==null)return List.of();
        return OWN_NAMES.computeIfAbsent(mod,m->{
            var file=m.container.getModInfo().getOwningFile().getFile().findResource("META-INF","legacyconnector-armor-names.txt");
            try{return Files.isRegularFile(file)?List.copyOf(Files.readAllLines(file,StandardCharsets.UTF_8)):List.of();}
            catch(java.io.IOException error){throw new java.io.UncheckedIOException(error);}
        });
    }
    /** The set of an armor item: the name its render index has in the list of its mod's own player renderer, else in the game's list with what mods added. */
    static String prefix(legacyconnector.vb1_7_3.net.minecraft.item.ArmorItem armor){
        return prefix(ownNames(armor.mcc$owner instanceof LegacyModRecord mod?mod:null),armor.textureIndex);
    }
    static String prefix(List<String> own,int index){
        return index>=0&&index<own.size()?own.get(index):ContentB173.armorTexture(index);
    }
    static ArmorItem.Type type(int slot){return switch(slot){
        case 0->ArmorItem.Type.HELMET;case 1->ArmorItem.Type.CHESTPLATE;case 2->ArmorItem.Type.LEGGINGS;case 3->ArmorItem.Type.BOOTS;
        default->throw new IllegalArgumentException("Beta armor slot "+slot);
    };}
    static ResourceLocation asset(String namespace,String prefix){
        return ResourceLocation.fromNamespaceAndPath(namespace,"beta/"+HexFormat.of().formatHex(prefix.getBytes(StandardCharsets.UTF_8)));
    }
    static ResourceLocation texture(ResourceLocation asset,int layer){
        return asset.withPath(path->"textures/models/armor/"+path+"_layer_"+layer+".png");
    }
    private static final Map<String,Optional<ResourceLocation>> OWN=new java.util.concurrent.ConcurrentHashMap<>();
    private static final Set<Class<?>> FAILED=java.util.concurrent.ConcurrentHashMap.newKeySet();
    /** The file an armor item names through Forge's {@code IArmorTextureProvider}, or null: it is no provider, names none, or no mod has the file. */
    static ResourceLocation ownTexture(legacyconnector.vb1_7_3.net.minecraft.item.ArmorItem armor){
        if(!(armor instanceof legacyconnector.vb1_7_3.net.minecraft.src.forge.IArmorTextureProvider provider))return null;
        String file;
        try{file=provider.getArmorTextureFile();}catch(RuntimeException|LinkageError error){
            if(FAILED.add(armor.getClass()))org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").warn("The armor texture callback of {} failed (logged once)",armor.getClass().getName(),error);
            return null;
        }
        if(file==null||file.isEmpty())return null;
        var owner=armor.mcc$owner instanceof LegacyModRecord mod?mod:null;
        return OWN.computeIfAbsent((owner==null?"":owner.modernId)+'\0'+file,key->{
            var texture=MobTexturesB173.resolve(owner,file);
            return texture.getPath().equals("missingno")?Optional.empty():Optional.of(texture);
        }).orElse(null);
    }
    static Holder<ArmorMaterial> material(legacyconnector.vb1_7_3.net.minecraft.item.ArmorItem armor){
        String prefix=prefix(armor);
        String namespace=armor.mcc$owner instanceof LegacyModRecord mod?mod.modernId:"legacyconnector";
        ResourceLocation asset=asset(namespace,prefix);
        // Built-in Beta prefixes use the native equivalents if no mod supplied a replacement PNG.
        String vanilla=switch(prefix){case "cloth"->"leather";case "chain"->"chainmail";case "iron","diamond"->prefix;case "gold"->"gold";default->null;};
        if(vanilla!=null){
            boolean replacement=false;
            for(var mod:org.kylebeep.legacyconnector.core.LegacyMods.all())if(PlatformB173.VERSION.equals(mod.version)
                    &&Files.isRegularFile(mod.container.getModInfo().getOwningFile().getFile().findResource("armor",prefix+"_1.png"))){replacement=true;break;}
            if(!replacement)asset=ResourceLocation.withDefaultNamespace(vanilla);
        }
        // The entry is named by the slot alone: a mod may add its armor names on the client only, and both sides must register the same id.
        var type=type(armor.equipmentSlot);
        return ArmorMaterialEntries.register(ResourceLocation.fromNamespaceAndPath(namespace,"beta/armor_"+type.getName()),
                new ArmorMaterial(Map.of(type,armor.maxProtection),0,
                        net.minecraft.sounds.SoundEvents.ARMOR_EQUIP_GENERIC,()->net.minecraft.world.item.crafting.Ingredient.EMPTY,
                        List.of(new ArmorMaterial.Layer(asset)),0,0));
    }
}
