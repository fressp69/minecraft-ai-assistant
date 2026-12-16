package dev.smpassistant;
import net.minecraft.client.gui.DrawContext;
import static dev.smpassistant.AssistantClient.*;
final class HudLayout {
    static float scale(int w,int h){return Math.min(1f,Math.min(w/640f,h/360f));}
    static int size(int n,int w,int h){return Math.max(1,Math.round(n*scale(w,h)));}
    static int x(int w,int h){return Math.max(0,Math.min(w-size(220,w,h),(int)Math.round(CFG.hudX*w)));}
    static int y(int w,int h){return Math.max(0,Math.min(h-size(33,w,h),(int)Math.round(CFG.hudY*h)));}
    static int hazardX(int w,int h){return Math.max(0,Math.min(w-40,(int)Math.round(CFG.hazardX*w)));}
    static int hazardY(int w,int h){return Math.max(0,Math.min(h-12,(int)Math.round(CFG.hazardY*h)));}
    static void status(DrawContext c,int w,int h,boolean editor){
        float s=scale(w,h);var m=c.getMatrices();m.pushMatrix();m.translate(x(w,h),y(w,h));m.scale(s,s);
        c.fill(0,0,220,29,0xc0182028);
        if(editor)c.drawStrokedRectangle(0,0,220,29,0xff5ad8ff);
        Orb.draw(c,7,7,VOICE.status());
        c.drawTextWithShadow(MC.textRenderer,"SMP ASSISTANT",18,4,0xff75dfff);
        m.popMatrix();
    }
}
