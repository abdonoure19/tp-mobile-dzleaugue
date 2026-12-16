package com.dzleague.app.domain;

import com.dzleague.app.model.EventType;

import java.util.ArrayList;
import java.util.List;

/**
 * Règles disciplinaires appliquées à la validation d'un résultat :
 *  - carton rouge : 1 match de suspension ;
 *  - chaque 3e carton jaune cumulé dans la compétition : 1 match de suspension.
 */
public final class DisciplineRules {

    public static final int YELLOW_THRESHOLD = 3;

    private DisciplineRules() {}

    public static final class Decision {
        public final long playerId;
        public final long teamId;
        public final int matches;
        public final String reason;

        Decision(long playerId, long teamId, int matches, String reason) {
            this.playerId = playerId;
            this.teamId = teamId;
            this.matches = matches;
            this.reason = reason;
        }
    }

    /**
     * @param matchEvents       événements du match validé
     * @param previousEvents    événements des matchs déjà validés de la compétition (hors ce match)
     */
    public static List<Decision> evaluate(List<EventInput> matchEvents, List<EventInput> previousEvents) {
        List<Decision> decisions = new ArrayList<>();
        for (EventInput e : matchEvents) {
            if (e.type == EventType.RED_CARD && e.playerId != 0) {
                decisions.add(new Decision(e.playerId, e.teamId, 1, "Carton rouge"));
            }
        }
        for (EventInput e : matchEvents) {
            if (e.type != EventType.YELLOW_CARD || e.playerId == 0) continue;
            if (alreadyHandled(decisions, e.playerId)) continue;
            int before = countYellow(previousEvents, e.playerId);
            int now = before + countYellow(matchEvents, e.playerId);
            if (now / YELLOW_THRESHOLD > before / YELLOW_THRESHOLD) {
                decisions.add(new Decision(e.playerId, e.teamId, 1,
                        "Cumul de " + YELLOW_THRESHOLD + " cartons jaunes"));
            }
        }
        return decisions;
    }

    private static boolean alreadyHandled(List<Decision> decisions, long playerId) {
        for (Decision d : decisions) if (d.playerId == playerId && d.reason.startsWith("Cumul")) return true;
        return false;
    }

    private static int countYellow(List<EventInput> events, long playerId) {
        int n = 0;
        for (EventInput e : events) if (e.type == EventType.YELLOW_CARD && e.playerId == playerId) n++;
        return n;
    }
}
