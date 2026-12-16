package dev.smpassistant;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.io.*;
import java.util.List;

final class CompanionExport {
    private static final List<String> FILES=List.of("assistant.py","launch.py","benchmark.py","router.py","conversation.py","vanilla_locator.py","speaker.py","requirements.txt","VOICE.md");
    static void export(){
        Path dir=FabricLoader.getInstance().getConfigDir().resolve("smpassistant-companion-v4");
        try{
            Files.createDirectories(dir);
            for(String name:FILES){
                try(var in=CompanionExport.class.getResourceAsStream("/smpassistant/companion/"+name)){
                    if(in==null)throw new IOException("Missing bundled resource: "+name);
                    // Never replace a user's edited companion file.
                    if(!Files.exists(dir.resolve(name)))Files.copy(in,dir.resolve(name));
                }
            }
            AssistantClient.say("Companion source exported to config/smpassistant-companion-v4.");
        }catch(IOException ex){AssistantClient.say("Could not export companion files: "+ex.getMessage());}
    }
}
