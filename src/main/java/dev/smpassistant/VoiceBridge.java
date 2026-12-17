package dev.smpassistant;
import com.google.gson.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.concurrent.*;
final class VoiceBridge {
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofMillis(800)).build();
    private final Gson gson=new Gson();
    private boolean polling,interpreting;
    private String state="offline";
    String status(){return enabled()?(interpreting?"thinking":state):"disabled";}
    private int ticks;
    private long generation;
    private static final String BASE="http://127.0.0.1:8766";
    void reset(){generation++;polling=false;interpreting=false;state="offline";}
    private boolean enabled(){return AssistantClient.CFG.voiceEnabled&&!AssistantClient.CFG.voiceToken.isBlank();}
    private HttpRequest.Builder req(String path){return HttpRequest.newBuilder(URI.create(BASE+path)).timeout(Duration.ofSeconds(2)).header("Authorization","Bearer "+AssistantClient.CFG.voiceToken);}
    void tick(){
        if(!enabled()||polling||++ticks%10!=0)return;
        polling=true;long epoch=generation;
        http.sendAsync(req("/request").GET().build(),HttpResponse.BodyHandlers.ofString()).whenComplete((r,e)->AssistantClient.MC.execute(()->{
            if(epoch!=generation)return;polling=false;
            if(!enabled()||!AssistantClient.connected()||e!=null||r.statusCode()!=200){state="offline";return;}
            try{var o=JsonParser.parseString(r.body()).getAsJsonObject();state=o.has("state")?o.get("state").getAsString():"idle";String s=o.get("text").getAsString();if(!s.isBlank()&&s.length()<=1000)Conversation.submit(s,true);}catch(Exception ignored){}
        }));
    }
    boolean converse(String s,boolean speak){
        if(!enabled()||!AssistantClient.CFG.casual()||s.length()>1000)return false;
        if(interpreting){Conversation.confirmation("I'm still processing the previous request.");return true;}
        interpreting=true;long epoch=generation;
        http.sendAsync(req("/chat").timeout(Duration.ofSeconds(42)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(gson.toJson(java.util.Map.of("text",s,"history",Conversation.context(),"mode","casual")))).build(),HttpResponse.BodyHandlers.ofString())
        .whenComplete((r,e)->AssistantClient.MC.execute(()->{
            if(epoch!=generation)return;interpreting=false;
            if(!enabled()||!AssistantClient.connected()||!AssistantClient.CFG.casual())return;
            try{if(e!=null||r.statusCode()!=200)throw new IllegalStateException();
                var obj=JsonParser.parseString(r.body()).getAsJsonObject();
                // Casual responses can never execute actions, even with an old or malformed companion.
                Conversation.answer(obj.get("answer").getAsString(),obj.get("wiki").getAsString(),"",speak);
            }catch(Exception ex){Conversation.confirmation("Conversation companion unavailable. Export the latest scripts and check the connection.");}
        }));return true;
    }
    boolean interpret(String s,boolean speak){
        if(!enabled()||AssistantClient.CFG.casual()||s.length()>1000)return false;
        if(interpreting){Conversation.confirmation("I'm still processing the previous feature request.");return true;}
        interpreting=true;long epoch=generation;
        http.sendAsync(req("/interpret").timeout(Duration.ofSeconds(42)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(gson.toJson(java.util.Map.of("text",s)))).build(),HttpResponse.BodyHandlers.ofString())
        .whenComplete((r,e)->AssistantClient.MC.execute(()->{
            if(epoch!=generation)return;interpreting=false;
            if(!enabled()||!AssistantClient.connected()||AssistantClient.CFG.casual())return;
            try{
                if(e!=null||r.statusCode()!=200)throw new IllegalStateException();
                String command=JsonParser.parseString(r.body()).getAsJsonObject().get("text").getAsString();
                if(command.isBlank()||command.length()>200||command.equals(s)){AssistantClient.say("Unrecognized feature command. Use /ultron casual for conversation.");return;}
                if(TrackingRequest.loadedOnly(s)&&command.matches("(?i)^(?:locate|highlight|track) .*"))command+=" in my render distance";
                AssistantClient.request(command,false,speak);
            }catch(Exception ex){AssistantClient.say("Feature interpreter unavailable. Exact tracking and toggle commands still work.");}
        }));return true;
    }
    void acknowledge(){
        if(enabled())http.sendAsync(req("/ack").header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString("{}")).build(),HttpResponse.BodyHandlers.discarding()).exceptionally(e->null);
    }
    void stopSpeech(){
        if(enabled())http.sendAsync(req("/stop").header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString("{}")).build(),HttpResponse.BodyHandlers.discarding()).exceptionally(e->null);
    }
    void reply(String s){
        if(!enabled())return;
        http.sendAsync(req("/reply").header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(gson.toJson(java.util.Map.of("text",s,"confirm",!AssistantClient.choices.isEmpty()||Conversation.hasOffer())))).build(),HttpResponse.BodyHandlers.discarding()).exceptionally(e->null);
    }
    void alert(String text){
        if(!enabled()||!AssistantClient.CFG.companionVoice)return;
        http.sendAsync(req("/alert").header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(gson.toJson(java.util.Map.of("text",text)))).build(),HttpResponse.BodyHandlers.discarding()).exceptionally(e->null);
    }
}
