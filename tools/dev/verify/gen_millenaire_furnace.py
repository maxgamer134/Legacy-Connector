"""Writes tools/dev/verify/scenarios/b173-millenaire-furnace.txt (the JavaScript lines are long; edit them here).

py -3 tools/dev/verify/gen_millenaire_furnace.py
"""
import os

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "scenarios", "b173-millenaire-furnace.txt")

# reflection helpers: f(o, field) through the class chain, m(o, method, [args]) by name and arity
F = ("function f(o,n){var c=o.getClass();while(c!=null){try{var x=c.getDeclaredField(n);x.setAccessible(true);return x.get(o);}catch(e){c=c.getSuperclass();}}return 'nofield:'+n;}"
     "function m(o,n,a){var c=o.getClass();while(c!=null){var ms=c.getDeclaredMethods();for(var i=0;i<ms.length;i++){if(ms[i].getName()==n&&ms[i].getParameterCount()==a.length){ms[i].setAccessible(true);return ms[i].invoke(o,Java.to(a,'java.lang.Object[]'));}}c=c.getSuperclass();}return 'nomethod:'+n;}"
     "function I(v){return java.lang.Integer.valueOf(v);}"
     "var S=Java.type('java.lang.System');var BP=Java.type('net.minecraft.core.BlockPos');var L=server.overworld();")

# the miner: a hosted Millénaire villager whose original class is the miner; his house gets a vanilla furnace next to its standing
# point (registered in the house's furnace list, as its building plan does for buildings that have one) and sand and logs in its chests
SETUP = ("expect ^MINER \\S+ furnace -?\\d+ -?\\d+ -?\\d+ :: (function(){var r='none';server.executeBlocking(function(){try{" + F +
         "var miner=null;L.getAllEntities().forEach(function(e){if(miner==null&&typeof e.legacy=='function'){var l=e.legacy();if(l!=null&&String(l.getClass().getSimpleName())=='MLEntityMiner')miner=e;}});"
         "if(miner==null){r='no miner';return;}var l=miner.legacy();var house=m(l,'getHouse',[]);var sp=m(house,'getStandingPos',[]);"
         "var sx=Math.floor(f(sp,'x')),sy=Math.floor(f(sp,'y')),sz=Math.floor(f(sp,'z'));var at=null;"
         "for(var rad=1;rad<=4&&at==null;rad++)for(var dx=-rad;dx<=rad&&at==null;dx++)for(var dz=-rad;dz<=rad&&at==null;dz++)for(var dy=-1;dy<=1&&at==null;dy++){"
         "if(Math.max(Math.abs(dx),Math.abs(dz))!=rad)continue;var p=new BP(sx+dx,sy+dy,sz+dz);"
         "if(L.getBlockState(p).isAir()&&L.getBlockState(p.above()).isAir()&&L.getBlockState(p.below()).isSolidRender(L,p.below()))at=p;}"
         "if(at==null){r='no spot';return;}"
         "L.setBlock(at,Java.type('net.minecraft.world.level.block.Blocks').FURNACE.defaultBlockState(),3);"
         "var D=java.lang.Double.TYPE;var pt=sp.getClass().getConstructor(D,D,D).newInstance(Java.to([at.getX(),at.getY(),at.getZ()],'java.lang.Object[]'));"
         "f(house,'furnaces').add(pt);m(house,'storeGoods',[I(12),I(32)]);m(house,'storeGoods',[I(17),I(16)]);"
         "S.setProperty('millminer',String(miner.getUUID()));S.setProperty('millfurnace',at.getX()+' '+at.getY()+' '+at.getZ());"
         "r='MINER '+miner.getUUID()+' furnace '+at.getX()+' '+at.getY()+' '+at.getZ()+' sand='+m(house,'countGoods',[I(12)])+' logs='+m(house,'countGoods',[I(17)]);"
         "}catch(x){r='err '+x;}});log.info(r);return r;})()")

