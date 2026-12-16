package com.dzleague.app.data.repository;

import androidx.lifecycle.LiveData;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.domain.Fixture;
import com.dzleague.app.domain.FixtureGenerator;
import com.dzleague.app.domain.MatchResult;
import com.dzleague.app.domain.PointsRules;
import com.dzleague.app.domain.RolePolicy;
import com.dzleague.app.domain.StandingRow;
import com.dzleague.app.domain.StandingsCalculator;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.CompetitionFormat;
import com.dzleague.app.model.League;
import com.dzleague.app.model.Match;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.model.NotificationType;
import com.dzleague.app.model.Registration;
import com.dzleague.app.model.RegistrationStatus;
import com.dzleague.app.model.Team;
import com.dzleague.app.model.User;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Ligues, championnats, inscriptions et génération des calendriers. */
public class CompetitionRepository extends BaseRepository {

    private static final long DAY = 24L * 60 * 60 * 1000;

    public CompetitionRepository(AppContainer app) {
        super(app);
    }

    public LiveData<List<League>> leagues() { return db.leagues().observeAll(); }
    public LiveData<League> league(long id) { return db.leagues().observe(id); }
    public LiveData<List<League>> searchLeagues(String q) { return db.leagues().search(q); }
    public LiveData<List<Championship>> championships() { return db.championships().observeAll(); }
    public LiveData<List<Championship>> championshipsByLeague(long leagueId) { return db.championships().observeByLeague(leagueId); }
    public LiveData<List<Championship>> championshipsByTeam(long teamId) { return db.championships().observeByTeam(teamId); }
    public LiveData<Championship> championship(long id) { return db.championships().observe(id); }
    public LiveData<List<Championship>> searchChampionships(String q) { return db.championships().search(q); }
    public LiveData<Integer> championshipCount() { return db.championships().observeCount(); }
    public LiveData<List<Registration>> registrations(long championshipId) { return db.registrations().observeByChampionship(championshipId); }
    public LiveData<List<Registration>> registrationsByTeam(long teamId) { return db.registrations().observeByTeam(teamId); }
    public LiveData<List<Registration>> pendingRegistrations() { return db.registrations().observePending(); }

    // ------------------------------------------------------------------ ligues

    public void saveLeague(League league, Callback cb) {
        execute(cb, () -> {
            if (league.name == null || league.name.trim().isEmpty()) throw fail(R.string.err_required);
            league.name = league.name.trim();
            if (league.organizerId != null && league.organizerId != 0) {
                User orga = db.users().get(league.organizerId);
                if (orga == null) throw fail(R.string.err_not_found);
            } else {
                league.organizerId = null;
            }
            if (league.id == 0) {
                if (!RolePolicy.canCreateLeague(actor())) throw fail(R.string.err_forbidden);
                league.createdAt = System.currentTimeMillis();
                league.id = db.leagues().insert(league);
            } else {
                League existing = db.leagues().get(league.id);
                if (existing == null) throw fail(R.string.err_not_found);
                requireLeagueManager(existing.id);
                // seul l'administrateur désigne l'organisateur
                if (!RolePolicy.isAdmin(actor())) league.organizerId = existing.organizerId;
                db.leagues().update(league);
            }
        });
    }

    public void deleteLeague(long leagueId, Callback cb) {
        execute(cb, () -> {
            if (!RolePolicy.isAdmin(actor())) throw fail(R.string.err_forbidden);
            League l = db.leagues().get(leagueId);
            if (l == null) throw fail(R.string.err_not_found);
            db.leagues().delete(l);
        });
    }

    // ------------------------------------------------------------ championnats

