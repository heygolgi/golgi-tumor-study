package golgi.study;

import java.util.*;

/** Small, dependency-free statistics for group comparisons in service reports. */
final class Stats {
    private Stats() {}

    record Summary(int n, double mean, double sd, double median, double q1, double q3, double min, double max) {}

    record Comparison(String a, String b, Summary sa, Summary sb, double diff, double ciLow, double ciHigh,
                      double hedgesG, double u, double p) {}

    static Summary summary(double[] v) {
        if (v.length == 0) return new Summary(0, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN, Double.NaN);
        double[] s = v.clone();
        Arrays.sort(s);
        double mean = mean(s);
        return new Summary(s.length, mean, sd(s, mean), quantile(s, .5), quantile(s, .25), quantile(s, .75), s[0], s[s.length - 1]);
    }

    static double mean(double[] v) {
        double t = 0;
        for (double x : v) t += x;
        return t / v.length;
    }

    static double sd(double[] v, double mean) {
        if (v.length < 2) return Double.NaN;
        double t = 0;
        for (double x : v) t += (x - mean) * (x - mean);
        return Math.sqrt(t / (v.length - 1));
    }

    /** Linear interpolation between order statistics (type 7, as R's default). Input must be sorted. */
    static double quantile(double[] sorted, double q) {
        double h = (sorted.length - 1) * q;
        int lo = (int) Math.floor(h), hi = (int) Math.ceil(h);
        return sorted[lo] + (h - lo) * (sorted[hi] - sorted[lo]);
    }

    /** b minus a: mean difference with a percentile bootstrap CI (fixed seed), Hedges g and Mann–Whitney U. */
    static Comparison compare(String a, double[] va, String b, double[] vb, int resamples, long seed) {
        var sa = summary(va);
        var sb = summary(vb);
        double diff = sb.mean() - sa.mean();
        var rnd = new Random(seed);
        double[] boot = new double[resamples];
        for (int i = 0; i < resamples; i++) boot[i] = resampleMean(vb, rnd) - resampleMean(va, rnd);
        Arrays.sort(boot);
        double pooled = Math.sqrt(((sa.n() - 1) * sa.sd() * sa.sd() + (sb.n() - 1) * sb.sd() * sb.sd()) / (sa.n() + sb.n() - 2));
        double j = 1 - 3.0 / (4 * (sa.n() + sb.n()) - 9);
        double[] mw = mannWhitney(va, vb);
        return new Comparison(a, b, sa, sb, diff, quantile(boot, .025), quantile(boot, .975), diff / pooled * j, mw[0], mw[1]);
    }

    private static double resampleMean(double[] v, Random rnd) {
        double t = 0;
        for (int i = 0; i < v.length; i++) t += v[rnd.nextInt(v.length)];
        return t / v.length;
    }

    /** Two-sided Mann–Whitney U (normal approximation with tie and continuity correction). Returns {U of b, p}. */
    static double[] mannWhitney(double[] a, double[] b) {
        int n1 = a.length, n2 = b.length, n = n1 + n2;
        double[][] all = new double[n][2];
        for (int i = 0; i < n1; i++) all[i] = new double[]{a[i], 0};
        for (int i = 0; i < n2; i++) all[n1 + i] = new double[]{b[i], 1};
        Arrays.sort(all, Comparator.comparingDouble(x -> x[0]));
        double rankB = 0, ties = 0;
        for (int i = 0; i < n; ) {
            int k = i;
            while (k + 1 < n && all[k + 1][0] == all[i][0]) k++;
            double rank = (i + k) / 2.0 + 1;
            int t = k - i + 1;
            ties += (double) t * t * t - t;
            for (int m = i; m <= k; m++) if (all[m][1] == 1) rankB += rank;
            i = k + 1;
        }
        double u = rankB - n2 * (n2 + 1) / 2.0;
        double mu = n1 * n2 / 2.0;
        double sigma = Math.sqrt(n1 * n2 / 12.0 * ((n + 1) - ties / ((double) n * (n - 1))));
        if (sigma == 0) return new double[]{u, 1};
        double z = (Math.abs(u - mu) - 0.5) / sigma;
        return new double[]{u, Math.min(1, 2 * (1 - phi(Math.max(0, z))))};
    }

    /** Two-sided p for Student's t with {@code df} degrees of freedom: I_{df/(df+t²)}(df/2, 1/2). */
    static double tTwoSided(double t, double df) {
        return betaRegularized(df / (df + t * t), df / 2, 0.5);
    }

    /** Regularized incomplete beta I_x(a, b) by Lentz's continued fraction (Numerical Recipes 6.4). */
    static double betaRegularized(double x, double a, double b) {
        if (x <= 0) return 0;
        if (x >= 1) return 1;
        double lnFront = lnGamma(a + b) - lnGamma(a) - lnGamma(b) + a * Math.log(x) + b * Math.log(1 - x);
        if (x > (a + 1) / (a + b + 2)) return 1 - Math.exp(lnFront) * betaCf(1 - x, b, a) / b;
        return Math.exp(lnFront) * betaCf(x, a, b) / a;
    }

    private static double betaCf(double x, double a, double b) {
        double tiny = 1e-300, c = 1, d = 1 - (a + b) * x / (a + 1);
        if (Math.abs(d) < tiny) d = tiny;
        d = 1 / d;
        double h = d;
        for (int m = 1; m <= 300; m++) {
            int m2 = 2 * m;
            double aa = m * (b - m) * x / ((a + m2 - 1) * (a + m2));
            d = 1 + aa * d; if (Math.abs(d) < tiny) d = tiny;
            c = 1 + aa / c; if (Math.abs(c) < tiny) c = tiny;
            d = 1 / d; h *= d * c;
            aa = -(a + m) * (a + b + m) * x / ((a + m2) * (a + m2 + 1));
            d = 1 + aa * d; if (Math.abs(d) < tiny) d = tiny;
            c = 1 + aa / c; if (Math.abs(c) < tiny) c = tiny;
            d = 1 / d;
            double del = d * c;
            h *= del;
            if (Math.abs(del - 1) < 1e-14) break;
        }
        return h;
    }

    /** Lanczos approximation (g = 7, n = 9). */
    static double lnGamma(double x) {
        double[] g = {0.99999999999980993, 676.5203681218851, -1259.1392167224028, 771.32342877765313,
                -176.61502916214059, 12.507343278686905, -0.13857109526572012, 9.9843695780195716e-6, 1.5056327351493116e-7};
        if (x < 0.5) return Math.log(Math.PI / Math.abs(Math.sin(Math.PI * x))) - lnGamma(1 - x);
        x -= 1;
        double s = g[0];
        for (int i = 1; i < 9; i++) s += g[i] / (x + i);
        double t = x + 7.5;
        return 0.5 * Math.log(2 * Math.PI) + (x + 0.5) * Math.log(t) - t + Math.log(s);
    }

    /** Standard normal CDF (Abramowitz–Stegun 7.1.26 via erf), accurate to ~1e-7. */
    static double phi(double z) {
        double x = Math.abs(z) / Math.sqrt(2), t = 1 / (1 + 0.3275911 * x);
        double erf = 1 - (((((1.061405429 * t - 1.453152027) * t) + 1.421413741) * t - 0.284496736) * t + 0.254829592) * t * Math.exp(-x * x);
        return z >= 0 ? (1 + erf) / 2 : (1 - erf) / 2;
    }
}
