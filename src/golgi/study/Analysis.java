package golgi.study;

import java.util.*;

/** Joins section annotations into biological tumours, aggregates per mouse, and runs the nested-data statistics. */
final class Analysis {
    record Tumour(String id, Study.Mouse mouse, double areaMm2, Map<String, Double> values,
                  Map<String, Study.SectionTumour> sections, boolean verified) {}

    record MouseRow(Study.Mouse mouse, int tumours, double totalAreaMm2, Map<String, Double> means) {}

    /** A mouse-level outcome compared between groups. */
    record Outcome(String name, String unit, List<double[]> perGroup, List<Stats.Comparison> comparisons) {}

    /** Clustering of a tumour-level marker within mice. */
    record Clustering(String marker, int tumours, int mice, double icc, double effectiveN) {}

    /** Repeated-measures (within-mouse) correlation between two markers. */
    record Within(String x, String y, double r, int df, double p, int tumours, int mice) {}

    /** Between-mouse correlation of mouse means: across all mice, and with mouse means centred on their group mean. */
    record Between(String x, String y, int mice, double r, int df, double p, double rInGroups, int dfInGroups, double pInGroups) {}

    final Study study;
    final List<Tumour> tumours = new ArrayList<>();
    final List<MouseRow> mice = new ArrayList<>();
    final List<Outcome> outcomes = new ArrayList<>();
    final List<Clustering> clustering = new ArrayList<>();
    Within within;
    Between between;

    Analysis(Study s) {
        this.study = s;
        for (var e : s.bioTumours().entrySet()) {
            var secs = new LinkedHashMap<String, Study.SectionTumour>();
            var vals = new LinkedHashMap<String, Double>();
            boolean verified = true;
            double area = Double.NaN;
            for (var t : e.getValue()) {
                secs.put(t.section().marker(), t);
                if (Double.isFinite(t.value())) vals.put(t.section().marker(), t.value());
                if (t.method().equals(Study.NAME_ONLY)) verified = false;
                if (t.section().marker().equals(s.areaMarker) || (Double.isNaN(area) && Double.isFinite(t.areaUm2()))) area = t.areaUm2() / 1e6;
            }
            var mouse = s.mice.get(e.getValue().get(0).section().mouse());
            tumours.add(new Tumour(e.getKey(), mouse, area, vals, secs, verified));
        }
        for (var m : s.mice.values()) {
            var mine = tumours.stream().filter(t -> t.mouse() == m).toList();
            var means = new LinkedHashMap<String, Double>();
            for (var mk : s.valueMarkers()) {
                var v = mine.stream().filter(t -> t.values().containsKey(mk)).mapToDouble(t -> t.values().get(mk)).toArray();
                if (v.length > 0) means.put(mk, Stats.mean(v));
            }
            mice.add(new MouseRow(m, mine.size(), mine.stream().mapToDouble(Tumour::areaMm2).filter(Double::isFinite).sum(), means));
        }
        if (s.countOutcomes) {
            outcome("Tumours per mouse", "", r -> (double) r.tumours());
            outcome("Tumour burden (total tumour area)", " mm²", MouseRow::totalAreaMm2);
        }
        for (var mk : s.valueMarkers()) outcome(mk + " (mean of the mouse's tumours)", s.unitOf(mk), r -> r.means().getOrDefault(mk, Double.NaN));
        for (var mk : s.valueMarkers()) clustering.add(cluster(mk));
        var vm = s.valueMarkers();
        if (vm.size() >= 2) { within = within(vm.get(0), vm.get(1)); between = between(vm.get(0), vm.get(1)); }
    }

    private void outcome(String name, String unit, java.util.function.ToDoubleFunction<MouseRow> f) {
        var per = new ArrayList<double[]>();
        for (var g : study.groups)
            per.add(mice.stream().filter(r -> r.mouse().group().equals(g)).mapToDouble(f).filter(Double::isFinite).toArray());
        var cmp = new ArrayList<Stats.Comparison>();
        for (int i = 1; i < per.size(); i++)
            if (per.get(0).length >= 2 && per.get(i).length >= 2)
                cmp.add(Stats.compare(study.groups.get(0), per.get(0), study.groups.get(i), per.get(i), 10000, 42));
        outcomes.add(new Outcome(name, unit, per, cmp));
    }

