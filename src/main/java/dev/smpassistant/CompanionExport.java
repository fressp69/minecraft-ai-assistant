package dev.smpassistant;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.io.*;
import java.util.List;

final class CompanionExport {
    private static final List<String> FILES=List.of("assistant.py","router.py","conversation.py","recipes.py","recipes-1.21.11.json","intent-aliases.json","inference.py","vanilla_locator.py","seed_api.py","speaker.py","requirements.txt","VOICE.md","OLLAMA.md","NEMOTRON.md","LOCAL_OLLAMA.md","MODES_AND_TRACKING.md","BREWING_AND_NOTICES.md","SEED_API.md");
    static Path directory(){return FabricLoader.getInstance().getConfigDir().resolve("smpassistant-companion-v11");}
    static void export(){
        Path dir=directory();
        try{
            Files.createDirectories(dir);
            for(String name:FILES){
                try(var in=CompanionExport.class.getResourceAsStream("/smpassistant/companion/"+name)){
                    if(in==null)throw new IOException("Missing bundled resource: "+name);
                    // Never replace a user's edited companion file.
                    if(!Files.exists(dir.resolve(name)))Files.copy(in,dir.resolve(name));
                }
            }
            AssistantClient.say("Companion source exported to config/smpassistant-companion-v11.");
        }catch(IOException ex){AssistantClient.say("Could not export companion files: "+ex.getMessage());}
    }
}
