package com.dzleague.app.ui.calendar;

import android.app.Application;

import androidx.annotation.NonNull;
import androidx.lifecycle.AndroidViewModel;
import androidx.lifecycle.LiveData;

import com.dzleague.app.AppContainer;
import com.dzleague.app.model.Favorite;
import com.dzleague.app.model.MatchDetails;

import java.util.List;

public class CalendarViewModel extends AndroidViewModel {
    public static final int UPCOMING = 0, RESULTS = 1, ALL = 2;
    public int mode = UPCOMING;
    public long fromDay; // 0 = à partir d'aujourd'hui (à venir) / jusqu'à aujourd'hui (résultats)
    public final LiveData<List<MatchDetails>> matches;
    public final LiveData<List<Favorite>> favorites;

    public CalendarViewModel(@NonNull Application application) {
        super(application);
        AppContainer app = AppContainer.get(application);
        matches = app.matches.all();
        favorites = app.favorites.all();
    }
}
