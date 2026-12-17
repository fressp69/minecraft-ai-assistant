package dev.smpassistant;

/** Passive player notices and visible markers deliberately have different rules. */
final class EntityVisibility {
    enum Use { ALERT, HIGHLIGHT }
    static boolean allows(Use use,boolean player,boolean invisible,boolean invisibleToViewer){
        if(use==Use.ALERT)return player;
        // Even team-visible translucent players must never get invisibility markers.
        return !invisibleToViewer&&(!player||!invisible);
    }
}