    public void saveChampionship(Championship c, Callback cb) {
        execute(cb, () -> {
            requireLeagueManager(c.leagueId);
            if (c.name == null || c.name.trim().isEmpty()) throw fail(R.string.err_required);
            if (c.season == null || c.season.trim().isEmpty()) throw fail(R.string.err_season_required);
            if (c.endDate != 0 && c.startDate != 0 && c.endDate < c.startDate) throw fail(R.string.err_dates);
            if (c.pointsWin < c.pointsDraw || c.pointsDraw < c.pointsLoss) throw fail(R.string.err_points);
            if (c.format == CompetitionFormat.GROUPS_KNOCKOUT) {
                int q = c.groupCount * c.qualifiersPerGroup;
                if (c.groupCount < 2 || c.qualifiersPerGroup < 1 || Integer.bitCount(q) != 1) {
                    throw fail(R.string.err_groups_config);
                }
            }
            c.name = c.name.trim();
            if (c.id == 0) {
                c.createdAt = System.currentTimeMillis();
                c.id = db.championships().insert(c);
            } else {
                Championship existing = db.championships().get(c.id);
                if (existing == null) throw fail(R.string.err_not_found);
                boolean scheduled = !db.matches().getByChampionship(c.id).isEmpty();
                if (scheduled && existing.format != c.format) throw fail(R.string.err_format_locked);
                db.championships().update(c);
            }
        });
    }

    public void deleteChampionship(long id, Callback cb) {
        execute(cb, () -> {
            Championship c = db.championships().get(id);
            if (c == null) throw fail(R.string.err_not_found);
            requireLeagueManager(c.leagueId);
            db.championships().delete(c);
        });
    }

    // ------------------------------------------------------------ inscriptions

    public void registerTeam(long championshipId, long teamId, Callback cb) {
        execute(cb, () -> {
            Championship c = db.championships().get(championshipId);
            Team t = db.teams().get(teamId);
            if (c == null || t == null) throw fail(R.string.err_not_found);
            long manager = t.managerUserId == null ? 0 : t.managerUserId;
            if (!RolePolicy.canRegisterTeam(actor(), t.id, manager)) throw fail(R.string.err_forbidden);
            if (!c.registrationOpen) throw fail(R.string.err_registration_closed);
            if (db.registrations().find(championshipId, teamId) != null) throw fail(R.string.err_already_registered);
            Registration r = new Registration();
            r.championshipId = championshipId;
            r.teamId = teamId;
            r.createdAt = System.currentTimeMillis();
            League league = db.leagues().get(c.leagueId);
            boolean manager1 = RolePolicy.canManageLeague(actor(), league.organizerId == null ? 0 : league.organizerId);
            r.status = manager1 ? RegistrationStatus.APPROVED : RegistrationStatus.PENDING;
            db.registrations().insert(r);
        });
    }

    public void setRegistrationStatus(long registrationId, RegistrationStatus status, Callback cb) {
        execute(cb, () -> {
            Registration r = db.registrations().get(registrationId);
            if (r == null) throw fail(R.string.err_not_found);
            requireChampionshipManager(r.championshipId);
            if (!db.matches().getByChampionship(r.championshipId).isEmpty()) throw fail(R.string.err_schedule_exists);
            r.status = status;
            db.registrations().update(r);
            Team t = db.teams().get(r.teamId);
            Championship c = db.championships().get(r.championshipId);
            app.notifications.publish(NotificationType.REGISTRATION,
                    str(status == RegistrationStatus.APPROVED ? R.string.notif_registration_ok : R.string.notif_registration_ko),
                    t.name + " • " + c.name, null);
        });
    }

    public void withdrawRegistration(long registrationId, Callback cb) {
        execute(cb, () -> {
            Registration r = db.registrations().get(registrationId);
            if (r == null) throw fail(R.string.err_not_found);
            Team t = db.teams().get(r.teamId);
            long manager = t.managerUserId == null ? 0 : t.managerUserId;
            if (!RolePolicy.canRegisterTeam(actor(), t.id, manager)) throw fail(R.string.err_forbidden);
            if (!db.matches().getByChampionship(r.championshipId).isEmpty()) throw fail(R.string.err_schedule_exists);
            db.registrations().delete(r);
        });
    }

    // ------------------------------------------------------------ calendrier

