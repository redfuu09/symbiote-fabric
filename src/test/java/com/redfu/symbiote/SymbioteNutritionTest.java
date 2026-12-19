package com.redfu.symbiote;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SymbioteNutritionTest {
    @Test
    void meatAndGoodDishFeedTheSymbiotePerceptibly() {
        // Revogacao 2026-12-17: antes assada +3/crua +2/podre +1.
        assertEquals(8, SymbioteNutrition.Rules.gainForId("minecraft:cooked_beef"));
        assertEquals(8, SymbioteNutrition.Rules.gainForId("minecraft:cooked_salmon"));
        assertEquals(5, SymbioteNutrition.Rules.gainForId("minecraft:beef"));
        assertEquals(5, SymbioteNutrition.Rules.gainForId("minecraft:chicken"));
        assertEquals(5, SymbioteNutrition.Rules.gainForId("minecraft:tropical_fish"));
        assertEquals(12, SymbioteNutrition.Rules.gainForId("minecraft:rabbit_stew"));
        assertEquals(6, SymbioteNutrition.Rules.gainForId("minecraft:mushroom_stew"));
        assertEquals(6, SymbioteNutrition.Rules.gainForId("minecraft:beetroot_soup"));
        assertEquals(3, SymbioteNutrition.Rules.gainForId("minecraft:rotten_flesh"));
    }

    @Test
    void nonSymbioteFoodGainsNothing() {
        assertEquals(0, SymbioteNutrition.Rules.gainForId("minecraft:bread"));
        assertEquals(0, SymbioteNutrition.Rules.gainForId("minecraft:carrot"));
        assertEquals(0, SymbioteNutrition.Rules.gainForId("minecraft:golden_apple"));
        assertEquals(0, SymbioteNutrition.Rules.gainForId("symbiote:biomass"));
    }

    @Test
    void eatingAtFullVanillaHungerOnlyForSymbioteFood() {
        // Com simbionte e carne/prato bom numa das maos: libera.
        assertTrue(SymbioteNutrition.Rules.canEatForSymbiote(true, false, 50, 8, 0));
        assertTrue(SymbioteNutrition.Rules.canEatForSymbiote(true, false, 50, 0, 5));
        assertTrue(SymbioteNutrition.Rules.canEatForSymbiote(true, false, 99, 12, 0));
        // Sem simbionte, espectador, simbionte cheio ou comida comum: nao libera.
        assertFalse(SymbioteNutrition.Rules.canEatForSymbiote(false, false, 50, 8, 0));
        assertFalse(SymbioteNutrition.Rules.canEatForSymbiote(true, true, 50, 8, 0));
        assertFalse(SymbioteNutrition.Rules.canEatForSymbiote(true, false, 100, 8, 0));
        assertFalse(SymbioteNutrition.Rules.canEatForSymbiote(true, false, 50, 0, 0));
    }
}
