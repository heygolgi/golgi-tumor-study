package golgi.study;

import java.nio.file.*;
import java.util.*;

/**
 * The study model: groups → mice → sections (one image, one marker) → tumour annotations measured in QuPath,
 * and the biological tumours those section annotations belong to.
 */
public final class Study {
    /** Annotation names matched only by name are kept but flagged; verified matches need method + evidence. */
    static final String NAME_ONLY = "same name (unverified)";
    /** Markers measured on the same multiplexed image are the same tissue, so the link is exact. */
    static final String MULTIPLEX = "same multiplexed image";

    record Mouse(String id, String group, String genotype, String treatment, String timepoint) {}

    record Section(String image, String mouse, String block, String section, String marker, String valueColumn, String unit) {}

    /** One tumour annotation in one section, as exported from QuPath. */
    record SectionTumour(Section section, String name, String objectId, double xUm, double yUm, double areaUm2,
                         double value, String bioTumour, String method, String confidence) {}

    record Issue(String level, String what, String where) {}

    final String title, note, tumourClass, areaMarker;
    final List<String> groups = new ArrayList<>();
    final Map<String, Mouse> mice = new LinkedHashMap<>();
    /** Keyed by image + marker: a multiplexed image carries several markers. */
    final Map<String, Section> sections = new LinkedHashMap<>();
    final Map<String, List<Section>> byImage = new LinkedHashMap<>();
    boolean countOutcomes = true;
    String measurementMethod = "";
    final List<SectionTumour> tumours = new ArrayList<>();
    final List<Issue> issues = new ArrayList<>();
    final List<String> markers = new ArrayList<>();

    Study(String title, String note, String tumourClass, String areaMarker) {
        this.title = title;
        this.note = note;
        this.tumourClass = tumourClass;
        this.areaMarker = areaMarker;
    }

    static Study load(Path file) throws Exception {
        var p = new Properties();
        try (var r = Files.newBufferedReader(file)) { p.load(r); }
        var dir = file.toAbsolutePath().getParent();
        var s = new Study(p.getProperty("title", "Tumour study"), p.getProperty("note", ""),
                p.getProperty("tumour_class", "Tumor"), p.getProperty("area_marker", "H&E"));
        s.countOutcomes = Boolean.parseBoolean(p.getProperty("count_outcomes", "true"));
        s.measurementMethod = p.getProperty("measurement_method", "");

        for (var r : Csv.records(Files.readString(dir.resolve(p.getProperty("mice", "mice.csv"))))) {
            var m = new Mouse(r.get("mouse"), r.get("group"), r.getOrDefault("genotype", ""), r.getOrDefault("treatment", ""), r.getOrDefault("timepoint", ""));
            if (s.mice.put(m.id(), m) != null) s.issue("error", "Mouse listed twice in mice.csv", m.id());
            if (!s.groups.contains(m.group())) s.groups.add(m.group());
        }
        for (var r : Csv.records(Files.readString(dir.resolve(p.getProperty("sections", "sections.csv"))))) {
            var sec = new Section(r.get("image"), r.get("mouse"), r.getOrDefault("block", ""), r.getOrDefault("section", ""),
                    r.get("marker"), r.getOrDefault("value_column", ""), r.getOrDefault("unit", "%"));
            if (!s.mice.containsKey(sec.mouse())) s.issue("error", "Section belongs to a mouse that is not in mice.csv", sec.image() + " → " + sec.mouse());
            if (s.sections.put(sec.image() + "\u0000" + sec.marker(), sec) != null) s.issue("error", "Image and marker listed twice in sections.csv", sec.image() + " · " + sec.marker());
            s.byImage.computeIfAbsent(sec.image(), k -> new ArrayList<>()).add(sec);
            if (!s.markers.contains(sec.marker())) s.markers.add(sec.marker());
        }

        // Verified matches: section annotation → biological tumour.
        var matches = new HashMap<String, String[]>();
        var mf = p.getProperty("matches", "matches.csv");
        if (Files.exists(dir.resolve(mf)))
            for (var r : Csv.records(Files.readString(dir.resolve(mf))))
                matches.put(r.get("image") + "\u0000" + r.get("annotation"),
                        new String[]{r.get("bio_tumour"), r.getOrDefault("method", "manual"), r.getOrDefault("confidence", "")});

        var seenNames = new HashSet<String>();
        for (var f : p.getProperty("measurements").split(",")) {
            var rows = Csv.records(Files.readString(dir.resolve(f.trim())), '\t');
            for (var r : rows) {
                if (!s.tumourClass.equals(r.getOrDefault("Class", ""))) continue;
                var secs = s.byImage.get(r.get("Image"));
                if (secs == null) { s.issue("error", "Measured image is not in sections.csv", r.get("Image")); continue; }
                String image = r.get("Image");
                String name = r.getOrDefault("Name", "");
                if (name.isBlank()) { s.issue("error", "Tumour annotation without a name", image + " · object " + r.get("Object ID")); continue; }
                if (!seenNames.add(image + "\u0000" + name)) s.issue("error", "Two tumour annotations with the same name in one image", image + " · " + name);
                for (var sec : secs) {
                    double value = Double.NaN;
                    if (!sec.valueColumn().isBlank()) {
                        String v = r.get(sec.valueColumn());
                        if (v == null) s.issue("error", "Value column missing from the QuPath export", image + " · " + sec.valueColumn());
                        else if (v.isBlank() || v.equalsIgnoreCase("NaN")) s.issue("warning", "Tumour has no value for its marker", image + " · " + name + " · " + sec.marker());
                        else value = Double.parseDouble(v);
                    }
                    var m = matches.get(image + "\u0000" + name);
                    String bio = m != null ? m[0] : sec.mouse() + "/" + name;
                    String method = m != null ? m[1] : secs.size() > 1 ? MULTIPLEX : NAME_ONLY;
                    s.tumours.add(new SectionTumour(sec, name, r.getOrDefault("Object ID", ""), num(r, "Centroid X µm"), num(r, "Centroid Y µm"),
                            num(r, "Area µm^2"), value, bio, method, m != null ? m[2] : ""));
                }
            }
        }
        s.check();
        return s;
    }

