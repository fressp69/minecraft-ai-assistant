package dev.smpassistant;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.*;
final class Settings {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static Path configPath(){return FabricLoader.getInstance().getConfigDir().resolve("smpassistant.json");}
    Set<String> allowedServers=new HashSet<>();
    Map<String,Set<String>> allies=new HashMap<>();
    Map<String,String> seeds=new HashMap<>();
    boolean hudVisible=true;
    boolean playerNotices=true,allyNotices=true,unknownNotices=true,playerNoticeSpeech=true,playerNoticeSound=true;
    double brewingGuideX=-1,brewingGuideY=-1;
    boolean guiSound=true,hoverSound=true,typeSound=true;
    int hudLayoutVersion=2;
    boolean hazardExplosives=true,hazardArrows=true,hazardSurface=true,hazardLowConfidence=false,hazardSpeech=true;
    int allyColor=0xff55ff88,unknownColor=0xffeeeeee,hostileColor=0xffff6666,entityColor=0xff55ddff,blockColor=0xff55ddff,hazardColor=0xffffaa33;
    double hazardX=12.0/640,hazardY=7.0/360;
    double hudX=0,hudY=1;
    void resetHud(){hudX=0;hudY=1;hazardX=12.0/640;hazardY=7.0/360;hudLayoutVersion=2;}
    boolean voiceEnabled=false;
    String voiceToken="";
    String aiBackend="ollama",aiModel="qwen2.5:3b";
    boolean companionVoice=false;
    String interactionMode="aware";
    boolean casual(){return "casual".equals(interactionMode);}
    static Settings load(){return load(configPath());}
    static Settings load(Path path){try{if(Files.isRegularFile(path)){var raw=com.google.gson.JsonParser.parseString(Files.readString(path)).getAsJsonObject();Settings s=GSON.fromJson(raw,Settings.class);if(s!=null){if(s.allowedServers==null)s.allowedServers=new HashSet<>();if(s.allies==null)s.allies=new HashMap<>();if(s.seeds==null)s.seeds=new HashMap<>();if(s.voiceToken==null)s.voiceToken="";if(!"casual".equals(s.interactionMode))s.interactionMode="aware";if(!raw.has("hudLayoutVersion")||s.hudLayoutVersion<2)s.resetHud();return s;}}}catch(Exception e){System.err.println("SMP Assistant settings: "+e);}return new Settings();}
    void save(){save(configPath());}
    void save(Path path){try{Files.createDirectories(path.getParent());Path tmp=path.resolveSibling(path.getFileName()+".tmp");Files.writeString(tmp,GSON.toJson(this));Files.move(tmp,path,StandardCopyOption.REPLACE_EXISTING);}catch(Exception e){System.err.println("SMP Assistant settings: "+e);}}
}
