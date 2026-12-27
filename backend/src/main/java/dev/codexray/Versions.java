package dev.codexray;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

final class Versions {
    private static final ObjectMapper JSON=new ObjectMapper();
    record Entry(String path,String symbol,String digest,int line,String kind){}
    record Change(String path,String symbol,String status,Integer beforeLine,Integer afterLine,String kind){}
    record Diff(UUID repo,String from,String to,List<Change> changes){}
    static Map<String,Entry> manifest(JdbcTemplate db,UUID repo) {
        Map<String,Entry> entries=new TreeMap<>();
        db.query("select path,blob_id from indexed_files where repo=?",rs->{
            String path=rs.getString(1);
            entries.put(path,new Entry(path,"",rs.getString(2),1,"File"));
        },repo);
        db.query("select path,symbol,digest,first_line,kind from chunks where repo=? order by first_line,id",rs->{
            String path=rs.getString(1),symbol=rs.getString(2);
            Entry next=new Entry(path,symbol,rs.getString(3),rs.getInt(4),rs.getString(5));
            entries.merge(path+"#"+symbol,next,(a,b)->new Entry(path,symbol,Access.hash(a.digest+b.digest),a.line,a.kind));
        },repo);
        return entries;
    }
    static void capture(JdbcTemplate db,UUID repo,String old,String updated){
        if(old==null||old.equals(updated))return;
        try{
            String manifest=JSON.writeValueAsString(manifest(db,repo));
            db.update("delete from previous_snapshots where repo=?",repo);
            db.update("insert into previous_snapshots values(?,?,?)",repo,old,manifest);
        }catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException(e);}
    }
    static Optional<Diff> changes(JdbcTemplate db,UUID workspace,UUID repo){
        var rows=db.queryForList("""
            select p.manifest,p.revision as previous_rev,r.revision as current_rev from previous_snapshots p
            join repos r on p.repo=r.id where r.workspace=? and r.id=?
            """,workspace,repo);
        if(rows.isEmpty())return Optional.empty();
        var row=rows.getFirst();
        try {
            Map<String,Entry> before=JSON.readValue((String)row.get("manifest"),new TypeReference<>(){});
            return Optional.of(compare(repo,(String)row.get("previous_rev"),(String)row.get("current_rev"),before,manifest(db,repo)));
        }catch(com.fasterxml.jackson.core.JsonProcessingException e){throw new IllegalStateException(e);}
    }
    static Diff compare(UUID repo,String from,String to,Map<String,Entry> before,Map<String,Entry> after){
            var keys=new TreeSet<>(before.keySet());
            keys.addAll(after.keySet());
            List<Change> changes=new ArrayList<>();
            for(String key:keys){
                var a=before.get(key);
                var b=after.get(key);
                if(a!=null&&b!=null&&a.digest.equals(b.digest))continue;
                var c=a==null?b:a;
                changes.add(new Change(c.path,c.symbol,a==null?"added":b==null?"removed":"modified",
                    a==null?null:a.line,b==null?null:b.line,c.kind));
            }
        return new Diff(repo,from,to,changes);
    }
}