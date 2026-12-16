package com.dzleague.app.ui.common;

import android.content.Context;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.model.EventType;
import com.dzleague.app.model.FavoriteType;
import com.dzleague.app.model.Match;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchEvent;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.model.Player;
import com.dzleague.app.ui.match.MatchFragment;

import java.util.List;
import java.util.Map;

/** Construction homogène des cartes de match sur tous les écrans. */
public final class MatchItems {

    private MatchItems() {}

    public static FeedItem card(FeedFragment screen, MatchDetails d, FavoriteSet favorites, boolean showCompetition) {
        Context c = screen.requireContext();
        AppContainer app = AppContainer.get(c);
        Match m = d.match;
        FeedItem item = FeedItem.match(d);
        String stage = m.stage == null ? "" : m.stage;
        item.subtitle = showCompetition && d.championship != null ? d.championship.name + " • " + stage : stage;
        if (m.status == MatchStatus.FINISHED && !m.resultValidated) {
            item.subtitle = c.getString(R.string.result_pending);
        } else if (m.note != null && (m.status == MatchStatus.POSTPONED || m.status == MatchStatus.CANCELLED)) {
            item.subtitle = m.note;
        }
        item.actionLabel = c.getString(m.status == MatchStatus.FINISHED ? R.string.summary : R.string.details);
        item.highlighted = favorites != null && favorites.concernsMatch(m.id, m.championshipId, m.homeTeamId, m.awayTeamId);
        item.showStar = true;
        item.starred = favorites != null && favorites.has(FavoriteType.MATCH, m.id);
        item.onStar = () -> app.favorites.toggle(FavoriteType.MATCH, m.id);
        item.onClick = () -> screen.open(MatchFragment.newInstance(m.id));
        return item;
    }

    /** Buteurs d'une équipe dans un match, ex : « 42' Benali, 68' Kaddour (p) ». */
    public static String scorers(Context c, List<MatchEvent> events, long matchId, long teamId,
                                 long opponentId, Map<Long, Player> players) {
        StringBuilder sb = new StringBuilder();
        if (events == null) return "";
        for (MatchEvent e : events) {
            if (e.matchId != matchId || e.type == null || !e.type.isGoal()) continue;
            boolean forTeam = (e.type == EventType.OWN_GOAL) ? e.teamId == opponentId : e.teamId == teamId;
            if (!forTeam) continue;
            if (sb.length() > 0) sb.append(", ");
            Player p = e.playerId == null || players == null ? null : players.get(e.playerId);
            sb.append(e.minute).append("' ").append(p == null ? c.getString(R.string.unknown_player) : p.lastName);
            if (e.type == EventType.PENALTY_GOAL) sb.append(" (").append(c.getString(R.string.penalty_short)).append(")");
            if (e.type == EventType.OWN_GOAL) sb.append(" (").append(c.getString(R.string.own_goal_short)).append(")");
        }
        return sb.toString();
    }
}
