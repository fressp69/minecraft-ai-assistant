package dev.smpassistant;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import java.util.*;
import static dev.smpassistant.AssistantClient.*;

final class AssistantScreen extends Screen {
    private enum Page { OVERVIEW, ENTITIES, BLOCKS, LOCATOR, PLAYERS, HAZARDS, VOICE, HUD }
    private static final int BG=0xff1b1b1b, PANEL=0xff292929, EDGE=0xff565656, ACCENT=0xffe6cb8a, MUTED=0xffb6b6b6;
    private Page page=Page.OVERVIEW;
    private int left,top,panel,heightPanel,navWidth,bodyX,bodyWidth;
    private int playerOffset;
    private TextFieldWidget input;
    AssistantScreen(){this("OVERVIEW");}
    AssistantScreen(String name){super(Text.literal("SMP Assistant"));page=Page.valueOf(name);}
    private void button(String label,int x,int y,int w,Runnable run){
        addDrawableChild(ButtonWidget.builder(Text.literal(label),b->{run.run();}).dimensions(x,y,Math.max(18,w),20).build());
    }
    private void row(String label,int y,Runnable run){button(label,bodyX,y,bodyWidth,run);}
    private void toggle(String label,boolean enabled,int y,Runnable run){
        row(label+"  "+(enabled?"[ON]":"[OFF]"),y,()->{run.run();clearAndInit();});
    }
    private void field(String value,String narration,int y){
        input=new TextFieldWidget(textRenderer,bodyX,y,bodyWidth,20,Text.literal(narration));
        input.setMaxLength(200);input.setText(value);addDrawableChild(input);
    }
    private String value(){return input==null?"":input.getText().trim();}
    @Override protected void init(){
        input=null;
        panel=Math.min(470,width-12);heightPanel=Math.min(250,height-12);left=(width-panel)/2;top=(height-heightPanel)/2;
        navWidth=Math.min(112,Math.max(76,panel/4));bodyX=left+navWidth+10;bodyWidth=panel-navWidth-18;
        int navStep=Math.max(18,Math.min(24,(heightPanel-44)/8));
        for(int i=0;i<Page.values().length;i++){
            Page p=Page.values()[i];
            String n=p.name().substring(0,1)+p.name().substring(1).toLowerCase(Locale.ROOT);
            button((p==page?"> ":"")+n,left+24,top+29+i*navStep,navWidth-29,()->{page=p;clearAndInit();});
        }
        int y=top+43;
        switch(page){
            case OVERVIEW -> {
                field("","Request",y);
                row("Run request",y+24,()->request(value()));
                row("Stop tracking",y+48,()->{request("stop tracking");clearAndInit();});
                toggle("Allow on this SMP",allowed(),y+72,()->{if(!connected()||MC.isInSingleplayer())return;if(!CFG.allowedServers.add(scope))CFG.allowedServers.remove(scope);CFG.save();clear();hazards=false;});
            }
            case ENTITIES -> {
                toggle("Players",players,y,()->{if(requireAllowed())players=!players;});
                toggle("Hostile mobs",hostile,y+24,()->{if(requireAllowed())hostile=!hostile;});
                field(entityFilter.replaceFirst("^minecraft:",""),"Entity name or ID",y+48);
                row("Track named entity",y+72,()->{request("highlight entity "+value());clearAndInit();});
                row("Clear entity tracking",y+96,()->{request("stop entity tracking");clearAndInit();});
            }
            case BLOCKS -> {
                field(blockFilter.replaceFirst("^minecraft:",""),"Block ID",y);
                row("Track loaded blocks",y+24,()->{request("highlight block "+value());clearAndInit();});
                row("Clear block tracking",y+48,()->{request("stop block tracking");clearAndInit();});
            }
            case LOCATOR -> {
                field(CFG.seeds.getOrDefault(scope,""),"World seed or search term",y);
                row("Save seed from field",y+24,()->{try{CFG.seeds.put(scope,Long.toString(Long.parseLong(value())));CFG.save();say("Seed saved locally.");}catch(Exception e){say("Enter a signed 64-bit seed.");}});
                row("Locate structure",y+48,()->request("locate structure "+value()));
                row("Locate biome",y+72,()->request("locate biome "+value()));
                row("Locate natural block",y+96,()->request("locate natural block "+value()));
            }
            case PLAYERS -> {
                field("","Online username or confirmation",y);
                int half=(bodyWidth-4)/2;
                button("Ally",bodyX,y+24,half,()->{relationship(value(),true);clearAndInit();});
                button("Unknown",bodyX+half+4,y+24,bodyWidth-half-4,()->{relationship(value(),false);clearAndInit();});
                row("Confirm selected username",y+48,()->{confirm(value());clearAndInit();});
                button("Previous",bodyX,y+72,half,()->{playerOffset=Math.max(0,playerOffset-4);clearAndInit();});
                button("Next",bodyX+half+4,y+72,bodyWidth-half-4,()->{playerOffset=Math.min(Math.max(0,names().size()-1),playerOffset+4);clearAndInit();});
            }
            case HAZARDS -> {
                toggle("Hazard detection",hazards,y,()->{if(requireAllowed()){hazards=!hazards;hazardMessage="";SCAN.clear();}});
                toggle("Explosives",CFG.hazardExplosives,y+24,()->{CFG.hazardExplosives=!CFG.hazardExplosives;CFG.save();});
                toggle("Arrow concentrations",CFG.hazardArrows,y+48,()->{CFG.hazardArrows=!CFG.hazardArrows;CFG.save();});
                toggle("Surface / pitfall indicators",CFG.hazardSurface,y+72,()->{CFG.hazardSurface=!CFG.hazardSurface;CFG.save();});
                toggle("Low-confidence notices",CFG.hazardLowConfidence,y+96,()->{CFG.hazardLowConfidence=!CFG.hazardLowConfidence;CFG.save();});
                toggle("Spoken warnings",CFG.hazardSpeech,y+120,()->{CFG.hazardSpeech=!CFG.hazardSpeech;CFG.save();});
            }
            case VOICE -> {
                toggle("Local companion",CFG.voiceEnabled,y,()->{CFG.voiceEnabled=!CFG.voiceEnabled;if(CFG.voiceToken==null||CFG.voiceToken.isBlank())CFG.voiceToken=UUID.randomUUID().toString();CFG.save();});
                row("Copy companion token",y+24,()->{if(CFG.voiceToken!=null&&!CFG.voiceToken.isBlank()){MC.keyboard.setClipboard(CFG.voiceToken);say("Companion token copied locally.");}else say("Enable companion first.");});
                row("Test voice response",y+48,()->say("Minecraft assistant ready."));
                row("Stop speech",y+72,VOICE::stopSpeech);
                row("Export companion files",y+96,CompanionExport::export);
            }
            case HUD -> {
                row("Edit HUD positions",y,()->MC.setScreen(new HudEditor(this)));
                toggle("Status HUD",CFG.hudVisible,y+24,()->{CFG.hudVisible=!CFG.hudVisible;CFG.save();});
                row("Reset HUD positions",y+48,()->{CFG.hudX=.02;CFG.hudY=.70;CFG.hazardX=.02;CFG.hazardY=.02;CFG.subtitleX=.02;CFG.subtitleY=.80;CFG.save();});
            }
        }
        button("Done",bodyX,top+heightPanel-25,bodyWidth,this::close);
    }
    private void line(DrawContext c,String text,int y,int color){
        if(y+10>=top+heightPanel-28)return;
        c.drawTextWithShadow(textRenderer,textRenderer.trimToWidth(text,bodyWidth-4),bodyX,y,color);
    }
    @Override public void render(DrawContext c,int mx,int my,float delta){
        c.fill(0,0,width,height,0x99000000);c.fill(left,top,left+panel,top+heightPanel,BG);
        c.drawStrokedRectangle(left,top,panel,heightPanel,EDGE);
        c.fill(left+1,top+1,left+panel-1,top+25,PANEL);c.fill(left+navWidth,top+25,left+navWidth+1,top+heightPanel-1,EDGE);
        c.drawTextWithShadow(textRenderer,"MINECRAFT AI ASSISTANT",left+26,top+9,ACCENT);
        c.fill(left+2,top+2,left+panel-2,top+3,0xff81704e);
        c.drawItem(new ItemStack(Items.COMPASS),left+5,top+5);
        int navStep=Math.max(18,Math.min(24,(heightPanel-44)/8));
        var icons=List.of(Items.COMPASS,Items.SPYGLASS,Items.GRASS_BLOCK,Items.MAP,Items.PLAYER_HEAD,Items.TNT,Items.NOTE_BLOCK,Items.PAINTING);
        for(int i=0;i<icons.size();i++)c.drawItem(new ItemStack(icons.get(i)),left+6,top+31+i*navStep);
        line(c,page.name().replace('_',' '),top+30,ACCENT);
        int y=top+43;
        switch(page){
            case OVERVIEW -> {line(c,"Client-only / no combat automation",y+101,MUTED);line(c,"SMP permission is opt-in.",y+113,MUTED);}
            case ENTITIES -> {line(c,"Loaded, non-invisible entities only.",y+122,MUTED);line(c,"Green allies / white unknowns / red hostile.",y+134,MUTED);}
            case BLOCKS -> {line(c,"Matches: "+SCAN.matches().size()+(SCAN.complete()?"":" (scanning)"),y+76,ACCENT);line(c,SCAN.status(),y+88,MUTED);line(c,"Loaded chunks only.",y+100,MUTED);}
            case LOCATOR -> {int offset=y+122;for(var text:textRenderer.wrapLines(Text.literal(locatorResult),Math.max(30,bodyWidth-4))){if(offset+10>=top+heightPanel-28)break;c.drawTextWithShadow(textRenderer,text,bodyX,offset,ACCENT);offset+=10;}}
            case PLAYERS -> {
                if(!choices.isEmpty())line(c,"Confirm: "+String.join(", ",choiceNames),y+96,0xffffcc66);
                var roster=new ArrayList<>(names().entrySet());roster.sort(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER));
                for(int i=playerOffset;i<Math.min(roster.size(),playerOffset+4);i++){
                    var e=roster.get(i);boolean ally=CFG.allies.getOrDefault(scope,Set.of()).contains(e.getValue().toString());
                    line(c,e.getKey()+"  "+(ally?"Ally":"Unknown"),y+108+(i-playerOffset)*11,ally?0xff65e894:MUTED);
                }
            }
            case HAZARDS -> {line(c,hazardMessage.isBlank()?"No current warning":hazardMessage,y+145,0xffffaa33);}
            case VOICE -> {line(c,"Companion: "+VOICE.status(),y+122,ACCENT);line(c,"Export scripts, then install Python dependencies.",y+134,MUTED);}
            case HUD -> {line(c,"Drag status, hazard and subtitle panels.",y+76,MUTED);}
        }
        super.render(c,mx,my,delta);
    }
    @Override public boolean shouldPause(){return false;}
}