    /** One-way random-effects ICC(1) with unequal cluster sizes, and the design-effect effective sample size. */
    Clustering cluster(String marker) {
        var byMouse = new LinkedHashMap<String, List<Double>>();
        for (var t : tumours) if (t.values().containsKey(marker)) byMouse.computeIfAbsent(t.mouse().id(), k -> new ArrayList<>()).add(t.values().get(marker));
        byMouse.values().removeIf(l -> l.isEmpty());
        int k = byMouse.size(), n = byMouse.values().stream().mapToInt(List::size).sum();
        if (k < 2 || n <= k) return new Clustering(marker, n, k, Double.NaN, Double.NaN);
        double grand = byMouse.values().stream().flatMap(List::stream).mapToDouble(Double::doubleValue).average().orElse(0);
        double ssb = 0, ssw = 0, sumSq = 0;
        for (var l : byMouse.values()) {
            double m = l.stream().mapToDouble(Double::doubleValue).average().orElse(0);
            ssb += l.size() * (m - grand) * (m - grand);
            for (double v : l) ssw += (v - m) * (v - m);
            sumSq += (double) l.size() * l.size();
        }
        double msb = ssb / (k - 1), msw = ssw / (n - k);
        double n0 = (n - sumSq / n) / (k - 1);
        double icc = Math.max(0, (msb - msw) / (msb + (n0 - 1) * msw));
        double mean = (double) n / k;
        return new Clustering(marker, n, k, icc, n / (1 + (mean - 1) * icc));
    }

    /** Bakdash & Marusich (2017) repeated-measures correlation: Pearson r of mouse-centred values, df = N − k − 1. */
    Within within(String x, String y) {
        var byMouse = new LinkedHashMap<String, List<double[]>>();
        for (var t : tumours)
            if (t.values().containsKey(x) && t.values().containsKey(y))
                byMouse.computeIfAbsent(t.mouse().id(), k -> new ArrayList<>()).add(new double[]{t.values().get(x), t.values().get(y)});
        byMouse.values().removeIf(l -> l.size() < 2);
        double sxy = 0, sxx = 0, syy = 0;
        int n = 0;
        for (var l : byMouse.values()) {
            double mx = l.stream().mapToDouble(a -> a[0]).average().orElse(0), my = l.stream().mapToDouble(a -> a[1]).average().orElse(0);
            for (var a : l) { sxy += (a[0] - mx) * (a[1] - my); sxx += (a[0] - mx) * (a[0] - mx); syy += (a[1] - my) * (a[1] - my); n++; }
        }
        int k = byMouse.size(), df = n - k - 1;
        if (df < 1 || sxx == 0 || syy == 0) return new Within(x, y, Double.NaN, df, Double.NaN, n, k);
        double r = sxy / Math.sqrt(sxx * syy);
        double t = r * Math.sqrt(df / Math.max(1e-12, 1 - r * r));
        return new Within(x, y, r, df, Stats.tTwoSided(t, df), n, k);
    }

    Between between(String x, String y) {
        var rows = mice.stream().filter(r -> r.means().containsKey(x) && r.means().containsKey(y)).toList();
        int k = rows.size();
        double[] ax = rows.stream().mapToDouble(r -> r.means().get(x)).toArray(), ay = rows.stream().mapToDouble(r -> r.means().get(y)).toArray();
        double[] all = pearson(ax, ay, k - 2);
        double[] cx = ax.clone(), cy = ay.clone();
        var groups = rows.stream().map(r -> r.mouse().group()).distinct().toList();
        for (var g : groups) {
            double mx = 0, my = 0; int n = 0;
            for (int i = 0; i < k; i++) if (rows.get(i).mouse().group().equals(g)) { mx += ax[i]; my += ay[i]; n++; }
            for (int i = 0; i < k; i++) if (rows.get(i).mouse().group().equals(g)) { cx[i] -= mx / n; cy[i] -= my / n; }
        }
        int dfg = k - groups.size() - 1;
        double[] in = pearson(cx, cy, dfg);
        return new Between(x, y, k, all[0], k - 2, all[1], in[0], dfg, in[1]);
    }

