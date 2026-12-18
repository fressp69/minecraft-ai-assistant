package dev.smpassistant;

import net.minecraft.client.MinecraftClient;
import java.net.*;
import java.net.http.*;
import java.time.Duration;
import javax.imageio.ImageIO;
import java.io.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/** Surface biome estimates from local SeedFinder's documented indexed PNG API.
 * Y=319 sampling, not a cave-biome search or a guaranteed nearest block. */
final class BiomeLocator {
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private static final Map<String,Integer> IDS=Map.ofEntries(
      Map.entry("ocean",0),Map.entry("plains",1),Map.entry("desert",2),Map.entry("windswept_hills",3),Map.entry("forest",4),Map.entry("taiga",5),Map.entry("swamp",6),Map.entry("river",7),
      Map.entry("frozen_ocean",10),Map.entry("frozen_river",11),Map.entry("snowy_plains",12),Map.entry("mushroom_fields",14),Map.entry("beach",16),Map.entry("jungle",21),Map.entry("sparse_jungle",23),
      Map.entry("deep_ocean",24),Map.entry("stony_shore",25),Map.entry("snowy_beach",26),Map.entry("birch_forest",27),Map.entry("dark_forest",29),Map.entry("snowy_taiga",30),Map.entry("old_growth_pine_taiga",32),
      Map.entry("windswept_forest",34),Map.entry("savanna",35),Map.entry("savanna_plateau",36),Map.entry("badlands",37),Map.entry("wooded_badlands",38),Map.entry("warm_ocean",44),Map.entry("lukewarm_ocean",45),
      Map.entry("cold_ocean",46),Map.entry("deep_lukewarm_ocean",48),Map.entry("deep_cold_ocean",49),Map.entry("deep_frozen_ocean",50),Map.entry("sunflower_plains",129),Map.entry("windswept_gravelly_hills",131),
      Map.entry("flower_forest",132),Map.entry("ice_spikes",140),Map.entry("old_growth_birch_forest",155),Map.entry("old_growth_spruce_taiga",160),Map.entry("windswept_savanna",163),Map.entry("eroded_badlands",165),
      Map.entry("bamboo_jungle",168),Map.entry("meadow",177),Map.entry("grove",178),Map.entry("snowy_slopes",179),Map.entry("jagged_peaks",180),Map.entry("frozen_peaks",181),Map.entry("stony_peaks",182),
      Map.entry("mangrove_swamp",184),Map.entry("cherry_grove",185),Map.entry("pale_garden",186));
    static boolean busy;
    record Point(int x,int z,double distance){}
    static boolean recognizes(String query){return IDS.containsKey(query.toLowerCase(Locale.ROOT).replace(' ','_').replaceFirst("^minecraft:",""));}
    static void search(String query,MinecraftClient mc){
        String name=query.trim().replace(' ','_').replaceFirst("^minecraft:","");
        Integer id=IDS.get(name);
        if(id==null){VanillaLocator.search("biome",name);return;}
        String seed=AssistantClient.CFG.seeds.get(AssistantClient.scope);
        if(seed==null){AssistantClient.say("Set a world seed first.");return;}
        if(!mc.world.getRegistryKey().getValue().toString().equals("minecraft:overworld")){VanillaLocator.search("biome",name);return;}
        if(busy){AssistantClient.say("A biome search is already running.");return;}
        busy=true;var world=mc.world;String scope=AssistantClient.scope;int x=mc.player.getBlockX(),z=mc.player.getBlockZ();
        AssistantClient.say("Searching for predicted "+name.replace('_',' ')+".");
        CompletableFuture.supplyAsync(()->{
            try{
                Point best=null;
                // 5x5 nonoverlapping tiles, 16-block grid, approximately 4,000 blocks each direction.
                for(int ring=0;ring<=2;ring++){
                    for(int dx=-ring;dx<=ring;dx++)for(int dz=-ring;dz<=ring;dz++){
                        if(Math.max(Math.abs(dx),Math.abs(dz))!=ring)continue;
                        Point p=tile(seed,x+dx*1600,z+dz*1600,x,z,id,100,16);
                        if(p!=null&&(best==null||p.distance<best.distance))best=p;
                    }
                    // No unsearched sample can be closer than the next ring's inner boundary.
                    if(best!=null&&best.distance<(ring*1600+784))break;
                }
                if(best==null)return "No "+name.replace('_',' ')+" found on the sampled surface grid.";
                return "Predicted "+name.replace('_',' ')+" near "+best.x+", "+best.z+" ("+Math.round(best.distance)+" blocks). Surface sample, not verified.";
            }catch(Exception e){return "Biome API search failed. Start the updated companion and check your internet connection.";}
        }).whenComplete((reply,error)->mc.execute(()->{busy=false;if(mc.world==world&&AssistantClient.scope.equals(scope)&&AssistantClient.allowed())AssistantClient.locatorReply(error==null?reply:"Biome search failed.");}));
    }
    static Point tile(String seed,int tx,int tz,int x,int z,int id,int size,int scale)throws Exception{
        String url="http://127.0.0.1:7890/GetBiomes?seed="+seed+"&x="+tx+"&z="+tz+"&size="+size+"&scale="+scale+"&outputformat=image&version=1.21.9";
        var response=HTTP.send(HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(10)).GET().build(),HttpResponse.BodyHandlers.ofByteArray());
        if(response.statusCode()!=200||response.body().length>200000)throw new IOException("invalid response");
        var img=ImageIO.read(new ByteArrayInputStream(response.body()));
        if(img==null||img.getWidth()!=size||img.getHeight()!=size||!(img.getColorModel() instanceof java.awt.image.IndexColorModel))throw new IOException("expected indexed biome map");
        Point best=null;var raster=img.getRaster();
        for(int j=0;j<size;j++)for(int i=0;i<size;i++)if(raster.getSample(i,j,0)==id){
            int bx=tx+(i-size/2)*scale,bz=tz+(j-size/2)*scale;double d=Math.hypot(bx-x,bz-z);
            if(best==null||d<best.distance)best=new Point(bx,bz,d);
        }
        return best;
    }
}
