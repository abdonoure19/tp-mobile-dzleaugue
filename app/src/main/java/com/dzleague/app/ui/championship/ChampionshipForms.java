package com.dzleague.app.ui.championship;

import android.content.Context;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.CompetitionFormat;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Sanction;
import com.dzleague.app.model.SanctionType;
import com.dzleague.app.model.Team;
import com.dzleague.app.model.TiebreakRule;
import com.dzleague.app.ui.common.Fmt;
import com.dzleague.app.ui.common.FormDialog;
import com.dzleague.app.ui.common.Labels;

import java.util.Calendar;
import java.util.List;
import java.util.Map;

public final class ChampionshipForms {

    private ChampionshipForms() {}

    public static void edit(Context context, Championship existing, long leagueId) {
        AppContainer app = AppContainer.get(context);
        Championship c = existing == null ? new Championship() : existing;
        if (existing == null) {
            c.leagueId = leagueId;
            int year = Calendar.getInstance().get(Calendar.YEAR);
            c.season = year + "-" + (year + 1);
            c.category = context.getString(R.string.category_seniors);
            c.startDate = Fmt.addDays(Fmt.startOfDay(System.currentTimeMillis()), 14) + 12 * 3_600_000L;
            c.endDate = Fmt.addDays(c.startDate, 120);
            c.rules = context.getString(R.string.rules_default);
        }
        new FormDialog(context, context.getString(existing == null ? R.string.championship_new : R.string.championship_edit))
                .text("name", context.getString(R.string.field_name), c.name, true)
                .text("season", context.getString(R.string.field_season), c.season, true)
                .text("category", context.getString(R.string.field_category), c.category, true)
                .choice("format", context.getString(R.string.field_format),
                        Labels.all(context, CompetitionFormat.values()), c.format.ordinal())
                .date("start", context.getString(R.string.field_start), c.startDate)
                .date("end", context.getString(R.string.field_end), c.endDate)
                .number("win", context.getString(R.string.field_points_win), c.pointsWin, true)
                .number("draw", context.getString(R.string.field_points_draw), c.pointsDraw, true)
                .number("loss", context.getString(R.string.field_points_loss), c.pointsLoss, true)
                .choice("tiebreak", context.getString(R.string.field_tiebreak),
                        Labels.all(context, TiebreakRule.values()), c.tiebreak.ordinal())
                .number("groups", context.getString(R.string.field_group_count), c.groupCount, false)
                .number("qualifiers", context.getString(R.string.field_qualifiers), c.qualifiersPerGroup, false)
                .note(context.getString(R.string.groups_note))
                .check("open", context.getString(R.string.field_registration_open), c.registrationOpen)
                .multiline("rules", context.getString(R.string.field_rules), c.rules)
                .show(context.getString(R.string.save), f -> {
                    c.name = f.text("name");
                    c.season = f.text("season");
                    c.category = f.text("category");
                    c.format = CompetitionFormat.values()[Math.max(0, f.choice("format"))];
                    c.startDate = f.millis("start");
                    c.endDate = f.millis("end");
                    c.pointsWin = f.integer("win", 3);
                    c.pointsDraw = f.integer("draw", 1);
                    c.pointsLoss = f.integer("loss", 0);
                    c.tiebreak = TiebreakRule.values()[Math.max(0, f.choice("tiebreak"))];
                    c.groupCount = f.integer("groups", 2);
                    c.qualifiersPerGroup = f.integer("qualifiers", 2);
                    c.registrationOpen = f.checked("open");
                    c.rules = f.text("rules");
                    app.competitions.saveChampionship(c, f::finish);
                });
    }

    public static void schedule(Context context, Championship c) {
        AppContainer app = AppContainer.get(context);
        long first = c.startDate > System.currentTimeMillis() ? c.startDate
                : Fmt.addDays(Fmt.startOfDay(System.currentTimeMillis()), 7) + 15 * 3_600_000L;
        new FormDialog(context, context.getString(R.string.schedule_generate))
                .note(context.getString(R.string.schedule_note, Labels.format(context, c.format)))
                .dateTime("first", context.getString(R.string.field_first_kickoff), first)
                .number("interval", context.getString(R.string.field_interval), 7, true)
                .show(context.getString(R.string.generate), f ->
                        app.competitions.generateSchedule(c.id, f.millis("first"), f.integer("interval", 7), f::finish));
    }

    public static void sanction(Context context, long championshipId, List<Player> players, Map<Long, Team> teams) {
        AppContainer app = AppContainer.get(context);
        String[] labels = new String[players.size()];
        for (int i = 0; i < players.size(); i++) {
            Player p = players.get(i);
            Team t = teams.get(p.teamId);
            labels[i] = p.fullName() + " (" + (t == null ? "?" : t.shortName) + ")";
        }
        String[] types = {context.getString(R.string.sanction_suspension), context.getString(R.string.sanction_warning),
                context.getString(R.string.sanction_fine)};
        new FormDialog(context, context.getString(R.string.sanction_new))
                .choice("player", context.getString(R.string.field_player), labels, -1)
                .choice("type", context.getString(R.string.field_sanction_type), types, 0)
                .number("matches", context.getString(R.string.field_sanction_matches), 1, false)
                .text("reason", context.getString(R.string.field_reason), null, true)
                .show(context.getString(R.string.save), f -> {
                    int idx = f.choice("player");
                    if (idx < 0) {
                        f.finish(context.getString(R.string.err_choose_player));
                        return;
                    }
                    Sanction s = new Sanction();
                    s.championshipId = championshipId;
                    s.playerId = players.get(idx).id;
                    s.type = SanctionType.values()[Math.max(0, f.choice("type"))];
                    s.matches = s.type == SanctionType.SUSPENSION ? f.integer("matches", 1) : 0;
                    s.reason = f.text("reason");
                    app.matches.addSanction(s, f::finish);
                });
    }
}
