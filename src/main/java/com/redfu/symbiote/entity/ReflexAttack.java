package com.redfu.symbiote.entity;

import java.util.UUID;
import java.util.function.BooleanSupplier;

final class ReflexAttack {
    private final UUID targetId;
    private final float damage;
    private boolean resolved;

    ReflexAttack(UUID targetId, float damage) {
        this.targetId = targetId;
        this.damage = damage;
    }

    boolean attempt(int age, int impactTick, UUID currentTarget, boolean active, boolean targetAlive, BooleanSupplier hit) {
        if (resolved || age != impactTick) return false;
        resolved = true;
        return damage > 0 && active && targetAlive && targetId.equals(currentTarget) && hit.getAsBoolean();
    }

    float damage() { return damage; }
}
