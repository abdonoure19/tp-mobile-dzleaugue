package com.dzleague.app.data.repository;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.domain.DisciplineRules;
import com.dzleague.app.domain.EventInput;
import com.dzleague.app.domain.ScoreCalculator;
import com.dzleague.app.model.Match;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchEvent;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.model.NotificationType;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Sanction;
import com.dzleague.app.model.SanctionType;
import com.dzleague.app.model.Team;

import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;

/** Matchs : programmation, direct, événements, validation des résultats. */
public class MatchRepository extends BaseRepository {

    public MatchRepository(AppContainer app) {
        super(app);
    }

    public LiveData<List<MatchDetails>> all() { return db.matches().observeAllDetails(); }
    public LiveData<List<MatchDetails>> between(long start, long end) { return db.matches().observeDetailsBetween(start, end); }
    public LiveData<List<MatchDetails>> byChampionship(long id) { return db.matches().observeDetailsByChampionship(id); }
    public LiveData<List<MatchDetails>> byTeam(long teamId) { return db.matches().observeDetailsByTeam(teamId); }
    public LiveData<MatchDetails> details(long id) { return db.matches().observeDetails(id); }
    public LiveData<Integer> liveCount() { return db.matches().observeLiveCount(); }
    public LiveData<Integer> matchCount() { return db.matches().observeCount(); }
    public LiveData<List<MatchEvent>> events(long matchId) { return db.events().observeByMatch(matchId); }
    public LiveData<List<MatchEvent>> validatedEvents(long championshipId) { return db.events().observeValidatedByChampionship(championshipId); }
    public LiveData<List<MatchEvent>> liveEvents() { return db.events().observeLive(); }
    public LiveData<List<MatchEvent>> allValidatedEvents() { return db.events().observeAllValidated(); }
    public LiveData<List<MatchEvent>> playerEvents(long playerId) { return db.events().observeValidatedByPlayer(playerId); }
    public LiveData<List<Sanction>> sanctions(long championshipId) { return db.sanctions().observeByChampionship(championshipId); }
    public LiveData<List<Sanction>> playerSanctions(long playerId) { return db.sanctions().observeByPlayer(playerId); }

    private Match requireManagedMatch(long matchId) {
        Match m = db.matches().get(matchId);
        if (m == null) throw fail(R.string.err_not_found);
        requireChampionshipManager(m.championshipId);
        return m;
    }

    private String title(Match m) {
        Team h = db.teams().get(m.homeTeamId);
        Team a = db.teams().get(m.awayTeamId);
        return (h == null ? "?" : h.name) + " - " + (a == null ? "?" : a.name);
    }

    // ------------------------------------------------------------ programmation

    public void reschedule(long matchId, long kickoff, String stadium, Callback cb) {
        execute(cb, () -> {
            Match m = requireManagedMatch(matchId);
            if (m.status == MatchStatus.FINISHED || m.status == MatchStatus.LIVE) throw fail(R.string.err_match_state);
            if (kickoff <= 0) throw fail(R.string.err_required);
            m.kickoff = kickoff;
            if (stadium != null && !stadium.trim().isEmpty()) m.stadium = stadium.trim();
            m.status = MatchStatus.SCHEDULED;
            m.note = null;
            db.matches().update(m);
            String when = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(new Date(kickoff));
            app.notifications.publishForMatch(m, NotificationType.SCHEDULE_CHANGE, str(R.string.notif_rescheduled),
                    title(m) + " • " + when + " • " + m.stadium);
            app.reminders.rescheduleAllSync();
        });
    }

    public void postpone(long matchId, String reason, Callback cb) {
        execute(cb, () -> {
            Match m = requireManagedMatch(matchId);
            if (m.status == MatchStatus.FINISHED || m.status == MatchStatus.CANCELLED) throw fail(R.string.err_match_state);
            m.status = MatchStatus.POSTPONED;
            m.note = reason;
            db.matches().update(m);
            app.notifications.publishForMatch(m, NotificationType.SCHEDULE_CHANGE, str(R.string.notif_postponed),
                    title(m) + (reason == null || reason.isEmpty() ? "" : " • " + reason));
            app.reminders.rescheduleAllSync();
        });
    }

