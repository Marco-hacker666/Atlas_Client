package atlas.lb.combat;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AuraRulesTest {
    @Test
    public void requirementsAreAllOfTheChosenOnes() {
        assertTrue(AuraRules.requirementsMet(0, false, false, false, false, true));
        int weaponAndClick = AuraRules.REQUIRE_WEAPON | AuraRules.REQUIRE_CLICK;
        assertTrue(AuraRules.requirementsMet(weaponAndClick, true, true, false, false, false));
        assertFalse(AuraRules.requirementsMet(weaponAndClick, false, true, false, false, false));
        assertFalse(AuraRules.requirementsMet(AuraRules.REQUIRE_NOT_BREAKING, true, true, true, true, true));
        assertFalse(AuraRules.requirementsMet(AuraRules.REQUIRE_EMPTY_HAND, true, true, false, true, false));
    }

    @Test
    public void rangesFromVanillaReach() {
        assertEquals(4.0F, AuraRules.interactionRange(1.0F), 0.0F);
        assertEquals(6.5F, AuraRules.scanRange(4.0F, 3.0F, 2.5F), 0.0F);
        assertEquals(8.0F, AuraRules.scanRange(4.0F, 6.0F, 2.0F), 0.0F);
    }

    @Test
    public void smartDoesNotWaitOnTheGroundWithoutAJump() {
        assertTrue(AuraRules.criticalAllows(AuraRules.CRITS_SMART, true, false, 0.0, 0.0F, false, -1));
    }

    @Test
    public void smartWaitsDuringARiseThatComesDownToACrit() {
        assertFalse(AuraRules.criticalAllows(AuraRules.CRITS_SMART, true, true, 0.0, 0.0F, false, 12));

        assertTrue(AuraRules.criticalAllows(AuraRules.CRITS_SMART, true, true, 0.0, 0.0F, false, 2));
    }

    @Test
    public void smartHitsOnceFalling() {
        assertTrue(AuraRules.criticalAllows(AuraRules.CRITS_SMART, false, false, -0.2, 0.3F, false, 5));
        assertFalse(AuraRules.criticalAllows(AuraRules.CRITS_SMART, false, false, -0.01, 0.0F, false, 5));
    }

    @Test
    public void blockedCritsNeverWait() {
        assertTrue(AuraRules.criticalAllows(AuraRules.CRITS_SMART, false, true, 0.3, 0.0F, true, 12));
    }

    @Test
    public void alwaysOnlyOnACrit() {
        assertFalse(AuraRules.criticalAllows(AuraRules.CRITS_ALWAYS, true, false, 0.0, 0.0F, false, -1));
        assertTrue(AuraRules.criticalAllows(AuraRules.CRITS_ALWAYS, false, false, -0.3, 0.5F, false, 3));
        assertTrue(AuraRules.criticalAllows(AuraRules.CRITS_IGNORE, true, false, 0.0, 0.0F, true, -1));
    }

    @Test
    public void whoeverHangsInTheAirDoesNotWaitForACrit() {
        assertTrue(AuraRules.hovers(false, 0.0, 0.0F));
        assertTrue(AuraRules.hovers(false, -0.07, 0.0F));
        assertFalse(AuraRules.hovers(false, 0.2, 0.0F));
        assertFalse(AuraRules.hovers(false, -0.2, 0.4F));
        assertFalse(AuraRules.hovers(true, -0.0784, 0.0F));
        assertTrue(AuraRules.shouldWaitForCrit(false, false, 0.0, 0.0F, false, -1));
        assertFalse(AuraRules.shouldWaitForCrit(false, false, 0.0, 0.0F, true, -1));
    }

    @Test
    public void theTopOfAPlainJumpIsNotHanging() {
        double motion = AuraRules.JUMP_MOTION;
        float fallen = 0.0F;
        int hanging = 0;
        int longest = 0;
        for (int tick = 0; tick < 11; tick++) {
            if (motion < 0.0) {
                fallen -= motion;
            }
            motion = (motion - 0.08) * 0.98;
            hanging = AuraRules.hovers(false, motion, fallen) ? hanging + 1 : 0;
            longest = Math.max(longest, hanging);
        }
        assertTrue("" + longest, longest <= AuraRules.HOVER_TICKS);
    }

    @Test
    public void aPlainClickIsHelpedOnlyWhereTheSettingsSaySo() {
        assertFalse(AuraRules.reachesFurther(false, 2.9, 0.0F));
        assertTrue(AuraRules.reachesFurther(false, 3.4, 0.0F));
        assertFalse(AuraRules.reachesFurther(true, 2.0, 0.0F));
        assertTrue(AuraRules.reachesFurther(true, 2.0, 2.5F));
        assertFalse(AuraRules.reachesFurther(true, 2.8, 2.5F));
    }
}
