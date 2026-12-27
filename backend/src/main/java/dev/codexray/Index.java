package dev.codexray;

import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import org.eclipse.jgit.lib.*;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

@Service
class Index {
    final JdbcTemplate db;
    final TransactionTemplate tx;
    final Path root;
    final boolean postgres;
    final Vectors vectors;
    Graph graph;
    final Environment env;

    Index(JdbcTemplate db, TransactionTemplate tx, @Value("${ray.root}") String root, Environment env, Vectors vectors) {
        this.env=env;
        this.vectors=vectors;
        this.db=db;
        this.tx=tx;
        this.root=Path.of(root);
        postgres=env.matchesProfiles("postgres");
        if(!postgres && vectors.model!=null) throw new IllegalStateException("Cloud embeddings require postgres");
        db.update("update repos set state='PENDING' where state='SCANNING'");
    }

    @org.springframework.beans.factory.annotation.Autowired
    void attach(Graph graph){ this.graph=graph; }

    static boolean allowed(String path) {
        String p="/"+path.toLowerCase(Locale.ROOT);
        return p.matches("/[a-z0-9_./ -]+\\.(java|tsx?|jsx?|md|sql|xml|json|ya?ml)")
            && !p.contains("/.") && !p.matches(".*/(target|build|dist|generated|node_modules|vendor)/.*")
            && !p.matches(".*(credential|secret|password|application[-.]|package-lock|private.key|token\\.json).*");
    }

    @Scheduled(fixedDelay=750)
    void next() {
        db.query("select id,source from repos where state='PENDING' limit 1",
            (rs,n)->Map.entry(rs.getObject(1,UUID.class),rs.getString(2))).forEach(job-> {
            UUID id=job.getKey();
            if (db.update("update repos set state='SCANNING',progress=0 where id=? and state='PENDING'",id)==0) return;
            try { scan(id,job.getValue()); }
            catch (Exception | StackOverflowError e) {
                db.update("update repos set state='FAILED' where id=? and state='SCANNING'",id);
            }
        });
    }

    record FileData(String oid,String body){}
    final class Batch {
        final UUID id;
        final long deadline;
        final List<Source> chunks=new ArrayList<>();
        final Map<String,FileData> files=new LinkedHashMap<>();
        final Set<String> analyzed=new HashSet<>();
        final Map<String,List<Declarations.Fact>> facts=new HashMap<>();
        final Map<String,String> previous=new HashMap<>();
        int count;
        long total;
        Batch(UUID id,long deadline){
            this.id=id;
            this.deadline=deadline;
            db.query("select path,blob_id,analyzed from indexed_files where repo=?",rs->{if(rs.getBoolean(3))analyzed.add(rs.getString(1));previous.put(rs.getString(1),rs.getString(2));},id);
        }
        void approve(String rev){vectors.authorize(rev);}
        boolean accept(String path,String oid,long size){
            if(++count>2000 || System.nanoTime()>deadline || chunks.size()>4000)throw new IllegalStateException();
            if(count%5==0 && db.update("update repos set progress=? where id=? and state='SCANNING'",count,id)==0)
                throw new IllegalStateException();
            if(!allowed(path)||path.length()>512||size<0||size>131072)return false;
            if((total+=size)>4194304)throw new IllegalStateException();
            if(!oid.equals(previous.get(path))||!analyzed.contains(path))return true;
            String body=db.queryForObject("select content from indexed_files where repo=? and path=?",String.class,id,path);
            files.put(path,new FileData(oid,body));
            chunks.addAll(db.query("select * from chunks where repo=? and path=?",(rs,n)->new Source(path,rs.getInt("first_line"),
                rs.getInt("last_line"),rs.getString("symbol"),rs.getString("kind"),rs.getString("body"),rs.getString("calls")),id,path));
            return false;
        }
        void add(String path,String oid,String body){
            if(body.contains("\0")||Vectors.sensitive.matcher(body).find())return;
            files.put(path,new FileData(oid,body));
            chunks.addAll(Source.parse(path,body));
            facts.put(path,Declarations.parse(path,body));
        }
    }