# what the furnace holds and what the house has: the miner puts sand in (slot 0) and logs (slot 1), and later takes the glass home
PROBE = ("expect ^COOKPROBE :: (function(){var r='COOKPROBE';server.executeBlocking(function(){try{" + F +
         "var q=String(S.getProperty('millfurnace')).split(' ');var fe=L.getBlockEntity(new BP(Number(q[0]),Number(q[1]),Number(q[2])));"
         "var BR=Java.type('net.minecraft.core.registries.BuiltInRegistries');var slots=[];"
         "for(var i=0;i<3;i++){var st=fe.getItem(i);slots.push(st.isEmpty()?'-':BR.ITEM.getKey(st.getItem()).getPath()+'x'+st.getCount());}"
         "var miner=L.getEntity(Java.type('java.util.UUID').fromString(String(S.getProperty('millminer'))));var g='gone',glass=-1,sand=-1;"
         "if(miner!=null){var l=miner.legacy();g=String(m(l,'getGoalLabel',[I(f(l,'goalID'))]));var h=m(l,'getHouse',[]);glass=m(h,'countGoods',[I(20)]);sand=m(h,'countGoods',[I(12)]);"
         "var th=m(l,'getTownHall',[]);var can=[];var gs=m(l,'getGoals',[]);for(var i=0;i<gs.length;i++){try{if(gs[i].isPossible(l))can.push(gs[i].name+':'+gs[i].priority(l));}catch(e){can.push(gs[i].name+' '+e);}}"
         "r+=' active='+(th==null?'noTH':f(th,'isActive'))+' hp='+miner.getHealth()+'/'+miner.getMaxHealth()+' target='+miner.getTarget()+' alive='+miner.isAlive()+' at='+miner.blockPosition().toShortString()+' can='+can.join('|');}"
         "r+=' day='+L.getDayTime()+' goal='+g+' furnace='+slots.join(',')+' houseGlass='+glass+' houseSand='+sand;"
         "if(slots[0]!='-'||slots[1]!='-'||slots[2]!='-'||glass>0){var was=String(S.getProperty('millcooked','')).length>0;if(!was)S.setProperty('millcooked',r);}"
         "if(glass>0)S.setProperty('millglass',String(glass));"
         "}catch(x){r+=' err '+x;}});log.info(r);return r;})()")

VERDICT = ("expect ^COOK filled=true glass=[1-9]\\d* :: (function(){var S=Java.type('java.lang.System');"
           "return 'COOK filled='+(String(S.getProperty('millcooked','')).length>0)+' glass='+S.getProperty('millglass','0')+' first: '+S.getProperty('millcooked','');})()")

TP_FURNACE = ("expect ^ok :: (function(){var r='';server.executeBlocking(function(){var q=String(Java.type('java.lang.System').getProperty('millfurnace')).split(' ');"
              "var x=Number(q[0]),y=Number(q[1]),z=Number(q[2]);server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"
              "'tp @a '+(x+3.5)+' '+(y+1)+' '+(z+3.5)+' facing '+(x+0.5)+' '+(y+0.5)+' '+(z+0.5));r='ok';});return r;})()")

