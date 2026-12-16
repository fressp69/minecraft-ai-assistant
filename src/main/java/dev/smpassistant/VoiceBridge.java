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
        if(!enabled()||s.length()>1000)return false;
        if(interpreting){Conversation.confirmation("I'm still processing the previous request.");return true;}
        interpreting=true;long epoch=generation;
        http.sendAsync(req("/chat").timeout(Duration.ofSeconds(42)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(gson.toJson(java.util.Map.of("text",s,"history",Conversation.context())))).build(),HttpResponse.BodyHandlers.ofString())
        .whenComplete((r,e)->AssistantClient.MC.execute(()->{
            if(epoch!=generation)return;interpreting=false;
            if(!enabled()||!AssistantClient.connected())return;
            try{if(e!=null||r.statusCode()!=200)throw new IllegalStateException();
                var obj=JsonParser.parseString(r.body()).getAsJsonObject();
                String command=obj.get("command").getAsString();
                if(!command.isBlank()&&command.length()<=200){AssistantClient.request(command,false,speak);return;}
                Conversation.answer(obj.get("answer").getAsString(),obj.get("wiki").getAsString(),obj.get("offer").getAsString(),speak);
            }catch(Exception ex){Conversation.confirmation("Conversation companion unavailable. Export the latest scripts and check the connection.");}
        }));return true;
    }
    void stopSpeech(){
        if(enabled())http.sendAsync(req("/stop").header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString("{}")).build(),HttpResponse.BodyHandlers.discarding()).exceptionally(e->null);
    }
    void reply(String s){
        if(!enabled())return;
        http.sendAsync(req("/reply").header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(gson.toJson(java.util.Map.of("text",s,"confirm",!AssistantClient.choices.isEmpty()||Conversation.hasOffer())))).build(),HttpResponse.BodyHandlers.discarding()).exceptionally(e->null);
    }
}
