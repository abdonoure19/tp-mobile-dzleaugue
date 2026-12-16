package com.dzleague.app.ui.calendar;

import android.app.DatePickerDialog;
import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.dzleague.app.R;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchStatus;
import com.dzleague.app.ui.common.FavoriteSet;
import com.dzleague.app.ui.common.FeedFragment;
import com.dzleague.app.ui.common.FeedItem;
import com.dzleague.app.ui.common.Fmt;
import com.dzleague.app.ui.common.MatchItems;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.List;

/** Calendrier général : matchs à venir, résultats, ou tous, regroupés par jour. */
public class CalendarFragment extends FeedFragment {

    private static final int MAX_ITEMS = 150;
    private CalendarViewModel vm;

    @Override
    protected boolean isRoot() {
        return true;
    }

    @Override
    protected void onReady(@NonNull View view, @Nullable Bundle savedInstanceState) {
        vm = new ViewModelProvider(this).get(CalendarViewModel.class);
        setTitle(R.string.nav_calendar);
        setMenu(java.util.Arrays.asList(
                new MenuAction(getString(R.string.pick_date), this::pickDate),
                new MenuAction(getString(R.string.filter_reset), () -> {
                    vm.fromDay = 0;
                    requestRender();
                })));
        observe(vm.matches);
        observe(vm.favorites);
    }

    @Override
    protected List<FeedItem> build() {
        List<FeedItem> items = new ArrayList<>();
        FavoriteSet fav = new FavoriteSet(vm.favorites.getValue());
        String[] labels = {getString(R.string.cal_upcoming), getString(R.string.cal_results), getString(R.string.cal_all)};
        List<FeedItem.Chip> chips = new ArrayList<>();
        for (int i = 0; i < labels.length; i++) {
            final int mode = i;
            chips.add(new FeedItem.Chip(labels[i], vm.mode == i, () -> {
                vm.mode = mode;
                requestRender();
            }));
        }
        items.add(FeedItem.chips(chips));
        setSubtitle(vm.fromDay == 0 ? null : getString(R.string.from_date, Fmt.date(vm.fromDay)));

        long today = Fmt.startOfDay(System.currentTimeMillis());
        List<MatchDetails> all = vm.matches.getValue() == null ? new ArrayList<>() : vm.matches.getValue();
        List<MatchDetails> selected = new ArrayList<>();
        for (MatchDetails d : all) {
            MatchStatus s = d.match.status;
            boolean keep;
            if (vm.mode == CalendarViewModel.UPCOMING) {
                keep = s == MatchStatus.SCHEDULED || s == MatchStatus.LIVE || s == MatchStatus.POSTPONED;
                if (vm.fromDay > 0) keep = keep && d.match.kickoff >= vm.fromDay;
            } else if (vm.mode == CalendarViewModel.RESULTS) {
                keep = s == MatchStatus.FINISHED;
                if (vm.fromDay > 0) keep = keep && d.match.kickoff < Fmt.addDays(vm.fromDay, 1);
            } else {
                keep = vm.fromDay == 0 || Fmt.sameDay(d.match.kickoff, vm.fromDay) || d.match.kickoff >= vm.fromDay;
            }
            if (keep) selected.add(d);
        }
        if (vm.mode == CalendarViewModel.RESULTS) java.util.Collections.reverse(selected);
        if (selected.isEmpty()) {
            items.add(emptyItem(R.drawable.ic_calendar, R.string.calendar_empty, R.string.calendar_empty_hint));
            return items;
        }
        long currentDay = -1;
        int count = 0;
        for (MatchDetails d : selected) {
            if (count++ >= MAX_ITEMS) break;
            long day = Fmt.startOfDay(d.match.kickoff);
            if (day != currentDay) {
                currentDay = day;
                String title = day == today ? getString(R.string.today) : Fmt.longDay(day);
                items.add(FeedItem.section(title, null, day == today ? R.color.primary : R.color.secondary));
            }
            items.add(MatchItems.card(this, d, fav, true));
        }
        return items;
    }

    private void pickDate() {
        Calendar cal = Calendar.getInstance();
        if (vm.fromDay > 0) cal.setTimeInMillis(vm.fromDay);
        new DatePickerDialog(requireContext(), (p, y, m, d) -> {
            Calendar c = Calendar.getInstance();
            c.set(y, m, d, 12, 0);
            vm.fromDay = Fmt.startOfDay(c.getTimeInMillis());
            requestRender();
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show();
    }
}
