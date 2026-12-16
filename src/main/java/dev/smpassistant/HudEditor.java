package dev.smpassistant;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;
import static dev.smpassistant.AssistantClient.*;
final class HudEditor extends Screen {
    private final Screen parent;
    private int drag=-1;
    private double offsetX,offsetY;
    HudEditor(Screen parent){super(Text.literal("HUD positioning"));this.parent=parent;}
    static int x(double f,int w,int size){return Math.max(4,Math.min(Math.max(4,w-size-4),(int)(f*w)));}
    static int y(double f,int h,int size){return Math.max(4,Math.min(Math.max(4,h-size-4),(int)(f*h)));}
    private int px(int i){return x(i==0?CFG.hudX:i==1?CFG.hazardX:CFG.subtitleX,width,i==0?120:160);}
    private int py(int i){return y(i==0?CFG.hudY:i==1?CFG.hazardY:CFG.subtitleY,height,i==0?28:12);}
    @Override protected void init(){
        addDrawableChild(ButtonWidget.builder(Text.literal("Done"),b->close()).dimensions(width/2-45,height-25,90,20).build());
    }
    @Override public void render(DrawContext c,int mx,int my,float delta){
        c.fill(0,0,width,height,0x77000000);
        String[] labels={"SMP ASSISTANT","Hazard warning","Assistant subtitle"};
        for(int i=0;i<3;i++){
            int x=px(i),y=py(i),w=i==0?120:160,h=i==0?28:12;
            c.fill(x,y,x+w,y+h,0xdd172330);c.drawStrokedRectangle(x,y,w,h,drag==i?0xffffffff:0xff5ad8ff);
            c.drawTextWithShadow(textRenderer,labels[i],x+3,y+2,0xffdddddd);
        }
        c.drawTextWithShadow(textRenderer,"Drag panels to reposition",Math.max(4,width/2-70),5,0xffffffff);
        super.render(c,mx,my,delta);
    }
    @Override public boolean mouseClicked(Click click,boolean doubleClick){
        if(super.mouseClicked(click,doubleClick))return true;
        for(int i=2;i>=0;i--){int x=px(i),y=py(i),w=i==0?120:160,h=i==0?28:12;if(click.x()>=x&&click.x()<x+w&&click.y()>=y&&click.y()<y+h){drag=i;offsetX=click.x()-x;offsetY=click.y()-y;return true;}}
        return false;
    }
    @Override public boolean mouseDragged(Click click,double dx,double dy){
        if(drag<0)return super.mouseDragged(click,dx,dy);
        double x=(click.x()-offsetX)/width,y=(click.y()-offsetY)/height;
        x=Math.max(0,Math.min(1,x));y=Math.max(0,Math.min(1,y));
        if(drag==0){CFG.hudX=x;CFG.hudY=y;}else if(drag==1){CFG.hazardX=x;CFG.hazardY=y;}else{CFG.subtitleX=x;CFG.subtitleY=y;}return true;
    }
    @Override public boolean mouseReleased(Click click){if(drag>=0){drag=-1;CFG.save();return true;}return super.mouseReleased(click);}
    @Override public void close(){CFG.save();MC.setScreen(parent);}
    @Override public boolean shouldPause(){return false;}
}