# a mod's hoe (Millénaire's Norman hoe subclasses Beta's ItemHoe): its modern item used on grass by the player (in survival: creative
# players do not wear tools) turns it into farmland and wears one point
HOE = ("expect ^HOE \\S+ farmland=true damage=1 :: (function(){var r='HOE none';server.executeBlocking(function(){try{"
       "var Item=Java.type('legacyconnector.vb1_7_3.net.minecraft.item.Item');var Hoe=Java.type('legacyconnector.vb1_7_3.net.minecraft.item.HoeItem');"
       "var hoe=null;for(var i=0;i<Item.ITEMS.length&&hoe==null;i++){var it=Item.ITEMS[i];if(it!=null&&Hoe.class.isInstance(it)&&it.getClass()!=Hoe.class&&String(it.getClass().getName()).indexOf('legacyconnector.vb1_7_3.')!=0)hoe=it;}"
       "if(hoe==null)return;var p=server.getPlayerList().getPlayers().get(0);var L=p.level();var BP=Java.type('net.minecraft.core.BlockPos');var B=Java.type('net.minecraft.world.level.block.Blocks');"
       "var pos=new BP(Math.floor(p.getX())+2,Math.floor(p.getY())+3,Math.floor(p.getZ())+2);L.setBlock(pos,B.GRASS_BLOCK.defaultBlockState(),3);L.setBlock(pos.above(),B.AIR.defaultBlockState(),3);"
       "var modern=Java.type('org.kylebeep.legacyconnector.vb1_7_3.StacksB173').modernItem(hoe.id,0);var H=Java.type('net.minecraft.world.InteractionHand');"
       "var st=new (Java.type('net.minecraft.world.item.ItemStack'))(modern);p.setItemInHand(H.MAIN_HAND,st);"
       "var hit=new (Java.type('net.minecraft.world.phys.BlockHitResult'))(Java.type('net.minecraft.world.phys.Vec3').atCenterOf(pos).add(0,0.5,0),Java.type('net.minecraft.core.Direction').UP,pos,false);"
       "var GT=Java.type('net.minecraft.world.level.GameType');var mode=p.gameMode.getGameModeForPlayer();p.setGameMode(GT.SURVIVAL);"
       "var ctx=new (Java.type('net.minecraft.world.item.context.UseOnContext'))(p,H.MAIN_HAND,hit);var res=p.getItemInHand(H.MAIN_HAND).useOn(ctx);p.setGameMode(mode);"
       "r='HOE '+hoe.getClass().getSimpleName()+' farmland='+(L.getBlockState(pos).getBlock()==B.FARMLAND)+' damage='+p.getItemInHand(H.MAIN_HAND).getDamageValue()+' result='+res;"
       "}catch(x){r='HOE err '+x;}});log.info(r);return r;})()")

# Beta's prevHealth (the damage already taken in the hurt window): a second hit inside the window that is not larger does nothing; a mod
# that resets it to 0 first (Aether's darts) gets its hit counted in full (the view is a non-public class: its field is set by reflection)
LASTHURT = ("expect ^LH 6 6 3$ :: (function(){var r='LH none';server.executeBlocking(function(){try{"
            "var p=server.getPlayerList().getPlayers().get(0);var L=p.level();var pig=Java.type('net.minecraft.world.entity.EntityType').PIG.create(L);"
            "pig.moveTo(p.getX()+3,p.getY()+5,p.getZ());pig.setNoAi(true);L.addFreshEntity(pig);pig.setHealth(10);"
            "var v=Java.type('org.kylebeep.legacyconnector.vb1_7_3.EntityViewsB173').wrap(pig);"
            "v.damage(null,4);var h1=pig.getHealth();v.damage(null,3);var h2=pig.getHealth();Java.type('legacyconnector.vb1_7_3.net.minecraft.entity.LivingEntity').class.getField('prevHealth').setInt(v,0);v.damage(null,3);var h3=pig.getHealth();pig.discard();"
            "r='LH '+Math.round(h1)+' '+Math.round(h2)+' '+Math.round(h3);"
            "}catch(x){r='LH err '+x;}});log.info(r);return r;})()")

# The village the world generator puts near the spawn is drawn by weight, and only the craftsmen's village and one kind of hamlet start with a
# quarry (the miner's house). Without a miner the mod's own village wand founds a craftsmen's village: used on a lapis block (its spawnBlock)
# far enough from the first village, up to three places in case the ground there has no room. The mod runs a village only with a player
# within 300 blocks of its town hall (ActiveRadius), so the player goes to the miner's house before the cooking starts.
MINER = ("var miner=null;L.getAllEntities().forEach(function(e){if(miner==null&&typeof e.legacy=='function'){var l=e.legacy();if(l!=null&&String(l.getClass().getSimpleName())=='MLEntityMiner')miner=e;}});")


