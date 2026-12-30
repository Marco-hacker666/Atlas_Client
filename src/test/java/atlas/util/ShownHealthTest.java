package atlas.util;

import org.junit.Assert;
import org.junit.Test;

public class ShownHealthTest {
    @Test
    public void knowsATitleThatMeansHealth() {
        for (String title : new String[]{"\u00a7c\u2764", "\u2665", "HP", "Health", "\u00a7chealth"}) {
            Assert.assertTrue(title, TeamUtil.titlesHealth(title));
        }
    }

    @Test
    public void otherNumbersBelowTheNameAreNotHealth() {
        for (String title : new String[]{null, "", "Kills", "Level", "\u2b50"}) {
            Assert.assertFalse(String.valueOf(title), TeamUtil.titlesHealth(title));
        }
    }
}
