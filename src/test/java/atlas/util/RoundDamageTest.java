package atlas.util;

import atlas.combat.BlockVerdict;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class RoundDamageTest {
    private static final Map<String, Integer> NOTHING = Collections.emptyMap();

    private static final float[][] WOOD = {{3.6F, 3.6F}, {5.4F, 5.4F}, {2.16F, 2.16F}, {3.06F, 3.06F}, {1.8F, 1.8F}, {2.7F, 2.7F}};

    private static Map<String, Integer> did(String what, int times) {
        Map<String, Integer> done = new HashMap<String, Integer>();
        done.put(what, times);
        return done;
    }

    private static int block(float lost, long up) {
        return RoundDamage.block(BlockVerdict.classify(lost, WOOD, 0.15F), RoundDamage.factor(lost, 3.6F), up, 40L);
    }

    private static void took(RoundDamage round, float lost, long up) {
        round.taken(1000L, "enemy", lost, 3.6F, block(lost, up), NOTHING);
    }

    @Test
    public void aBlockIsOnlyJudgedWhenItWasClearlyUp() {
        assertEquals(RoundDamage.COUNTED, block(2.2F, 60L));
        assertEquals(RoundDamage.COUNTED, block(3.1F, 60L));
        assertEquals(RoundDamage.IGNORED, block(3.6F, 60L));
        assertEquals("a raised hit through a block", RoundDamage.IGNORED, block(4.3F, 60L));
        assertEquals("too near the edge", RoundDamage.UNCLEAR, block(3.6F, 20L));
        assertEquals("not up", RoundDamage.UNCLEAR, block(3.6F, -1L));
        assertEquals("the rest of a hit inside the immunity", RoundDamage.UNCLEAR, block(1.0F, 60L));
    }

    @Test
    public void theFactorIsTheSameForPlainAndCritical() {
        assertEquals(1.0F, RoundDamage.factor(3.6F, 3.6F), 0.01F);
        assertEquals(1.0F, RoundDamage.factor(5.4F, 3.6F), 0.01F);
        assertEquals(1.2F, RoundDamage.factor(4.3F, 3.6F), 0.01F);
        assertEquals(1.2F, RoundDamage.factor(6.5F, 3.6F), 0.01F);
        assertEquals("blocked", 0.0F, RoundDamage.factor(2.2F, 3.6F), 0.0F);
        assertEquals("a stone sword costs what a stone sword does", 1.0F, RoundDamage.factor(4.32F, 4.32F), 0.01F);
    }

    @Test
    public void blocksThatDoNothingConfirm() {
        RoundDamage round = new RoundDamage();
        took(round, 3.1F, 60L);
        took(round, 5.4F, 60L);
        assertEquals(RoundDamage.Word.NOTHING, round.evidence().word);
        took(round, 3.6F, 60L);
        assertEquals("2 of the last 3 blocks did nothing", round.evidence().text);
        assertEquals(RoundDamage.Word.CONFIRMS, round.evidence().word);
    }

    @Test
    public void blocksThatWorkSpeakAgainst() {
        RoundDamage round = new RoundDamage();
        took(round, 2.2F, 60L);
        assertEquals(RoundDamage.Word.NOTHING, round.evidence().word);
        took(round, 3.1F, 60L);
        assertEquals(RoundDamage.Word.AGAINST, round.evidence().word);
    }

    @Test
    public void hitsThatCostTheSameMuchMoreConfirm() {
        RoundDamage round = new RoundDamage();
        took(round, 4.3F, -1L);
        took(round, 6.5F, -1L);
        assertEquals(RoundDamage.Word.NOTHING, round.evidence().word);
        took(round, 4.3F, -1L);
        assertEquals(RoundDamage.Word.CONFIRMS, round.evidence().word);
        RoundDamage mixed = new RoundDamage();
        for (float lost : new float[]{4.0F, 4.9F, 4.4F, 3.6F, 5.4F}) {
            took(mixed, lost, -1L);
        }
        assertEquals("sizes with nothing in common", RoundDamage.Word.NOTHING, mixed.evidence().word);
    }

    @Test
    public void sinceWhenHitsTakenCostMore() {
        RoundDamage round = new RoundDamage();
        float[] lost = {3.6F, 5.4F, 3.0F, 6.5F, 6.5F, 4.3F};
        for (int i = 0; i < lost.length; i++) {
            assertEquals(0L, round.raisedAt());
            round.taken(1000L * (i + 1), "enemy", lost[i], 3.6F, RoundDamage.UNCLEAR, did("Hitflick turned-hit", i));
        }
        assertEquals(4000L, round.raisedAt());
        RoundDamage.Summary summary = round.end(did("Hitflick turned-hit", 9), 1.0F);
        assertEquals(4000L, summary.raisedAt);
        assertEquals("what was done until then", 3, (int) summary.doneBefore.get("Hitflick turned-hit"));
        RoundDamage always = new RoundDamage();
        for (int i = 0; i < 5; i++) {
            took(always, 4.3F, -1L);
        }
        assertEquals("from the first hit: a rule of the server, for all one can tell", 0L, always.raisedAt());
    }

    @Test
    public void theRoundTellsWhereTheCutBegan() {
        RoundDamage round = new RoundDamage();
        float[] dealt = {4.0F, 3.0F, 5.0F, 4.0F, 2.0F, 1.0F, 2.0F, 1.0F, 2.0F, 2.0F};
        for (int i = 0; i < dealt.length; i++) {
            round.ours(1000L * (i + 1), "enemy", dealt[i], 1, 3.6F, did("Hitflick turned-hit", 10 + i));
        }
        RoundDamage.Summary summary = round.end(did("Hitflick turned-hit", 25), 1.0F);
        assertTrue(summary.cut());
        assertEquals(5000L, summary.cutAt);
        assertEquals(4, summary.hitsBefore);
        assertEquals(16.0F / 14.4F, summary.before, 1.0E-3F);
        assertEquals(10.0F / 21.6F, summary.since, 1.0E-3F);
        assertEquals("until the cut, since the round began", 4, (int) summary.doneBefore.get("Hitflick turned-hit"));
        assertEquals(15, (int) summary.done.get("Hitflick turned-hit"));
    }

    @Test
    public void aCutFromTheFirstHitHasNothingBeforeIt() {
        RoundDamage round = new RoundDamage();
        for (float dealt : new float[]{1.0F, 2.0F, 2.0F, 1.0F, 2.0F, 1.0F}) {
            round.ours(1000L, "enemy", dealt, 1, 3.6F, NOTHING);
        }
        RoundDamage.Summary summary = round.end(NOTHING, 1.0F);
        assertTrue(summary.cut());
        assertEquals(0, summary.hitsBefore);
        assertTrue(Float.isNaN(summary.before));
    }

    @Test
    public void aUsualRoundHasNone() {
        RoundDamage round = new RoundDamage();
        for (float dealt : new float[]{4.0F, 3.0F, 5.0F, 2.0F, 4.0F, 3.0F, 3.0F}) {
            round.ours(1000L, "enemy", dealt, 1, 3.6F, NOTHING);
        }
        RoundDamage.Summary summary = round.end(NOTHING, 1.0F);
        assertFalse(summary.cut());
        assertNull(summary.doneBefore);
    }

    @Test
    public void aFewHitsAreNoRound() {
        RoundDamage round = new RoundDamage();
        round.ours(1000L, "enemy", 1.0F, 2, 3.6F, NOTHING);
        assertNull(round.end(NOTHING, 1.0F));
        for (int i = 0; i < 5; i++) {
            took(round, 3.6F, -1L);
        }
        assertNotNull("hits taken make one too", round.end(NOTHING, 1.0F));
    }

    @Test
    public void aFallBehindAHitDoesNotHideACut() {
        RoundDamage round = new RoundDamage();
        for (float dealt : new float[]{1.0F, 1.0F, 12.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F, 1.0F}) {
            round.ours(1000L, "enemy", dealt, 1, 3.6F, NOTHING);
        }
        assertTrue(round.end(NOTHING, 1.0F).cut());
    }

    @Test
    public void aServerThatHalvesEveryHitIsNotAccused() {
        assertEquals("too few rounds", 1.0F, RoundDamage.normal(Arrays.asList(0.4F, 0.5F, 0.5F, 0.5F)), 0.0F);
        assertEquals("a cut now and then", 1.0F, RoundDamage.normal(Arrays.asList(1.1F, 0.4F, 1.0F, 0.5F, 1.1F)), 0.0F);
        assertEquals(0.5F, RoundDamage.normal(Arrays.asList(0.5F, 0.4F, 0.5F, 1.0F, 0.6F)), 0.0F);
        RoundDamage round = new RoundDamage();
        for (int i = 0; i < 6; i++) {
            round.ours(1000L, "enemy", 1.8F, 1, 3.6F, NOTHING);
        }
        assertFalse(round.end(NOTHING, 0.5F).cut());
    }

    @Test
    public void theListHasTheMostFirst() {
        Map<String, Integer> done = did("AutoBlock block-hit", 2);
        done.put("Hitflick turned-hit", 5);
        assertEquals("Hitflick turned-hit 5, AutoBlock block-hit 2", RoundDamage.list(done, 9));
        assertEquals("Hitflick turned-hit 5", RoundDamage.list(done, 1));
        assertEquals("nothing", RoundDamage.list(NOTHING, 9));
    }

    @Test
    public void theLedgerKnowsWhatWasDoneByThen() throws InterruptedException {
        ActionLedger.count("RoundDamageTest", "early");
        long then = System.currentTimeMillis();
        Thread.sleep(5L);
        ActionLedger.count("RoundDamageTest", "early");
        ActionLedger.note("RoundDamageTest", "swing", 3);
        assertEquals(1, (int) ActionLedger.done(then).get("RoundDamageTest early"));
        assertEquals(0, (int) ActionLedger.done(then).get("RoundDamageTest swing"));
        Map<String, Integer> now = ActionLedger.done(System.currentTimeMillis());
        assertEquals(2, (int) now.get("RoundDamageTest early"));
        assertEquals(3, (int) now.get("RoundDamageTest swing"));
    }
}
