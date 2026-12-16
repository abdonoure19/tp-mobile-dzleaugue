package com.dzleague.app.data.demo;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.data.local.AppDatabase;
import com.dzleague.app.domain.DisciplineRules;
import com.dzleague.app.domain.EventInput;
import com.dzleague.app.domain.Fixture;
import com.dzleague.app.domain.FixtureGenerator;
import com.dzleague.app.domain.PasswordHasher;
import com.dzleague.app.domain.ScoreCalculator;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.CompetitionFormat;
import com.dzleague.app.model.EventType;
import com.dzleague.app.model.League;
import com.dzleague.app.model.Match;
import com.dzleague.app.model.MatchEvent;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.model.NotificationType;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Position;
import com.dzleague.app.model.Registration;
import com.dzleague.app.model.RegistrationStatus;
import com.dzleague.app.model.Role;
import com.dzleague.app.model.Sanction;
import com.dzleague.app.model.SanctionType;
import com.dzleague.app.model.Team;
import com.dzleague.app.model.TiebreakRule;
import com.dzleague.app.model.User;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;
import java.util.Random;

/**
 * JEU DE DONNÉES DE DÉMONSTRATION. La Ligue 1 et la Coupe d'Algérie 2025-2026 sont réelles
 * ({@link RealSeasonSeeder}) ; les équipes, joueurs, scores et comptes ci-dessous sont FICTIFS,
 * inventés pour présenter l'application ; l'interface affiche un bandeau « Données de démo ».
 * Les dates sont calculées par rapport au jour du premier lancement.
 *
 * Comptes de démonstration (mots de passe locaux, à ne jamais réutiliser ailleurs) :
 *   admin / Admin2026!          administrateur général
 *   orga.tlemcen / Orga2026!    organisateur de la ligue de Tlemcen
 *   orga.oran / Orga2026!       organisateur de la ligue d'Oran
 *   orga.ligue1 / Orga2026!     organisateur de la Ligue 1 (résultats réels)
 *   resp.mca / Resp2026!        responsable du MC Alger
 *   resp.irbm / Resp2026!       responsable de l'équipe IRB Maghnia
 *   supporter / Supp2026!       supporter
 */
public final class DemoDataSeeder {

    private static final long MIN = 60_000L;
    private static final long HOUR = 60 * MIN;
    private static final long DAY = 24 * HOUR;

    private static final String[] FIRST = {"Mohamed", "Yacine", "Amine", "Karim", "Sofiane", "Bilal", "Walid", "Riad",
            "Islam", "Hichem", "Nassim", "Zakaria", "Abdelkader", "Oussama", "Ilyes", "Fares", "Adel", "Mehdi", "Anis", "Ayoub"};
    private static final String[] LAST = {"Benali", "Kaddour", "Belhadj", "Sahraoui", "Bensalem", "Boudiaf", "Mansouri",
            "Hamidi", "Cherif", "Ziani", "Bouzid", "Meziane", "Rahmani", "Saidi", "Bekkouche", "Larbi", "Haddad", "Brahimi",
            "Taleb", "Zerrouki", "Benamar", "Djebbar", "Khelifi", "Ouali"};
    private static final int[] COLORS = {0xFF42EF83, 0xFFFFFFFF, 0xFF68DBA9, 0xFFFFC989, 0xFF64B5F6, 0xFFE57373,
            0xFFFFD54F, 0xFFBA68C8};

    private final AppContainer app;
    private final AppDatabase db;
    private final Random random = new Random(2026);
    private final long now = System.currentTimeMillis();
    private final long today15h;
    private int colorIndex;

    public DemoDataSeeder(AppContainer app) {
        this.app = app;
        this.db = app.db;
        Calendar cal = Calendar.getInstance();
        cal.set(Calendar.HOUR_OF_DAY, 15);
        cal.set(Calendar.MINUTE, 0);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        today15h = cal.getTimeInMillis();
    }

    public void seed() {
        db.runInTransaction(this::seedAll);
        app.settings.setDemoDataLoaded(true);
        app.settings.setRealSeasonLoaded(true);
        app.notifications.publish(NotificationType.INFO, app.context.getString(R.string.demo_notif_title),
                app.context.getString(R.string.demo_notif_body), null);
    }

