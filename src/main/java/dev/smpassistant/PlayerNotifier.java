package dev.smpassistant;

import java.util.*;
import net.minecraft.client.gui.DrawContext;
import static dev.smpassistant.AssistantClient.*;
import static dev.smpassistant.GuiFx.*;

/** Passive notices share the GUI palette and existing relative direction wording. */
final class PlayerNotifier {
    private static final ApproachAlerts DETECTOR=new ApproachAlerts();
    private record Notice(ApproachAlerts.Sample sample,long shown){}
    private static final List<Notice> notices=new ArrayList<>();
    static void reset(){DETECTOR.reset();notices.clear();}
    static void tick(){
        if(!connected()||!allowed()||!CFG.playerNotices){reset();return;}
        long now=System.nanoTime()/1_000_000;
        var samples=new ArrayList<ApproachAlerts.Sample>();
        for(var player:MC.world.getPlayers()){
            if(player==MC.player||!player.isAlive()||player.isSpectator()||!inRange(player.getBlockPos()))continue;
            if(!EntityVisibility.allows(EntityVisibility.Use.ALERT,true,player.isInvisible(),player.isInvisibleTo(MC.player)))continue;
            double distance=player.distanceTo(MC.player);
            if(ally(player)?!CFG.allyNotices:!CFG.unknownNotices)continue;
            samples.add(new ApproachAlerts.Sample(player.getUuid(),player.getName().getString(),ally(player),distance,
                Logic.direction(player.getX()-MC.player.getX(),player.getZ()-MC.player.getZ(),MC.player.getYaw())));
        }
        var alerts=DETECTOR.update(samples,now);
        for(var sample:alerts){
            if((sample.ally()&&!CFG.allyNotices)||(!sample.ally()&&!CFG.unknownNotices))continue;
            notices.removeIf(n->n.sample().id().equals(sample.id()));notices.add(new Notice(sample,now));
        }
        while(notices.size()>3)notices.removeFirst();
        notices.removeIf(n->now-n.shown()>6500);
        var audible=alerts.stream().filter(s->s.ally()?CFG.allyNotices:CFG.unknownNotices).toList();
        if(!audible.isEmpty())GuiFx.playerNotice(audible.stream().allMatch(ApproachAlerts.Sample::ally));
        if(CFG.playerNoticeSpeech&&!audible.isEmpty()){
            var nearest=audible.getFirst();
            VOICE.alert(description(nearest)+(audible.size()>1?" And "+(audible.size()-1)+" more players nearby.":""));
        }
    }
    private static String description(ApproachAlerts.Sample s){return (s.ally()?"Ally ":"Unknown player ")+s.name()+", "+Math.round(s.distance())+" blocks "+s.direction()+".";}
    static void render(DrawContext c,int width,int height){
        if(!allowed()||!CFG.playerNotices)return;
        long now=System.nanoTime()/1_000_000;
        int w=Math.min(245,width-12),x=width-w-6,y=8;
        for(var notice:notices){
            float age=(now-notice.shown())/1000f;
            float a=Math.min(clamp(age/.3f),clamp((6.5f-age)/.3f));
            int offset=Math.round((1-a)*12),color=notice.sample().ally()?GREEN:GOLD;
            gradient(c,x+offset,y,w,42,0xf5141019,0xf50a0810,a);border(c,x+offset,y,w,42,EDGE,a);rect(c,x+offset,y,2,42,color,a);
            text(c,notice.sample().ally()?"ALLY NEARBY":"UNKNOWN NEARBY",x+7+offset,y+6,w-14,color,a,false);
            text(c,notice.sample().name(),x+7+offset,y+18,w-14,INK,a,false);
            text(c,Math.round(notice.sample().distance())+" blocks / "+notice.sample().direction(),x+7+offset,y+30,w-14,MUTED,a,false);
            y+=47;
        }
    }
}
