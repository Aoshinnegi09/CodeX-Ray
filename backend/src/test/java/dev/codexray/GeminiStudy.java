package dev.codexray;

import java.util.*;
import java.nio.file.*;
import org.eclipse.jgit.api.Git;
import org.eclipse.jgit.treewalk.TreeWalk;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;

/** Opt-in only. No provider config or imported code is loaded into the server. */
public class GeminiStudy {
    static final String REV="cf09325ee5c798570f611737faadb0227502e79e";
    static final String[] paths={"src/OrderService.java","src/OrderController.java","test/OrderServiceTest.java"};
    static final String[] methods={".validateQuantity(int)",".submitOrder(Order)",".rejectsZero()"};
    static final String[] questions={"Where is quantity rejected","Which endpoint calls createOrder","Which test rejects zero"};
    static long ms(long start){return (System.nanoTime()-start)/1000000;}
    public static void main(String[] args){
        try{run(Arrays.equals(args,new String[]{"--confirmed-free-demo"}));}
        catch(Throwable failure){
            System.out.println("STUDY stopped "+failure.getClass().getSimpleName());
            for(var frame:failure.getStackTrace())if(frame.getClassName().startsWith("dev.codexray."))System.out.println("STUDY "+frame);
            System.exit(1);
        }
    }
    static void run(boolean live) throws Exception {
        var docs=new ArrayList<Source>();
        var labels=Files.readAllLines(Path.of("evaluation/datasets/orders.tsv"));
        try(var git=Git.open(Path.of(".cache/fixture").toFile())){
            var rev=git.log().setMaxCount(1).call().iterator().next();
            if(!rev.name().equals(REV))throw new IllegalArgumentException();
            for(int i=0;i<3;i++){
                if(!labels.contains(questions[i]+"\t"+paths[i].split("/")[1]))throw new IllegalArgumentException();
                try(var tree=TreeWalk.forPath(git.getRepository(),paths[i],rev.getTree())){
                    var body=new String(git.getRepository().open(tree.getObjectId(0)).getBytes(8192),
                        java.nio.charset.StandardCharsets.UTF_8).replace("\r\n","\n");
                    String suffix=methods[i];
                    var doc=Source.parse(paths[i],body).stream().filter(d->d.symbol().endsWith(suffix)).findFirst().orElseThrow();
                    if(!Evidence.matches(doc,body))throw new IllegalArgumentException();
                    docs.add(doc);
                }
            }
        }
        System.out.println("STUDY fixture verified");
        var model=live?new Vectors("gemini",System.getenv("GEMINI_API_KEY"),REV,"gemini-3.1-flash-lite","gemini-embedding-001",null):new Vectors(false,"");
        model.remaining.set(11);
        model.authorize(REV);
        long start=System.nanoTime();
        var vectors=docs.stream().map(d->model.embed(d.body())).toList();
        System.out.println("STUDY indexing_ms="+ms(start));
        var client=new JourneyTest();
        var grounding=new Grounding(model,client.json);
        int[] top=new int[3];
        for(int i=0;i<3;i++){
            start=System.nanoTime();
            String q=questions[i];
            var v=model.embed(q);
            double[][] scores=new double[3][3];
            for(int j=0;j<3;j++){
                String text=docs.get(j).body();
                var overlap=new HashSet<>(Search.words(q));
                overlap.retainAll(Search.words(text));
                scores[0][j]=overlap.size();
                scores[1][j]=Search.dot(Search.vector(q),Search.vector(text));
                scores[2][j]=GeminiDemo.cosine(v,vectors.get(j));
            }
            for(int k=0;k<3;k++){
                int best=0;
                for(int j=1;j<3;j++)if(scores[k][j]>scores[k][best])best=j;
                if(k==2)top[i]=best;
                System.out.printf(Locale.ROOT,"STUDY q%d mode%d best%d scores %.3f %.3f %.3f%n",i,k,best,scores[k][0],scores[k][1],scores[k][2]);
            }
            System.out.println("STUDY retrieval_ms="+ms(start));
        }

        try(var app=(ServletWebServerApplicationContext)SpringApplication.run(Ray.class,"--server.port=0","--ray.provider=offline",
            "--spring.datasource.url=jdbc:h2:mem:study;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE","--ray.root=.cache/fixture","--logging.level.root=OFF")){
            client.port=app.getWebServer().getPort();
            String token=client.user("study");
            UUID id=UUID.fromString(client.json.readTree(client.request("POST","repos",token,"",200)).asText());
            client.ready(token);
            String ws=client.json.readTree(client.request("GET","workspaces",token,"",200)).get(0).get("id").asText();
            if(!live){
                var tool=app.getBean(ToolRun.class);
                System.out.println("STUDY server "+tool.invoke(id,"get_method_callers","target","validateQuantity","Bearer "+token).length());
                return;
            }
            var agent=new Agent(app.getBean(ToolRun.class),model,app.getBean(Inspection.class));
            var result=agent.run(()->ws,id,"Bearer "+token,new Agent.Request(Agent.Workflow.IMPACT,"validateQuantity"));
            for(var step:result.trace())System.out.println("STUDY "+step.tool()+" ms="+step.millis()+" size="+step.result().size());
        }
        for(int i=0;i<3;i++){
            start=System.nanoTime();
            var doc=docs.get(top[i]);
            var answer=new Search.Answer(UUID.randomUUID(),REV,"",List.of(doc),List.of(),"");
            String reply=grounding.explain(questions[i],answer);
            if(!reply.startsWith("Model interpretation")||reply.contains(System.getenv("GEMINI_API_KEY"))||Vectors.sensitive.matcher(reply).find())
                throw new IllegalStateException();
            System.out.println("STUDY answer_ms="+ms(start)+" "+reply.replace("\n"," | "));
        }
    }
}