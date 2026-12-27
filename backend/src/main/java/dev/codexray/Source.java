package dev.codexray;

import com.github.javaparser.*;
import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.expr.MethodCallExpr;
import java.util.*;
import java.util.stream.Collectors;

record Source(String path, int first, int last, String symbol, String kind, String body, String calls) {
    String digest() { return Access.hash(body); }
    String id(UUID repo) { return Access.hash(repo+"|"+path+"|"+first+"|"+symbol+"|"+digest()); }

    static List<Source> parse(String path, String text) {
        List<Source> result = new ArrayList<>();
        String[] lines = text.split("\\R",-1);
        if (Arrays.stream(lines).anyMatch(s -> s.length()>2000)) return result;
        if (path.endsWith(".java")) {
            var parser = new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21));
            var parsed = parser.parse(text);
            if (parsed.isSuccessful()) {
                var unit = parsed.getResult().orElseThrow();
                String pkg = unit.getPackageDeclaration().map(p -> p.getNameAsString()+".").orElse("");
                for (TypeDeclaration<?> type : unit.findAll(TypeDeclaration.class)) {
                    String owner = type.getFullyQualifiedName().orElse(pkg+type.getNameAsString());
                    int start = type.getBegin().orElseThrow().line;
                    int end = type.getEnd().orElseThrow().line;
                    for (var member : type.getMembers()) {
                        if (!(member instanceof CallableDeclaration<?> method)) continue;
                        int from = method.getBegin().orElseThrow().line;
                        int to = method.getEnd().orElseThrow().line;
                        String calls = method.findAll(MethodCallExpr.class).stream().map(MethodCallExpr::getNameAsString)
                            .distinct().sorted().collect(Collectors.joining(","));
                        add(result,path,lines,from,to,owner+"."+method.getSignature(),method.getClass().getSimpleName(),calls);
                        end = Math.min(end,Math.max(start,from-1));
                    }
                    add(result,path,lines,start,end,owner,type.getClass().getSimpleName(),"");
                }
                if (!result.isEmpty()) return result;
            }
        }
        int start=1;
        for (int i=1;i<lines.length;i++) {
            if (lines[i].matches("^#{1,6} .*")) {
                add(result,path,lines,start,i,path,"Text","");
                start=i+1;
            }
        }
        add(result,path,lines,start,lines.length,path,"Text","");
        return result;
    }

    private static void add(List<Source> chunks,String path,String[] lines,int start,int end,String symbol,String kind,String calls) {
        while (start<=end) {
            int last=start, size=lines[start-1].length();
            while (last<end && last-start<59 && size+lines[last].length()+1<=4000) size+=lines[last++].length()+1;
            String body=String.join("\n",Arrays.copyOfRange(lines,start-1,last));
            if (!body.isBlank()) chunks.add(new Source(path,start,last,symbol,kind,body,calls));
            if (last==end) break;
            start=Math.max(start+1,last-2);
        }
    }
}
