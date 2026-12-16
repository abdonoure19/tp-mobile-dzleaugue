package com.dzleague.app.ui.match;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.dzleague.app.R;
import com.dzleague.app.domain.RolePolicy;
import com.dzleague.app.model.EventType;
import com.dzleague.app.model.Favorite;
import com.dzleague.app.model.FavoriteType;
import com.dzleague.app.model.League;
import com.dzleague.app.model.Match;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchEvent;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.model.Player;
import com.dzleague.app.ui.championship.ChampionshipFragment;
import com.dzleague.app.ui.common.FavoriteSet;
import com.dzleague.app.ui.common.FeedFragment;
import com.dzleague.app.ui.common.FeedItem;
import com.dzleague.app.ui.common.FormDialog;
import com.dzleague.app.ui.common.Labels;
import com.dzleague.app.ui.team.TeamFragment;
import com.dzleague.app.util.LiveDataUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Détail d'un match : score, statut, événements et actions de l'organisateur. */
public class MatchFragment extends FeedFragment {

    private static final String ARG_ID = "id";
    private long matchId;
    private LiveData<MatchDetails> details;
    private LiveData<List<MatchEvent>> events;
    private LiveData<League> league;
    private LiveData<List<Player>> homePlayers, awayPlayers;
    private LiveData<List<Favorite>> favorites;

