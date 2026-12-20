package com.hunar.agent.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Detects green, available seat outlines within a verified bus deck's screen bounds. */
public final class SeatMapVision {
    private SeatMapVision() {}

    public static final class Seat {
        public final int x1,y1,x2,y2;
        Seat(int x1,int y1,int x2,int y2){this.x1=x1;this.y1=y1;this.x2=x2;this.y2=y2;}
        public int cx(){ return (x1+x2)/2; }
        public int cy(){ return (y1+y2)/2; }
    }

    public static List<Seat> availableSleeperSeats(int[] pixels,int width,int height,int left,int top,int right,int bottom) {
        return sleeperSeats(pixels,width,height,left,top,right,bottom,false);
    }

    public static List<Seat> selectedSleeperSeats(int[] pixels,int width,int height,int left,int top,int right,int bottom) {
        return sleeperSeats(pixels,width,height,left,top,right,bottom,true);
    }

    private static List<Seat> sleeperSeats(int[] pixels,int width,int height,int left,int top,int right,int bottom,boolean selected) {
        List<Seat> seats = new ArrayList<>();
        if (pixels == null || (long)width*height != pixels.length) return seats;
        left=Math.max(0,left);top=Math.max(0,top);right=Math.min(width,right);bottom=Math.min(height,bottom);
        if(right<=left || bottom<=top) return seats;
        int deckWidth=right-left;
        int stride=Math.max(1,width/620);
        int cols=(right-left)/stride,rows=(bottom-top)/stride;
        if(cols<2 || rows<2) return seats;
        boolean[] mask=new boolean[cols*rows];
        int[] queue=new int[mask.length];
        for(int y=0;y<rows;y++) for(int x=0;x<cols;x++) {
            int color=pixels[(top+y*stride)*width+left+x*stride];
            int red=(color>>16)&255,green=(color>>8)&255,blue=color&255;
            mask[y*cols+x]=green>=85 && green-red>=42 && green-blue>=24 && green>=red*1.35;
        }
        for(int i=0;i<mask.length;i++) {
            if(!mask[i]) continue;
            int head=0,tail=1;queue[0]=i;mask[i]=false;
            int minX=i%cols,maxX=minX,minY=i/cols,maxY=minY;
            while(head<tail){
                int at=queue[head++], x=at%cols,y=at/cols;
                minX=Math.min(minX,x); maxX=Math.max(maxX,x); minY=Math.min(minY,y); maxY=Math.max(maxY,y);
                for(int dy=-1;dy<=1;dy++)for(int dx=-1;dx<=1;dx++){
                    int nx=x+dx,ny=y+dy;
                    if(nx<0||nx>=cols||ny<0||ny>=rows) continue;
                    int next=ny*cols+nx;
                    if(mask[next]){mask[next]=false;queue[tail++]=next;}
                }
            }
            int w=(maxX-minX+1)*stride,h=(maxY-minY+1)*stride;
            double density=tail/(double)((maxX-minX+1)*(maxY-minY+1));
            if(w<deckWidth*.07||w>deckWidth*.32||h<w*1.55||h>w*3.5)continue;
            if(selected?density<.55:(density<.025||density>.40))continue;
            // A clipped contour or a tiny green badge is not a complete seat outline.
            if(minX<=1||minY<=1||maxX>=cols-2||maxY>=rows-2)continue;
            seats.add(new Seat(left+minX*stride,top+minY*stride,left+(maxX+1)*stride,top+(maxY+1)*stride));
        }
        seats.sort(Comparator.comparingInt((Seat s)->s.y1).thenComparingInt(s->s.x1));
        return seats;
    }
}
