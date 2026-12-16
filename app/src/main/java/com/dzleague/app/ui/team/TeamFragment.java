package com.dzleague.app.ui.team;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.dzleague.app.R;
import com.dzleague.app.domain.RolePolicy;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.Favorite;
import com.dzleague.app.model.FavoriteType;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Registration;
import com.dzleague.app.model.Role;
import com.dzleague.app.model.Team;
import com.dzleague.app.model.User;
import com.dzleague.app.ui.championship.ChampionshipFragment;
import com.dzleague.app.ui.common.FavoriteSet;
import com.dzleague.app.ui.common.FeedFragment;
import com.dzleague.app.ui.common.FeedItem;
import com.dzleague.app.ui.common.FormDialog;
import com.dzleague.app.ui.common.Labels;
import com.dzleague.app.ui.common.MatchItems;
import com.dzleague.app.ui.player.PlayerFragment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Fiche équipe : informations, effectif, matchs, historique des participations. */
public class TeamFragment extends FeedFragment {

    private static final String ARG_ID = "id";
    private long teamId;
    private LiveData<Team> team;
    private LiveData<List<Player>> players;
    private LiveData<List<MatchDetails>> matches;
    private LiveData<List<Championship>> championships;
    private LiveData<List<Registration>> registrations;
    private LiveData<List<Favorite>> favorites;
    private LiveData<List<User>> users;

