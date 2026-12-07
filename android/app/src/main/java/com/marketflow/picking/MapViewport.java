package com.marketflow.picking;

/** Uniform world-to-screen transform; panning and zooming never mutate world coordinates. */
final class MapViewport {
    double scale=1,tx=0,ty=0;
    void reset(){scale=1;tx=0;ty=0;}
    double screenX(double world){return world*scale+tx;}
    double screenY(double world){return world*scale+ty;}
    double worldX(double screen){return (screen-tx)/scale;}
    double worldY(double screen){return (screen-ty)/scale;}
    void pan(double dx,double dy){if(Double.isNaN(dx)||Double.isNaN(dy)||Double.isInfinite(dx)||Double.isInfinite(dy))return;tx+=dx;ty+=dy;}
    void zoom(double factor,double focusX,double focusY){
        if(Double.isNaN(factor)||Double.isInfinite(factor)||factor<=0)return;
        double next=Math.max(.6,Math.min(4,scale*factor)),ratio=next/scale;
        tx=focusX-(focusX-tx)*ratio;ty=focusY-(focusY-ty)*ratio;scale=next;
    }
}
