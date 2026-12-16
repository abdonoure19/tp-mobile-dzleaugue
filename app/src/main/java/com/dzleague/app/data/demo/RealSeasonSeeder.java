package com.dzleague.app.data.demo;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.data.local.AppDatabase;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.CompetitionFormat;
import com.dzleague.app.model.League;
import com.dzleague.app.model.Match;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.model.Registration;
import com.dzleague.app.model.RegistrationStatus;
import com.dzleague.app.model.Team;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * RÉSULTATS RÉELS : Ligue 1 et Coupe d'Algérie 2025-2026 (sources dans assets/*.csv).
 * Les effectifs, les buteurs match par match et les heures de coup d'envoi ne sont pas dans la
 * source : ils ne sont pas inventés. Un coup d'envoi à 00:00 signifie « heure non renseignée ».
 */
final class RealSeasonSeeder {

    private static final String SEASON = "2025-2026";
    private static final String[] CUP_STAGES = {"Huitièmes de finale", "Quarts de finale", "Demi-finales", "Finale"};

    /** abréviation, nom, commune, wilaya, stade habituel (vide = non renseigné), couleur. */
    private static final String[][] CLUBS = {
            {"ASO", "ASO Chlef", "Chlef", "Chlef", "Stade Mohamed Boumezrag", "FFE57373"},
            {"CRB", "CR Belouizdad", "Belouizdad", "Alger", "Stade Nelson Mandela", "FFE57373"},
            {"CSC", "CS Constantine", "Constantine", "Constantine", "Stade Chahid Hamlaoui", "FF42EF83"},
            {"ESBA", "ES Ben Aknoun", "Ben Aknoun", "Alger", "Stade du 20 Août 1955 (Alger)", "FFFFD54F"},
            {"ESM", "ES Mostaganem", "Mostaganem", "Mostaganem", "Stade Mohamed Bensaïd", "FF68DBA9"},
            {"ESS", "ES Sétif", "Sétif", "Sétif", "Stade du 8 Mai 1945", "FFFFFFFF"},
            {"JSK", "JS Kabylie", "Tizi Ouzou", "Tizi Ouzou", "Stade Hocine Aït Ahmed", "FFFFD54F"},
            {"JSS", "JS Saoura", "Béchar", "Béchar", "Stade du 20 Août 1955 (Béchar)", "FFFFD54F"},
            {"MBR", "MB Rouissat", "Rouissat", "Ouargla", "Stade du 18 Février", "FF64B5F6"},
            {"MCA", "MC Alger", "Alger", "Alger", "Stade Ali La Pointe", "FF42EF83"},
            {"MCEB", "MC El Bayadh", "El Bayadh", "El Bayadh", "Stade Zakaria Medjdoub", "FF68DBA9"},
            {"MCO", "MC Oran", "Oran", "Oran", "Stade Miloud Hadefi", "FFE57373"},
            {"OA", "Olympique Akbou", "Akbou", "Béjaïa", "Stade de l'Unité maghrébine", "FF64B5F6"},
            {"PAC", "Paradou AC", "Hydra", "Alger", "Stade du 20 Août 1955 (Alger)", "FFFFD54F"},
            {"USMA", "USM Alger", "Alger", "Alger", "Stade du 5 Juillet", "FFE57373"},
            {"USMK", "USM Khenchela", "Khenchela", "Khenchela", "Stade Amar Hamam", "FFFFFFFF"},
            // clubs présents seulement en Coupe d'Algérie
            {"USMH", "USM El Harrach", "El Harrach", "Alger", "", "FFFFD54F"},
            {"CAB", "CA Batna", "Batna", "Batna", "", "FF64B5F6"},
            {"ASMO", "ASM Oran", "Oran", "Oran", "", "FF42EF83"},
            {"MCS", "MC Saïda", "Saïda", "Saïda", "", "FF68DBA9"},
            {"JSMB", "JSM Béjaïa", "Béjaïa", "Béjaïa", "", "FF42EF83"},
            {"NAHD", "NA Hussein Dey", "Hussein Dey", "Alger", "", "FFFFD54F"},
    };

    private final AppContainer app;
    private final AppDatabase db;
    private final long now = System.currentTimeMillis();
    private final Map<String, Team> teams = new HashMap<>();

    RealSeasonSeeder(AppContainer app) {
        this.app = app;
        this.db = app.db;
    }