    public void cancel(long matchId, String reason, Callback cb) {
        execute(cb, () -> {
            Match m = requireManagedMatch(matchId);
            if (m.status == MatchStatus.FINISHED || m.resultValidated) throw fail(R.string.err_match_state);
            m.status = MatchStatus.CANCELLED;
            m.note = reason;
            db.matches().update(m);
            app.notifications.publishForMatch(m, NotificationType.SCHEDULE_CHANGE, str(R.string.notif_cancelled),
                    title(m) + (reason == null || reason.isEmpty() ? "" : " • " + reason));
            app.reminders.rescheduleAllSync();
        });
    }

    // ------------------------------------------------------------ direct

    public void start(long matchId, Callback cb) {
        execute(cb, () -> {
            Match m = requireManagedMatch(matchId);
            if (m.status != MatchStatus.SCHEDULED) throw fail(R.string.err_match_state);
            m.status = MatchStatus.LIVE;
            m.startedAt = System.currentTimeMillis();
            m.homeScore = 0;
            m.awayScore = 0;
            db.matches().update(m);
            app.notifications.publishForMatch(m, NotificationType.INFO, str(R.string.notif_kickoff), title(m));
        });
    }

    public void finish(long matchId, Callback cb) {
        execute(cb, () -> {
            Match m = requireManagedMatch(matchId);
            if (m.status != MatchStatus.LIVE) throw fail(R.string.err_match_state);
            m.status = MatchStatus.FINISHED;
            db.matches().update(m);
        });
    }

    /** Saisie directe du score (sans détail des buteurs). */
    public void setScore(long matchId, int home, int away, Callback cb) {
        execute(cb, () -> {
            Match m = requireManagedMatch(matchId);
            if (m.resultValidated || (m.status != MatchStatus.LIVE && m.status != MatchStatus.FINISHED)) {
                throw fail(R.string.err_match_state);
            }
            if (home < 0 || away < 0 || home > 99 || away > 99) throw fail(R.string.err_score);
            for (MatchEvent e : db.events().getByMatch(matchId)) {
                if (e.type.isGoal()) throw fail(R.string.err_score_from_events);
            }
            m.homeScore = home;
            m.awayScore = away;
            db.matches().update(m);
        });
    }

    public void addEvent(MatchEvent event, Callback cb) {
        execute(cb, () -> {
            Match m = requireManagedMatch(event.matchId);
            if (m.resultValidated || (m.status != MatchStatus.LIVE && m.status != MatchStatus.FINISHED)) {
                throw fail(R.string.err_match_state);
            }
            if (event.teamId != m.homeTeamId && event.teamId != m.awayTeamId) throw fail(R.string.err_event_team);
            if (event.minute < 1 || event.minute > 130) throw fail(R.string.err_minute);
            if (event.playerId != null) {
                Player p = db.players().get(event.playerId);
                if (p == null || p.teamId != event.teamId) throw fail(R.string.err_event_player);
            }
            event.createdAt = System.currentTimeMillis();
            db.runInTransaction(() -> {
                db.events().insert(event);
                if (event.type.isGoal()) recomputeScore(m);
            });
            if (event.type.isGoal()) {
                app.notifications.publishForMatch(m, NotificationType.INFO, str(R.string.notif_goal),
                        title(m) + " • " + m.homeScore + " - " + m.awayScore + " (" + event.minute + "')");
            }
        });
    }

    public void deleteEvent(long eventId, Callback cb) {
        execute(cb, () -> {
            MatchEvent e = db.events().get(eventId);
            if (e == null) throw fail(R.string.err_not_found);
            Match m = requireManagedMatch(e.matchId);
            if (m.resultValidated) throw fail(R.string.err_match_state);
            db.runInTransaction(() -> {
                db.events().delete(e);
                if (e.type.isGoal()) recomputeScore(m);
            });
        });
    }

    private void recomputeScore(Match m) {
        List<EventInput> inputs = new ArrayList<>();
        for (MatchEvent e : db.events().getByMatch(m.id)) inputs.add(toInput(e));
        int[] score = ScoreCalculator.fromEvents(m.homeTeamId, m.awayTeamId, inputs);
        m.homeScore = score[0];
        m.awayScore = score[1];
        db.matches().update(m);
    }

