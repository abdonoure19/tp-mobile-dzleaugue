package com.dzleague.app.domain;

import java.util.List;

/** Score d'un match déduit de ses événements (un but contre son camp compte pour l'adversaire). */
public final class ScoreCalculator {

    private ScoreCalculator() {}

    public static int[] fromEvents(long homeTeamId, long awayTeamId, List<EventInput> events) {
        int home = 0, away = 0;
        for (EventInput e : events) {
            if (e.type == null || !e.type.isGoal()) continue;
            boolean byHome = e.teamId == homeTeamId;
            boolean byAway = e.teamId == awayTeamId;
            if (!byHome && !byAway) continue;
            boolean own = e.type == com.dzleague.app.model.EventType.OWN_GOAL;
            if (byHome != own) home++; else away++;
        }
        return new int[]{home, away};
    }
}