    private void seedAll() {
        User admin = user("admin", "Administrateur DzLeague", Role.ADMIN, "Admin2026!", null);
        User orgaTlemcen = user("orga.tlemcen", "Organisateur Tlemcen", Role.ORGANIZER, "Orga2026!", null);
        User orgaOran = user("orga.oran", "Organisateur Oran", Role.ORGANIZER, "Orga2026!", null);
        user("supporter", "Supporter", Role.SUPPORTER, "Supp2026!", null);

        League tlemcen = league("Ligue Inter-Communes Tlemcen Ouest", "Tlemcen",
                "Ligue amateur regroupant les clubs des communes de l'ouest de la wilaya.", orgaTlemcen.id);
        League oran = league("Ligue de Football de la Wilaya d'Oran", "Oran",
                "Compétitions honneur et coupes de la wilaya d'Oran.", orgaOran.id);
        League alger = league("Ligue Inter-Quartiers Alger Centre", "Alger",
                "Tournois nocturnes inter-quartiers.", null);

        // ---------- Championnat aller-retour (Tlemcen) ----------
        List<Team> tTeams = new ArrayList<>();
        tTeams.add(team("IRB Maghnia", "IRB", "Maghnia", "Tlemcen", "Stade Akid Lotfi"));
        tTeams.add(team("WA Tlemcen", "WAT", "Tlemcen", "Tlemcen", "Stade Colonel Lotfi"));
        tTeams.add(team("CRB Hennaya", "CRB", "Hennaya", "Tlemcen", "Stade Municipal Hennaya"));
        tTeams.add(team("US Remchi", "USR", "Remchi", "Tlemcen", "Stade Communal Remchi"));
        tTeams.add(team("JS Nedroma", "JSN", "Nedroma", "Tlemcen", "Stade Municipal Nedroma"));
        tTeams.add(team("ES Sebdou", "ESS", "Sebdou", "Tlemcen", "Stade Communal Sebdou"));
        User manager = user("resp.irbm", "Responsable IRB Maghnia", Role.TEAM_MANAGER, "Resp2026!", tTeams.get(0).id);
        tTeams.get(0).managerUserId = manager.id;
        db.teams().update(tTeams.get(0));

        Championship c1 = championship(tlemcen.id, "Championnat Inter-Communes", "2025-2026", "Seniors",
                CompetitionFormat.ROUND_ROBIN, today15h - 35 * DAY, today15h + 35 * DAY);
        registerAll(c1, tTeams);
        seedRoundRobin(c1, tTeams);

        // ---------- Élimination directe (Oran) ----------
        List<Team> oTeams = new ArrayList<>();
        oTeams.add(team("CC Sig", "CCS", "Sig", "Mascara", "Stade Said Ahmed"));
        oTeams.add(team("RC Oran", "RCO", "Oran", "Oran", "Stade Habib Bouakeul"));
        oTeams.add(team("JS Misserghin", "JSM", "Misserghin", "Oran", "Stade Communal Misserghin"));
        oTeams.add(team("USM Sénia", "UMS", "Es Sénia", "Oran", "Stade Communal Es Sénia"));
        oTeams.add(team("IRB Bir El Djir", "IBD", "Bir El Djir", "Oran", "Stade Bir El Djir"));
        oTeams.add(team("CR Arzew", "CRA", "Arzew", "Oran", "Stade Communal Arzew"));
        oTeams.add(team("WA Boutlélis", "WAB", "Boutlélis", "Oran", "Stade Boutlélis"));
        oTeams.add(team("ES Gdyel", "ESG", "Gdyel", "Oran", "Stade Communal Gdyel"));
        Championship c2 = championship(oran.id, "Coupe Honneur de la Wilaya d'Oran", "2025-2026", "Seniors",
                CompetitionFormat.KNOCKOUT, today15h - 7 * DAY, today15h + 14 * DAY);
        registerAll(c2, oTeams);
        seedKnockout(c2, oTeams);

        // ---------- Groupes + phase finale (Alger) ----------
        List<Team> aTeams = new ArrayList<>();
        aTeams.add(team("Casbah FC", "CFC", "Casbah", "Alger", "Stade Ouaguenouni"));
        aTeams.add(team("B.E.O Stars", "BEO", "Bab El Oued", "Alger", "Stade Omar Hamadi"));
        aTeams.add(team("Belouizdad AC", "BAC", "Belouizdad", "Alger", "Salle Belouizdad"));
        aTeams.add(team("Hussein Dey United", "HDU", "Hussein Dey", "Alger", "Stade Hussein Dey"));
        aTeams.add(team("El Madania FC", "EMF", "El Madania", "Alger", "Stade El Madania"));
        aTeams.add(team("Bologhine SC", "BSC", "Bologhine", "Alger", "Stade Bologhine"));
        aTeams.add(team("Raïs Hamidou FC", "RHF", "Raïs Hamidou", "Alger", "Stade Raïs Hamidou"));
        aTeams.add(team("Kouba Olympique", "KOU", "Kouba", "Alger", "Stade de Kouba"));
        Championship c3 = championship(alger.id, "Tournoi Nocturne Inter-Quartiers", "2026", "Seniors",
                CompetitionFormat.GROUPS_KNOCKOUT, today15h - 6 * DAY, today15h + 20 * DAY);
        c3.groupCount = 2;
        c3.qualifiersPerGroup = 2;
        c3.tiebreak = TiebreakRule.HEAD_TO_HEAD_FIRST;
        db.championships().update(c3);
        registerAll(c3, aTeams);
        seedGroups(c3, aTeams);

        // ---------- Championnat en phase d'inscription (démonstration du flux organisateur) ----------
        Championship c4 = championship(tlemcen.id, "Coupe de Tlemcen U19", "2026", "U19",
                CompetitionFormat.KNOCKOUT, today15h + 21 * DAY, today15h + 60 * DAY);
        c4.registrationOpen = true;
        db.championships().update(c4);
        for (int i = 1; i < 5; i++) register(c4, tTeams.get(i), i == 4 ? RegistrationStatus.PENDING : RegistrationStatus.APPROVED, null);

        addRealSeason();
    }

