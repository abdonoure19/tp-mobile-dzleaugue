package com.dzleague.app.ui.leagues;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.dzleague.app.R;
import com.dzleague.app.domain.RolePolicy;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.FavoriteType;
import com.dzleague.app.model.League;
import com.dzleague.app.model.Team;
import com.dzleague.app.ui.common.FavoriteSet;
import com.dzleague.app.ui.common.FeedFragment;
import com.dzleague.app.ui.common.FeedItem;
import com.dzleague.app.ui.team.TeamForms;
import com.dzleague.app.ui.team.TeamFragment;

import java.util.ArrayList;
import java.util.List;

/** Onglet « Ligues » : liste des ligues ou des équipes. */
public class LeaguesFragment extends FeedFragment {

    private LeaguesViewModel vm;

    @Override
    protected boolean isRoot() {
        return true;
    }

    @Override
    protected void onReady(@NonNull View view, @Nullable Bundle savedInstanceState) {
        vm = new ViewModelProvider(this).get(LeaguesViewModel.class);
        setTitle(R.string.nav_leagues);
        observe(vm.leagues);
        observe(vm.championships);
        observe(vm.teams);
        observe(vm.favorites);
        if (RolePolicy.isAdmin(actor())) observe(vm.users);
    }

    @Override
    protected List<FeedItem> build() {
        List<FeedItem> items = new ArrayList<>();
        FavoriteSet fav = new FavoriteSet(vm.favorites.getValue());
        List<FeedItem.Chip> tabs = new ArrayList<>();
        tabs.add(new FeedItem.Chip(getString(R.string.tab_leagues), !vm.showTeams, () -> {
            vm.showTeams = false;
            requestRender();
        }));
        tabs.add(new FeedItem.Chip(getString(R.string.tab_teams), vm.showTeams, () -> {
            vm.showTeams = true;
            requestRender();
        }));
        items.add(FeedItem.chips(tabs));

        if (vm.showTeams) {
            setSubtitle(getString(R.string.teams_subtitle));
            setFab(RolePolicy.canCreateTeam(actor()) ? getString(R.string.team_new) : null, R.drawable.ic_add,
                    () -> TeamForms.editTeam(requireContext(), null));
            List<Team> teams = vm.teams.getValue();
            if (teams == null || teams.isEmpty()) {
                items.add(emptyItem(R.drawable.ic_group, R.string.teams_empty, 0));
                return items;
            }
            for (Team t : teams) {
                FeedItem row = FeedItem.row(t.name, t.commune + (t.wilaya == null ? "" : " • " + t.wilaya));
                row.team = t;
                row.imageUri = t.logoUri;
                row.showStar = true;
                row.starred = fav.has(FavoriteType.TEAM, t.id);
                row.onStar = () -> app.favorites.toggle(FavoriteType.TEAM, t.id);
                row.onClick = () -> open(TeamFragment.newInstance(t.id));
                items.add(row);
            }
            return items;
        }

        setSubtitle(getString(R.string.leagues_subtitle));
        setFab(RolePolicy.canCreateLeague(actor()) ? getString(R.string.league_new) : null, R.drawable.ic_add,
                () -> LeagueForms.edit(requireContext(), null, vm.users.getValue()));
        List<League> leagues = vm.leagues.getValue();
        if (leagues == null || leagues.isEmpty()) {
            items.add(emptyItem(R.drawable.ic_trophy, R.string.leagues_empty, R.string.leagues_empty_hint));
            return items;
        }
        List<Championship> championships = vm.championships.getValue();
        for (League l : leagues) {
            int count = 0;
            if (championships != null) for (Championship c : championships) if (c.leagueId == l.id) count++;
            FeedItem row = FeedItem.row(l.name, l.wilaya);
            row.icon = R.drawable.ic_trophy;
            row.badge = getResources().getQuantityString(R.plurals.championship_count, count, count);
            row.showStar = true;
            row.starred = fav.has(FavoriteType.LEAGUE, l.id);
            row.onStar = () -> app.favorites.toggle(FavoriteType.LEAGUE, l.id);
            row.onClick = () -> open(LeagueFragment.newInstance(l.id));
            items.add(row);
        }
        return items;
    }
}
