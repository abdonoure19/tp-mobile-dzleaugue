package com.dzleague.app.ui.home;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.dzleague.app.MainActivity;
import com.dzleague.app.R;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.CompetitionFormat;
import com.dzleague.app.model.League;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.model.Player;
import com.dzleague.app.ui.championship.ChampionshipFragment;
import com.dzleague.app.ui.common.FavoriteSet;
import com.dzleague.app.ui.common.FeedFragment;
import com.dzleague.app.ui.common.FeedItem;
import com.dzleague.app.ui.common.Fmt;
import com.dzleague.app.ui.common.MatchItems;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;

/** Accueil : matchs du jour (en direct, terminés, à venir), filtres par région, favoris. */
public class HomeFragment extends FeedFragment {

    private HomeViewModel vm;

    @Override
    protected boolean isRoot() {
        return true;
    }

    @Override
    protected void onReady(@NonNull View view, @Nullable Bundle savedInstanceState) {
        vm = new ViewModelProvider(this).get(HomeViewModel.class);
        setTitle(R.string.home_title);
        observe(vm.selectedDay);
        observe(vm.windowMatches);
        observe(vm.favorites);
        observe(vm.leagues);
        observe(vm.liveEvents);
        observe(vm.players);
        enableTicker(30_000);
    }

    @Override
    protected List<FeedItem> build() {
        List<FeedItem> items = new ArrayList<>();
        long day = vm.day();
        long today = Fmt.startOfDay(System.currentTimeMillis());
        setSubtitle(Fmt.longDay(day));
        List<MatchDetails> window = vm.windowMatches.getValue();
        if (window == null) window = new ArrayList<>();
        FavoriteSet favorites = new FavoriteSet(vm.favorites.getValue());

        if (app.settings.demoDataLoaded()) {
            FeedItem banner = FeedItem.banner(getString(R.string.demo_banner));
            banner.actionLabel = getString(R.string.manage);
            banner.onAction = () -> ((MainActivity) requireActivity()).selectTab(MainActivity.TAB_PROFILE);
            items.add(banner);
        }

        // ---- barre des 7 jours (compteurs calculés sur les matchs réellement chargés)
        FeedItem dates = FeedItem.of(FeedItem.DATES);
        long start = HomeViewModel.windowStart(day);
        for (int i = 0; i < 7; i++) {
            long d = Fmt.addDays(start, i);
            int count = 0;
            for (MatchDetails m : window) if (Fmt.sameDay(m.match.kickoff, d)) count++;
            String label = d == today ? getString(R.string.today)
                    : d == Fmt.addDays(today, 1) ? getString(R.string.tomorrow)
                    : d == Fmt.addDays(today, -1) ? getString(R.string.yesterday) : Fmt.weekday(d);
            FeedItem.Chip chip = new FeedItem.Chip(label, d == day, () -> vm.selectedDay.setValue(d));
            chip.sub = Fmt.day(d);
            chip.count = getResources().getQuantityString(R.plurals.match_count, count, count);
            dates.chips.add(chip);
        }
        dates.onAction = this::pickDate;
        items.add(dates);

        // ---- matchs du jour + régions
        List<MatchDetails> ofDay = new ArrayList<>();
        for (MatchDetails m : window) if (Fmt.sameDay(m.match.kickoff, day)) ofDay.add(m);
        Map<Long, String> wilayaByLeague = new HashMap<>();
        List<League> leagues = vm.leagues.getValue();
        if (leagues != null) for (League l : leagues) wilayaByLeague.put(l.id, l.wilaya);
        TreeSet<String> regions = new TreeSet<>();
        for (MatchDetails m : ofDay) {
            String w = m.championship == null ? null : wilayaByLeague.get(m.championship.leagueId);
            if (w != null && !w.isEmpty()) regions.add(w);
        }
        if (vm.filter.startsWith(HomeViewModel.REGION_PREFIX)
                && !regions.contains(vm.filter.substring(HomeViewModel.REGION_PREFIX.length()))) {
            vm.filter = HomeViewModel.FILTER_ALL;
        }

        List<FeedItem.Chip> chips = new ArrayList<>();
        chips.add(chip(getString(R.string.filter_all), HomeViewModel.FILTER_ALL, ofDay, favorites, wilayaByLeague,
                R.drawable.ic_all_inclusive, false));
        chips.add(chip(getString(R.string.filter_live), HomeViewModel.FILTER_LIVE, ofDay, favorites, wilayaByLeague,
                0, true));
        chips.add(chip(getString(R.string.filter_favorites), HomeViewModel.FILTER_FAVORITES, ofDay, favorites,
                wilayaByLeague, R.drawable.ic_star, false));
        for (String r : regions) {
            chips.add(chip(r, HomeViewModel.REGION_PREFIX + r, ofDay, favorites, wilayaByLeague, R.drawable.ic_place, false));
        }
        items.add(FeedItem.chips(chips));

        // ---- regroupement par compétition
        Map<Long, List<MatchDetails>> byChampionship = new LinkedHashMap<>();
        List<MatchDetails> sorted = new ArrayList<>(ofDay);
        sorted.sort((a, b) -> {
            int c = Integer.compare(rank(a), rank(b));
            return c != 0 ? c : Long.compare(a.match.kickoff, b.match.kickoff);
        });
        for (MatchDetails m : sorted) {
            if (!accepts(m, vm.filter, favorites, wilayaByLeague)) continue;
            byChampionship.computeIfAbsent(m.match.championshipId, k -> new ArrayList<>()).add(m);
        }
        Map<Long, Player> players = new HashMap<>();
        List<Player> all = vm.players.getValue();
        if (all != null) for (Player p : all) players.put(p.id, p);

        for (List<MatchDetails> group : byChampionship.values()) {
            Championship c = group.get(0).championship;
            String tag = group.get(0).match.stage;
            FeedItem section = FeedItem.section(c == null ? "?" : c.name, tag, accent(c));
            section.highlighted = c != null && c.format != CompetitionFormat.ROUND_ROBIN;
            if (c != null) section.onClick = () -> open(ChampionshipFragment.newInstance(c.id));
            items.add(section);
            for (MatchDetails m : group) {
                FeedItem card = MatchItems.card(this, m, favorites, false);
                if (m.match.status == MatchStatus.LIVE) {
                    card.scorersHome = MatchItems.scorers(requireContext(), vm.liveEvents.getValue(), m.match.id,
                            m.match.homeTeamId, m.match.awayTeamId, players);
                    card.scorersAway = MatchItems.scorers(requireContext(), vm.liveEvents.getValue(), m.match.id,
                            m.match.awayTeamId, m.match.homeTeamId, players);
                }
                items.add(card);
            }
        }
        if (byChampionship.isEmpty()) {
            FeedItem empty = emptyItem(R.drawable.ic_soccer,
                    ofDay.isEmpty() ? R.string.home_empty_day : R.string.home_empty_filter,
                    ofDay.isEmpty() ? R.string.home_empty_day_hint : 0);
            empty.actionLabel = getString(ofDay.isEmpty() ? R.string.open_calendar : R.string.filter_reset);
            empty.onAction = ofDay.isEmpty()
                    ? () -> ((MainActivity) requireActivity()).selectTab(MainActivity.TAB_CALENDAR)
                    : () -> {
                        vm.filter = HomeViewModel.FILTER_ALL;
                        requestRender();
                    };
            items.add(empty);
        }
        return items;
    }

