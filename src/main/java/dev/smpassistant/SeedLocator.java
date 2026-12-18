package dev.smpassistant;
import com.google.gson.*;
import net.minecraft.client.MinecraftClient;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;
final class SeedLocator {
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private static final Map<String,Integer> TYPES=Map.ofEntries(
        Map.entry("desert pyramid",1),Map.entry("desert temple",1),Map.entry("jungle temple",2),Map.entry("swamp hut",3),Map.entry("igloo",4),Map.entry("village",5),Map.entry("ocean ruin",6),Map.entry("shipwreck",7),Map.entry("ocean monument",8),Map.entry("woodland mansion",9),Map.entry("pillager outpost",10),Map.entry("ruined portal",11),Map.entry("nether ruined portal",12),Map.entry("ancient city",13),Map.entry("buried treasure",14),Map.entry("mineshaft",15),Map.entry("trail ruins",23),Map.entry("trial chambers",24));
    static boolean busy;
    static String normalize(String name){
        name=name.trim().toLowerCase(Locale.ROOT).replaceFirst("^minecraft:","").replace('_',' ');
        return Map.of("trial chamber","trial chambers","ancient cities","ancient city","monument","ocean monument","mansion","woodland mansion","witch hut","swamp hut","jungle pyramid","jungle temple").getOrDefault(name,name);
    }
    static boolean recognizes(String name){name=normalize(name);return TYPES.containsKey(name)||Set.of("stronghold","fortress","nether fortress","bastion","bastion remnant","end city").contains(name);}
    static void search(String input,MinecraftClient mc){
        String name=normalize(input);Integer type=TYPES.get(name);
        if(type==null){VanillaLocator.search("structure",name);return;}
        String seed=AssistantClient.CFG.seeds.get(AssistantClient.scope);
        if(seed==null){AssistantClient.say("Set a world seed in the assistant screen.");return;}
        String dimension=mc.world.getRegistryKey().getValue().toString();
        if((type==12&&!dimension.equals("minecraft:the_nether"))||(type!=12&&!dimension.equals("minecraft:overworld"))){VanillaLocator.search("structure",name);return;}
        if(busy){AssistantClient.say("A locator search is already running.");return;}
        busy=true;var world=mc.world;String scope=AssistantClient.scope;double x=mc.player.getX(),z=mc.player.getZ();
        String url="http://127.0.0.1:7890/GetStructures/java?seed="+seed+"&x="+x+"&z="+z+"&radius=500&max=20&types="+type+"&version=1.21.9";
        AssistantClient.say("Searching the local SeedFinder service for "+name+".");
        HTTP.sendAsync(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20)).GET().build(),HttpResponse.BodyHandlers.ofString())
            .whenComplete((response,error)->{
                String result;
                try{
                    if(error!=null||response.statusCode()!=200)throw new IllegalStateException("local service unavailable");
                    var root=JsonParser.parseString(response.body()).getAsJsonObject();var list=root.getAsJsonArray("results");
                    var best=new ArrayList<JsonObject>();for(var item:list)best.add(item.getAsJsonObject());
                    best.sort(Comparator.comparingDouble(a->Math.hypot(a.get("x").getAsDouble()-x,a.get("z").getAsDouble()-z)));
                    if(best.isEmpty())result="No predicted "+name+" in the 8000-block search radius.";
                    else {var p=best.getFirst();int px=p.get("x").getAsInt(),pz=p.get("z").getAsInt();result="Predicted "+name+" at "+px+", "+pz+" ("+Math.round(Math.hypot(px-x,pz-z))+" blocks "+Logic.cardinal(px-x,pz-z)+"). Not verified in the world.";}
                }catch(Exception e){result="Seed API unavailable. Start the updated companion and check your internet connection.";}
                String answer=result;mc.execute(()->{busy=false;if(mc.world==world&&AssistantClient.scope.equals(scope)&&AssistantClient.allowed())AssistantClient.locatorReply(answer);});
            });
    }
}
