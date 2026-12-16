package com.dzleague.app.domain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Version provisoire : aucune statistique. Le calcul arrive à l'étape E. */
public final class PlayerStatsCalculator {

    private PlayerStatsCalculator() {}

    public static Map<Long, PlayerStat> aggregate(List<EventInput> events) {
        return new HashMap<>();
    }

    public static List<PlayerStat> topScorers(List<EventInput> events, int limit) {
        return new ArrayList<>();
    }

    public static List<PlayerStat> mostCarded(List<EventInput> events, int limit) {
        return new ArrayList<>();
    }
}
