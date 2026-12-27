package dev.codexray;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.util.*;
import org.junit.jupiter.api.Test;

class ProviderTest {
    final String revision="a".repeat(40);
    final List<Source> sources=List.of(new Source("A.java",2,2,"A.run()","MethodDeclaration","void run(){ save(); }","save"));
    final Search.Answer answer=new Search.Answer(UUID.randomUUID(),revision,"",sources,List.of(),"");

    @Test void rejectFabricatedReferences(){
        assertFalse(Grounding.valid(new Grounding.Claim("ok",2,"void run()"),sources));
        assertFalse(Grounding.valid(new Grounding.Claim("ok",1,"void madeUp()"),sources));
        assertFalse(Grounding.valid(new Grounding.Claim("ok",1,"void run()"),List.of(new Source("A.java",1,8,"","","void run()",""))));
    }

    @Test void plannerDeadline(){
        var timeout=assertThrows(org.springframework.web.server.ResponseStatusException.class,
            ()->Agent.timed(System.nanoTime()+20000000L,()->{Thread.sleep(5000);return "late";}));
        assertEquals(504,timeout.getStatusCode().value());
    }

    @Test void scopedProvider(){
        Vectors v=new Vectors("gemini","local",revision,"chat","embed","http://127.0.0.1:1");
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->v.authorize("b".repeat(40)));
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->v.reserve("api_key = example"));
        for(int i=0;i<24;i++)v.reserve("ok");
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->v.reserve("blocked"));
    }

    @Test void springAiGoogleWireContract() throws Exception {
        var json=new ObjectMapper();
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        var paths=new ArrayList<String>();
        server.createContext("/v1beta/openai/",exchange->{
            String path=exchange.getRequestURI().getPath();
            paths.add(path);
            var request=json.readTree(exchange.getRequestBody());
            boolean vector=path.endsWith("embeddings");
            var claim=new Grounding.Claim("The method invokes save.",1,"void run()");
            var payload=vector?Map.of("object","list","usage",Map.of("prompt_tokens",1,"total_tokens",1),"model","embed","data",List.of(Map.of("index",0,"object","embedding","embedding",Collections.nCopies(256,0.5)))):
                Map.of("id","local","model","chat","object","chat.completion","created",1,"choices",List.of(Map.of("index",0,"finish_reason","stop","message",Map.of("role","assistant","content",json.writeValueAsString(claim)))));
            byte[] data=json.writeValueAsBytes(payload);
            boolean valid="Bearer local".equals(exchange.getRequestHeaders().getFirst("Authorization")) &&
                (vector?request.path("dimensions").asInt()==256&&"float".equals(request.path("encoding_format").asText()):request.path("messages").size()==2);
            exchange.getResponseHeaders().set("Content-Type","application/json");
            exchange.sendResponseHeaders(valid?200:400,data.length);
            exchange.getResponseBody().write(data);
            exchange.close();
        });
        server.start();
        var v=new Vectors("gemini","local",revision,"chat","embed","http://127.0.0.1:"+server.getAddress().getPort());
        var grounding=new Grounding(v,json);
        try{
            assertEquals(0.5f,v.embed("example")[0]);
            assertTrue(grounding.explain("run",answer).contains("A.java L2"));
            assertEquals(List.of("/v1beta/openai/embeddings","/v1beta/openai/chat/completions"),paths);
        } finally {server.stop(0);}
        assertTrue(grounding.explain("run",answer).startsWith("Evidence only"));
    }
}