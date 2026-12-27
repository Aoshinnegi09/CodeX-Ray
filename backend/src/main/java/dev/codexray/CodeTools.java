package dev.codexray;

import java.util.*;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Component
public class CodeTools {
    final Api api;
    final Evidence evidence;
    final JdbcTemplate db;
    CodeTools(Api api,Evidence evidence,JdbcTemplate db){this.api=api;this.evidence=evidence;this.db=db;}
    UUID workspace(){return UUID.fromString(SecurityContextHolder.getContext().getAuthentication().getName());}
    record Excerpt(String repository,String revision,String path,int first,int last,String text){}
    record FileEntry(String path,String commit,String blob){}
    @Tool(name="get_file_excerpt",description="Read up to 80 lines from an indexed file at an exact revision. Lines start at one.")
    public Excerpt excerpt(String repository,String revision,String path,int first,int last){
        if(first<1||last<first||last-first>=80)throw new ResponseStatusException(BAD_REQUEST);
        var file=evidence.file(workspace(),UUID.fromString(repository),revision,path);
        String[] lines=file.body().split("\\R",-1);
        if(last>lines.length)throw new ResponseStatusException(BAD_REQUEST);
        String result=String.join("\n",Arrays.copyOfRange(lines,first-1,last));
        if(result.length()>8000)throw new ResponseStatusException(PAYLOAD_TOO_LARGE);
        return new Excerpt(repository,revision,path,first,last,result);
    }
    @Tool(name="get_repository_structure",description="List up to 100 indexed files after a path. Start with an empty path.")
    public List<FileEntry> files(String repository,String after){
        if(after==null||after.length()>512)throw new ResponseStatusException(BAD_REQUEST);
        return db.query("""
            select f.path,r.revision,f.blob_id from indexed_files f join repos r on r.id=f.repo
            where r.workspace=? and r.id=? and f.path>? order by f.path limit 100
            """,(rs,n)->new FileEntry(rs.getString(1),rs.getString(2),rs.getString(3)),workspace(),UUID.fromString(repository),after);
    }
    @Tool(name="get_symbol_definition",description="Find the first exact qualified signature and read its first source lines")
    public Excerpt definition(String repository,String signature){
        var report=api.analyze(repository,signature);
        var site=report.definitions().stream().filter(s->s.symbol().equals(signature)).findFirst()
            .orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        return excerpt(repository,report.commit(),site.path(),site.first(),Math.min(site.last(),site.first()+39));
    }
    @Tool(name="get_dependency_graph",description="Get incoming and outgoing inferred call edges for a scoped declaration")
    public List<Impact.Link> graph(String repository,String target){
        var report=api.analyze(repository,target);
        var links=new ArrayList<>(report.callers());
        links.addAll(report.callees());
        return links.stream().distinct().limit(50).toList();
    }
    @Tool(name="retrieve_evidence",description="Search and validate all cited ranges against the indexed commit")
    public Search.Answer verified(String repository,String query){
        var answer=api.lookup(repository,query);
        evidence.verify(workspace(),answer);
        return answer;
    }
}