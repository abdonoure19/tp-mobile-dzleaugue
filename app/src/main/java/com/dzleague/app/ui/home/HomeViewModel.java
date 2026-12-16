package com.dzleague.app.ui.home;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;
import com.dzleague.app.util.LiveDataUtils;

import com.dzleague.app.AppContainer;
import com.dzleague.app.model.Favorite;
import com.dzleague.app.model.League;
import com.dzleague.app.model.MatchDetails;
import com.dzleague.app.model.MatchEvent;
import com.dzleague.app.model.Player;
import com.dzleague.app.ui.common.Fmt;

import java.util.List;

/** État de l'accueil : jour sélectionné, filtre, fenêtre de 7 jours de matchs. */
public class HomeViewModel extends AndroidViewModel {

    public static final String FILTER_ALL = "all";
    public static final String FILTER_LIVE = "live";
    public static final String FILTER_FAVORITES = "fav";
    public static final String REGION_PREFIX = "region:";

    public final MutableLiveData<Long> selectedDay = new MutableLiveData<>(Fmt.startOfDay(System.currentTimeMillis()));
    public String filter = FILTER_ALL;

    public final LiveData<List<MatchDetails>> windowMatches;
    public final LiveData<List<Favorite>> favorites;
    public final LiveData<List<League>> leagues;
    public final LiveData<List<MatchEvent>> liveEvents;
    public final LiveData<List<Player>> players;

    public HomeViewModel(@NonNull Application application) {
        super(application);
        AppContainer app = AppContainer.get(application);
        windowMatches = LiveDataUtils.switchMap(selectedDay, day -> {
            long start = windowStart(day);
            return app.matches.between(start, Fmt.addDays(start, 7));
        });
        favorites = app.favorites.all();
        leagues = app.competitions.leagues();
        liveEvents = app.matches.liveEvents();
        players = app.teams.allPlayers();
    }

    /** La barre affiche 3 jours avant et 3 jours après le jour choisi. */
    public static long windowStart(long day) {
        return Fmt.addDays(day, -3);
    }

    public long day() {
        Long d = selectedDay.getValue();
        return d == null ? Fmt.startOfDay(System.currentTimeMillis()) : d;
    }
}
