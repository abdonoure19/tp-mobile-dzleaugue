package com.dzleague.app.ui.search;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

import com.dzleague.app.AppContainer;
import com.dzleague.app.model.Championship;
import com.dzleague.app.model.League;
import com.dzleague.app.model.Player;
import com.dzleague.app.model.Team;
import com.dzleague.app.util.LiveDataUtils;

import java.util.List;

public class SearchViewModel extends AndroidViewModel {
    public final MutableLiveData<String> query = new MutableLiveData<>("");
    public final LiveData<List<Team>> teams;
    public final LiveData<List<Player>> players;
    public final LiveData<List<Championship>> championships;
    public final LiveData<List<League>> leagues;

    public SearchViewModel(@NonNull Application application) {
        super(application);
        AppContainer app = AppContainer.get(application);
        teams = LiveDataUtils.switchMap(query, q -> app.teams.searchTeams(q));
        players = LiveDataUtils.switchMap(query, q -> app.teams.searchPlayers(q));
        championships = LiveDataUtils.switchMap(query, q -> app.competitions.searchChampionships(q));
        leagues = LiveDataUtils.switchMap(query, q -> app.competitions.searchLeagues(q));
    }

    public String q() {
        String q = query.getValue();
        return q == null ? "" : q;
    }
}
