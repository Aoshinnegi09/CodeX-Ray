package dev.codexray;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ImpactTest {
    @Test void resolvesReceiverAndMultiHopApi(){
        var facts=new ArrayList<>(Declarations.parse("Controller.java","@RestController class Api { Service s; @GetMapping void get(){s.create();} }"));
        facts.addAll(Declarations.parse("S.java","class Service { void create(){validate();} void validate(){} }"));
        facts.addAll(Declarations.parse("Other.java","class Other {void validate(){} }"));
        var report=Impact.analyze(UUID.randomUUID(),"abc","Service.validate()",facts);
        assertEquals(2,report.callers().size());
        assertEquals(2,report.callers().getLast().depth());
        assertEquals("HIGH",report.risk());
        assertEquals("Api.get()",report.callers().getLast().caller().symbol());
        assertEquals(List.of("Service"),Impact.analyze(UUID.randomUUID(),"abc","Api",facts).definitions().getFirst().dependencies());
    }
    @Test void unresolvedOverloadIsNotAnEdge(){
        var facts=Declarations.parse("A.java","class A {void read(int i){} void read(String s){} void run(){read(x);} }");
        var report=Impact.analyze(UUID.randomUUID(),"abc","read",facts);
        assertTrue(report.callers().isEmpty());
        assertEquals(1,report.unresolved());
        assertEquals("UNKNOWN",Impact.analyze(UUID.randomUUID(),"abc","absent",facts).risk());
    }
    @Test void controlInventoryOnlyIncludesRecognizedDeclarations(){
        var facts=Declarations.parse("A.java","class A { @Secured(\"ROLE_USER\") void read(){} @Override public String toString(){return \"\";} }");
        var controls=Inspection.controls(facts);
        assertEquals(1,controls.size());
        assertEquals("@Secured",controls.getFirst().annotation());
        assertEquals("A.read()",controls.getFirst().symbol());
    }
    @Test void injectedInterfaceAndInheritedOverloads(){
        var facts=new ArrayList<>(Declarations.parse("Port.java","interface Port {void read(int n); void read(String s);}"));
        facts.addAll(Declarations.parse("App.java","class App { final Port port; App(Port p){this.port=p;} void run(){port.read(3);} }"));
        facts.addAll(Declarations.parse("Base.java","class Base {void emit(String s){} } class Child extends Base {void run(){emit(\"x\");}}"));
        for(String target:List.of("Port.read(int)","Base.emit(String)"))
            assertEquals(1,Impact.analyze(UUID.randomUUID(),"abc",target,facts).callers().size());
    }
    @Test void recursiveGraphTerminates(){
        var facts=Declarations.parse("Test.java","class A { void first(){second();} @Test void second(){first();} }");
        var report=Impact.analyze(UUID.randomUUID(),"abc","first",facts);
        assertEquals(2,report.callers().size());
        assertFalse(report.truncated());
        assertTrue(report.tests().contains("A.second()"));
    }
}