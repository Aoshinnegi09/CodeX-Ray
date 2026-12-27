package dev.codexray;

import java.security.Principal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/repos/{repo}")
@Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
class Inspection {
    final JdbcTemplate db;
    Inspection(JdbcTemplate db){this.db=db;}

    record Control(String path,String symbol,int line,String annotation){}
    record Inventory(String commit,List<Control> controls,boolean truncated){}
    record Affected(String symbol,String risk,int incoming,List<String> tests){}
    record Summary(String from,String to,List<Versions.Change> changes,List<Affected> affected,List<String> checklist,boolean truncated){}

    static List<Control> controls(List<Declarations.Fact> facts){
        var findings=new ArrayList<Control>();
        for(var f:facts)for(String annotation:f.annotations()){
            String name=annotation.split("\\(",2)[0];
            if(Set.of("@PreAuthorize","@PostAuthorize","@RolesAllowed","@Secured","@Validated","@DenyAll",
                      "@EnableMethodSecurity","@EnableWebSecurity","@PermitAll").contains(name))
                findings.add(new Control(f.path(),f.symbol(),f.first(),name));
            if(findings.size()>100)return findings;
        }
        return findings;
    }

    @GetMapping("/controls")
    public Inventory inventory(Principal p,@PathVariable UUID repo){
        var rev=db.queryForList("select revision from repos where id=? and workspace=? and revision is not null",
            String.class,repo,UUID.fromString(p.getName())).stream().findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        var findings=controls(Declarations.load(db,repo));
        return new Inventory(rev,findings.stream().limit(100).toList(),findings.size()>100);
    }

    @GetMapping("/review")
    public Summary review(Principal p,@PathVariable UUID repo){
        var diff=Versions.changes(db,UUID.fromString(p.getName()),repo).orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        return summarize(repo,diff);
    }
    @GetMapping("/review/{base}")
    public Summary branches(Principal p,@PathVariable UUID repo,@PathVariable UUID base){
        UUID workspace=UUID.fromString(p.getName());
        java.util.function.Function<UUID,String> revision=id->db.queryForList(
            "select revision from repos where workspace=? and id=? and revision is not null",String.class,workspace,id)
            .stream().findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        return summarize(repo,Versions.compare(repo,revision.apply(base),revision.apply(repo),
            Versions.manifest(db,base),Versions.manifest(db,repo)));
    }
    private Summary summarize(UUID repo,Versions.Diff diff){
        var facts=Declarations.load(db,repo);
        var affected=new ArrayList<Affected>();
        var checklist=new LinkedHashSet<String>();
        boolean truncated=diff.changes().size()>100;
        for(var change:diff.changes()){
            if(change.path().endsWith("Test.java"))checklist.add("Run changed tests and review assertion changes.");
            if(change.status().equals("removed"))checklist.add("Check consumers of deleted symbols against the previous revision.");
            if(!change.kind().equals("MethodDeclaration")||change.afterLine()==null)continue;
            if(affected.size()>=8){truncated=true;break;}
            var impact=Impact.analyze(repo,diff.to(),change.symbol(),facts);
            affected.add(new Affected(change.symbol(),impact.risk(),impact.callers().size(),impact.tests()));
            if(impact.risk().equals("HIGH"))checklist.add("Verify public request and response contracts.");
            if(impact.tests().isEmpty())checklist.add("Add focused tests for "+change.symbol());
            for(var test:impact.tests())if(checklist.size()<25)checklist.add("Run "+test);
        }
        return new Summary(diff.from(),diff.to(),diff.changes().stream().limit(100).toList(),affected,List.copyOf(checklist),truncated);
    }
}