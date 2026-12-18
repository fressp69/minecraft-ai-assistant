package dev.smpassistant;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
class ApproachAlertsTest {
    private final UUID id=UUID.randomUUID();
    private ApproachAlerts.Sample sample(double distance){return new ApproachAlerts.Sample(id,"Test",false,distance,"ahead");}
    @Test void joinBaselineIsQuietAndIncomingEntryAlerts(){
        var detector=new ApproachAlerts();
        assertTrue(detector.update(List.of(sample(30)),0).isEmpty());
        assertTrue(detector.update(List.of(sample(30)),2500).isEmpty());
        detector.update(List.of(sample(90)),3000);
        assertEquals(1,detector.update(List.of(sample(40)),3500).size());
    }
    @Test void cooldownAndClosingDistanceAvoidStandingPlayerSpam(){
        var detector=new ApproachAlerts();detector.update(List.of(),0);
        assertEquals(1,detector.update(List.of(sample(60)),2500).size());
        for(long now=3000;now<=33000;now+=500)assertTrue(detector.update(List.of(sample(now==10000?45:60)),now).isEmpty());
        assertEquals(1,detector.update(List.of(sample(40)),33500).size());
    }
    @Test void briefUnloadRetainsCooldownAndWorldResetClearsIdentity(){
        var detector=new ApproachAlerts();detector.update(List.of(),0);
        detector.update(List.of(sample(40)),2500);
        detector.update(List.of(),9000);
        assertTrue(detector.update(List.of(sample(40)),10000).isEmpty());
        detector.reset();assertTrue(detector.update(List.of(sample(40)),11000).isEmpty());
    }
    @Test void newAlliesAndUnknownsKeepClassificationAndDirection(){
        var detector=new ApproachAlerts();detector.update(List.of(),0);
        var ally=new ApproachAlerts.Sample(UUID.randomUUID(),"Friend",true,20,"behind you");
        var alerts=detector.update(List.of(ally,sample(30)),2500);
        assertEquals(2,alerts.size());assertFalse(alerts.getFirst().ally());
        assertEquals("behind you",alerts.get(1).direction());
    }
    @Test void extraArrivalsWaitForNextBatchRatherThanBeingDropped(){
        var detector=new ApproachAlerts();detector.update(List.of(),0);
        var samples=new ArrayList<ApproachAlerts.Sample>();
        for(int i=0;i<5;i++)samples.add(new ApproachAlerts.Sample(UUID.randomUUID(),"Player"+i,false,20+i,"ahead"));
        assertEquals(3,detector.update(samples,2500).size());
        assertTrue(detector.update(samples,3000).isEmpty());
        assertEquals(2,detector.update(samples,5500).size());
    }
}
