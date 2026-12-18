package dev.smpassistant;

import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.CharInput;
import net.minecraft.client.input.KeyInput;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import java.util.function.*;
import static dev.smpassistant.AssistantClient.*;
import static dev.smpassistant.GuiFx.*;

/** Independently implemented, based on the approved 640x360 editable atlas. */
final class AssistantScreen extends Screen {
    private enum Page { OVERVIEW, ENTITIES, BLOCKS, LOCATOR, PLAYERS, HAZARDS, VOICE, HUD, PROMPT }
    private record Control(int x,int y,int w,int h,String label,Runnable action,BooleanSupplier toggle,boolean tab,boolean selected,int icon){
        boolean hit(double mx,double my){return mx>=x&&mx<x+w&&my>=y&&my<y+h;}
    }
    private record Field(int x,int y,int w,int h,TextFieldWidget widget){}
    private record Line(int x,int y,int w,int color,Supplier<String> text){}
    private record Box(int x,int y,int w,int h){}
    private static final String[] TAB_NAMES={"Overview","Entities","Blocks","Locator","Players","Hazards","Voice","HUD","Prompt"};
    private static final Item[] ICONS={Items.COMPASS,Items.SPYGLASS,Items.GRASS_BLOCK,Items.MAP,Items.PLAYER_HEAD,Items.TNT,Items.NOTE_BLOCK,Items.PAINTING,Items.WRITABLE_BOOK};
    private final List<Control> tabs=new ArrayList<>(), controls=new ArrayList<>();
    private final List<Field> fields=new ArrayList<>();
    private final List<Line> lines=new ArrayList<>();
    private final List<Box> boxes=new ArrayList<>();
    private final Map<Control,Float> hoverAmounts=new HashMap<>();
    private final Map<Page,Map<String,String>> drafts=new EnumMap<>(Page.class);
    private final Map<String,Field> fieldIds=new LinkedHashMap<>();
    private Page page, next;
    private Field focus;
    private Control hovered;
    private long opened=System.nanoTime(), transition, closing, lastFrame;
    private int phase,playerOffset,choiceOffset,promptScroll,promptRevision=-1;
    private final List<net.minecraft.text.OrderedText> promptRows=new ArrayList<>();
    private final List<Integer> promptColors=new ArrayList<>();
    private boolean openSoundPlayed;
    private float scale=1, originX,originY;
    AssistantScreen(){this("OVERVIEW");}
    AssistantScreen(String name){super(Text.literal("SMP Assistant"));page=Page.valueOf(name);}
    private long now(){return System.nanoTime();}
    private float progress(long start,int ms){return clamp((now()-start)/(ms*1_000_000f));}
    @Override protected void init(){
        if(!openSoundPlayed){GuiFx.open();openSoundPlayed=true;}
        if(!fieldIds.isEmpty())remember();
        build();
    }
    private void remember(){
        var saved=drafts.computeIfAbsent(page,k->new HashMap<>());
        fieldIds.forEach((id,f)->saved.put(id,f.widget.getText()));
    }
    private void switchTo(Page p){if(p==page||phase!=0||closing!=0)return;remember();focus=null;next=p;phase=1;transition=now();GuiFx.tab();}
    private void button(int x,int y,int w,String label,Runnable r){controls.add(new Control(x,y,w,20,label,r,null,false,false,-1));}
    private void toggle(int x,int y,int w,String label,BooleanSupplier state,Runnable r){
        controls.add(new Control(x,y,w,20,label,()->{boolean before=state.getAsBoolean();r.run();if(before!=state.getAsBoolean())GuiFx.toggle(state.getAsBoolean());},state,false,false,-1));
    }
    private void field(String id,int x,int y,int w,String initial,String placeholder){
        var f=new TextFieldWidget(textRenderer,x+5,y,w-10,20,Text.literal(placeholder));
        f.setMaxLength(id.equals("prompt")?1000:200);f.setDrawsBackground(false);f.setEditableColor(INK);f.setPlaceholder(Text.literal(placeholder));
        f.setText(drafts.getOrDefault(page,Map.of()).getOrDefault(id,initial));
        var ff=new Field(x,y,w,20,f);fields.add(ff);fieldIds.put(id,ff);
    }
    private String val(String id){return fieldIds.get(id).widget.getText().strip();}
    private void line(int x,int y,int w,String s,int color){dynamic(x,y,w,()->s,color);}
    private void dynamic(int x,int y,int w,Supplier<String>s,int color){lines.add(new Line(x,y,w,color,s));}
    private void box(int x,int y,int w,int h){boxes.add(new Box(x,y,w,h));}
    private void heading(String s,int y){line(80,y,480,s,GOLD);}
    private void build(){
        tabs.clear();controls.clear();fields.clear();fieldIds.clear();lines.clear();boxes.clear();focus=null;hovered=null;hoverAmounts.clear();
        for(int i=0;i<9;i++){Page p=Page.values()[i];tabs.add(new Control(77+54*i,78,51,19,TAB_NAMES[i],()->switchTo(p),null,true,page==p,i));}
        switch(page){
            case OVERVIEW -> {
                heading("REQUEST",109);field("request",80,123,480,"","Type a request...");
                button(80,149,235,"Run request",()->Conversation.submit(val("request"),true));
                button(325,149,235,"Stop tracking",()->request("stop tracking"));
                toggle(80,176,235,"Allow on this SMP",AssistantClient::allowed,()->{if(!connected()||MC.isInSingleplayer())return;if(!CFG.allowedServers.add(scope))CFG.allowedServers.remove(scope);CFG.save();clear();hazards=false;});
                line(80,207,470,"Client-only / no combat automation",MUTED);
                line(80,220,470,"SMP permission is opt-in.",MUTED);
                line(80,244,470,"J  Open assistant   /   O  Stop tracking",MUTED);
            }
            case ENTITIES -> {
                heading("ENTITY TRACKING",109);
                toggle(80,124,235,"Players",()->players,()->{if(requireAllowed()){players=!players;refreshEntities();}});
                toggle(325,124,235,"Hostile mobs",()->hostile,()->{if(requireAllowed()){hostile=!hostile;refreshEntities();}});
                line(80,153,470,"ENTITY NAME OR ID",MUTED);
                field("entity",80,166,480,entityFilter.replaceFirst("^minecraft:",""),"Entity name or ID");
                button(80,192,235,"Track named entity",()->request("highlight entity "+val("entity")));
                button(325,192,235,"Clear entity tracking",()->{request("stop entity tracking");fieldIds.get("entity").widget.setText("");});
                line(80,226,470,"Loaded, non-invisible entities only.",MUTED);
                line(80,245,110,"Ally",GREEN);line(200,245,110,"Unknown",MUTED);
                line(320,245,110,"Hostile",RED);line(440,245,110,"Requested",BLUE);
            }
            case BLOCKS -> {
                heading("LOADED BLOCK TRACKING",109);field("block",80,124,480,blockFilter.replaceFirst("^minecraft:",""),"Block ID");
                button(80,150,235,"Track loaded blocks",()->request("locate loaded block "+val("block")));
                button(325,150,235,"Clear block tracking",()->{request("stop block tracking");fieldIds.get("block").widget.setText("");});
                box(80,182,480,59);
                dynamic(90,192,450,()->"Matches: "+SCAN.matches().size()+(SCAN.complete()?"":" (scanning)"),GOLD);
                dynamic(90,207,450,SCAN::status,MUTED);
                line(90,222,450,"Loaded chunks only.",MUTED);
            }
            case LOCATOR -> {
                heading("WORLD SEED",108);field("seed",80,121,342,CFG.seeds.getOrDefault(scope,""),"World seed");
                button(432,121,128,"Save seed",()->{try{CFG.seeds.put(scope,Long.toString(Long.parseLong(val("seed"))));CFG.save();say("Seed saved locally.");}catch(Exception e){say("Enter a signed 64-bit seed.");}});
                heading("SEARCH TARGET",150);field("target",80,163,480,"","Structure, biome or natural block");
                button(80,189,154,"Structure",()->request("locate structure "+val("target")));
                button(243,189,154,"Biome",()->request("locate biome "+val("target")));
                button(406,189,154,"Natural block",()->request("locate natural block "+val("target")));
                box(80,218,480,54);
            }
            case PLAYERS -> {
                heading("PLAYER RELATIONSHIPS",108);field("username",80,121,250,"","Online username");
                button(340,121,105,"Ally",()->{relationship(val("username"),true);choiceOffset=0;});
                button(455,121,105,"Unknown",()->{relationship(val("username"),false);choiceOffset=0;});
                box(80,193,480,78);
            }
            case HAZARDS -> {
                heading("ENVIRONMENTAL WARNINGS",109);
                toggle(80,124,235,"Hazard detection",()->hazards,()->{if(requireAllowed()){hazards=!hazards;hazardMessage="";SCAN.clear();}});
                toggle(325,124,235,"Explosives",()->CFG.hazardExplosives,()->{CFG.hazardExplosives=!CFG.hazardExplosives;CFG.save();});
                toggle(80,151,235,"Arrow concentrations",()->CFG.hazardArrows,()->{CFG.hazardArrows=!CFG.hazardArrows;CFG.save();});
                toggle(325,151,235,"Surface / pitfall indicators",()->CFG.hazardSurface,()->{CFG.hazardSurface=!CFG.hazardSurface;CFG.save();});
                toggle(80,178,235,"Low-confidence notices",()->CFG.hazardLowConfidence,()->{CFG.hazardLowConfidence=!CFG.hazardLowConfidence;CFG.save();});
                toggle(325,178,235,"Spoken warnings",()->CFG.hazardSpeech,()->{CFG.hazardSpeech=!CFG.hazardSpeech;CFG.save();});
                box(80,215,480,51);
                dynamic(90,224,450,()->hazardMessage.isBlank()?"No current warning":hazardMessage,GOLD);
                line(90,241,450,"Heuristic detection  /  Loaded client data only",MUTED);
            }
            case VOICE -> {
                heading("PROTOCOL / ULTRON",109);
                toggle(80,124,235,"Local companion",()->CFG.voiceEnabled,()->{CFG.voiceEnabled=!CFG.voiceEnabled;if(CFG.voiceToken==null||CFG.voiceToken.isBlank())CFG.voiceToken=UUID.randomUUID().toString();CFG.save();if(!CFG.voiceEnabled)CompanionProcess.stop();VOICE.reset();});
                toggle(325,124,235,"Microphone / speech",()->CFG.companionVoice,()->{CFG.companionVoice=!CFG.companionVoice;CFG.save();});
                field("model",80,151,342,Objects.toString(CFG.aiModel,""),"Model tag (local or cloud)");
                button(432,151,128,"Next model",()->fieldIds.get("model").widget.setText(CompanionProcess.nextModel(val("model"))));
                button(80,178,154,"Switch backend",()->{CFG.aiBackend="ollama".equals(CFG.aiBackend)?"omniroute":"ollama";CFG.save();say("Backend: "+CFG.aiBackend+". Restart companion to apply.");});
                button(243,178,154,"Refresh models",CompanionProcess::refreshModels);
                button(406,178,154,"Export / guide",CompanionExport::export);
                button(80,205,154,"Start companion",()->{CFG.aiModel=val("model");CFG.save();CompanionProcess.start();});
                button(243,205,154,"Stop companion",CompanionProcess::stop);
                button(406,205,154,"Test connection",CompanionProcess::test);
                dynamic(80,235,480,()->"Backend: "+Objects.toString(CFG.aiBackend,"ollama")+" / Bridge: "+VOICE.status(),GOLD);
                line(80,249,480,"Cloud backends send prompts/history to the selected provider.",MUTED);
                line(80,263,480,"Text needs Python only. Voice setup: exported VOICE.md.",MUTED);
            }
            case PROMPT -> {
                dynamic(80,109,480,()->"ULTRON / "+(CFG.casual()?"CASUAL":"AWARE"),GOLD);box(80,123,480,120);
                field("prompt",80,250,395,"","Ask anything about Minecraft...");
                button(485,250,75,"ENTER",this::submitPrompt);
                line(80,282,365,"Scroll conversation  /  Wiki links in local chat",MUTED);
            }
            case HUD -> {
                heading("HUD POSITIONING",109);
                button(80,124,480,"Edit HUD positions",()->{remember();MC.setScreen(new HudEditor(this));});
                toggle(80,151,235,"Status HUD",()->CFG.hudVisible,()->{CFG.hudVisible=!CFG.hudVisible;CFG.save();});
                button(325,151,235,"Reset HUD positions",()->{CFG.resetHud();CFG.save();});
                toggle(80,181,235,"Incoming player notices",()->CFG.playerNotices,()->{CFG.playerNotices=!CFG.playerNotices;CFG.save();PlayerNotifier.reset();});
                toggle(325,181,235,"Notice voice alerts",()->CFG.playerNoticeSpeech,()->{CFG.playerNoticeSpeech=!CFG.playerNoticeSpeech;CFG.save();});
                toggle(80,208,235,"Notify allies",()->CFG.allyNotices,()->{CFG.allyNotices=!CFG.allyNotices;CFG.save();PlayerNotifier.reset();});
                toggle(325,208,235,"Notify unknowns",()->CFG.unknownNotices,()->{CFG.unknownNotices=!CFG.unknownNotices;CFG.save();PlayerNotifier.reset();});
                toggle(80,235,235,"Notice sound effects",()->CFG.playerNoticeSound,()->{CFG.playerNoticeSound=!CFG.playerNoticeSound;CFG.save();});
                line(325,241,235,"64 blocks / 30s cooldown",MUTED);
                line(80,258,470,"Voice needs Local companion + Microphone / speech.",MUTED);
            }
        }
        controls.add(new Control(459,282,101,19,"Done",this::close,null,false,false,-1));
    }
    private void submitPrompt(){String q=val("prompt");if(q.isBlank())return;fieldIds.get("prompt").widget.setText("");promptScroll=0;Conversation.submit(q,false);}
    private void transform(){scale=Math.min(1f,Math.min(width/640f,height/360f));originX=(width-640*scale)/2;originY=(height-360*scale)/2;}
    private double lx(double x){return (x-originX)/scale;}
    private double ly(double y){return (y-originY)/scale;}
    private boolean ready(){return phase==0&&closing==0&&progress(opened,300)>=1;}
    private Control candidate(int index,int x,int w){
        if(index>=choiceNames.size()||choices.isEmpty()||System.currentTimeMillis()>choiceExpiry)return null;
        String name=choiceNames.get(index);
        return new Control(x,164,w,20,(index+1)+"  "+name,()->confirm(name),null,false,false,-1);
    }
    private List<Control> currentControls(){
        var all=new ArrayList<>(controls);
        if(page==Page.PLAYERS&&!choices.isEmpty()&&System.currentTimeMillis()<=choiceExpiry){
            int max=Math.max(0,((choiceNames.size()-1)/2)*2);choiceOffset=Math.min(choiceOffset,max);
            var first=candidate(choiceOffset,80,235);var second=candidate(choiceOffset+1,325,235);
            if(first!=null)all.add(first);if(second!=null)all.add(second);
        }
        return all;
    }
    private void paintControl(DrawContext c,Control b,float a,double mx,double my,float dt){
        if(a<.01f)return;
        boolean over=ready()&&b.hit(mx,my);
        // Dynamic player candidate buttons are recreated each frame; key hover by stable coordinates and label.
        boolean on=b.toggle!=null&&b.toggle.getAsBoolean();
        float old=hoverAmounts.getOrDefault(b,0f);
        float h=old+( (over?1f:0f)-old)*Math.min(1f,dt/110f);
        if(b.tab||controls.contains(b))hoverAmounts.put(b,h);
        else h=over?1f:0f;
        int tint=on?GREEN:GOLD;
        int top=mix(0xff1a1424,tint,(b.selected?.23f:.12f)+h*.25f);
        gradient(c,b.x,b.y,b.w,b.h,top,0xff0a0810,a);
        border(c,b.x,b.y,b.w,b.h,mix(EDGE,tint,(b.selected?.8f:.35f)+h*.65f),a);
        if(b.selected)rect(c,b.x,b.y+b.h-2,b.w,2,GOLD,a);
        if(b.icon>=0&&a>.5f){
            var m=c.getMatrices();m.pushMatrix();m.translate(b.x+2,b.y+(b.h-10)/2f);m.scale(.625f,.625f);c.drawItem(new ItemStack(ICONS[b.icon]),0,0);m.popMatrix();
            m.pushMatrix();m.translate(b.x+13,b.y+(b.h-7)/2f);m.scale(.85f,.85f);text(c,b.label,0,0,(int)((b.w-15)/.85f),b.selected?GOLD:INK,a,true);m.popMatrix();
        }else if(b.toggle!=null){
            text(c,b.label,b.x+3,b.y+(b.h-8)/2,b.w-36,INK,a,false);
            text(c,on?"ON":"OFF",b.x+b.w-31,b.y+(b.h-8)/2,27,on?GREEN:DIM,a,true);
        }else text(c,b.label,b.x+3,b.y+(b.h-8)/2,b.w-6,INK,a,true);
    }
    @Override public void render(DrawContext c,int mx,int my,float delta){
        transform();
        if(phase==1&&progress(transition,200)>=1){page=next;build();phase=2;transition=now();}
        if(phase==2&&progress(transition,180)>=1)phase=0;
        if(closing!=0&&progress(closing,220)>=1){MC.setScreen(null);return;}
        float p=progress(opened,300),a=p,body=phase==1?1-progress(transition,200):phase==2?progress(transition,180):1;
        float eased=(float)Math.pow(1-p,3),pop=1-.06f*eased,dy=12*eased;
        if(closing!=0){float q=progress(closing,220);a=1-q;pop=1-.06f*q;dy=10*q;}
        float dt=lastFrame==0?16:Math.min(100,(now()-lastFrame)/1_000_000f);lastFrame=now();
        rect(c,0,0,width,height,0xb0050308,a);
        var m=c.getMatrices();m.pushMatrix();m.translate(originX,originY);m.scale(scale,scale);m.translate(320,180+dy);m.scale(pop,pop);m.translate(-320,-180);
        double x=lx(mx),y=ly(my);
        gradient(c,65,35,510,278,0xf5141019,0xf50a0810,a);border(c,65,35,510,278,EDGE,a);rect(c,65,35,510,2,GOLD,a);
        m.pushMatrix();m.translate(79,46);m.scale(1.25f,1.25f);text(c,"MINECRAFT AI ASSISTANT",0,0,385,GOLD,a,false);m.popMatrix();
        text(c,"SMP COMPANION  /  "+page.name(),79,61,482,MUTED,a,false);
        for(var b:tabs)paintControl(c,b,a,x,y,dt);
        float ba=a*body;
        for(var b:boxes){gradient(c,b.x,b.y,b.w,b.h,0xff1a1424,0xff0a0810,ba);border(c,b.x,b.y,b.w,b.h,EDGE,ba);}
        for(var l:lines)text(c,l.text.get(),l.x,l.y,l.w,l.color,ba,false);
        for(var f:fields){
            rect(c,f.x,f.y,f.w,f.h,0xff0a0810,ba);
            border(c,f.x,f.y,f.w,f.h,focus==f||(ready()&&x>=f.x&&x<f.x+f.w&&y>=f.y&&y<f.y+f.h)?GOLD:EDGE,ba);
            if(ba>.98f)f.widget.render(c,(int)x,(int)y,delta);
            else text(c,f.widget.getText(),f.x+5,f.y+6,f.w-10,INK,ba,false);
        }
        var current=currentControls();
        for(var b:current)paintControl(c,b,ba,x,y,dt);
        if(page==Page.PROMPT){
            if(promptRevision!=Conversation.revision){promptScroll=0;promptRevision=Conversation.revision;promptRows.clear();promptColors.clear();
                for(var turn:Conversation.history){int color=turn.role().equals("user")?BLUE:INK;
                    for(var row:textRenderer.wrapLines(Text.literal((turn.role().equals("user")?"You: ":"Ultron: ")+turn.content()),458)){promptRows.add(row);promptColors.add(color);}}}
            var rows=promptRows;var colors=promptColors;
            int visible=VOICE.status().equals("thinking")?9:10;promptScroll=Math.min(promptScroll,Math.max(0,rows.size()-visible));int end=Math.max(0,rows.size()-promptScroll),start=Math.max(0,end-visible);
            for(int i=start;i<end;i++)if(ba>.04f)c.drawTextWithShadow(textRenderer,rows.get(i),90,129+(i-start)*11,alpha(colors.get(i),ba));
            if(rows.isEmpty())text(c,"Ask about recipes, farms, mechanics, or just say hello.",90,130,458,MUTED,ba,false);
            if(VOICE.status().equals("thinking"))text(c,"Ultron is thinking...",90,232,458,GOLD,ba,false);
        }
        if(page==Page.LOCATOR){
            int yy=227;
            for(var line:textRenderer.wrapLines(Text.literal(locatorResult),450)){
                if(yy>253||ba<.04f)break;
                c.drawTextWithShadow(textRenderer,line,90,yy,alpha(yy==227?GOLD:MUTED,ba));yy+=13;
            }
        }
        if(page==Page.VOICE){
            String state=VOICE.status().toUpperCase(Locale.ROOT);rect(c,325,124,235,20,0xff100d16,ba);border(c,325,124,235,20,EDGE,ba);
            text(c,state,328,130,229,state.equals("OFFLINE")||state.equals("DISABLED")?DIM:GREEN,ba,true);
        }
        if(page==Page.PLAYERS){
            if(!choices.isEmpty()&&System.currentTimeMillis()<=choiceExpiry)
                text(c,"Confirm player"+(choiceNames.size()>2?" (scroll for more)":"")+": "+String.join(" or ",choiceNames),80,151,480,GOLD,ba,false);
            else text(c,"Enter a username to change its relationship.",80,151,480,MUTED,ba,false);
            var roster=new ArrayList<>(names().entrySet());roster.sort(Map.Entry.comparingByKey(String.CASE_INSENSITIVE_ORDER));
            playerOffset=Math.min(playerOffset,Math.max(0,roster.size()-4));
            for(int i=playerOffset;i<Math.min(roster.size(),playerOffset+4);i++){
                var e=roster.get(i);boolean ally=CFG.allies.getOrDefault(scope,Set.of()).contains(e.getValue().toString());int yy=202+(i-playerOffset)*16;
                text(c,e.getKey(),90,yy,340,ally?GREEN:MUTED,ba,false);text(c,ally?"Ally":"Unknown",440,yy,110,ally?GREEN:MUTED,ba,false);
            }
        }
        m.popMatrix();
        Control over=null;
        if(ready()){
            for(var b:tabs)if(b.hit(x,y)){over=b;break;}
            if(over==null)for(var b:current)if(b.hit(x,y)){over=b;break;}
        }
        if(over!=null&&(hovered==null||over.x!=hovered.x||over.y!=hovered.y||!over.label.equals(hovered.label)))GuiFx.hover();
        hovered=over;
    }
    @Override public boolean mouseClicked(Click click,boolean dbl){
        if(!ready())return true;transform();double x=lx(click.x()),y=ly(click.y());
        if(click.button()!=0)return false;
        if(focus!=null)focus.widget.setFocused(false);focus=null;
        for(var f:fields)if(x>=f.x&&x<f.x+f.w&&y>=f.y&&y<f.y+f.h){focus=f;f.widget.setFocused(true);f.widget.onClick(new Click(x,y,click.buttonInfo()),dbl);GuiFx.click();return true;}
        for(var b:tabs)if(b.hit(x,y)){b.action.run();return true;}
        for(var b:currentControls())if(b.hit(x,y)){if(b.toggle==null&&!b.label.equals("Done"))GuiFx.click();b.action.run();return true;}
        return true;
    }
    @Override public boolean mouseDragged(Click click,double dx,double dy){
        if(focus!=null&&ready()){focus.widget.mouseDragged(new Click(lx(click.x()),ly(click.y()),click.buttonInfo()),dx/scale,dy/scale);return true;}return false;
    }
    @Override public boolean mouseScrolled(double x,double y,double horizontal,double vertical){
        if(!ready())return false;
        if(page==Page.PROMPT){if(ly(y)>=123&&ly(y)<=243){promptScroll=Math.max(0,promptScroll+(vertical>0?3:-3));return true;}return false;}
        if(page!=Page.PLAYERS)return false;
        double yy=ly(y);int sign=vertical>0?-1:1;
        if(yy>=150&&yy<190&&!choices.isEmpty())choiceOffset=Math.max(0,Math.min(((choiceNames.size()-1)/2)*2,choiceOffset+sign*2));
        else if(yy>=193&&yy<=271)playerOffset=Math.max(0,Math.min(Math.max(0,names().size()-4),playerOffset+sign));
        return true;
    }
    @Override public boolean charTyped(CharInput input){
        if(!ready()||focus==null)return false;
        String before=focus.widget.getText();boolean result=focus.widget.charTyped(input);
        if(!before.equals(focus.widget.getText()))GuiFx.type(focus.widget.getText().length());return result;
    }
    @Override public boolean keyPressed(KeyInput input){
        if(input.key()==GLFW.GLFW_KEY_ESCAPE){close();return true;}
        if(!ready())return true;
        if(input.key()==GLFW.GLFW_KEY_TAB&&!fields.isEmpty()){
            int i=focus==null?-1:fields.indexOf(focus);
            if(focus!=null)focus.widget.setFocused(false);
            focus=fields.get((i+1)%fields.size());focus.widget.setFocused(true);return true;
        }
        if(focus!=null){
            if(input.key()==GLFW.GLFW_KEY_ENTER&&page==Page.PROMPT){submitPrompt();return true;}
            if(input.key()==GLFW.GLFW_KEY_ENTER&&page==Page.OVERVIEW){Conversation.submit(val("request"),true);return true;}
            String before=focus.widget.getText();boolean result=focus.widget.keyPressed(input);
            if(!before.equals(focus.widget.getText()))GuiFx.type(focus.widget.getText().length());if(result)return true;
        }
        return super.keyPressed(input);
    }
    @Override public void close(){if(closing==0){remember();closing=now();GuiFx.close();}}
    @Override public boolean shouldPause(){return false;}
}
