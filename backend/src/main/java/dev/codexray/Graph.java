package dev.codexray;

import java.util.*;
import jakarta.annotation.PreDestroy;
import org.neo4j.driver.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import java.util.concurrent.TimeUnit;

@Component
class Graph {
    final JdbcTemplate db;
    final Driver driver;

    Graph(JdbcTemplate db,@Value("${ray.graph:}") String uri,@Value("${GRAPH_PASSWORD:}") String password) {
        this.db=db;
        driver=uri.isBlank()?null:GraphDatabase.driver(uri,AuthTokens.basic("neo4j",password),
            Config.builder().withMaxConnectionPoolSize(2).withConnectionTimeout(3,TimeUnit.SECONDS)
                .withMaxTransactionRetryTime(3,TimeUnit.SECONDS).build());
    }
    @PreDestroy void close(){if(driver!=null)driver.close();}

    void enqueue(UUID repo,String rev){
        db.update("delete from projections where repo=?",repo);
        db.update("insert into projections(repo,revision) values(?,?)",repo,rev);
    }

    @Scheduled(fixedDelay=5000)
    void project(){
        if(driver==null)return;
        var jobs=db.queryForList("select repo,revision from projections where retry_at<=current_timestamp order by attempts,repo limit 1");
        if(jobs.isEmpty())return;
        UUID id=(UUID)jobs.getFirst().get("repo");
        String rev=(String)jobs.getFirst().get("revision");
        String key=Objects.toString(rev,"deleted");
        try(var session=driver.session()){
            session.run("CREATE CONSTRAINT code_key IF NOT EXISTS FOR (c:Code) REQUIRE c.key IS UNIQUE").consume();
            session.run("CREATE INDEX code_scope IF NOT EXISTS FOR (c:Code) ON (c.repo,c.rev)").consume();
            var nodes=db.queryForList("select id as key_id,symbol,path,first_line,last_line,kind,calls from chunks where repo=?",id);
            for(var row:nodes) {
                String symbol=row.get("symbol").toString().split("\\(",2)[0];
                row.put("name",symbol.substring(symbol.lastIndexOf('.')+1));
            }
            if(rev!=null && db.queryForList("select id from repos where id=? and revision=?",id,rev).isEmpty())return;
            session.executeWrite(tx->{
                tx.run("MATCH (c:Code {repo:$id}) DETACH DELETE c",Map.of("id",id.toString())).consume();
                if(rev!=null){
                    var args=Map.<String,Object>of("repo",id.toString(),"rev",rev,"nodes",nodes);
                    tx.run("""
                        UNWIND $nodes AS n CREATE (c:Code {key:n.key_id, repo:$repo, rev:$rev,
                        symbol:n.symbol, name:n.name, path:n.path, first:n.first_line, last:n.last_line,
                        kind:n.kind, calls:split(n.calls, ',')})
                        """,args).consume();
                    tx.run("""
                        MATCH (a:Code {repo:$repo,rev:$rev}) UNWIND a.calls AS target
                        MATCH (b:Code {repo:$repo,rev:$rev,kind:'MethodDeclaration',name:target})
                        WITH a,b LIMIT 12000 CREATE (a)-[:CALLS {basis:'inferred by name'}]->(b)
                        """,args).consume();
                }
                return true;
            });
            db.update("delete from projections where repo=? and coalesce(revision,'deleted')=?",id,key);
        }catch(RuntimeException ex){
            db.update("update projections set attempts=attempts+1,retry_at=? where repo=? and coalesce(revision,'deleted')=?",java.time.OffsetDateTime.now().plusSeconds(30),id,key);
        }
    }

    Optional<List<String>> neighbors(UUID repo,String rev,String symbol){
        if(driver==null)return Optional.empty();
        try(var session=driver.session()){
            return Optional.of(session.run("""
                MATCH (a:Code {repo:$repo,rev:$rev,symbol:$symbol})-[:CALLS]-(b:Code {repo:$repo,rev:$rev})
                RETURN DISTINCT b.key AS id ORDER BY id LIMIT 16
                """,Map.of("repo",repo.toString(),"rev",rev,"symbol",symbol)).list(r->r.get("id").asString()));
        }catch(RuntimeException unavailable){return Optional.empty();}
    }
}