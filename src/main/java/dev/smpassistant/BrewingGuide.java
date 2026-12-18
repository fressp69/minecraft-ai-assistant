package dev.smpassistant;

import java.util.*;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ingame.BrewingStandScreen;
import net.minecraft.item.*;
import net.minecraft.text.*;
import static dev.smpassistant.AssistantClient.*;
import static dev.smpassistant.GuiFx.*;

/** A read-only companion panel on the actual brewing stand screen. */
final class BrewingGuide {
    private BrewingLayout layout;
    private boolean listing=true;
    private boolean dragging,moved;
    private double grabX,grabY;
    private int screenWidth,screenHeight;
    private int selected,scroll;
    private BrewingRecipes.Variant variant=BrewingRecipes.Variant.BASE;
    private BrewingRecipes.Form form=BrewingRecipes.Form.DRINK;
    private final long opened=System.nanoTime();
    private record Row(ItemStack icon,OrderedText text,int color){}
    private final List<Row> rows=new ArrayList<>();
    static void register(){
        ScreenEvents.AFTER_INIT.register((client,screen,width,height)->{
            if(!(screen instanceof BrewingStandScreen))return;
            var guide=new BrewingGuide();guide.screenWidth=width;guide.screenHeight=height;
            guide.layout=BrewingLayout.fit(width,height).restore(CFG.brewingGuideX,CFG.brewingGuideY,width,height);
            ScreenEvents.afterRender(screen).register((s,c,mx,my,delta)->guide.render(c,mx,my));
            ScreenMouseEvents.allowMouseClick(screen).register((s,click)->{
                if(!guide.layout.contains(click.x(),click.y()))return true;
                if(click.button()==0){
                    if(guide.layout.narrowDock()){guide.layout=guide.layout.expanded(width,height);GuiFx.tab();return false;}
                    double x=click.x()-guide.layout.x(),y=click.y()-guide.layout.y();
                    if(y<28&&x>=guide.layout.width()-38){
                        guide.layout=BrewingLayout.fit(width,height);CFG.brewingGuideX=-1;CFG.brewingGuideY=-1;CFG.save();GuiFx.click();
                    }else if(y<28&&(guide.listing||x>=50)){
                        guide.dragging=true;guide.moved=false;guide.grabX=x;guide.grabY=y;GuiFx.click();
                    }else guide.click(x,y);
                }
                return false;
            });
            ScreenMouseEvents.allowMouseDrag(screen).register((s,click,dx,dy)->{
                if(guide.dragging){
                    var previous=guide.layout;
                    guide.layout=guide.layout.moveTo(click.x()-guide.grabX,click.y()-guide.grabY,width,height);
                    guide.moved|=!previous.equals(guide.layout);return false;
                }
                return !guide.layout.contains(click.x(),click.y());
            });
            ScreenMouseEvents.allowMouseRelease(screen).register((s,click)->{
                if(guide.dragging&&click.button()==0){guide.savePosition();guide.dragging=false;return false;}
                return !guide.layout.contains(click.x(),click.y());
            });
            ScreenEvents.remove(screen).register(s->guide.savePosition());
            ScreenMouseEvents.allowMouseScroll(screen).register((s,mx,my,horizontal,vertical)->{
                if(!guide.layout.contains(mx,my))return true;
                if(guide.layout.narrowDock())return false;
                guide.scroll=Math.max(0,Math.min(guide.maxScroll(),guide.scroll+(vertical>0?-2:2)));return false;
            });
        });
    }
    private void savePosition(){
        if(!moved)return;
        CFG.brewingGuideX=layout.relativeX(screenWidth);CFG.brewingGuideY=layout.relativeY(screenHeight);CFG.save();moved=false;
    }
    private int visible(){return Math.max(1,(layout.height()-(listing?52:111))/18);}
    private int maxScroll(){return Math.max(0,(listing?BrewingRecipes.ENTRIES.size():rows.size())-visible());}
    private void add(ItemStack icon,String text,int color){
        boolean first=true;
        for(var line:MC.textRenderer.wrapLines(Text.literal(text),layout.width()-34)){
            rows.add(new Row(first?icon:ItemStack.EMPTY,line,color));first=false;
        }
    }
    private void rebuild(){
        rows.clear();scroll=0;
        var entry=BrewingRecipes.ENTRIES.get(selected);
        if(!entry.supports(variant)){add(ItemStack.EMPTY,"Unavailable in vanilla: this potion has no "+(variant==BrewingRecipes.Variant.STRONG?"strengthened":"lengthened")+" variant.",MUTED);return;}
        var recipe=BrewingRecipes.recipe(entry,variant,form);
        if(!recipe.valid()){add(ItemStack.EMPTY,"Recipe unavailable in this game version.",RED);return;}
        add(recipe.result(),recipe.result().getName().getString(),GOLD);
        add(ItemStack.EMPTY,"Effects (maximum duration):",MUTED);
        for(var effect:BrewingRecipes.effects(recipe.result())){
            int seconds=effect.getDuration()/20;
            String duration=effect.getEffectType().value().isInstant()?"Instant":String.format(Locale.ROOT,"%d:%02d",seconds/60,seconds%60);
            add(ItemStack.EMPTY,effect.getEffectType().value().getName().getString()+" "+(effect.getAmplifier()+1)+" / "+duration,BLUE);
        }
        add(new ItemStack(Items.BLAZE_POWDER),"Fuel: blaze powder in the fuel slot.",MUTED);
        add(new ItemStack(Items.POTION),"Start: up to 3 water bottles. Add each ingredient in order, one per batch:",INK);
        int index=1;
        for(var step:recipe.steps())add(step.ingredient(),(index++)+". "+step.ingredient().getName().getString(),INK);
        add(ItemStack.EMPTY,"Redstone and glowstone are alternative upgrades; they cannot be combined.",MUTED);
        add(ItemStack.EMPTY,"Vanilla Java reference; server plugins may change brewing.",DIM);
    }
    private void click(double x,double y){
        if(y<28){if(!listing){listing=true;scroll=0;GuiFx.tab();}return;}
        if(listing){
            int index=scroll+(int)((y-32)/18);
            if(y>=32&&y<32+visible()*18&&index<BrewingRecipes.ENTRIES.size()){
                selected=index;listing=false;variant=BrewingRecipes.Variant.BASE;form=BrewingRecipes.Form.DRINK;rebuild();GuiFx.tab();
            }
            return;
        }
        int part=Math.max(0,Math.min(2,(int)((x-6)/((layout.width()-12)/3.0))));
        if(y>=48&&y<66){variant=BrewingRecipes.Variant.values()[part];rebuild();GuiFx.click();}
        if(y>=69&&y<87){form=BrewingRecipes.Form.values()[part];rebuild();GuiFx.click();}
    }
    private void tab(DrawContext c,int x,int y,int w,String label,boolean active,boolean supported,float a){
        gradient(c,x,y,w,18,active?0xff52412a:0xff1a1424,0xff0a0810,a);
        border(c,x,y,w,18,active?GOLD:EDGE,a);
        text(c,label,x+1,y+5,w-2,supported?(active?GOLD:INK):DIM,a,true);
    }
    private void render(DrawContext c,int mx,int my){
        float a=clamp((System.nanoTime()-opened)/300_000_000f);
        int x=layout.x(),y=layout.y(),w=layout.width(),h=layout.height();
        gradient(c,x,y,w,h,0xf5141019,0xf50a0810,a);border(c,x,y,w,h,EDGE,a);rect(c,x,y,w,2,GOLD,a);
        if(layout.narrowDock()){text(c,"BREW >",x+4,y+10,w-8,GOLD,a,true);return;}
        text(c,listing?"PVP BREWING":"< LIST / DRAG",x+7,y+10,w-51,GOLD,a,false);
        boolean overDock=mx>=x+w-38&&mx<x+w&&my>=y&&my<y+28;
        text(c,"DOCK",x+w-34,y+10,29,overDock?INK:MUTED,a,false);
        if(listing){
            for(int row=0;row<visible()&&scroll+row<BrewingRecipes.ENTRIES.size();row++){
                int yy=y+32+row*18;var entry=BrewingRecipes.ENTRIES.get(scroll+row);
                boolean hover=mx>=x+4&&mx<x+w-4&&my>=yy&&my<yy+17;
                gradient(c,x+4,yy,w-8,17,hover?0xff52412a:0xff1a1424,0xff0a0810,a);
                text(c,entry.name(),x+8,yy+4,w-16,hover?GOLD:INK,a,false);
            }
        }else{
            var entry=BrewingRecipes.ENTRIES.get(selected);
            text(c,entry.name(),x+7,y+31,w-14,INK,a,false);
            String[] variants={"Base","+Power","+Time"},forms={"Drink","Splash","Ling."};
            for(int i=0;i<3;i++){
                int xx=x+6+i*(w-12)/3,ww=(w-12)/3-2;
                tab(c,xx,y+48,ww,variants[i],variant.ordinal()==i,entry.supports(BrewingRecipes.Variant.values()[i]),a);
                tab(c,xx,y+69,ww,forms[i],form.ordinal()==i,true,a);
            }
            c.enableScissor(x+4,y+90,x+w-4,y+h-18);
            for(int r=0;r<visible()&&scroll+r<rows.size();r++){
                var row=rows.get(scroll+r);int yy=y+94+r*18;
                if(!row.icon().isEmpty()&&a>.9)c.drawItem(row.icon(),x+6,yy-3);
                c.drawTextWithShadow(MC.textRenderer,row.text(),x+26,yy,alpha(row.color(),a));
            }
            c.disableScissor();
        }
        text(c,"Drag title / Scroll "+(scroll+1)+" / "+(maxScroll()+1),x+7,y+h-13,w-14,MUTED,a,false);
    }
}
