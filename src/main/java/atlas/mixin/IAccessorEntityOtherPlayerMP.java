package atlas.mixin;

import net.minecraft.client.entity.EntityOtherPlayerMP;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@SideOnly(Side.CLIENT)
@Mixin(EntityOtherPlayerMP.class)
public interface IAccessorEntityOtherPlayerMP {
    @Accessor("otherPlayerMPPosRotationIncrements")
    int getIncrements();

    @Accessor("otherPlayerMPX")
    double getTargetX();

    @Accessor("otherPlayerMPY")
    double getTargetY();

    @Accessor("otherPlayerMPZ")
    double getTargetZ();
}
