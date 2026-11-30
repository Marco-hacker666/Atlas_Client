package atlas.mixin;

import net.minecraft.network.play.server.S14PacketEntity;
import net.minecraftforge.fml.relauncher.Side;
import net.minecraftforge.fml.relauncher.SideOnly;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The moved entity's id, so the network thread can match the packet without looking the entity up in the world. */
@SideOnly(Side.CLIENT)
@Mixin(S14PacketEntity.class)
public interface IAccessorS14PacketEntity {
    @Accessor("entityId")
    int getEntityId();
}