    private final ActivityResultLauncher<String[]> pickLogo =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onLogoPicked);

    public static TeamFragment newInstance(long id) {
        TeamFragment f = new TeamFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_ID, id);
        f.setArguments(b);
        return f;
    }

    @Override
    protected void onReady(@NonNull View view, @Nullable Bundle savedInstanceState) {
        teamId = requireArguments().getLong(ARG_ID);
        team = app.teams.team(teamId);
        players = app.teams.players(teamId);
        matches = app.matches.byTeam(teamId);
        championships = app.competitions.championshipsByTeam(teamId);
        registrations = app.competitions.registrationsByTeam(teamId);
        favorites = app.favorites.all();
        users = app.session.users();
        observe(team);
        observe(players);
        observe(matches);
        observe(championships);
        observe(registrations);
        observe(favorites);
        observe(users);
    }

    private void onLogoPicked(@Nullable Uri uri) {
        if (uri == null) return;
        try {
            requireContext().getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
            // certains fournisseurs ne proposent pas d'accès persistant : l'image restera visible jusqu'au redémarrage
        }
        app.teams.setTeamLogo(teamId, uri.toString(), done(R.string.logo_updated));
    }

    @Override
    protected List<FeedItem> build() {
        List<FeedItem> items = new ArrayList<>();
        Team t = team.getValue();
        if (t == null) {
            setTitle(R.string.loading);
            return items;
        }
        FavoriteSet fav = new FavoriteSet(favorites.getValue());
        boolean manager = RolePolicy.canManageTeam(actor(), t.id, t.managerUserId == null ? 0 : t.managerUserId);
        Role role = actor().role;
        setTitle(t.name);
        setSubtitle(t.commune);
        setStar(true, fav.has(FavoriteType.TEAM, t.id), () -> app.favorites.toggle(FavoriteType.TEAM, t.id));
        List<MenuAction> menu = new ArrayList<>();
        if (manager) {
            menu.add(new MenuAction(getString(R.string.team_edit), () -> TeamForms.editTeam(requireContext(), t)));
            menu.add(new MenuAction(getString(R.string.logo_change), () -> pickLogo.launch(new String[]{"image/*"})));
            if (t.logoUri != null) {
                menu.add(new MenuAction(getString(R.string.logo_remove),
                        () -> app.teams.setTeamLogo(t.id, null, done(R.string.logo_updated))));
            }
        }
        if (role == Role.ADMIN || role == Role.ORGANIZER) {
            menu.add(new MenuAction(getString(R.string.delete), () -> FormDialog.confirm(requireContext(),
                    getString(R.string.team_delete), getString(R.string.team_delete_msg, t.name),
                    () -> app.teams.deleteTeam(t.id, error -> {
                        if (error != null) message(error);
                        else if (isAdded()) requireActivity().getOnBackPressedDispatcher().onBackPressed();
                    }))));
        }
        setMenu(menu);
        setFab(manager ? getString(R.string.player_new) : null, R.drawable.ic_add,
                () -> TeamForms.editPlayer(requireContext(), null, t.id));

        // ---- bilan calculé sur les résultats validés
        List<MatchDetails> all = matches.getValue() == null ? new ArrayList<>() : matches.getValue();
        int played = 0, won = 0, drawn = 0, lost = 0, gf = 0, ga = 0;
        List<MatchDetails> upcoming = new ArrayList<>();
        List<MatchDetails> results = new ArrayList<>();
        for (MatchDetails d : all) {
            if (d.match.resultValidated) {
                boolean home = d.match.homeTeamId == t.id;
                int f = home ? d.match.homeScore : d.match.awayScore;
                int a = home ? d.match.awayScore : d.match.homeScore;
                played++;
                gf += f;
                ga += a;
                long winner = d.match.winnerId();
                if (winner == t.id) won++;
                else if (winner == 0) drawn++;
                else lost++;
                results.add(0, d);
            } else if (d.match.status == MatchStatus.SCHEDULED || d.match.status == MatchStatus.LIVE
                    || d.match.status == MatchStatus.POSTPONED) {
                upcoming.add(d);
            }
        }

        FeedItem hero = FeedItem.of(FeedItem.HERO);
        hero.title = t.name;
        hero.subtitle = t.commune + (t.wilaya == null || t.wilaya.isEmpty() ? "" : " • " + t.wilaya);
        hero.team = t;
        hero.imageUri = t.logoUri;
        hero.badge = getString(R.string.team_record, won, drawn, lost, gf, ga);
        int squad = players.getValue() == null ? 0 : players.getValue().size();
        hero.stats = new String[]{String.valueOf(squad), getString(R.string.stat_players),
                String.valueOf(played), getString(R.string.stat_played),
                String.valueOf(won), getString(R.string.stat_wins)};
        if (manager) hero.onImage = () -> pickLogo.launch(new String[]{"image/*"});
        items.add(hero);

        items.add(FeedItem.info(getString(R.string.field_commune), t.commune));
        if (t.stadium != null && !t.stadium.isEmpty()) items.add(FeedItem.info(getString(R.string.field_stadium), t.stadium));
        if (t.foundedYear > 0) items.add(FeedItem.info(getString(R.string.field_founded), String.valueOf(t.foundedYear)));
        items.add(FeedItem.info(getString(R.string.field_manager), managerName(t)));
        Player captain = null;
        if (players.getValue() != null) for (Player p : players.getValue()) if (p.captain) captain = p;
        items.add(FeedItem.info(getString(R.string.field_captain), captain == null ? getString(R.string.none) : captain.fullName()));

        // ---- effectif
        items.add(FeedItem.section(getString(R.string.squad), getResources().getQuantityString(R.plurals.player_count, squad, squad),
                R.color.primary));
        if (squad == 0) {
            items.add(emptyItem(R.drawable.ic_person, R.string.squad_empty, manager ? R.string.squad_empty_hint : 0));
        } else {
            for (Player p : players.getValue()) {
                FeedItem row = FeedItem.row(p.fullName(), Labels.position(requireContext(), p.position));
                row.crestText = String.valueOf(p.number);
                row.crestColor = t.color;
                row.imageUri = p.photoUri;
                if (p.captain) row.badge = getString(R.string.captain_short);
                row.onClick = () -> open(PlayerFragment.newInstance(p.id));
                items.add(row);
            }
        }

        // ---- matchs
        if (!upcoming.isEmpty()) {
            items.add(section(R.string.next_matches));
            for (int i = 0; i < Math.min(3, upcoming.size()); i++) items.add(MatchItems.card(this, upcoming.get(i), fav, true));
        }
        if (!results.isEmpty()) {
            items.add(section(R.string.last_results));
            for (int i = 0; i < Math.min(5, results.size()); i++) items.add(MatchItems.card(this, results.get(i), fav, true));
        }

        // ---- historique des participations
        items.add(section(R.string.participations));
        List<Championship> list = championships.getValue();
        if (list == null || list.isEmpty()) {
            items.add(emptyItem(R.drawable.ic_trophy, R.string.participations_empty, 0));
        } else {
            Map<Long, Registration> regs = new HashMap<>();
            if (registrations.getValue() != null) for (Registration r : registrations.getValue()) regs.put(r.championshipId, r);
            for (Championship c : list) {
                FeedItem row = FeedItem.row(c.name, c.season + " • " + c.category);
                row.icon = R.drawable.ic_trophy;
                row.accent = R.color.secondary;
                Registration r = regs.get(c.id);
                if (r != null) {
                    row.badge = r.groupName != null ? getString(R.string.stage_group, r.groupName)
                            : Labels.registration(requireContext(), r.status);
                }
                row.onClick = () -> open(ChampionshipFragment.newInstance(c.id));
                items.add(row);
            }
        }
        return items;
    }

    private String managerName(Team t) {
        if (t.managerUserId == null) return getString(R.string.none);
        List<User> list = users.getValue();
        if (list != null) for (User u : list) if (u.id == t.managerUserId) return u.displayName;
        return getString(R.string.unknown);
    }
}