    public static MatchFragment newInstance(long id) {
        MatchFragment f = new MatchFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_ID, id);
        f.setArguments(b);
        return f;
    }

    @Override
    protected void onReady(@NonNull View view, @Nullable Bundle savedInstanceState) {
        matchId = requireArguments().getLong(ARG_ID);
        details = app.matches.details(matchId);
        events = app.matches.events(matchId);
        league = LiveDataUtils.switchMap(details,
                d -> app.competitions.league(d == null || d.championship == null ? 0 : d.championship.leagueId));
        homePlayers = LiveDataUtils.switchMap(details, d -> app.teams.players(d == null ? 0 : d.match.homeTeamId));
        awayPlayers = LiveDataUtils.switchMap(details, d -> app.teams.players(d == null ? 0 : d.match.awayTeamId));
        favorites = app.favorites.all();
        observe(details);
        observe(events);
        observe(league);
        observe(homePlayers);
        observe(awayPlayers);
        observe(favorites);
        enableTicker(30_000);
    }

    @Override
    protected List<FeedItem> build() {
        List<FeedItem> items = new ArrayList<>();
        MatchDetails d = details.getValue();
        if (d == null || d.home == null || d.away == null) {
            setTitle(R.string.loading);
            return items;
        }
        Match m = d.match;
        FavoriteSet fav = new FavoriteSet(favorites.getValue());
        League l = league.getValue();
        boolean manager = l != null && RolePolicy.canManageLeague(actor(), l.organizerId == null ? 0 : l.organizerId);
        setTitle(d.home.shortName + " - " + d.away.shortName);
        setSubtitle(d.championship == null ? null : d.championship.name);
        setStar(true, fav.has(FavoriteType.MATCH, m.id), () -> app.favorites.toggle(FavoriteType.MATCH, m.id));
        setMenu(buildMenu(d, manager));

        FeedItem header = FeedItem.of(FeedItem.MATCH_HEADER);
        header.match = d;
        header.subtitle = (d.championship == null ? "" : d.championship.name + " • ") + (m.stage == null ? "" : m.stage);
        header.onHome = () -> open(TeamFragment.newInstance(m.homeTeamId));
        header.onAway = () -> open(TeamFragment.newInstance(m.awayTeamId));
        items.add(header);

        if (manager) addManagerActions(items, d);
        if (m.status == MatchStatus.FINISHED && !m.resultValidated) {
            items.add(FeedItem.banner(getString(R.string.result_pending_note)));
        }

        // ---- événements
        Map<Long, Player> players = new HashMap<>();
        if (homePlayers.getValue() != null) for (Player p : homePlayers.getValue()) players.put(p.id, p);
        if (awayPlayers.getValue() != null) for (Player p : awayPlayers.getValue()) players.put(p.id, p);
        items.add(section(R.string.match_events));
        List<MatchEvent> list = events.getValue();
        if (list == null || list.isEmpty()) {
            items.add(emptyItem(R.drawable.ic_soccer, m.isPlayedOrLive() ? R.string.events_empty : R.string.events_not_started, 0));
        } else {
            boolean editable = manager && !m.resultValidated;
            for (MatchEvent e : list) {
                FeedItem row = FeedItem.of(FeedItem.EVENT);
                row.event = e;
                row.highlighted = e.teamId == m.homeTeamId;
                row.title = describe(e, players);
                if (editable) {
                    row.onClick = () -> FormDialog.confirm(requireContext(), getString(R.string.event_delete),
                            row.title, () -> app.matches.deleteEvent(e.id, done(R.string.deleted)));
                }
                items.add(row);
            }
        }

        // ---- informations
        items.add(section(R.string.tab_info));
        items.add(FeedItem.info(getString(R.string.field_status), Labels.status(requireContext(), m.status)));
        if (d.championship != null) {
            FeedItem comp = FeedItem.info(getString(R.string.field_competition), d.championship.name);
            comp.highlighted = true;
            comp.onClick = () -> open(ChampionshipFragment.newInstance(d.championship.id));
            items.add(comp);
        }
        if (m.stage != null) items.add(FeedItem.info(getString(R.string.field_stage), m.stage));
        items.add(FeedItem.info(getString(R.string.field_stadium), m.stadium));
        if (m.winnerTeamId != null && m.homeScore == m.awayScore) {
            items.add(FeedItem.info(getString(R.string.field_shootout_winner),
                    m.winnerTeamId == m.homeTeamId ? d.home.name : d.away.name));
        }
        return items;
    }

    private String describe(MatchEvent e, Map<Long, Player> players) {
        Player p = e.playerId == null ? null : players.get(e.playerId);
        String name = p == null ? getString(R.string.unknown_player) : p.shortName();
        switch (e.type) {
            case SUBSTITUTION: {
                Player in = e.relatedPlayerId == null ? null : players.get(e.relatedPlayerId);
                return getString(R.string.sub_desc, in == null ? getString(R.string.unknown_player) : in.shortName(), name);
            }
            case OWN_GOAL: return name + " (" + getString(R.string.own_goal_short) + ")";
            case PENALTY_GOAL: return name + " (" + getString(R.string.penalty_short) + ")";
            default: return name;
        }
    }

    /** Actions principales visibles selon le statut (organisateur / administrateur). */
    private void addManagerActions(List<FeedItem> items, MatchDetails d) {
        Match m = d.match;
        switch (m.status) {
            case SCHEDULED:
                items.add(FeedItem.action(getString(R.string.match_start), R.drawable.ic_play_arrow,
                        () -> app.matches.start(m.id, done(R.string.match_started))));
                break;
            case LIVE:
                items.add(FeedItem.action(getString(R.string.event_new), R.drawable.ic_add,
                        () -> MatchForms.addEvent(requireContext(), d, homePlayers.getValue(), awayPlayers.getValue())));
                items.add(FeedItem.action(getString(R.string.match_finish), R.drawable.ic_check,
                        () -> FormDialog.confirm(requireContext(), getString(R.string.match_finish),
                                getString(R.string.match_finish_msg), () -> app.matches.finish(m.id, done(R.string.match_finished)))));
                break;
            case FINISHED:
                if (!m.resultValidated) {
                    items.add(FeedItem.action(getString(R.string.match_validate), R.drawable.ic_check,
                            () -> MatchForms.validate(requireContext(), d)));
                    items.add(FeedItem.action(getString(R.string.event_new), R.drawable.ic_add,
                            () -> MatchForms.addEvent(requireContext(), d, homePlayers.getValue(), awayPlayers.getValue())));
                }
                break;
            case POSTPONED:
                items.add(FeedItem.action(getString(R.string.match_reschedule), R.drawable.ic_calendar,
                        () -> MatchForms.reschedule(requireContext(), m)));
                break;
            default:
                break;
        }
    }

    private List<MenuAction> buildMenu(MatchDetails d, boolean manager) {
        List<MenuAction> menu = new ArrayList<>();
        Match m = d.match;
        menu.add(new MenuAction(getString(R.string.open_team_named, d.home.name), () -> open(TeamFragment.newInstance(m.homeTeamId))));
        menu.add(new MenuAction(getString(R.string.open_team_named, d.away.name), () -> open(TeamFragment.newInstance(m.awayTeamId))));
        if (!manager) return menu;
        if (m.status == MatchStatus.SCHEDULED || m.status == MatchStatus.POSTPONED || m.status == MatchStatus.CANCELLED) {
            menu.add(new MenuAction(getString(R.string.match_reschedule), () -> MatchForms.reschedule(requireContext(), m)));
        }
        if (m.status == MatchStatus.SCHEDULED || m.status == MatchStatus.LIVE) {
            menu.add(new MenuAction(getString(R.string.match_postpone), () -> MatchForms.postpone(requireContext(), m, false)));
        }
        if (m.status != MatchStatus.FINISHED && m.status != MatchStatus.CANCELLED) {
            menu.add(new MenuAction(getString(R.string.match_cancel), () -> MatchForms.postpone(requireContext(), m, true)));
        }
        if ((m.status == MatchStatus.LIVE || m.status == MatchStatus.FINISHED) && !m.resultValidated) {
            boolean hasGoalEvents = false;
            if (events.getValue() != null) for (MatchEvent e : events.getValue()) if (e.type.isGoal()) hasGoalEvents = true;
            if (!hasGoalEvents) menu.add(new MenuAction(getString(R.string.match_score), () -> MatchForms.score(requireContext(), m)));
        }
        if (m.resultValidated) {
            menu.add(new MenuAction(getString(R.string.match_reopen), () -> FormDialog.confirm(requireContext(),
                    getString(R.string.match_reopen), getString(R.string.match_reopen_msg),
                    () -> app.matches.reopen(m.id, done(R.string.match_reopened)))));
        }
        return menu;
    }
}
