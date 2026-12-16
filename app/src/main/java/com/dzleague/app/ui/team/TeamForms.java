package com.dzleague.app.ui.team;

import android.content.Context;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Position;
import com.dzleague.app.model.Team;
import com.dzleague.app.ui.common.FormDialog;
import com.dzleague.app.ui.common.Labels;

public final class TeamForms {

    /** Couleurs proposées pour l'écusson (reprennent la palette de l'application). */
    private static final int[] COLORS = {0xFF42EF83, 0xFFFFFFFF, 0xFF68DBA9, 0xFFFFC989, 0xFF64B5F6, 0xFFE57373,
            0xFFFFD54F, 0xFFBA68C8};
    private static final int[] COLOR_NAMES = {R.string.color_green, R.string.color_white, R.string.color_mint,
            R.string.color_orange, R.string.color_blue, R.string.color_red, R.string.color_yellow, R.string.color_purple};

    private TeamForms() {}

    public static void editTeam(Context context, Team existing) {
        AppContainer app = AppContainer.get(context);
        Team t = existing == null ? new Team() : existing;
        String[] colors = new String[COLORS.length];
        int selected = 0;
        for (int i = 0; i < COLORS.length; i++) {
            colors[i] = context.getString(COLOR_NAMES[i]);
            if (COLORS[i] == t.color) selected = i;
        }
        new FormDialog(context, context.getString(existing == null ? R.string.team_new : R.string.team_edit))
                .text("name", context.getString(R.string.field_name), t.name, true)
                .text("short", context.getString(R.string.field_short_name), t.shortName, false)
                .text("commune", context.getString(R.string.field_commune), t.commune, true)
                .text("wilaya", context.getString(R.string.field_wilaya), t.wilaya, false)
                .text("stadium", context.getString(R.string.field_stadium), t.stadium, false)
                .number("founded", context.getString(R.string.field_founded), t.foundedYear == 0 ? null : t.foundedYear, false)
                .choice("color", context.getString(R.string.field_color), colors, selected)
                .show(context.getString(R.string.save), f -> {
                    t.name = f.text("name");
                    t.shortName = f.text("short");
                    t.commune = f.text("commune");
                    t.wilaya = f.text("wilaya");
                    t.stadium = f.text("stadium");
                    t.foundedYear = f.integer("founded", 0);
                    t.color = COLORS[Math.max(0, f.choice("color"))];
                    app.teams.saveTeam(t, f::finish);
                });
    }

    public static void editPlayer(Context context, Player existing, long teamId) {
        AppContainer app = AppContainer.get(context);
        Player p = existing == null ? new Player() : existing;
        if (existing == null) p.teamId = teamId;
        new FormDialog(context, context.getString(existing == null ? R.string.player_new : R.string.player_edit))
                .text("first", context.getString(R.string.field_first_name), p.firstName, false)
                .text("last", context.getString(R.string.field_last_name), p.lastName, true)
                .number("number", context.getString(R.string.field_number), p.number == 0 ? null : p.number, true)
                .choice("position", context.getString(R.string.field_position),
                        Labels.all(context, Position.values()), p.position.ordinal())
                .number("birth", context.getString(R.string.field_birth_year), p.birthYear == 0 ? null : p.birthYear, false)
                .check("captain", context.getString(R.string.field_captain), p.captain)
                .show(context.getString(R.string.save), f -> {
                    p.firstName = f.text("first");
                    p.lastName = f.text("last");
                    p.number = f.integer("number", 0);
                    p.position = Position.values()[Math.max(0, f.choice("position"))];
                    p.birthYear = f.integer("birth", 0);
                    p.captain = f.checked("captain");
                    app.teams.savePlayer(p, f::finish);
                });
    }
}
