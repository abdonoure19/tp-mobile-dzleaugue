package com.dzleague.app.ui.player;

import android.os.Bundle;

import com.dzleague.app.ui.common.StepFragment;

/** Version provisoire : l'écran complet arrive à l'étape C. */
public class PlayerFragment extends StepFragment {

    public static PlayerFragment newInstance(long id) {
        PlayerFragment f = new PlayerFragment();
        Bundle args = new Bundle();
        args.putLong("id", id);
        f.setArguments(args);
        return f;
    }

    public PlayerFragment() {
        super("Joueur", "C", false);
    }
}
