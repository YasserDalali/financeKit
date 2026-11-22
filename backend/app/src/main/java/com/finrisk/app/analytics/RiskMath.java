package com.finrisk.app.analytics;

import java.util.List;

/** Pure statistics on daily simple returns. 252 trading days a year. */
public final class RiskMath {
    public static final int YEAR = 252;

    private RiskMath() {}

    public static double mean(double[] x) {
        double s = 0;
        for (double v : x) s += v;
        return x.length == 0 ? 0 : s / x.length;
    }

    public static double cov(double[] a, double[] b) {
        double ma = mean(a), mb = mean(b), s = 0;
        for (int i = 0; i < a.length; i++) s += (a[i] - ma) * (b[i] - mb);
        return a.length < 2 ? 0 : s / (a.length - 1);
    }

    public static double stdev(double[] x) { return Math.sqrt(cov(x, x)); }

    public static double annualVol(double[] x) { return stdev(x) * Math.sqrt(YEAR); }

    public static Double corr(double[] a, double[] b) {
        double sa = stdev(a), sb = stdev(b);
        return sa == 0 || sb == 0 ? null : cov(a, b) / (sa * sb);
    }

    public static double beta(double[] asset, double[] bench) {
        double vb = cov(bench, bench);
        return vb == 0 ? 0 : cov(asset, bench) / vb;
    }

    /** Compound annual return from daily returns. */
    public static double annualReturn(double[] r) {
        double g = 0;
        for (double v : r) g += Math.log1p(v);
        return r.length == 0 ? 0 : Math.expm1(g / r.length * YEAR);
    }

    /** Drawdown path (0 or negative) of the value index built from the returns. */
    public static double[] drawdowns(double[] r) {
        double v = 1, peak = 1;
        double[] dd = new double[r.length];
        for (int i = 0; i < r.length; i++) {
            v *= 1 + r[i];
            peak = Math.max(peak, v);
            dd[i] = v / peak - 1;
        }
        return dd;
    }

    public static double min(double[] x) {
        double m = 0;
        for (double v : x) m = Math.min(m, v);
        return m;
    }

    /** Annualised downside deviation below a 0 target. */
    public static double downsideDeviation(double[] r) {
        double s = 0;
        for (double v : r) if (v < 0) s += v * v;
        return r.length == 0 ? 0 : Math.sqrt(s / r.length) * Math.sqrt(YEAR);
    }

    /** Weighted sum of the aligned return series, day by day. */
    public static double[] combine(List<double[]> series, double[] weights) {
        double[] out = new double[series.isEmpty() ? 0 : series.get(0).length];
        for (int k = 0; k < series.size(); k++) for (int i = 0; i < out.length; i++) out[i] += weights[k] * series.get(k)[i];
        return out;
    }

    /** OLS y = a + X b by the normal equations. Returns {a, b1..bk, r2} or null when singular or too short. */
    public static double[] ols(double[] y, double[][] x) {
        int n = y.length, k = x.length + 1;
        if (n <= k + 2) return null;
        double[][] a = new double[k][k + 1];
        for (int i = 0; i < n; i++) {
            double[] row = new double[k];
            row[0] = 1;
            for (int j = 1; j < k; j++) row[j] = x[j - 1][i];
            for (int p = 0; p < k; p++) {
                for (int q = 0; q < k; q++) a[p][q] += row[p] * row[q];
                a[p][k] += row[p] * y[i];
            }
        }
        for (int c = 0; c < k; c++) { // Gauss-Jordan with partial pivoting
            int piv = c;
            for (int r = c + 1; r < k; r++) if (Math.abs(a[r][c]) > Math.abs(a[piv][c])) piv = r;
            if (Math.abs(a[piv][c]) < 1e-12) return null;
            double[] t = a[c]; a[c] = a[piv]; a[piv] = t;
            for (int r = 0; r < k; r++) {
                if (r == c) continue;
                double f = a[r][c] / a[c][c];
                for (int q = c; q <= k; q++) a[r][q] -= f * a[c][q];
            }
        }
        double[] out = new double[k + 1];
        for (int c = 0; c < k; c++) out[c] = a[c][k] / a[c][c];
        double my = mean(y), ssTot = 0, ssRes = 0;
        for (int i = 0; i < n; i++) {
            double fit = out[0];
            for (int j = 1; j < k; j++) fit += out[j] * x[j - 1][i];
            ssRes += (y[i] - fit) * (y[i] - fit);
            ssTot += (y[i] - my) * (y[i] - my);
        }
        out[k] = ssTot == 0 ? 0 : 1 - ssRes / ssTot;
        return out;
    }
}
