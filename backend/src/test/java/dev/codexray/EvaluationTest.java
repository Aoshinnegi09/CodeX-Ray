package dev.codexray;

import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.mock.env.MockEnvironment;
import static org.junit.jupiter.api.Assertions.*;

class EvaluationTest {
    static double discount(int rank){return Math.log(2)/Math.log(rank+1);}
    @Test void metrics(){
        assertEquals(1,discount(1),0.0001);
        assertEquals(.5,discount(3),0.0001);
    }
    @Test void orders() throws Exception {evaluate("orders","../demo-repository",44);}
    @Test void backend() throws Exception {evaluate("backend","src/main/java",20);}
    void evaluate(String corpus,String folder,int positives) throws Exception {
        var db=new JdbcTemplate(new DriverManagerDataSource("jdbc:h2:mem:eval"+corpus+";MODE=PostgreSQL;DB_CLOSE_DELAY=-1"));
        for(String file:List.of("V1__core","V3__model"))
            for(String sql:Files.readString(Path.of("src/main/resources/db/migration/"+file+".sql")).split(";"))
                if(!sql.isBlank())db.execute(sql);
        var id=UUID.randomUUID();
        db.update("insert into accounts values(?,?,?)",id,"eval","unused");
        db.update("insert into workspaces values(?,?)",id,id);
        db.update("insert into repos(id,workspace,source,state,revision,model_id) values(?,?,'main','COMPLETED','fixture','test-hash-v1:256')",id,id);
        var search=new Search(db,new Index(db,new TransactionTemplate(),"unused",new MockEnvironment(),new Vectors(false,"")));
        var original=new HashMap<String,String>();
        try(var files=Files.walk(Path.of(folder))){
            for(Path p:files.filter(p->p.toString().endsWith(".java")&&!p.toString().contains(".git")).toList()){
                original.put(p.getFileName().toString(),Files.readString(p));
                for(Source c:Source.parse(p.getFileName().toString(),Files.readString(p)))
                    db.update("insert into chunks values(?,?,?,?,?,?,?,?,?,?)",c.id(id),id,c.path(),c.first(),c.last(),c.symbol(),c.kind(),c.body(),c.calls(),c.digest());
            }
        }
        var lines=Files.readAllLines(Path.of("../evaluation/datasets/"+corpus+".tsv"));
        assertEquals(positives==44?51:23,lines.size());
        String report="| Mode | P@3 | Recall / hit@3 | MRR@3 | nDCG@3 | Abstained / "+(lines.size()-1-positives)+" | Median ms | p95 ms |\n|---|---|---|---|---|---|---|---|\n";
        for(var mode:Search.Mode.values()){
            int citations=0;
            int hits=0,abstain=0,n=0;
            double rr=0,dcg=0;
            List<Double> times=new ArrayList<>();
            for(String row:lines.subList(1,lines.size())){
                String[] fields=row.split("\t");
                long t=System.nanoTime();
                var results=search.ask(id,id,fields[0],mode).evidence();
                var paths=results.stream().map(Source::path).distinct().limit(3).toList();
                times.add((System.nanoTime()-t)/1e6);
                for(Source c:results){
                    assertTrue(Evidence.matches(c,original.get(c.path())));
                    citations++;
                }
                if(fields[1].equals("-")) { if(paths.isEmpty())abstain++;continue; }
                n++;
                int rank=paths.indexOf(fields[1])+1;
                if(rank>0){hits++;rr+=1.0/rank;dcg+=discount(rank);}
            }
            Collections.sort(times);
            assertEquals(positives,n);
            System.out.println("Verified excerpts "+corpus+" "+mode+" "+citations);
            report+=String.format(Locale.ROOT,"| %s | %.3f | %.3f | %.3f | %.3f | %d | %.2f | %.2f |%n",mode,hits/(3.0*n),hits/(double)n,rr/n,dcg/n,abstain,times.get((times.size()-1)/2),times.get((int)Math.ceil(times.size()*.95)-1));
        }
        Files.writeString(Path.of("target/"+corpus+"-metrics.md"),report);
    }
}