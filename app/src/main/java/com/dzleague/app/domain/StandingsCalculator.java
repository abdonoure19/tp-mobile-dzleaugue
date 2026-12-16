package com.dzleague.app.domain;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/** Version provisoire : équipes sans points. Le calcul du classement arrive à l'étape E. */
public final class StandingsCalculator {

    private StandingsCalculator() {}

    public static List<StandingRow> compute(Collection<Long> teamIds, List<MatchResult> results, PointsRules rules) {
        List<StandingRow> table = new ArrayList<>();
        for (Long id : teamIds) {
            StandingRow row = new StandingRow(id);
            row.rank = table.size() + 1;
            table.add(row);
        }
        return table;
    }

    public static List<StandingRow> bestDefenses(List<StandingRow> table) {
        return new ArrayList<>();
    }
}
