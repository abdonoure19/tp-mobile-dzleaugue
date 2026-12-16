package com.dzleague.app.domain;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Génération automatique des calendriers (méthode du cercle / tableau à élimination). */
public final class FixtureGenerator {

    private FixtureGenerator() {}

    /**
     * Championnat toutes rondes. Avec {@code doubleLeg}, la phase retour inverse les terrains.
     * Nombre impair d'équipes : une équipe est exempte à chaque journée.
     */
    public static List<Fixture> roundRobin(List<Long> teams, boolean doubleLeg) {
        List<Fixture> fixtures = new ArrayList<>();
        if (teams == null || teams.size() < 2) return fixtures;
        List<Long> list = new ArrayList<>(teams);
        if (list.size() % 2 == 1) list.add(null); // exempt
        int n = list.size();
        int rounds = n - 1;
        for (int round = 0; round < rounds; round++) {
            for (int i = 0; i < n / 2; i++) {
                Long a = list.get(i);
                Long b = list.get(n - 1 - i);
                if (a == null || b == null) continue;
                // alternance domicile / extérieur pour équilibrer
                boolean swap = (i == 0 && round % 2 == 1) || (i > 0 && (round + i) % 2 == 1);
                fixtures.add(swap ? new Fixture(round + 1, b, a) : new Fixture(round + 1, a, b));
            }
            // rotation : le premier reste fixe
            Long last = list.remove(n - 1);
            list.add(1, last);
        }
        if (doubleLeg) {
            int size = fixtures.size();
            for (int k = 0; k < size; k++) {
                Fixture f = fixtures.get(k);
                fixtures.add(new Fixture(f.round + rounds, f.awayId, f.homeId));
            }
        }
        return fixtures;
    }

    /** Tirage d'un tour à élimination. Les têtes de série en tête de liste sont exemptées si besoin. */
    public static KnockoutDraw knockoutRound(List<Long> seeded) {
        KnockoutDraw draw = new KnockoutDraw();
        if (seeded == null || seeded.size() < 2) {
            if (seeded != null) draw.byes.addAll(seeded);
            return draw;
        }
        int n = seeded.size();
        int target = Integer.highestOneBit(n);
        if (target == n) {
            pairHighLow(seeded, draw);
            return draw;
        }
        // n non puissance de 2 : 2*target - n exemptés pour revenir à "target" équipes au tour suivant
        int byes = 2 * target - n;
        draw.byes.addAll(seeded.subList(0, byes));
        pairHighLow(new ArrayList<>(seeded.subList(byes, n)), draw);
        return draw;
    }

    private static void pairHighLow(List<Long> teams, KnockoutDraw draw) {
        int n = teams.size();
        for (int i = 0; i < n / 2; i++) {
            draw.pairs.add(new long[]{teams.get(i), teams.get(n - 1 - i)});
        }
    }

    /** Répartition en groupes en serpentin (A,B,C,C,B,A…). */
    public static List<List<Long>> splitIntoGroups(List<Long> teams, int groupCount) {
        List<List<Long>> groups = new ArrayList<>();
        int count = Math.max(1, Math.min(groupCount, teams.size() / 2 == 0 ? 1 : teams.size() / 2));
        for (int g = 0; g < count; g++) groups.add(new ArrayList<>());
        for (int i = 0; i < teams.size(); i++) {
            int line = i / count;
            int pos = i % count;
            int g = line % 2 == 0 ? pos : count - 1 - pos;
            groups.get(g).add(teams.get(i));
        }
        return groups;
    }

    /** Qualifiés des groupes ordonnés pour le tableau final : 1ers puis 2es, croisés (A1-B2, B1-A2…). */
    public static List<Long> crossQualifiers(List<List<Long>> rankedGroups, int perGroup) {
        List<Long> firsts = new ArrayList<>();
        List<Long> others = new ArrayList<>();
        for (List<Long> g : rankedGroups) {
            for (int i = 0; i < Math.min(perGroup, g.size()); i++) {
                (i == 0 ? firsts : others).add(g.get(i));
            }
        }
        List<Long> seeded = new ArrayList<>(firsts);
        // les autres qualifiés sont classés en sens inverse pour que A1 rencontre le dernier qualifié d'un autre groupe
        Collections.reverse(others);
        if (!others.isEmpty() && rankedGroups.size() > 1 && perGroup == 2) {
            // garantit A1-B2, B1-A2 : la paire (i, n-1-i) associe firsts[i] et others décalés
            List<Long> rotated = new ArrayList<>(others);
            Collections.rotate(rotated, 1);
            seeded.addAll(rotated);
        } else {
            seeded.addAll(others);
        }
        return seeded;
    }

    /** Libellé d'un tour selon le nombre d'équipes restantes. */
    public static String knockoutStageName(int teamsInRound, int roundNumber) {
        switch (teamsInRound) {
            case 2: return "Finale";
            case 3:
            case 4: return "Demi-finales";
            case 5: case 6: case 7: case 8: return "Quarts de finale";
            case 9: case 10: case 11: case 12: case 13: case 14: case 15: case 16: return "Huitièmes de finale";
            default: return "Tour " + roundNumber;
        }
    }

    public static final class KnockoutDraw {
        public final List<long[]> pairs = new ArrayList<>();
        public final List<Long> byes = new ArrayList<>();
    }
}
