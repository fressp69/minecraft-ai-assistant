package dev.smpassistant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class BrewingLayoutTest {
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
