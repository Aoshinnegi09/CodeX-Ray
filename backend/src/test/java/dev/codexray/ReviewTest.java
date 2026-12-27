package dev.codexray;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ReviewTest {
    @Test void onlyProposeForMatchingGuard(){
        var source=Source.parse("A.java","class A {\n void check(int x){if(x <= 0) throw new IllegalArgumentException();}\n void other(int x){}\n}");
        assertTrue(Review.proposal(source.getFirst()).orElseThrow().contains("subject.check(0)"));
        assertTrue(Review.proposal(source.get(1)).isEmpty());
    }
}