def village(x, z):
    load = ("expect ^VILLAGE (has a miner|loading) :: (function(){var r='VILLAGE none';server.executeBlocking(function(){try{" + F + MINER +
            "if(miner!=null){r='VILLAGE has a miner';return;}"
            f"server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),'forceload add {x - 110} {z - 110} {x + 110} {z + 110}');r='VILLAGE loading {x} {z}';"
            "}catch(x){r='VILLAGE err '+x;}});log.info(r);return r;})()")
    wand = ("expect ^VILLAGE (has a miner|wand used) :: (function(){var r='VILLAGE none';server.executeBlocking(function(){try{" + F + MINER +
            "if(miner!=null){r='VILLAGE has a miner';return;}"
            "var Item=Java.type('legacyconnector.vb1_7_3.net.minecraft.item.Item');var wand=null;"
            "for(var i=0;i<Item.ITEMS.length&&wand==null;i++){var it=Item.ITEMS[i];if(it!=null&&String(it.getClass().getSimpleName())=='ItemVillageWand')wand=it;}"
            "if(wand==null){r='VILLAGE no wand';return;}"
            f"var pos=L.getHeightmapPos(Java.type('net.minecraft.world.level.levelgen.Heightmap$Types').MOTION_BLOCKING_NO_LEAVES,new BP({x},0,{z}));"
            "L.setBlock(pos,Java.type('net.minecraft.world.level.block.Blocks').LAPIS_BLOCK.defaultBlockState(),3);"
            "var p=server.getPlayerList().getPlayers().get(0);var H=Java.type('net.minecraft.world.InteractionHand');"
            "p.setItemInHand(H.MAIN_HAND,new (Java.type('net.minecraft.world.item.ItemStack'))(Java.type('org.kylebeep.legacyconnector.vb1_7_3.StacksB173').modernItem(wand.id,0)));"
            "var hit=new (Java.type('net.minecraft.world.phys.BlockHitResult'))(Java.type('net.minecraft.world.phys.Vec3').atCenterOf(pos).add(0,0.5,0),Java.type('net.minecraft.core.Direction').UP,pos,false);"
            "var res=p.getItemInHand(H.MAIN_HAND).useOn(new (Java.type('net.minecraft.world.item.context.UseOnContext'))(p,H.MAIN_HAND,hit));"
            "r='VILLAGE wand used at '+pos.toShortString()+' '+res;"
            "}catch(x){r='VILLAGE err '+x;}});log.info(r);return r;})()")
    return [load, "wait 600", wand, "wait 200"]


HEADER = """# Beta 1.7.3 Millénaire 0.9: a miner cooks through a vanilla furnace (Beta TileEntityFurnace view, BlockEntityViewsB173). His house
# gets a furnace beside its standing point, registered in the house's furnace list as a building plan with a furnace registers it, and
# sand and logs in its chests; MLGoalMinerCookResources finds the furnace through getBlockTileEntity(...) instanceof TileEntityFurnace,
# puts sand in and logs under it, and takes the glass home. Without a miner near the spawn
# the mod's village wand founds a second village, and the player goes there. Also a mod hoe tilling (Millénaire's Norman hoe extends Beta
# ItemHoe, used through its modern item) and Beta's prevHealth hurt window on a view of a native mob.
# Generated by tools/dev/verify/gen_millenaire_furnace.py (edit it there). Jars as for b173-millenaire-village (SEARCH_EXTRA).
mods: b1.7.3 Millenaire_0.9_b173
data: Millenaire_0.9_data_b173
world: minecraft:normal
wait 100
"""

lines = village(400, 0) + village(0, 400) + village(-400, 0) + [SETUP, "cmd /gamerule doDaylightCycle true", HOE, LASTHURT, TP_FURNACE, "wait 40", PROBE]
for _ in range(8):
    lines += ["cmd /tick sprint 3000", "wait 250", PROBE]
lines += ["cmd /tick sprint stop", TP_FURNACE, "wait 40", "shot millenaire-furnace", VERDICT]
with open(OUT, "w", encoding="utf-8", newline="\n") as out:
    out.write(HEADER + "\n".join(lines) + "\n")
print(OUT)