    /**
     * Ajoute la Ligue 1 et la Coupe d'Algérie 2025-2026 (résultats réels) avec leurs comptes.
     * Utilisé aussi lors d'une mise à jour de l'application : rien n'est effacé.
     */
    private void addRealSeason() {
        User organizer = userIfAbsent("orga.ligue1", "Organisateur Ligue 1", Role.ORGANIZER, "Orga2026!");
        RealSeasonSeeder real = new RealSeasonSeeder(app);
        real.seed(organizer.role == Role.ORGANIZER ? organizer.id : null);
        if (db.users().findByUsername("resp.mca") != null) return;
        Team mca = real.team("MCA");
        mca.managerUserId = user("resp.mca", "Responsable MC Alger", Role.TEAM_MANAGER, "Resp2026!", mca.id).id;
        db.teams().update(mca);
    }

    /** Thread disque. Base de démonstration créée par une ancienne version : ajoute les résultats réels. */
    public void upgrade() {
        db.runInTransaction(this::addRealSeason);
        app.settings.setRealSeasonLoaded(true);
    }

    private User userIfAbsent(String username, String name, Role role, String password) {
        User existing = db.users().findByUsername(username);
        return existing != null ? existing : user(username, name, role, password, null);
    }

    // ------------------------------------------------------------------ formats

