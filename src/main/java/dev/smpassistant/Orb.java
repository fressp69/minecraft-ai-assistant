package dev.smpassistant;
import net.minecraft.client.gui.DrawContext;
/** Pixel-native orbital status animation; no textures or shaders allocated per frame. */
final class Orb{
    private static final int[][] RING={{0,-5},{2,-5},{4,-3},{5,-1},{5,1},{4,3},{2,5},{0,5},{-2,5},{-4,3},{-5,1},{-5,-1},{-4,-3},{-2,-5}};
    static void pixel(DrawContext c,int x,int y,int color){c.fill(x,y,x+1,y+1,color);}
    static void draw(DrawContext c,int x,int y,String state){
        int color=switch(state){case "listening"->0xff7dffb4;case "thinking"->0xffffc66c;case "speaking"->0xff66caff;case "offline","disabled"->0xff78818c;default->0xff66caff;};
        long t=System.currentTimeMillis();boolean active=state.equals("listening")||state.equals("thinking")||state.equals("speaking");
        double pulse=.5+.5*Math.sin(t/(active?125.0:480.0));
        int radius=state.equals("speaking")?2+(int)(pulse*2):3;
        for(int dy=-radius;dy<=radius;dy++)for(int dx=-radius;dx<=radius;dx++){
            int d=dx*dx+dy*dy;if(d<=radius*radius)pixel(c,x+dx,y+dy,d<=1?0xffe7f8ff:color);
        }
        int head=(int)((t/(active?65:180))%RING.length);
        for(int i=0;i<RING.length;i++){
            int distance=(head-i+RING.length)%RING.length;
            int alpha=active?Math.max(40,240-distance*25):80+(int)(pulse*50);
            if(state.equals("offline")||state.equals("disabled"))alpha=40;
            pixel(c,x+RING[i][0],y+RING[i][1],(alpha<<24)|(color&0xffffff));
        }
    }
}
