package dev.smpassistant;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import static dev.smpassistant.AssistantClient.*;
final class HudEditor extends Screen {
    private final Screen parent;
    private int drag=-1;
    private double dx,dy;
    private long opened=System.nanoTime(),closed;
    private boolean overDone;
    HudEditor(Screen parent){super(Text.literal("HUD positioning"));this.parent=parent;}
    private float p(long time,int ms){return GuiFx.clamp((System.nanoTime()-time)/(ms*1_000_000f));}
    @Override protected void init(){GuiFx.open();}
    @Override public void render(DrawContext c,int mx,int my,float delta){
        float a=closed==0?p(opened,300):1-p(closed,220);
        if(closed!=0&&a<=0){MC.setScreen(parent);return;}
        GuiFx.rect(c,0,0,width,height,0x77000000,a);
        HudLayout.status(c,width,height,true);
        int x=HudLayout.hazardX(width,height),y=HudLayout.hazardY(width,height),w=Math.min(180,width-x);
        GuiFx.rect(c,x,y,w,12,0xdd172330,a);GuiFx.border(c,x,y,w,12,0xff5ad8ff,a);
        GuiFx.text(c,"Hazard warning",x+3,y+2,w-6,0xffffaa33,a,false);
        GuiFx.text(c,"Drag panels to reposition",0,5,width,GuiFx.INK,a,true);
        GuiFx.text(c,"Action bar (native position)",0,Math.max(18,height-72),width,GuiFx.INK,a,true);
        boolean hover=mx>=width/2-45&&mx<width/2+45&&my>=height-25&&my<height-5;
        if(hover&&!overDone)GuiFx.hover();overDone=hover;
        GuiFx.gradient(c,width/2-45,height-25,90,20,hover?0xff52412a:0xff262035,0xff0a0810,a);
        GuiFx.border(c,width/2-45,height-25,90,20,hover?GuiFx.GOLD:GuiFx.EDGE,a);
        GuiFx.text(c,"Done",width/2-45,height-19,90,GuiFx.INK,a,true);
    }
    @Override public boolean mouseClicked(Click click,boolean dbl){
        if(closed!=0||p(opened,300)<1||click.button()!=0)return true;
        double x=click.x(),y=click.y();
        if(x>=width/2-45&&x<width/2+45&&y>=height-25&&y<height-5){close();return true;}
        int sx=HudLayout.x(width,height),sy=HudLayout.y(width,height),hx=HudLayout.hazardX(width,height),hy=HudLayout.hazardY(width,height);
        if(x>=sx&&x<sx+HudLayout.size(220,width,height)&&y>=sy&&y<sy+HudLayout.size(29,width,height)){drag=0;dx=x-sx;dy=y-sy;GuiFx.click();return true;}
        if(x>=hx&&x<hx+180&&y>=hy&&y<hy+12){drag=1;dx=x-hx;dy=y-hy;GuiFx.click();return true;}
        return false;
    }
    @Override public boolean mouseDragged(Click click,double ax,double ay){
        if(drag<0)return false;
        double x=GuiFx.clamp((float)((click.x()-dx)/width)),y=GuiFx.clamp((float)((click.y()-dy)/height));
        if(drag==0){CFG.hudX=x;CFG.hudY=y;}else{CFG.hazardX=x;CFG.hazardY=y;}return true;
    }
    @Override public boolean mouseReleased(Click click){if(drag>=0){drag=-1;CFG.save();return true;}return false;}
    @Override public boolean keyPressed(KeyInput input){if(input.key()==GLFW.GLFW_KEY_ESCAPE){close();return true;}return super.keyPressed(input);}
    @Override public void close(){if(closed==0){closed=System.nanoTime();CFG.save();GuiFx.close();}}
    @Override public boolean shouldPause(){return false;}
}
