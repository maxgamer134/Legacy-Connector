"""Builds the fixture mods of torch-rail-colour-105.js (fix1710, fix1122, fix189c, fixb173, fix125) from the sources below into run-subtest/mods/<version>/.
Run from the checkout with JAVA_HOME set to a JDK 21. The jars hold only this file's code, compiled against small stubs."""
import os,subprocess,shutil,zipfile
R='build/fixtures-105'; shutil.rmtree(R,ignore_errors=True)
JH=os.environ['JAVA_HOME']+'/bin/'
def w(p,s): os.makedirs(os.path.dirname(p),exist_ok=True); open(p,'w').write(s)
def build(v,stubs,name,src,mcv):
    s,m=f'{R}/s{v}',f'{R}/m{v}'
    for q,t in stubs.items():
        pk,c=q.rsplit('.',1); w(f"{s}/{q.replace('.','/')}.java",f"package {pk}; {t}")
    w(f'{m}/{name}/{name.capitalize()}.java',src)
    ss=[os.path.join(d,f) for d,_,fs in os.walk(s) for f in fs]
    subprocess.check_call([JH+'javac','--release','8','-nowarn','-Xlint:-options','-d',f'{R}/c{v}']+ss)
    subprocess.check_call([JH+'javac','--release','8','-nowarn','-Xlint:-options','-cp',f'{R}/c{v}','-d',f'{R}/o{v}',f'{m}/{name}/{name.capitalize()}.java'])
    os.makedirs(f'run-subtest/mods/{mcv}',exist_ok=True)
    with zipfile.ZipFile(f'run-subtest/mods/{mcv}/{name}.jar','w') as z:
        for d,_,fs in os.walk(f'{R}/o{v}'):
            for f in fs: p=os.path.join(d,f); z.write(p,os.path.relpath(p,f'{R}/o{v}'))
        z.writestr('mcmod.info','[{"modid":"%s","name":"%s","version":"1","mcversion":"%s"}]'%(name,name,mcv))
def common(F,B,bf):
    return {
 F+'.common.Mod':'import java.lang.annotation.*; @Retention(RetentionPolicy.RUNTIME) public @interface Mod { String modid(); String name() default ""; String version() default ""; String acceptedMinecraftVersions() default ""; @Retention(RetentionPolicy.RUNTIME) @interface EventHandler {} }',
 F+'.common.event.FMLInitializationEvent':'public class FMLInitializationEvent {}',
 F+'.common.eventhandler.SubscribeEvent':'import java.lang.annotation.*; @Retention(RetentionPolicy.RUNTIME) public @interface SubscribeEvent {}',
 F+'.common.eventhandler.EventBus':'public class EventBus { public void register(Object o){} }',
 F+'.common.registry.GameRegistry':f'public class GameRegistry {{ public static void registerWorldGenerator({F}.common.IWorldGenerator g,int w){{}} }}',
 'net.minecraftforge.common.MinecraftForge':f'public class MinecraftForge {{ public static final {F}.common.eventhandler.EventBus EVENT_BUS=null; }}',
 B:f'public class {B.rsplit(".",1)[1]} {{ {bf} }}'}
def ev(B,fields): 
    return f'public class BiomeEvent {{ {("public final "+B+" biome=null;") if fields else ("public "+B+" getBiome(){return null;}")} public static class BiomeColor extends BiomeEvent {{ {"public final int originalColor=0; public int newColor;" if fields else "public int getOriginalColor(){return 0;} public void setNewColor(int c){}"} }} public static class GetGrassColor extends BiomeColor {{}} public static class GetFoliageColor extends BiomeColor {{}} public static class GetWaterColor extends BiomeColor {{}} }}'
