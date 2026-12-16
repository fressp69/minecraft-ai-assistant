package dev.smpassistant;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.*;
final class Settings {
    private static final Gson GSON=new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH=FabricLoader.getInstance().getConfigDir().resolve("smpassistant.json");
    Set<String> allowedServers=new HashSet<>();
    Map<String,Set<String>> allies=new HashMap<>();
    Map<String,String> seeds=new HashMap<>();
    boolean hudVisible=true;
    boolean guiSound=true,hoverSound=true,typeSound=true;
    int hudLayoutVersion=2;
    boolean hazardExplosives=true,hazardArrows=true,hazardSurface=true,hazardLowConfidence=false,hazardSpeech=true;
    int allyColor=0xff55ff88,unknownColor=0xffeeeeee,hostileColor=0xffff6666,entityColor=0xff55ddff,blockColor=0xff55ddff,hazardColor=0xffffaa33;
    double hazardX=12.0/640,hazardY=7.0/360;
    double hudX=0,hudY=1;
    void resetHud(){hudX=0;hudY=1;hazardX=12.0/640;hazardY=7.0/360;hudLayoutVersion=2;}
    boolean voiceEnabled=false;
    String voiceToken="";
    String aiBackend="omniroute",aiModel="nvidia/nvidia/nemotron-3.5-lightning-30b-a3b";
    boolean companionVoice=false;
    static Settings load(){try{if(Files.isRegularFile(PATH)){var raw=com.google.gson.JsonParser.parseString(Files.readString(PATH)).getAsJsonObject();Settings s=GSON.fromJson(raw,Settings.class);if(s!=null){if(s.allowedServers==null)s.allowedServers=new HashSet<>();if(s.allies==null)s.allies=new HashMap<>();if(s.seeds==null)s.seeds=new HashMap<>();if(s.voiceToken==null)s.voiceToken="";if(!raw.has("hudLayoutVersion")||s.hudLayoutVersion<2)s.resetHud();return s;}}}catch(Exception e){System.err.println("SMP Assistant settings: "+e);}return new Settings();}
    void save(){try{Files.createDirectories(PATH.getParent());Path tmp=PATH.resolveSibling(PATH.getFileName()+".tmp");Files.writeString(tmp,GSON.toJson(this));Files.move(tmp,PATH,StandardCopyOption.REPLACE_EXISTING);}catch(Exception e){System.err.println("SMP Assistant settings: "+e);}}
}
