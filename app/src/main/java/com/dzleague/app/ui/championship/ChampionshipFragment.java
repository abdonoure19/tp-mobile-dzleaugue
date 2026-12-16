package com.dzleague.app.ui.championship;

import android.os.Bundle;
import android.view.View;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.lifecycle.ViewModelProvider;

import com.dzleague.app.R;
import com.dzleague.app.domain.PlayerStat;
import com.dzleague.app.domain.RolePolicy;
import com.dzleague.app.domain.StandingRow;
import com.dzleague.app.domain.StandingsCalculator;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.CompetitionFormat;
import com.dzleague.app.model.FavoriteType;
import com.dzleague.app.model.League;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Registration;
import com.dzleague.app.model.RegistrationStatus;
import com.dzleague.app.model.Sanction;
import com.dzleague.app.model.SanctionType;
import com.dzleague.app.model.Team;
import com.dzleague.app.model.User;
import com.dzleague.app.ui.common.FavoriteSet;
import com.dzleague.app.ui.common.FeedFragment;
import com.dzleague.app.ui.common.FeedItem;
import com.dzleague.app.ui.common.Fmt;
import com.dzleague.app.ui.common.FormDialog;
import com.dzleague.app.ui.common.Labels;
import com.dzleague.app.ui.common.MatchItems;
import com.dzleague.app.ui.leagues.LeagueFragment;
import com.dzleague.app.ui.player.PlayerFragment;
import com.dzleague.app.ui.team.TeamFragment;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Détail d'un championnat : infos, équipes, calendrier, classement, statistiques, discipline. */
public class ChampionshipFragment extends FeedFragment {

    private static final String ARG_ID = "id";
    private ChampionshipViewModel vm;

