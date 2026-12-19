package com.redfu.symbiote.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ArmorTransitionTest {
    @Test
    void transformationProgressesAndReversesWithoutJumping() {
        ArmorTransition transition = new ArmorTransition();
        assertEquals(0f, transition.update(100f, false));
        float halfway = transition.update(110f, true);
        assertEquals(0.5f, halfway);
        assertEquals(halfway, transition.update(110f, false));
        assertEquals(0.4f, transition.update(112f, false));
        assertEquals(0f, transition.update(130f, false));
        assertEquals(1f, transition.update(150f, true));
    }

    @Test
    void firstSeenTransformedStartsComplete() {
        ArmorTransition transition = new ArmorTransition();
        assertEquals(1f, transition.update(100f, true));
        assertEquals(1f, transition.tongueReveal());
    }

    @Test
    void partsAppearInStagesAndEndFullyVisible() {
        assertEquals(0f, ArmorTransition.part(0.2f, 0.3f));
        assertTrue(ArmorTransition.part(0.5f, 0f) > ArmorTransition.part(0.5f, 0.3f));
        assertEquals(1f, ArmorTransition.part(1f, 0.3f));
    }
}
