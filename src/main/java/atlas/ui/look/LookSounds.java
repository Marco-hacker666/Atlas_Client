package atlas.ui.look;

import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.SoundCategory;
import org.lwjgl.BufferUtils;
import org.lwjgl.openal.AL;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.ALC10;
import paulscode.sound.SoundBuffer;
import paulscode.sound.codecs.CodecJOrbis;

import java.net.URL;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

public final class LookSounds {
    private static final String[] NAMES = {"hover", "click", "tab", "on", "off", "tick", "back", "open", "close", "type",
            "notify", "error", "alert", "save", "connect", "boot"};
    private static final int VOICES = 10;

    private static final class Pcm {
        final ByteBuffer data;
        final int format, rate;

        Pcm(ByteBuffer data, int format, int rate) {
            this.data = data;
            this.format = format;
            this.rate = rate;
        }
    }

    private static final Map<String, Pcm> DECODED = new ConcurrentHashMap<String, Pcm>();
    private static final Map<String, Integer> BUFFERS = new HashMap<String, Integer>();
    private static final Map<String, Integer> TURN = new HashMap<String, Integer>();
    private static final Map<String, Long> LAST = new HashMap<String, Long>();
    private static final int[] SOURCES = new int[VOICES];
    private static Object context;
    private static int voice;
    private static boolean failed;
    private static String loaded = "";

    private LookSounds() {
    }

    private static long mutedUntil;

    public static void muteClick() {
        mutedUntil = System.currentTimeMillis() + 60L;
    }

    public static boolean clickMuted() {
        return System.currentTimeMillis() < mutedUntil;
    }

    public static void prepare(final String set) {
        if (loaded.contains(set)) {
            return;
        }
        loaded += set + ' ';
        atlas.ui.look.gfx.Pics.later(() -> {
            for (String name : NAMES) {
                for (int take = 0; take < 4; take++) {
                    URL url = LookSounds.class.getResource("/assets/atlas/look/sound/" + set + '-' + name + '-' + take + ".ogg");
                    if (url == null) {
                        break;
                    }
                    CodecJOrbis codec = new CodecJOrbis();
                    codec.initialize(url);
                    SoundBuffer sound = codec.readAll();
                    if (sound == null || sound.audioData == null) {
                        continue;
                    }
                    ByteBuffer data = BufferUtils.createByteBuffer(sound.audioData.length);
                    data.put(sound.audioData).flip();
                    DECODED.put(set + name + take, new Pcm(data, sound.audioFormat.getChannels() == 2 ? AL10.AL_FORMAT_STEREO16 : AL10.AL_FORMAT_MONO16,
                            (int) sound.audioFormat.getSampleRate()));
                    codec.cleanup();
                }
            }
        });
    }

    public static void play(String set, String name) {
        play(set, name, 1.0F);
    }

    public static void play(String set, String name, float pitch) {
        float volume = LookSettings.get().sounds ? LookSettings.get().volume / 100.0F : 0.0F;
        if (volume <= 0.0F || failed) {
            return;
        }
        Minecraft mc = Minecraft.getMinecraft();
        if (mc.gameSettings != null) {
            volume *= mc.gameSettings.getSoundLevel(SoundCategory.MASTER);
        }
        long now = System.currentTimeMillis();
        Long last = LAST.get(name);
        if (volume <= 0.0F || last != null && now - last < (name.equals("hover") ? 45L : 25L)) {
            return;
        }
        LAST.put(name, now);
        try {
            if (!AL.isCreated()) {
                return;
            }
            Object current = ALC10.alcGetCurrentContext();
            if (current == null) {
                return;
            }
            if (!current.equals(context)) {
                BUFFERS.clear();
                AL10.alGetError();
                for (int i = 0; i < VOICES; i++) {
                    SOURCES[i] = AL10.alGenSources();
                    AL10.alSourcei(SOURCES[i], AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
                }
                context = current;
            }
            int takes = 0;
            while (takes < 4 && DECODED.containsKey(set + name + takes)) {
                takes++;
            }
            if (takes == 0) {
                return;
            }
            int turn = TURN.containsKey(name) ? TURN.get(name) + 1 : 0;
            TURN.put(name, turn);
            String key = set + name + turn % takes;
            Integer buffer = BUFFERS.get(key);
            if (buffer == null) {
                Pcm pcm = DECODED.get(key);
                buffer = AL10.alGenBuffers();
                AL10.alBufferData(buffer, pcm.format, pcm.data, pcm.rate);
                pcm.data.rewind();
                BUFFERS.put(key, buffer);
            }
            int source = SOURCES[voice = (voice + 1) % VOICES];
            AL10.alSourceStop(source);
            AL10.alSourcei(source, AL10.AL_BUFFER, buffer);
            AL10.alSourcef(source, AL10.AL_PITCH, pitch);
            AL10.alSourcef(source, AL10.AL_GAIN, Math.min(1.0F, volume * volume * 1.5F));
            AL10.alSourcePlay(source);
            AL10.alGetError();
        } catch (Throwable t) {
            failed = true;
            System.err.println("[Atlas] interface sounds off: " + t);
        }
    }
}
