package com.dzleague.app.data.demo;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/** Lecture des fichiers de résultats réels (assets/*.csv). Java pur, testable sans Android. */
public final class SeasonData {

    private SeasonData() {}

    public static final class Row {
        public final int round;
        public final String date;          // aaaa-mm-jj
        public final String home, away;    // abréviations des clubs
        public final int homeGoals, awayGoals;
        public final String shootoutWinner; // vide si aucun
        public final String note;           // vide si aucune

        Row(String[] f) {
            round = Integer.parseInt(f[0]);
            date = f[1];
            home = f[2];
            away = f[3];
            homeGoals = Integer.parseInt(f[4]);
            awayGoals = Integer.parseInt(f[5]);
            shootoutWinner = f.length > 6 ? f[6] : "";
            note = f.length > 7 ? f[7] : "";
        }
    }

    public static List<Row> read(Reader source) throws IOException {
        List<Row> rows = new ArrayList<>();
        try (BufferedReader in = new BufferedReader(source)) {
            String line;
            while ((line = in.readLine()) != null) {
                line = line.trim();
                if (line.isEmpty() || line.startsWith("#")) continue;
                rows.add(new Row(line.split(";", -1)));
            }
        }
        return rows;
    }
}
