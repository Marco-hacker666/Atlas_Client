package atlas.module.modules;

import atlas.util.ReplyLog;
import net.minecraft.client.Minecraft;
import net.minecraft.item.ItemStack;
import net.minecraft.network.Packet;
import net.minecraft.network.play.server.S00PacketKeepAlive;
import net.minecraft.network.play.server.S02PacketChat;
import net.minecraft.network.play.server.S06PacketUpdateHealth;
import net.minecraft.network.play.server.S07PacketRespawn;
import net.minecraft.network.play.server.S08PacketPlayerPosLook;
import net.minecraft.network.play.server.S09PacketHeldItemChange;
import net.minecraft.network.play.server.S12PacketEntityVelocity;
import net.minecraft.network.play.server.S19PacketEntityStatus;
import net.minecraft.network.play.server.S1CPacketEntityMetadata;
import net.minecraft.network.play.server.S1DPacketEntityEffect;
import net.minecraft.network.play.server.S1EPacketRemoveEntityEffect;
import net.minecraft.network.play.server.S20PacketEntityProperties;
import net.minecraft.network.play.server.S22PacketMultiBlockChange;
import net.minecraft.network.play.server.S23PacketBlockChange;
import net.minecraft.network.play.server.S27PacketExplosion;
import net.minecraft.network.play.server.S2BPacketChangeGameState;
import net.minecraft.network.play.server.S2DPacketOpenWindow;
import net.minecraft.network.play.server.S2EPacketCloseWindow;
import net.minecraft.network.play.server.S2FPacketSetSlot;
import net.minecraft.network.play.server.S30PacketWindowItems;
import net.minecraft.network.play.server.S32PacketConfirmTransaction;
import net.minecraft.network.play.server.S39PacketPlayerAbilities;
import net.minecraft.network.play.server.S3FPacketCustomPayload;
import net.minecraft.network.play.server.S40PacketDisconnect;
import net.minecraft.util.BlockPos;

import java.util.Locale;

/** Puts what the server sends about the player himself into words. What it says about others is left out, and so is what anybody writes in the chat. */
final class Replies {
    private static final Minecraft mc = Minecraft.getMinecraft();
    private static final int NEAR = 6;

    private Replies() {
    }

    /** Off the thread of the game. */
    static void note(ReplyLog log, Packet<?> packet, long now) {
        if (mc.thePlayer == null) {
            return;
        }
        if (packet instanceof S32PacketConfirmTransaction) {
            S32PacketConfirmTransaction confirm = (S32PacketConfirmTransaction) packet;
            log.confirmation(confirm.getActionNumber(), confirm.func_148888_e(), now);
        } else if (packet instanceof S00PacketKeepAlive) {
            log.keepAlive();
        } else {
            String words = words(packet);
            if (words != null) {
                log.got(words, now);
            }
        }
    }

    private static boolean own(int id) {
        return id == mc.thePlayer.getEntityId();
    }

    private static String numbers(double x, double y, double z) {
        return String.format(Locale.ROOT, "%.3f %.3f %.3f", x, y, z);
    }

    private static String item(ItemStack stack) {
        return stack == null ? "nothing" : stack.stackSize + " " + stack.getUnlocalizedName();
    }

    private static String block(BlockPos at, net.minecraft.block.state.IBlockState state) {
        BlockPos feet = new BlockPos(mc.thePlayer);
        BlockPos away = at.subtract(feet);
        return Math.abs(away.getX()) > NEAR || Math.abs(away.getY()) > NEAR || Math.abs(away.getZ()) > NEAR ? null
                : ReplyLog.BLOCK + away.getX() + " " + away.getY() + " " + away.getZ() + " from him: " + state.getBlock().getUnlocalizedName();
    }

