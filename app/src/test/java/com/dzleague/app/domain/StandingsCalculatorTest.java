package com.dzleague.app.domain;

import static org.junit.Assert.assertEquals;

import com.dzleague.app.model.TiebreakRule;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class StandingsCalculatorTest {

    private static final List<Long> TEAMS = Arrays.asList(1L, 2L, 3L, 4L);

    @Test
    public void countsPlayedWonDrawnLostAndPoints() {
        List<MatchResult> results = Arrays.asList(
                new MatchResult(1, 2, 2, 0),
                new MatchResult(3, 4, 1, 1),
                new MatchResult(2, 3, 0, 3));
        List<StandingRow> table = StandingsCalculator.compute(TEAMS, results, PointsRules.standard());

        StandingRow first = table.get(0);
        assertEquals(3L, first.teamId);          // 4 pts, +3
        assertEquals(4, first.points);
        assertEquals(2, first.played);
        assertEquals(1, first.won);
        assertEquals(1, first.drawn);
        assertEquals(4, first.goalsFor);
        assertEquals(1, first.goalsAgainst);
        assertEquals("NV", first.form.toString());

        StandingRow second = table.get(1);
        assertEquals(1L, second.teamId);         // 3 pts
        StandingRow last = table.get(3);
        assertEquals(2L, last.teamId);           // 0 pt, -5
        assertEquals(2, last.lost);
        assertEquals(-5, last.goalDifference());
        assertEquals(4, last.rank);
    }

    @Test
    public void customPointsRulesAreApplied() {
        List<MatchResult> results = Arrays.asList(new MatchResult(1, 2, 1, 1), new MatchResult(3, 4, 2, 1));
        PointsRules rules = new PointsRules(2, 1, 0, TiebreakRule.GOAL_DIFFERENCE_FIRST);
        List<StandingRow> table = StandingsCalculator.compute(TEAMS, results, rules);
        assertEquals(3L, table.get(0).teamId);
        assertEquals(2, table.get(0).points);
        assertEquals(1, table.get(1).points);
    }

    @Test
    public void goalDifferenceFirstVersusHeadToHeadFirst() {
        // 1 et 2 à égalité de points (3). 2 a battu 1, mais 1 a une meilleure différence générale.
        List<MatchResult> results = Arrays.asList(
                new MatchResult(2, 1, 1, 0),
                new MatchResult(1, 3, 5, 0),
                new MatchResult(2, 4, 0, 1),
                new MatchResult(3, 4, 0, 0));
        // points : 1=3 (+4), 2=3 (0), 4=4, 3=1
        List<StandingRow> gd = StandingsCalculator.compute(TEAMS,
                results, new PointsRules(3, 1, 0, TiebreakRule.GOAL_DIFFERENCE_FIRST));
        assertEquals(4L, gd.get(0).teamId);
        assertEquals(1L, gd.get(1).teamId);
        assertEquals(2L, gd.get(2).teamId);

        List<StandingRow> h2h = StandingsCalculator.compute(TEAMS,
                results, new PointsRules(3, 1, 0, TiebreakRule.HEAD_TO_HEAD_FIRST));
        assertEquals(4L, h2h.get(0).teamId);
        assertEquals(2L, h2h.get(1).teamId);
        assertEquals(1L, h2h.get(2).teamId);
    }

    @Test
    public void goalsForBreaksEqualGoalDifference() {
        List<MatchResult> results = Arrays.asList(new MatchResult(1, 3, 3, 2), new MatchResult(2, 4, 1, 0));
        List<StandingRow> table = StandingsCalculator.compute(TEAMS, results, PointsRules.standard());
        assertEquals(1L, table.get(0).teamId); // +1 avec 3 buts
        assertEquals(2L, table.get(1).teamId); // +1 avec 1 but
    }

    @Test
    public void ignoresResultsOfUnknownTeamsAndKeepsTeamsWithoutMatches() {
        List<MatchResult> results = Arrays.asList(new MatchResult(1, 99, 4, 0));
        List<StandingRow> table = StandingsCalculator.compute(TEAMS, results, PointsRules.standard());
        assertEquals(4, table.size());
        for (StandingRow r : table) assertEquals(0, r.played);
    }

    @Test
    public void bestDefensesSortedByGoalsConceded() {
        List<MatchResult> results = Arrays.asList(new MatchResult(1, 2, 0, 0), new MatchResult(3, 4, 3, 2));
        List<StandingRow> table = StandingsCalculator.compute(TEAMS, results, PointsRules.standard());
        List<StandingRow> defenses = StandingsCalculator.bestDefenses(table);
        assertEquals(0, defenses.get(0).goalsAgainst);
        assertEquals(3, defenses.get(3).goalsAgainst);
    }
}
