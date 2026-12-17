package dev.smpassistant;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;

class ModePersistenceTest {
    @TempDir Path directory;
    @Test void newAndOldConfigsDefaultToAware()throws Exception{
        Path config=directory.resolve("smpassistant.json");
        assertFalse(Settings.load(config).casual());
        assertEquals("aware",Settings.load(config).interactionMode);
        Files.writeString(config,"{\"hudVisible\":false}");
        var old=Settings.load(config);assertFalse(old.casual());assertFalse(old.hudVisible);
    }
    @Test void selectedModeSurvivesSaveAndRestartWithoutLosingSettings(){
        Path config=directory.resolve("smpassistant.json");
        var settings=Settings.load(config);settings.interactionMode="casual";settings.seeds.put("world","12345");settings.save(config);
        var restarted=Settings.load(config);assertTrue(restarted.casual());assertEquals("12345",restarted.seeds.get("world"));
        restarted.interactionMode="aware";restarted.save(config);
        assertEquals("aware",Settings.load(config).interactionMode);
    }
    @Test void malformedModeDefaultsSafelyToAware()throws Exception{
        Path config=directory.resolve("smpassistant.json");
        Files.writeString(config,"{\"interactionMode\":null}");assertEquals("aware",Settings.load(config).interactionMode);
        Files.writeString(config,"{\"interactionMode\":\"unexpected\"}");assertEquals("aware",Settings.load(config).interactionMode);
    }
    @Test void noticeDefaultsMigrateAndPreferencesSurviveRestart()throws Exception{
        Path config=directory.resolve("smpassistant.json");
        Files.writeString(config,"{\"interactionMode\":\"casual\"}");
        var settings=Settings.load(config);
        assertTrue(settings.playerNotices);assertTrue(settings.allyNotices);
        assertTrue(settings.unknownNotices);assertTrue(settings.playerNoticeSpeech);
        settings.playerNotices=false;settings.allyNotices=false;settings.playerNoticeSpeech=false;settings.save(config);
        var restarted=Settings.load(config);
        assertFalse(restarted.playerNotices);assertFalse(restarted.allyNotices);assertFalse(restarted.playerNoticeSpeech);
        assertTrue(restarted.unknownNotices);assertTrue(restarted.casual());
    }
}
