package com.dzleague.app.domain;

import com.dzleague.app.model.TiebreakRule;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Calcule un classement à partir des résultats VALIDÉS (dans l'ordre chronologique).
 * Départage après les points selon {@link TiebreakRule} ; dernier recours : identifiant d'équipe
 * (ordre stable, l'interface affiche alors les équipes ex aequo au même rang de points).
 */
public final class StandingsCalculator {

    private enum Criterion { GOAL_DIFFERENCE, GOALS_FOR, HEAD_TO_HEAD }

    private StandingsCalculator() {}

    public static List<StandingRow> compute(Collection<Long> teamIds, List<MatchResult> results, PointsRules rules) {
        Map<Long, StandingRow> rows = new LinkedHashMap<>();
        for (Long id : teamIds) rows.put(id, new StandingRow(id));
        for (MatchResult r : results) {
            StandingRow home = rows.get(r.homeId);
            StandingRow away = rows.get(r.awayId);
            if (home == null || away == null) continue; // équipe hors groupe / retirée
            apply(home, r.homeGoals, r.awayGoals, rules);
            apply(away, r.awayGoals, r.homeGoals, rules);
        }
        List<StandingRow> list = new ArrayList<>(rows.values());
        list.sort((a, b) -> Integer.compare(b.points, a.points));

        List<Criterion> criteria = new ArrayList<>();
        if (rules.tiebreak == TiebreakRule.HEAD_TO_HEAD_FIRST) {
            criteria.add(Criterion.HEAD_TO_HEAD);
            criteria.add(Criterion.GOAL_DIFFERENCE);
            criteria.add(Criterion.GOALS_FOR);
        } else {
            criteria.add(Criterion.GOAL_DIFFERENCE);
            criteria.add(Criterion.GOALS_FOR);
            criteria.add(Criterion.HEAD_TO_HEAD);
        }

        List<StandingRow> ordered = new ArrayList<>();
        for (List<StandingRow> block : splitBy(list, r -> r.points)) {
            ordered.addAll(breakTies(block, criteria, 0, results, rules));
        }
        for (int i = 0; i < ordered.size(); i++) ordered.get(i).rank = i + 1;
        return ordered;
    }

    private static void apply(StandingRow row, int scored, int conceded, PointsRules rules) {
        row.played++;
        row.goalsFor += scored;
        row.goalsAgainst += conceded;
        if (scored > conceded) {
            row.won++;
            row.points += rules.win;
            row.addForm('V');
        } else if (scored == conceded) {
            row.drawn++;
            row.points += rules.draw;
            row.addForm('N');
        } else {
            row.lost++;
            row.points += rules.loss;
            row.addForm('D');
        }
    }

    private static List<StandingRow> breakTies(List<StandingRow> block, List<Criterion> criteria, int index,
                                               List<MatchResult> results, PointsRules rules) {
        if (block.size() <= 1) return block;
        if (index >= criteria.size()) {
            List<StandingRow> copy = new ArrayList<>(block);
            copy.sort(Comparator.comparingLong(r -> r.teamId));
            return copy;
        }
        Criterion criterion = criteria.get(index);
        final Map<Long, int[]> keys = new LinkedHashMap<>();
        if (criterion == Criterion.HEAD_TO_HEAD) {
            Set<Long> ids = new HashSet<>();
            for (StandingRow r : block) ids.add(r.teamId);
            List<MatchResult> mutual = new ArrayList<>();
            for (MatchResult m : results) {
                if (ids.contains(m.homeId) && ids.contains(m.awayId)) mutual.add(m);
            }
            Map<Long, StandingRow> mini = new LinkedHashMap<>();
            for (Long id : ids) mini.put(id, new StandingRow(id));
            for (MatchResult m : mutual) {
                apply(mini.get(m.homeId), m.homeGoals, m.awayGoals, rules);
                apply(mini.get(m.awayId), m.awayGoals, m.homeGoals, rules);
            }
            for (StandingRow r : block) {
                StandingRow h = mini.get(r.teamId);
                keys.put(r.teamId, new int[]{h.points, h.goalDifference(), h.goalsFor});
            }
        } else {
            for (StandingRow r : block) {
                int v = criterion == Criterion.GOAL_DIFFERENCE ? r.goalDifference() : r.goalsFor;
                keys.put(r.teamId, new int[]{v});
            }
        }
        List<StandingRow> sorted = new ArrayList<>(block);
        sorted.sort((a, b) -> compareDesc(keys.get(a.teamId), keys.get(b.teamId)));
        List<StandingRow> out = new ArrayList<>();
        for (List<StandingRow> sub : splitBy(sorted, r -> keys.get(r.teamId))) {
            out.addAll(breakTies(sub, criteria, index + 1, results, rules));
        }
        return out;
    }

    private static int compareDesc(int[] a, int[] b) {
        for (int i = 0; i < a.length; i++) {
            if (a[i] != b[i]) return Integer.compare(b[i], a[i]);
        }
        return 0;
    }

    private interface Key { Object of(StandingRow r); }

    private static List<List<StandingRow>> splitBy(List<StandingRow> sorted, Key key) {
        List<List<StandingRow>> blocks = new ArrayList<>();
        List<StandingRow> current = null;
        Object last = null;
        for (StandingRow r : sorted) {
            Object k = key.of(r);
            boolean same = current != null && (k instanceof int[]
                    ? java.util.Arrays.equals((int[]) k, (int[]) last) : k.equals(last));
            if (!same) {
                current = new ArrayList<>();
                blocks.add(current);
            }
            current.add(r);
            last = k;
        }
        return blocks;
    }

    /** Meilleures défenses : moins de buts encaissés (à matchs joués > 0), puis moins de matchs. */
    public static List<StandingRow> bestDefenses(List<StandingRow> table) {
        List<StandingRow> list = new ArrayList<>();
        for (StandingRow r : table) if (r.played > 0) list.add(r);
        list.sort((a, b) -> {
            int c = Integer.compare(a.goalsAgainst, b.goalsAgainst);
            return c != 0 ? c : Integer.compare(b.played, a.played);
        });
        return list;
    }
}
