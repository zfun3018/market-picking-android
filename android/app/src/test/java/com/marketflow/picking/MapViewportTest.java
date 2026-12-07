package com.marketflow.picking;
import org.junit.Test;
import static org.junit.Assert.*;
public class MapViewportTest {
    @Test public void inverseTransformFollowsPanAndZoom(){MapViewport v=new MapViewport();v.pan(130,-90);v.zoom(2.4,240,380);assertEquals(123,v.worldX(v.screenX(123)),.00001);assertEquals(567,v.worldY(v.screenY(567)),.00001);}
    @Test public void pinchKeepsWorldPointUnderFocus(){MapViewport v=new MapViewport();v.pan(-50,100);double x=v.worldX(200),y=v.worldY(300);v.zoom(2,200,300);assertEquals(200,v.screenX(x),.00001);assertEquals(300,v.screenY(y),.00001);}
    @Test public void zoomBoundsAndReset(){MapViewport v=new MapViewport();v.zoom(100,120,240);assertEquals(4,v.scale,0);v.zoom(.00001,120,240);assertEquals(.6,v.scale,0);v.reset();assertEquals(1,v.scale,0);assertEquals(0,v.tx,0);assertEquals(0,v.ty,0);}
    @Test public void panningPreservesDistancesAndWorldCursor(){MapViewport v=new MapViewport();v.zoom(2,100,100);double before=Math.hypot(v.screenX(200)-v.screenX(60),v.screenY(350)-v.screenY(90));v.pan(500,-300);assertEquals(before,Math.hypot(v.screenX(200)-v.screenX(60),v.screenY(350)-v.screenY(90)),.00001);assertEquals(90,v.worldY(v.screenY(90)),.00001);}
}
