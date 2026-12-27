package dev.codexray;

import java.util.*;
import static dev.codexray.Declarations.*;

final class Impact {
    record Site(String path,String symbol,int first,int last,List<String> annotations,List<String> dependencies){}
    record Link(Site caller,Site callee,int line,int depth,String basis){}
    record Report(UUID repo,String commit,String target,String risk,List<String> reasons,List<Site> definitions,
                  List<Link> callers,List<Link> callees,List<String> tests,int unresolved,boolean truncated){}
    static Site site(Fact fact){
        return new Site(fact.path(),fact.symbol(),fact.first(),fact.last(),fact.annotations(),fact.dependencies());
    }
    static String name(Fact f){
        String base=f.symbol().split("\\(",2)[0];
        return base.substring(base.lastIndexOf('.')+1);
    }
    static boolean matches(Fact f,String target){
        return target.equals(f.path())||target.equals(f.owner())||target.equals(f.symbol())||
            target.equals(name(f))||f.owner().endsWith("."+target);
    }
    static Report analyze(UUID repo,String commit,String target,List<Fact> facts){
        var roots=facts.stream().filter(f->matches(f,target)).toList();
        Map<String,List<Fact>> byName=new HashMap<>();
        for(var f:facts)if(f.kind().equals("MethodDeclaration"))
            byName.computeIfAbsent(name(f)+"/"+f.arity(),k->new ArrayList<>()).add(f);
        var types=new HashMap<String,List<Fact>>();
        for(var f:facts)if(f.arity()<0)types.computeIfAbsent(name(f),k->new ArrayList<>()).add(f);
        var inbound=new HashMap<Fact,List<Link>>();
        var outgoing=new ArrayList<Link>();
        var sites=new HashMap<Site,Fact>();
        var selected=new HashSet<>(roots);
        int unresolved=0;
        for(var a:facts){
            sites.put(site(a),a);
            for(Call call:a.calls()){
                var candidates=byName.getOrDefault(call.method()+"/"+call.arity(),List.of());
                if(candidates.size()>100){unresolved++;continue;}
                var receivers=new LinkedHashSet<String>();
                receivers.add(call.receiver());
                for(int hop=0;hop<4 && receivers.size()<100;hop++){
                    var expanded=new HashSet<String>();
                    for(String receiver:receivers){
                        var owners=types.getOrDefault(receiver.substring(receiver.lastIndexOf('.')+1),List.of());
                        if(owners.size()==1 && owners.getFirst().parents()!=null)expanded.addAll(owners.getFirst().parents());
                    }
                    if(!receivers.addAll(expanded))break;
                }
                var typed=candidates.stream().filter(b->receivers.stream().anyMatch(r->b.owner().equals(r)||
                    b.owner().endsWith("."+r))).toList();
                boolean exact=call.arguments()!=null&&!call.arguments().contains("?");
                if(exact){
                    var signature="("+String.join(",",call.arguments())+")";
                    typed=typed.stream().filter(b->b.symbol().replace(" ","").endsWith(signature)).toList();
                }
                var direct=typed.stream().filter(b->b.owner().equals(call.receiver())||b.owner().endsWith("."+call.receiver())).toList();
                if(!direct.isEmpty())typed=direct;
                if(typed.size()!=1){unresolved++;continue;}
                var b=typed.getFirst();
                var edge=new Link(site(a),site(b),call.line(),1,(direct.isEmpty()?"inherited":"declared")+" receiver, "+(exact?"argument types":"name and arity"));
                inbound.computeIfAbsent(b,k->new ArrayList<>()).add(edge);
                if(selected.contains(a))outgoing.add(edge);
            }
        }
        var seen=new HashSet<Fact>(roots);
        var frontier=roots;
        var links=new ArrayList<Link>();
        var tests=new TreeSet<String>();
        boolean truncated=outgoing.size()>40||roots.size()>40;
        for(int depth=1;depth<=4&&!frontier.isEmpty();depth++){
            var next=new ArrayList<Fact>();
            for(var f:frontier)for(var link:inbound.getOrDefault(f,List.of())){
                if(links.size()>=60){truncated=true;break;}
                links.add(new Link(link.caller,link.callee,link.line,depth,link.basis));
                var parent=sites.get(link.caller);
                if(parent.annotations().stream().anyMatch(a->a.startsWith("@Test"))||parent.path().endsWith("Test.java"))
                    tests.add(parent.symbol());
                if(seen.add(parent))next.add(parent);
            }
            frontier=next;
        }
        if(!frontier.isEmpty())truncated=true;
        boolean endpoint=seen.stream().anyMatch(f->f.annotations().stream().anyMatch(t->t.contains("Mapping")));
        var reasons=new ArrayList<String>();
        reasons.add(links.size()+" inbound call sites within four hops");
        if(endpoint)reasons.add("Spring mapping on target or caller");
        if(tests.isEmpty())reasons.add("No related tests resolved");
        if(roots.isEmpty())reasons.add("No matching declaration");
        String risk=roots.isEmpty()?"UNKNOWN":endpoint||links.size()>=5?"HIGH":
            links.size()>=2||tests.isEmpty()?"MEDIUM":"LOW";
        return new Report(repo,commit,target,risk,reasons,roots.stream().limit(40).map(Impact::site).toList(),
            links,outgoing.stream().limit(40).toList(),List.copyOf(tests),unresolved,truncated);
    }
}