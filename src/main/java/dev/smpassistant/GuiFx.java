package dev.smpassistant;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.sound.SoundEvents;
import net.minecraft.sound.SoundEvent;
import static dev.smpassistant.AssistantClient.*;

final class GuiFx {
    static final int INK=0xfff2eef8,MUTED=0xffa79fb8,DIM=0xff6e6680,GOLD=0xffffc857,EDGE=0xff2b2638,GREEN=0xff3fd07a,RED=0xffe0465a,BLUE=0xff3fa7e0;
    static float clamp(float a){return Math.max(0,Math.min(1,a));}
    static int alpha(int c,float a){return (Math.round((c>>>24)*clamp(a))<<24)|(c&0xffffff);}
    static int mix(int a,int b,float t){
        t=clamp(t);int out=0;
        for(int s=0;s<=24;s+=8)out|=Math.round(((a>>>s)&255)*(1-t)+((b>>>s)&255)*t)<<s;
        return out;
    }
    static void rect(DrawContext c,int x,int y,int w,int h,int col,float a){if(a>.004f)c.fill(x,y,x+w,y+h,alpha(col,a));}
    static void border(DrawContext c,int x,int y,int w,int h,int col,float a){if(a>.004f)c.drawStrokedRectangle(x,y,w,h,alpha(col,a));}
    static void gradient(DrawContext c,int x,int y,int w,int h,int top,int bottom,float a){if(a>.004f)c.fillGradient(x,y,x+w,y+h,alpha(top,a),alpha(bottom,a));}
    static void text(DrawContext c,String text,int x,int y,int w,int color,float a,boolean center){
        if(a<.04f||w<=0)return;
        String s=MC.textRenderer.trimToWidth(text==null?"":text,w);
        if(center)x+=(w-MC.textRenderer.getWidth(s))/2;
        c.drawTextWithShadow(MC.textRenderer,s,x,y,alpha(color,a));
    }
    static void sound(SoundEvent event,float pitch,float volume){
        if(CFG.guiSound)MC.getSoundManager().play(PositionedSoundInstance.ui(event,pitch,volume));
    }
    static void open(){sound(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(),.92f,.27f);}
    static void close(){sound(SoundEvents.BLOCK_NOTE_BLOCK_BASS.value(),.78f,.30f);}
    static void click(){sound(SoundEvents.UI_BUTTON_CLICK.value(),1.18f,.35f);}
    static void tab(){sound(SoundEvents.ITEM_BOOK_PAGE_TURN,1.18f,.32f);}
    static void hover(){if(CFG.hoverSound)sound(SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(),1.7f,.12f);}
    static void toggle(boolean on){sound(SoundEvents.BLOCK_NOTE_BLOCK_BIT.value(),on?1.45f:.75f,.34f);}
    static void type(int i){if(CFG.typeSound)sound(SoundEvents.BLOCK_NOTE_BLOCK_HAT.value(),1.5f+(i%3)*.12f,.10f);}
    static void fade(){if(CFG.typeSound)sound(SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value(),.68f,.18f);}
    static void playerNotice(boolean ally){
        if(!CFG.playerNoticeSound)return;
        // Notification audio is independent of menu sounds and companion speech.
        var event=ally?SoundEvents.BLOCK_NOTE_BLOCK_CHIME.value():SoundEvents.BLOCK_NOTE_BLOCK_BELL.value();
        MC.getSoundManager().play(PositionedSoundInstance.ui(event,ally?1.25f:.72f,ally?.28f:.40f));
    }
}
