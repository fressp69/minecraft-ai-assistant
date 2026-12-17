package dev.smpassistant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class EntityVisibilityTest {
    @Test void invisiblePlayersCanAlertButNeverHighlight(){
        for(boolean hidden:new boolean[]{false,true}){
            assertTrue(EntityVisibility.allows(EntityVisibility.Use.ALERT,true,true,hidden));
            assertFalse(EntityVisibility.allows(EntityVisibility.Use.HIGHLIGHT,true,true,hidden));
        }
    }
    @Test void visiblePlayersCanAlertAndHighlight(){
        assertTrue(EntityVisibility.allows(EntityVisibility.Use.ALERT,true,false,false));
        assertTrue(EntityVisibility.allows(EntityVisibility.Use.HIGHLIGHT,true,false,false));
    }
    @Test void playerNoticesDoNotIncludeOtherEntitiesAndHiddenMarkersStayBlocked(){
        assertFalse(EntityVisibility.allows(EntityVisibility.Use.ALERT,false,false,false));
        assertFalse(EntityVisibility.allows(EntityVisibility.Use.HIGHLIGHT,true,false,true));
        assertFalse(EntityVisibility.allows(EntityVisibility.Use.HIGHLIGHT,false,true,true));
        assertTrue(EntityVisibility.allows(EntityVisibility.Use.HIGHLIGHT,false,false,false));
    }
}
