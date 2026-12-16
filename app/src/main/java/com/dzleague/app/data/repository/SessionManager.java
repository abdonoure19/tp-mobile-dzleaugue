package com.dzleague.app.data.repository;

import android.content.Context;
import android.content.SharedPreferences;

import androidx.annotation.Nullable;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.dzleague.app.AppContainer;
import com.dzleague.app.R;
import com.dzleague.app.domain.PasswordHasher;
import com.dzleague.app.domain.RolePolicy;
import com.dzleague.app.model.Role;
import com.dzleague.app.model.Team;
import com.dzleague.app.model.User;

import java.util.List;

/**
 * Session et comptes LOCAUX. Démonstration uniquement : sans serveur, un utilisateur ayant accès
 * à l'appareil peut modifier la base. L'authentification réelle sera déléguée au backend (JWT).
 */
public class SessionManager extends BaseRepository {

    private static final String PREFS = "session";
    private static final String KEY_USER = "user_id";

    private final SharedPreferences prefs;
    private final MutableLiveData<User> current = new MutableLiveData<>(null);
    private volatile User cached;

    public SessionManager(AppContainer app) {
        super(app);
        prefs = app.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Recharge l'utilisateur mémorisé (thread disque). */
    public void restore() {
        long id = prefs.getLong(KEY_USER, 0);
        User user = id == 0 ? null : db.users().get(id);
        setUser(user);
    }

    private void setUser(@Nullable User user) {
        cached = user;
        current.postValue(user);
        prefs.edit().putLong(KEY_USER, user == null ? 0 : user.id).apply();
    }

    /** Thread disque : remplace l'utilisateur courant (maintenance des données). */
    public void switchToSync(@Nullable User user) {
        setUser(user);
    }

    public LiveData<User> currentUser() {
        return current;
    }

    @Nullable
    public User user() {
        return cached;
    }

    public RolePolicy.Actor actor() {
        User u = cached;
        if (u == null) return RolePolicy.Actor.guest();
        return new RolePolicy.Actor(u.id, u.role, u.teamId == null ? 0 : u.teamId);
    }

    public void login(String username, String password, Callback cb) {
        execute(cb, () -> {
            User user = db.users().findByUsername(username == null ? "" : username.trim());
            if (user == null || !PasswordHasher.verify(password, user.salt, user.passwordHash)) {
                throw fail(R.string.err_bad_credentials);
            }
            setUser(user);
        });
    }

    /** Inscription libre : supporter ou responsable d'équipe. Les rôles admin / organisateur sont attribués par un admin. */
    public void register(String username, String displayName, String password, Role role, Callback cb) {
        execute(cb, () -> {
            String name = username == null ? "" : username.trim();
            if (name.length() < 3 || !name.matches("[A-Za-z0-9._-]+")) throw fail(R.string.err_username);
            if (!PasswordHasher.isStrongEnough(password)) throw fail(R.string.err_password_weak);
            if (role == Role.ADMIN || role == Role.ORGANIZER) throw fail(R.string.err_forbidden);
            if (db.users().findByUsername(name) != null) throw fail(R.string.err_username_taken);
            User user = new User();
            user.username = name;
            user.displayName = displayName == null || displayName.trim().isEmpty() ? name : displayName.trim();
            user.role = role == null ? Role.SUPPORTER : role;
            user.salt = PasswordHasher.newSalt();
            user.passwordHash = PasswordHasher.hash(password, user.salt);
            user.createdAt = System.currentTimeMillis();
            user.id = db.users().insert(user);
            setUser(user);
        });
    }

    public void logout() {
        app.executors.io(() -> setUser(null));
    }

    public void updateProfile(String displayName, Callback cb) {
        execute(cb, () -> {
            User u = requireUser();
            if (displayName == null || displayName.trim().isEmpty()) throw fail(R.string.err_required);
            u.displayName = displayName.trim();
            db.users().update(u);
            setUser(u);
        });
    }

    public void changePassword(String oldPassword, String newPassword, Callback cb) {
        execute(cb, () -> {
            User u = requireUser();
            if (!PasswordHasher.verify(oldPassword, u.salt, u.passwordHash)) throw fail(R.string.err_bad_credentials);
            if (!PasswordHasher.isStrongEnough(newPassword)) throw fail(R.string.err_password_weak);
            u.salt = PasswordHasher.newSalt();
            u.passwordHash = PasswordHasher.hash(newPassword, u.salt);
            db.users().update(u);
            setUser(u);
        });
    }

    private User requireUser() {
        User u = cached == null ? null : db.users().get(cached.id);
        if (u == null) throw fail(R.string.err_login_required);
        return u;
    }

    // ------------------------------------------------------------ administration

    public LiveData<List<User>> users() {
        return db.users().observeAll();
    }

    public LiveData<Integer> userCount() {
        return db.users().observeCount();
    }

    /** Change le rôle (et l'équipe gérée) d'un utilisateur. Réservé à l'administrateur. */
    public void setRole(long userId, Role role, @Nullable Long teamId, Callback cb) {
        execute(cb, () -> {
            if (!RolePolicy.canManageUsers(actor())) throw fail(R.string.err_forbidden);
            User u = db.users().get(userId);
            if (u == null) throw fail(R.string.err_not_found);
            if (cached != null && cached.id == userId && role != Role.ADMIN) throw fail(R.string.err_self_demote);
            db.runInTransaction(() -> {
                Long oldTeamId = u.teamId;
                u.role = role;
                u.teamId = role == Role.TEAM_MANAGER ? teamId : null;
                db.users().update(u);
                if (oldTeamId != null && !oldTeamId.equals(u.teamId)) leaveTeam(oldTeamId, u.id);
                if (u.teamId != null) takeTeam(u.teamId, u.id);
            });
            if (cached != null && cached.id == userId) setUser(u);
        });
    }

    /** L'équipe quittée n'a plus de responsable. Thread disque. */
    private void leaveTeam(long teamId, long userId) {
        Team team = db.teams().get(teamId);
        if (team == null || team.managerUserId == null || team.managerUserId != userId) return;
        team.managerUserId = null;
        db.teams().update(team);
    }

    /** Nomme le nouveau responsable et retire l'équipe à l'ancien. Thread disque. */
    private void takeTeam(long teamId, long userId) {
        Team team = db.teams().get(teamId);
        if (team == null) return;
        if (team.managerUserId != null && team.managerUserId != userId) {
            User previous = db.users().get(team.managerUserId);
            if (previous != null && previous.teamId != null && previous.teamId == teamId) {
                previous.teamId = null;
                db.users().update(previous);
            }
        }
        team.managerUserId = userId;
        db.teams().update(team);
    }

    /** Rafraîchit l'utilisateur courant (ex. après création de son équipe). Thread disque. */
    void reloadSync() {
        if (cached != null) setUser(db.users().get(cached.id));
    }
}