BB='net.minecraft.world.biome.BiomeGenBase'; EV='net.minecraftforge.event.terraingen.BiomeEvent'
c='cpw.mods.fml'; s=common(c,BB,'public static final BiomeGenBase field_76771_b=null,field_76772_c=null;')
s[EV]=ev(BB,True)
s['net.minecraft.block.Block']='public class Block { public Block func_149663_c(String n){return this;} }'
s['net.minecraft.init.Blocks']='import net.minecraft.block.*; public class Blocks { public static final Block field_150348_b=null,field_150478_aa=null,field_150442_at=null,field_150430_aB=null,field_150448_aq=null,field_150460_al=null,field_150367_z=null; public static final Block field_150429_aA=null; public static final BlockChest field_150486_ae=null; }'
s['net.minecraft.block.BlockChest']='public class BlockChest extends Block { protected BlockChest(int t){} }'
s['net.minecraft.block.BlockFurnace']='public class BlockFurnace extends Block { protected BlockFurnace(boolean l){} public void func_149726_b(net.minecraft.world.World w,int x,int y,int z){} public void func_149689_a(net.minecraft.world.World w,int x,int y,int z,net.minecraft.entity.EntityLivingBase e,net.minecraft.item.ItemStack s){} }'
s['net.minecraft.block.BlockDispenser']='public class BlockDispenser extends Block { protected BlockDispenser(){} }'
s['net.minecraft.entity.EntityLivingBase']='public class EntityLivingBase {}'
s['net.minecraft.item.ItemStack']='public class ItemStack {}'
s[c+'.common.registry.GameRegistry']='public class GameRegistry { public static void registerWorldGenerator(cpw.mods.fml.common.IWorldGenerator g,int w){} public static net.minecraft.block.Block registerBlock(net.minecraft.block.Block b,String n){return null;} }'
s['net.minecraft.nbt.NBTTagCompound']='public class NBTTagCompound {}'
s['net.minecraft.world.gen.structure.StructureBoundingBox']='public class StructureBoundingBox { public StructureBoundingBox(int a,int b,int c,int d,int e,int f){} }'
s['net.minecraft.world.gen.structure.StructureComponent']='import net.minecraft.block.Block; import net.minecraft.world.World; public abstract class StructureComponent { protected StructureBoundingBox field_74887_e; protected int field_74885_f; protected StructureComponent(){} protected abstract void func_143012_a(net.minecraft.nbt.NBTTagCompound t); protected abstract void func_143011_b(net.minecraft.nbt.NBTTagCompound t); public abstract boolean func_74875_a(World w,java.util.Random r,StructureBoundingBox b); protected void func_151550_a(World w,Block b,int m,int x,int y,int z,StructureBoundingBox s){} protected int func_151555_a(Block b,int m){return m;} }'
s['net.minecraft.world.World']='public class World { public boolean func_147465_d(int x,int y,int z,net.minecraft.block.Block b,int m,int f){return false;} public boolean func_72921_c(int x,int y,int z,int m,int f){return false;} public int func_72805_g(int x,int y,int z){return 0;} }'
s['net.minecraft.world.chunk.IChunkProvider']='public interface IChunkProvider {}'
s[c+'.common.IWorldGenerator']='public interface IWorldGenerator { void generate(java.util.Random r,int cx,int cz,net.minecraft.world.World w,net.minecraft.world.chunk.IChunkProvider a,net.minecraft.world.chunk.IChunkProvider b); }'
# in 1.7.10 lever and redstone torch are plain Block fields
build('1710',s,'fix1710','''package fix1710; import cpw.mods.fml.common.*; import cpw.mods.fml.common.event.*; import cpw.mods.fml.common.eventhandler.*; import cpw.mods.fml.common.registry.*; import net.minecraft.block.Block; import net.minecraft.init.Blocks; import net.minecraft.world.World; import net.minecraft.world.biome.BiomeGenBase; import net.minecraft.world.chunk.IChunkProvider; import net.minecraftforge.common.MinecraftForge; import net.minecraftforge.event.terraingen.BiomeEvent;
@Mod(modid="fix1710",name="Fix1710",version="1") public class Fix1710 implements IWorldGenerator {
 int n;
 static class Oven extends net.minecraft.block.BlockFurnace { Oven(){ super(false); } }
 static class Shooter extends net.minecraft.block.BlockDispenser {}
 static class Crate extends net.minecraft.block.BlockChest { Crate(){ super(0); } }
 static class Variant extends net.minecraft.block.BlockFurnace { Variant(){ super(false); }
  public void func_149726_b(World w,int x,int y,int z){ int k=w.func_72805_g(x,y,z); super.func_149726_b(w,x,y,z); w.func_72921_c(x,y,z,k,2); }
  public void func_149689_a(World w,int x,int y,int z,net.minecraft.entity.EntityLivingBase e,net.minecraft.item.ItemStack s){ int k=w.func_72805_g(x,y,z); super.func_149689_a(w,x,y,z,e,s); w.func_72921_c(x,y,z,k,2); } }
 static Block oven,shooter,crate,variant;
 static Block reg(Block b,String n){ b.func_149663_c(n); GameRegistry.registerBlock(b,n); return b; }
 static void pairs(World w,int x,int z,Block c){ Block s=Blocks.field_150348_b;
  w.func_147465_d(x,122,z,c,0,2); w.func_147465_d(x+1,122,z,c,0,2);
  w.func_147465_d(x,124,z+1,s,0,2); w.func_147465_d(x,124,z,c,0,2); w.func_147465_d(x+1,124,z,c,0,2);
  w.func_147465_d(x+1,126,z,s,0,2); w.func_147465_d(x,126,z,c,0,2); w.func_147465_d(x,126,z+1,c,0,2);
  w.func_147465_d(x,128,z,c,0,2); w.func_147465_d(x,128,z+1,c,0,2); }
 @Mod.EventHandler public void init(FMLInitializationEvent e){ oven=reg(new Oven(),"oven"); shooter=reg(new Shooter(),"shooter"); crate=reg(new Crate(),"crate"); variant=reg(new Variant(),"variant"); GameRegistry.registerWorldGenerator(this,1); MinecraftForge.EVENT_BUS.register(this); }
 @SubscribeEvent public void grass(BiomeEvent.GetGrassColor e){ if(e.biome==BiomeGenBase.field_76772_c) e.newColor=(n++&1)==0?0x112233:0x332211; }
 @SubscribeEvent public void water(BiomeEvent.GetWaterColor e){ if(e.biome==BiomeGenBase.field_76771_b) e.newColor=0xFF0000; }
 static void ring(World w,int x,int y,int z,Block b,int e,int we,int s,int no){ w.func_147465_d(x,y,z,Blocks.field_150348_b,0,2); w.func_147465_d(x+1,y,z,b,e,2); w.func_147465_d(x-1,y,z,b,we,2); w.func_147465_d(x,y,z+1,b,s,2); w.func_147465_d(x,y,z-1,b,no,2); }
 static class Piece extends net.minecraft.world.gen.structure.StructureComponent {
  Piece(int x,int y,int z,int mode){ boolean turned=(mode&1)==1; field_74885_f=mode; field_74887_e=new net.minecraft.world.gen.structure.StructureBoundingBox(x,y,z,x+(turned?3:8),y+3,z+(turned?8:3)); }
  protected void func_143012_a(net.minecraft.nbt.NBTTagCompound t){} protected void func_143011_b(net.minecraft.nbt.NBTTagCompound t){}
  void p(World w,Block b,int m,int x,int y,int z){ func_151550_a(w,b,func_151555_a(b,m),x,y,z,field_74887_e); }
  public boolean func_74875_a(World w,java.util.Random r,net.minecraft.world.gen.structure.StructureBoundingBox bb){
   for(int i=0;i<9;i++){ p(w,Blocks.field_150348_b,0,i,0,0); p(w,Blocks.field_150448_aq,0,i,1,0); p(w,Blocks.field_150348_b,0,i,1,3); }
   p(w,Blocks.field_150478_aa,0,1,1,2); p(w,Blocks.field_150460_al,3,3,1,2); p(w,Blocks.field_150367_z,3,5,1,2); p(w,Blocks.field_150486_ae,0,7,1,2); return true; } }
 public void generate(java.util.Random r,int cx,int cz,World w,IChunkProvider a,IChunkProvider b){ if(cx==45&&cz==40){ for(int m=0;m<4;m++) new Piece(728,120+m*8,648,m).func_74875_a(w,r,null); return; } if(cx!=40||cz!=40) return; int x=cx*16+8,z=cz*16+8;
  ring(w,x,100,z,Blocks.field_150478_aa,0,0,0,0); ring(w,x,102,z,Blocks.field_150429_aA,0,0,0,0); ring(w,x,104,z,Blocks.field_150478_aa,1,2,3,4); ring(w,x,106,z,Blocks.field_150442_at,1,2,3,4); ring(w,x,108,z,Blocks.field_150430_aB,1,2,3,4);
  ring(w,x,114,z,Blocks.field_150460_al,2,2,2,2); ring(w,x,116,z,Blocks.field_150367_z,1,1,1,1); ring(w,x,118,z,Blocks.field_150486_ae,0,0,0,0); w.func_147465_d(x+5,114,z,Blocks.field_150460_al,4,2);
  for(int d=0;d<=32;d+=32){ int q=x+d; pairs(w,q,z,Blocks.field_150486_ae); ring(w,q,130,z,oven,0,0,0,0); ring(w,q,132,z,shooter,0,0,0,0); ring(w,q,134,z,crate,0,0,0,0); ring(w,q,136,z,variant,6,7,8,9); }
  ring(w,x+32,100,z,Blocks.field_150478_aa,0,0,0,0); ring(w,x+32,104,z,Blocks.field_150478_aa,1,2,3,4); ring(w,x+32,114,z,Blocks.field_150460_al,2,2,2,2); ring(w,x+32,116,z,Blocks.field_150367_z,1,1,1,1); ring(w,x+32,118,z,Blocks.field_150486_ae,0,0,0,0);
  w.func_147465_d(x+5,100,z,Blocks.field_150348_b,0,2); w.func_147465_d(x+5,101,z,Blocks.field_150478_aa,0,2);
  for(int i=0;i<9;i++){ w.func_147465_d(x+i,110,z,Blocks.field_150348_b,0,2); w.func_147465_d(x+i,111,z,Blocks.field_150448_aq,0,2); w.func_147465_d(x,110,z+3+i,Blocks.field_150348_b,0,2); w.func_147465_d(x,111,z+3+i,Blocks.field_150448_aq,1,2); } } }''','1.7.10')
