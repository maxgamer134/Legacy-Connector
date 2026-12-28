package org.kylebeep.legacyconnector.vb1_7_3;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.HexFormat;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackType;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.kylebeep.legacyconnector.core.LegacyMods;
import org.kylebeep.legacyconnector.core.pack.GeneratedPack;

/** Original entity PNGs are resources in the native pack, including conditional renderer texture choices. */
public final class MobTexturesB173 implements GeneratedPack.Contributor {
    /** Vanilla Beta's powered-creeper layer, renamed when entity textures were reorganized. */
    private static final Map<String,String> VANILLA=Map.ofEntries(Map.entry("armor/power.png","textures/entity/creeper/creeper_armor.png"),
            Map.entry("item/sign.png","textures/entity/signs/oak.png"),
            Map.entry("mob/saddle.png","textures/entity/pig/pig_saddle.png"),
            // base-game mob sheets a mod's subclass keeps (same UV layout as the modern models)
            Map.entry("mob/cow.png","textures/entity/cow/cow.png"),Map.entry("mob/pig.png","textures/entity/pig/pig.png"),
            Map.entry("mob/chicken.png","textures/entity/chicken.png"),Map.entry("mob/sheep.png","textures/entity/sheep/sheep.png"),
            Map.entry("mob/sheep_fur.png","textures/entity/sheep/sheep_fur.png"),
            Map.entry("mob/spider.png","textures/entity/spider/spider.png"),Map.entry("mob/spider_eyes.png","textures/entity/spider_eyes.png"),
            Map.entry("mob/creeper.png","textures/entity/creeper/creeper.png"),Map.entry("mob/wolf.png","textures/entity/wolf/wolf.png"),
            Map.entry("mob/wolf_angry.png","textures/entity/wolf/wolf_angry.png"),Map.entry("mob/wolf_tame.png","textures/entity/wolf/wolf_tame.png"),
            Map.entry("mob/skeleton.png","textures/entity/skeleton/skeleton.png"),Map.entry("mob/squid.png","textures/entity/squid/squid.png"));
    private static String path(String name){
        if(name==null)return null;String p=name.replace('\\','/');while(p.startsWith("/"))p=p.substring(1);
        if(p.isEmpty()||p.contains(":")||java.util.Arrays.asList(p.split("/")).contains(".."))return null;return p;
    }
    private static Identifier id(LegacyModRecord mod,String path){return Identifier.fromNamespaceAndPath(mod.modernId,"textures/b173/entity/"+HexFormat.of().formatHex(path.getBytes(StandardCharsets.UTF_8))+".png");}
    public static Identifier resolve(LegacyModRecord mod,String name){
        String p=path(name);if(p==null)return Identifier.withDefaultNamespace("missingno");
        if(mod!=null&&Files.isRegularFile(mod.container.getModInfo().getOwningFile().getFile().findResource(p.split("/"))))return id(mod,p);
        for(var other:LegacyMods.all())if(PlatformB173.VERSION.equals(other.version)&&Files.isRegularFile(other.container.getModInfo().getOwningFile().getFile().findResource(p.split("/"))))return id(other,p);
        String vanilla=VANILLA.get(p);if(vanilla!=null)return Identifier.withDefaultNamespace(vanilla);
        if(MOB_SHEETS.containsKey(p))return Identifier.fromNamespaceAndPath("legacyconnector","textures/b173/"+p);
        if(GUI_SHEETS.contains(p))return Identifier.fromNamespaceAndPath("legacyconnector","textures/b173/gui/"+p.substring("gui/".length()));
        return Identifier.withDefaultNamespace("missingno");
    }
    /** Biped skins that are twice as high now (second layers below); the upper half is Beta's sheet. The pack carries it under the Beta path. */
    public static final Map<String,String> MOB_SHEETS=Map.of("mob/zombie.png","textures/entity/zombie/zombie.png","mob/pigzombie.png","textures/entity/piglin/zombified_piglin.png",
            "mob/char.png","textures/entity/player/wide/steve.png");
    /** The part of a skin a Beta model reads: twice as wide as high, from the top. */
    public static java.awt.image.BufferedImage upperHalf(java.awt.image.BufferedImage skin){
        return skin.getHeight()*2<=skin.getWidth()?skin:skin.getSubimage(0,0,skin.getWidth(),skin.getWidth()/2);
    }
    /** Vanilla GUI sheets a renderer may bind by their b1.7.3 path (the HUD of a mod's frame callback); the pack carries them. */
    private static final java.util.Set<String> GUI_SHEETS=java.util.Set.of("gui/icons.png","gui/gui.png","gui/container.png","gui/crafting.png","gui/trap.png","gui/inventory.png","gui/furnace.png");
    private static void sheets(String folder,Map<String,java.awt.image.BufferedImage> sheets,Map<String,Supplier<byte[]>> out){
        for(var sheet:sheets.entrySet()){
            var bytes=new java.io.ByteArrayOutputStream();
            try{javax.imageio.ImageIO.write(sheet.getValue(),"png",bytes);}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}
            byte[] data=bytes.toByteArray();out.put("assets/legacyconnector/textures/b173/"+folder+sheet.getKey(),()->data);
        }
    }
    @Override public void contribute(PackType type,Map<String,Supplier<byte[]>> out){
        if(type!=PackType.CLIENT_RESOURCES)return;
        // the vanilla sheets come from the client's resource manager; a dedicated server (the self test) must not load client classes
        if(net.neoforged.fml.loading.FMLEnvironment.getDist().isClient()){
            sheets("gui/",org.kylebeep.legacyconnector.vb1_7_3.client.ClientGuiB173.guiSheets(),out);
            sheets("",org.kylebeep.legacyconnector.vb1_7_3.client.ClientGuiB173.mobSheets(),out);
        }
        for(var mod:LegacyMods.all())if(PlatformB173.VERSION.equals(mod.version)){
            var root=org.kylebeep.legacyconnector.core.ModFileRoots.of(mod.container.getModInfo().getOwningFile().getFile());
            try(var files=Files.walk(root)){
                for(var file:files.filter(Files::isRegularFile).filter(p->p.toString().toLowerCase(java.util.Locale.ROOT).endsWith(".png")).toList()){
                    String p=root.relativize(file).toString().replace('\\','/');var location=id(mod,p);
                    out.put("assets/"+location.getNamespace()+"/"+location.getPath(),()->{try{return Files.readAllBytes(file);}catch(java.io.IOException e){throw new java.io.UncheckedIOException(e);}});
                }
            }catch(java.io.IOException e){throw new java.io.UncheckedIOException("Cannot expose Beta mob textures of "+mod.modernId,e);}
        }
    }
}
