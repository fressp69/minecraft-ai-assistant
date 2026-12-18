package dev.smpassistant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class BrewingLayoutTest {
    @Test void defaultDockPreservesTheVanillaCenteredOrigin(){
        for(int width:new int[]{320,426,640,960,1280}){
            var dock=BrewingLayout.fit(width,540);
            assertEquals((width-176)/2,dock.standX());
            assertEquals(dock.standX()+184,dock.x());
            assertTrue(dock.x()+dock.width()<=width);
        }
        assertEquals(392,BrewingLayout.fit(960,540).standX());
    }
    @Test void narrowDockTabExpandsWithoutMovingTheStand(){
        var dock=BrewingLayout.fit(320,240);
        assertTrue(dock.narrowDock());assertEquals(28,dock.height());
        assertFalse(dock.contains(dock.standX()+175,dock.y()+10));
        var expanded=dock.expanded(320,240);
        assertFalse(expanded.narrowDock());assertEquals(dock.standX(),expanded.standX());
        assertTrue(expanded.x()>=0);assertTrue(expanded.x()+expanded.width()<=320);
        var restored=dock.restore(.5,.5,320,240);
        assertFalse(restored.narrowDock());assertEquals(dock.standX(),restored.standX());
    }
    @Test void dragClampsAllEdgesAndLeavesStandInPlace(){
        var dock=BrewingLayout.fit(640,360);
        var topLeft=dock.moveTo(-400,-200,640,360);
        assertEquals(0,topLeft.x());assertEquals(0,topLeft.y());assertEquals(dock.standX(),topLeft.standX());
        var bottomRight=dock.moveTo(10000,10000,640,360);
        assertEquals(640-dock.width(),bottomRight.x());assertEquals(360-dock.height(),bottomRight.y());
    }
    @Test void savedLocationSurvivesResizeAndGuiScaleChanges(){
        var moved=BrewingLayout.fit(640,360).moveTo(80,45,640,360);
        var resized=BrewingLayout.fit(320,240).restore(moved.relativeX(640),moved.relativeY(360),320,240);
        assertEquals(Math.round(moved.relativeX(640)*(320-resized.width())),resized.x());
        assertEquals(Math.round(moved.relativeY(360)*(240-resized.height())),resized.y());
        assertTrue(resized.x()+resized.width()<=320);assertTrue(resized.y()+resized.height()<=240);
    }
    @Test void unsetInvalidAndDockedPositionsUseTheDefaultLayout(){
        var dock=BrewingLayout.fit(640,360);
        assertEquals(dock,dock.restore(-1,-1,640,360));
        assertEquals(dock,dock.restore(Double.NaN,.5,640,360));
        assertEquals(dock,dock.restore(.5,Double.POSITIVE_INFINITY,640,360));
    }
}
