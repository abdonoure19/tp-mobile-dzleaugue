package com.dzleague.app.ui.championship;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import com.dzleague.app.util.LiveDataUtils;

import com.dzleague.app.AppContainer;
import com.dzleague.app.domain.EventInput;
import com.dzleague.app.domain.MatchResult;
import com.dzleague.app.domain.PlayerStat;
import com.dzleague.app.domain.PlayerStatsCalculator;
import com.dzleague.app.domain.PointsRules;
import com.dzleague.app.domain.StandingRow;
import com.dzleague.app.domain.StandingsCalculator;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.Favorite;
import com.dzleague.app.model.League;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchEvent;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Registration;
import com.dzleague.app.model.RegistrationStatus;
import com.dzleague.app.model.Sanction;
import com.dzleague.app.model.Team;

import java.util.ArrayList;
import java.util.List;
import java.util.TreeSet;

/** Données d'un championnat et calculs dérivés (classements, statistiques). */
public class ChampionshipViewModel extends AndroidViewModel {

    public static final int TAB_INFO = 0, TAB_TEAMS = 1, TAB_CALENDAR = 2, TAB_STANDINGS = 3, TAB_STATS = 4,
            TAB_DISCIPLINE = 5;

    public int tab = TAB_INFO;
    private long id = -1;
    private final AppContainer app;

    public LiveData<Championship> championship;
    public LiveData<League> league;
    public LiveData<List<Registration>> registrations;
    public LiveData<List<Team>> teams;
    public LiveData<List<MatchDetails>> matches;
    public LiveData<List<MatchEvent>> events;
    public LiveData<List<Sanction>> sanctions;
    public LiveData<List<Player>> players;
    public LiveData<List<Favorite>> favorites;

    public ChampionshipViewModel(@NonNull Application application) {
        super(application);
        app = AppContainer.get(application);
    }

    public void init(long championshipId) {
        if (id == championshipId) return;
        id = championshipId;
        championship = app.competitions.championship(id);
        league = LiveDataUtils.switchMap(championship, c -> app.competitions.league(c == null ? 0 : c.leagueId));
        registrations = app.competitions.registrations(id);
        teams = app.teams.teams();
        matches = app.matches.byChampionship(id);
        events = app.matches.validatedEvents(id);
        sanctions = app.matches.sanctions(id);
        players = app.teams.allPlayers();
        favorites = app.favorites.all();
    }

    public List<Long> approvedTeamIds(String group) {
        List<Long> ids = new ArrayList<>();
        List<Registration> regs = registrations.getValue();
        if (regs == null) return ids;
        for (Registration r : regs) {
            if (r.status != RegistrationStatus.APPROVED) continue;
            if (group == null || group.equals(r.groupName)) ids.add(r.teamId);
        }
        return ids;
    }

    public TreeSet<String> groups() {
        TreeSet<String> set = new TreeSet<>();
        List<Registration> regs = registrations.getValue();
        if (regs != null) for (Registration r : regs) if (r.groupName != null) set.add(r.groupName);
        return set;
    }

    /** Classement (général ou d'un groupe) calculé à partir des seuls résultats validés. */
    public List<StandingRow> standings(String group) {
        Championship c = championship.getValue();
        List<MatchResult> results = new ArrayList<>();
        List<MatchDetails> list = matches.getValue();
        if (list != null) {
            for (MatchDetails d : list) {
                if (!d.match.resultValidated || d.match.knockout) continue;
                if (group != null && !group.equals(d.match.groupName)) continue;
                results.add(new MatchResult(d.match.homeTeamId, d.match.awayTeamId, d.match.homeScore, d.match.awayScore));
            }
        }
        PointsRules rules = c == null ? PointsRules.standard()
                : new PointsRules(c.pointsWin, c.pointsDraw, c.pointsLoss, c.tiebreak);
        return StandingsCalculator.compute(approvedTeamIds(group), results, rules);
    }

    public List<EventInput> eventInputs() {
        List<EventInput> inputs = new ArrayList<>();
        List<MatchEvent> list = events.getValue();
        if (list != null) {
            for (MatchEvent e : list) inputs.add(new EventInput(e.matchId, e.type, e.teamId, e.playerId == null ? 0 : e.playerId));
        }
        return inputs;
    }

    public List<PlayerStat> topScorers() {
        return PlayerStatsCalculator.topScorers(eventInputs(), 10);
    }

    public List<PlayerStat> mostCarded() {
        return PlayerStatsCalculator.mostCarded(eventInputs(), 10);
    }

    public int validatedCount() {
        int n = 0;
        List<MatchDetails> list = matches.getValue();
        if (list != null) for (MatchDetails d : list) if (d.match.resultValidated) n++;
        return n;
    }

    public int totalGoals() {
        int n = 0;
        List<MatchDetails> list = matches.getValue();
        if (list != null) for (MatchDetails d : list) if (d.match.resultValidated) n += d.match.homeScore + d.match.awayScore;
        return n;
    }
}