    public static ChampionshipFragment newInstance(long id) {
        ChampionshipFragment f = new ChampionshipFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_ID, id);
        f.setArguments(b);
        return f;
    }

    @Override
    protected void onReady(@NonNull View view, @Nullable Bundle savedInstanceState) {
        vm = new ViewModelProvider(this).get(ChampionshipViewModel.class);
        vm.init(requireArguments().getLong(ARG_ID));
        observe(vm.championship);
        observe(vm.league);
        observe(vm.registrations);
        observe(vm.teams);
        observe(vm.matches);
        observe(vm.events);
        observe(vm.sanctions);
        observe(vm.players);
        observe(vm.favorites);
        enableTicker(60_000);
    }

    private boolean isManager() {
        League l = vm.league.getValue();
        return l != null && RolePolicy.canManageLeague(actor(), l.organizerId == null ? 0 : l.organizerId);
    }

    private Map<Long, Team> teamMap() {
        Map<Long, Team> map = new HashMap<>();
        List<Team> teams = vm.teams.getValue();
        if (teams != null) for (Team t : teams) map.put(t.id, t);
        return map;
    }

    private Map<Long, Player> playerMap() {
        Map<Long, Player> map = new HashMap<>();
        List<Player> players = vm.players.getValue();
        if (players != null) for (Player p : players) map.put(p.id, p);
        return map;
    }

    @Override
    protected List<FeedItem> build() {
        List<FeedItem> items = new ArrayList<>();
        Championship c = vm.championship.getValue();
        if (c == null) {
            setTitle(R.string.loading);
            return items;
        }
        FavoriteSet fav = new FavoriteSet(vm.favorites.getValue());
        boolean manager = isManager();
        List<MatchDetails> matches = vm.matches.getValue() == null ? new ArrayList<>() : vm.matches.getValue();
        setTitle(c.name);
        setSubtitle(c.season + " • " + c.category);
        setStar(true, fav.has(FavoriteType.CHAMPIONSHIP, c.id), () -> app.favorites.toggle(FavoriteType.CHAMPIONSHIP, c.id));

        List<MenuAction> menu = new ArrayList<>();
        if (manager) {
            menu.add(new MenuAction(getString(R.string.championship_edit),
                    () -> ChampionshipForms.edit(requireContext(), c, c.leagueId)));
            if (matches.isEmpty()) {
                menu.add(new MenuAction(getString(R.string.schedule_generate), () -> ChampionshipForms.schedule(requireContext(), c)));
            } else if (vm.validatedCount() == 0) {
                menu.add(new MenuAction(getString(R.string.schedule_reset), () -> FormDialog.confirm(requireContext(),
                        getString(R.string.schedule_reset), getString(R.string.schedule_reset_msg),
                        () -> app.competitions.resetSchedule(c.id, done(R.string.schedule_reset_done)))));
            }
            menu.add(new MenuAction(getString(R.string.delete), () -> FormDialog.confirm(requireContext(),
                    getString(R.string.championship_delete), getString(R.string.championship_delete_msg),
                    () -> app.competitions.deleteChampionship(c.id, error -> {
                        if (error != null) message(error);
                        else if (isAdded()) requireActivity().getOnBackPressedDispatcher().onBackPressed();
                    }))));
        }
        setMenu(menu);
        setFab(null, 0, null);

        String[] tabNames = {getString(R.string.tab_info), getString(R.string.tab_teams), getString(R.string.tab_calendar),
                getString(c.format == CompetitionFormat.KNOCKOUT ? R.string.tab_bracket : R.string.tab_standings),
                getString(R.string.tab_stats), getString(R.string.tab_discipline)};
        List<FeedItem.Chip> chips = new ArrayList<>();
        for (int i = 0; i < tabNames.length; i++) {
            final int index = i;
            chips.add(new FeedItem.Chip(tabNames[i], vm.tab == i, () -> {
                vm.tab = index;
                requestRender();
            }));
        }
        items.add(FeedItem.chips(chips));

        switch (vm.tab) {
            case ChampionshipViewModel.TAB_TEAMS: buildTeams(items, c, manager); break;
            case ChampionshipViewModel.TAB_CALENDAR: buildCalendar(items, c, matches, fav, manager); break;
            case ChampionshipViewModel.TAB_STANDINGS: buildStandings(items, c, matches, fav); break;
            case ChampionshipViewModel.TAB_STATS: buildStats(items); break;
            case ChampionshipViewModel.TAB_DISCIPLINE: buildDiscipline(items, c, manager); break;
            default: buildInfo(items, c, matches, manager); break;
        }
        return items;
    }

    // ------------------------------------------------------------------ infos

    private void buildInfo(List<FeedItem> items, Championship c, List<MatchDetails> matches, boolean manager) {
        FeedItem hero = FeedItem.of(FeedItem.HERO);
        hero.title = c.name;
        League l = vm.league.getValue();
        hero.subtitle = l == null ? null : l.name;
        hero.icon = R.drawable.ic_trophy;
        hero.badge = Labels.format(requireContext(), c.format);
        hero.stats = new String[]{String.valueOf(vm.approvedTeamIds(null).size()), getString(R.string.stat_teams),
                vm.validatedCount() + "/" + matches.size(), getString(R.string.stat_played),
                String.valueOf(vm.totalGoals()), getString(R.string.stat_goals)};
        items.add(hero);

        if (manager) addManagerActions(items, c, matches);
        addTeamManagerActions(items, c);

        if (l != null) {
            FeedItem league = FeedItem.info(getString(R.string.field_league), l.name);
            league.highlighted = true;
            league.onClick = () -> open(LeagueFragment.newInstance(l.id));
            items.add(league);
        }
        items.add(FeedItem.info(getString(R.string.field_season), c.season));
        items.add(FeedItem.info(getString(R.string.field_category), c.category));
        items.add(FeedItem.info(getString(R.string.field_format), Labels.format(requireContext(), c.format)));
        if (c.format == CompetitionFormat.GROUPS_KNOCKOUT) {
            items.add(FeedItem.info(getString(R.string.field_groups_config),
                    getString(R.string.groups_config_value, c.groupCount, c.qualifiersPerGroup)));
        }
        items.add(FeedItem.info(getString(R.string.field_dates),
                (c.startDate == 0 ? "?" : Fmt.date(c.startDate)) + " → " + (c.endDate == 0 ? "?" : Fmt.date(c.endDate))));
        items.add(FeedItem.info(getString(R.string.field_points),
                getString(R.string.points_value, c.pointsWin, c.pointsDraw, c.pointsLoss)));
        items.add(FeedItem.info(getString(R.string.field_tiebreak), Labels.tiebreak(requireContext(), c.tiebreak)));
        FeedItem reg = FeedItem.info(getString(R.string.field_registrations),
                getString(c.registrationOpen ? R.string.registration_open : R.string.registration_closed));
        reg.highlighted = c.registrationOpen;
        items.add(reg);
        items.add(section(R.string.field_rules));
        items.add(FeedItem.text(c.rules == null || c.rules.isEmpty() ? getString(R.string.rules_none) : c.rules));
    }

    private void addManagerActions(List<FeedItem> items, Championship c, List<MatchDetails> matches) {
        int pending = 0;
        List<Registration> regs = vm.registrations.getValue();
        if (regs != null) for (Registration r : regs) if (r.status == RegistrationStatus.PENDING) pending++;
        if (pending > 0) {
            FeedItem banner = FeedItem.banner(getResources().getQuantityString(R.plurals.pending_registrations, pending, pending));
            banner.actionLabel = getString(R.string.review);
            banner.onAction = () -> {
                vm.tab = ChampionshipViewModel.TAB_TEAMS;
                requestRender();
            };
            items.add(banner);
        }
        if (matches.isEmpty()) {
            items.add(FeedItem.action(getString(R.string.schedule_generate), R.drawable.ic_calendar,
                    () -> ChampionshipForms.schedule(requireContext(), c)));
        } else {
            int toValidate = 0;
            for (MatchDetails d : matches) if (d.match.status == com.dzleague.app.model.MatchStatus.FINISHED && !d.match.resultValidated) toValidate++;
            if (toValidate > 0) {
                FeedItem banner = FeedItem.banner(getResources().getQuantityString(R.plurals.results_to_validate, toValidate, toValidate));
                banner.actionLabel = getString(R.string.see);
                banner.onAction = () -> {
                    vm.tab = ChampionshipViewModel.TAB_CALENDAR;
                    requestRender();
                };
                items.add(banner);
            }
        }
    }

    /** Responsable d'équipe : inscrire son équipe si les inscriptions sont ouvertes. */
    private void addTeamManagerActions(List<FeedItem> items, Championship c) {
        User me = user();
        if (me == null || me.teamId == null || !c.registrationOpen) return;
        List<Registration> regs = vm.registrations.getValue();
        if (regs != null) for (Registration r : regs) if (r.teamId == me.teamId) return;
        Team team = teamMap().get(me.teamId);
        if (team == null) return;
        items.add(FeedItem.action(getString(R.string.register_my_team, team.name), R.drawable.ic_add,
                () -> app.competitions.registerTeam(c.id, team.id, done(R.string.registration_sent))));
    }

    // ------------------------------------------------------------------ équipes

    private void buildTeams(List<FeedItem> items, Championship c, boolean manager) {
        Map<Long, Team> teams = teamMap();
        List<Registration> regs = vm.registrations.getValue();
        if (regs == null || regs.isEmpty()) {
            items.add(emptyItem(R.drawable.ic_group, R.string.registrations_empty,
                    c.registrationOpen ? R.string.registrations_empty_hint : 0));
            return;
        }
        if (manager && c.registrationOpen) {
            List<Team> candidates = new ArrayList<>();
            Set<Long> registered = new HashSet<>();
            for (Registration r : regs) registered.add(r.teamId);
            for (Team t : teams.values()) if (!registered.contains(t.id)) candidates.add(t);
            if (!candidates.isEmpty()) {
                items.add(FeedItem.action(getString(R.string.register_team), R.drawable.ic_add, () -> {
                    String[] names = new String[candidates.size()];
                    for (int i = 0; i < names.length; i++) names[i] = candidates.get(i).name;
                    FormDialog.pick(requireContext(), getString(R.string.register_team), names,
                            i -> app.competitions.registerTeam(c.id, candidates.get(i).id, done(R.string.registration_done)));
                }));
            }
        }
        User me = user();
        for (Registration r : regs) {
            Team t = teams.get(r.teamId);
            if (t == null) continue;
            FeedItem row = FeedItem.row(t.name, t.commune);
            row.team = t;
            row.imageUri = t.logoUri;
            if (r.groupName != null) row.trailing = r.groupName;
            if (r.status != RegistrationStatus.APPROVED) {
                row.badge = Labels.registration(requireContext(), r.status);
                row.highlighted = r.status == RegistrationStatus.PENDING;
            }
            row.onClick = () -> open(TeamFragment.newInstance(t.id));
            boolean ownTeam = me != null && me.teamId != null && me.teamId == t.id;
            if (manager && r.status == RegistrationStatus.PENDING) {
                row.subtitle = t.commune + " • " + getString(R.string.tap_to_review);
                row.onClick = () -> FormDialog.pick(requireContext(), t.name, new String[]{getString(R.string.approve),
                        getString(R.string.reject), getString(R.string.open_team)}, which -> {
                    if (which == 0) app.competitions.setRegistrationStatus(r.id, RegistrationStatus.APPROVED, done(R.string.registration_approved));
                    else if (which == 1) app.competitions.setRegistrationStatus(r.id, RegistrationStatus.REJECTED, done(R.string.registration_rejected));
                    else open(TeamFragment.newInstance(t.id));
                });
            } else if ((ownTeam || manager) && (vm.matches.getValue() == null || vm.matches.getValue().isEmpty())) {
                row.onLongClick = () -> FormDialog.confirm(requireContext(), getString(R.string.registration_withdraw),
                        getString(R.string.registration_withdraw_msg, t.name),
                        () -> app.competitions.withdrawRegistration(r.id, done(R.string.registration_withdrawn)));
            }
            items.add(row);
        }
    }

    // ------------------------------------------------------------------ calendrier

    private void buildCalendar(List<FeedItem> items, Championship c, List<MatchDetails> matches, FavoriteSet fav,
                               boolean manager) {
        if (matches.isEmpty()) {
            FeedItem empty = emptyItem(R.drawable.ic_calendar, R.string.schedule_empty,
                    manager ? R.string.schedule_empty_manager : R.string.schedule_empty_hint);
            if (manager) {
                empty.actionLabel = getString(R.string.schedule_generate);
                empty.onAction = () -> ChampionshipForms.schedule(requireContext(), c);
            }
            items.add(empty);
            return;
        }
        Map<String, List<MatchDetails>> byStage = new LinkedHashMap<>();
        for (MatchDetails d : matches) {
            String key = d.match.knockout ? d.match.stage : getString(R.string.stage_round, d.match.round);
            byStage.computeIfAbsent(d.match.round + "|" + key, k -> new ArrayList<>()).add(d);
        }
        for (Map.Entry<String, List<MatchDetails>> e : byStage.entrySet()) {
            List<MatchDetails> group = e.getValue();
            String title = e.getKey().substring(e.getKey().indexOf('|') + 1);
            FeedItem section = FeedItem.section(title, Fmt.day(group.get(0).match.kickoff),
                    group.get(0).match.knockout ? R.color.secondary : R.color.primary);
            items.add(section);
            for (MatchDetails d : group) {
                FeedItem card = MatchItems.card(this, d, fav, false);
                if (d.match.groupName != null && !d.match.knockout) {
                    card.subtitle = getString(R.string.stage_group, d.match.groupName);
                }
                items.add(card);
            }
        }
    }

    // ------------------------------------------------------------------ classement

    private void buildStandings(List<FeedItem> items, Championship c, List<MatchDetails> matches, FavoriteSet fav) {
        Map<Long, Team> teams = teamMap();
        if (c.format == CompetitionFormat.ROUND_ROBIN) {
            items.add(FeedItem.banner(getString(R.string.standings_note)));
            addTable(items, vm.standings(null), teams, fav, 0, null);
        } else if (c.format == CompetitionFormat.GROUPS_KNOCKOUT) {
            if (vm.groups().isEmpty()) {
                items.add(emptyItem(R.drawable.ic_bar_chart, R.string.standings_empty, R.string.schedule_empty_hint));
            }
            for (String g : vm.groups()) {
                addTable(items, vm.standings(g), teams, fav, c.qualifiersPerGroup, getString(R.string.stage_group, g));
            }
            addBracket(items, matches, teams, fav);
        } else {
            addBracket(items, matches, teams, fav);
        }
    }

    private void addTable(List<FeedItem> items, List<StandingRow> table, Map<Long, Team> teams, FavoriteSet fav,
                          int qualifiers, String title) {
        if (title != null) items.add(FeedItem.section(title, null, R.color.tertiary));
        if (table.isEmpty()) {
            items.add(emptyItem(R.drawable.ic_bar_chart, R.string.standings_empty, 0));
            return;
        }
        FeedItem header = FeedItem.of(FeedItem.STANDING);
        header.header = true;
        header.title = title == null ? "all" : title;
        items.add(header);
        for (StandingRow r : table) {
            FeedItem row = FeedItem.of(FeedItem.STANDING);
            row.standing = r;
            row.title = title;
            row.team = teams.get(r.teamId);
            row.highlighted = fav.has(FavoriteType.TEAM, r.teamId);
            row.qualified = qualifiers > 0 && r.rank <= qualifiers;
            row.onClick = () -> open(TeamFragment.newInstance(r.teamId));
            items.add(row);
        }
    }

    private void addBracket(List<FeedItem> items, List<MatchDetails> matches, Map<Long, Team> teams, FavoriteSet fav) {
        Map<String, List<MatchDetails>> rounds = new LinkedHashMap<>();
        for (MatchDetails d : matches) if (d.match.knockout) rounds.computeIfAbsent(d.match.round + "|" + d.match.stage, k -> new ArrayList<>()).add(d);
        if (rounds.isEmpty()) {
            items.add(FeedItem.banner(getString(R.string.bracket_pending)));
            return;
        }
        items.add(section(R.string.final_phase));
        MatchDetails last = null;
        for (Map.Entry<String, List<MatchDetails>> e : rounds.entrySet()) {
            items.add(FeedItem.section(e.getKey().substring(e.getKey().indexOf('|') + 1), null, R.color.secondary));
            for (MatchDetails d : e.getValue()) {
                items.add(MatchItems.card(this, d, fav, false));
                last = d;
            }
        }
        if (last != null && "Finale".equals(last.match.stage) && last.match.resultValidated && last.match.winnerId() != 0) {
            Team champion = teams.get(last.match.winnerId());
            FeedItem row = FeedItem.row(getString(R.string.champion), champion == null ? "?" : champion.name);
            row.icon = R.drawable.ic_trophy;
            row.accent = R.color.tertiary;
            if (champion != null) row.onClick = () -> open(TeamFragment.newInstance(champion.id));
            items.add(row);
        }
    }

    // ------------------------------------------------------------------ statistiques

    private void buildStats(List<FeedItem> items) {
        Map<Long, Team> teams = teamMap();
        Map<Long, Player> players = playerMap();
        items.add(section(R.string.top_scorers));
        List<PlayerStat> scorers = vm.topScorers();
        if (scorers.isEmpty()) items.add(emptyItem(R.drawable.ic_soccer, R.string.stats_empty, R.string.stats_empty_hint));
        int rank = 1;
        for (PlayerStat s : scorers) {
            Player p = players.get(s.playerId);
            Team t = teams.get(s.teamId);
            FeedItem row = FeedItem.row(rank++ + ". " + (p == null ? getString(R.string.unknown_player) : p.fullName()),
                    (t == null ? "" : t.name) + (s.penalties > 0 ? " • " + getString(R.string.penalties_count, s.penalties) : ""));
            row.team = t;
            row.trailing = String.valueOf(s.goals);
            if (p != null) row.onClick = () -> open(PlayerFragment.newInstance(p.id));
            items.add(row);
        }

        Championship c = vm.championship.getValue();
        List<StandingRow> table = new ArrayList<>();
        if (c != null && c.format == CompetitionFormat.GROUPS_KNOCKOUT) {
            for (String g : vm.groups()) table.addAll(vm.standings(g));
        } else {
            table = vm.standings(null);
        }
        List<StandingRow> defenses = StandingsCalculator.bestDefenses(table);
        if (!defenses.isEmpty()) {
            items.add(section(R.string.best_defenses));
            for (int i = 0; i < Math.min(5, defenses.size()); i++) {
                StandingRow r = defenses.get(i);
                Team t = teams.get(r.teamId);
                FeedItem row = FeedItem.row(t == null ? "?" : t.name, getString(R.string.matches_played, r.played));
                row.team = t;
                row.trailing = String.valueOf(r.goalsAgainst);
                row.onClick = () -> open(TeamFragment.newInstance(r.teamId));
                items.add(row);
            }
            items.add(section(R.string.team_stats));
            List<StandingRow> attack = new ArrayList<>(table);
            attack.sort((a, b) -> Integer.compare(b.goalsFor, a.goalsFor));
            for (StandingRow r : attack) {
                if (r.played == 0) continue;
                Team t = teams.get(r.teamId);
                FeedItem row = FeedItem.row(t == null ? "?" : t.name,
                        getString(R.string.team_record, r.won, r.drawn, r.lost, r.goalsFor, r.goalsAgainst));
                row.team = t;
                row.trailing = String.valueOf(r.goalsFor);
                row.onClick = () -> open(TeamFragment.newInstance(r.teamId));
                items.add(row);
            }
        }
        List<PlayerStat> carded = vm.mostCarded();
        if (!carded.isEmpty()) {
            items.add(section(R.string.most_carded));
            for (PlayerStat s : carded) {
                Player p = players.get(s.playerId);
                Team t = teams.get(s.teamId);
                FeedItem row = FeedItem.row(p == null ? getString(R.string.unknown_player) : p.fullName(),
                        (t == null ? "" : t.name));
                row.team = t;
                row.trailing = getString(R.string.cards_value, s.yellow, s.red);
                if (p != null) row.onClick = () -> open(PlayerFragment.newInstance(p.id));
                items.add(row);
            }
        }
    }

    // ------------------------------------------------------------------ discipline

    private void buildDiscipline(List<FeedItem> items, Championship c, boolean manager) {
        Map<Long, Team> teams = teamMap();
        Map<Long, Player> players = playerMap();
        items.add(FeedItem.banner(getString(R.string.discipline_note)));
        if (manager) {
            items.add(FeedItem.action(getString(R.string.sanction_new), R.drawable.ic_shield, () -> {
                Set<Long> approved = new HashSet<>(vm.approvedTeamIds(null));
                List<Player> candidates = new ArrayList<>();
                List<Player> all = vm.players.getValue();
                if (all != null) for (Player p : all) if (approved.contains(p.teamId)) candidates.add(p);
                ChampionshipForms.sanction(requireContext(), c.id, candidates, teams);
            }));
        }
        List<Sanction> sanctions = vm.sanctions.getValue();
        if (sanctions == null || sanctions.isEmpty()) {
            items.add(emptyItem(R.drawable.ic_shield, R.string.sanctions_empty, 0));
            return;
        }
        for (Sanction s : sanctions) {
            Player p = players.get(s.playerId);
            Team t = teams.get(s.teamId);
            String what = s.type == SanctionType.SUSPENSION
                    ? getResources().getQuantityString(R.plurals.suspension_matches, s.matches, s.matches)
                    : getString(s.type == SanctionType.WARNING ? R.string.sanction_warning : R.string.sanction_fine);
            FeedItem row = FeedItem.row(p == null ? getString(R.string.unknown_player) : p.fullName(),
                    (t == null ? "" : t.name + " • ") + s.reason + " • " + Fmt.date(s.createdAt));
            row.team = t;
            row.badge = what;
            row.highlighted = s.type == SanctionType.SUSPENSION;
            if (p != null) row.onClick = () -> open(PlayerFragment.newInstance(p.id));
            if (manager) {
                row.onLongClick = () -> FormDialog.confirm(requireContext(), getString(R.string.sanction_delete),
                        getString(R.string.sanction_delete_msg), () -> app.matches.deleteSanction(s.id, done(R.string.deleted)));
            }
            items.add(row);
        }
    }
}
