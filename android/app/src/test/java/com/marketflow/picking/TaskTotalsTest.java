package com.marketflow.picking;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class TaskTotalsTest {
    @Test
    public void bothTypesUseUnitCostAndCompletedAmountsRemain() {
        DataStore.Task pickup = new DataStore.Task(
                "p", "20533", DataStore.TaskType.PICKUP, "布料", "", 1299, 3);
        pickup.done = true;
        DataStore.Task refund = new DataStore.Task(
                "r", "20533", DataStore.TaskType.RETURN, "短袖", "", 2001, 2);

        DataStore.Totals totals = DataStore.totals(Arrays.asList(pickup, refund));
        assertEquals(3897L, totals.pickupCents);
        assertEquals(4002L, totals.returnCents);
        assertEquals(-105L, totals.payableCents());
    }

    @Test
    public void preservesNegativeBalanceWhenRefundExceedsPickups() {
        DataStore.Task refund = new DataStore.Task(
                "r", "20533", DataStore.TaskType.RETURN, "短袖", "", 101, 2);
        assertEquals(-202L, DataStore.totals(Collections.singletonList(refund)).payableCents());
    }

    @Test public void mergesQuantityWithoutDiscardingDifferentPricesOrSourceCompletion() {
        DataStore.Task first = new DataStore.Task("rec1", "20328.1", DataStore.TaskType.PICKUP, "同款灰色XL", "", 3200, 1);
        first.done = true;
        DataStore.StallGroup group = new DataStore.StallGroup("20328.1");
        group.items.addAll(Arrays.asList(first,
                new DataStore.Task("rec2", "20328.1", DataStore.TaskType.PICKUP, "同款灰色XL", "", 3000, 2),
                new DataStore.Task("rec3", "20328.1", DataStore.TaskType.RETURN, "同款灰色XL", "", 3200, 1)));
        assertEquals(2, group.lines().size());
        DataStore.MergedLine line = group.lines().get(0);
        assertEquals(3, line.quantity());
        assertEquals(9200, line.amountCents());
        org.junit.Assert.assertFalse(line.allDone());
        assertEquals(1, line.completedQuantity());
        org.junit.Assert.assertFalse(line.samePrice());
        line.setDone(true);
        org.junit.Assert.assertTrue(group.items.get(1).done);
        org.junit.Assert.assertFalse(group.items.get(2).done);
        assertEquals(6000, DataStore.totals(group.items).payableCents());
    }

    @Test public void baseAndSuffixStallsNeverMerge() {
        DataStore.TASKS.clear();
        DataStore.TASKS.addAll(Arrays.asList(
                new DataStore.Task("a", "20328", DataStore.TaskType.RETURN, "商品", "", 8000, 2),
                new DataStore.Task("b", "20328.1", DataStore.TaskType.RETURN, "商品", "", 8000, 1),
                new DataStore.Task("c", "20328.2", DataStore.TaskType.PICKUP, "商品", "", 8000, 1)));
        assertEquals(3, DataStore.groupedTasks().size());
        assertEquals(-16000, DataStore.totals(DataStore.groupedTasks().get(0).items).payableCents());
    }
}
