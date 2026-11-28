package com.finrisk.app.analytics;

import com.finrisk.api.model.MonteCarloResponse;
import com.finrisk.api.model.OverlapPair;

import java.util.List;

/** Exposes the risk lens' shared computations to the risk-profile fit card without duplicating them. */
public final class RiskControllerAccess {
    private RiskControllerAccess() {}

    public static MonteCarloResponse monteCarlo(double[] hist, double start, int horizon, int paths) {
        return RiskController.monteCarlo(hist, start, horizon, paths, new MonteCarloResponse());
    }

    public static List<OverlapPair> pairs(Analytics.LookThrough lt) { return RiskController.pairs(lt); }

    public static Double avgCorrelation(Analytics.Returns r) { return RiskController.avgCorrelation(r); }
}
