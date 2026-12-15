package golgi.study;

import java.nio.file.*;
import java.time.Instant;

/** {@code java -jar golgi-tumor-study.jar study.properties out/} */
public final class Main {
    private Main() {}

    public static void main(String[] a) throws Exception {
        if (a.length < 2) {
            System.err.println("usage: java -jar golgi-tumor-study.jar <study.properties> <out-dir>");
            System.exit(2);
        }
        var study = Study.load(Path.of(a[0]));
        var analysis = new Analysis(study);
        var out = Path.of(a[1]);
        Files.createDirectories(out);
        Files.writeString(out.resolve("tumours.csv"), analysis.tumoursCsv());
        Files.writeString(out.resolve("mice.csv"), analysis.miceCsv());
        Files.writeString(out.resolve("comparisons.csv"), analysis.comparisonsCsv());
        var checks = new StringBuilder("level,issue,where\n");
        for (var i : study.issues) checks.append(Csv.cell(i.level())).append(',').append(Csv.cell(i.what())).append(',').append(Csv.cell(i.where())).append('\n');
        Files.writeString(out.resolve("checks.csv"), checks);
        Files.writeString(out.resolve("report.html"), Report.html(analysis, Instant.now().toString()));
        long errors = study.issues.stream().filter(i -> i.level().equals("error")).count();
        System.out.printf("%d mice, %d tumours, %d images; %d errors, %d warnings → %s%n", study.mice.size(), analysis.tumours.size(),
                study.byImage.size(), errors, study.issues.size() - errors, out.resolve("report.html"));
    }
}
