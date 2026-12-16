package dev.smpassistant;
import net.minecraft.util.math.BlockPos;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
class HazardTest {
 @Test void separatedPointsAreNotOneCluster(){assertTrue(ScanEngine.cluster(List.of(new BlockPos(0,0,0),new BlockPos(0,20,0)),5,2).isEmpty());}
 @Test void repeatedNearbyObjectsCluster(){assertEquals(1,ScanEngine.cluster(Collections.nCopies(12,new BlockPos(-1,70,2)),5,12).size());}
 @Test void boundary(){assertEquals(1,ScanEngine.cluster(List.of(new BlockPos(-1,0,0),new BlockPos(0,0,0)),5,2).size());}
}
