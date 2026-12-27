package dev.codexray;

import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
class Search {
    final JdbcTemplate db;
    final Index index;
    Search(JdbcTemplate db,Index index){ this.db=db; this.index=index; }
    enum Mode { KEYWORD, VECTOR, HYBRID, GRAPH }
    record Answer(UUID repository,String commit,String answer,List<Source> evidence,List<String> inferred,String uncertainty) {}

    static Set<String> words(String text) {
        return Arrays.stream((text+" "+text.replaceAll("([a-z])([A-Z])","$1 $2")).toLowerCase(Locale.ROOT)
            .split("[^a-z0-9_]+")).filter(w->w.length()>1 && !Set.of("where","does","what","the","is","how","for","in","this","and").contains(w))
            .collect(Collectors.toSet());
    }
    static float[] vector(String text) {
        float[] v=new float[256];
        var tokens=words(text);
        for(String t:tokens) v[Math.floorMod(t.hashCode(),256)]++;
        double norm=0;
        for(float x:v) norm+=x*x;
        if(norm>0) for(int i=0;i<v.length;i++) v[i]/=(float)Math.sqrt(norm);
        return v;
    }
    static double dot(float[] a,float[] b) {
        double score=0;
        for(int i=0;i<a.length;i++) score+=a[i]*b[i];
        return score;
    }
    static <T> void fuse(Map<T,Double> scores,List<T> ranked) {
        for(int i=0;i<Math.min(40,ranked.size());i++) scores.merge(ranked.get(i),1.0/(61+i),Double::sum);
    }
    static String name(Source c) {
        String signature=c.symbol().split("\\(",2)[0];
        return signature.substring(signature.lastIndexOf('.')+1);
    }
    static boolean calls(Source a,Source b) {
        return b.kind().equals("MethodDeclaration") && Arrays.asList(a.calls().split(",")).contains(name(b));
    }
    static List<Source> rank(Map<Source,Double> scores) {
        return scores.keySet().stream().filter(c->scores.get(c)>0)
            .sorted(Comparator.<Source>comparingDouble(scores::get).reversed().thenComparing(Source::path)
                .thenComparingInt(Source::first)).limit(40).toList();
    }

