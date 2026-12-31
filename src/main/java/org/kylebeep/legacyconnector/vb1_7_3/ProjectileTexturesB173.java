package org.kylebeep.legacyconnector.vb1_7_3;

import java.nio.file.Files;
import java.util.*;
import java.util.function.Supplier;
import net.minecraft.resources.ResourceLocation;
import org.kylebeep.legacyconnector.core.LegacyModRecord;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;

/** Constant textures bound by registered legacy renderers, without loading client render classes on a server. */
public final class ProjectileTexturesB173 {
    private record Texture(ResourceLocation id, byte[] png) {}
    private static final Map<String,Texture> TEXTURES=new java.util.concurrent.ConcurrentHashMap<>();
    private static final Map<String,net.minecraft.world.item.ItemStack> SPRITES=new java.util.concurrent.ConcurrentHashMap<>();
    public static final ResourceLocation FALLBACK=ResourceLocation.withDefaultNamespace("textures/entity/projectiles/arrow.png");

    public static void discover() {
        org.kylebeep.legacyconnector.core.LoadSteps.each(org.kylebeep.legacyconnector.core.LegacyMods.all(),"the projectile textures of",mod->mod,mod->{
            if(PlatformB173.VERSION.equals(mod.version) && mod.instance!=null)
                registrations(mod,mod.mainClassName.replace('.','/'),"AddRenderer",new HashSet<>());
        });
    }
    private static ClassNode read(LegacyModRecord mod,String name) throws java.io.IOException {
        var path=mod.container.getModInfo().getOwningFile().getFile().findResource((name+".class").split("/"));
        ClassNode node=new ClassNode();new ClassReader(Files.readAllBytes(path)).accept(node,ClassReader.SKIP_DEBUG|ClassReader.SKIP_FRAMES);return node;
    }
    private static void registrations(LegacyModRecord mod,String owner,String method,Set<String> seen) {
        if(!owner.startsWith("legacyconnector_b173/") || !seen.add(owner+"#"+method))return;
        try {
            for(MethodNode m:read(mod,owner).methods) {
                if(!m.name.equals(method))continue;
                String entity=null,renderer=null;
                FieldInsnNode spriteField=null;
                boolean itemTexture=false;
                Integer tile=null;
                for(var ins:m.instructions) {
                    if(ins instanceof LdcInsnNode ldc && ldc.cst instanceof Type t) { entity=t.getInternalName();renderer=null;spriteField=null;itemTexture=false;tile=null; }
                    if(ins instanceof TypeInsnNode type && type.getOpcode()==Opcodes.NEW && entity!=null && renderer==null)renderer=type.desc;
                    if(ins instanceof FieldInsnNode field && field.getOpcode()==Opcodes.GETSTATIC && field.desc.equals("Llegacyconnector/vb1_7_3/net/minecraft/item/Item;"))spriteField=field;
                    if(ins instanceof MethodInsnNode call) {
                        if(call.name.equals("getTextureId") && call.desc.equals("(I)I")) {
                            var previous=ins.getPrevious();while(previous!=null && previous.getOpcode()<0)previous=previous.getPrevious();
                            itemTexture=previous!=null && previous.getOpcode()==Opcodes.ICONST_0;
                        }
                        // new ProjectileEntityRenderer(index): the tile itself, a constant or a field ModLoader.addOverride's answer was put in
                        if(call.name.equals("<init>") && call.desc.equals("(I)V") && renderer!=null && call.owner.equals(renderer)
                                && renderer.endsWith("/ProjectileEntityRenderer"))tile=tile(mod,ins);
                        if(call.getOpcode()==Opcodes.INVOKESTATIC && call.desc.contains("Ljava/util/Map;"))registrations(mod,call.owner,call.name,seen);
                        if(call.name.equals("put") && call.owner.equals("java/util/Map")) {
                            if(entity!=null && renderer!=null) {
                                if(renderer.endsWith("/ProjectileEntityRenderer") && itemTexture && spriteField!=null) sprite(mod,entity,spriteField);
                                else if(renderer.endsWith("/ProjectileEntityRenderer") && tile!=null)tileSprite(entity,tile);
                                else if(renderer.startsWith("legacyconnector_b173/"))texture(mod,entity,renderer);
                            }
                            entity=null;renderer=null;
                        }
                    }
                }
            }
        } catch(java.io.IOException | RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").debug("Could not inspect renderer registrations {}",owner,e);
        }
    }
    private static Integer tile(LegacyModRecord mod,AbstractInsnNode constructor) {
        var argument=constructor.getPrevious();while(argument!=null && argument.getOpcode()<0)argument=argument.getPrevious();
        if(argument instanceof IntInsnNode constant)return constant.operand;
        if(argument instanceof LdcInsnNode constant && constant.cst instanceof Integer value)return value;
        if(argument instanceof InsnNode constant && constant.getOpcode()>=Opcodes.ICONST_0 && constant.getOpcode()<=Opcodes.ICONST_5)return constant.getOpcode()-Opcodes.ICONST_0;
        if(!(argument instanceof FieldInsnNode field) || field.getOpcode()!=Opcodes.GETSTATIC || !field.desc.equals("I"))return null;
        try {
            Class<?> owner=Class.forName(field.owner.replace('/','.'),false,mod.instance.getClass().getClassLoader());
            if(owner.getModule()!=mod.instance.getClass().getModule())return null;
            var declared=owner.getDeclaredField(field.name);
            return declared.trySetAccessible()?declared.getInt(null):null;
        } catch(ReflectiveOperationException | LinkageError e) {return null;}
    }
    /** The item sheet's tile is what an item shows: the item of that tile, a mod's own before the base game's (whose tiles a mod may share). */
    private static void tileSprite(String entity,int tile) {
        net.minecraft.world.item.ItemStack found=itemOf(tile);
        if(!found.isEmpty())SPRITES.put(entity.replace('/','.'),found);
    }
    static net.minecraft.world.item.ItemStack itemOf(int tile) {
        var items=legacyconnector.vb1_7_3.net.minecraft.item.Item.ITEMS;
        for(boolean own:new boolean[]{true,false})for(int id=256;id<items.length;id++) {
            var item=items[id];
            if(item==null || own!=ContentB173.items().contains(item))continue;
            if(item instanceof legacyconnector.vb1_7_3.net.minecraft.src.forge.ITextureProvider)continue; // a tile of its own sheet
            try {
                if(item.getTextureId(0)!=tile)continue;
                var stack=StacksB173.toModern(id,1,0);
                if(!stack.isEmpty())return stack;
            } catch(RuntimeException | LinkageError failed) { /* an item that cannot name its tile now */ }
        }
        return net.minecraft.world.item.ItemStack.EMPTY;
    }
    private static void sprite(LegacyModRecord mod,String entity,FieldInsnNode field) {
        try {
            Class<?> owner=Class.forName(field.owner.replace('/','.'),false,mod.instance.getClass().getClassLoader());
            if(owner.getModule()!=mod.instance.getClass().getModule())return;
            Object value=org.kylebeep.legacyconnector.util.Declared.publicField(owner,field.name).get(null);
            if(value instanceof legacyconnector.vb1_7_3.net.minecraft.item.Item item)
                SPRITES.put(entity.replace('/','.'),StacksB173.toModern(item.id,1,0));
        } catch(ReflectiveOperationException | LinkageError e) {
            org.slf4j.LoggerFactory.getLogger("LegacyConnector/b1.7.3").debug("Could not inspect projectile item {}",entity,e);
        }
    }
    public static net.minecraft.world.item.ItemStack sprite(Class<?> entity) {
        return SPRITES.getOrDefault(entity.getName(),net.minecraft.world.item.ItemStack.EMPTY).copy();
    }
    private static void texture(LegacyModRecord mod,String entity,String renderer) throws java.io.IOException {
        Set<String> paths=new LinkedHashSet<>();
        for(MethodNode method:read(mod,renderer).methods)for(var ins:method.instructions) {
            if(ins instanceof MethodInsnNode call && call.name.equals("bindTexture") && call.desc.equals("(Ljava/lang/String;)V")) {
                var prev=ins.getPrevious();while(prev!=null && prev.getOpcode()<0)prev=prev.getPrevious();
                if(prev instanceof LdcInsnNode ldc && ldc.cst instanceof String path && path.endsWith(".png"))paths.add(path);
            }
        }
        // Animated/conditional selections need a real renderer bridge; don't guess among several textures.
        if(paths.size()!=1)return;
        String path=paths.iterator().next().replaceFirst("^/","");
        var file=mod.container.getModInfo().getOwningFile().getFile().findResource(path.split("/"));
        if(!Files.isRegularFile(file))return;
        var id=ResourceLocation.fromNamespaceAndPath(mod.modernId,"textures/b173/projectiles/"+renderer.substring(renderer.lastIndexOf('/')+1).toLowerCase(Locale.ROOT)+".png");
        TEXTURES.put(entity.replace('/','.'),new Texture(id,Files.readAllBytes(file)));
    }
    public static ResourceLocation of(Class<?> entity) { var t=TEXTURES.get(entity.getName());return t==null?FALLBACK:t.id; }
    public static void contribute(Map<String,Supplier<byte[]>> out) {
        for(var t:TEXTURES.values())out.put("assets/"+t.id.getNamespace()+"/"+t.id.getPath(),()->t.png);
    }
}
