package com.dzleague.app.ui.player;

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
import com.dzleague.app.domain.EventInput;
import com.dzleague.app.domain.PlayerStat;
import com.dzleague.app.domain.PlayerStatsCalculator;
import com.dzleague.app.domain.RolePolicy;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchEvent;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Sanction;
import com.dzleague.app.model.SanctionType;
import com.dzleague.app.model.Team;
import com.dzleague.app.ui.common.FeedFragment;
import com.dzleague.app.ui.common.FeedItem;
import com.dzleague.app.ui.common.Fmt;
import com.dzleague.app.ui.common.FormDialog;
import com.dzleague.app.ui.common.Labels;
import com.dzleague.app.ui.match.MatchFragment;
import com.dzleague.app.ui.team.TeamForms;
import com.dzleague.app.ui.team.TeamFragment;
import com.dzleague.app.util.LiveDataUtils;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Profil individuel d'un joueur : identité, statistiques, sanctions, historique. */
public class PlayerFragment extends FeedFragment {

    private static final String ARG_ID = "id";
    private long playerId;
    private LiveData<Player> player;
    private LiveData<Team> team;
    private LiveData<List<MatchEvent>> events;
    private LiveData<List<Sanction>> sanctions;
    private LiveData<List<MatchDetails>> teamMatches;

