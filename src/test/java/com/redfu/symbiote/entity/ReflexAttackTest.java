package com.redfu.symbiote.entity;

import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ReflexAttackTest {
    @Test
    void reflexHitsOnlyItsLivingTargetAtTheMomentOfContact() {
        UUID target = UUID.randomUUID();
        ReflexAttack attack = new ReflexAttack(target, 3f);
        AtomicInteger hits = new AtomicInteger();
        assertFalse(attack.attempt(7, 8, target, true, true, () -> { hits.incrementAndGet(); return true; }));
        assertTrue(attack.attempt(8, 8, target, true, true, () -> { hits.incrementAndGet(); return true; }));
        assertFalse(attack.attempt(8, 8, target, true, true, () -> { hits.incrementAndGet(); return true; }));
        assertFalse(attack.attempt(9, 8, target, true, true, () -> { hits.incrementAndGet(); return true; }));
        org.junit.jupiter.api.Assertions.assertEquals(1, hits.get());
    }

    @Test
    void reflexDoesNotDamageRemovedReplacedOrProtectedTargets() {
        UUID target = UUID.randomUUID();
        AtomicInteger calls = new AtomicInteger();
        java.util.function.BooleanSupplier hit = () -> { calls.incrementAndGet(); return true; };
        assertFalse(new ReflexAttack(target, 3f).attempt(8, 8, UUID.randomUUID(), true, true, hit));
        assertFalse(new ReflexAttack(target, 3f).attempt(8, 8, target, false, true, hit));
        assertFalse(new ReflexAttack(target, 3f).attempt(8, 8, target, true, false, hit));
        assertFalse(new ReflexAttack(target, 3f).attempt(8, 8, target, true, true, () -> false));
        org.junit.jupiter.api.Assertions.assertEquals(0, calls.get());
    }
}
