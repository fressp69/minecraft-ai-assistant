package dev.smpassistant;
import net.minecraft.text.Text;
import dev.smpassistant.mixin.ActionBarAccessor;
import static dev.smpassistant.AssistantClient.*;

/** Uses the actual client-only vanilla action bar and its native final 20-tick fade. */
final class ActionBar {
    private static int[] points=new int[0];
    private static int index;
    private static Text owned;
    private static boolean fadeSound;
    static void clear(){
        if(owned!=null&&((ActionBarAccessor)MC.inGameHud).assistant$getOverlay()==owned)
            MC.inGameHud.setOverlayMessage(Text.empty(),false);
        points=new int[0];index=0;owned=null;fadeSound=false;
    }
    static void show(String text){
        if(!connected())return;
        String clipped=MC.textRenderer.trimToWidth(text,Math.max(40,MC.getWindow().getScaledWidth()-16));
        points=clipped.codePoints().limit(240).toArray();index=0;owned=null;fadeSound=false;
        if(points.length>0)publish();
    }
    private static void publish(){
        index++;owned=Text.literal(new String(points,0,index));
        MC.inGameHud.setOverlayMessage(owned,false);
        if(!Character.isWhitespace(points[index-1]))GuiFx.type(index);
    }
    static void tick(){
        if(owned==null)return;
        var hud=(ActionBarAccessor)MC.inGameHud;
        // A server action bar or another mod can supersede ours. Never restore over it.
        if(hud.assistant$getOverlay()!=owned){points=new int[0];owned=null;return;}
        if(index<points.length){publish();return;}
        int remaining=hud.assistant$getRemaining();
        if(!fadeSound&&remaining<=20&&remaining>0){GuiFx.fade();fadeSound=true;}
        if(remaining<=0){points=new int[0];owned=null;}
    }
}