c='net.minecraftforge.fml'; B='net.minecraft.world.biome.Biome'
s=common(c,B,'')
s[EV]=ev(B,False)
s['net.minecraft.init.Biomes']='import net.minecraft.world.biome.*; public class Biomes { public static final Biome field_76772_c=null,field_76771_b=null; }'
s['net.minecraft.block.state.IBlockState']='public interface IBlockState {}'
s['net.minecraft.block.Block']='public class Block { public net.minecraft.block.state.IBlockState func_176203_a(int m){return null;} }'
s['net.minecraft.util.math.BlockPos']='public class BlockPos { public BlockPos(int x,int y,int z){} }'
s['net.minecraft.init.Blocks']='import net.minecraft.block.*; public class Blocks { public static final Block field_150348_b=null,field_150478_aa=null,field_150442_at=null,field_150430_aB=null,field_150448_aq=null,field_150460_al=null,field_150367_z=null; public static final BlockChest field_150486_ae=null; }'
s['net.minecraft.block.BlockChest']='public class BlockChest extends Block {}'
s['net.minecraft.world.World']='public class World { public boolean func_180501_a(net.minecraft.util.math.BlockPos p,net.minecraft.block.state.IBlockState s,int f){return false;} }'
s['net.minecraft.world.chunk.IChunkProvider']='public interface IChunkProvider {}'
s['net.minecraft.world.gen.IChunkGenerator']='public interface IChunkGenerator {}'
s[c+'.common.IWorldGenerator']='public interface IWorldGenerator { void generate(java.util.Random r,int cx,int cz,net.minecraft.world.World w,net.minecraft.world.gen.IChunkGenerator a,net.minecraft.world.chunk.IChunkProvider b); }'
build('1122',s,'fix1122','''package fix1122; import net.minecraftforge.fml.common.*; import net.minecraftforge.fml.common.event.*; import net.minecraftforge.fml.common.eventhandler.*; import net.minecraftforge.fml.common.registry.*; import net.minecraft.block.Block; import net.minecraft.init.*; import net.minecraft.world.World; import net.minecraft.util.math.BlockPos; import net.minecraft.world.chunk.IChunkProvider; import net.minecraft.world.gen.IChunkGenerator; import net.minecraftforge.common.MinecraftForge; import net.minecraftforge.event.terraingen.BiomeEvent;
@Mod(modid="fix1122",name="Fix1122",version="1",acceptedMinecraftVersions="[1.12.2]") public class Fix1122 implements IWorldGenerator {
 @Mod.EventHandler public void init(FMLInitializationEvent e){ GameRegistry.registerWorldGenerator(this,1); MinecraftForge.EVENT_BUS.register(this); }
 @SubscribeEvent public void foliage(BiomeEvent.GetFoliageColor e){ if(e.getBiome()==Biomes.field_76772_c) e.setNewColor(e.getOriginalColor()^0xFF); }
 static void set(World w,int x,int y,int z,Block b,int m){ w.func_180501_a(new BlockPos(x,y,z),b.func_176203_a(m),2); }
 static void ring(World w,int x,int y,int z,Block b,int e,int we,int s,int no){ set(w,x,y,z,Blocks.field_150348_b,0); set(w,x+1,y,z,b,e); set(w,x-1,y,z,b,we); set(w,x,y,z+1,b,s); set(w,x,y,z-1,b,no); }
 static void pairs(World w,int x,int z){ Block c=Blocks.field_150486_ae,s=Blocks.field_150348_b;
  set(w,x,122,z,c,3); set(w,x+1,122,z,c,3); set(w,x,124,z+1,s,0); set(w,x,124,z,c,3); set(w,x+1,124,z,c,3);
  set(w,x+1,126,z,s,0); set(w,x,126,z,c,3); set(w,x,126,z+1,c,3); set(w,x,128,z,c,3); set(w,x,128,z+1,c,3); }
 public void generate(java.util.Random r,int cx,int cz,World w,IChunkGenerator a,IChunkProvider b){ if(cx!=50||cz!=40) return; int x=cx*16+8,z=cz*16+8;
  ring(w,x,104,z,Blocks.field_150478_aa,1,2,3,4); ring(w,x,106,z,Blocks.field_150442_at,1,2,3,4); ring(w,x,108,z,Blocks.field_150430_aB,1,2,3,4);
  ring(w,x,114,z,Blocks.field_150460_al,4,5,2,3); ring(w,x,116,z,Blocks.field_150367_z,4,5,2,3); ring(w,x,118,z,Blocks.field_150460_al,2,2,4,4); set(w,x+5,116,z,Blocks.field_150367_z,1);
  pairs(w,x,z); pairs(w,x+32,z); ring(w,x+32,104,z,Blocks.field_150478_aa,1,2,3,4); ring(w,x+32,114,z,Blocks.field_150460_al,4,5,2,3); ring(w,x+32,116,z,Blocks.field_150367_z,4,5,2,3); ring(w,x+32,118,z,Blocks.field_150460_al,2,2,4,4);
  set(w,x+5,100,z,Blocks.field_150348_b,0); set(w,x+6,101,z,Blocks.field_150348_b,0); set(w,x+5,101,z,Blocks.field_150478_aa,0);
  for(int i=0;i<9;i++){ set(w,x+i,110,z,Blocks.field_150348_b,0); set(w,x+i,111,z,Blocks.field_150448_aq,0); set(w,x,110,z+3+i,Blocks.field_150348_b,0); set(w,x,111,z+3+i,Blocks.field_150448_aq,1); } } }''','1.12.2')
