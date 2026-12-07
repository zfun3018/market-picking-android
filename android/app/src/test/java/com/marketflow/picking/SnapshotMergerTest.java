package com.marketflow.picking;
import org.junit.Test;
import java.util.*;
import static org.junit.Assert.*;
public class SnapshotMergerTest {
    private DataStore.Task task(String id, int qty) { return new DataStore.Task(id, "20328.1", DataStore.TaskType.RETURN, "商品灰XL", "", 8000, qty); }
    @Test public void repeatedPullKeepsCompletionOnlyWhenContentMatches() {
        DataStore.Task local = task("recA", 1); local.done = true;
        assertTrue(SnapshotMerger.merge(Arrays.asList(task("recA", 1)), Arrays.asList(local), Collections.emptyMap()).get(0).done);
        assertFalse(SnapshotMerger.merge(Arrays.asList(task("recA", 2)), Arrays.asList(local), Collections.emptyMap()).get(0).done);
    }
    @Test public void receiptsReplaceDraftEvenIfRecordAlreadyAppearedInPull() {
        DataStore.Task draft = task("return-app-uuid", 2); draft.done = true;
        List<DataStore.Task> merged = SnapshotMerger.merge(Arrays.asList(task("recNew", 2)), Arrays.asList(draft), Collections.singletonMap("uuid", task("recNew", 2)));
        assertEquals(1, merged.size()); assertEquals("recNew", merged.get(0).id); assertTrue(merged.get(0).done);
    }
    @Test public void emptyViewRemovesRemoteRowsButKeepsUnsubmittedReturns() {
        List<DataStore.Task> merged = SnapshotMerger.merge(Collections.emptyList(), Arrays.asList(task("recA", 1), task("return-app-uuid", 2)), Collections.emptyMap());
        assertEquals(1, merged.size()); assertTrue(merged.get(0).isDraft());
    }
    @Test public void failedPullStillAppliesWriteReceiptWithoutKeepingDuplicateDraft() {
        DataStore.Task draft = task("return-app-uuid", 2);
        List<DataStore.Task> old = Arrays.asList(task("recA", 1), draft);
        List<DataStore.Task> merged = SnapshotMerger.merge(old, old, Collections.singletonMap("uuid", task("recNew", 2)));
        assertEquals(2, merged.size());
        assertFalse(merged.get(1).isDraft());
    }
}