    /** Ordre d'affichage : en direct, à venir, terminés, reportés / annulés. */
    private static int rank(MatchDetails m) {
        switch (m.match.status) {
            case LIVE: return 0;
            case SCHEDULED: return 1;
            case FINISHED: return 2;
            default: return 3;
        }
    }

    private static int accent(Championship c) {
        if (c == null) return R.color.primary;
        switch (c.format) {
            case KNOCKOUT: return R.color.secondary;
            case GROUPS_KNOCKOUT: return R.color.tertiary;
            default: return R.color.primary;
        }
    }

    private FeedItem.Chip chip(String label, String key, List<MatchDetails> ofDay, FavoriteSet fav,
                               Map<Long, String> wilayas, int icon, boolean live) {
        int count = 0;
        for (MatchDetails m : ofDay) if (accepts(m, key, fav, wilayas)) count++;
        FeedItem.Chip chip = new FeedItem.Chip(label, key.equals(vm.filter), () -> {
            vm.filter = key;
            requestRender();
        });
        chip.count = String.valueOf(count);
        chip.icon = icon;
        chip.live = live;
        return chip;
    }

    private static boolean accepts(MatchDetails m, String filter, FavoriteSet fav, Map<Long, String> wilayas) {
        if (HomeViewModel.FILTER_LIVE.equals(filter)) return m.match.status == MatchStatus.LIVE;
        if (HomeViewModel.FILTER_FAVORITES.equals(filter)) {
            return fav.concernsMatch(m.match.id, m.match.championshipId, m.match.homeTeamId, m.match.awayTeamId);
        }
        if (filter.startsWith(HomeViewModel.REGION_PREFIX)) {
            String w = m.championship == null ? null : wilayas.get(m.championship.leagueId);
            return filter.substring(HomeViewModel.REGION_PREFIX.length()).equals(w);
        }
        return true;
    }

    private void pickDate() {
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(vm.day());
        new DatePickerDialog(requireContext(), (picker, y, m, d) -> {
            Calendar chosen = Calendar.getInstance();
            chosen.set(y, m, d, 12, 0);
            vm.selectedDay.setValue(Fmt.startOfDay(chosen.getTimeInMillis()));
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }
}
