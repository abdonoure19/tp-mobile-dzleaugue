package com.dzleague.app.domain;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class FixtureGeneratorTest {

    private static List<Long> teams(int n) {
        List<Long> list = new ArrayList<>();
        for (long i = 1; i <= n; i++) list.add(i);
        return list;
    }

    @Test
    public void doubleRoundRobinEveryPairMeetsTwiceWithSwappedVenues() {
        List<Fixture> fixtures = FixtureGenerator.roundRobin(teams(6), true);
        assertEquals(30, fixtures.size()); // 6*5
        Set<String> seen = new HashSet<>();
        int maxRound = 0;
        for (Fixture f : fixtures) {
            assertNotEquals(f.homeId, f.awayId);
            assertTrue("doublon " + f.homeId + "-" + f.awayId, seen.add(f.homeId + "-" + f.awayId));
            maxRound = Math.max(maxRound, f.round);
        }
        assertEquals(10, maxRound);
    }

    @Test
    public void eachTeamPlaysOncePerRound() {
        List<Fixture> fixtures = FixtureGenerator.roundRobin(teams(6), false);
        Map<Integer, Set<Long>> byRound = new HashMap<>();
        for (Fixture f : fixtures) {
            Set<Long> s = byRound.computeIfAbsent(f.round, k -> new HashSet<>());
            assertTrue(s.add(f.homeId));
            assertTrue(s.add(f.awayId));
        }
        assertEquals(5, byRound.size());
        for (Set<Long> s : byRound.values()) assertEquals(6, s.size());
    }

    @Test
    public void oddNumberOfTeamsGivesOneByePerRound() {
        List<Fixture> fixtures = FixtureGenerator.roundRobin(teams(5), false);
        assertEquals(10, fixtures.size()); // C(5,2)
        Map<Integer, Integer> perRound = new HashMap<>();
        for (Fixture f : fixtures) perRound.merge(f.round, 1, Integer::sum);
        assertEquals(5, perRound.size());
        for (int c : perRound.values()) assertEquals(2, c);
    }

    @Test
    public void homeAndAwayAreBalanced() {
        List<Fixture> fixtures = FixtureGenerator.roundRobin(teams(6), true);
        Map<Long, Integer> home = new HashMap<>();
        for (Fixture f : fixtures) home.merge(f.homeId, 1, Integer::sum);
        for (int h : home.values()) assertEquals(5, h);
    }

    @Test
    public void knockoutPowerOfTwoPairsHighestWithLowest() {
        FixtureGenerator.KnockoutDraw draw = FixtureGenerator.knockoutRound(teams(8));
        assertEquals(4, draw.pairs.size());
        assertEquals(0, draw.byes.size());
        assertEquals(1L, draw.pairs.get(0)[0]);
        assertEquals(8L, draw.pairs.get(0)[1]);
    }

    @Test
    public void knockoutWithByesReachesPowerOfTwo() {
        FixtureGenerator.KnockoutDraw draw = FixtureGenerator.knockoutRound(teams(6));
        assertEquals(2, draw.byes.size());           // 1 et 2 exemptés
        assertEquals(2, draw.pairs.size());          // 3-6, 4-5
        assertEquals(4, draw.byes.size() + draw.pairs.size());
        assertEquals(Arrays.asList(1L, 2L), draw.byes);
    }

    @Test
    public void groupsAreBalancedSnake() {
        List<List<Long>> groups = FixtureGenerator.splitIntoGroups(teams(8), 2);
        assertEquals(2, groups.size());
        assertEquals(Arrays.asList(1L, 4L, 5L, 8L), groups.get(0));
        assertEquals(Arrays.asList(2L, 3L, 6L, 7L), groups.get(1));
    }

    @Test
    public void crossQualifiersAvoidSameGroupFirstRound() {
        List<List<Long>> ranked = Arrays.asList(Arrays.asList(11L, 12L), Arrays.asList(21L, 22L));
        List<Long> seeded = FixtureGenerator.crossQualifiers(ranked, 2);
        FixtureGenerator.KnockoutDraw draw = FixtureGenerator.knockoutRound(seeded);
        assertEquals(2, draw.pairs.size());
        for (long[] p : draw.pairs) assertNotEquals(p[0] / 10, p[1] / 10);
    }

    @Test
    public void stageNames() {
        assertEquals("Finale", FixtureGenerator.knockoutStageName(2, 3));
        assertEquals("Demi-finales", FixtureGenerator.knockoutStageName(4, 2));
        assertEquals("Quarts de finale", FixtureGenerator.knockoutStageName(8, 1));
    }
}
