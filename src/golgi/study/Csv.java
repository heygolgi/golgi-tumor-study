package golgi.study;

import java.util.*;

/** RFC 4180-style reader (comma or tab), plus helpers for writing. */
final class Csv {
    private Csv() {}

    static List<String[]> rows(String text, char sep) {
        if (!text.isEmpty() && text.charAt(0) == '﻿') text = text.substring(1);
        var rows = new ArrayList<String[]>();
        var row = new ArrayList<String>();
        var cell = new StringBuilder();
        boolean q = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (q) {
                if (c == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') { cell.append('"'); i++; }
                else if (c == '"') q = false;
                else cell.append(c);
            } else if (c == '"' && cell.length() == 0) q = true;
            else if (c == sep) { row.add(cell.toString()); cell.setLength(0); }
            else if (c == '\n' || c == '\r') {
                if (c == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') i++;
                row.add(cell.toString()); cell.setLength(0);
                if (!(row.size() == 1 && row.get(0).isEmpty())) rows.add(row.toArray(String[]::new));
                row = new ArrayList<>();
            } else cell.append(c);
        }
        if (cell.length() > 0 || !row.isEmpty()) { row.add(cell.toString()); rows.add(row.toArray(String[]::new)); }
        return rows;
    }

    static List<Map<String, String>> records(String text) { return records(text, ','); }

    static List<Map<String, String>> records(String text, char sep) {
        var rows = rows(text, sep);
        var out = new ArrayList<Map<String, String>>();
        if (rows.isEmpty()) return out;
        var head = rows.get(0);
        for (var r : rows.subList(1, rows.size())) {
            var m = new LinkedHashMap<String, String>();
            for (int i = 0; i < head.length; i++) m.put(head[i].trim(), i < r.length ? r[i].trim() : "");
            out.add(m);
        }
        return out;
    }

    /** Quotes a cell and neutralises spreadsheet formula injection. */
    static String cell(String s) {
        if (s == null) return "";
        if (!s.isEmpty() && "=+-@\t\r".indexOf(s.charAt(0)) >= 0 && !s.matches("-?[0-9.]+(E-?[0-9]+)?")) s = "'" + s;
        return s.matches("[A-Za-z0-9 ._/:%µ-]*") ? s : '"' + s.replace("\"", "\"\"") + '"';
    }

    static String num(double v) {
        return Double.isFinite(v) ? String.format(Locale.ROOT, "%.4f", v).replaceAll("0+$", "").replaceAll("\\.$", "") : "";
    }
}