    private void seedRoundRobin(Championship c, List<Team> teams) {
        List<Long> ids = ids(teams);
        int currentRound = 6;
        List<Match> validated = new ArrayList<>();
        for (Fixture f : FixtureGenerator.roundRobin(ids, true)) {
            Match m = match(c, f.round, "Journée " + f.round, null, false, f.homeId, f.awayId,
                    today15h + (f.round - currentRound) * 7 * DAY);
            if (f.round < currentRound) {
                m.status = MatchStatus.FINISHED;
                m.resultValidated = true;
            }
            m.id = db.matches().insert(m);
            if (f.round < currentRound) {
                playFull(m);
                validated.add(m);
            }
        }
        applyDiscipline(c, validated);
        // journée du jour : un match en direct, un match terminé à valider, un match à venir
        List<Match> todays = new ArrayList<>();
        for (Match m : db.matches().getByChampionship(c.id)) if (m.round == currentRound) todays.add(m);
        Match live = todays.get(0);
        live.status = MatchStatus.LIVE;
        live.kickoff = now - 55 * MIN;
        live.startedAt = live.kickoff;
        db.matches().update(live);
        playUntil(live, 54);
        Match done = todays.get(1);
        done.kickoff = now - 4 * HOUR;
        done.status = MatchStatus.FINISHED;
        db.matches().update(done);
        playFull(done);
        Match later = todays.get(2);
        later.kickoff = now + 3 * HOUR;
        db.matches().update(later);
    }

    private void seedKnockout(Championship c, List<Team> teams) {
        FixtureGenerator.KnockoutDraw draw = FixtureGenerator.knockoutRound(ids(teams));
        List<Long> winners = new ArrayList<>();
        List<Match> validated = new ArrayList<>();
        int i = 0;
        for (long[] p : draw.pairs) {
            Match m = match(c, 1, "Quarts de finale", null, true, p[0], p[1], today15h - 7 * DAY + (i++ % 2) * 2 * HOUR);
            m.status = MatchStatus.FINISHED;
            m.resultValidated = true;
            m.id = db.matches().insert(m);
            playFull(m);
            if (m.homeScore == m.awayScore) m.winnerTeamId = random.nextBoolean() ? m.homeTeamId : m.awayTeamId;
            db.matches().update(m);
            winners.add(m.winnerId());
            validated.add(m);
        }
        applyDiscipline(c, validated);
        FixtureGenerator.KnockoutDraw semis = FixtureGenerator.knockoutRound(winners);
        long[] k = {now + 5 * HOUR, today15h + DAY + 2 * HOUR};
        for (int s = 0; s < semis.pairs.size(); s++) {
            long[] p = semis.pairs.get(s);
            db.matches().insert(match(c, 2, "Demi-finales", null, true, p[0], p[1], k[s % 2]));
        }
    }

    private void seedGroups(Championship c, List<Team> teams) {
        List<List<Long>> groups = FixtureGenerator.splitIntoGroups(ids(teams), c.groupCount);
        List<Match> validated = new ArrayList<>();
        for (int g = 0; g < groups.size(); g++) {
            String group = String.valueOf((char) ('A' + g));
            for (Long teamId : groups.get(g)) {
                Registration r = db.registrations().find(c.id, teamId);
                r.groupName = group;
                db.registrations().update(r);
            }
            for (Fixture f : FixtureGenerator.roundRobin(groups.get(g), false)) {
                long kickoff = f.round == 1 ? today15h - 6 * DAY + 330 * MIN
                        : f.round == 2 ? today15h - 3 * DAY + 330 * MIN
                        : today15h + 2 * DAY + 330 * MIN;
                Match m = match(c, f.round, "Groupe " + group, group, false, f.homeId, f.awayId, kickoff);
                if (f.round < 3) {
                    m.status = MatchStatus.FINISHED;
                    m.resultValidated = true;
                }
                m.id = db.matches().insert(m);
                if (f.round < 3) {
                    playFull(m);
                    validated.add(m);
                }
            }
        }
        applyDiscipline(c, validated);
    }

    // ------------------------------------------------------------------ événements

    private void playFull(Match m) {
        playUntil(m, 90);
    }