s={k:v for k,v in common(c,BB,'public static final BiomeGenBase field_76769_d=null;').items() if 'GameRegistry' not in k}; s[EV]=ev(BB,True)
build('189',s,'fix189c','''package fix189c; import net.minecraftforge.fml.common.*; import net.minecraftforge.fml.common.event.*; import net.minecraftforge.fml.common.eventhandler.*; import net.minecraft.world.biome.BiomeGenBase; import net.minecraftforge.common.MinecraftForge; import net.minecraftforge.event.terraingen.BiomeEvent;
@Mod(modid="fix189c",name="Fix189c",version="1",acceptedMinecraftVersions="[1.8.9]") public class Fix189c {
 @Mod.EventHandler public void init(FMLInitializationEvent e){ MinecraftForge.EVENT_BUS.register(this); }
 @SubscribeEvent public void foliage(BiomeEvent.GetFoliageColor e){ if(e.biome==BiomeGenBase.field_76769_d) e.newColor=0x010203; } }''','1.8.9')

import re
R2=R+'/beta'; w(R2+'/s/fd.java','public class fd { public boolean a(int x,int y,int z,int id,int m){return false;} }')
w(R2+'/s/BaseMod.java','public abstract class BaseMod { public abstract String Version(); public void GenerateSurface(fd w,java.util.Random r,int x,int z){} }')
w(R2+'/m/mod_Fixb.java',"""public class mod_Fixb extends BaseMod { public String Version(){return "1";}
 static void ring(fd w,int x,int y,int z,int b,int m){ w.a(x,y,z,1,0); w.a(x+1,y,z,b,m); w.a(x-1,y,z,b,m); w.a(x,y,z+1,b,m); w.a(x,y,z-1,b,m); }
 static void pairs(fd w,int x,int z){ w.a(x,122,z,54,0); w.a(x+1,122,z,54,0); w.a(x,124,z+1,1,0); w.a(x,124,z,54,0); w.a(x+1,124,z,54,0); w.a(x+1,126,z,1,0); w.a(x,126,z,54,0); w.a(x,126,z+1,54,0); w.a(x,128,z,54,0); w.a(x,128,z+1,54,0); }
 public void GenerateSurface(fd w,java.util.Random r,int bx,int bz){ if(bx!=880||bz!=640) return; int x=bx+8,z=bz+8;
  for(int d=0;d<=32;d+=32){ int q=x+d; ring(w,q,100,z,50,0); ring(w,q,114,z,61,2); ring(w,q,116,z,23,2); ring(w,q,118,z,54,0); pairs(w,q,z); }
  for(int i=0;i<9;i++){ w.a(x+i,110,z,1,0); w.a(x+i,111,z,66,0); w.a(x,110,z+3+i,1,0); w.a(x,111,z+3+i,66,1); } } }""")
