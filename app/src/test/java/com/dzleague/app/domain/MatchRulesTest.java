package com.dzleague.app.domain;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import com.dzleague.app.model.EventType;
import com.dzleague.app.model.Role;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public class MatchRulesTest {

    @Test
    public void scoreFromEventsHandlesOwnGoals() {
        List<EventInput> events = Arrays.asList(
                new EventInput(1, EventType.GOAL, 10, 100),
                new EventInput(1, EventType.PENALTY_GOAL, 20, 200),
                new EventInput(1, EventType.OWN_GOAL, 20, 201),   // compte pour 10
                new EventInput(1, EventType.YELLOW_CARD, 10, 101));
        assertArrayEquals(new int[]{2, 1}, ScoreCalculator.fromEvents(10, 20, events));
    }

    @Test
    public void topScorersOrderedByGoalsThenFewerPenalties() {
        List<EventInput> events = Arrays.asList(
                new EventInput(1, EventType.GOAL, 10, 100),
                new EventInput(2, EventType.GOAL, 10, 100),
                new EventInput(1, EventType.PENALTY_GOAL, 20, 200),
                new EventInput(2, EventType.PENALTY_GOAL, 20, 200),
                new EventInput(2, EventType.GOAL, 20, 201),
                new EventInput(2, EventType.OWN_GOAL, 20, 202));
        List<PlayerStat> top = PlayerStatsCalculator.topScorers(events, 10);
        assertEquals(3, top.size());
        assertEquals(100L, top.get(0).playerId);
        assertEquals(2, top.get(0).appearances);
        assertEquals(200L, top.get(1).playerId);
        assertEquals(2, top.get(1).penalties);
    }

    @Test
    public void redCardGivesOneMatchSuspension() {
        List<DisciplineRules.Decision> d = DisciplineRules.evaluate(
                Collections.singletonList(new EventInput(5, EventType.RED_CARD, 10, 100)),
                Collections.emptyList());
        assertEquals(1, d.size());
        assertEquals(1, d.get(0).matches);
    }

    @Test
    public void thirdYellowCardTriggersSuspension() {
        List<EventInput> previous = Arrays.asList(
                new EventInput(1, EventType.YELLOW_CARD, 10, 100),
                new EventInput(2, EventType.YELLOW_CARD, 10, 100));
        List<DisciplineRules.Decision> d = DisciplineRules.evaluate(
                Collections.singletonList(new EventInput(3, EventType.YELLOW_CARD, 10, 100)), previous);
        assertEquals(1, d.size());
        assertTrue(d.get(0).reason.startsWith("Cumul"));

        List<DisciplineRules.Decision> none = DisciplineRules.evaluate(
                Collections.singletonList(new EventInput(3, EventType.YELLOW_CARD, 10, 100)),
                Collections.singletonList(new EventInput(1, EventType.YELLOW_CARD, 10, 100)));
        assertTrue(none.isEmpty());
    }

    @Test
    public void passwordHashingVerifiesAndRejects() {
        String salt = PasswordHasher.newSalt();
        String hash = PasswordHasher.hash("Secret123", salt);
        assertTrue(PasswordHasher.verify("Secret123", salt, hash));
        assertFalse(PasswordHasher.verify("secret123", salt, hash));
        assertFalse(PasswordHasher.isStrongEnough("abc"));
        assertFalse(PasswordHasher.isStrongEnough("abcdefgh"));
        assertTrue(PasswordHasher.isStrongEnough("abcdefg1"));
    }

    @Test
    public void rolePermissions() {
        RolePolicy.Actor guest = RolePolicy.Actor.guest();
        RolePolicy.Actor admin = new RolePolicy.Actor(1, Role.ADMIN, 0);
        RolePolicy.Actor orga = new RolePolicy.Actor(2, Role.ORGANIZER, 0);
        RolePolicy.Actor manager = new RolePolicy.Actor(3, Role.TEAM_MANAGER, 7);
        RolePolicy.Actor fan = new RolePolicy.Actor(4, Role.SUPPORTER, 0);

        assertTrue(RolePolicy.canManageUsers(admin));
        assertFalse(RolePolicy.canManageUsers(orga));

        assertTrue(RolePolicy.canManageLeague(orga, 2));
        assertFalse(RolePolicy.canManageLeague(orga, 99));
        assertFalse(RolePolicy.canManageLeague(manager, 3));

        assertTrue(RolePolicy.canManageTeam(manager, 7, 0));
        assertFalse(RolePolicy.canManageTeam(manager, 8, 0));
        assertFalse(RolePolicy.canManageTeam(fan, 7, 0));
        assertFalse(RolePolicy.canManageTeam(guest, 7, 0));
        assertFalse(RolePolicy.canCreateTeam(manager));
        assertTrue(RolePolicy.canCreateTeam(new RolePolicy.Actor(5, Role.TEAM_MANAGER, 0)));
        assertTrue(RolePolicy.canUseFavorites(guest));
    }
}
