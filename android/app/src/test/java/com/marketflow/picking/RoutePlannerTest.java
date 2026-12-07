package com.marketflow.picking;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class RoutePlannerTest {
    private RoutePlanner.Stop stop(String code,double x,double y){
        DataStore.StallGroup group=new DataStore.StallGroup(code);group.items.add(new DataStore.Task(code,code,DataStore.TaskType.PICKUP,"商品","",8000,1));
        return new RoutePlanner.Stop(group,new RoutePlanner.Point(group.floor,x,y));
    }
    @Test public void nearestFirstEvenWhenAnotherOpenPathWouldBeShorter(){
        List<RoutePlanner.Stop> nodes=Arrays.asList(stop("10101",.1,0),stop("10102",0,.11),stop("10103",1,0));
        assertEquals("10101",RoutePlanner.planFrom(nodes,new RoutePlanner.Point(1,0,0),true).get(0).group.code);
    }
    @Test public void movingCursorChangesNearestForBothPreviewAndFinalRoute(){
        List<RoutePlanner.Stop> nodes=Arrays.asList(stop("10101",.1,.2),stop("10166",.9,1.2));
        for(boolean optimize:new boolean[]{false,true}){
            assertEquals("10101",RoutePlanner.planFrom(nodes,new RoutePlanner.Point(1,.1,.3),optimize).get(0).group.code);
            assertEquals("10166",RoutePlanner.planFrom(nodes,new RoutePlanner.Point(1,.95,1.2),optimize).get(0).group.code);
        }
    }
    @Test public void floorsAndCompletedStallsAreExcluded(){
        RoutePlanner.Stop done=stop("10101",.01,.01);done.group.items.get(0).done=true;
        List<RoutePlanner.Stop> nodes=Arrays.asList(done,stop("10102",.2,.2),stop("20101",0,0));
        List<RoutePlanner.Stop> result=RoutePlanner.planFrom(nodes,new RoutePlanner.Point(1,0,0),true);
        assertEquals(1,result.size());assertEquals("10102",result.get(0).group.code);
    }
    @Test public void remainingOrderIsOptimalAfterChoosingNearest(){
        List<RoutePlanner.Stop> nodes=Arrays.asList(stop("10101",.2,.2),stop("10202",.1,.8),stop("10303",.8,.8),stop("10404",.9,.15));
        RoutePlanner.Point start=new RoutePlanner.Point(1,0,0),cursor=start;
        List<RoutePlanner.Stop> result=RoutePlanner.planFrom(nodes,start,true);double cost=0;
        for(RoutePlanner.Stop s:result){cost+=RoutePlanner.distance(cursor,s.point);cursor=s.point;}
        List<RoutePlanner.Stop> remaining=new ArrayList<>(nodes);remaining.remove(result.get(0));
        assertEquals(RoutePlanner.distance(start,result.get(0).point)+brute(result.get(0).point,remaining),cost,.000001);
    }
    @Test public void suffixStallsStayCloseAndIndependent(){
        DataStore.StallGroup base=stop("20328",0,0).group,sub=stop("20328.1",0,0).group;
        double d=RoutePlanner.distance(RoutePlanner.pointFor(base),RoutePlanner.pointFor(sub));assertTrue(d>0&&d<.06);
        assertEquals(2,RoutePlanner.planFrom(Arrays.asList(new RoutePlanner.Stop(base,RoutePlanner.pointFor(base)),new RoutePlanner.Stop(sub,RoutePlanner.pointFor(sub))),new RoutePlanner.Point(2,.5,.5),true).size());
    }
    @Test public void renderedCoordinatesUseSameScaleOnBothAxes(){
        List<RoutePlanner.Stop> nodes=Arrays.asList(stop("10101",.4,1.2),stop("10201",.6,.5));
        assertEquals("10201",RoutePlanner.planFrom(nodes,new RoutePlanner.Point(1,.4,.5),true).get(0).group.code);
        assertEquals(.7,RoutePlanner.distance(new RoutePlanner.Point(1,.4,.5),nodes.get(0).point),.000001);
    }
    @Test public void emptyMapAndCursorOnNodeAreValid(){
        assertTrue(RoutePlanner.planFrom(Collections.emptyList(),new RoutePlanner.Point(1,-.2,2),true).isEmpty());
        RoutePlanner.Stop node=stop("10101",.2,.3);
        assertEquals(node,RoutePlanner.planFrom(Collections.singletonList(node),node.point,true).get(0));
        assertTrue(Double.isInfinite(RoutePlanner.distance(node.point,new RoutePlanner.Point(2,.2,.3))));
    }
    private double brute(RoutePlanner.Point cursor,List<RoutePlanner.Stop> pending){
        if(pending.isEmpty())return 0;double best=Double.MAX_VALUE;
        for(RoutePlanner.Stop stop:pending){List<RoutePlanner.Stop> next=new ArrayList<>(pending);next.remove(stop);best=Math.min(best,RoutePlanner.distance(cursor,stop.point)+brute(stop.point,next));}return best;
    }
}
