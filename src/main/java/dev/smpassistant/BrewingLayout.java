package dev.smpassistant;

/** Positions only the guide beside the untouched, centered vanilla screen. */
record BrewingLayout(int standX,int x,int y,int width,int height){
    static BrewingLayout fit(int screenWidth,int screenHeight){
        int standX=Math.max(0,(screenWidth-176)/2),x=standX+184;
        int width=Math.min(280,Math.max(1,screenWidth-x-6));
        int height=width<128?28:Math.min(300,screenHeight-12);
        return new BrewingLayout(standX,x,Math.max(0,(screenHeight-height)/2),width,height);
    }
    boolean narrowDock(){return width<128;}
    BrewingLayout expanded(int screenWidth,int screenHeight){
        int width=Math.min(280,screenWidth-12),height=Math.min(300,screenHeight-12);
        return new BrewingLayout(standX,screenWidth-width-6,Math.max(0,(screenHeight-height)/2),width,height);
    }
    BrewingLayout moveTo(double targetX,double targetY,int screenWidth,int screenHeight){
        int x=(int)Math.round(Math.max(0,Math.min(Math.max(0,screenWidth-width),targetX)));
        int y=(int)Math.round(Math.max(0,Math.min(Math.max(0,screenHeight-height),targetY)));
        return new BrewingLayout(standX,x,y,width,height);
    }
    BrewingLayout restore(double relativeX,double relativeY,int screenWidth,int screenHeight){
        if(!Double.isFinite(relativeX)||!Double.isFinite(relativeY)||relativeX<0||relativeY<0)return this;
        var base=narrowDock()?expanded(screenWidth,screenHeight):this;
        return base.moveTo(Math.min(1,relativeX)*Math.max(0,screenWidth-base.width),Math.min(1,relativeY)*Math.max(0,screenHeight-base.height),screenWidth,screenHeight);
    }
    double relativeX(int screenWidth){return x/(double)Math.max(1,screenWidth-width);}
    double relativeY(int screenHeight){return y/(double)Math.max(1,screenHeight-height);}
    boolean contains(double mx,double my){return mx>=x&&mx<x+width&&my>=y&&my<y+height;}
}