    /**
     * Génère automatiquement le calendrier selon le format.
     * @param firstKickoff date / heure de la 1re journée
     * @param daysBetween  intervalle entre deux journées
     */
    public void generateSchedule(long championshipId, long firstKickoff, int daysBetween, Callback cb) {
        execute(cb, () -> {
            requireChampionshipManager(championshipId);
            Championship c = db.championships().get(championshipId);
            if (!db.matches().getByChampionship(championshipId).isEmpty()) throw fail(R.string.err_schedule_exists);
            List<Team> teams = db.teams().getApproved(championshipId);
            if (teams.size() < 2) throw fail(R.string.err_not_enough_teams);
            Map<Long, Team> byId = new HashMap<>();
            List<Long> ids = new ArrayList<>();
            for (Team t : teams) {
                byId.put(t.id, t);
                ids.add(t.id);
            }
            int interval = Math.max(1, daysBetween);
            List<Match> matches = new ArrayList<>();
            switch (c.format) {
                case ROUND_ROBIN: {
                    for (Fixture f : FixtureGenerator.roundRobin(ids, true)) {
                        matches.add(newMatch(c, f.round, str(R.string.stage_round, f.round), null, false,
                                f.homeId, f.awayId, firstKickoff + (f.round - 1) * interval * DAY, byId));
                    }
                    break;
                }
                case KNOCKOUT: {
                    Collections.shuffle(ids, new Random()); // tirage au sort
                    FixtureGenerator.KnockoutDraw draw = FixtureGenerator.knockoutRound(ids);
                    String stage = FixtureGenerator.knockoutStageName(ids.size(), 1);
                    for (long[] p : draw.pairs) {
                        matches.add(newMatch(c, 1, stage, null, true, p[0], p[1], firstKickoff, byId));
                    }
                    break;
                }
                case GROUPS_KNOCKOUT: {
                    if (ids.size() < c.groupCount * 2) throw fail(R.string.err_not_enough_teams);
                    Collections.shuffle(ids, new Random());
                    List<List<Long>> groups = FixtureGenerator.splitIntoGroups(ids, c.groupCount);
                    List<Registration> regs = db.registrations().getByChampionship(championshipId);
                    for (int g = 0; g < groups.size(); g++) {
                        String group = String.valueOf((char) ('A' + g));
                        for (Registration r : regs) if (groups.get(g).contains(r.teamId)) r.groupName = group;
                        for (Fixture f : FixtureGenerator.roundRobin(groups.get(g), false)) {
                            matches.add(newMatch(c, f.round, str(R.string.stage_group, group), group, false,
                                    f.homeId, f.awayId, firstKickoff + (f.round - 1) * interval * DAY, byId));
                        }
                    }
                    db.registrations().updateAll(regs);
                    break;
                }
            }
            c.registrationOpen = false;
            db.runInTransaction(() -> {
                db.matches().insertAll(matches);
                db.championships().update(c);
            });
            app.reminders.rescheduleAllSync();
        });
    }

    /** Supprime le calendrier tant qu'aucun résultat n'est validé. */
    public void resetSchedule(long championshipId, Callback cb) {
        execute(cb, () -> {
            requireChampionshipManager(championshipId);
            if (db.matches().countValidated(championshipId) > 0) throw fail(R.string.err_results_exist);
            Championship c = db.championships().get(championshipId);
            c.registrationOpen = true;
            db.runInTransaction(() -> {
                db.matches().deleteByChampionship(championshipId);
                db.championships().update(c);
            });
            app.reminders.rescheduleAllSync();
        });
    }

    private Match newMatch(Championship c, int round, String stage, String group, boolean knockout,
                           long home, long away, long kickoff, Map<Long, Team> teams) {
        Match m = new Match();
        m.championshipId = c.id;
        m.round = round;
        m.stage = stage;
        m.groupName = group;
        m.knockout = knockout;
        m.homeTeamId = home;
        m.awayTeamId = away;
        m.kickoff = kickoff;
        Team h = teams.get(home);
        m.stadium = h != null && h.stadium != null && !h.stadium.isEmpty() ? h.stadium : str(R.string.stadium_tbd);
        m.status = MatchStatus.SCHEDULED;
        return m;
    }

