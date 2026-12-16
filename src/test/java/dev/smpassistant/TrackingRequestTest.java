package dev.smpassistant;

import org.junit.jupiter.api.Test;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class TrackingRequestTest {
    private TrackingRequest.Target parse(String text){
        return TrackingRequest.parse(text,
            Set.of("minecraft:villager","minecraft:wolf","minecraft:player","minecraft:tnt")::contains,
            Set.of("minecraft:diamond_ore","minecraft:oak_log","minecraft:tnt","minecraft:glass")::contains,
            Set.of("cherry_grove","plains")::contains,Set.of("ancient_city","village")::contains);
    }
    @Test void villagersNeverBecomeNaturalBlocks(){
        for(String query:new String[]{"find nearest villagers","locate natural block minecraft:villager","highlight villagers in my render distance"}){
            var target=parse(query);
            assertEquals(TrackingRequest.Kind.ENTITY,target.kind(),query);
            assertEquals("minecraft:villager",target.name());
            assertTrue(target.loadedOnly());
        }
    }
    @Test void explicitRenderDistanceNeverRequestsNaturalSearch(){
        for(String query:new String[]{"track diamond ore in my render distance","find diamond ore within view distance only","locate loaded block diamond ore","track loaded block diamond ore","find diamond ore near me"}){
            var target=parse(query);assertEquals(TrackingRequest.Kind.BLOCK,target.kind(),query);assertTrue(target.loadedOnly(),query);
        }
    }
    @Test void unspecifiedBlockScopeRequestsBoth(){
        var target=parse("track diamond ore");assertEquals(TrackingRequest.Kind.BLOCK,target.kind());assertFalse(target.loadedOnly());
    }
    @Test void naturalBlockAlsoIncludesLoadedTracking(){assertFalse(parse("find the nearest natural block diamond ore").loadedOnly());}
    @Test void explicitLoadedGuiCommandPreservesLoadedScope(){assertTrue(parse("locate loaded block diamond ore").loadedOnly());}
    @Test void highlightWithoutScopeAlsoSearchesBoth(){assertFalse(parse("highlight block diamond ore").loadedOnly());}
    @Test void entityAndBlockCollisionRequiresClarification(){
        assertEquals(TrackingRequest.Kind.AMBIGUOUS,parse("find tnt").kind());
        assertEquals(TrackingRequest.Kind.ENTITY,parse("track entity tnt").kind());
        assertEquals(TrackingRequest.Kind.BLOCK,parse("track block tnt").kind());
    }
    @Test void registryTypesCorrectWrongModelLabels(){assertEquals(TrackingRequest.Kind.BLOCK,parse("highlight entity oak log").kind());}
    @Test void politePrefixesPluralEntitiesAndScopes(){
        var target=parse("Ultron, can you please find wolves within my render distance?");
        assertEquals(TrackingRequest.Kind.ENTITY,target.kind());assertEquals("minecraft:wolf",target.name());
    }
    @Test void unknownTargetsNeverReachSeedEngine(){assertEquals(TrackingRequest.Kind.UNKNOWN,parse("locate natural block made up block").kind());}
    @Test void biomeAndStructureClassification(){
        assertEquals(TrackingRequest.Kind.BIOME,parse("find a cherry grove").kind());
        assertEquals(TrackingRequest.Kind.STRUCTURE,parse("locate nearest ancient city").kind());
    }
    @Test void awareIgnoresBanterAndKnowledgeQuestions(){
        for(String text:new String[]{"tell me a joke","Do you think Z4 would quick drop?","show me a funny story","How does an iron farm work?","Hi Ultron"})assertFalse(TrackingRequest.featureIntent(text),text);
        assertTrue(TrackingRequest.featureIntent("can you please enable hazards"));
        assertTrue(TrackingRequest.featureIntent("list allies"));
    }
}
