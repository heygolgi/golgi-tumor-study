package golgi.study;

import java.util.*;

/** Self-contained HTML study report: data checks, tumour explorer, mouse-level statistics, methods. */
final class Report {
    private Report() {}

    static final String[] LIGHT = {"#257de0", "#f47230", "#00b894", "#f2a600", "#ee7fac", "#008a17", "#6a4ce2", "#ec4647"};
    static final String[] DARK = {"#338ced", "#e76624", "#00a888", "#d28e05", "#e24d8b", "#0aac23", "#9887ef", "#eb6263"};

    static String esc(String s) {
        return s == null ? "" : s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    static String n(double v) { return Double.isFinite(v) ? String.format(Locale.ROOT, "%.2f", v) : "—"; }
    static String s(double v) { return Double.isFinite(v) ? (v > 0 ? "+" : "") + n(v) : "—"; }
    static String p(double v) { return !Double.isFinite(v) ? "—" : v < 0.001 ? "<0.001" : String.format(Locale.ROOT, "%.3f", v); }

    static String html(Analysis a, String generated) {
        var st = a.study;
        var sb = new StringBuilder();
        sb.append("<!DOCTYPE html><html lang=\"en\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\"><title>")
          .append(esc(st.title)).append(" — Golgi Tumor Study</title><style>")
          .append(".viz-root{color-scheme:light;--surface-1:#fff;--surface-2:#f4f4f4;--grid:#e4e4e4;--text-primary:#191919;--text-secondary:#666;");
        for (int i = 0; i < LIGHT.length; i++) sb.append("--g").append(i).append(':').append(LIGHT[i]).append(';');
        sb.append("--critical:#dc3c3d;--warning:#fbb315;--good:#0aac23}@media (prefers-color-scheme:dark){:root:where(:not([data-theme=\"light\"])) .viz-root{color-scheme:dark;--surface-1:#191919;--surface-2:#242424;--grid:#333;--text-primary:#efefef;--text-secondary:#9c9c9c;");
        for (int i = 0; i < DARK.length; i++) sb.append("--g").append(i).append(':').append(DARK[i]).append(';');
        sb.append("}}").append("""
            body{margin:0}.viz-root{background:var(--surface-1);color:var(--text-primary);font:14px/1.5 -apple-system,system-ui,sans-serif;padding:32px;max-width:1120px;margin:auto}
            h1{font-size:24px;margin:0 0 2px}h2{font-size:17px;margin:34px 0 8px;border-top:1px solid var(--grid);padding-top:18px}
            .muted{color:var(--text-secondary)}.brand{font-size:12px;letter-spacing:.08em;text-transform:uppercase;color:var(--text-secondary)}
            .tiles{display:grid;grid-template-columns:repeat(auto-fill,minmax(160px,1fr));gap:10px;margin-top:18px}
            .tile{background:var(--surface-2);border-radius:8px;padding:12px}.tile b{display:block;font-size:22px}.tile span{color:var(--text-secondary);font-size:12px}
            .note{background:var(--surface-2);border-radius:8px;padding:10px 12px;font-size:13px}
            table{border-collapse:collapse;width:100%;font-size:12px;margin-top:6px}th,td{padding:4px 6px;border-bottom:1px solid var(--grid);text-align:right;vertical-align:top}th{color:var(--text-secondary);font-weight:600;position:sticky;top:0;background:var(--surface-1)}td.l,th.l{text-align:left}
            .scroll{overflow:auto;max-height:420px}.print-only{display:none}@media print{@page{margin:14mm}body{font-size:12px}.no-print,#detail{display:none}.grid2{grid-template-columns:repeat(2,minmax(0,1fr))!important;gap:10px}.grid2>div{break-inside:avoid}.explorer{display:block!important}.explorer svg{max-width:150mm;display:block;margin:auto}.print-only{display:block}.scroll{max-height:none;overflow:visible}th{position:static}h2{break-after:avoid}svg,table,.note{break-inside:avoid}}.issue{display:flex;gap:8px;padding:5px 0;border-bottom:1px solid var(--grid);font-size:13px}.issue b{min-width:78px}
            .ic{display:inline-block;width:10px;height:10px;border-radius:50%;margin-right:4px;vertical-align:-1px}
            svg text{fill:var(--text-primary);font-size:11px}svg .sec{fill:var(--text-secondary)}svg .val{paint-order:stroke;stroke:var(--surface-1);stroke-width:4px;stroke-linejoin:round}
            svg circle.pt{cursor:pointer}svg circle.pt:hover,svg circle.pt:focus{stroke:var(--text-primary);stroke-width:2;outline:none}
            .explorer{display:grid;grid-template-columns:minmax(0,1.35fr) minmax(0,1fr);gap:18px;align-items:start}@media (max-width:820px){.explorer{grid-template-columns:1fr}}
            #detail{background:var(--surface-2);border-radius:8px;padding:12px;font-size:12.5px;min-height:200px}#detail pre{white-space:pre-wrap;word-break:break-all;font-size:11px;background:var(--surface-1);padding:8px;border-radius:6px}
            .legend{display:flex;gap:16px;font-size:12px;color:var(--text-secondary);margin:4px 0 6px}
            .grid2{display:grid;grid-template-columns:repeat(auto-fill,minmax(340px,1fr));gap:18px}
            </style></head><body><div class="viz-root">
            """);
        sb.append("<div class=\"brand\">Golgi Tumor Study 0.1</div><h1>").append(esc(st.title)).append("</h1><div class=\"muted\">Generated ")
          .append(esc(generated)).append("</div>");
        if (!st.note.isBlank()) sb.append("<p class=\"note\">").append(esc(st.note)).append("</p>");

        long errors = st.issues.stream().filter(i -> i.level().equals("error")).count();
        long warnings = st.issues.size() - errors;
        sb.append("<div class=\"tiles\">");
        tile(sb, "" + st.groups.size(), "Groups: " + String.join(", ", st.groups));
        tile(sb, "" + st.mice.size(), "Mice (the independent units)");
        tile(sb, "" + a.tumours.size(), "Tumours (" + a.tumours.stream().filter(Analysis.Tumour::verified).count() + " with verified matches)");
        tile(sb, "" + st.byImage.size(), "Images · " + String.join(", ", st.markers));
        tile(sb, errors + " / " + warnings, "Data check errors / warnings");
        sb.append("</div>");

        // 1. Data checks
        sb.append("<h2>1 · Data checks</h2><p class=\"muted\">Run before any statistics. Errors stop a row from being used; warnings are kept and shown.</p>");
        if (st.issues.isEmpty()) sb.append("<div class=\"issue\"><b><span class=\"ic\" style=\"background:var(--good)\"></span>OK</b>No problems found.</div>");
        var sorted = new ArrayList<>(st.issues);
        sorted.sort(Comparator.comparing((Study.Issue i) -> !i.level().equals("error")));
        var grouped = new LinkedHashMap<String, List<Study.Issue>>();
        for (var i : sorted) grouped.computeIfAbsent(i.level() + "\u0000" + i.what(), k -> new ArrayList<>()).add(i);
        for (var g : grouped.values()) {
            var first = g.get(0);
            boolean err = first.level().equals("error");
            var where = new StringJoiner("; ");
            g.stream().limit(6).forEach(i -> where.add(i.where()));
            sb.append("<div class=\"issue\"><b><span class=\"ic\" style=\"background:var(").append(err ? "--critical" : "--warning").append(")\"></span>")
              .append(err ? "Error" : "Warning").append("</b><span>").append(esc(first.what())).append(g.size() > 1 ? " (" + g.size() + ")" : "")
              .append(" — <span class=\"muted\">").append(esc(where.toString())).append(g.size() > 6 ? " …" : "").append("</span></span></div>");
        }

        // 2. Tumour explorer
        var vm = st.valueMarkers();
        sb.append("<h2>2 · Tumour explorer</h2>");
        if (vm.size() >= 2) {
            sb.append("<p class=\"muted\">Each dot is one tumour. Click a dot to see its mouse, its sections in QuPath and a script that selects it there.</p>")
              .append(legend(st.groups)).append("<p class=\"muted\" style=\"margin-top:-4px\">Dark outline: tumour matched across sections by a recorded, verified match. No outline: linked by annotation name only.</p><div class=\"explorer\">").append(scatter(a, vm.get(0), vm.get(1)))
              .append("<div id=\"detail\" aria-live=\"polite\"><b>Select a tumour</b><p class=\"muted\">Click any dot, or tab to it and press Enter.</p></div></div>");
            var w = a.within;
            var b = a.between;
            if (w != null && b != null) {
                sb.append("<h3 style=\"font-size:14px;margin:18px 0 4px\">How ").append(esc(w.y())).append(" and ").append(esc(w.x()))
                  .append(" relate, at two levels</h3><table><tr><th class=\"l\">Question</th><th class=\"l\">Compares</th><th>r</th><th>df</th><th>p</th></tr>");
                sb.append("<tr><td class=\"l\">Inside one mouse, are tumours higher in one marker also higher in the other?</td><td class=\"l\">")
                  .append(w.tumours()).append(" tumours, each against its own mouse's mean (repeated-measures correlation)</td><td>").append(n(w.r())).append("</td><td>").append(w.df()).append("</td><td>").append(p(w.p())).append("</td></tr>");
                sb.append("<tr><td class=\"l\">Within a group, do mice with a higher mean in one marker have a higher mean in the other?</td><td class=\"l\">")
                  .append(b.mice()).append(" mouse means, centred on their group mean</td><td>").append(n(b.rInGroups())).append("</td><td>").append(b.dfInGroups()).append("</td><td>").append(p(b.pInGroups())).append("</td></tr>");
                sb.append("<tr><td class=\"l\">Across all mice, ignoring group</td><td class=\"l\">")
                  .append(b.mice()).append(" mouse means; mixes in any difference between groups</td><td>").append(n(b.r())).append("</td><td>").append(b.df()).append("</td><td>").append(p(b.p())).append("</td></tr></table>");
                sb.append("<p class=\"muted\">The two levels answer different questions and can disagree. The tumour level speaks about tumour biology inside an animal; the mouse level has only as many observations as mice.</p>");
            }
        } else sb.append("<p class=\"muted\">The explorer needs two markers with values.</p>");
        sb.append(tumourTable(a));

        // 3. Mouse-level comparisons
        sb.append("<h2>3 · Group comparisons at the mouse level</h2><p class=\"muted\">Tumours are first summarised per mouse, so each mouse counts once. With ")
          .append(a.tumours.size()).append(" tumours from ").append(st.mice.size()).append(" mice, n is the number of mice.</p><div class=\"grid2\">");
        for (var o : a.outcomes) sb.append("<div>").append("<b style=\"font-size:13px\">").append(esc(o.name())).append(o.unit().isBlank() || o.unit().equals("%") ? "" : " (" + esc(o.unit().strip()) + ")").append("</b>").append(strip(o, st.groups)).append("</div>");
        sb.append("</div><div class=\"scroll\" style=\"max-height:none\"><table><tr><th class=\"l\">Outcome</th><th class=\"l\">Comparison</th><th>Mice</th><th>Mean</th><th>Difference [95% CI]</th><th>Hedges g</th><th>Mann–Whitney p</th></tr>");
        for (var o : a.outcomes)
            for (var c : o.comparisons())
                sb.append("<tr><td class=\"l\">").append(esc(o.name())).append("</td><td class=\"l\">").append(esc(c.b())).append(" vs ").append(esc(c.a()))
                  .append("</td><td>").append(c.sb().n()).append(" vs ").append(c.sa().n()).append("</td><td>").append(n(c.sb().mean())).append(" vs ").append(n(c.sa().mean()))
                  .append("</td><td>").append(s(c.diff())).append(" [").append(s(c.ciLow())).append(", ").append(s(c.ciHigh())).append("]</td><td>")
                  .append(s(c.hedgesG())).append("</td><td>").append(p(c.p())).append("</td></tr>");
        sb.append("</table></div>");

        // 4. Clustering
        sb.append("<h2>4 · How independent are the tumours?</h2><table><tr><th class=\"l\">Marker</th><th>Tumours</th><th>Mice</th><th>ICC (share of variance between mice)</th><th>Effective number of tumours</th></tr>");
        for (var c : a.clustering)
            sb.append("<tr><td class=\"l\">").append(esc(c.marker())).append("</td><td>").append(c.tumours()).append("</td><td>").append(c.mice()).append("</td><td>")
              .append(n(c.icc())).append("</td><td>").append(Double.isFinite(c.effectiveN()) ? String.format(Locale.ROOT, "%.0f", c.effectiveN()) : "—").append("</td></tr>");
        sb.append("</table><p class=\"muted\">If tumours from the same mouse resemble each other (ICC above 0), treating every tumour as independent overstates the evidence. The effective number shows what the tumours are worth for describing tumours. It does not add units for comparing groups: treatment or genotype effects are tested on the mice (n = " + st.mice.size() + " here), as in section 3.</p>");

        // 5. Mice
        sb.append("<h2>5 · Mouse registry</h2><div class=\"scroll\"><table><tr><th class=\"l\">Mouse</th><th class=\"l\">Group</th><th class=\"l\">Genotype</th><th class=\"l\">Treatment</th><th>Tumours</th><th>Total tumour area (mm²)</th>");
        for (var m : vm) sb.append("<th>").append(esc(m)).append(" mean</th>");
        sb.append("</tr>");
        for (var r : a.mice) {
            sb.append("<tr><td class=\"l\">").append(esc(r.mouse().id())).append("</td><td class=\"l\">").append(esc(r.mouse().group())).append("</td><td class=\"l\">")
              .append(esc(r.mouse().genotype())).append("</td><td class=\"l\">").append(esc(r.mouse().treatment())).append("</td><td>").append(r.tumours())
              .append("</td><td>").append(n(r.totalAreaMm2())).append("</td>");
            for (var m : vm) sb.append("<td>").append(n(r.means().getOrDefault(m, Double.NaN))).append("</td>");
            sb.append("</tr>");
        }
        sb.append("</table></div>");

        sb.append("<h2>6 · Methods</h2><p>").append(esc(methods(a))).append("</p>")
          .append("<h2>7 · Limits</h2><ul><li>Tumours linked across sections by annotation name only are flagged; a verified match (manual review or registration) should be recorded in matches.csv before cross-marker conclusions are published.</li>")
          .append("<li>The synthetic checks shipped with the tool confirm that the calculations are implemented correctly; they do not show that this model suits a particular real study.</li><li>Mouse-level means weight every mouse equally regardless of tumour count; mixed-effects models are planned for a later version.</li>")
          .append("<li>Values are taken as exported from QuPath; their dependence on analysis settings can be checked per region with Golgi Verify.</li></ul>")
          .append("<p class=\"muted\">Files: report.html, tumours.csv (one row per tumour), mice.csv (one row per mouse), comparisons.csv, checks.csv.</p>");
        sb.append(script(a));
        sb.append("</div></body></html>");
        return sb.toString();
    }

    static String methods(Analysis a) {
        var st = a.study;
        return (st.measurementMethod.isBlank() ? "Tumours were annotated and measured in QuPath and exported as annotation measurements." : st.measurementMethod.strip())
                + " Golgi Tumor Study 0.1 linked each annotation to its section, marker and mouse ("
                + st.mice.size() + " mice in " + st.groups.size() + " groups, " + a.tumours.size() + " tumours), and linked annotations of the same tumour across sections "
                + "using recorded matches (otherwise by annotation name, flagged as unverified)."
                + (st.countOutcomes ? " Tumour burden is the summed area of tumour annotations" + (st.areaMarker.isBlank() ? "" : " on the " + st.areaMarker + " section") + "." : "")
                + " Because tumours within a mouse are not independent, groups were compared at the mouse level: "
                + "tumour values were averaged per mouse and compared with the difference in means and a 95% percentile bootstrap confidence interval (10,000 resamples, fixed seed), "
                + "Hedges' g and a two-sided Mann–Whitney U test. Clustering of tumour values within mice was quantified with the one-way random-effects intraclass correlation, ICC(1), "
                + "and the design-effect effective sample size. The association between markers was estimated at two levels: within mice with repeated-measures correlation (Bakdash and Marusich, Front Psychol 2017), and between mice with the Pearson correlation of mouse means, also after centring each mouse on its group mean.";
    }

    private static void tile(StringBuilder sb, String big, String label) {
        sb.append("<div class=\"tile\"><b>").append(esc(big)).append("</b><span>").append(esc(label)).append("</span></div>");
    }

    static String legend(List<String> groups) {
        var sb = new StringBuilder("<div class=\"legend\">");
        for (int i = 0; i < groups.size(); i++)
            sb.append("<span><span class=\"ic\" style=\"background:var(--g").append(i % 8).append(")\"></span>").append(esc(groups.get(i))).append("</span>");
        return sb.append("</div>").toString();
    }

    /** Axis from 0: {top, step} with a 1/2/2.5/5 × 10^k step and about {@code target} intervals. */
    static double[] axis(double max, int target) {
        if (!(max > 0)) max = 1;
        double raw = max / target, mag = Math.pow(10, Math.floor(Math.log10(raw))), step = 10 * mag;
        for (double f : new double[]{1, 2, 2.5, 5}) if (f * mag >= raw) { step = f * mag; break; }
        return new double[]{Math.ceil(max / step - 1e-9) * step, step};
    }

    static String scatter(Analysis a, String x, String y) {
        int L = 52, T = 14, W = 480, H = 340;
        var pts = a.tumours.stream().filter(t -> t.values().containsKey(x) && t.values().containsKey(y)).toList();
        double[] ax = axis(pts.stream().mapToDouble(t -> t.values().get(x)).max().orElse(10), 5);
        double[] ay = axis(pts.stream().mapToDouble(t -> t.values().get(y)).max().orElse(10), 5);
        double mx = ax[0], my = ay[0];
        var sb = new StringBuilder("<svg role=\"img\" aria-label=\"").append(esc(y)).append(" against ").append(esc(x)).append(", one dot per tumour\" viewBox=\"0 0 ")
                .append(L + W + 16).append(' ').append(T + H + 44).append("\" width=\"100%\">");
        for (double v = 0; v <= mx + 1e-9; v += ax[1]) {
            double gx = L + W * v / mx;
            sb.append(String.format(Locale.ROOT, "<line x1=\"%.1f\" x2=\"%.1f\" y1=\"%d\" y2=\"%d\" stroke=\"var(--grid)\"/><text x=\"%.1f\" y=\"%d\" text-anchor=\"middle\" class=\"sec\">%s</text>", gx, gx, T, T + H, gx, T + H + 16, fmtAxis(v, ax[1])));
        }
        for (double v = 0; v <= my + 1e-9; v += ay[1]) {
            double gy = T + H - H * v / my;
            sb.append(String.format(Locale.ROOT, "<line x1=\"%d\" x2=\"%d\" y1=\"%.1f\" y2=\"%.1f\" stroke=\"var(--grid)\"/><text x=\"%d\" y=\"%.1f\" text-anchor=\"end\" class=\"sec\">%s</text>", L, L + W, gy, gy, L - 6, gy + 4, fmtAxis(v, ay[1])));
        }
        sb.append(String.format(Locale.ROOT, "<text x=\"%d\" y=\"%d\" text-anchor=\"middle\">%s</text><text x=\"12\" y=\"%d\" transform=\"rotate(-90 12 %d)\" text-anchor=\"middle\">%s</text>",
                L + W / 2, T + H + 36, esc(withUnit(a.study, x)), T + H / 2, T + H / 2, esc(withUnit(a.study, y))));
        int idx = 0;
        for (var t : a.tumours) {
            int i = idx++;
            if (!t.values().containsKey(x) || !t.values().containsKey(y)) continue;
            int g = a.study.groups.indexOf(t.mouse().group());
            double cx = L + W * t.values().get(x) / mx, cy = T + H - H * t.values().get(y) / my;
            sb.append(String.format(Locale.ROOT, "<circle class=\"pt\" tabindex=\"0\" data-i=\"%d\" cx=\"%.1f\" cy=\"%.1f\" r=\"5\" fill=\"var(--g%d)\" fill-opacity=\".8\" %s><title>%s · %s · %s %s · %s %s</title></circle>",
                    i, cx, cy, g % 8, t.verified() ? "stroke=\"var(--text-primary)\" stroke-width=\"1.5\"" : "stroke=\"var(--surface-1)\" stroke-width=\"1.5\"", esc(t.id()), esc(t.mouse().group()), esc(x), n(t.values().get(x)) + esc(sp(a.study.unitOf(x))), esc(y), n(t.values().get(y)) + esc(sp(a.study.unitOf(y)))));
        }
        return sb.append("</svg>").toString();
    }

    static String withUnit(Study s, String marker) { var u = s.unitOf(marker); return u.isBlank() ? marker : marker + " (" + u + ")"; }
    static String sp(String unit) { unit = unit.strip(); return unit.isBlank() || unit.equals("%") ? unit : " " + unit; }

    private static String n0(double v) { return String.format(Locale.ROOT, "%.0f", v); }

    /** Mouse-level strip plot: one dot per mouse coloured by group, group mean as a bar. */
    static String strip(Analysis.Outcome o, List<String> groups) {
        int L = 44, T = 10, colW = 130, H = 170;
        double[] ax = axis(o.perGroup().stream().flatMapToDouble(Arrays::stream).max().orElse(10), 4);
        double max = ax[0];
        int W = L + colW * groups.size() + 10;
        var sb = new StringBuilder("<svg role=\"img\" aria-label=\"").append(esc(o.name())).append(" per mouse by group\" viewBox=\"0 0 ").append(W).append(' ').append(T + H + 28).append("\" width=\"100%\">");
        for (double v = 0; v <= max + 1e-9; v += ax[1]) {
            double y = T + H - H * v / max;
            sb.append(String.format(Locale.ROOT, "<line x1=\"%d\" x2=\"%d\" y1=\"%.1f\" y2=\"%.1f\" stroke=\"var(--grid)\"/><text x=\"%d\" y=\"%.1f\" text-anchor=\"end\" class=\"sec\">%s</text>", L, W - 6, y, y, L - 6, y + 4, fmtAxis(v, ax[1])));
        }
        for (int g = 0; g < groups.size(); g++) {
            double cx = L + colW * (g + 0.5);
            var v = o.perGroup().get(g);
            var rnd = new Random(31L * g + o.name().hashCode());
            for (double x : v) {
                double y = T + H - H * x / max;
                sb.append(String.format(Locale.ROOT, "<circle cx=\"%.1f\" cy=\"%.1f\" r=\"5\" fill=\"var(--g%d)\" fill-opacity=\".8\" stroke=\"var(--surface-1)\" stroke-width=\"1.5\"><title>%s: %s%s</title></circle>",
                        cx - 34 + rnd.nextDouble() * 34, y, g % 8, esc(groups.get(g)), n(x), esc(sp(o.unit()))));
            }
            if (v.length > 0) {
                double m = Stats.mean(v), y = T + H - H * m / max;
                sb.append(String.format(Locale.ROOT, "<line x1=\"%.1f\" x2=\"%.1f\" y1=\"%.1f\" y2=\"%.1f\" stroke=\"var(--text-primary)\" stroke-width=\"3\" stroke-linecap=\"round\"><title>%s mean %s%s (n = %d mice)</title></line><text x=\"%.1f\" y=\"%.1f\" class=\"val\">%s</text>",
                        cx + 8, cx + 34, y, y, esc(groups.get(g)), n(m), esc(sp(o.unit())), v.length, cx + 38, y + 4, n(m)));
            }
            sb.append(String.format(Locale.ROOT, "<text x=\"%.1f\" y=\"%d\" text-anchor=\"middle\">%s · %d</text>", cx, T + H + 18, esc(groups.get(g)), v.length));
        }
        return sb.append("</svg>").toString();
    }

    private static String fmtAxis(double v, double step) {
        int d = 0;
        while (d < 6 && Math.abs(step * Math.pow(10, d) - Math.rint(step * Math.pow(10, d))) > 1e-6) d++;
        return String.format(Locale.ROOT, "%." + d + "f", v);
    }

    static String tumourTable(Analysis a) {
        var vm = a.study.valueMarkers();
        var sb = new StringBuilder("<p class=\"print-only muted\">The per-tumour table (" + a.tumours.size() + " rows) is in tumours.csv and in the HTML version of this report.</p><div class=\"scroll no-print\"><table><tr><th class=\"l\">Tumour</th><th class=\"l\">Mouse</th><th class=\"l\">Group</th><th>Area (mm²)</th>");
        for (var m : vm) sb.append("<th>").append(esc(withUnit(a.study, m))).append("</th>");
        sb.append("<th class=\"l\">Match</th></tr>");
        for (var t : a.tumours) {
            sb.append("<tr><td class=\"l\">").append(esc(t.id())).append("</td><td class=\"l\">").append(esc(t.mouse().id())).append("</td><td class=\"l\">")
              .append(esc(t.mouse().group())).append("</td><td>").append(String.format(Locale.ROOT, "%.3f", t.areaMm2())).append("</td>");
            for (var m : vm) sb.append("<td>").append(n(t.values().getOrDefault(m, Double.NaN))).append("</td>");
            sb.append("<td class=\"l\">").append(t.verified() ? "Verified" : "Name only").append("</td></tr>");
        }
        return sb.append("</table></div>").toString();
    }

    /** Embedded tumour data and the click handler for the explorer's detail panel. */
    static String script(Analysis a) {
        var sb = new StringBuilder("<script>const T=[");
        for (var t : a.tumours) {
            sb.append("{id:").append(js(t.id())).append(",mouse:").append(js(t.mouse().id())).append(",group:").append(js(t.mouse().group()))
              .append(",treat:").append(js(t.mouse().treatment())).append(",area:").append(js(String.format(Locale.ROOT, "%.3f", t.areaMm2())))
              .append(",verified:").append(t.verified()).append(",s:[");
            for (var s : t.sections().values())
                sb.append("{m:").append(js(s.section().marker())).append(",img:").append(js(s.section().image())).append(",name:").append(js(s.name()))
                  .append(",oid:").append(js(s.objectId())).append(",v:").append(js(n(s.value()))).append(",how:").append(js(s.method())).append("},");
            sb.append("]},");
        }
        sb.append("];").append("""
            const D=document.getElementById('detail');
            const e=s=>String(s).replace(/[&<>"]/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
            function show(i){const t=T[i];let h=`<b>${e(t.id)}</b><div class="muted">${e(t.mouse)} · ${e(t.group)}${t.treat?' · '+e(t.treat):''} · area ${e(t.area)} mm² · ${t.verified?'verified match':'linked by name only'}</div><table><tr><th class="l">Section</th><th class="l">Image / annotation</th><th>Value</th></tr>`;
            for(const s of t.s)h+=`<tr><td class="l">${e(s.m)}</td><td class="l">${e(s.img)}<br><span class="muted">${e(s.name)} · ${e(s.how)}</span></td><td>${e(s.v)}</td></tr>`;
            const f=t.s[0];h+=`</table><p class="muted" style="margin:8px 0 2px">Open ${e(f.img)} in your QuPath project, then run in the Script editor:</p><pre>def o = getAllObjects().find { it.getID().toString() == '${e(f.oid)}' }
            selectObjects(o)
            getCurrentViewer().setCenterPixelLocation(o.getROI().getCentroidX(), o.getROI().getCentroidY())</pre>`;D.innerHTML=h;}
            document.querySelectorAll('circle.pt').forEach(c=>{c.addEventListener('click',()=>show(+c.dataset.i));c.addEventListener('keydown',ev=>{if(ev.key==='Enter'||ev.key===' '){ev.preventDefault();show(+c.dataset.i)}})});
            </script>""");
        return sb.toString();
    }

    private static String js(String s) {
        var sb = new StringBuilder("\"");
        for (char c : (s == null ? "" : s).toCharArray()) {
            if (c == '"' || c == '\\') sb.append('\\').append(c);
            else if (c == '<') sb.append("\\u003c");
            else if (c < 0x20) sb.append(String.format("\\u%04x", (int) c));
            else sb.append(c);
        }
        return sb.append('"').toString();
    }
}
