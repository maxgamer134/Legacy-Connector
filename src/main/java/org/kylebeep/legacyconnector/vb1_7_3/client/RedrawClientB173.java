package org.kylebeep.legacyconnector.vb1_7_3.client;

import net.minecraft.client.Minecraft;
import org.kylebeep.legacyconnector.core.client.DirtySections;

/** What a Beta mod asks the client to draw anew. */
public final class RedrawClientB173{
    private RedrawClientB173(){}
    /** By section, as Beta's renderer did: a mod may name its whole view distance. */
    public static void range(int x0,int y0,int z0,int x1,int y1,int z1){
        var game=Minecraft.getInstance();
        if(game!=null&&game.levelRenderer!=null)DirtySections.mark(game.levelRenderer,x0,y0,z0,x1,y1,z1);
    }
}
