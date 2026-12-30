package atlas.module.modules;

import org.junit.Assert;
import org.junit.Test;

public class HealthCostTest {
    @Test
    public void healingAfterwardsDoesNotMakeItCheaper() {
        HealthCost cost = new HealthCost();
        cost.begin(20.0F);
        for (float health : new float[]{20.0F, 8.0F, 9.0F, 10.0F}) {
            cost.see(health);
        }
        Assert.assertEquals(12.0F, cost.most(), 1.0E-4F);
    }

    @Test
    public void theDearestOneCounts() {
        HealthCost cost = new HealthCost();
        Assert.assertEquals(0.0F, cost.most(), 0.0F);
        cost.begin(20.0F);
        cost.see(13.0F);
        Assert.assertEquals(7.0F, cost.most(), 1.0E-4F);
        cost.see(1.0F);
        cost.begin(18.0F);
        cost.see(15.0F);
        Assert.assertEquals(7.0F, cost.most(), 1.0E-4F);
    }

    @Test
    public void whatWasBrokenOffDoesNotCount() {
        HealthCost cost = new HealthCost();
        cost.begin(20.0F);
        cost.see(0.0F);
        cost.forget();
        cost.see(3.0F);
        Assert.assertEquals(0.0F, cost.most(), 0.0F);
    }
}
