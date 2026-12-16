package com.dzleague.app.ui.leagues;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.dzleague.app.AppContainer;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.Favorite;
import com.dzleague.app.model.League;
import com.dzleague.app.model.Team;
import com.dzleague.app.model.User;

import java.util.List;

public class LeaguesViewModel extends AndroidViewModel {
    public boolean showTeams;
    public final LiveData<List<League>> leagues;
    public final LiveData<List<Championship>> championships;
    public final LiveData<List<Team>> teams;
    public final LiveData<List<Favorite>> favorites;
    public final LiveData<List<User>> users;

    public LeaguesViewModel(@NonNull Application application) {
        super(application);
        AppContainer app = AppContainer.get(application);
        leagues = app.competitions.leagues();
        championships = app.competitions.championships();
        teams = app.teams.teams();
        favorites = app.favorites.all();
        users = app.session.users();
    }
}
