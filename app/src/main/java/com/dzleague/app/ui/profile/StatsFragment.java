package com.dzleague.app.ui.profile;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.dzleague.app.R;
import com.dzleague.app.domain.EventInput;
import com.dzleague.app.domain.PlayerStat;
import com.dzleague.app.domain.PlayerStatsCalculator;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchEvent;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Registration;
import com.dzleague.app.model.Team;
import com.dzleague.app.ui.championship.ChampionshipFragment;
import com.dzleague.app.ui.common.FeedFragment;
import com.dzleague.app.ui.common.FeedItem;
import com.dzleague.app.ui.player.PlayerFragment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Tableau de bord : statistiques globales et éléments à traiter. */
public class StatsFragment extends FeedFragment {

    private LiveData<Integer> leagues, users, teamCount, playerCount;
    private LiveData<List<Championship>> championships;
    private LiveData<List<MatchDetails>> matches;
    private LiveData<List<MatchEvent>> events;
    private LiveData<List<Registration>> pending;
    private LiveData<List<Team>> teams;
    private LiveData<List<Player>> players;

    @Override
    protected void onReady(@NonNull View view, @Nullable Bundle savedInstanceState) {
        setTitle(R.string.global_stats);
        users = app.session.userCount();
        teamCount = app.teams.teamCount();
        playerCount = app.teams.playerCount();
        championships = app.competitions.championships();
        matches = app.matches.all();
        events = app.matches.allValidatedEvents();
        pending = app.competitions.pendingRegistrations();
        teams = app.teams.teams();
        players = app.teams.allPlayers();
        for (LiveData<?> d : new LiveData<?>[]{users, teamCount, playerCount, championships, matches, events, pending, teams, players}) {
            observe(d);
        }
    }

    private static String n(LiveData<Integer> d) {
        return d.getValue() == null ? "0" : String.valueOf(d.getValue());
    }

    @Override
    protected List<FeedItem> build() {
        List<FeedItem> items = new ArrayList<>();
        List<MatchDetails> all = matches.getValue() == null ? new ArrayList<>() : matches.getValue();
        int validated = 0, live = 0, toValidate = 0, goals = 0;
        for (MatchDetails d : all) {
            if (d.match.resultValidated) {
                validated++;
                goals += d.match.homeScore + d.match.awayScore;
            }
            if (d.match.status == MatchStatus.LIVE) live++;
            if (d.match.status == MatchStatus.FINISHED && !d.match.resultValidated) toValidate++;
        }
        int champCount = championships.getValue() == null ? 0 : championships.getValue().size();

        FeedItem hero = FeedItem.of(FeedItem.HERO);
        hero.title = getString(R.string.global_stats);
        hero.subtitle = getString(R.string.global_stats_sub);
        hero.icon = R.drawable.ic_bar_chart;
        hero.stats = new String[]{String.valueOf(champCount), getString(R.string.championships),
                n(teamCount), getString(R.string.stat_teams), n(playerCount), getString(R.string.stat_players)};
        items.add(hero);
        items.add(FeedItem.info(getString(R.string.users_count), n(users)));
        items.add(FeedItem.info(getString(R.string.matches_total), String.valueOf(all.size())));
        items.add(FeedItem.info(getString(R.string.matches_validated), String.valueOf(validated)));
        items.add(FeedItem.info(getString(R.string.matches_live), String.valueOf(live)));
        FeedItem tv = FeedItem.info(getString(R.string.matches_to_validate), String.valueOf(toValidate));
        tv.highlighted = toValidate > 0;
        items.add(tv);
        items.add(FeedItem.info(getString(R.string.goals_total), String.valueOf(goals)));
        if (validated > 0) {
            items.add(FeedItem.info(getString(R.string.goals_average), String.format(java.util.Locale.FRANCE, "%.2f", goals / (double) validated)));
        }

        Map<Long, Team> teamById = new HashMap<>();
        if (teams.getValue() != null) for (Team t : teams.getValue()) teamById.put(t.id, t);
        Map<Long, Championship> champById = new HashMap<>();
        if (championships.getValue() != null) for (Championship c : championships.getValue()) champById.put(c.id, c);

        List<Registration> regs = pending.getValue();
        items.add(section(R.string.pending_registrations_title));
        if (regs == null || regs.isEmpty()) {
            items.add(emptyItem(R.drawable.ic_check, R.string.pending_none, 0));
        } else {
            for (Registration r : regs) {
                Team t = teamById.get(r.teamId);
                Championship c = champById.get(r.championshipId);
                FeedItem row = FeedItem.row(t == null ? "?" : t.name, c == null ? "" : c.name);
                row.team = t;
                row.badge = getString(R.string.reg_pending);
                row.highlighted = true;
                if (c != null) row.onClick = () -> open(ChampionshipFragment.newInstance(c.id));
                items.add(row);
            }
        }

        List<EventInput> inputs = new ArrayList<>();
        if (events.getValue() != null) {
            for (MatchEvent e : events.getValue()) inputs.add(new EventInput(e.matchId, e.type, e.teamId, e.playerId == null ? 0 : e.playerId));
        }
        List<PlayerStat> top = PlayerStatsCalculator.topScorers(inputs, 5);
        if (!top.isEmpty()) {
            Map<Long, Player> playerById = new HashMap<>();
            if (players.getValue() != null) for (Player p : players.getValue()) playerById.put(p.id, p);
            items.add(section(R.string.top_scorers_all));
            for (PlayerStat s : top) {
                Player p = playerById.get(s.playerId);
                Team t = teamById.get(s.teamId);
                FeedItem row = FeedItem.row(p == null ? getString(R.string.unknown_player) : p.fullName(), t == null ? "" : t.name);
                row.team = t;
                row.trailing = String.valueOf(s.goals);
                if (p != null) row.onClick = () -> open(PlayerFragment.newInstance(p.id));
                items.add(row);
            }
        }
        return items;
    }
}
