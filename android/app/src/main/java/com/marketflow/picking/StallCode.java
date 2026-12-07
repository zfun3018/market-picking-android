package com.marketflow.picking;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Text identifiers: suffixes and XM/X must never be parsed as decimal numbers. */
public final class StallCode {
    private static final Pattern CODE = Pattern.compile("^([12])(?:(0[1-9]|10)|(XM|X|D|B|N))([0-9]{2})(?:([.-])([0-9]{1,4}))?$");
    public final String raw, area, suffix;
    public final int floor, street, number;
    private StallCode(String value, Matcher m) {
        raw = value; floor = Integer.parseInt(m.group(1));
        street = m.group(2) == null ? 0 : Integer.parseInt(m.group(2));
        area = m.group(3) == null ? "" : m.group(3);
        number = Integer.parseInt(m.group(4)); suffix = m.group(6) == null ? "" : m.group(6);
    }
    private StallCode(String value) {
        raw=value; floor=3; street=0; area="OTHER"; number=Math.abs(value.hashCode()%100); suffix="";
    }
    public static StallCode parse(String value) {
        if (value == null) throw new IllegalArgumentException("档口号不能为空");
        String raw = value.trim().toUpperCase(Locale.ROOT);
        Matcher match = CODE.matcher(raw);
        if (!match.matches() || Integer.parseInt(match.group(4)) == 0) throw new IllegalArgumentException("档口号格式无效");
        return new StallCode(raw, match);
    }
    /** Preserve an unrecognized stall code for the app's Other category. */
    public static StallCode parseAny(String value) {
        if (!DataStore.isUsableStallCode(value)) throw new IllegalArgumentException("档口号不能为空、不能含控制字符且最多80字");
        String raw=value.trim();
        try { return parse(raw); } catch (IllegalArgumentException ignored) { return new StallCode(raw); }
    }
    public String display() { return floor == 3 ? raw : raw.replace('.', '-'); }
    public String location() {
        if (floor == 3) return "其他";
        String label;
        switch (area) {
            case "X": label = "西街"; break;
            case "XM": label = "西门侧"; break;
            case "D": label = "东街"; break;
            case "B": label = "北街"; break;
            case "N": label = "南街"; break;
            case "OTHER": label = "其他"; break;
            default: label = street + "街";
        }
        return floor + "F · " + label;
    }
}
