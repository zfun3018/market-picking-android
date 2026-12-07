package com.marketflow.picking;

import java.util.*;

/** Merge by source record ID, not displayed product text. Never duplicate acknowledged drafts. */
final class SnapshotMerger {
    static List<DataStore.Task> merge(List<DataStore.Task> remote, List<DataStore.Task> local,
                                      Map<String, DataStore.Task> receipts) {
        Map<String, DataStore.Task> old = new LinkedHashMap<>(), result = new LinkedHashMap<>();
        for (DataStore.Task task : local) old.put(task.id, task);
        for (DataStore.Task task : remote) {
            if (task.isDraft()) continue;
            DataStore.Task previous = old.get(task.id);
            if (previous != null && previous.sameContent(task)) task.done = previous.done;
            result.put(task.id, task);
        }
        for (DataStore.Task draft : local) if (draft.isDraft()) {
            DataStore.Task receipt = receipts.get(draft.id.substring("return-app-".length()));
            if (receipt == null) result.put(draft.id, draft);
            else {
                DataStore.Task row = result.get(receipt.id);
                if (row == null) { row = receipt; result.put(row.id, row); }
                row.done = draft.done;
            }
        }
        return new ArrayList<>(result.values());
    }
}
