package com.dzleague.app.domain;

import com.dzleague.app.model.EventType;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class PlayerStatsCalculator {

    private PlayerStatsCalculator() {}

    public static Map<Long, PlayerStat> aggregate(List<EventInput> events) {
        Map<Long, PlayerStat> stats = new HashMap<>();
        Map<Long, Set<Long>> matchesByPlayer = new HashMap<>();
        for (EventInput e : events) {
            if (e.playerId == 0 || e.type == null) continue;
            PlayerStat s = stats.get(e.playerId);
            if (s == null) {
                s = new PlayerStat(e.playerId);
                stats.put(e.playerId, s);
            }
            s.teamId = e.teamId;
            Set<Long> played = matchesByPlayer.get(e.playerId);
            if (played == null) {
                played = new HashSet<>();
                matchesByPlayer.put(e.playerId, played);
            }
            played.add(e.matchId);
            switch (e.type) {
                case GOAL: s.goals++; break;
                case PENALTY_GOAL: s.goals++; s.penalties++; break;
                case OWN_GOAL: s.ownGoals++; break;
                case YELLOW_CARD: s.yellow++; break;
                case RED_CARD: s.red++; break;
                default: break;
            }
        }
        for (Map.Entry<Long, Set<Long>> entry : matchesByPlayer.entrySet()) {
            stats.get(entry.getKey()).appearances = entry.getValue().size();
        }
        return stats;
    }

    /** Meilleurs buteurs (buts > 0), départagés par le moins de penalties. */
    public static List<PlayerStat> topScorers(List<EventInput> events, int limit) {
        List<PlayerStat> list = new ArrayList<>();
        for (PlayerStat s : aggregate(events).values()) if (s.goals > 0) list.add(s);
        list.sort((a, b) -> {
            int c = Integer.compare(b.goals, a.goals);
            if (c != 0) return c;
            c = Integer.compare(a.penalties, b.penalties);
            return c != 0 ? c : Long.compare(a.playerId, b.playerId);
        });
        return list.size() > limit ? new ArrayList<>(list.subList(0, limit)) : list;
    }

    /** Joueurs les plus sanctionnés (cartons rouges puis jaunes). */
    public static List<PlayerStat> mostCarded(List<EventInput> events, int limit) {
        List<PlayerStat> list = new ArrayList<>();
        for (PlayerStat s : aggregate(events).values()) if (s.yellow + s.red > 0) list.add(s);
        list.sort((a, b) -> {
            int c = Integer.compare(b.red, a.red);
            return c != 0 ? c : Integer.compare(b.yellow, a.yellow);
        });
        return list.size() > limit ? new ArrayList<>(list.subList(0, limit)) : list;
    }

    static boolean isCard(EventType t) {
        return t == EventType.YELLOW_CARD || t == EventType.RED_CARD;
    }
}
