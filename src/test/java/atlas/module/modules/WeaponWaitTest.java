package atlas.module.modules;

import org.junit.Test;

import static org.junit.Assert.*;

public class WeaponWaitTest {
    private static int waited(WeaponWait wait, int target, int setting, float roll) {
        int ticks = 0;
        while (!wait.tick(target, setting, roll)) {
            ticks++;
            assertTrue(ticks < 20);
        }
        return ticks;
    }

    @Test
    public void neverInTheFirstTickAndNotAlwaysTheSame() {
        assertEquals(2, waited(new WeaponWait(), 7, 2, 0.0F));
        assertEquals(2, waited(new WeaponWait(), 7, 2, 0.4F));
        assertEquals(3, waited(new WeaponWait(), 7, 2, 0.9F));
        assertEquals(1, waited(new WeaponWait(), 7, 1, 0.0F));
        assertEquals(6, waited(new WeaponWait(), 7, 5, 1.0F));
    }

    @Test
    public void anotherEnemyStartsItOver() {
        WeaponWait wait = new WeaponWait();
        assertFalse(wait.tick(1, 2, 0.0F));
        assertFalse(wait.tick(1, 2, 0.0F));
        assertFalse(wait.tick(2, 2, 0.0F));
        assertFalse(wait.tick(2, 2, 0.0F));
        assertTrue(wait.tick(2, 2, 0.0F));
    }

    @Test
    public void nobodyStartsItOver() {
        WeaponWait wait = new WeaponWait();
        assertFalse(wait.tick(1, 1, 0.0F));
        assertFalse(wait.tick(WeaponWait.NONE, 1, 0.0F));
        assertFalse(wait.tick(1, 1, 0.0F));
        assertTrue(wait.tick(1, 1, 0.0F));
    }
}
