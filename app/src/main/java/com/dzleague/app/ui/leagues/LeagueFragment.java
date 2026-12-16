package com.dzleague.app.ui.leagues;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.dzleague.app.R;
import com.dzleague.app.domain.RolePolicy;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.Favorite;
import com.dzleague.app.model.FavoriteType;
import com.dzleague.app.model.League;
import com.dzleague.app.model.User;
import com.dzleague.app.ui.championship.ChampionshipForms;
import com.dzleague.app.ui.championship.ChampionshipFragment;
import com.dzleague.app.ui.common.FavoriteSet;
import com.dzleague.app.ui.common.FeedFragment;
import com.dzleague.app.ui.common.FeedItem;
import com.dzleague.app.ui.common.Fmt;
import com.dzleague.app.ui.common.FormDialog;
import com.dzleague.app.ui.common.Labels;

import java.util.ArrayList;
import java.util.List;

/** Détail d'une ligue : informations, organisateur, championnats. */
public class LeagueFragment extends FeedFragment {

    private static final String ARG_ID = "id";
    private long leagueId;
    private LiveData<League> league;
    private LiveData<List<Championship>> championships;
    private LiveData<List<Favorite>> favorites;
    private LiveData<List<User>> users;

    public static LeagueFragment newInstance(long id) {
        LeagueFragment f = new LeagueFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_ID, id);
        f.setArguments(b);
        return f;
    }

    @Override
    protected void onReady(@NonNull View view, @Nullable Bundle savedInstanceState) {
        leagueId = requireArguments().getLong(ARG_ID);
        league = app.competitions.league(leagueId);
        championships = app.competitions.championshipsByLeague(leagueId);
        favorites = app.favorites.all();
        users = app.session.users();
        observe(league);
        observe(championships);
        observe(favorites);
        observe(users);
    }

    @Override
    protected List<FeedItem> build() {
        List<FeedItem> items = new ArrayList<>();
        League l = league.getValue();
        if (l == null) {
            setTitle(R.string.loading);
            return items;
        }
        FavoriteSet fav = new FavoriteSet(favorites.getValue());
        setTitle(l.name);
        setSubtitle(l.wilaya);
        setStar(true, fav.has(FavoriteType.LEAGUE, l.id), () -> app.favorites.toggle(FavoriteType.LEAGUE, l.id));
        boolean manager = RolePolicy.canManageLeague(actor(), l.organizerId == null ? 0 : l.organizerId);
        List<MenuAction> menu = new ArrayList<>();
        if (manager) menu.add(new MenuAction(getString(R.string.league_edit),
                () -> LeagueForms.edit(requireContext(), l, users.getValue())));
        if (RolePolicy.isAdmin(actor())) menu.add(new MenuAction(getString(R.string.delete), () ->
                FormDialog.confirm(requireContext(), getString(R.string.league_delete), getString(R.string.league_delete_msg),
                        () -> app.competitions.deleteLeague(l.id, error -> {
                            if (error != null) message(error);
                            else if (isAdded()) requireActivity().getOnBackPressedDispatcher().onBackPressed();
                        }))));
        setMenu(menu);
        setFab(manager ? getString(R.string.championship_new) : null, R.drawable.ic_add,
                () -> ChampionshipForms.edit(requireContext(), null, l.id));

        FeedItem hero = FeedItem.of(FeedItem.HERO);
        hero.title = l.name;
        hero.subtitle = l.description;
        hero.icon = R.drawable.ic_trophy;
        hero.badge = l.wilaya;
        items.add(hero);
        items.add(FeedItem.info(getString(R.string.field_organizer), organizerName(l)));

        items.add(section(R.string.championships));
        List<Championship> list = championships.getValue();
        if (list == null || list.isEmpty()) {
            items.add(emptyItem(R.drawable.ic_trophy, R.string.championships_empty,
                    manager ? R.string.championships_empty_hint : 0));
        } else {
            for (Championship c : list) {
                FeedItem row = FeedItem.row(c.name, c.season + " • " + c.category + " • " + Labels.format(requireContext(), c.format));
                row.icon = R.drawable.ic_trophy;
                row.accent = R.color.secondary;
                row.badge = c.registrationOpen ? getString(R.string.registration_open) : Fmt.date(c.startDate);
                row.highlighted = c.registrationOpen;
                row.showStar = true;
                row.starred = fav.has(FavoriteType.CHAMPIONSHIP, c.id);
                row.onStar = () -> app.favorites.toggle(FavoriteType.CHAMPIONSHIP, c.id);
                row.onClick = () -> open(ChampionshipFragment.newInstance(c.id));
                items.add(row);
            }
        }
        return items;
    }

    private String organizerName(League l) {
        if (l.organizerId == null) return getString(R.string.organizer_admin);
        List<User> list = users.getValue();
        if (list != null) for (User u : list) if (u.id == l.organizerId) return u.displayName;
        return getString(R.string.unknown);
    }
}