    private static double num(Map<String, String> r, String k) {
        var v = r.get(k);
        return v == null || v.isBlank() || v.equalsIgnoreCase("NaN") ? Double.NaN : Double.parseDouble(v);
    }

    void issue(String level, String what, String where) { issues.add(new Issue(level, what, where)); }

    /** Study-level checks that need everything loaded. */
    private void check() {
        for (var m : mice.values())
            if (sections.values().stream().noneMatch(x -> x.mouse().equals(m.id())))
                issue("warning", "Mouse has no sections", m.id());
        for (var g : groups) {
            long n = mice.values().stream().filter(m -> m.group().equals(g)).count();
            if (n < 3) issue("warning", "Fewer than 3 mice in group: group comparisons are not meaningful", g + " (" + n + ")");
        }
        long nameOnly = tumours.stream().filter(t -> t.method().equals(NAME_ONLY)).count();
        if (nameOnly > 0)
            issue("warning", "Tumours linked across sections by annotation name only (no verified match)", nameOnly + " of " + tumours.size() + " section tumours");
        // Biological tumours missing a marker that its mouse has a section for.
        for (var e : bioTumours().entrySet()) {
            var have = new HashSet<String>();
            for (var t : e.getValue()) have.add(t.section().marker());
            String mouse = e.getValue().get(0).section().mouse();
            for (var sec : sections.values())
                if (sec.mouse().equals(mouse) && !have.contains(sec.marker()))
                    issue("warning", "Tumour not found in a section of its mouse", e.getKey() + " · missing " + sec.marker());
        }
    }

    /** Biological tumour id → its section annotations, in load order. */
    Map<String, List<SectionTumour>> bioTumours() {
        var out = new LinkedHashMap<String, List<SectionTumour>>();
        for (var t : tumours) out.computeIfAbsent(t.bioTumour(), k -> new ArrayList<>()).add(t);
        return out;
    }

    /** Unit of a marker's value, from sections.csv. */
    String unitOf(String marker) {
        return sections.values().stream().filter(x -> x.marker().equals(marker)).map(Section::unit).findFirst().orElse("");
    }

    /** Markers that carry a value (everything except the area-only marker). */
    List<String> valueMarkers() {
        return markers.stream().filter(m -> sections.values().stream().anyMatch(s -> s.marker().equals(m) && !s.valueColumn().isBlank())).toList();
    }
}