    void scan(UUID id,String branch) throws Exception {
        long deadline=System.nanoTime()+TimeUnit.SECONDS.toNanos(45);
        var batch=new Batch(id,deadline);
        List<Source> chunks=batch.chunks;
        String revision;
        UUID workspace=db.queryForObject("select workspace from repos where id=?",UUID.class,id);
        if(branch.contains("@")){
            var address=branch.split("@",2);
            String credential=Github.credential(address[0],workspace,env.getProperty("ray.private-repo",""),
                env.getProperty("ray.private-workspace",""),env.getProperty("RAY_GITHUB_TOKEN",""),vectors.model!=null);
            revision=new Github(address[0],credential).read(address[1],batch);
        }else{
        String allow=env.getProperty("ray.local-workspace","");
        if(!allow.isBlank()&&!workspace.toString().equals(allow))throw new IllegalStateException();
        Path git=root.toRealPath().resolve(".git");
        if (!Files.isDirectory(git,LinkOption.NOFOLLOW_LINKS)) throw new IllegalArgumentException();
        try (Repository repo=new org.eclipse.jgit.storage.file.FileRepositoryBuilder().setGitDir(git.toFile()).setMustExist(true).build();
             RevWalk walk=new RevWalk(repo); TreeWalk tree=new TreeWalk(repo)) {
            var commit=walk.parseCommit(repo.resolve("refs/heads/"+branch));
            revision=commit.name();
            vectors.authorize(revision);
            tree.addTree(commit.getTree());
            tree.setRecursive(true);
            while(tree.next()){
                if(!FileMode.REGULAR_FILE.equals(tree.getFileMode(0)))continue;
                String path=tree.getPathString(),oid=tree.getObjectId(0).name();
                var loader=repo.open(tree.getObjectId(0),Constants.OBJ_BLOB);
                if(batch.accept(path,oid,loader.getSize()))
                    batch.add(path,oid,new String(loader.getBytes(131072),java.nio.charset.StandardCharsets.UTF_8));
            }
        }
        }
        if(chunks.size()>4000 || System.nanoTime()>deadline)throw new IllegalStateException();
        String previous=db.queryForObject("select model_id from repos where id=?",String.class,id);
        boolean reset=!Objects.equals(previous,vectors.version);
        var pending=new HashMap<String,String>();
        if(postgres) {
            Set<String> existing=reset?Set.of():new HashSet<>(db.queryForList("select id from chunks where repo=?",String.class,id));
            for(Source c:chunks) {
                if(existing.contains(c.id(id))) continue;
                if(System.nanoTime()>deadline || !db.queryForObject("select state from repos where id=?",String.class,id).equals("SCANNING")) throw new IllegalStateException();
                pending.computeIfAbsent(c.digest(),d->Arrays.toString(vectors.embed(c.body())));
            }
        }
        tx.executeWithoutResult(status->{
            var current=db.queryForList("select revision from repos where id=? and state='SCANNING' for update",String.class,id);
            if(current.isEmpty())return;
            Versions.capture(db,id,current.getFirst(),revision);
            if (db.update("update repos set revision=?,model_id=?,state='COMPLETED',progress=? where id=? and state='SCANNING'",
                    revision,vectors.version,chunks.size(),id)==0) return;
            for(var entry:batch.previous.entrySet()){
                var file=batch.files.get(entry.getKey());
                if(file==null)db.update("delete from declarations where repo=? and path=?",id,entry.getKey());
                if(file==null || !file.oid.equals(entry.getValue()))
                    db.update("delete from indexed_files where repo=? and path=?",id,entry.getKey());
            }
            batch.files.forEach((path,file)->{
                if(!file.oid.equals(batch.previous.get(path)))
                    db.update("insert into indexed_files(repo,path,blob_id,content,analyzed) values(?,?,?,?,true)",id,path,file.oid,file.body);
                if(batch.facts.containsKey(path)){
                    Declarations.replace(db,id,path,batch.facts.get(path));
                    db.update("update indexed_files set analyzed=true where repo=? and path=?",id,path);
                }
            });
            if(graph!=null) graph.enqueue(id,revision);
            if(reset) db.update("delete from chunks where repo=?",id);
            Set<String> old=new HashSet<>(db.queryForList("select id from chunks where repo=?",String.class,id));
            for (Source c:chunks) {
                String key=c.id(id);
                if (old.remove(key)) continue;
                db.update("insert into chunks(id,repo,path,first_line,last_line,symbol,kind,body,calls,digest) values(?,?,?,?,?,?,?,?,?,?)",
                    key,id,c.path(),c.first(),c.last(),c.symbol(),c.kind(),c.body(),c.calls(),c.digest());
                if(postgres) db.update("update chunks set embedding=cast(? as vector) where id=?",pending.get(c.digest()),key);
            }
            for (String key:old) db.update("delete from chunks where repo=? and id=?",id,key);
        });
    }
}