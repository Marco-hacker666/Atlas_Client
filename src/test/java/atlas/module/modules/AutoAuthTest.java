package atlas.module.modules;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class AutoAuthTest {
    private static final List<String> HERE = Arrays.asList("Me_Myself", "Stranger", "ab");

    @Test
    public void aPlayersLineIsNoQuestion() {
        assertTrue(AutoAuth.writtenByAPlayer("<Stranger> type ", HERE, "Me_Myself"));
        assertTrue(AutoAuth.writtenByAPlayer("[VIP] stranger \u00bb use ", HERE, "Me_Myself"));
        assertTrue("not in the player list, but the game's form of chat", AutoAuth.writtenByAPlayer("[Lobby] <Nobody> use ", HERE, "Me_Myself"));
        assertTrue("our own chat", AutoAuth.writtenByAPlayer("Me_Myself: I use ", HERE, "Me_Myself"));
    }

    @Test
    public void theServersQuestionIsOne() {
        assertFalse(AutoAuth.writtenByAPlayer("Please log in with ", HERE, "Me_Myself"));
        assertFalse(AutoAuth.writtenByAPlayer("AuthMe \u00bb Please log in: ", HERE, "Me_Myself"));
        assertFalse("greeted by name", AutoAuth.writtenByAPlayer("Welcome back Me_Myself! Use ", HERE, "Me_Myself"));
        assertFalse("part of a longer word", AutoAuth.writtenByAPlayer("Strangers and friends, use ", HERE, "Me_Myself"));
        assertFalse("a name of two letters is in too many words", AutoAuth.writtenByAPlayer("ab ", HERE, "Me_Myself"));
    }

    @Test
    public void onlyOnTheServersNamed() {
        assertTrue("none named: everywhere", AutoAuth.listed("", "play.example.net"));
        assertTrue(AutoAuth.listed("example.net", "play.example.net:25565"));
        assertTrue(AutoAuth.listed("other.org, Play.Example.net", "play.example.net"));
        assertFalse(AutoAuth.listed("example.net", "badexample.net"));
        assertFalse(AutoAuth.listed("example.net", ""));
    }
}
