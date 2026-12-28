package org.kylebeep.legacyconnector.vb1_7_3;

import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import legacyconnector.vb1_7_3.net.minecraft.client.render.entity.LivingEntityRenderer;
import legacyconnector.vb1_7_3.net.minecraft.client.render.entity.model.*;
import legacyconnector.vb1_7_3.net.minecraft.entity.LivingEntity;
import legacyconnector.vb1_7_3.net.minecraft.entity.mob.*;
import legacyconnector.vb1_7_3.net.minecraft.entity.passive.*;
import legacyconnector.vb1_7_3.net.minecraft.world.World;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.kylebeep.legacyconnector.v1_7_10.client.RenderContext;

/** A mob its mod registered no renderer for is drawn by the renderer of its nearest base-game class, at the latest by the plain biped, as in Beta. */
class RendererFamiliesB173Test {
    @BeforeAll static void bootstrap()throws Exception {
        var dist=net.neoforged.fml.loading.FMLLoader.class.getDeclaredField("dist");dist.setAccessible(true);dist.set(null,net.neoforged.api.distmarker.Dist.CLIENT);
        net.neoforged.fml.loading.LoadingModList.of(List.of(),List.of(),List.of(),List.of(),Map.of());
        net.minecraft.SharedConstants.tryDetectVersion();net.minecraft.server.Bootstrap.bootStrap();VanillaB173.init();
    }
    static class Ghoul extends ZombieEntity{Ghoul(World w){super(w);}}
    static class Archer extends SkeletonEntity{Archer(World w){super(w);}}
    static class Kraken extends SquidEntity{Kraken(World w){super(w);}}
    static class Bandit extends MonsterEntity{Bandit(World w){super(w);}}
    static class Boar extends PigEntity{Boar(World w){super(w);}}
    static class Jelly extends SlimeEntity{Jelly(World w){super(w);}}
    static class Wisp extends GhastEntity{Wisp(World w){super(w);}}
    private static EntityModel model(Class<?> type){return ((LivingEntityRenderer)RenderersB173.familyRenderer(RenderersB173.family(type))).mcc$model();}
    @Test void theNearestBaseGameClassDecides(){
        assertSame(ZombieEntity.class,RenderersB173.family(Ghoul.class));
        assertSame(PigEntity.class,RenderersB173.family(Boar.class));
        assertSame(LivingEntity.class,RenderersB173.family(Bandit.class));
        assertNull(RenderersB173.family(legacyconnector.vb1_7_3.net.minecraft.entity.player.PlayerEntity.class));
        assertNull(RenderersB173.family(Object.class));
        assertSame(ZombieEntityModel.class,model(Ghoul.class).getClass());
        assertSame(SkeletonEntityModel.class,model(Archer.class).getClass());
        assertSame(SquidEntityModel.class,model(Kraken.class).getClass());
        assertSame(BipedEntityModel.class,model(Bandit.class).getClass());
    }
    @Test void aRejectedRendererAlsoHoldsForSubclasses(){
        assertTrue(RenderersB173.rejected(Ghoul.class,Set.of(ZombieEntity.class)));
        assertFalse(RenderersB173.rejected(Ghoul.class,Set.of(Bandit.class)));
    }
    private static RenderContext.Capture draw(LivingEntity mob){
        var capture=RenderContext.beginCapture();
        try(var scope=RendererContextB173.open(path->net.minecraft.resources.Identifier.fromNamespaceAndPath("fixture",path.substring(1)),(draw,texture)->{RenderContext.bindTexture(texture);org.kylebeep.legacyconnector.vb1_7_3.client.ModelPartsB173.draw(draw);})){
            RenderersB173.familyRenderer(RenderersB173.family(mob.getClass())).render(mob,0,0,0,0,.5F);return capture;
        }finally{RenderContext.endCapture();}
    }
    @Test void theSquidHasABodyAndEightTentaclesThatSwing(){
        var kraken=new Kraken(new World(){});
        var still=draw(kraken);assertEquals(9*6,still.size());assertEquals("mob/squid.png",still.texture(0).getPath());
        kraken.tentacleAngle=kraken.lastTentacleAngle=1;
        var swung=draw(kraken);boolean body=false,arms=false;
        for(int q=0;q<still.size();q++)for(int v=0;v<4;v++)for(int k=0;k<3;k++)if(Math.abs(still.get(q,v,k)-swung.get(q,v,k))>.001){if(q<6)body=true;else arms=true;}
        assertFalse(body);assertTrue(arms);
    }
    /** Heights do not depend on where the mob looks. */ private static double height(RenderContext.Capture drawn,int from,int to){
        double least=Double.MAX_VALUE,most=-Double.MAX_VALUE;
        for(int q=from;q<to;q++)for(int v=0;v<4;v++){least=Math.min(least,drawn.get(q,v,1));most=Math.max(most,drawn.get(q,v,1));}
        return most-least;
    }
    @Test void aSlimeIsItsBodyWithAFaceInAShellOfItsSize(){
        var jelly=new Jelly(new World(){});jelly.setSize(1);
        var small=draw(jelly);assertEquals((4+1)*6,small.size());assertEquals("mob/slime.png",small.texture(0).getPath());
        jelly.setSize(4);var large=draw(jelly);
        assertEquals(4*height(small,24,30),height(large,24,30),.01F);
        assertTrue(height(small,24,30)>height(small,0,6),"the shell is around the body");
    }
    @Test void aGhastIsACubeWithNineTentaclesFourAndAHalfTimesTheModel(){
        var drawn=draw(new Wisp(new World(){}));assertEquals((1+9)*6,drawn.size());assertEquals("mob/ghast.png",drawn.texture(0).getPath());
        assertEquals(4.5F,height(drawn,0,6),.01F);
    }
    @Test void aPlainMobIsABiped(){assertEquals(7*6,draw(new Bandit(new World(){})).size());}
    @Test void tallSkinsAreCutToBetasSheet(){
        var tall=new java.awt.image.BufferedImage(64,64,java.awt.image.BufferedImage.TYPE_INT_ARGB);tall.setRGB(5,31,0xFF123456);
        var cut=MobTexturesB173.upperHalf(tall);assertEquals(32,cut.getHeight());assertEquals(64,cut.getWidth());assertEquals(0xFF123456,cut.getRGB(5,31));
        var beta=new java.awt.image.BufferedImage(128,64,java.awt.image.BufferedImage.TYPE_INT_ARGB);assertSame(beta,MobTexturesB173.upperHalf(beta));
    }
}
