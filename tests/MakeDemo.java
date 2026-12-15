package golgi.study;

import java.nio.file.*;
import java.util.*;

/**
 * Writes a SYNTHETIC demo study shaped like QuPath annotation exports: 12 mice (6 KP, 6 KPCic), 10–20 tumours each,
 * H&E, Ki-67 and pERK sections per mouse. Built-in truth: KPCic pERK ~20 points lower, Ki-67 similar, mouse-to-mouse
 * variation, and inside each mouse tumours with more pERK proliferate more. Also plants a few data problems.
 */
public final class MakeDemo {
    public static void main(String[] a) throws Exception {
        var dir = Path.of(a.length > 0 ? a[0] : "demo");
        Files.createDirectories(dir);
        var rnd = new Random(2026);
        var mice = new StringBuilder("mouse,group,genotype,treatment,timepoint\n");
        var sections = new StringBuilder("image,mouse,block,section,marker,value_column,unit\n");
        var he = new StringBuilder("Image\tObject ID\tName\tClass\tParent\tROI\tCentroid X µm\tCentroid Y µm\tArea µm^2\tPerimeter µm\n");
        var ki = new StringBuilder("Image\tObject ID\tName\tClass\tParent\tROI\tCentroid X µm\tCentroid Y µm\tArea µm^2\tNum Detections\tNum Negative\tNum Positive\tPositive %\n");
        var pe = new StringBuilder("Image\tObject ID\tName\tClass\tParent\tROI\tCentroid X µm\tCentroid Y µm\tArea µm^2\tpERK: Positive area µm^2\tpERK: Positive %\n");
        var matches = new StringBuilder("mouse,bio_tumour,image,annotation,method,confidence\n");
        for (var g : new String[]{"KP", "KPCic"})
            for (int m = 1; m <= 6; m++) {
                String id = g + "-" + String.format("%02d", m);
                mice.append(id).append(',').append(g).append(',').append(g.equals("KP") ? "Kras G12D; Trp53 fl/fl" : "Kras G12D; Trp53 fl/fl; Cic fl/fl")
                    .append(",AdCre,16 weeks\n");
                String[] img = {id + "_HE.svs", id + "_Ki67.svs", id + "_pERK.svs"};
                sections.append(img[0]).append(',').append(id).append(",B1,S01,H&E,,\n");
                sections.append(img[1]).append(',').append(id).append(",B1,S02,Ki-67,Positive %,%\n");
                sections.append(img[2]).append(',').append(id).append(",B1,S03,pERK,pERK: Positive %,%\n");
                double mouseKi = rnd.nextGaussian() * 3, mousePe = rnd.nextGaussian() * 6;
                int n = 10 + rnd.nextInt(11);
                for (int t = 1; t <= n; t++) {
                    String name = String.format("T%02d", t);
                    double x = 500 + rnd.nextDouble() * 9000, y = 500 + rnd.nextDouble() * 7000;
                    double area = Math.exp(10.5 + rnd.nextGaussian() * 0.9);
                    double latent = rnd.nextGaussian();
                    double perk = clamp((g.equals("KP") ? 72 : 52) + mousePe + 12 * latent + rnd.nextGaussian() * 8);
                    double ki67 = clamp(17 + mouseKi + 3.5 * latent + rnd.nextGaussian() * 4);
                    int cells = (int) (area / 60);
                    int pos = (int) Math.round(cells * ki67 / 100);
                    he.append(String.join("\t", img[0], uuid(rnd), name, "Tumor", "Lung", "Polygon", f(x), f(y), f(area), f(4 * Math.sqrt(area)))).append('\n');
                    ki.append(String.join("\t", img[1], uuid(rnd), name, "Tumor", "Lung", "Polygon", f(x + 3), f(y - 2), f(area * 0.97),
                            "" + cells, "" + (cells - pos), "" + pos, f(100.0 * pos / cells))).append('\n');
                    // Planted problem: one tumour of KPCic-04 was not annotated on the pERK section.
                    if (!(id.equals("KPCic-04") && t == 3))
                        pe.append(String.join("\t", img[2], uuid(rnd), name, "Tumor", "Lung", "Polygon", f(x - 4), f(y + 5), f(area * 1.02),
                                f(area * perk / 100), f(perk))).append('\n');
                    // Mice KP-01 and KPCic-01 were matched by a pathologist across sections.
                    if (m == 1)
                        for (var im : img) matches.append(id).append(',').append(id).append('/').append(name).append(',').append(im).append(',')
                                .append(name).append(",pathologist review,high\n");
                }
            }
        // Planted problems: a stray image not in the registry, and an unnamed tumour.
        ki.append(String.join("\t", "KP-07_Ki67.svs", uuid(rnd), "T01", "Tumor", "Lung", "Polygon", "100", "100", "30000", "500", "400", "100", "20")).append('\n');
        ki.append(String.join("\t", "KP-02_Ki67.svs", uuid(rnd), "", "Tumor", "Lung", "Polygon", "200", "200", "25000", "400", "330", "70", "17.5")).append('\n');
        Files.writeString(dir.resolve("mice.csv"), mice);
        Files.writeString(dir.resolve("sections.csv"), sections);
        Files.writeString(dir.resolve("he.tsv"), he);
        Files.writeString(dir.resolve("ki67.tsv"), ki);
        Files.writeString(dir.resolve("perk.tsv"), pe);
        Files.writeString(dir.resolve("matches.csv"), matches);
        Files.writeString(dir.resolve("study.properties"), """
            title=SYNTHETIC demo: Ki-67 and pERK in KP vs KPCic lung tumours
            note=SYNTHETIC data generated by tests/MakeDemo.java to show the workflow. It imitates QuPath annotation exports of 12 mice; no real animal was measured. Built-in truth: pERK about 20 points lower in KPCic, Ki-67 similar, and within each mouse higher pERK goes with higher Ki-67.
            mice=mice.csv
            sections=sections.csv
            measurements=he.tsv,ki67.tsv,perk.tsv
            matches=matches.csv
            tumour_class=Tumor
            area_marker=H&E
            """);
        System.out.println("Wrote synthetic demo study to " + dir);
    }

    static double clamp(double v) { return Math.max(0.5, Math.min(99.5, v)); }
    static String f(double v) { return String.format(Locale.ROOT, "%.2f", v); }
    static String uuid(Random r) { return new UUID(r.nextLong(), r.nextLong()).toString(); }
}
