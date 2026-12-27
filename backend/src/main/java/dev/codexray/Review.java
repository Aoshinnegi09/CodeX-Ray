package dev.codexray;

import java.util.*;
import java.security.Principal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;
import com.fasterxml.jackson.databind.ObjectMapper;

@RestController
@RequestMapping("/api/v1/repos/{id}")
class Review {
    final JdbcTemplate db;
    final Search search;
    final ObjectMapper json;
    final Grounding grounding;
    final ToolRun tools;
    Review(JdbcTemplate db,Search search,ObjectMapper json,Grounding grounding,ToolRun tools){this.tools=tools;this.grounding=grounding;this.db=db;this.search=search;this.json=json;}

    record Question(String query) {}
    record Report(String intent,Search.Answer sources,List<String> suggestions) {}
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ADMIN','MEMBER')")
    @PostMapping("/ask")
    public Report ask(Principal principal,@PathVariable UUID id,@RequestHeader("Authorization") String auth,@RequestBody Question input) throws Exception {
        long start=System.nanoTime();
        var result=tools.retrieve(UUID.fromString(principal.getName()),id,input.query,auth);
        Report report=generate(input.query,result);
        store(id,input.query,report,null,start);
        return report;
    }

    public Report generate(String query,Search.Answer result){
        Report report=route(query,result);
        String interpretation=grounding.explain(query,result);
        if(!interpretation.isEmpty())report.suggestions.add(0,interpretation);
        return report;
    }
    @Transactional
    public void store(UUID id,String query,Report report,UUID thread,long start) throws Exception {
        db.update("insert into messages(id,repo,question,response,thread_id) values(?,?,?,?,?)",
            UUID.randomUUID(),id,query,json.writeValueAsString(report),thread);
        db.update("insert into run_events(id,repo,intent,tool,elapsed_ms) values(?,?,?,?,?)",
            UUID.randomUUID(),id,report.intent,"retrieve_evidence",(System.nanoTime()-start)/1000000);
    }

    static Report route(String query, Search.Answer answer){
        String q=query.toLowerCase(Locale.ROOT);
        var actions=new ArrayList<String>();
        String intent="EXPLAIN";
        if(q.contains("architecture")||q.contains("onboard")){
            intent="ARCHITECTURE";
            for(Source c:answer.evidence()) actions.add(c.kind()+" · "+c.symbol()+" · "+c.path());
        }else if(q.contains("impact") || q.contains("break") || q.contains("depend")){
            intent="IMPACT";
            for(String edge:answer.inferred()) actions.add("Check caller and callee contracts for "+edge);
        }else if(q.contains("test")){
            intent="TEST";
            for(Source c:answer.evidence()){
                var proposal=proposal(c);
                if(proposal.isPresent()){actions.add(proposal.get());break;}
            }
            if(actions.isEmpty()) actions.add("No supported integer validation guard found. Inspect the signature before proposing a test.");
        }else if(q.contains("exception") || q.contains("error")){
            intent="DEBUG";
            for(Source c:answer.evidence())if(c.body().contains("throw "))
                actions.add("Compare the stack trace with the throw site in "+c.path()+" lines "+c.first()+"–"+c.last());
        }
        if(answer.evidence().isEmpty()) actions.clear();
        return new Report(intent,answer,actions);
    }

    static Optional<String> proposal(Source c){
        if(!c.kind().equals("MethodDeclaration") || !c.symbol().matches("[\\w.]+\\(int\\)"))return Optional.empty();
        var parsed=new com.github.javaparser.JavaParser().parseMethodDeclaration(c.body());
        if(!parsed.isSuccessful())return Optional.empty();
        var m=parsed.getResult().orElseThrow();
        if(m.isPrivate() || m.isStatic() || m.getBody().isEmpty() || m.getBody().get().isEmpty())return Optional.empty();
        var first=m.getBody().get().getStatement(0);
        if(!first.isIfStmt())return Optional.empty();
        var guard=first.asIfStmt();
        if(!guard.getCondition().toString().equals(m.getParameter(0).getNameAsString()+" <= 0")
            || !guard.getThenStmt().toString().startsWith("throw new IllegalArgumentException("))return Optional.empty();
        String owner=c.symbol().substring(0,c.symbol().lastIndexOf('.'));
        return Optional.of("""
            // Proposed JUnit 5 fragment, unexecuted. Place in the same package.
            @org.junit.jupiter.api.Test void rejectsZero() {
                var subject = org.mockito.Mockito.mock(%s.class, org.mockito.Mockito.CALLS_REAL_METHODS);
                org.junit.jupiter.api.Assertions.assertThrows(IllegalArgumentException.class, () -> subject.%s(0));
            }
            """.formatted(owner,m.getNameAsString()));
    }

    @GetMapping("/history")
    List<Map<String,Object>> history(Principal principal,@PathVariable UUID id){
        return db.queryForList("select question,response,created from messages join repos on messages.repo=repos.id where repo=? and workspace=? and thread_id is null order by created desc limit 10",id,UUID.fromString(principal.getName()));
    }

    @GetMapping("/compare/{other}")
    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Map<String,Object> compare(Principal p,@PathVariable UUID id,@PathVariable UUID other){
        var before=snapshot(p,id);
        var after=snapshot(p,other);
        var changes=new TreeMap<String,String>();
        before.forEach((key,value)->{
            if(!after.containsKey(key))changes.put(key,"removed");
            else if(!value.equals(after.get(key)))changes.put(key,"modified");
        });
        after.keySet().stream().filter(key->!before.containsKey(key)).forEach(key->changes.put(key,"added"));
        return Map.of("from",id,"to",other,"changes",changes);
    }
    Map<String,List<String>> snapshot(Principal p,UUID id){
        if(db.queryForList("select id from repos where workspace=? and id=? and revision is not null",UUID.class,UUID.fromString(p.getName()),id).isEmpty())
            throw new ResponseStatusException(NOT_FOUND);
        Map<String,List<String>> result=new HashMap<>();
        db.query("select path,symbol,digest from chunks where repo=? order by first_line",rs->{
            result.computeIfAbsent(rs.getString(1)+"#"+rs.getString(2),k->new ArrayList<>()).add(rs.getString(3));
        },id);
        return result;
    }
}