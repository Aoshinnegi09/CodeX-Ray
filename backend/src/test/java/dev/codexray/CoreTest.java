package dev.codexray;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CoreTest {
    @Test void overloaded() {
        var chunks=Source.parse("A.java","package p;\nclass A {\n void m(){ n(); }\n void m(int i){}\n}");
        assertEquals("p.A.m()",chunks.getFirst().symbol());
        assertEquals(3,chunks.getFirst().first());
        assertEquals("n",chunks.getFirst().calls());
        assertEquals("p.A.m(int)",chunks.get(1).symbol());
    }
    @Test void filters() {
        for(String path:new String[]{"../x.java",".git/x.java","src/application.yml","dist/x.js","secret.json","a.exe"})
            assertFalse(Index.allowed(path));
        assertTrue(Index.allowed("src/A.java"));
    }
    @Test void fusion(){
        var scores=new java.util.HashMap<String,Double>();
        Search.fuse(scores,java.util.List.of("a","b"));
        Search.fuse(scores,java.util.List.of("b"));
        assertTrue(scores.get("b")>scores.get("a"));
    }
}