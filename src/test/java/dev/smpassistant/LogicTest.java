package dev.smpassistant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.List;
class LogicTest {
 @Test void ambiguity(){assertEquals(List.of("Z4Dragon","Z4phyr"),Logic.candidates("z4",List.of("Z4phyr","Bob","Z4Dragon")));}
 @Test void exactWins(){assertEquals(List.of("z4"),Logic.candidates("Z4",List.of("z4","Z4phyr")));}
 @Test void noInventedNames(){assertTrue(Logic.candidates("zz",List.of("Bob")).isEmpty());}
 @Test void yaw(){assertEquals("ahead",Logic.direction(0,10,0));assertEquals("to your left",Logic.direction(10,0,0));assertEquals("to your right",Logic.direction(-10,0,0));assertEquals("behind you",Logic.direction(0,-10,0));}
}
