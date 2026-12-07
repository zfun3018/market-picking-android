package com.marketflow.picking;

import java.util.*;
import org.junit.*;
import static org.junit.Assert.*;

public class FloorTasksTest {
    private List<DataStore.Task> previous;
    @Before public void isolate() { previous=new ArrayList<>(DataStore.TASKS); DataStore.TASKS.clear(); }
    @After public void restore() { DataStore.TASKS.clear(); DataStore.TASKS.addAll(previous); }
    private DataStore.Task add(String id,String stall,DataStore.TaskType type,int qty) {
        DataStore.Task task=new DataStore.Task(id,stall,type,"同款 灰色 XL","",8000,qty);
        DataStore.TASKS.add(task); return task;
    }
    @Test public void recognizedFloorsKeepTheirRulesAndSuffixIdentities() {
        for(String code:new String[]{"10101","1X01","1XM11","1D02","1B03","1N04"}) assertEquals(1,StallCode.parseAny(code).floor);
        for(String code:new String[]{"21032","20328.1","20328.2","2x01"}) assertEquals(2,StallCode.parseAny(code).floor);
        assertEquals("20328-1",StallCode.parseAny("20328.1").display());
        assertEquals("2X01",StallCode.parseAny("2x01").raw);
    }
    @Test public void unrecognizedIdentifiersKeepExactTextInOtherInsteadOfClaimingThirdFloor() {
        for(String code:new String[]{"A-17","30328","临时档口","abc.1","1号店","99999","20000"}) {
            StallCode parsed=StallCode.parseAny(" "+code+" ");
            assertEquals(3,parsed.floor); assertEquals(code,parsed.raw); assertEquals(code,parsed.display()); assertEquals("其他",parsed.location());
        }
    }
    @Test public void invalidEmptyAndControlCharacterIdentifiersRemainRejected() {
        for(String code:new String[]{null,"","   ","A\n17","A\u000017", "\tABC",String.join("",Collections.nCopies(81,"a"))}) {
            assertFalse(DataStore.isUsableStallCode(code));
            try { StallCode.parseAny(code); fail("accepted invalid code"); } catch(IllegalArgumentException expected) { }
        }
    }
    @Test public void unknownCodesAndManualReturnsStaySeparateAndCountOnOther() {
        add("a","abc.1",DataStore.TaskType.PICKUP,3);
        add("b","abc-1",DataStore.TaskType.PICKUP,2);
        DataStore.Task manual=DataStore.addManualReturn("临时档口","退货",300,4);
        assertEquals(3,DataStore.groupedTasks().size()); assertEquals(9,DataStore.pendingQuantityForFloor(3));
        assertEquals("临时档口",manual.stallCode); assertTrue(manual.isDraft()); assertTrue(manual.pendingSync);
    }
    @Test public void badgesSumPendingPickupAndReturnQuantitiesAcrossAllStalls() {
        add("a","10101",DataStore.TaskType.PICKUP,3);
        add("b","10201",DataStore.TaskType.RETURN,4);
        add("c","20101",DataStore.TaskType.PICKUP,8);
        add("d","A17",DataStore.TaskType.RETURN,6);
        add("e","A18",DataStore.TaskType.PICKUP,100).done=true;
        assertEquals(7,DataStore.pendingQuantityForFloor(1)); assertEquals(8,DataStore.pendingQuantityForFloor(2)); assertEquals(6,DataStore.pendingQuantityForFloor(3));
    }
    @Test public void mergedPartlyCompletedRowsCountOnlyUnfinishedSourcesAndUndoRestoresCount() {
        add("a","A17",DataStore.TaskType.PICKUP,2).done=true;
        add("b","A17",DataStore.TaskType.PICKUP,5);
        add("c","A17",DataStore.TaskType.RETURN,3);
        DataStore.StallGroup group=DataStore.findGroup("A17"); DataStore.MergedLine pickup=group.lines().get(0);
        assertEquals(7,pickup.quantity()); assertEquals(2,pickup.completedQuantity()); assertEquals(8,DataStore.pendingQuantityForFloor(3));
        pickup.setDone(true); assertEquals(3,DataStore.pendingQuantityForFloor(3));
        for(DataStore.MergedLine line:group.lines())line.setDone(true); assertEquals(0,DataStore.pendingQuantityForFloor(3));
        pickup.setDone(false); assertEquals(7,DataStore.pendingQuantityForFloor(3));
    }
    @Test public void totalsDoNotOverflowIntWhenManyLargeQuantityRecordsExist() {
        for(int i=0;i<2200;i++)add("r"+i,"A17",DataStore.TaskType.PICKUP,1000000);
        assertEquals(2200000000L,DataStore.pendingQuantityForFloor(3));
    }
    @Test public void otherPointsAreStableBoundedAndRoutesNeverMixWithKnownFloors() {
        // This identifier has Java's Integer.MIN_VALUE hash; absolute value would still be negative.
        add("a","polygenelubricants",DataStore.TaskType.PICKUP,1);
        add("b","10101",DataStore.TaskType.PICKUP,1);
        List<RoutePlanner.Stop> stops=new ArrayList<>();
        for(DataStore.StallGroup group:DataStore.groupedTasks()) {
            RoutePlanner.Point point=RoutePlanner.pointFor(group); stops.add(new RoutePlanner.Stop(group,point));
            assertTrue(Double.isFinite(point.x)); assertTrue(point.x>=0&&point.x<=1); assertTrue(point.y>=0&&point.y<=1);
            assertEquals(point.x,RoutePlanner.pointFor(group).x,0);
        }
        List<RoutePlanner.Stop> route=RoutePlanner.planFrom(stops,new RoutePlanner.Point(3,.5,.5),true);
        assertEquals(1,route.size()); assertEquals("polygenelubricants",route.get(0).group.code);
    }
}
