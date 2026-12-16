package dev.smpassistant;

import com.google.gson.JsonParser;
import net.fabricmc.loader.api.FabricLoader;
import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import static dev.smpassistant.AssistantClient.*;

/** Owns only the companion started by this mod; never installs external software. */
final class CompanionProcess {
    private static Process process;
    private static boolean starting;
    private static int generation;
    private static final HttpClient HTTP=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build();
    private static final List<String> models=new ArrayList<>();
    static {Runtime.getRuntime().addShutdownHook(new Thread(CompanionProcess::stopOwned));}
    private static synchronized void stopOwned(){generation++;if(process!=null){process.destroy();process=null;}}
    static void stop(){stopOwned();VOICE.reset();say("Stopped companion started by this mod.");}
    static void start(){
        if(starting||(process!=null&&process.isAlive())){say("Companion is already starting or running. Stop it before changing models.");return;}
        if(!CFG.voiceEnabled){say("Enable Local companion first.");return;}
        if(CFG.aiBackend==null||!Set.of("none","ollama","omniroute").contains(CFG.aiBackend)){say("Select a supported backend.");return;}
        CompanionExport.export();
        if(!Files.isRegularFile(CompanionExport.directory().resolve("assistant.py")))return;
        starting=true;
        int epoch=generation;
        String backend=CFG.aiBackend,model=Objects.toString(CFG.aiModel,"");boolean voice=CFG.companionVoice;
        Path config=FabricLoader.getInstance().getConfigDir().resolve("smpassistant.json").toAbsolutePath();
        CompletableFuture.runAsync(()->{
            String message;
            try{
                // Do not launch a second process over a manually started companion.
                try(var socket=new java.net.Socket()){
                    socket.connect(new java.net.InetSocketAddress("127.0.0.1",8766),500);
                    message="Port 8766 is already in use. Stop the existing companion before starting here.";
                }catch(java.net.ConnectException absent){
                    List<String> command=new ArrayList<>();
                    boolean windows=System.getProperty("os.name").toLowerCase(Locale.ROOT).contains("win");
                    Path venv=CompanionExport.directory().resolve(windows?".venv/Scripts/python.exe":".venv/bin/python");
                    command.add(Files.isRegularFile(venv)?venv.toAbsolutePath().toString():windows?"py":"python3");
                    command.addAll(List.of("-u",CompanionExport.directory().resolve("assistant.py").toAbsolutePath().toString(),"--config",config.toString(),"--backend",backend,"--model",model));
                    if(!voice)command.add("--text-only");
                    Process launched=new ProcessBuilder(command).directory(CompanionExport.directory().toFile()).redirectErrorStream(true).redirectOutput(CompanionExport.directory().resolve("companion.log").toFile()).start();
                    synchronized(CompanionProcess.class){if(epoch==generation)process=launched;else launched.destroy();}
                    message="Companion launched. Test connection; startup errors appear in config/smpassistant-companion-v4/companion.log.";
                }
            }catch(IOException ex){message="Could not start Python. Install Python or start the exported scripts manually. See VOICE.md.";}
            String reply=message;MC.execute(()->{starting=false;VOICE.reset();say(epoch==generation?reply:"Companion startup cancelled.");});
        });
    }
    static void test(){
        if(CFG.voiceToken.isBlank()){say("Enable Local companion first.");return;}
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:8766/health")).timeout(Duration.ofSeconds(3)).header("Authorization","Bearer "+CFG.voiceToken).GET().build();
        HTTP.sendAsync(req,HttpResponse.BodyHandlers.ofString()).whenComplete((r,e)->MC.execute(()->{
            if(e!=null||r.statusCode()!=200){say("Companion unavailable. Check Python and companion.log.");return;}
            try{var o=JsonParser.parseString(r.body()).getAsJsonObject();say("Companion connected: "+o.get("backend").getAsString()+" / "+o.get("model").getAsString()+". Send a Prompt question to test inference.");}
            catch(Exception ex){say("Unexpected health response. Export and restart the v4 companion.");}
        }));
    }
    static void refreshModels(){
        var req=HttpRequest.newBuilder(URI.create("http://127.0.0.1:11434/api/tags")).timeout(Duration.ofSeconds(3)).GET().build();
        HTTP.sendAsync(req,HttpResponse.BodyHandlers.ofString()).whenComplete((r,e)->MC.execute(()->{
            if(e!=null||r.statusCode()!=200){say("Ollama unavailable. Start Ollama, then refresh models.");return;}
            try{
                var found=new ArrayList<String>();
                for(var m:JsonParser.parseString(r.body()).getAsJsonObject().getAsJsonArray("models"))found.add(m.getAsJsonObject().get("name").getAsString());
                models.clear();models.addAll(found);say("Found "+models.size()+" Ollama models. Next model cycles the list.");
            }catch(Exception ex){say("Unexpected Ollama model list.");}
        }));
    }
    static String nextModel(String current){
        if(models.isEmpty()){say("Refresh models first, or type a cloud tag such as gpt-oss:20b-cloud.");return current;}
        return models.get((models.indexOf(current)+1)%models.size());
    }
}
