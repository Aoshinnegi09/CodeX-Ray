package dev.codexray;

import java.nio.file.*;
import java.util.*;
import org.eclipse.jgit.api.Git;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.*;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.transaction.support.TransactionTemplate;
import static org.junit.jupiter.api.Assertions.*;

class IndexTimingTest {
    @Test void interruptedThenIncremental(@TempDir Path root) throws Exception {
        var ds=new DriverManagerDataSource("jdbc:h2:mem:timing;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        Flyway.configure().dataSource(ds).load().migrate();
        var db=new JdbcTemplate(ds);
        UUID id=UUID.randomUUID();
        db.update("insert into accounts values(?,?,?)",id,"timing","unused");
        db.update("insert into workspaces values(?,?)",id,id);
        db.update("insert into repos(id,workspace,source,state) values(?,?,'main','SCANNING')",id,id);
        var worker=new Index(db,new TransactionTemplate(new DataSourceTransactionManager(ds)),root.toString(),new MockEnvironment(),new Vectors(false,""));
        assertEquals("PENDING",db.queryForObject("select state from repos",String.class));
        try(var git=Git.init().setDirectory(root.toFile()).setInitialBranch("main").call();
            var files=Files.list(Path.of("src/main/java/dev/codexray"))){
            for(Path p:files.toList())Files.copy(p,root.resolve(p.getFileName()));
            for(String phase:List.of("full","unchanged","one-edit")){
                if(phase.equals("one-edit"))Files.writeString(root.resolve("Ray.java"),"class Ray { void edited(){} }");
                git.add().addFilepattern(".").call();
                git.commit().setAllowEmpty(true).setMessage(phase).setAuthor("Demo","demo@example.org").setCommitter("Demo","demo@example.org").call();
                db.update("update repos set state='PENDING'");
                long start=System.nanoTime();
                worker.next();
                long elapsed=System.nanoTime()-start;
                assertEquals("COMPLETED",db.queryForObject("select state from repos",String.class));
                assertEquals(git.getRepository().resolve("HEAD").name(),db.queryForObject("select revision from repos",String.class));
                System.out.println("Index measurement "+phase+" ms="+elapsed/1e6+" files="+db.queryForObject("select count(*) from indexed_files",Integer.class));
            }
            assertEquals(1,db.queryForObject("select count(*) from chunks where symbol='Ray.edited()'",Integer.class));
        }
    }
}