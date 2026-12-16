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
            try{var o=JsonParser.parseString(r.body()).getAsJsonObject();state=o.has("state")?o.get("state").getAsString():"idle";String s=o.get("text").getAsString();if(!s.isBlank()&&s.length()<=200)AssistantClient.request(s,false);}catch(Exception ignored){}
        }));
    }
    boolean interpret(String s){
        if(!enabled()||interpreting||s.length()>200)return false;
        interpreting=true;long epoch=generation;
        http.sendAsync(req("/interpret").timeout(Duration.ofSeconds(22)).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(gson.toJson(java.util.Map.of("text",s)))).build(),HttpResponse.BodyHandlers.ofString())
        .whenComplete((r,e)->AssistantClient.MC.execute(()->{
            if(epoch!=generation)return;interpreting=false;
            if(!enabled()||!AssistantClient.connected())return;
            try{if(e!=null||r.statusCode()!=200)throw new IllegalStateException();
                String result=JsonParser.parseString(r.body()).getAsJsonObject().get("text").getAsString();
                AssistantClient.request(result,false);
            }catch(Exception ex){AssistantClient.say("Voice/AI companion unavailable.");}
        }));return true;
    }
    void stopSpeech(){
        if(enabled())http.sendAsync(req("/stop").header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString("{}")).build(),HttpResponse.BodyHandlers.discarding()).exceptionally(e->null);
    }
    void reply(String s){
        if(!enabled())return;
        http.sendAsync(req("/reply").header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(gson.toJson(java.util.Map.of("text",s,"confirm",!AssistantClient.choices.isEmpty())))).build(),HttpResponse.BodyHandlers.discarding()).exceptionally(e->null);
    }
}
