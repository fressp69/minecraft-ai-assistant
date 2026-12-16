package dev.smpassistant;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.text.Text;
import static dev.smpassistant.AssistantClient.*;
final class AssistantScreen extends Screen {
    private TextFieldWidget input;
    private int left,top,panel;
    AssistantScreen(){super(Text.literal("SMP Assistant"));}
    private void button(String label,int x,int y,int w,Runnable run){addDrawableChild(ButtonWidget.builder(Text.literal(label),b->{run.run();}).dimensions(x,y,w,20).build());}
    @Override protected void init(){
        panel=Math.min(350,width-20);left=(width-panel)/2;top=Math.max(8,(height-228)/2);
        int half=(panel-22)/2;
        input=new TextFieldWidget(textRenderer,left+8,top+33,panel-16,20,Text.literal("Request"));input.setMaxLength(200);addDrawableChild(input);
        button("Run request",left+8,top+57,panel-16,()->request(input.getText()));
        button("Players",left+8,top+84,half,()->{if(requireAllowed())players=!players;});
        button("Hostile mobs",left+14+half,top+84,half,()->{if(requireAllowed())hostile=!hostile;});
        button("Hazards",left+8,top+108,half,()->{if(requireAllowed()){hazards=!hazards;hazardMessage="";}});
        button("Stop tracking",left+14+half,top+108,half,AssistantClient::clear);
        button("HUD anchor",left+8,top+132,half,()->{CFG.hudX=CFG.hudX<0.3?0.68:0.02;CFG.hudY=CFG.hudY>0.3?0.08:0.70;CFG.save();});
        button("HUD visibility",left+14+half,top+132,half,()->{CFG.hudVisible=!CFG.hudVisible;CFG.save();});
        button("Set seed from input",left+8,top+156,half,()->{try{CFG.seeds.put(scope,Long.toString(Long.parseLong(input.getText().trim())));CFG.save();say("Seed saved locally.");}catch(Exception e){say("Enter a signed 64-bit seed.");}});
        button("Voice on/off",left+14+half,top+156,half,()->{CFG.voiceEnabled=!CFG.voiceEnabled;if(CFG.voiceToken.isBlank())CFG.voiceToken=java.util.UUID.randomUUID().toString();CFG.save();say("Voice "+(CFG.voiceEnabled?"enabled; configure companion token.":"disabled."));});
        button("Toggle SMP permission",left+8,top+180,panel-16,()->{if(!connected()||MC.isInSingleplayer())return;if(!CFG.allowedServers.add(scope))CFG.allowedServers.remove(scope);CFG.save();clear();hazards=false;});
        button("Done",left+8,top+204,panel-16,this::close);
    }
    @Override public void render(DrawContext c,int mx,int my,float delta){
        c.fill(0,0,width,height,0x99000000);c.fill(left,top,left+panel,top+228,0xff171e25);c.drawStrokedRectangle(left,top,panel,228,0xff576775);
        c.drawTextWithShadow(textRenderer,"SMP ASSISTANT",left+8,top+8,0xff8bddff);
        c.drawTextWithShadow(textRenderer,"Players "+players+" | Hostile "+hostile+" | Hazards "+hazards+" | Allowed "+allowed(),left+8,top+20,0xffbfcbd4);
        super.render(c,mx,my,delta);
    }
    @Override public boolean shouldPause(){return false;}
}
