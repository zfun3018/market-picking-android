package com.marketflow.picking;

import java.util.*;

/** An independent scatter graph per floor. Distance means relative spatial proximity. */
public final class RoutePlanner {
    private static final double[] STREETS = {0, .10, .18, .26, .34, .42, .54, .64, .74, .84, .92};
    private RoutePlanner() { }
    public static double streetY(int street) { return STREETS[Math.max(1, Math.min(10, street))]; }
    public static Point pointFor(DataStore.StallGroup group) {
        StallCode code = group.parsed;
        double x, y;
        if (code.floor == 3) {
            long hash=code.raw.hashCode() & 0xffffffffL;
            x=.18+(hash%700)/1000.0; y=.18+((hash/1000)%600)/1000.0;
            return new Point(3,Math.max(.08,Math.min(.92,x)),Math.max(.14,Math.min(.86,y)));
        }
        switch (code.area) {
            case "X": case "XM": x = "XM".equals(code.area) ? .08 : .14; y = .08 + (code.number - 1) / 21.0 * .84; break;
            case "D": x = .90; y = .08 + (code.number - 1) / 34.0 * .84; break;
            case "B": x = .12 + (code.number - 1) / 34.0 * .76; y = .035; break;
            case "N": x = .12 + (code.number - 1) / 34.0 * .76; y = .965; break;
            default:
                int max = code.street == 9 ? (code.number % 2 == 0 ? 42 : 35) : code.street == 10 ? 32 : 67;
                x = .14 + Math.min(1, (code.number - 1.0) / (max - 1)) * .72;
                y = streetY(code.street);
        }
        if (!code.suffix.isEmpty()) {
            double angle = (code.suffix.hashCode() % 37) * 2.39996;
            x += Math.cos(angle) * .035; y += Math.sin(angle) * .025;
        }
        return new Point(code.floor, Math.max(.06, Math.min(.94, x)), Math.max(.035, Math.min(.965, y)));
    }
    public static double distance(Point a, Point b) {
        return a.floor == b.floor ? Math.hypot(a.x - b.x, a.y - b.y) : Double.POSITIVE_INFINITY;
    }
    /** First stop is ALWAYS closest to the actual draggable cursor. Coordinates share one pixel scale. */
    public static List<Stop> planFrom(List<Stop> candidates, Point start, boolean optimize) {
        List<Stop> stops = new ArrayList<>();
        for (Stop stop:candidates) if (stop.point.floor==start.floor&&!stop.group.allDone()) stops.add(stop);
        if(stops.isEmpty())return stops;
        int nearest=0;
        for(int i=1;i<stops.size();i++)if(distance(start,stops.get(i).point)<distance(start,stops.get(nearest).point))nearest=i;
        Stop first=stops.remove(nearest);List<Stop> result=new ArrayList<>();result.add(first);
        result.addAll(planTail(stops,first.point,optimize));return result;
    }
    private static List<Stop> planTail(List<Stop> stops, Point start, boolean optimize) {
        int n = stops.size();
        if (n == 0) return stops;
        double[][] costs = new double[n][n]; double[] initial = new double[n];
        for (int i = 0; i < n; i++) {
            initial[i] = distance(start, stops.get(i).point);
            for (int j = 0; j < n; j++) costs[i][j] = distance(stops.get(i).point, stops.get(j).point);
        }
        if (!optimize || n > 15) return heuristic(stops, initial, costs, optimize);
        int size = 1 << n;
        double[] dp = new double[size * n]; Arrays.fill(dp, Double.POSITIVE_INFINITY);
        byte[] previous = new byte[size * n]; Arrays.fill(previous, (byte) -1);
        for (int i = 0; i < n; i++) dp[(1 << i) * n + i] = initial[i];
        for (int mask = 1; mask < size; mask++) {
            for (int i = 0; i < n; i++) {
                if ((mask & (1 << i)) == 0) continue;
                double cost = dp[mask * n + i];
                for (int j = 0; j < n; j++) {
                    if ((mask & (1 << j)) != 0) continue;
                    int next = (mask | (1 << j)) * n + j;
                    if (cost + costs[i][j] < dp[next]) { dp[next] = cost + costs[i][j]; previous[next] = (byte) i; }
                }
            }
        }
        int mask = size - 1, last = 0;
        for (int i = 1; i < n; i++) if (dp[mask * n + i] < dp[mask * n + last]) last = i;
        List<Stop> result = new ArrayList<>();
        while (last >= 0) {
            result.add(stops.get(last)); int prior = previous[mask * n + last]; mask ^= 1 << last; last = prior;
        }
        Collections.reverse(result); return result;
    }
    private static List<Stop> heuristic(List<Stop> stops, double[] initial, double[][] cost, boolean improve) {
        List<Integer> order = new ArrayList<>(); boolean[] used = new boolean[stops.size()]; int cursor = -1;
        while (order.size() < stops.size()) {
            int best = -1; double distance = Double.MAX_VALUE;
            for (int j = 0; j < used.length; j++) if (!used[j]) {
                double candidate = cursor < 0 ? initial[j] : cost[cursor][j];
                if (candidate < distance) { distance = candidate; best = j; }
            }
            used[best] = true; order.add(best); cursor = best;
        }
        for (int pass = 0; pass < (improve?10:0); pass++) {
            boolean changed = false;
            for (int i = 0; i < order.size() - 1; i++) for (int j = i + 1; j < order.size(); j++) {
                int a = order.get(i), b = order.get(j);
                double old = i == 0 ? initial[a] : cost[order.get(i - 1)][a];
                double next = i == 0 ? initial[b] : cost[order.get(i - 1)][b];
                if (j + 1 < order.size()) { old += cost[b][order.get(j + 1)]; next += cost[a][order.get(j + 1)]; }
                if (next + .000001 < old) { Collections.reverse(order.subList(i, j + 1)); changed = true; }
            }
            if (!changed) break;
        }
        List<Stop> result = new ArrayList<>(); for (int i : order) result.add(stops.get(i)); return result;
    }
    public static final class Stop {
        public final DataStore.StallGroup group; public final Point point;
        Stop(DataStore.StallGroup group, Point point) { this.group = group; this.point = point; }
        public Point point() { return point; }
    }
    public static final class Point {
        public final int floor; public final double x, y;
        public Point(int floor, double x, double y) { this.floor = floor; this.x = x; this.y = y; }
    }
}
