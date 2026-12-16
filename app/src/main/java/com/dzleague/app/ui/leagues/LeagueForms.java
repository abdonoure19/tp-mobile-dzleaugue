package com.dzleague.app.ui.leagues;

import android.content.Context;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.domain.RolePolicy;
import com.dzleague.app.model.League;
import com.dzleague.app.model.Role;
import com.dzleague.app.model.User;
import com.dzleague.app.ui.common.FormDialog;

import java.util.ArrayList;
import java.util.List;

/** Formulaire de création / modification d'une ligue. */
public final class LeagueForms {

    private LeagueForms() {}

    public static void edit(Context context, League existing, List<User> users) {
        AppContainer app = AppContainer.get(context);
        boolean admin = RolePolicy.isAdmin(app.session.actor());
        League league = existing == null ? new League() : existing;
        FormDialog form = new FormDialog(context, context.getString(existing == null ? R.string.league_new : R.string.league_edit))
                .text("name", context.getString(R.string.field_name), league.name, true)
                .text("wilaya", context.getString(R.string.field_wilaya), league.wilaya, true)
                .multiline("description", context.getString(R.string.field_description), league.description);
        List<User> organizers = new ArrayList<>();
        if (admin && users != null) {
            for (User u : users) if (u.role == Role.ORGANIZER || u.role == Role.ADMIN) organizers.add(u);
            String[] labels = new String[organizers.size() + 1];
            labels[0] = context.getString(R.string.none);
            int selected = 0;
            for (int i = 0; i < organizers.size(); i++) {
                User u = organizers.get(i);
                labels[i + 1] = u.displayName + " (@" + u.username + ")";
                if (league.organizerId != null && league.organizerId == u.id) selected = i + 1;
            }
            form.choice("organizer", context.getString(R.string.field_organizer), labels, selected);
        }
        form.show(context.getString(R.string.save), f -> {
            league.name = f.text("name");
            league.wilaya = f.text("wilaya");
            league.description = f.text("description");
            if (admin) {
                int idx = f.choice("organizer");
                league.organizerId = idx <= 0 ? null : organizers.get(idx - 1).id;
            }
            app.competitions.saveLeague(league, f::finish);
        });
    }
}
