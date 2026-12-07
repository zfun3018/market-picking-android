package com.marketflow.picking;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class StallCodeTest {
    @Test
    public void parsesFloorStreetAndStallNumber() {
        DataStore.StallGroup group = new DataStore.StallGroup("20533");
        assertEquals(2, group.floor);
        assertEquals(5, group.street);
        assertEquals(33, group.number);
    }

    @Test
    public void manualReturnIsAddedToTheMatchingStallGroup() {
        DataStore.addManualReturn("20999", "测试退货", 8800, 1);
        boolean found = DataStore.groupedTasks().stream()
                .anyMatch(group -> group.code.equals("20999")
                        && group.items.stream().anyMatch(task -> task.product.equals("测试退货")));
        assertTrue(found);
    }
}
