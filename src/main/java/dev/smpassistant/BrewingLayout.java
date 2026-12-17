package dev.smpassistant;

/** Keeps the guide outside all vanilla brewing stand slots, including small GUIs. */
record BrewingLayout(int standX,int x,int y,int width,int height){
    static BrewingLayout fit(int screenWidth,int screenHeight){
        int width=Math.min(280,Math.max(80,screenWidth-192));
        int total=176+8+width,start=Math.max(0,(screenWidth-total)/2);
        int height=Math.min(300,screenHeight-12);
        return new BrewingLayout(start,start+184,Math.max(0,(screenHeight-height)/2),width,height);
    }
    BrewingLayout moveTo(double targetX,double targetY,int screenWidth,int screenHeight){
        int x=(int)Math.round(Math.max(0,Math.min(Math.max(0,screenWidth-width),targetX)));
        int y=(int)Math.round(Math.max(0,Math.min(Math.max(0,screenHeight-height),targetY)));
        return new BrewingLayout(standX,x,y,width,height);
    }
    BrewingLayout restore(double relativeX,double relativeY,int screenWidth,int screenHeight){
        if(!Double.isFinite(relativeX)||!Double.isFinite(relativeY)||relativeX<0||relativeY<0)return this;
        return moveTo(Math.min(1,relativeX)*Math.max(0,screenWidth-width),Math.min(1,relativeY)*Math.max(0,screenHeight-height),screenWidth,screenHeight);
    }
    double relativeX(int screenWidth){return x/(double)Math.max(1,screenWidth-width);}
    double relativeY(int screenHeight){return y/(double)Math.max(1,screenHeight-height);}
    boolean contains(double mx,double my){return mx>=x&&mx<x+width&&my>=y&&my<y+height;}
}
