package dev.codexray;

import java.util.*;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

class StoresIT {
    @Test void verifyStore() {
        boolean both="both".equals(System.getenv("RAY_STORE"));
        boolean pg=both||"pg".equals(System.getenv("RAY_STORE"));
        String port=System.getenv("RAY_PORT");
        String password=System.getenv("RAY_TEST_PASSWORD");
        var ds=pg?new DriverManagerDataSource("jdbc:postgresql://127.0.0.1:"+port+"/postgres","postgres",password):
            new DriverManagerDataSource("jdbc:h2:mem:graph;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        var locations=pg?new String[]{"classpath:db/migration","classpath:db/postgres"}:new String[]{"classpath:db/migration"};
        Flyway.configure().dataSource(ds).locations(locations).load().migrate();
        var db=new JdbcTemplate(ds);
        var env=new MockEnvironment();
        if(pg)env.setActiveProfiles("postgres");
        var index=new Index(db,new TransactionTemplate(),"unused",env,new Vectors(false,""));
        var search=new Search(db,index);
        UUID repo=UUID.randomUUID();
        db.update("insert into accounts values(?,?,?)",repo,"demo","unused");
        db.update("insert into workspaces values(?,?)",repo,repo);
        db.update("insert into repos(id,workspace,source,state,revision,model_id) values(?,?,'main','COMPLETED','rev1','test-hash-v1:256')",repo,repo);
        for(Source c:Source.parse("A.java","class A {\n void submitOrder(){ persist(); }\n void persist(){}\n}")){
            db.update("insert into chunks(id,repo,path,first_line,last_line,symbol,kind,body,calls,digest) values(?,?,?,?,?,?,?,?,?,?)",
                c.id(repo),repo,c.path(),c.first(),c.last(),c.symbol(),c.kind(),c.body(),c.calls(),c.digest());
            if(pg) db.update("update chunks set embedding=cast(? as vector) where id=?",Arrays.toString(Search.vector(c.body())),c.id(repo));
        }
        assertThrows(org.springframework.web.server.ResponseStatusException.class,()->search.ask(UUID.randomUUID(),repo,"persist",Search.Mode.GRAPH));
        if(pg){
            assertEquals(2,db.queryForObject("select count(*) from pg_indexes where indexname in ('lexical','chunk_cosine')",Integer.class));
            assertFalse(search.ask(repo,repo,"submitOrder",Search.Mode.HYBRID).evidence().isEmpty());
            assertFalse(search.ask(repo,repo,"submitOrder",Search.Mode.VECTOR).evidence().isEmpty());
            db.update("update chunks set embedding=null");
            assertTrue(search.ask(repo,repo,"submitOrder",Search.Mode.VECTOR).evidence().isEmpty());
            if(!both)return;
            db.update("update chunks set embedding=cast(? as vector)",Arrays.toString(Search.vector("submitOrder")));
        }
        Graph graph=new Graph(db,"bolt://127.0.0.1:"+(both?System.getenv("RAY_BOLT"):port),password);
        index.attach(graph);
        try {
            graph.enqueue(repo,"rev1");
            var down=new Graph(db,"bolt://127.0.0.1:1",password);
            try{down.project();}finally{down.close();}
            assertEquals(1,db.queryForObject("select attempts from projections",Integer.class));
            db.update("update projections set retry_at=current_timestamp");
            graph.project();
            assertEquals(0,db.queryForObject("select count(*) from projections",Integer.class));
            assertTrue(search.ask(repo,repo,"submitOrder",Search.Mode.GRAPH).uncertainty().contains("Neo4j + local"));
            assertEquals(1,graph.neighbors(repo,"rev1","A.submitOrder()").orElseThrow().size());
            assertTrue(graph.neighbors(UUID.randomUUID(),"rev1","A.submitOrder()").orElseThrow().isEmpty());
            db.update("delete from chunks where symbol='A.persist()'");
            db.update("update repos set revision='rev2'");
            graph.enqueue(repo,"rev2");
            graph.project();
            assertTrue(graph.neighbors(repo,"rev1","A.submitOrder()").orElseThrow().isEmpty());
            try(var session=graph.driver.session()){
                assertEquals(2,session.run("MATCH (c:Code {rev:'rev2'}) RETURN count(c)").single().get(0).asInt());
                graph.enqueue(repo,null);
                graph.project();
                assertEquals(0,session.run("MATCH (c:Code) RETURN count(c)").single().get(0).asInt());
            }
        } finally {graph.close();}
    }
}