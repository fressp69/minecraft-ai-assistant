package dev.smpassistant;
import com.google.gson.*;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
final class VanillaLocator {
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private static boolean busy;
    static void search(String kind,String name){
        var mc=AssistantClient.MC;var cfg=AssistantClient.CFG;
        if(kind.equals("block")){
            var id=net.minecraft.util.Identifier.tryParse(AssistantClient.normalize(name));
            if(id==null||!net.minecraft.registry.Registries.BLOCK.containsId(id)){AssistantClient.say("That target is not a registered block. Entity tracking uses loaded world data, without a seed.");return;}
        }
        String seed=cfg.seeds.get(AssistantClient.scope);
        if(seed==null){AssistantClient.say("Set the seed first.");return;}
        if(!cfg.voiceEnabled||cfg.voiceToken.isBlank()){AssistantClient.say("Enable the local companion to use the vanilla prediction engine.");return;}
        if(busy){AssistantClient.say("Vanilla prediction already running.");return;}
        busy=true;var world=mc.world;String scope=AssistantClient.scope;
        var body=new Gson().toJson(Map.of("seed",seed,"kind",kind,"name",name,"dimension",world.getRegistryKey().getValue().toString(),"x",mc.player.getBlockX(),"y",mc.player.getBlockY(),"z",mc.player.getBlockZ()));
        AssistantClient.say((kind.equals("block")?"Starting isolated natural-block prediction for ":"Searching the seed API for ")+name+".");
        HTTP.sendAsync(HttpRequest.newBuilder(URI.create("http://127.0.0.1:8766/locate")).timeout(Duration.ofMinutes(10)).header("Authorization","Bearer "+cfg.voiceToken).header("Content-Type","application/json").POST(HttpRequest.BodyPublishers.ofString(body)).build(),HttpResponse.BodyHandlers.ofString())
        .whenComplete((r,e)->mc.execute(()->{busy=false;if(mc.world!=world||!AssistantClient.scope.equals(scope)||!AssistantClient.allowed())return;
            try{if(e!=null||r.statusCode()!=200)throw new IllegalStateException();AssistantClient.locatorReply(JsonParser.parseString(r.body()).getAsJsonObject().get("text").getAsString());}
            catch(Exception ex){AssistantClient.locatorReply("Local locator companion unavailable or search timed out.");}
        }));
    }
}
