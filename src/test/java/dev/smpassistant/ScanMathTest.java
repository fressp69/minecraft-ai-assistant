package dev.smpassistant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class ScanMathTest {
 @Test void bounds(){assertEquals(0,ScanEngine.lowerBound(-1,-1,-1,-16,-16,-16));assertEquals(3,ScanEngine.lowerBound(16,16,16,0,0,0));assertEquals(256,ScanEngine.lowerBound(-16,0,0,0,0,0));}
}