    /** Génère buts, cartons et remplacements jusqu'à la minute donnée, puis le score. */
    private void playUntil(Match m, int lastMinute) {
        List<MatchEvent> events = new ArrayList<>();
        for (long teamId : new long[]{m.homeTeamId, m.awayTeamId}) {
            List<Player> squad = db.players().getByTeam(teamId);
            long opponent = teamId == m.homeTeamId ? m.awayTeamId : m.homeTeamId;
            int goals = (int) Math.round(Math.abs(random.nextGaussian()) * 1.3 * lastMinute / 90.0);
            for (int g = 0; g < goals; g++) {
                int roll = random.nextInt(100);
                if (roll < 4) {
                    // but contre son camp d'un défenseur adverse
                    Player def = pick(db.players().getByTeam(opponent), Position.DEFENDER);
                    events.add(event(m.id, EventType.OWN_GOAL, minute(lastMinute), opponent, def.id, null));
                } else {
                    Player scorer = pick(squad, random.nextInt(3) == 0 ? Position.MIDFIELDER : Position.FORWARD);
                    events.add(event(m.id, roll < 14 ? EventType.PENALTY_GOAL : EventType.GOAL,
                            minute(lastMinute), teamId, scorer.id, null));
                }
            }
            int yellows = random.nextInt(3);
            for (int y = 0; y < yellows; y++) {
                Player p = pick(squad, random.nextBoolean() ? Position.DEFENDER : Position.MIDFIELDER);
                events.add(event(m.id, EventType.YELLOW_CARD, minute(lastMinute), teamId, p.id, null));
            }
            if (random.nextInt(100) < 6) {
                events.add(event(m.id, EventType.RED_CARD, minute(lastMinute), teamId,
                        pick(squad, Position.DEFENDER).id, null));
            }
            if (lastMinute >= 70) {
                Player out = pick(squad, Position.FORWARD);
                Player in = squad.get(squad.size() - 1 - random.nextInt(3));
                if (out.id != in.id) {
                    events.add(event(m.id, EventType.SUBSTITUTION, 60 + random.nextInt(25), teamId, out.id, in.id));
                }
            }
        }
        db.events().insertAll(events);
        List<EventInput> inputs = new ArrayList<>();
        for (MatchEvent e : events) inputs.add(new EventInput(e.matchId, e.type, e.teamId, e.playerId == null ? 0 : e.playerId));
        int[] score = ScoreCalculator.fromEvents(m.homeTeamId, m.awayTeamId, inputs);
        m.homeScore = score[0];
        m.awayScore = score[1];
        db.matches().update(m);
    }

    private void applyDiscipline(Championship c, List<Match> validatedInOrder) {
        List<EventInput> previous = new ArrayList<>();
        for (Match m : validatedInOrder) {
            List<EventInput> current = new ArrayList<>();
            for (MatchEvent e : db.events().getByMatch(m.id)) {
                current.add(new EventInput(e.matchId, e.type, e.teamId, e.playerId == null ? 0 : e.playerId));
            }
            for (DisciplineRules.Decision d : DisciplineRules.evaluate(current, previous)) {
                Sanction s = new Sanction();
                s.championshipId = c.id;
                s.playerId = d.playerId;
                s.teamId = d.teamId;
                s.type = SanctionType.SUSPENSION;
                s.matches = d.matches;
                s.reason = d.reason;
                s.automatic = true;
                s.sourceMatchId = m.id;
                s.createdAt = m.kickoff + 2 * HOUR;
                db.sanctions().insert(s);
            }
            previous.addAll(current);
        }
    }

    private int minute(int last) {
        return 1 + random.nextInt(Math.max(1, last));
    }

    private Player pick(List<Player> squad, Position preferred) {
        List<Player> candidates = new ArrayList<>();
        for (Player p : squad) if (p.position == preferred && p.number <= 11) candidates.add(p);
        if (candidates.isEmpty()) candidates = squad;
        return candidates.get(random.nextInt(candidates.size()));
    }

    // ------------------------------------------------------------------ fabriques

    private User user(String username, String name, Role role, String password, Long teamId) {
        User u = new User();
        u.username = username;
        u.displayName = name;
        u.role = role;
        u.salt = PasswordHasher.newSalt();
        u.passwordHash = PasswordHasher.hash(password, u.salt);
        u.teamId = teamId;
        u.createdAt = now;
        u.id = db.users().insert(u);
        return u;
    }

