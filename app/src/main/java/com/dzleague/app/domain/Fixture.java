package com.dzleague.app.domain;

/** Rencontre générée (avant enregistrement). */
public final class Fixture {
    public final int round;
    public final long homeId;
    public final long awayId;

    public Fixture(int round, long homeId, long awayId) {
        this.round = round;
        this.homeId = homeId;
        this.awayId = awayId;
    }
}
