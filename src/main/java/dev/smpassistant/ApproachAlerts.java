package dev.smpassistant;

import java.util.*;

/** Loaded-player entry and approach detection, independent of rendering/inference. */
final class ApproachAlerts {
    static final double RADIUS=64,EXIT_RADIUS=80;
    record Sample(UUID id,String name,boolean ally,double distance,String direction){}
    private static final class Seen {
        boolean inside,pending;
        double lastAlertDistance;
        long lastAlert=Long.MIN_VALUE/2,lastSeen;
    }
    private final Map<UUID,Seen> seen=new HashMap<>();
    private long started=-1,lastBatch=Long.MIN_VALUE/2;
    void reset(){seen.clear();started=-1;lastBatch=Long.MIN_VALUE/2;}
    List<Sample> update(List<Sample> samples,long now){
        if(started<0)started=now;
        for(var state:seen.values())if(now-state.lastSeen>5000){state.inside=false;state.pending=false;}
        var pending=new ArrayList<Sample>();
        for(var sample:samples){
            var state=seen.computeIfAbsent(sample.id(),id->new Seen());state.lastSeen=now;
            double distance=sample.distance();
            if(distance>EXIT_RADIUS){state.inside=false;state.pending=false;continue;}
            if(distance>RADIUS){state.pending=false;continue;}
            if(!state.inside){state.inside=true;state.pending=true;}
            if(now-started<2000){state.pending=false;state.lastAlertDistance=distance;continue;}
            boolean closing=state.lastAlertDistance-distance>=12;
            if((state.pending||closing)&&now-state.lastAlert>=30000)pending.add(sample);
        }
        // Brief unloads do not reset a player's cooldown; old identities expire.
        seen.entrySet().removeIf(e->now-e.getValue().lastSeen>120000);
        if(now-lastBatch<3000)return List.of();
        pending.sort(Comparator.comparing(Sample::ally).thenComparingDouble(Sample::distance));
        var alerts=pending.stream().limit(3).toList();
        if(!alerts.isEmpty())lastBatch=now;
        for(var sample:alerts){var state=seen.get(sample.id());state.pending=false;state.lastAlert=now;state.lastAlertDistance=sample.distance();}
        return alerts;
    }
}