    private static String words(Packet<?> packet) {
        if (packet instanceof S08PacketPlayerPosLook) {
            S08PacketPlayerPosLook place = (S08PacketPlayerPosLook) packet;
            java.util.Set<S08PacketPlayerPosLook.EnumFlags> added = place.func_179834_f();
            if (added.contains(S08PacketPlayerPosLook.EnumFlags.X) || added.contains(S08PacketPlayerPosLook.EnumFlags.Y)
                    || added.contains(S08PacketPlayerPosLook.EnumFlags.Z)) {
                return "position, " + numbers(place.getX(), place.getY(), place.getZ()) + " with " + added + " added to his";
            }
            return "position, " + numbers(place.getX() - mc.thePlayer.posX, place.getY() - mc.thePlayer.posY, place.getZ() - mc.thePlayer.posZ) + " from him";
        }
        if (packet instanceof S12PacketEntityVelocity) {
            S12PacketEntityVelocity push = (S12PacketEntityVelocity) packet;
            return own(push.getEntityID()) ? "push " + numbers(push.getMotionX() / 8000.0, push.getMotionY() / 8000.0, push.getMotionZ() / 8000.0) : null;
        }
        if (packet instanceof S27PacketExplosion) {
            S27PacketExplosion blast = (S27PacketExplosion) packet;
            return "explosion, push " + numbers(blast.func_149149_c(), blast.func_149144_d(), blast.func_149147_e());
        }
        if (packet instanceof S23PacketBlockChange) {
            return block(((S23PacketBlockChange) packet).getBlockPosition(), ((S23PacketBlockChange) packet).getBlockState());
        }
        if (packet instanceof S22PacketMultiBlockChange) {
            for (S22PacketMultiBlockChange.BlockUpdateData change : ((S22PacketMultiBlockChange) packet).getChangedBlocks()) {
                String near = block(change.getPos(), change.getBlockState());
                if (near != null) {
                    return near + ", with others";
                }
            }
            return null;
        }
        if (packet instanceof S2FPacketSetSlot) {
            S2FPacketSetSlot slot = (S2FPacketSetSlot) packet;
            return "slot " + slot.func_149173_d() + " of window " + slot.func_149175_c() + ": " + item(slot.func_149174_e());
        }
        if (packet instanceof S30PacketWindowItems) {
            return "the whole inventory again, window " + ((S30PacketWindowItems) packet).func_148911_c();
        }
        if (packet instanceof S09PacketHeldItemChange) {
            return "hand to slot " + ((S09PacketHeldItemChange) packet).getHeldItemHotbarIndex();
        }
        if (packet instanceof S06PacketUpdateHealth) {
            S06PacketUpdateHealth health = (S06PacketUpdateHealth) packet;
            return String.format(Locale.ROOT, "health %.1f, food %d", health.getHealth(), health.getFoodLevel());
        }
        if (packet instanceof S39PacketPlayerAbilities) {
            S39PacketPlayerAbilities may = (S39PacketPlayerAbilities) packet;
            return "abilities: may fly " + may.isAllowFlying() + ", flies " + may.isFlying();
        }
        if (packet instanceof S1CPacketEntityMetadata) {
            return own(((S1CPacketEntityMetadata) packet).getEntityId()) ? "his state (running, sneaking, using something)" : null;
        }
        if (packet instanceof S20PacketEntityProperties) {
            return own(((S20PacketEntityProperties) packet).getEntityId()) ? "his attributes (speed)" : null;
        }
        if (packet instanceof S1DPacketEntityEffect) {
            return own(((S1DPacketEntityEffect) packet).getEntityId()) ? "effect " + ((S1DPacketEntityEffect) packet).getEffectId() + " begins" : null;
        }
        if (packet instanceof S1EPacketRemoveEntityEffect) {
            return own(((S1EPacketRemoveEntityEffect) packet).getEntityId()) ? "effect " + ((S1EPacketRemoveEntityEffect) packet).getEffectId() + " ends" : null;
        }
        if (packet instanceof S19PacketEntityStatus) {
            return mc.theWorld != null && ((S19PacketEntityStatus) packet).getEntity(mc.theWorld) == mc.thePlayer
                    ? "status " + ((S19PacketEntityStatus) packet).getOpCode() : null;
        }
        if (packet instanceof S2BPacketChangeGameState) {
            int state = ((S2BPacketChangeGameState) packet).getGameState();
            // 7 and 8 are how dark the sky is and how hard it rains
            return state == 7 || state == 8 ? null : "game state " + ((S2BPacketChangeGameState) packet).getGameState() + " " + ((S2BPacketChangeGameState) packet).func_149137_d();
        }
        if (packet instanceof S2DPacketOpenWindow) {
            return "opens window " + ((S2DPacketOpenWindow) packet).getWindowId();
        }
        if (packet instanceof S2EPacketCloseWindow) {
            return "closes the window";
        }
        if (packet instanceof S3FPacketCustomPayload) {
            return "message on channel " + ((S3FPacketCustomPayload) packet).getChannelName();
        }
        if (packet instanceof S40PacketDisconnect) {
            return "throws him out: " + ((S40PacketDisconnect) packet).getReason().getUnformattedText();
        }
        if (packet instanceof S07PacketRespawn) {
            return "another world, or born again";
        }
        // whoever writes something there is not asked: only that there was a line
        return packet instanceof S02PacketChat ? "a line of chat" : null;
    }
}
