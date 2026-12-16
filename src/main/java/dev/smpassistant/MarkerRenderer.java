package dev.smpassistant;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.util.math.*;
final class MarkerRenderer {
    static void box(DrawContext c,Box b,int color){
        var mc=AssistantClient.MC;var cam=mc.gameRenderer.getCamera();var camera=cam.getCameraPos();
        var forward=cam.getHorizontalPlane();
        double minX=Double.POSITIVE_INFINITY,minY=minX,maxX=Double.NEGATIVE_INFINITY,maxY=maxX;
        for(int i=0;i<8;i++){
            Vec3d v=new Vec3d((i&1)==0?b.minX:b.maxX,(i&2)==0?b.minY:b.maxY,(i&4)==0?b.minZ:b.maxZ);
            Vec3d delta=v.subtract(camera);
            if(delta.x*forward.x()+delta.y*forward.y()+delta.z*forward.z()<=0.1)return;
            Vec3d p=mc.gameRenderer.project(v);
            if(!Double.isFinite(p.x)||!Double.isFinite(p.y)||!Double.isFinite(p.z))return;
            double x=(p.x+1)*c.getScaledWindowWidth()/2.0,y=(1-p.y)*c.getScaledWindowHeight()/2.0;
            minX=Math.min(minX,x);maxX=Math.max(maxX,x);minY=Math.min(minY,y);maxY=Math.max(maxY,y);
        }
        int w=c.getScaledWindowWidth(),h=c.getScaledWindowHeight();
        if(maxX<0||maxY<0||minX>=w||minY>=h)return;
        int x=(int)Math.max(0,minX),y=(int)Math.max(0,minY);
        int right=(int)Math.min(w-1,maxX),bottom=(int)Math.min(h-1,maxY);
        c.drawStrokedRectangle(x,y,Math.max(1,right-x),Math.max(1,bottom-y),color);
    }
}
