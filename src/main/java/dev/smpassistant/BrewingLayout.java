package dev.smpassistant;

/** Keeps the guide outside all vanilla brewing stand slots, including small GUIs. */
record BrewingLayout(int standX,int x,int y,int width,int height){
    static BrewingLayout fit(int screenWidth,int screenHeight){
        int width=Math.min(280,Math.max(80,screenWidth-192));
        int total=176+8+width,start=Math.max(0,(screenWidth-total)/2);
        int height=Math.min(300,screenHeight-12);
        return new BrewingLayout(start,start+184,Math.max(0,(screenHeight-height)/2),width,height);
    }
    boolean contains(double mx,double my){return mx>=x&&mx<x+width&&my>=y&&my<y+height;}
}
