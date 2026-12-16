package dev.smpassistant;
import java.net.URI;
import java.util.*;
import net.minecraft.text.*;
import static dev.smpassistant.AssistantClient.*;
final class Conversation {
    record Turn(String role,String content){}
    static final ArrayList<Turn> history=new ArrayList<>();
    static int revision;
    private static String offer="";
    private static long offerUntil;
    static void reset(){history.clear();offer="";offerUntil=0;revision++;}
    static void add(String role,String text){history.add(new Turn(role,text));while(history.size()>40)history.removeFirst();revision++;}
    static List<Map<String,String>> context(){
        return history.subList(Math.max(0,history.size()-12),history.size()).stream().map(t->Map.of("role",t.role,"content",t.content)).toList();
    }
    static void chat(String text){
        if(!connected())return;
        MC.inGameHud.getChatHud().addMessage(Text.literal("[ULTRON] ").styled(s->s.withColor(0xffc857).withBold(true)).append(Text.literal(text).styled(s->s.withColor(0xf2eef8))));
    }
    static void confirmation(String text){add("assistant",text);chat(text);}
    static boolean hasOffer(){return !offer.isEmpty()&&System.currentTimeMillis()<=offerUntil;}
    static void cancelOffer(){offer="";offerUntil=0;}
    static boolean accept(String text){
        if(offer.isEmpty()||System.currentTimeMillis()>offerUntil){offer="";return false;}
        String q=text.strip().toLowerCase(Locale.ROOT).replaceFirst("[.!?]+$","");
        if(Set.of("no","no thanks","cancel","decline").contains(q)){offer="";confirmation("Understood. Search cancelled.");return true;}
        if(!Set.of("yes","yes please","sure","go ahead","locate it","find it").contains(q)){offer="";return false;}
        String command=offer;offer="";request(command,false);return true;
    }
    static void answer(String answer,String wiki,String suggested,boolean speak){
        if(CFG.casual())suggested="";
        if(!answer.isBlank()){confirmation(answer);if(speak)ActionBar.show("Reply available in Prompt or chat.");}
        if(wiki.matches("[A-Za-z0-9_()' -]{1,80}")){
            String slug=wiki.trim().replace(' ','_').replace("'","%27");
            URI uri=URI.create("https://minecraft.wiki/w/"+slug);
            MC.inGameHud.getChatHud().addMessage(Text.literal("  Minecraft Wiki: "+wiki+" [open]").styled(s->s.withColor(0x3fa7e0).withUnderline(true).withClickEvent(new ClickEvent.OpenUrl(uri))));
            add("assistant","Wiki: "+wiki+" (clickable in Minecraft chat)");
        }
        if(suggested.matches("locate (structure|biome|natural block) [a-zA-Z0-9_:. -]{1,80}")){
            offer=suggested;offerUntil=System.currentTimeMillis()+60000;
            String question="Want me to "+suggested+"? Say yes or no.";
            confirmation(question);
        }
        if(speak){String spoken=answer+(hasOffer()?" Want me to "+offer+"?":"");if(!spoken.isBlank())VOICE.reply(spoken.length()>950?spoken.substring(0,950):spoken);}
    }
    static void submit(String text,boolean speak){
        if(text.isBlank())return;
        add("user",text);
        submitInput(text,speak);
    }
}
