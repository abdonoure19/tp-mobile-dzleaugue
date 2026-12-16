package com.dzleague.app.ui.match;

import android.content.Context;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.model.EventType;
import com.dzleague.app.model.Match;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchEvent;
import com.dzleague.app.model.Player;
import com.dzleague.app.ui.common.FormDialog;
import com.dzleague.app.ui.common.Labels;
import com.dzleague.app.ui.common.MatchUi;

import java.util.ArrayList;
import java.util.List;

/** Formulaires de gestion d'un match (organisateur). */
public final class MatchForms {

    private MatchForms() {}

    public static void addEvent(Context context, MatchDetails d, List<Player> homePlayers, List<Player> awayPlayers) {
        AppContainer app = AppContainer.get(context);
        Match m = d.match;
        String[] teams = {d.home.name, d.away.name};
        EventType[] types = EventType.values();
        int minute = m.status == com.dzleague.app.model.MatchStatus.LIVE
                ? MatchUi.liveMinute(m, System.currentTimeMillis()) : 90;
        // la liste des joueurs dépend de l'équipe : on la choisit dans une 2e étape
        new FormDialog(context, context.getString(R.string.event_new))
                .choice("type", context.getString(R.string.field_event_type), Labels.all(context, types), 0)
                .choice("team", context.getString(R.string.field_event_team), teams, 0)
                .number("minute", context.getString(R.string.field_minute), minute, true)
                .note(context.getString(R.string.event_note))
                .show(context.getString(R.string.next), f -> {
                    EventType type = types[Math.max(0, f.choice("type"))];
                    boolean home = f.choice("team") <= 0;
                    int min = f.integer("minute", minute);
                    f.finish(null);
                    choosePlayers(context, app, m, type, home ? m.homeTeamId : m.awayTeamId,
                            home ? homePlayers : awayPlayers, min);
                });
    }

    private static void choosePlayers(Context context, AppContainer app, Match m, EventType type, long teamId,
                                      List<Player> squad, int minute) {
        List<Player> players = squad == null ? new ArrayList<>() : squad;
        String[] labels = new String[players.size() + 1];
        labels[0] = context.getString(R.string.player_unknown_option);
        for (int i = 0; i < players.size(); i++) labels[i + 1] = players.get(i).number + ". " + players.get(i).fullName();
        FormDialog form = new FormDialog(context, Labels.event(context, type))
                .choice("player", context.getString(type == EventType.SUBSTITUTION ? R.string.field_player_out
                        : type == EventType.OWN_GOAL ? R.string.field_player_own_goal : R.string.field_player), labels, 0);
        if (type == EventType.SUBSTITUTION) {
            form.choice("in", context.getString(R.string.field_player_in), labels, 0);
        }
        form.show(context.getString(R.string.save), f -> {
            MatchEvent e = new MatchEvent();
            e.matchId = m.id;
            e.type = type;
            e.minute = minute;
            e.teamId = teamId;
            int idx = f.choice("player");
            e.playerId = idx <= 0 ? null : players.get(idx - 1).id;
            if (type == EventType.SUBSTITUTION) {
                int in = f.choice("in");
                e.relatedPlayerId = in <= 0 ? null : players.get(in - 1).id;
            }
            app.matches.addEvent(e, f::finish);
        });
    }

    public static void reschedule(Context context, Match m) {
        AppContainer app = AppContainer.get(context);
        new FormDialog(context, context.getString(R.string.match_reschedule))
                .dateTime("kickoff", context.getString(R.string.field_kickoff), m.kickoff)
                .text("stadium", context.getString(R.string.field_stadium), m.stadium, true)
                .note(context.getString(R.string.reschedule_note))
                .show(context.getString(R.string.save), f ->
                        app.matches.reschedule(m.id, f.millis("kickoff"), f.text("stadium"), f::finish));
    }

    public static void postpone(Context context, Match m, boolean cancel) {
        AppContainer app = AppContainer.get(context);
        new FormDialog(context, context.getString(cancel ? R.string.match_cancel : R.string.match_postpone))
                .text("reason", context.getString(R.string.field_reason), null, true)
                .show(context.getString(R.string.confirm), f -> {
                    if (cancel) app.matches.cancel(m.id, f.text("reason"), f::finish);
                    else app.matches.postpone(m.id, f.text("reason"), f::finish);
                });
    }

    public static void score(Context context, Match m) {
        AppContainer app = AppContainer.get(context);
        new FormDialog(context, context.getString(R.string.match_score))
                .number("home", context.getString(R.string.field_home_score), m.homeScore, true)
                .number("away", context.getString(R.string.field_away_score), m.awayScore, true)
                .note(context.getString(R.string.score_note))
                .show(context.getString(R.string.save), f ->
                        app.matches.setScore(m.id, f.integer("home", -1), f.integer("away", -1), f::finish));
    }

    public static void validate(Context context, MatchDetails d) {
        AppContainer app = AppContainer.get(context);
        Match m = d.match;
        if (m.knockout && m.homeScore == m.awayScore) {
            new FormDialog(context, context.getString(R.string.match_validate))
                    .note(context.getString(R.string.shootout_note))
                    .choice("winner", context.getString(R.string.field_shootout_winner),
                            new String[]{d.home.name, d.away.name}, -1)
                    .show(context.getString(R.string.validate), f -> {
                        int w = f.choice("winner");
                        if (w < 0) {
                            f.finish(context.getString(R.string.err_winner_required));
                            return;
                        }
                        app.matches.validate(m.id, w == 0 ? m.homeTeamId : m.awayTeamId, f::finish);
                    });
            return;
        }
        FormDialog.confirm(context, context.getString(R.string.match_validate),
                context.getString(R.string.validate_msg, d.home.name, m.homeScore, m.awayScore, d.away.name),
                () -> app.matches.validate(m.id, null, error -> {
                    if (error != null) android.widget.Toast.makeText(context, error, android.widget.Toast.LENGTH_LONG).show();
                }));
    }
}
