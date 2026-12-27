package dev.codexray;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletResponse;
import java.util.concurrent.atomic.AtomicBoolean;
import java.security.Principal;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import org.springframework.security.access.prepost.PreAuthorize;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/repos/{repo}/threads")
class Conversation {
    final JdbcTemplate db;
    final Review review;
    final ToolRun tools;
    final ObjectMapper json;
    final Map<RunKey,AtomicBoolean> runs=new ConcurrentHashMap<>();
    final Semaphore slots=new Semaphore(2);
    record RunKey(UUID workspace,UUID repo,UUID thread){}
    record Title(String title){}
    Conversation(JdbcTemplate db,Review review,ObjectMapper json,ToolRun tools){this.tools=tools;this.db=db;this.review=review;this.json=json;}


    @GetMapping List<Map<String,Object>> list(Principal p,@PathVariable UUID repo){
        return db.queryForList("""
            select c.id,c.title,c.created from conversations c join repos r on c.repo=r.id
            where c.repo=? and r.workspace=? order by c.created desc limit 30
            """,repo,UUID.fromString(p.getName()));
    }

    @PostMapping @PreAuthorize("hasAnyAuthority('ADMIN','MEMBER')")
    public UUID create(Principal p,@PathVariable UUID repo,@RequestBody Title input){
        if(input.title==null||input.title.isBlank()||input.title.length()>96||Vectors.sensitive.matcher(input.title).find())
            throw new ResponseStatusException(BAD_REQUEST);
        UUID id=UUID.randomUUID();
        if(db.update("insert into conversations(id,repo,title) select ?,id,? from repos where id=? and workspace=?",
            id,input.title.strip(),repo,UUID.fromString(p.getName()))==0)throw new ResponseStatusException(NOT_FOUND);
        return id;
    }
    RunKey check(Principal p,UUID repo,UUID thread){
        UUID workspace=UUID.fromString(p.getName());
        if(db.queryForList("select c.id from conversations c join repos r on c.repo=r.id where c.id=? and c.repo=? and r.workspace=?",
            UUID.class,thread,repo,workspace).isEmpty())throw new ResponseStatusException(NOT_FOUND);
        return new RunKey(workspace,repo,thread);
    }

    @GetMapping("/{thread}") List<Map<String,Object>> history(Principal p,@PathVariable UUID repo,@PathVariable UUID thread){
        check(p,repo,thread);
        return db.queryForList("select question,response,created from messages where thread_id=? and repo=? order by created desc limit 12",thread,repo);
    }
    @DeleteMapping("/{thread}") @PreAuthorize("hasAnyAuthority('ADMIN','MEMBER')")
    public void delete(Principal p,@PathVariable UUID repo,@PathVariable UUID thread){
        cancel(p,repo,thread);
        db.update("delete from conversations where id=? and repo=?",thread,repo);
    }
    @PostMapping("/{thread}/cancel") @PreAuthorize("hasAnyAuthority('ADMIN','MEMBER')")
    public void cancel(Principal p,@PathVariable UUID repo,@PathVariable UUID thread){
        var key=check(p,repo,thread);
        var run=runs.get(key);
        if(run!=null)run.set(true);
    }

    String context(RunKey key,String question) throws Exception{
        if(!question.toLowerCase(Locale.ROOT).matches(".*\\b(it|that|this|its|those)\\b.*"))return question;
        var previous=db.queryForList("select response from messages where thread_id=? and repo=? order by created desc limit 1",
            String.class,key.thread,key.repo);
        if(previous.isEmpty())return question;
        var answer=json.readValue(previous.getFirst(),Review.Report.class).sources();
        if(answer.evidence().isEmpty() || !db.queryForList("select id from repos where id=? and workspace=? and revision=?",
            UUID.class,key.repo,key.workspace,answer.commit()).contains(key.repo))return question;
        String enriched=question+" "+Search.name(answer.evidence().getFirst());
        return enriched.length()<=500?enriched:question;
    }

    @PostMapping(value="/{thread}/stream",produces="text/event-stream")
    @PreAuthorize("hasAnyAuthority('ADMIN','MEMBER')")
    public void stream(HttpServletResponse response,Principal p,@PathVariable UUID repo,@PathVariable UUID thread,
            @RequestHeader("Authorization") String auth,@RequestBody Review.Question input){
        RunKey key=check(p,repo,thread);
        String q=input.query();
        if(q==null||q.isBlank()||q.length()>500||Vectors.sensitive.matcher(q).find())
            throw new ResponseStatusException(BAD_REQUEST);
        if(!slots.tryAcquire())throw new ResponseStatusException(TOO_MANY_REQUESTS);
        var cancelled=new AtomicBoolean();
        try{
            if(runs.putIfAbsent(key,cancelled)!=null)throw new ResponseStatusException(CONFLICT);
            // One request owns the output stream until the last event has been flushed.
            response.setContentType("text/event-stream;charset=UTF-8");
            response.setHeader("Cache-Control","no-store");
            response.setHeader("X-Accel-Buffering","no");
            long start=System.nanoTime();
            try{
                send(response,"progress","Searching the indexed revision");
                String query=context(key,q);
                var evidence=tools.retrieve(key.workspace,repo,query,auth);
                if(cancelled.get())return;
                send(response,"sources",json.writeValueAsString(evidence));
                var report=review.generate(query,evidence);
                if(cancelled.get())return;
                check(p,repo,thread);
                review.store(repo,q,report,thread,start);
                send(response,"report",json.writeValueAsString(report));
            }catch(Exception failure){
                try{send(response,"failure","Could not verify this request.");}catch(java.io.IOException disconnected){}
            }
        }finally{
            runs.remove(key,cancelled);
            slots.release();
        }
    }

    static void send(HttpServletResponse response,String name,String data) throws java.io.IOException{
        var out=response.getOutputStream();
        out.write(("event:"+name+"\ndata:"+data+"\n\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
        out.flush();
    }
}