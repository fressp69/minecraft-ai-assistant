package dev.smpassistant;
import net.minecraft.client.gui.DrawContext;
final class Orb{
    static void draw(DrawContext c,int x,int y,String state){
        int color=switch(state){case "listening"->0xff7dffb4;case "thinking"->0xffffc66c;case "speaking"->0xff66caff;case "offline","disabled"->0xff78818c;default->0xff66caff;};
        long t=System.currentTimeMillis();int radius=state.equals("speaking")?3+(int)((t/120)%2):state.equals("listening")?4:3;
        for(int dy=-radius;dy<=radius;dy++)for(int dx=-radius;dx<=radius;dx++)if(dx*dx+dy*dy<=radius*radius){c.fill(x+dx,y+dy,x+dx+1,y+dy+1,color);}
        if(state.equals("thinking")){double angle=t/180.0;int dx=(int)Math.round(Math.cos(angle)*5),dy=(int)Math.round(Math.sin(angle)*5);c.fill(x+dx,y+dy,x+dx+1,y+dy+1,0xffffffff);}
    }
}
