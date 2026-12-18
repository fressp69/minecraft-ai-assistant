package dev.smpassistant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class SeedLocatorTest {
    @Test void trialChamberSingularPluralAndRegistryIdAreEquivalent(){
        for(String query:new String[]{"trial chamber","trial chambers","minecraft:trial_chambers","TRIAL CHAMBER"}){
            assertEquals("trial chambers",SeedLocator.normalize(query));assertTrue(SeedLocator.recognizes(query));
        }
    }
    @Test void commonStructureAliasesAreRecognized(){
        for(String query:new String[]{"minecraft:ancient_city","witch hut","jungle pyramid","monument","mansion"})assertTrue(SeedLocator.recognizes(query),query);
        assertFalse(SeedLocator.recognizes("made up feature"));
    }
}