    private final ActivityResultLauncher<String[]> pickPhoto =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(), this::onPhotoPicked);

    public static PlayerFragment newInstance(long id) {
        PlayerFragment f = new PlayerFragment();
        Bundle b = new Bundle();
        b.putLong(ARG_ID, id);
        f.setArguments(b);
        return f;
    }

    @Override
    protected void onReady(@NonNull View view, @Nullable Bundle savedInstanceState) {
        playerId = requireArguments().getLong(ARG_ID);
        player = app.teams.player(playerId);
        team = LiveDataUtils.switchMap(player, p -> app.teams.team(p == null ? 0 : p.teamId));
        teamMatches = LiveDataUtils.switchMap(player, p -> app.matches.byTeam(p == null ? 0 : p.teamId));
        events = app.matches.playerEvents(playerId);
        sanctions = app.matches.playerSanctions(playerId);
        observe(player);
        observe(team);
        observe(teamMatches);
        observe(events);
        observe(sanctions);
    }

    private void onPhotoPicked(@Nullable Uri uri) {
        if (uri == null) return;
        try {
            requireContext().getContentResolver().takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
        } catch (SecurityException ignored) {
            // accès persistant non proposé par le fournisseur
        }
        app.teams.setPlayerPhoto(playerId, uri.toString(), done(R.string.photo_updated));
    }

    @Override
    protected List<FeedItem> build() {
        List<FeedItem> items = new ArrayList<>();
        Player p = player.getValue();
        Team t = team.getValue();
        if (p == null) {
            setTitle(R.string.loading);
            return items;
        }
        boolean manager = t != null && RolePolicy.canManageTeam(actor(), t.id, t.managerUserId == null ? 0 : t.managerUserId);
        setTitle(p.fullName());
        setSubtitle(t == null ? null : t.name);
        List<MenuAction> menu = new ArrayList<>();
        if (manager) {
            menu.add(new MenuAction(getString(R.string.player_edit), () -> TeamForms.editPlayer(requireContext(), p, p.teamId)));
            menu.add(new MenuAction(getString(R.string.photo_change), () -> pickPhoto.launch(new String[]{"image/*"})));
            if (p.photoUri != null) {
                menu.add(new MenuAction(getString(R.string.photo_remove),
                        () -> app.teams.setPlayerPhoto(p.id, null, done(R.string.photo_updated))));
            }
            if (!p.captain) {
                menu.add(new MenuAction(getString(R.string.make_captain),
                        () -> app.teams.setCaptain(p.id, done(R.string.captain_updated))));
            }
            menu.add(new MenuAction(getString(R.string.delete), () -> FormDialog.confirm(requireContext(),
                    getString(R.string.player_delete), getString(R.string.player_delete_msg, p.fullName()),
                    () -> app.teams.deletePlayer(p.id, error -> {
                        if (error != null) message(error);
                        else if (isAdded()) requireActivity().getOnBackPressedDispatcher().onBackPressed();
                    }))));
        }
        setMenu(menu);

        List<EventInput> inputs = new ArrayList<>();
        List<MatchEvent> list = events.getValue() == null ? new ArrayList<>() : events.getValue();
        for (MatchEvent e : list) {
            if (e.playerId != null && e.playerId == p.id) {
                inputs.add(new EventInput(e.matchId, e.type, e.teamId, p.id));
            }
        }
        PlayerStat stat = PlayerStatsCalculator.aggregate(inputs).get(p.id);

        FeedItem hero = FeedItem.of(FeedItem.HERO);
        hero.title = p.fullName();
        hero.subtitle = (t == null ? "" : t.name) + " • " + Labels.position(requireContext(), p.position);
        hero.crestText = String.valueOf(p.number);
        hero.crestColor = t == null ? 0 : t.color;
        hero.imageUri = p.photoUri;
        hero.badge = p.captain ? getString(R.string.captain) : null;
        hero.stats = new String[]{String.valueOf(stat == null ? 0 : stat.goals), getString(R.string.stat_goals),
                String.valueOf(stat == null ? 0 : stat.appearances), getString(R.string.stat_involved),
                (stat == null ? 0 : stat.yellow) + "/" + (stat == null ? 0 : stat.red), getString(R.string.stat_cards)};
        if (manager) hero.onImage = () -> pickPhoto.launch(new String[]{"image/*"});
        items.add(hero);
        items.add(FeedItem.banner(getString(R.string.player_stats_note)));

        items.add(FeedItem.info(getString(R.string.field_number), String.valueOf(p.number)));
        items.add(FeedItem.info(getString(R.string.field_position), Labels.position(requireContext(), p.position)));
        if (p.birthYear > 0) items.add(FeedItem.info(getString(R.string.field_birth_year), String.valueOf(p.birthYear)));
        if (t != null) {
            FeedItem teamRow = FeedItem.info(getString(R.string.field_team), t.name);
            teamRow.highlighted = true;
            teamRow.onClick = () -> open(TeamFragment.newInstance(t.id));
            items.add(teamRow);
        }

        List<Sanction> sanctionList = sanctions.getValue();
        if (sanctionList != null && !sanctionList.isEmpty()) {
            items.add(section(R.string.tab_discipline));
            for (Sanction s : sanctionList) {
                FeedItem row = FeedItem.row(s.reason, Fmt.date(s.createdAt));
                row.icon = R.drawable.ic_shield;
                row.accent = R.color.error;
                row.badge = s.type == SanctionType.SUSPENSION
                        ? getResources().getQuantityString(R.plurals.suspension_matches, s.matches, s.matches)
                        : getString(s.type == SanctionType.WARNING ? R.string.sanction_warning : R.string.sanction_fine);
                items.add(row);
            }
        }

        items.add(section(R.string.history));
        Map<Long, MatchDetails> byId = new HashMap<>();
        if (teamMatches.getValue() != null) for (MatchDetails d : teamMatches.getValue()) byId.put(d.match.id, d);
        boolean any = false;
        for (MatchEvent e : list) {
            MatchDetails d = byId.get(e.matchId);
            String opponent = "";
            if (d != null) {
                Team other = d.match.homeTeamId == p.teamId ? d.away : d.home;
                opponent = other == null ? "" : getString(R.string.versus, other.name);
            }
            String what = Labels.event(requireContext(), e.type);
            if (e.relatedPlayerId != null && e.relatedPlayerId == p.id) what = getString(R.string.sub_in);
            FeedItem row = FeedItem.row(what + " • " + e.minute + "'",
                    opponent + (d == null ? "" : " • " + Fmt.date(d.match.kickoff)));
            row.icon = e.type.isGoal() ? R.drawable.ic_soccer : e.type == com.dzleague.app.model.EventType.SUBSTITUTION
                    ? R.drawable.ic_swap : R.drawable.ic_card;
            row.accent = e.type == com.dzleague.app.model.EventType.RED_CARD ? R.color.card_red
                    : e.type == com.dzleague.app.model.EventType.YELLOW_CARD ? R.color.card_yellow : R.color.primary;
            row.onClick = () -> open(MatchFragment.newInstance(e.matchId));
            items.add(row);
            any = true;
        }
        if (!any) items.add(emptyItem(R.drawable.ic_soccer, R.string.history_empty, 0));
        return items;
    }
}
