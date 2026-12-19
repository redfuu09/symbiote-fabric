package com.redfu.symbiote.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class SteveVisibilityTest {
    @Test
    void steveVisibleDuringTransformationAndHiddenOnlyWhenComplete() {
        assertFalse(SteveVisibility.shouldHide(true, 0f, true));
        assertFalse(SteveVisibility.shouldHide(true, 0.5f, true));
        assertFalse(SteveVisibility.shouldHide(true, 0.99f, true));
        assertTrue(SteveVisibility.shouldHide(true, 1f, true));
    }

    @Test
    void steveReappearsImmediatelyOnDetransformAndDeath() {
        // destransformar: armor=false já no frame inicial, mesmo com
        // o progresso ainda em 1 recuando
        assertFalse(SteveVisibility.shouldHide(false, 1f, true));
        assertFalse(SteveVisibility.shouldHide(false, 0.5f, true));
        // morte v002: hospedeiro aparece
        assertFalse(SteveVisibility.shouldHide(true, 1f, false));
    }
}
