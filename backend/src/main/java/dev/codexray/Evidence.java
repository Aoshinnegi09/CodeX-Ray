package dev.codexray;

import java.security.Principal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/repos/{id}")
class Evidence {
    final JdbcTemplate db;
    Evidence(JdbcTemplate db){this.db=db;}
    record FileView(String path,String revision,String body){}
    @GetMapping("/source")
    FileView source(Principal p,@PathVariable UUID id,@RequestParam String commit,@RequestParam String path){
        return file(UUID.fromString(p.getName()),id,commit,path);
    }
    FileView file(UUID workspace,UUID repo,String revision,String path){
        if(!Index.allowed(path))throw new ResponseStatusException(BAD_REQUEST);
        return db.query("""
            select content from indexed_files f join repos r on r.id=f.repo
            where r.workspace=? and r.id=? and r.revision=? and f.path=?
            """,(rs,n)->new FileView(path,revision,rs.getString(1)),workspace,repo,revision,path)
            .stream().findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND));
    }
    static boolean matches(Source hit,String text){
        String[] lines=text.split("\\R",-1);
        return hit.first()>=1 && hit.last()>=hit.first() && hit.last()<=lines.length &&
            String.join("\n",Arrays.copyOfRange(lines,hit.first()-1,hit.last())).equals(hit.body());
    }
    void verify(UUID workspace,Search.Answer answer){
        Map<String,FileView> files=new HashMap<>();
        for(Source hit:answer.evidence()){
            FileView view=files.computeIfAbsent(hit.path(),path->file(workspace,answer.repository(),answer.commit(),path));
            if(!matches(hit,view.body()))throw new ResponseStatusException(CONFLICT,"Stale citation");
        }
    }
}