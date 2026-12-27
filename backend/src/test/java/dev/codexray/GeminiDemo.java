package dev.codexray;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.*;
import org.eclipse.jgit.lib.*;
import org.eclipse.jgit.revwalk.RevWalk;
import org.eclipse.jgit.storage.file.FileRepositoryBuilder;
import org.eclipse.jgit.treewalk.TreeWalk;

/** Manual fixture check only. Never discovered by the ordinary Maven test suite. */
public final class GeminiDemo {
    static final String PATH = "src/OrderService.java";
    static final String DIGEST = "cbac1405176e14683a99634dcdf9fb8d086e655f650af32d18a017ffb2bc2bc2";
    static final String QUESTION = "What happens if the number of items is zero or negative?";

    public static void main(String[] args) {
        try {
            run(args);
        } catch (Exception failure) {
            // A provider error body may contain credentials. Never echo it.
            System.err.println("Demo stopped. Check the last completed stage, model access and quota.");
            System.exit(1);
        }
    }

    static void run(String[] args) throws Exception {
        String revision;
        String file;
        try (var git = new FileRepositoryBuilder().setGitDir(new java.io.File(".cache/fixture/.git"))
                .setMustExist(true).build(); var walk = new RevWalk(git)) {
            var commit = walk.parseCommit(git.resolve("refs/heads/main"));
            revision = commit.name();
            try (var tree = TreeWalk.forPath(git,PATH,commit.getTree())) {
                if (tree == null || !FileMode.REGULAR_FILE.equals(tree.getFileMode(0))) throw new IllegalStateException();
                file = new String(git.open(tree.getObjectId(0),Constants.OBJ_BLOB).getBytes(4096),
                    StandardCharsets.UTF_8).replace("\r\n","\n");
            }
        }
        if (!Access.hash(file).equals(DIGEST)) throw new IllegalStateException();
        var methods = Source.parse(PATH,file);
        Source guard = methods.stream().filter(c -> c.symbol().endsWith(".validateQuantity(int)")).findFirst().orElseThrow();
        Source other = methods.stream().filter(c -> c.symbol().endsWith(".loadOrder(long)")).findFirst().orElseThrow();
        if (!Evidence.matches(guard,file) || !Evidence.matches(other,file)) throw new IllegalStateException();
        System.out.println("Fixture and line ranges verified at "+revision);
        if (args.length == 0) return;
        if (!Arrays.equals(args,new String[]{"--confirmed-free-demo"})) throw new IllegalArgumentException();
        String chat = System.getenv("RAY_CHAT_MODEL"), embedding = System.getenv("RAY_EMBEDDING_MODEL");
        if (!"gemini-3.1-flash-lite".equals(chat) || !"gemini-embedding-001".equals(embedding))
            throw new IllegalArgumentException();
        var provider = new Vectors("gemini",System.getenv("GEMINI_API_KEY"),revision,chat,embedding,null);
        provider.remaining.set(4);
        provider.authorize(revision);
        float[] query = provider.embed(QUESTION);
        System.out.println("Query embedding validated at 256 dimensions.");
        double relevant = cosine(query,provider.embed(guard.body()));
        double unrelated = cosine(query,provider.embed(other.body()));
        System.out.printf(Locale.ROOT,"Cosine scores: validation %.4f, lookup %.4f%n",relevant,unrelated);
        if (!(relevant > unrelated)) throw new IllegalStateException();
        var answer = new Search.Answer(UUID.randomUUID(),revision,"",List.of(guard),List.of(),"");
        String reply = new Grounding(provider,new ObjectMapper()).explain(QUESTION,answer);
        String explanation=reply.lines().findFirst().orElse("");
        if (!reply.startsWith("Model interpretation") || !reply.contains(PATH+" L"+guard.first())
            || !explanation.toLowerCase(Locale.ROOT).matches(".*(exception|throw|reject|positive).*"))
            throw new IllegalStateException();
        if(!reply.contains(System.getenv("GEMINI_API_KEY")) && !Vectors.sensitive.matcher(reply).find()){
            System.out.println("Verified explanation: "+explanation);
            System.out.println("Verified quote: "+reply.lines().reduce((a,b)->b).orElse(""));
        }
        System.out.println("PASS: semantic top match and quote check at "+PATH+" L"+guard.first()+"-"+guard.last());
    }

    static double cosine(float[] a,float[] b) {
        double norm = Math.sqrt(Search.dot(a,a)*Search.dot(b,b));
        if (!(norm>0)) throw new IllegalArgumentException();
        return Search.dot(a,b)/norm;
    }
}
