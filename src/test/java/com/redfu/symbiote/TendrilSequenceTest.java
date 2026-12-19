package com.redfu.symbiote;

import org.junit.jupiter.api.Test;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

final class TendrilSequenceTest {
    @Test
    void tentaclesRotatePerPlayerAndResetOnDisconnect() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        assertEquals(0, SymbioteAbilities.nextTendril(first));
        assertEquals(1, SymbioteAbilities.nextTendril(first));
        assertEquals(0, SymbioteAbilities.nextTendril(second));
        assertEquals(2, SymbioteAbilities.nextTendril(first));
        assertEquals(3, SymbioteAbilities.nextTendril(first));
        assertEquals(0, SymbioteAbilities.nextTendril(first));
        SymbioteAbilities.clearTendrilSequence(first);
        assertEquals(0, SymbioteAbilities.nextTendril(first));
        SymbioteAbilities.clearTendrilSequence(first);
        SymbioteAbilities.clearTendrilSequence(second);
    }

    @Test
    void whipVariantsNeverRepeatAndAllAppear() {
        UUID owner = UUID.randomUUID();
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        int last = -1;
        for (int roll = 0; roll < 300; roll++) {
            int variant = SymbioteAbilities.nextWhip(owner, roll % 2 == 0, roll * 37 % 100);
            org.junit.jupiter.api.Assertions.assertNotEquals(last, variant);
            seen.add(variant);
            last = variant;
        }
        assertEquals(java.util.Set.of(0, 1, 2), seen);
        SymbioteAbilities.clearTendrilSequence(owner);
    }
}
