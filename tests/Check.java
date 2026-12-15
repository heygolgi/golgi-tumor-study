package golgi.study;

import java.nio.file.*;
import java.util.*;

/** Unit and end-to-end checks. Run with -ea. */
public final class Check {
    public static void main(String[] a) throws Exception {
        // Statistics against known values (R: wilcox.test(exact=FALSE), pt()).
        double[] mw = Stats.mannWhitney(new double[]{1, 2, 3}, new double[]{4, 5, 6});
        assert mw[0] == 9 && Math.abs(mw[1] - 0.0809) < 0.001 : Arrays.toString(mw);
        assert Math.abs(Stats.tTwoSided(2.228, 10) - 0.05) < 0.001 : "t p " + Stats.tTwoSided(2.228, 10);
        assert Math.abs(Stats.tTwoSided(1.0, 30) - 0.3253) < 0.001;
        assert Math.abs(Stats.lnGamma(5) - Math.log(24)) < 1e-10;
        // R: cor.test(1:5, c(2,4,5,4,5)) → r = 0.7746, p = 0.1240
        double[] pr = Analysis.pearson(new double[]{1, 2, 3, 4, 5}, new double[]{2, 4, 5, 4, 5}, 3);
        assert Math.abs(pr[0] - 0.7746) < 1e-4 && Math.abs(pr[1] - 0.1240) < 1e-3 : Arrays.toString(pr);

        // CSV: quotes, tabs, BOM, formula guard.
        var r = Csv.records("﻿a\tb\n\"x\ty\"\t2\n", '\t');
        assert r.get(0).get("a").equals("x\ty") && r.get(0).get("b").equals("2");
        assert Csv.cell("=1+1").startsWith("\"'=") || Csv.cell("=1+1").startsWith("'=");
        assert Csv.cell("-1.5").equals("-1.5");

        // End-to-end on the synthetic study.
        var dir = Files.createTempDirectory("golgi-study");
        try {
            MakeDemo.main(new String[]{dir.toString()});
            var s = Study.load(dir.resolve("study.properties"));
            var an = new Analysis(s);
            assert s.mice.size() == 12 && s.groups.equals(List.of("KP", "KPCic"));
            assert s.markers.equals(List.of("H&E", "Ki-67", "pERK"));
            assert s.valueMarkers().equals(List.of("Ki-67", "pERK"));
            // Planted problems are all reported.
            assert has(s, "error", "Measured image is not in sections.csv", "KP-07_Ki67.svs");
            assert has(s, "error", "Tumour annotation without a name", "KP-02_Ki67.svs");
            assert has(s, "warning", "Tumour not found in a section of its mouse", "KPCic-04/T03 · missing pERK");
            assert has(s, "warning", "Tumours linked across sections by annotation name only", "");
            // Verified matches only for the two reviewed mice.
            assert an.tumours.stream().filter(Analysis.Tumour::verified).allMatch(t -> t.mouse().id().endsWith("-01"));
            assert an.tumours.stream().filter(t -> t.mouse().id().endsWith("-01")).allMatch(Analysis.Tumour::verified);
            // One row per mouse; tumour counts add up; burden uses the H&E area.
            assert an.mice.size() == 12 && an.mice.stream().mapToInt(Analysis.MouseRow::tumours).sum() == an.tumours.size();
            // Built-in truth recovered at the mouse level: pERK lower in KPCic, CI excludes 0; Ki-67 CI includes 0.
            var perk = an.outcomes.stream().filter(o -> o.name().startsWith("pERK")).findFirst().orElseThrow().comparisons().get(0);
            assert perk.diff() < -10 && perk.ciHigh() < 0 : "pERK " + perk;
            var ki = an.outcomes.stream().filter(o -> o.name().startsWith("Ki-67")).findFirst().orElseThrow().comparisons().get(0);
            assert ki.ciLow() < 0 && ki.ciHigh() > 0 : "Ki-67 " + ki;
            assert perk.sa().n() == 6 && perk.sb().n() == 6 : "n must be mice, not tumours";
            // Within-mouse correlation is positive and significant; clustering is detected.
            assert an.within.r() > 0.3 && an.within.p() < 0.001 : "within " + an.within;
            // Between-mouse level uses one value per mouse: df = mice − 2, and mice − groups − 1 within groups.
            assert an.between.mice() == 12 && an.between.df() == 10 && an.between.dfInGroups() == 9 && Double.isFinite(an.between.rInGroups());
            assert an.clustering.stream().allMatch(c -> c.icc() > 0 && c.effectiveN() < c.tumours());
            var html = Report.html(an, "test");
            assert html.contains("SYNTHETIC") && html.contains("<svg") && html.contains("setCenterPixelLocation") && !html.contains("NaN") && html.contains("at two levels") && html.contains("It does not add units");
            assert an.tumoursCsv().lines().count() == an.tumours.size() + 1;
            System.out.printf(Locale.ROOT, "Checks passed: %d tumours in %d mice; pERK diff %.1f [%.1f, %.1f]; within-mouse r = %.2f%n",
                    an.tumours.size(), an.mice.size(), perk.diff(), perk.ciLow(), perk.ciHigh(), an.within.r());
        } finally {
            try (var w = Files.walk(dir)) { w.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete()); }
        }
    }

    static boolean has(Study s, String level, String what, String where) {
        return s.issues.stream().anyMatch(i -> i.level().equals(level) && i.what().startsWith(what) && i.where().contains(where));
    }
}
