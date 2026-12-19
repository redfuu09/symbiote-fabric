package com.redfu.symbiote;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;

final class SymbioteStateTest {
    @Test
    void equippedAbilitiesRoundTripWithTwoSlotLimit() {
        SymbioteState state = new SymbioteState();
        assertTrue(state.toggleEquippedAbility("morph:1"));
        assertTrue(state.toggleEquippedAbility("yank"));
        assertTrue(state.toggleEquippedAbility("scream"));

        assertArrayEquals(new String[]{"yank", "scream"}, state.equippedAbilities);
        assertTrue(state.toggleEquippedAbility("yank"));
        assertArrayEquals(new String[]{"scream", ""}, state.equippedAbilities);

        SymbioteState decoded = SymbioteState.decode(state.encode());
        assertArrayEquals(state.equippedAbilities, decoded.equippedAbilities);
    }

    @Test
    void legacyStateMigratesWithoutEquippedAbilities() {
        SymbioteState decoded = SymbioteState.decode(
                "7;5;350;70;50;1;123;0;50;50;30;50;0;1;2;3;456;1");

        assertEquals(5, decoded.strain);
        assertEquals(350, decoded.bond);
        assertTrue(decoded.armor);
        assertArrayEquals(new String[]{"", ""}, decoded.equippedAbilities);
    }

    @Test
    void unknownAbilityCannotBeEquipped() {
        SymbioteState state = new SymbioteState();

        assertFalse(state.toggleEquippedAbility("unknown-action"));
        assertArrayEquals(new String[]{"", ""}, state.equippedAbilities);
    }

    @Test
    void legacyBlackMigrationRemovesBondOnlyOnceAndPreservesItems() {
        SymbioteState old = new SymbioteState();
        old.strain = 5;
        old.bond = 500;
        old.armor = true;
        old.armSlots[0] = "minecraft:diamond#1";
        old.toggleEquippedAbility("yank");

        SymbioteState migrated = SymbioteState.migrateLegacy(old.encode().replaceFirst("^9;", "8;"));
        assertFalse(migrated.bonded());
        assertEquals(0, migrated.bond);
        assertFalse(migrated.armor);
        assertEquals("minecraft:diamond#1", migrated.armSlots[0]);
        assertTrue(migrated.hasEquippedAbility("yank"));

        old.bond = 200;
        SymbioteState freshBlack = SymbioteState.migrateLegacy(old.encode());
        assertEquals(5, freshBlack.strain);
        assertEquals(200, freshBlack.bond);
    }

    @Test
    void legacyOtherStrainPreservesEvolution() {
        SymbioteState old = new SymbioteState();
        old.strain = 2;
        old.bond = 700;
        old.graftArm = 3;
        old.memories = 25;

        SymbioteState migrated = SymbioteState.migrateLegacy(old.encode().replaceFirst("^9;", "8;"));
        assertEquals(2, migrated.strain);
        assertEquals(700, migrated.bond);
        assertEquals(3, migrated.graftArm);
        assertEquals(25, migrated.memories);
    }

    @Test
    void storedProgressRestoresWithoutActiveFormsAndMergesItemsSafely() {
        SymbioteState original = new SymbioteState();
        original.strain = 1;
        original.bond = 350;
        original.graftClaw = 2;
        original.armor = true;
        original.horror = true;
        original.armSlots[0] = "minecraft:diamond#1";
        SymbioteState restored = SymbioteState.decodeStrict(original.encode());
        SymbioteState player = new SymbioteState();
        player.armSlots[0] = "minecraft:emerald#1";

        assertTrue(restored.mergeArmSlotsFrom(player));
        restored.clearActiveForms();
        assertEquals(350, restored.bond);
        assertEquals(2, restored.graftClaw);
        assertFalse(restored.armor);
        assertFalse(restored.horror);
        assertEquals("minecraft:diamond#1", restored.armSlots[0]);
        assertEquals("minecraft:emerald#1", restored.armSlots[1]);

        java.util.Arrays.fill(restored.armSlots, "minecraft:stone#1");
        String[] before = restored.armSlots.clone();
        assertFalse(restored.mergeArmSlotsFrom(player));
        assertArrayEquals(before, restored.armSlots);
    }

    @Test
    void malformedStoredStateIsRejected() {
        assertThrows(RuntimeException.class, () -> SymbioteState.decodeStrict("8;broken"));
        assertThrows(IllegalArgumentException.class, () -> SymbioteState.decodeStrict(
                "9;1;20;70;50;0;0;0;50;50;30;50;0;0;0;0;0"));
    }

    @Test
    void skillTreesRoundTripAndOldSaveMigrates() {
        // fabric.90: niveis/toggles/marcos viajam no encode (idx65-68),
        // entao capsula e casulo guardam skills sem mudanca neles.
        SymbioteState state = new SymbioteState();
        state.strain = 5; state.stageLevel = 4; state.trust = 100;
        state.skillLevels = "3" + "0".repeat(40);
        state.skillToggles = "1" + "0".repeat(40);
        state.skillMilestones = SymbioteSkills.milestoneBits(4, 100);
        SymbioteState decoded = SymbioteState.decode(state.encode());
        assertEquals(state.skillLevels, decoded.skillLevels);
        assertEquals(state.skillToggles, decoded.skillToggles);
        assertEquals(31, decoded.skillMilestones);
        assertEquals(28, SymbioteSkills.pointsEarned(decoded.skillMilestones));
        assertEquals(25, SymbioteSkills.pointsFree(
                decoded.skillLevels, decoded.skillMilestones));
        // Save fabric.89 (sem idx65-68): skills zeradas, sem quebrar.
        String[] parts = state.encode().split(";");
        String old89 = String.join(";", java.util.Arrays.copyOf(parts, 65));
        SymbioteState migrated = SymbioteState.decode(old89);
        assertEquals(SymbioteSkills.blankLevels(), migrated.skillLevels);
        assertEquals(0, migrated.skillMilestones);
        // Catalogo fechado: 41 nos, 7 arvores.
        assertEquals(41, SymbioteSkills.NODES.size());
    }
}
