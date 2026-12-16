package com.dzleague.app.ui.search;

import android.content.Context;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.inputmethod.InputMethodManager;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.dzleague.app.R;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.League;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Team;
import com.dzleague.app.ui.championship.ChampionshipFragment;
import com.dzleague.app.ui.common.FeedFragment;
import com.dzleague.app.ui.common.FeedItem;
import com.dzleague.app.ui.common.Labels;
import com.dzleague.app.ui.leagues.LeagueFragment;
import com.dzleague.app.ui.player.PlayerFragment;
import com.dzleague.app.ui.team.TeamFragment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Recherche de ligues, championnats, équipes et joueurs. */
public class SearchFragment extends FeedFragment {

    private static final int MIN_CHARS = 2;
    private SearchViewModel vm;

    @Override
    protected void onReady(@NonNull View view, @Nullable Bundle savedInstanceState) {
        vm = new ViewModelProvider(this).get(SearchViewModel.class);
        setTitle(R.string.search);
        searchInput.setVisibility(View.VISIBLE);
        searchInput.setText(vm.q());
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                vm.query.setValue(s.toString().trim());
            }
        });
        searchInput.requestFocus();
        InputMethodManager imm = (InputMethodManager) requireContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        searchInput.post(() -> imm.showSoftInput(searchInput, InputMethodManager.SHOW_IMPLICIT));
        observe(vm.query);
        observe(vm.teams);
        observe(vm.players);
        observe(vm.championships);
        observe(vm.leagues);
    }

    @Override
    protected List<FeedItem> build() {
        List<FeedItem> items = new ArrayList<>();
        if (vm.q().length() < MIN_CHARS) {
            items.add(emptyItem(R.drawable.ic_search, R.string.search_prompt, R.string.search_prompt_hint));
            return items;
        }
        int before = items.size();
        List<League> leagues = vm.leagues.getValue();
        if (leagues != null && !leagues.isEmpty()) {
            items.add(section(R.string.tab_leagues));
            for (League l : leagues) {
                FeedItem row = FeedItem.row(l.name, l.wilaya);
                row.icon = R.drawable.ic_trophy;
                row.onClick = () -> open(LeagueFragment.newInstance(l.id));
                items.add(row);
            }
        }
        List<Championship> champs = vm.championships.getValue();
        if (champs != null && !champs.isEmpty()) {
            items.add(section(R.string.championships));
            for (Championship c : champs) {
                FeedItem row = FeedItem.row(c.name, c.season + " • " + Labels.format(requireContext(), c.format));
                row.icon = R.drawable.ic_trophy;
                row.accent = R.color.secondary;
                row.onClick = () -> open(ChampionshipFragment.newInstance(c.id));
                items.add(row);
            }
        }
        List<Team> teams = vm.teams.getValue();
        Map<Long, Team> teamById = new HashMap<>();
        if (teams != null && !teams.isEmpty()) {
            items.add(section(R.string.tab_teams));
            for (Team t : teams) {
                teamById.put(t.id, t);
                FeedItem row = FeedItem.row(t.name, t.commune);
                row.team = t;
                row.imageUri = t.logoUri;
                row.onClick = () -> open(TeamFragment.newInstance(t.id));
                items.add(row);
            }
        }
        List<Player> players = vm.players.getValue();
        if (players != null && !players.isEmpty()) {
            items.add(section(R.string.players));
            for (Player p : players) {
                FeedItem row = FeedItem.row(p.fullName(), Labels.position(requireContext(), p.position));
                row.crestText = String.valueOf(p.number);
                row.imageUri = p.photoUri;
                row.onClick = () -> open(PlayerFragment.newInstance(p.id));
                items.add(row);
            }
        }
        if (items.size() == before) {
            items.add(FeedItem.empty(R.drawable.ic_search, getString(R.string.search_none, vm.q()), null));
        }
        return items;
    }
}
