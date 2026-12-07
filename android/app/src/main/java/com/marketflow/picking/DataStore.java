package com.marketflow.picking;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.*;

public final class DataStore {
    public enum TaskType { PICKUP, RETURN }
    /** Always keep individual Feishu records here. Aggregate only for presentation. */
    public static final List<Task> TASKS = new ArrayList<>();
    static { seedDemo(); }
    private DataStore() { }
    public static void seedDemo() {
        TASKS.clear();
        sample("p1", "10229", TaskType.PICKUP, "2602 花灰色 2XL", 3200, 1);
        sample("p2", "10229", TaskType.PICKUP, "2602 花灰色 2XL", 3200, 1);
        sample("r1", "10229", TaskType.RETURN, "2602 黑色 2XL", 3200, 1);
        sample("p3", "10333", TaskType.PICKUP, "Q905 卡其色 4XL", 3600, 1);
        sample("r2", "10109", TaskType.RETURN, "607 卡其色 3XL", 2300, 2);
        sample("r3", "1X11", TaskType.RETURN, "609 白色 M", 2300, 1);
        sample("p4", "20328", TaskType.PICKUP, "62816 米色 XL", 18000, 1);
        sample("p5", "20328.1", TaskType.PICKUP, "62816 黑色 XL", 18000, 1);
        sample("r4", "20328.2", TaskType.RETURN, "62816 灰色 L", 18000, 1);
        sample("p6", "20662", TaskType.PICKUP, "Q208 黄色 2XL", 3000, 2);
        sample("p7", "20916", TaskType.PICKUP, "89A01 黑色 L", 18000, 1);
        sample("r5", "20533", TaskType.RETURN, "2367 藏青色 2XL", 11200, 1);
    }
    private static void sample(String id, String code, TaskType type, String product, int cents, int qty) {
        TASKS.add(new Task("demo-" + id, code, type, product, "", cents, qty));
    }
    public static boolean isValidStallCode(String code) {
        try { StallCode.parse(code); return true; } catch (IllegalArgumentException e) { return false; }
    }
    public static boolean isUsableStallCode(String code) {
        if (code == null || code.trim().isEmpty() || code.trim().length() > 80) return false;
        for (int i=0;i<code.length();i++) if (Character.isISOControl(code.charAt(i))) return false;
        return true;
    }
    public static Task addManualReturn(String code, String product, int cents, int quantity) {
        if (!isUsableStallCode(code)) throw new IllegalArgumentException("档口号不能为空且不能超过80个字符");
        Task task = new Task("return-app-" + UUID.randomUUID(), StallCode.parseAny(code).raw,
                TaskType.RETURN, product.trim(), "", cents, quantity);
        task.pendingSync = true;
        TASKS.add(task);
        return task;
    }
    public static List<StallGroup> groupedTasks() {
        Map<String, StallGroup> groups = new TreeMap<>();
        for (Task task : TASKS) {
            StallGroup group = groups.get(task.stallCode);
            if (group == null) { group = new StallGroup(task.stallCode); groups.put(task.stallCode, group); }
            group.items.add(task);
        }
        return new ArrayList<>(groups.values());
    }
    public static StallGroup findGroup(String code) {
        for (StallGroup group : groupedTasks()) if (group.code.equals(code)) return group;
        return null;
    }
    public static Totals totals(List<Task> tasks) {
        long pickup = 0, returns = 0;
        for (Task task : tasks) {
            long amount = (long) task.unitPriceCents * task.quantity;
            if (task.type == TaskType.PICKUP) pickup += amount; else returns += amount;
        }
        return new Totals(pickup, returns);
    }
    public static final class Totals {
        public final long pickupCents, returnCents;
        Totals(long pickup, long returns) { pickupCents = pickup; returnCents = returns; }
        public long payableCents() { return pickupCents - returnCents; }
    }
    public static String formatMoney(long cents) {
        NumberFormat format = NumberFormat.getCurrencyInstance(Locale.CHINA);
        format.setMinimumFractionDigits(cents % 100 == 0 ? 0 : 2);
        format.setMaximumFractionDigits(2);
        return format.format(BigDecimal.valueOf(cents, 2));
    }
    public static String entranceName(int entrance) {
        return new String[]{"北入口", "东入口", "南入口", "西入口"}[Math.max(0, Math.min(3, entrance))];
    }
    public static final class Task {
        public final String id, stallCode, product, specification;
        public final TaskType type;
        public final int unitPriceCents, quantity;
        public boolean done, pendingSync;
        Task(String id, String code, TaskType type, String product, String specification, int cents, int qty) {
            this.id = id; stallCode = StallCode.parseAny(code).raw; this.type = type;
            this.product = product; this.specification = specification; unitPriceCents = cents; quantity = qty;
        }
        public boolean isDraft() { return id.startsWith("return-app-"); }
        public boolean sameContent(Task other) {
            return stallCode.equals(other.stallCode) && product.equals(other.product) && type == other.type
                    && unitPriceCents == other.unitPriceCents && quantity == other.quantity;
        }
    }
    public static final class MergedLine {
        public final List<Task> sources = new ArrayList<>();
        public final String product;
        public final TaskType type;
        MergedLine(Task task) { product = task.product; type = task.type; sources.add(task); }
        public long quantity() { long n = 0; for (Task t : sources) n += t.quantity; return n; }
        public long completedQuantity() { long n = 0; for (Task t : sources) if (t.done) n += t.quantity; return n; }
        public long amountCents() { long n = 0; for (Task t : sources) n += (long) t.quantity * t.unitPriceCents; return n; }
        public boolean allDone() { for (Task t : sources) if (!t.done) return false; return true; }
        public boolean samePrice() { for (Task t : sources) if (t.unitPriceCents != sources.get(0).unitPriceCents) return false; return true; }
        public boolean pendingUpload() { for (Task t : sources) if (t.isDraft()) return true; return false; }
        public void setDone(boolean done) { for (Task t : sources) t.done = done; }
        public String priceLabel() {
            int min = Integer.MAX_VALUE, max = 0;
            for (Task t : sources) { min = Math.min(min, t.unitPriceCents); max = Math.max(max, t.unitPriceCents); }
            return formatMoney(min) + (min == max ? "" : "–" + formatMoney(max)) + " × " + quantity();
        }
    }
    public static final class StallGroup {
        public final String code;
        public final int floor, street, number;
        public final StallCode parsed;
        public final List<Task> items = new ArrayList<>();
        StallGroup(String code) {
            parsed = StallCode.parseAny(code); this.code = parsed.raw;
            floor = parsed.floor; street = parsed.street; number = parsed.number;
        }
        public List<MergedLine> lines() {
            Map<String, MergedLine> lines = new LinkedHashMap<>();
            for (Task t : items) {
                String key = t.type + "\u0000" + t.product;
                MergedLine line = lines.get(key);
                if (line == null) lines.put(key, new MergedLine(t)); else line.sources.add(t);
            }
            return new ArrayList<>(lines.values());
        }
        private long count(TaskType type, boolean pending) {
            long n = 0; for (Task t : items) if (t.type == type && (!pending || !t.done)) n += t.quantity;
            return n;
        }
        public long pendingPickupQuantity() { return count(TaskType.PICKUP, true); }
        public long pendingReturnCount() { return count(TaskType.RETURN, true); }
        public long pendingItemCount() { return pendingPickupQuantity() + pendingReturnCount(); }
        public long totalPickupQuantity() { return count(TaskType.PICKUP, false); }
        public long totalReturnCount() { return count(TaskType.RETURN, false); }
        public boolean allDone() { return pendingItemCount() == 0; }
    }

    public static long pendingQuantityForFloor(int floor) {
        long total=0;
        for (Task task:TASKS) if (!task.done && StallCode.parseAny(task.stallCode).floor==floor) total += task.quantity;
        return total;
    }
}
