package com.dzleague.app.data.repository;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.domain.RolePolicy;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Role;
import com.dzleague.app.model.Team;
import com.dzleague.app.model.User;

import java.util.List;

public class TeamRepository extends BaseRepository {

    public TeamRepository(AppContainer app) {
        super(app);
    }

    public LiveData<List<Team>> teams() { return db.teams().observeAll(); }
    public LiveData<Team> team(long id) { return db.teams().observe(id); }
    public LiveData<List<Team>> searchTeams(String q) { return db.teams().search(q); }
    public LiveData<Integer> teamCount() { return db.teams().observeCount(); }
    public LiveData<List<Player>> players(long teamId) { return db.players().observeByTeam(teamId); }
    public LiveData<List<Player>> allPlayers() { return db.players().observeAll(); }
    public LiveData<Player> player(long id) { return db.players().observe(id); }
    public LiveData<List<Player>> searchPlayers(String q) { return db.players().search(q); }
    public LiveData<Integer> playerCount() { return db.players().observeCount(); }

    private void requireTeamManager(Team team) {
        long manager = team.managerUserId == null ? 0 : team.managerUserId;
        if (!RolePolicy.canManageTeam(actor(), team.id, manager)) throw fail(R.string.err_forbidden);
    }

    public void saveTeam(Team team, Callback cb) {
        execute(cb, () -> {
            if (team.name == null || team.name.trim().isEmpty()) throw fail(R.string.err_required);
            if (team.commune == null || team.commune.trim().isEmpty()) throw fail(R.string.err_commune_required);
            team.name = team.name.trim();
            if (team.shortName == null || team.shortName.trim().isEmpty()) {
                team.shortName = initials(team.name);
            }
            team.shortName = team.shortName.trim().toUpperCase();
            if (team.shortName.length() > 4) team.shortName = team.shortName.substring(0, 4);
            if (team.id == 0) {
                if (!RolePolicy.canCreateTeam(actor())) throw fail(R.string.err_forbidden);
                team.createdAt = System.currentTimeMillis();
                User me = app.session.user();
                if (me != null && me.role == Role.TEAM_MANAGER) team.managerUserId = me.id;
                team.id = db.teams().insert(team);
                if (me != null && me.role == Role.TEAM_MANAGER) {
                    User fresh = db.users().get(me.id);
                    fresh.teamId = team.id;
                    db.users().update(fresh);
                    app.session.reloadSync();
                }
            } else {
                Team existing = db.teams().get(team.id);
                if (existing == null) throw fail(R.string.err_not_found);
                requireTeamManager(existing);
                team.managerUserId = existing.managerUserId; // le responsable se change via l'administration
                db.teams().update(team);
            }
        });
    }

    public void setTeamLogo(long teamId, @Nullable String uri, Callback cb) {
        execute(cb, () -> {
            Team t = db.teams().get(teamId);
            if (t == null) throw fail(R.string.err_not_found);
            requireTeamManager(t);
            t.logoUri = uri;
            db.teams().update(t);
        });
    }

    public void deleteTeam(long teamId, Callback cb) {
        execute(cb, () -> {
            Team t = db.teams().get(teamId);
            if (t == null) throw fail(R.string.err_not_found);
            RolePolicy.Actor a = actor();
            if (a.role != Role.ADMIN && a.role != Role.ORGANIZER) throw fail(R.string.err_forbidden);
            db.teams().delete(t);
        });
    }

    public void savePlayer(Player player, Callback cb) {
        execute(cb, () -> {
            Team team = db.teams().get(player.teamId);
            if (team == null) throw fail(R.string.err_not_found);
            requireTeamManager(team);
            if (player.lastName == null || player.lastName.trim().isEmpty()) throw fail(R.string.err_required);
            if (player.number < 1 || player.number > 99) throw fail(R.string.err_number_range);
            if (db.players().countNumber(player.teamId, player.number, player.id) > 0) {
                throw fail(R.string.err_number_taken, player.number);
            }
            player.lastName = player.lastName.trim();
            player.firstName = player.firstName == null ? "" : player.firstName.trim();
            db.runInTransaction(() -> {
                if (player.captain) db.players().clearCaptain(player.teamId);
                if (player.id == 0) player.id = db.players().insert(player);
                else db.players().update(player);
            });
        });
    }

    public void setCaptain(long playerId, Callback cb) {
        execute(cb, () -> {
            Player p = db.players().get(playerId);
            if (p == null) throw fail(R.string.err_not_found);
            requireTeamManager(db.teams().get(p.teamId));
            db.runInTransaction(() -> {
                db.players().clearCaptain(p.teamId);
                p.captain = true;
                db.players().update(p);
            });
        });
    }

    public void setPlayerPhoto(long playerId, @Nullable String uri, Callback cb) {
        execute(cb, () -> {
            Player p = db.players().get(playerId);
            if (p == null) throw fail(R.string.err_not_found);
            requireTeamManager(db.teams().get(p.teamId));
            p.photoUri = uri;
            db.players().update(p);
        });
    }

    public void deletePlayer(long playerId, Callback cb) {
        execute(cb, () -> {
            Player p = db.players().get(playerId);
            if (p == null) throw fail(R.string.err_not_found);
            requireTeamManager(db.teams().get(p.teamId));
            db.players().delete(p);
        });
    }

    static String initials(String name) {
        StringBuilder sb = new StringBuilder();
        for (String part : name.trim().split("\\s+")) {
            if (!part.isEmpty() && Character.isLetter(part.charAt(0))) sb.append(Character.toUpperCase(part.charAt(0)));
            if (sb.length() == 3) break;
        }
        return sb.length() == 0 ? "?" : sb.toString();
    }
}