    /**
     * Thread disque. Après validation d'un résultat : crée le tour suivant de la phase finale
     * quand tous les matchs du tour courant (ou de la phase de groupes) sont validés.
     */
    void advanceKnockoutSync(long championshipId) {
        Championship c = db.championships().get(championshipId);
        if (c == null || c.format == CompetitionFormat.ROUND_ROBIN) return;
        List<Match> all = db.matches().getByChampionship(championshipId);
        List<Match> knockout = new ArrayList<>();
        List<Match> groups = new ArrayList<>();
        for (Match m : all) {
            if (m.status == MatchStatus.CANCELLED) continue;
            (m.knockout ? knockout : groups).add(m);
        }
        Map<Long, Team> byId = new HashMap<>();
        for (Team t : db.teams().getApproved(championshipId)) byId.put(t.id, t);

        List<Long> participants;
        int nextRound;
        long lastKickoff;
        if (knockout.isEmpty()) {
            if (c.format != CompetitionFormat.GROUPS_KNOCKOUT || groups.isEmpty()) return;
            for (Match m : groups) if (!m.resultValidated) return;
            participants = groupQualifiers(c, groups);
            nextRound = maxRound(groups) + 1;
            lastKickoff = maxKickoff(groups);
        } else {
            int last = maxRound(knockout);
            List<Match> current = new ArrayList<>();
            for (Match m : knockout) if (m.round == last) current.add(m);
            for (Match m : current) if (!m.resultValidated || m.winnerId() == 0) return;
            participants = new ArrayList<>();
            int firstKoRound = minRound(knockout);
            if (last == firstKoRound && c.format == CompetitionFormat.KNOCKOUT) {
                // équipes exemptées du premier tour
                Set<Long> played = new HashSet<>();
                for (Match m : current) {
                    played.add(m.homeTeamId);
                    played.add(m.awayTeamId);
                }
                for (Long id : byId.keySet()) if (!played.contains(id)) participants.add(id);
            }
            for (Match m : current) participants.add(m.winnerId());
            nextRound = last + 1;
            lastKickoff = maxKickoff(current);
        }
        if (participants.size() < 2) {
            if (participants.size() == 1) {
                Team champion = db.teams().get(participants.get(0));
                app.notifications.publish(NotificationType.RESULT, str(R.string.notif_champion_title, c.name),
                        str(R.string.notif_champion_body, champion == null ? "?" : champion.name), null);
            }
            return;
        }
        FixtureGenerator.KnockoutDraw draw = FixtureGenerator.knockoutRound(participants);
        String stage = FixtureGenerator.knockoutStageName(participants.size(), nextRound);
        List<Match> created = new ArrayList<>();
        for (long[] p : draw.pairs) {
            created.add(newMatch(c, nextRound, stage, null, true, p[0], p[1], lastKickoff + 7 * DAY, byId));
        }
        db.matches().insertAll(created);
        app.notifications.publish(NotificationType.SCHEDULE_CHANGE, str(R.string.notif_next_round_title, stage),
                c.name, null);
    }

    private List<Long> groupQualifiers(Championship c, List<Match> groupMatches) {
        Map<String, List<Long>> teamsByGroup = new LinkedHashMap<>();
        for (Registration r : db.registrations().getByChampionship(c.id)) {
            if (r.status != RegistrationStatus.APPROVED || r.groupName == null) continue;
            List<Long> list = teamsByGroup.get(r.groupName);
            if (list == null) {
                list = new ArrayList<>();
                teamsByGroup.put(r.groupName, list);
            }
            list.add(r.teamId);
        }
        List<String> names = new ArrayList<>(teamsByGroup.keySet());
        Collections.sort(names);
        PointsRules rules = new PointsRules(c.pointsWin, c.pointsDraw, c.pointsLoss, c.tiebreak);
        List<List<Long>> ranked = new ArrayList<>();
        for (String g : names) {
            List<MatchResult> results = new ArrayList<>();
            for (Match m : groupMatches) {
                if (g.equals(m.groupName) && m.resultValidated) {
                    results.add(new MatchResult(m.homeTeamId, m.awayTeamId, m.homeScore, m.awayScore));
                }
            }
            List<Long> order = new ArrayList<>();
            for (StandingRow row : StandingsCalculator.compute(teamsByGroup.get(g), results, rules)) order.add(row.teamId);
            ranked.add(order);
        }
        return FixtureGenerator.crossQualifiers(ranked, c.qualifiersPerGroup);
    }

    private static int maxRound(List<Match> list) {
        int r = 0;
        for (Match m : list) r = Math.max(r, m.round);
        return r;
    }

    private static int minRound(List<Match> list) {
        int r = Integer.MAX_VALUE;
        for (Match m : list) r = Math.min(r, m.round);
        return r;
    }

    private static long maxKickoff(List<Match> list) {
        long k = 0;
        for (Match m : list) k = Math.max(k, m.kickoff);
        return k;
    }
}
