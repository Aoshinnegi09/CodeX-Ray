package dev.codexray;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.util.stream.*;

class BoundaryTest {
    @Test void sourceWindowsMatchOriginalLines(){
        var lines=IntStream.range(1,155).mapToObj(i->"source line "+i).toList();
        var chunks=Source.parse("docs.md",String.join("\n",lines));
        assertTrue(chunks.size()>2);
        for(var c:chunks) assertEquals(String.join("\n",lines.subList(c.first()-1,c.last())),c.body());
        assertEquals(lines.size(),chunks.getLast().last());
        assertEquals(3,chunks.getFirst().last()-chunks.get(1).first()+1);
    }
    @Test void malformedJavaHasNoInferredCall(){
        var c=Source.parse("Broken.java","class Broken { void x( { save();").getFirst();
        assertEquals("Text",c.kind());
        assertTrue(c.calls().isBlank());
    }
    @Test void identityIsScoped(){
        var a=Source.parse("A.md","Hello").getFirst();
        UUID repo=UUID.randomUUID();
        assertEquals(a.id(repo),Source.parse("A.md","Hello").getFirst().id(repo));
        assertNotEquals(a.id(repo),a.id(UUID.randomUUID()));
        assertNotEquals(a.id(repo),Source.parse("A.md","Hi").getFirst().id(repo));
    }
    @Test void noCloudFallbackWithoutCredentials(){
        assertThrows(IllegalStateException.class,()->new Vectors(true,""));
        var vector=new Vectors(false,"").embed("loadOrder");
        assertEquals(256,vector.length);
        assertEquals(1,Search.dot(vector,vector),0.0001);
    }
    @Test void passwordsAreBoundedByEncodedLength(){
        assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->new Access.Credentials("alice","界".repeat(25)));
    }
}