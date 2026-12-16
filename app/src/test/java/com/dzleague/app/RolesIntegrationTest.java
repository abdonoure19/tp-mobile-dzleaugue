package com.dzleague.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Looper;
import android.view.View;

import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.RecyclerView;

import com.dzleague.app.data.demo.DataMaintenance;
import com.dzleague.app.data.repository.Callback;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.CompetitionFormat;
import com.dzleague.app.model.EventType;
import com.dzleague.app.model.FavoriteType;
import com.dzleague.app.model.League;
import com.dzleague.app.model.Match;
import com.dzleague.app.model.MatchEvent;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Registration;
import com.dzleague.app.model.RegistrationStatus;
import com.dzleague.app.model.Role;
import com.dzleague.app.model.Team;
import com.dzleague.app.model.User;
import com.dzleague.app.ui.championship.ChampionshipFragment;
import com.dzleague.app.ui.championship.ChampionshipViewModel;
import com.dzleague.app.ui.leagues.LeagueFragment;
import com.dzleague.app.ui.match.MatchFragment;
import com.dzleague.app.ui.notifications.NotificationsFragment;
import com.dzleague.app.ui.player.PlayerFragment;
import com.dzleague.app.ui.profile.StatsFragment;
import com.dzleague.app.ui.profile.UsersFragment;
import com.dzleague.app.ui.search.SearchFragment;
import com.dzleague.app.ui.team.TeamFragment;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.File;
import java.io.FileOutputStream;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Parcours complet de l'application avec chaque rôle : base Room, droits et écrans réels.
 * Un seul test, car {@link AppContainer} est unique pour tout le processus.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, qualifiers = "fr-w411dp-h891dp-420dpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class RolesIntegrationTest {

    private interface Op { void run(Callback cb); }

    private AppContainer app;
    private MainActivity activity;
    private final File shots = new File("build/screenshots");

    @Test
    public void everyRoleCanUseItsSpaceAndOnlyItsSpace() throws Exception {
        app = AppContainer.get(RuntimeEnvironment.getApplication());
        db(() -> null); // attend la fin du chargement initial
        shots.mkdirs();
        activity = Robolectric.buildActivity(MainActivity.class).setup().get();

        League ligue1 = league("Ligue 1");
        League tlemcen = league("Tlemcen");
        Championship l1 = championship(ligue1.id, CompetitionFormat.ROUND_ROBIN);
        Championship cup = championship(ligue1.id, CompetitionFormat.KNOCKOUT);
        Team mca = team("MC Alger"), jsk = team("JS Kabylie"), irbm = team("IRB Maghnia");
        assertEquals(240, (int) db(() -> app.db.matches().countValidated(l1.id)));
        assertEquals(15, (int) db(() -> app.db.matches().countValidated(cup.id)));

        // ---------------------------------------------------------------- visiteur
        tabs("visiteur");
        championshipTabs("ligue1", l1);
        championshipTabs("coupe", cup);
        championshipTabs("tlemcen", championship(tlemcen.id, CompetitionFormat.ROUND_ROBIN));
        List<Match> cupMatches = db(() -> app.db.matches().getByChampionship(cup.id));
        screen("finale", MatchFragment.newInstance(cupMatches.get(14).id));
        screen("equipe_mca", TeamFragment.newInstance(mca.id));
        screen("equipe_irbm", TeamFragment.newInstance(irbm.id));
        screen("joueur", PlayerFragment.newInstance(db(() -> app.db.players().getByTeam(irbm.id)).get(8).id));
        screen("ligue", LeagueFragment.newInstance(ligue1.id));
        screen("recherche", new SearchFragment());
        screen("notifications", new NotificationsFragment());
        refused(cb -> app.competitions.saveLeague(newLeague(), cb));
        refused(cb -> app.teams.savePlayer(player(mca.id, 50), cb));
        assertNotNull(call(cb -> app.session.login("admin", "mauvais", cb)));

        // ---------------------------------------------------------------- supporter
        login("supporter", "Supp2026!", Role.SUPPORTER);
        app.favorites.toggle(FavoriteType.TEAM, mca.id);
        db(() -> null);
        assertEquals(1, db(() -> app.db.favorites().getAll()).size());
        tabs("supporter");
        refused(cb -> app.teams.saveTeam(newTeam("Interdit"), cb));
        refused(cb -> app.competitions.saveLeague(newLeague(), cb));

        // ---------------------------------------------------------------- responsable d'équipe
        login("resp.mca", "Resp2026!", Role.TEAM_MANAGER);
        tabs("responsable");
        screen("responsable_equipe", TeamFragment.newInstance(mca.id));
        ok(cb -> app.teams.savePlayer(player(mca.id, 99), cb));
        assertNotNull("numéro déjà pris", call(cb -> app.teams.savePlayer(player(mca.id, 99), cb)));
        refused(cb -> app.teams.savePlayer(player(jsk.id, 98), cb));
        refused(cb -> app.teams.deleteTeam(mca.id, cb));
        login("resp.irbm", "Resp2026!", Role.TEAM_MANAGER);
        Championship u19 = championship(tlemcen.id, CompetitionFormat.KNOCKOUT);
        ok(cb -> app.competitions.registerTeam(u19.id, irbm.id, cb));
        assertEquals(RegistrationStatus.PENDING, db(() -> app.db.registrations().find(u19.id, irbm.id)).status);

        // ---------------------------------------------------------------- organisateurs
        login("orga.oran", "Orga2026!", Role.ORGANIZER);
        refused(cb -> app.competitions.deleteChampionship(l1.id, cb));
        login("orga.ligue1", "Orga2026!", Role.ORGANIZER);
        tabs("organisateur");
        refused(cb -> app.competitions.deleteChampionship(u19.id, cb));
        seasonCreatedByOrganizer(ligue1, mca, jsk);

        login("orga.tlemcen", "Orga2026!", Role.ORGANIZER);
        Registration pending = db(() -> app.db.registrations().find(u19.id, irbm.id));
        screen("organisateur_inscriptions", ChampionshipFragment.newInstance(u19.id));
        ok(cb -> app.competitions.setRegistrationStatus(pending.id, RegistrationStatus.APPROVED, cb));

        // ---------------------------------------------------------------- administrateur
        login("admin", "Admin2026!", Role.ADMIN);
        tabs("admin");
        screen("admin_utilisateurs", new UsersFragment());
        screen("admin_statistiques", new StatsFragment());
        ok(cb -> app.competitions.saveLeague(newLeague(), cb));
        User supporter = db(() -> app.db.users().findByUsername("supporter"));
        ok(cb -> app.session.setRole(supporter.id, Role.ORGANIZER, null, cb));
        assertEquals(Role.ORGANIZER, db(() -> app.db.users().get(supporter.id)).role);

        // ---------------------------------------------------------------- nouveau compte
        ok(cb -> app.session.register("nouveau", "Nouveau", "Motdepasse1", Role.SUPPORTER, cb));
        assertNotNull(call(cb -> app.session.register("pirate", "Pirate", "Motdepasse1", Role.ADMIN, cb)));

        // ---------------------------------------------------------------- rechargement des données
        refused(cb -> DataMaintenance.reloadDemo(app, cb));
        login("admin", "Admin2026!", Role.ADMIN);
        ok(cb -> DataMaintenance.reloadDemo(app, cb));
        assertNull("session fermée", app.session.user());
        Championship reloaded = championship(league("Ligue 1").id, CompetitionFormat.ROUND_ROBIN);
        assertEquals(240, (int) db(() -> app.db.matches().countValidated(reloaded.id)));
        tabs("apres_rechargement");

        // ---------------------------------------------------------------- base vide puis redémarrage
        login("admin", "Admin2026!", Role.ADMIN);
        ok(cb -> DataMaintenance.startEmpty(app, cb));
        db(() -> {
            DzLeagueApp.prepareData(app);
            return null;
        });
        assertEquals("la base reste vide", 0, (int) db(() -> app.db.leagues().count()));
    }

    /** Création d'un championnat, calendrier, match en direct, validation et réouverture. */
    private void seasonCreatedByOrganizer(League league, Team a, Team b) throws Exception {
        Championship c = new Championship();
        c.leagueId = league.id;
        c.name = "Test organisateur";
        c.season = "2026-2027";
        c.category = "Seniors";
        ok(cb -> app.competitions.saveChampionship(c, cb));
        ok(cb -> app.competitions.registerTeam(c.id, a.id, cb));
        ok(cb -> app.competitions.registerTeam(c.id, b.id, cb));
        ok(cb -> app.competitions.generateSchedule(c.id, System.currentTimeMillis(), 7, cb));
        List<Match> matches = db(() -> app.db.matches().getByChampionship(c.id));
        assertEquals(2, matches.size());
        long id = matches.get(0).id;
        ok(cb -> app.matches.start(id, cb));
        MatchEvent goal = new MatchEvent();
        goal.matchId = id;
        goal.type = EventType.GOAL;
        goal.minute = 12;
        goal.teamId = matches.get(0).homeTeamId;
        ok(cb -> app.matches.addEvent(goal, cb));
        screen("organisateur_direct", MatchFragment.newInstance(id));
        ok(cb -> app.matches.finish(id, cb));
        ok(cb -> app.matches.validate(id, null, cb));
        Match done = db(() -> app.db.matches().get(id));
        assertEquals(MatchStatus.FINISHED, done.status);
        assertTrue(done.resultValidated);
        assertEquals(1, done.homeScore);
        ok(cb -> app.matches.reopen(id, cb));
        assertFalse(db(() -> app.db.matches().get(id)).resultValidated);
    }

    // ------------------------------------------------------------------ écrans

    private void tabs(String role) throws Exception {
        String[] names = {"accueil", "ligues", "calendrier", "favoris", "profil"};
        for (int i = 0; i < names.length; i++) {
            activity.selectTab(i);
            capture(role + "_" + names[i]);
        }
    }

    private void championshipTabs(String name, Championship c) throws Exception {
        for (int tab = 0; tab < 6; tab++) {
            ChampionshipFragment f = ChampionshipFragment.newInstance(c.id);
            activity.open(f);
            settle();
            new androidx.lifecycle.ViewModelProvider(f).get(ChampionshipViewModel.class).tab = tab;
            app.session.currentUser(); // aucun changement de session
            f.onResume();
            capture(name + "_onglet" + tab);
        }
    }

    private void screen(String name, Fragment f) throws Exception {
        activity.open(f);
        capture(name);
    }

    private void capture(String name) throws Exception {
        settle();
        View root = activity.getWindow().getDecorView();
        RecyclerView list = activity.findViewById(R.id.recycler);
        assertNotNull(name, list);
        if (!name.equals("recherche")) assertTrue("écran vide : " + name, list.getAdapter().getItemCount() > 0);
        Bitmap bitmap = Bitmap.createBitmap(root.getWidth(), root.getHeight(), Bitmap.Config.ARGB_8888);
        root.draw(new Canvas(bitmap));
        try (FileOutputStream out = new FileOutputStream(new File(shots, name + ".png"))) {
            bitmap.compress(Bitmap.CompressFormat.PNG, 90, out);
        }
    }

    /** Laisse Room, LiveData et l'affichage se terminer. */
    private void settle() throws Exception {
        for (int i = 0; i < 12; i++) {
            Thread.sleep(25);
            shadowOf(Looper.getMainLooper()).idleFor(60, TimeUnit.MILLISECONDS);
        }
    }

    // ------------------------------------------------------------------ données

    private <T> T db(Callable<T> read) throws Exception {
        AtomicReference<T> value = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        CountDownLatch latch = new CountDownLatch(1);
        app.executors.io(() -> {
            try {
                value.set(read.call());
            } catch (Exception e) {
                error.set(e);
            }
            latch.countDown();
        });
        assertTrue(latch.await(60, TimeUnit.SECONDS));
        if (error.get() != null) throw error.get();
        return value.get();
    }

    private String call(Op op) throws Exception {
        String[] result = {"sans réponse"};
        op.run(error -> result[0] = error);
        db(() -> null);
        shadowOf(Looper.getMainLooper()).idle();
        return result[0];
    }

    private void ok(Op op) throws Exception {
        assertNull(call(op));
    }

    private void refused(Op op) throws Exception {
        assertEquals(app.context.getString(R.string.err_forbidden), call(op));
    }

    private void login(String name, String password, Role role) throws Exception {
        ok(cb -> app.session.login(name, password, cb));
        assertEquals(role, app.session.user().role);
    }

    private League league(String part) throws Exception {
        for (League l : db(() -> app.db.leagues().getAll())) if (l.name.contains(part)) return l;
        throw new AssertionError(part);
    }

    private Team team(String name) throws Exception {
        for (Team t : db(() -> app.db.teams().getAll())) if (t.name.equals(name)) return t;
        throw new AssertionError(name);
    }

    private Championship championship(long leagueId, CompetitionFormat format) throws Exception {
        return db(() -> {
            for (long id = 1; id < 60; id++) {
                Championship c = app.db.championships().get(id);
                if (c != null && c.leagueId == leagueId && c.format == format) return c;
            }
            throw new AssertionError(format.name());
        });
    }

    private static League newLeague() {
        League l = new League();
        l.name = "Ligue de test";
        l.wilaya = "Alger";
        return l;
    }

    private static Team newTeam(String name) {
        Team t = new Team();
        t.name = name;
        t.commune = "Alger";
        return t;
    }

    private static Player player(long teamId, int number) {
        Player p = new Player();
        p.teamId = teamId;
        p.firstName = "Joueur";
        p.lastName = "Test";
        p.number = number;
        return p;
    }
}