    /** {r, two-sided p} for Pearson r with the given degrees of freedom. */
    static double[] pearson(double[] a, double[] b, int df) {
        if (df < 1) return new double[]{Double.NaN, Double.NaN};
        double ma = Stats.mean(a), mb = Stats.mean(b), sab = 0, saa = 0, sbb = 0;
        for (int i = 0; i < a.length; i++) { sab += (a[i] - ma) * (b[i] - mb); saa += (a[i] - ma) * (a[i] - ma); sbb += (b[i] - mb) * (b[i] - mb); }
        if (saa == 0 || sbb == 0) return new double[]{Double.NaN, Double.NaN};
        double r = sab / Math.sqrt(saa * sbb), t = r * Math.sqrt(df / Math.max(1e-12, 1 - r * r));
        return new double[]{r, Stats.tTwoSided(t, df)};
    }

    /** Tumour-level table, one row per biological tumour, one column per marker. */
    String tumoursCsv() {
        var vm = study.valueMarkers();
        var sb = new StringBuilder("tumour,mouse,group,area_mm2");
        for (var m : vm) sb.append(',').append(Csv.cell(m));
        sb.append(",match,sections\n");
        for (var t : tumours) {
            sb.append(String.join(",", Csv.cell(t.id()), Csv.cell(t.mouse().id()), Csv.cell(t.mouse().group()), Csv.num(t.areaMm2())));
            for (var m : vm) sb.append(',').append(Csv.num(t.values().getOrDefault(m, Double.NaN)));
            var refs = new StringJoiner(" | ");
            for (var s : t.sections().values()) refs.add(s.section().marker() + ": " + s.section().image() + " / " + s.name() + " / " + s.objectId());
            sb.append(',').append(t.verified() ? "verified" : "name only").append(',').append(Csv.cell(refs.toString())).append('\n');
        }
        return sb.toString();
    }

    String miceCsv() {
        var vm = study.valueMarkers();
        var sb = new StringBuilder("mouse,group,genotype,treatment,timepoint,tumours,total_area_mm2");
        for (var m : vm) sb.append(',').append(Csv.cell(m + " mean"));
        sb.append('\n');
        for (var r : mice) {
            var m = r.mouse();
            sb.append(String.join(",", Csv.cell(m.id()), Csv.cell(m.group()), Csv.cell(m.genotype()), Csv.cell(m.treatment()),
                    Csv.cell(m.timepoint()), "" + r.tumours(), Csv.num(r.totalAreaMm2())));
            for (var mk : vm) sb.append(',').append(Csv.num(r.means().getOrDefault(mk, Double.NaN)));
            sb.append('\n');
        }
        return sb.toString();
    }

    String comparisonsCsv() {
        var sb = new StringBuilder("outcome,level,reference,group,n_ref,n_group,mean_ref,mean_group,diff_mean,ci95_low,ci95_high,hedges_g,mann_whitney_p\n");
        for (var o : outcomes)
            for (var c : o.comparisons())
                sb.append(String.join(",", Csv.cell(o.name()), "mouse", Csv.cell(c.a()), Csv.cell(c.b()), "" + c.sa().n(), "" + c.sb().n(),
                        Csv.num(c.sa().mean()), Csv.num(c.sb().mean()), Csv.num(c.diff()), Csv.num(c.ciLow()), Csv.num(c.ciHigh()),
                        Csv.num(c.hedgesG()), Csv.num(c.p()))).append('\n');
        return sb.toString();
    }
}
