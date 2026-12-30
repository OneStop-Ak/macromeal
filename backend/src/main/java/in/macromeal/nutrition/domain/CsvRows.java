package in.macromeal.nutrition.domain;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Minimal CSV reader for spreadsheet exports: header row, quoted fields, doubled quotes. */
public final class CsvRows {
    private CsvRows() {}

    /** One map per data row, keyed by header. Blank cells are left out. */
    public static List<Map<String, String>> parse(String csv) {
        var rows = split(csv.startsWith("\uFEFF") ? csv.substring(1) : csv);
        if (rows.isEmpty()) return List.of();
        var header = rows.getFirst().stream().map(String::strip).toList();
        var out = new ArrayList<Map<String, String>>();
        for (int r = 1; r < rows.size(); r++) {
            var cells = rows.get(r);
            if (cells.stream().allMatch(String::isBlank)) continue;
            if (cells.size() != header.size()) {
                throw new IllegalArgumentException("record %d has %d columns, the header has %d"
                        .formatted(r + 1, cells.size(), header.size()));
            }
            var row = new LinkedHashMap<String, String>();
            for (int c = 0; c < cells.size(); c++) {
                if (!cells.get(c).isBlank()) row.put(header.get(c), cells.get(c).strip());
            }
            out.add(row);
        }
        return out;
    }

    private static List<List<String>> split(String csv) {
        var rows = new ArrayList<List<String>>();
        var row = new ArrayList<String>();
        var cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < csv.length(); i++) {
            char ch = csv.charAt(i);
            if (quoted) {
                if (ch != '"') cell.append(ch);
                else if (i + 1 < csv.length() && csv.charAt(i + 1) == '"') { cell.append('"'); i++; }
                else quoted = false;
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == ',' || ch == '\n') {
                row.add(cell.toString());
                cell.setLength(0);
                if (ch == '\n') { rows.add(row); row = new ArrayList<>(); }
            } else if (ch != '\r') {
                cell.append(ch);
            }
        }
        if (quoted) throw new IllegalArgumentException("a quoted field is never closed");
        if (!cell.isEmpty() || !row.isEmpty()) { row.add(cell.toString()); rows.add(row); }
        return rows;
    }
}
