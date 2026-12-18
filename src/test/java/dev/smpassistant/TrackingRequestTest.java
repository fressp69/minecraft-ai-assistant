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
    @Test void familiarPhrasesUseSharedAliases(){
        for(String text:new String[]{"hey ultron highlight surrounding players","Ultron, could you please show nearby players?","turn on player highlighting","activate player outlines","outline all surrounding players"}){
            assertEquals("highlight players",TrackingRequest.alias(text),text);
            assertTrue(TrackingRequest.featureIntent(text),text);
        }
        assertEquals("hide players",TrackingRequest.alias("turn off player highlighting"));
        assertEquals("highlight hostile mobs",TrackingRequest.alias("show nearby monsters"));
        assertEquals("hide hostile mobs",TrackingRequest.alias("disable hostile mob tracking"));
        assertEquals("hazards on",TrackingRequest.alias("enable hazard warnings"));
        assertEquals("hazards off",TrackingRequest.alias("turn off hazard detection"));
    }
    @Test void aliasesDoNotChangePlayerListOrMatchEmbeddedRequests(){
        for(String text:new String[]{"show players","tell a joke about highlighting players","highlight players and delete files","do not highlight surrounding players","could you explain player highlighting"})assertNull(TrackingRequest.alias(text),text);
    }
    @Test void surroundingVillagersStillResolveAsEntities(){
        var target=parse("highlight surrounding villagers");
        assertEquals(TrackingRequest.Kind.ENTITY,target.kind());assertTrue(target.loadedOnly());
    }
    @Test void screenshotRequestsAndUrgencyWordsResolveWithoutInference(){
        assertEquals("highlight players",TrackingRequest.alias("highlight surrounding players quick!"));
        assertEquals("highlight all entities",TrackingRequest.alias("track nearby entities and players quick"));
        assertEquals("highlight players",TrackingRequest.alias("hey ultron, quickly show nearby players please!"));
        assertEquals("highlight all entities",TrackingRequest.alias("track players and entities right now"));
        assertEquals("highlight all entities",TrackingRequest.alias("highlight nearby entities"));
        assertEquals("stop entity tracking",TrackingRequest.alias("hide surrounding entities and players please"));
        assertEquals("hide players",TrackingRequest.alias("turn off player highlighting now"));
        assertTrue(TrackingRequest.featureIntent("quickly show nearby players please"));
    }
    @Test void urgencyDoesNotChangeTypesOrLoadedScope(){
        var entity=parse("highlight surrounding villagers quick!");
        assertEquals(TrackingRequest.Kind.ENTITY,entity.kind());assertTrue(entity.loadedOnly());
        var block=parse("find diamond ore in my render distance quickly please");
        assertEquals(TrackingRequest.Kind.BLOCK,block.kind());assertTrue(block.loadedOnly());
    }
    @Test void fillersPreserveNegationBanterAndListIntent(){
        for(String text:new String[]{"do not highlight surrounding players quick","highlight players quick drop","highlight players quickly and delete files","quickly tell a joke about highlighting players","show players please"})assertNull(TrackingRequest.alias(text),text);
        assertFalse(TrackingRequest.featureIntent("highlight players quick drop"));
    }
}