    static EventInput toInput(MatchEvent e) {
        return new EventInput(e.matchId, e.type, e.teamId, e.playerId == null ? 0 : e.playerId);
    }

    // ------------------------------------------------------------ validation

    /**
     * Valide le résultat : il entre dans le classement et les statistiques, les sanctions
     * automatiques sont appliquées et la phase finale progresse si besoin.
     * @param shootoutWinner vainqueur aux tirs au but (match à élimination terminé sur un nul)
     */
    public void validate(long matchId, @Nullable Long shootoutWinner, Callback cb) {
        execute(cb, () -> {
            Match m = requireManagedMatch(matchId);
            if (m.status != MatchStatus.FINISHED || m.resultValidated) throw fail(R.string.err_match_state);
            if (m.knockout && m.homeScore == m.awayScore) {
                if (shootoutWinner == null || (shootoutWinner != m.homeTeamId && shootoutWinner != m.awayTeamId)) {
                    throw fail(R.string.err_winner_required);
                }
                m.winnerTeamId = shootoutWinner;
            } else {
                m.winnerTeamId = null;
            }
            m.resultValidated = true;
            db.runInTransaction(() -> {
                db.matches().update(m);
                applyDiscipline(m);
            });
            app.notifications.publishForMatch(m, NotificationType.RESULT, str(R.string.notif_result),
                    title(m) + " • " + m.homeScore + " - " + m.awayScore);
            app.competitions.advanceKnockoutSync(m.championshipId);
        });
    }

    private void applyDiscipline(Match m) {
        List<EventInput> current = new ArrayList<>();
        for (MatchEvent e : db.events().getByMatch(m.id)) current.add(toInput(e));
        List<EventInput> previous = new ArrayList<>();
        for (MatchEvent e : db.events().getValidatedByChampionship(m.championshipId, m.id)) previous.add(toInput(e));
        for (DisciplineRules.Decision d : DisciplineRules.evaluate(current, previous)) {
            Sanction s = new Sanction();
            s.championshipId = m.championshipId;
            s.playerId = d.playerId;
            s.teamId = d.teamId;
            s.type = SanctionType.SUSPENSION;
            s.matches = d.matches;
            s.reason = d.reason;
            s.automatic = true;
            s.sourceMatchId = m.id;
            s.createdAt = System.currentTimeMillis();
            db.sanctions().insert(s);
        }
    }

    /** Correction d'un résultat : le match repasse « terminé, non validé ». */
    public void reopen(long matchId, Callback cb) {
        execute(cb, () -> {
            Match m = requireManagedMatch(matchId);
            if (!m.resultValidated) throw fail(R.string.err_match_state);
            if (m.knockout || m.groupName != null) {
                for (Match other : db.matches().getByChampionship(m.championshipId)) {
                    if (other.knockout && other.round > m.round) throw fail(R.string.err_next_round_exists);
                }
            }
            m.resultValidated = false;
            m.winnerTeamId = null;
            db.runInTransaction(() -> {
                db.matches().update(m);
                db.sanctions().deleteAutomaticForMatch(m.id);
            });
        });
    }

    // ------------------------------------------------------------ sanctions

    public void addSanction(Sanction s, Callback cb) {
        execute(cb, () -> {
            requireChampionshipManager(s.championshipId);
            Player p = db.players().get(s.playerId);
            if (p == null) throw fail(R.string.err_not_found);
            if (s.reason == null || s.reason.trim().isEmpty()) throw fail(R.string.err_required);
            if (s.type == SanctionType.SUSPENSION && (s.matches < 1 || s.matches > 50)) throw fail(R.string.err_sanction_matches);
            s.teamId = p.teamId;
            s.createdAt = System.currentTimeMillis();
            db.sanctions().insert(s);
        });
    }

    public void deleteSanction(long sanctionId, Callback cb) {
        execute(cb, () -> {
            Sanction s = db.sanctions().get(sanctionId);
            if (s == null) throw fail(R.string.err_not_found);
            requireChampionshipManager(s.championshipId);
            db.sanctions().delete(s);
        });
    }
}
