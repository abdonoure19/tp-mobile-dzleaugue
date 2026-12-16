package com.dzleague.app.domain;

import static org.junit.Assert.assertEquals;

import com.dzleague.app.data.demo.SeasonData;
import com.dzleague.app.model.TiebreakRule;

import org.junit.Test;

import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Le classement calculé sur les 240 résultats réels doit être le classement final officiel. */
public class RealSeasonTest {

    /** club, gagnés, nuls, perdus, buts pour, buts contre, points. */
    private static final String[] OFFICIAL = {
            "MCA 20 5 5 41 18 65", "JSS 16 7 7 40 26 55", "CRB 14 11 5 47 24 53", "MCO 14 7 9 36 31 49",
            "JSK 11 12 7 40 31 45", "OA 12 9 9 34 31 45", "USMK 12 8 10 37 37 44", "CSC 11 10 9 35 30 43",
            "ESBA 11 10 9 41 39 43", "USMA 8 15 7 34 29 39", "ESS 10 9 11 33 36 39", "MBR 9 9 12 30 35 36",
            "ASO 9 7 14 26 31 34", "PAC 7 3 20 35 54 24", "ESM 4 7 19 18 52 19", "MCEB 2 11 17 17 40 17"};

    @Test
    public void computedTableMatchesOfficialFinalTable() throws Exception {
        List<SeasonData.Row> rows = SeasonData.read(new InputStreamReader(
                new FileInputStream("src/main/assets/ligue1_2025_2026.csv"), StandardCharsets.UTF_8));
        assertEquals(240, rows.size());
        Map<String, Long> ids = new HashMap<>();
        Map<Long, String> names = new HashMap<>();
        List<MatchResult> results = new ArrayList<>();
        for (SeasonData.Row r : rows) {
            for (String club : new String[]{r.home, r.away}) {
                if (!ids.containsKey(club)) {
                    ids.put(club, ids.size() + 1L);
                    names.put(ids.get(club), club);
                }
            }
            results.add(new MatchResult(ids.get(r.home), ids.get(r.away), r.homeGoals, r.awayGoals));
        }
        List<StandingRow> table = StandingsCalculator.compute(ids.values(), results,
                new PointsRules(3, 1, 0, TiebreakRule.GOAL_DIFFERENCE_FIRST));
        assertEquals(OFFICIAL.length, table.size());
        for (int i = 0; i < OFFICIAL.length; i++) {
            StandingRow r = table.get(i);
            assertEquals(OFFICIAL[i], names.get(r.teamId) + " " + r.won + " " + r.drawn + " " + r.lost + " "
                    + r.goalsFor + " " + r.goalsAgainst + " " + r.points);
        }
    }
}