    @Transactional(readOnly=true,isolation=Isolation.REPEATABLE_READ)
    public Answer ask(UUID workspace,UUID repo,String query,Mode mode) {
        if(query==null || query.isBlank() || query.length()>500) throw new ResponseStatusException(BAD_REQUEST);
        String revision=db.queryForList("select revision from repos where workspace=? and id=? and revision is not null",
            String.class,workspace,repo).stream().findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        if(mode!=Mode.KEYWORD && !index.vectors.version.equals(db.queryForObject("select model_id from repos where id=?",String.class,repo)))
            throw new ResponseStatusException(CONFLICT,"Refresh required");
        var byId=new LinkedHashMap<String,Source>();
        db.query("select id,path,first_line,last_line,symbol,kind,body,calls from chunks where repo=? order by path,first_line,id",rs->{
            byId.put(rs.getString("id"),new Source(rs.getString("path"),rs.getInt("first_line"),rs.getInt("last_line"),
                rs.getString("symbol"),rs.getString("kind"),rs.getString("body"),rs.getString("calls")));
        },repo);
        var terms=words(query);
        var identifiers=Arrays.asList(query.toLowerCase(Locale.ROOT).split("[^a-z0-9_]+"));
        var v=vector(query);
        Map<Source,Double> lexical=new LinkedHashMap<>(), semantic=new LinkedHashMap<>(), exact=new LinkedHashMap<>(), scores=new LinkedHashMap<>();
        for(Source c:byId.values()){
            var ts=words(c.body()+" "+c.path()+" "+c.symbol());
            ts.retainAll(terms);
            lexical.put(c,(double)ts.size());
            if(identifiers.contains(name(c).toLowerCase(Locale.ROOT)) || query.contains(c.path())) exact.put(c,1d);
            if(!index.postgres && mode!=Mode.KEYWORD) semantic.put(c,dot(v,vector(c.body())));
        }
        if(mode!=Mode.VECTOR) {
            fuse(scores,rank(lexical));
            fuse(scores,rank(exact));
            if(index.postgres) fuse(scores,db.query("select id from chunks where repo=? and to_tsvector('simple',body) @@ plainto_tsquery('simple',?) order by ts_rank(to_tsvector('simple',body),plainto_tsquery('simple',?)) desc limit 40",
                (rs,n)->byId.get(rs.getString(1)),repo,query,query));
        }
        if(mode!=Mode.KEYWORD) {
            if(index.postgres) {
                index.vectors.authorize(revision);
                String vec=Arrays.toString(index.vectors.embed(query));
                fuse(scores,db.query("with scoped as materialized (select id,embedding from chunks where repo=?) select id from scoped where embedding <=> cast(? as vector)<1 order by embedding <=> cast(? as vector) limit 40",
                    (rs,n)->byId.get(rs.getString(1)),repo,vec,vec));
            } else fuse(scores,rank(semantic));
        }
        var edges=new LinkedHashMap<String,List<Source>>();
        String graphSource="disabled";
        if(mode==Mode.GRAPH) {
            graphSource="local";
            var frontier=rank(scores).stream().limit(2).toList();
            if(index.graph!=null && !frontier.isEmpty()){
                var adjacent=index.graph.neighbors(repo,revision,frontier.getFirst().symbol());
                if(adjacent.isPresent()){
                    var neighbors=adjacent.get().stream().map(byId::get).filter(Objects::nonNull).toList();
                    graphSource=neighbors.isEmpty()?"local (Neo4j returned no matches)":"Neo4j + local";
                    fuse(scores,neighbors);
                } else if(index.graph.driver!=null) graphSource="local (Neo4j unavailable)";
            }
            Set<Source> seen=new HashSet<>(frontier);
            for(int hop=0;hop<2;hop++){
                List<Source> next=new ArrayList<>();
                for(Source a:frontier) for(Source b:byId.values()) {
                    if(edges.size()>=16 || a.equals(b)) continue;
                    if(calls(a,b) || calls(b,a)) {
                        var from=calls(a,b)?a:b;
                        var to=from==a?b:a;
                        edges.put(from.symbol()+" → "+to.symbol(),List.of(from,to));
                        if(seen.add(b)) next.add(b);
                    }
                }
                // Expansion supplies context without allowing a repeated neighbor to displace the seed.
                for(int i=0;i<next.size();i++) scores.putIfAbsent(next.get(i),0.5/(61+i));
                frontier=next;
            }
        }
        Set<String> hashes=new HashSet<>();
        List<Source> evidence=new ArrayList<>();
        int budget=8000;
        for(Source c:rank(scores)) {
            if(evidence.size()==6) break;
            if(c.body().length()>budget || !hashes.add(c.digest())) continue;
            evidence.add(c);
            budget-=c.body().length();
        }
        boolean missing=Arrays.stream(query.split("\\W+")).anyMatch(t->t.matches("[A-Za-z]+[a-z][A-Z]\\w*") &&
            evidence.stream().noneMatch(c->(c.body()+c.path()).contains(t)));
        if(missing || index.vectors.model==null && lexical.values().stream().noneMatch(x->x>0)) evidence.clear();
        var paths=edges.entrySet().stream().filter(e->evidence.containsAll(e.getValue())).map(Map.Entry::getKey).toList();
        return new Answer(repo,revision,evidence.isEmpty()?"Insufficient evidence":
            "Top source match: "+evidence.getFirst().symbol(),evidence,paths,
            "Evidence only · "+index.vectors.version+". Graph: "+graphSource+". Calls are inferred by name. Runtime behavior is unknown.");
    }
}