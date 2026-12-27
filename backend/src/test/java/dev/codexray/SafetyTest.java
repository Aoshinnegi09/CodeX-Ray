package dev.codexray;

import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class SafetyTest {
    @Test void githubOnlyTakesSlugs(){
        assertTrue(Github.allowed("octocat/Spoon-Knife"));
        for(String s:new String[]{"localhost","http://127.0.0.1/x","a/../../secret","owner/repo.git",
            "a/b?url=foo","owner/a%2fb","a/b@c","a\\b","/a/b","a/b\n"})assertFalse(Github.allowed(s),s);
    }
    @Test void privateImportIsBoundToOneWorkspaceAndNeverCloud(){
        var id=java.util.UUID.randomUUID();
        assertEquals("",Github.credential("other/repo",id,"approved/repo",id.toString(),"mock",false));
        assertEquals("mock",Github.credential("approved/repo",id,"approved/repo",id.toString(),"mock",false));
        assertThrows(IllegalStateException.class,()->Github.credential("approved/repo",id,"approved/repo","another","mock",false));
        assertThrows(IllegalStateException.class,()->Github.credential("approved/repo",id,"approved/repo",id.toString(),"mock",true));
    }
    @Test void limitIsScopedAndExpires(){
        var l=new Limits();
        assertTrue(l.permit("a",1,0));
        assertFalse(l.permit("a",1,59000));
        assertTrue(l.permit("b",1,59000));
        assertTrue(l.permit("a",1,60000));
    }
    @Test void excerptMustMatchExactLines(){
        Source hit=new Source("A.java",2,3,"","","a\nb","");
        assertTrue(Evidence.matches(hit,"header\r\na\r\nb"));
        assertFalse(Evidence.matches(hit,"a\nb\nfooter"));
        assertFalse(Evidence.matches(hit,"header\na"));
    }
    @Test void secretShapesAreBlocked(){
        assertTrue(Vectors.sensitive.matcher("Authorization: Bearer "+"x".repeat(12)).find());
        assertTrue(Vectors.sensitive.matcher("API_KEY = example").find());
        assertFalse(Vectors.sensitive.matcher("order.validateQuantity(0)").find());
    }
}