    private League league(String name, String wilaya, String description, Long organizerId) {
        League l = new League();
        l.name = name;
        l.wilaya = wilaya;
        l.description = description;
        l.organizerId = organizerId;
        l.createdAt = now;
        l.id = db.leagues().insert(l);
        return l;
    }

    private Championship championship(long leagueId, String name, String season, String category,
                                      CompetitionFormat format, long start, long end) {
        Championship c = new Championship();
        c.leagueId = leagueId;
        c.name = name;
        c.season = season;
        c.category = category;
        c.format = format;
        c.startDate = start;
        c.endDate = end;
        c.registrationOpen = false;
        c.rules = "Victoire : 3 pts, nul : 1 pt, défaite : 0 pt.\n"
                + "Carton rouge : 1 match de suspension automatique.\n"
                + "3 cartons jaunes cumulés : 1 match de suspension.\n"
                + "Match à élimination terminé sur un nul : tirs au but.\n"
                + "Feuille de match à remettre à l'arbitre 30 minutes avant le coup d'envoi.";
        c.createdAt = now;
        c.id = db.championships().insert(c);
        return c;
    }

    private Team team(String name, String shortName, String commune, String wilaya, String stadium) {
        Team t = new Team();
        t.name = name;
        t.shortName = shortName;
        t.commune = commune;
        t.wilaya = wilaya;
        t.stadium = stadium;
        t.foundedYear = 1950 + random.nextInt(60);
        t.color = COLORS[colorIndex++ % COLORS.length];
        t.createdAt = now;
        t.id = db.teams().insert(t);
        seedSquad(t);
        return t;
    }

    private void seedSquad(Team t) {
        Position[] positions = {Position.GOALKEEPER, Position.DEFENDER, Position.DEFENDER, Position.DEFENDER,
                Position.DEFENDER, Position.MIDFIELDER, Position.MIDFIELDER, Position.MIDFIELDER, Position.FORWARD,
                Position.MIDFIELDER, Position.FORWARD, Position.DEFENDER, Position.MIDFIELDER, Position.FORWARD,
                Position.GOALKEEPER};
        int[] numbers = {1, 2, 3, 4, 5, 6, 8, 7, 9, 10, 11, 13, 14, 17, 16};
        for (int i = 0; i < positions.length; i++) {
            Player p = new Player();
            p.teamId = t.id;
            p.firstName = FIRST[random.nextInt(FIRST.length)];
            p.lastName = LAST[random.nextInt(LAST.length)];
            p.number = numbers[i];
            p.position = positions[i];
            p.captain = numbers[i] == 10;
            p.birthYear = 1990 + random.nextInt(16);
            db.players().insert(p);
        }
    }

    private void registerAll(Championship c, List<Team> teams) {
        for (Team t : teams) register(c, t, RegistrationStatus.APPROVED, null);
    }

    private void register(Championship c, Team t, RegistrationStatus status, String group) {
        Registration r = new Registration();
        r.championshipId = c.id;
        r.teamId = t.id;
        r.status = status;
        r.groupName = group;
        r.createdAt = now;
        db.registrations().insert(r);
    }

    private Match match(Championship c, int round, String stage, String group, boolean knockout,
                        long home, long away, long kickoff) {
        Match m = new Match();
        m.championshipId = c.id;
        m.round = round;
        m.stage = stage;
        m.groupName = group;
        m.knockout = knockout;
        m.homeTeamId = home;
        m.awayTeamId = away;
        m.kickoff = kickoff;
        Team h = db.teams().get(home);
        m.stadium = h == null ? "" : h.stadium;
        m.status = MatchStatus.SCHEDULED;
        return m;
    }

    private MatchEvent event(long matchId, EventType type, int minute, long teamId, Long playerId, Long related) {
        MatchEvent e = new MatchEvent();
        e.matchId = matchId;
        e.type = type;
        e.minute = minute;
        e.teamId = teamId;
        e.playerId = playerId;
        e.relatedPlayerId = related;
        e.createdAt = now;
        return e;
    }

    private static List<Long> ids(List<Team> teams) {
        List<Long> ids = new ArrayList<>();
        for (Team t : teams) ids.add(t.id);
        return ids;
    }
}
