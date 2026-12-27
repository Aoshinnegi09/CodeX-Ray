package dev.codexray;

import java.security.Principal;
import java.util.*;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.ToolCallbackProvider;
import org.springframework.ai.tool.method.MethodToolCallbackProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/repos")
public class Api {
    final JdbcTemplate db;
    final Search search;
    final Graph graph;
    Api(JdbcTemplate db, Search search,Graph graph){this.graph=graph;this.db=db;this.search=search;}
    UUID owner(Principal p){return UUID.fromString(p.getName());}

    @GetMapping List<Map<String,Object>> list(Principal p){
        return db.queryForList("select id,source,state,revision,progress,(select count(*) from previous_snapshots v where v.repo=repos.id) as comparisons from repos where workspace=? order by source",owner(p));
    }
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping UUID create(Principal p,@RequestParam(defaultValue="main") String branch,@RequestParam(defaultValue="") String github){
        if(!branch.matches("[a-zA-Z0-9_-]{1,80}")) throw new ResponseStatusException(BAD_REQUEST);
        if(!github.isEmpty()){
            if(!Github.allowed(github))throw new ResponseStatusException(BAD_REQUEST);
            branch=github+"@"+branch;
        }
        UUID id=UUID.randomUUID();
        try {db.update("insert into repos(id,workspace,source,state) values(?,?,?,'PENDING')",id,owner(p),branch);}
        catch(org.springframework.dao.DuplicateKeyException e){throw new ResponseStatusException(CONFLICT);}
        return id;
    }
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ADMIN','MEMBER')")
    @PostMapping("/{id}/refresh") void refresh(Principal p,@PathVariable UUID id){
        check(db.update("update repos set state='PENDING' where id=? and workspace=? and state in ('COMPLETED','FAILED','CANCELLED')",id,owner(p)));
    }
    @org.springframework.security.access.prepost.PreAuthorize("hasAnyAuthority('ADMIN','MEMBER')")
    @PostMapping("/{id}/cancel") void cancel(Principal p,@PathVariable UUID id){
        check(db.update("update repos set state='CANCELLED' where id=? and workspace=? and state in ('PENDING','SCANNING')",id,owner(p)));
    }
    @org.springframework.transaction.annotation.Transactional
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('ADMIN')")
    @DeleteMapping("/{id}") public void delete(Principal p,@PathVariable UUID id){
        check(db.update("delete from repos where id=? and workspace=?",id,owner(p)));
        graph.enqueue(id,null);
    }
    void check(int rows){if(rows!=1)throw new ResponseStatusException(NOT_FOUND);}

    @GetMapping("/{id}/search") Search.Answer find(Principal p,@PathVariable UUID id,@RequestParam String q,
        @RequestParam(defaultValue="GRAPH") Search.Mode mode){
        return search.ask(owner(p),id,q,mode);
    }
    @GetMapping("/{id}/impact")
    @org.springframework.transaction.annotation.Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Impact.Report impact(Principal p,@PathVariable UUID id,@RequestParam String target){
        if(target==null||target.isBlank()||target.length()>512)throw new ResponseStatusException(BAD_REQUEST);
        String rev=db.queryForList("select revision from repos where workspace=? and id=? and revision is not null",
            String.class,owner(p),id).stream().findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        return Impact.analyze(id,rev,target,Declarations.load(db,id));
    }

    @GetMapping("/{id}/changes")
    @org.springframework.transaction.annotation.Transactional(readOnly=true,isolation=org.springframework.transaction.annotation.Isolation.REPEATABLE_READ)
    public Versions.Diff changes(Principal p,@PathVariable UUID id){
        return Versions.changes(db,owner(p),id).orElseThrow(()->new ResponseStatusException(NOT_FOUND));
    }

    private Principal actor(){return SecurityContextHolder.getContext().getAuthentication();}
    @Tool(name="analyze_change_impact",description="Find static callers and tests by exact symbol, class, method or path")
    public Impact.Report analyze(String repository,String target){
        return impact(actor(),UUID.fromString(repository),target);
    }
    @Tool(name="get_commit_diff",description="Compare the two most recently indexed revisions in the current workspace")
    public List<Versions.Change> diff(String repository){
        return changes(actor(),UUID.fromString(repository)).changes().stream().limit(80).toList();
    }
    @Tool(name="search_symbols",description="List definitions for one exact method, type or path")
    public List<Impact.Site> definitions(String repository,String target){
        return analyze(repository,target).definitions();
    }
    @Tool(name="get_method_callers",description="List direct and indirect callers within four hops")
    public List<Impact.Link> callers(String repository,String target){
        return analyze(repository,target).callers();
    }
    @Tool(name="get_method_callees",description="List outgoing calls with source locations")
    public List<Impact.Link> callees(String repository,String target){
        return analyze(repository,target).callees();
    }
    @Tool(name="get_related_tests",description="Find statically related tests for an exact repository symbol")
    public List<String> tests(String repository,String target){
        return analyze(repository,target).tests();
    }

    @Bean static ToolCallbackProvider tools(Api api,CodeTools extra){
        return MethodToolCallbackProvider.builder().toolObjects(api,extra).build();
    }
    @Tool(name="search_code",description="Search a repository UUID in your workspace for cited source excerpts")
    public Search.Answer lookup(String repository,String query){
        return search.ask(owner(SecurityContextHolder.getContext().getAuthentication()),UUID.fromString(repository),query,Search.Mode.GRAPH);
    }
}