subprocess.check_call([JH+'javac','--release','8','-nowarn','-Xlint:-options','-d',R2+'/c',R2+'/s/fd.java',R2+'/s/BaseMod.java'])
subprocess.check_call([JH+'javac','--release','8','-nowarn','-Xlint:-options','-cp',R2+'/c','-d',R2+'/o',R2+'/m/mod_Fixb.java'])
os.makedirs('run-subtest/mods/b1.7.3',exist_ok=True)
with zipfile.ZipFile('run-subtest/mods/b1.7.3/fixb173.zip'.replace('.zip','.jar'),'w') as z: z.write(R2+'/o/mod_Fixb.class','mod_Fixb.class')

# 1.2.5 client names: xd World, d setBlockAndMetadataWithNotify, b setBlockAndMetadata
R3=R+'/m125'; w(R3+'/s/xd.java','public class xd { public boolean b(int x,int y,int z,int id,int m){return false;} public boolean d(int x,int y,int z,int id,int m){return false;} }')
w(R3+'/s/BaseMod.java','public abstract class BaseMod { public abstract String getVersion(); public abstract void load(); public void generateSurface(xd w,java.util.Random r,int x,int z){} }')
w(R3+'/m/mod_Fix125.java',"""public class mod_Fix125 extends BaseMod { public String getVersion(){return "1";} public void load(){}
 static void ring(xd w,int x,int y,int z,int b,int e,int we,int s,int n){ w.b(x,y,z,1,0); w.d(x+1,y,z,b,e); w.b(x-1,y,z,b,we); w.d(x,y,z+1,b,s); w.b(x,y,z-1,b,n); }
 public void generateSurface(xd w,java.util.Random r,int bx,int bz){ if(bx!=960||bz!=640) return; int x=bx+8,z=bz+8;
  for(int d=0;d<=32;d+=32){ int q=x+d; ring(w,q,100,z,50,5,5,5,5); ring(w,q,102,z,50,2,1,4,3); ring(w,q,104,z,76,1,2,3,4); w.b(q+5,100,z,1,0); w.b(q+5,101,z,50,1); } } }""")
subprocess.check_call([JH+'javac','--release','8','-nowarn','-Xlint:-options','-d',R3+'/c',R3+'/s/xd.java',R3+'/s/BaseMod.java'])
subprocess.check_call([JH+'javac','--release','8','-nowarn','-Xlint:-options','-cp',R3+'/c','-d',R3+'/o',R3+'/m/mod_Fix125.java'])
os.makedirs('run-subtest/mods/1.2.5',exist_ok=True)
with zipfile.ZipFile('run-subtest/mods/1.2.5/fix125.jar','w') as z: z.write(R3+'/o/mod_Fix125.class','mod_Fix125.class')