    /** @param organizerId compte de démonstration qui gère la ligue */
    void seed(Long organizerId) {
        for (String[] c : CLUBS) {
            Team t = new Team();
            t.shortName = c[0];
            t.name = c[1];
            t.commune = c[2];
            t.wilaya = c[3];
            t.stadium = c[4];
            t.color = (int) Long.parseLong(c[5], 16);
            t.createdAt = now;
            t.id = db.teams().insert(t);
            teams.put(c[0], t);
        }
        League league = new League();
        league.name = "Ligue 1 d'Algérie (résultats réels)";
        league.wilaya = "Algérie";
        league.description = app.context.getString(R.string.real_source);
        league.organizerId = organizerId;
        league.createdAt = now;
        league.id = db.leagues().insert(league);

        List<SeasonData.Row> season = load("ligue1_2025_2026.csv");
        Championship l1 = championship(league.id, "Ligue 1 d'Algérie", CompetitionFormat.ROUND_ROBIN,
                season, app.context.getString(R.string.real_rules_ligue1));
        for (SeasonData.Row r : season) {
            insert(l1, r, "Journée " + r.round, false, teams.get(r.home).stadium);
        }

        List<SeasonData.Row> cup = load("coupe_algerie_2025_2026.csv");
        Championship c = championship(league.id, "Coupe d'Algérie", CompetitionFormat.KNOCKOUT,
                cup, app.context.getString(R.string.real_rules_cup));
        for (SeasonData.Row r : cup) {
            insert(c, r, CUP_STAGES[r.round - 1], true, r.round == 4 ? "Stade Nelson Mandela, Alger"
                    : app.context.getString(R.string.stadium_unknown));
        }
    }

    Team team(String shortName) {
        return teams.get(shortName);
    }

    private Championship championship(long leagueId, String name, CompetitionFormat format,
                                      List<SeasonData.Row> rows, String rules) {
        Championship c = new Championship();
        c.leagueId = leagueId;
        c.name = name;
        c.season = SEASON;
        c.category = "Seniors";
        c.format = format;
        long start = Long.MAX_VALUE, end = 0;
        Set<String> clubs = new LinkedHashSet<>();
        for (SeasonData.Row r : rows) {
            start = Math.min(start, day(r.date));
            end = Math.max(end, day(r.date));
            clubs.add(r.home);
            clubs.add(r.away);
        }
        c.startDate = start;
        c.endDate = end;
        c.rules = rules;
        c.registrationOpen = false;
        c.createdAt = now;
        c.id = db.championships().insert(c);
        for (String club : clubs) {
            Registration r = new Registration();
            r.championshipId = c.id;
            r.teamId = teams.get(club).id;
            r.status = RegistrationStatus.APPROVED;
            r.createdAt = now;
            db.registrations().insert(r);
        }
        return c;
    }

    private void insert(Championship c, SeasonData.Row r, String stage, boolean knockout, String stadium) {
        Match m = new Match();
        m.championshipId = c.id;
        m.round = r.round;
        m.stage = stage;
        m.knockout = knockout;
        m.homeTeamId = teams.get(r.home).id;
        m.awayTeamId = teams.get(r.away).id;
        m.homeScore = r.homeGoals;
        m.awayScore = r.awayGoals;
        if (!r.shootoutWinner.isEmpty()) m.winnerTeamId = teams.get(r.shootoutWinner).id;
        if (!r.note.isEmpty()) m.note = r.note;
        m.kickoff = day(r.date);
        m.stadium = stadium;
        m.status = MatchStatus.FINISHED;
        m.resultValidated = true;
        db.matches().insert(m);
    }

    private List<SeasonData.Row> load(String asset) {
        try {
            return new ArrayList<>(SeasonData.read(
                    new InputStreamReader(app.context.getAssets().open(asset), StandardCharsets.UTF_8)));
        } catch (IOException e) {
            throw new IllegalStateException("Fichier de résultats illisible : " + asset, e);
        }
    }

    private static long day(String iso) {
        Calendar cal = Calendar.getInstance();
        cal.clear();
        cal.set(Integer.parseInt(iso.substring(0, 4)), Integer.parseInt(iso.substring(5, 7)) - 1,
                Integer.parseInt(iso.substring(8, 10)));
        return cal.getTimeInMillis();
    }
}
