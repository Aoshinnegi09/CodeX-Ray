package dev.codexray;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.javaparser.*;
import com.github.javaparser.ast.body.*;
import com.github.javaparser.ast.expr.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;

final class Declarations {
    private static final ObjectMapper JSON=new ObjectMapper();
    record Call(String receiver,String method,int arity,int line,List<String> arguments){}
    static String infer(Expression x,Map<String,String> types){
        return switch(x){
            case IntegerLiteralExpr i -> "int";
            case LongLiteralExpr l -> "long";
            case StringLiteralExpr s -> "String";
            case BooleanLiteralExpr b -> "boolean";
            case CastExpr c -> c.getTypeAsString();
            case ObjectCreationExpr o -> o.getTypeAsString();
            default -> types.getOrDefault(x.toString(),"?");
        };
    }
    record Fact(String path,String owner,String symbol,String kind,int first,int last,int arity,
                List<String> annotations,List<String> dependencies,List<Call> calls,List<String> parents){}
    static List<Fact> parse(String path,String body){
        if(!path.endsWith(".java"))return List.of();
        var parsed=new JavaParser(new ParserConfiguration().setLanguageLevel(ParserConfiguration.LanguageLevel.JAVA_21)).parse(body);
        if(!parsed.isSuccessful())return List.of();
        var unit=parsed.getResult().orElseThrow();
        List<Fact> facts=new ArrayList<>();
        for(TypeDeclaration<?> type:unit.findAll(TypeDeclaration.class)){
            String owner=type.getFullyQualifiedName().orElse(type.getNameAsString());
            Map<String,String> fields=new TreeMap<>();
            for(var field:type.getFields())for(var v:field.getVariables()) fields.put(v.getNameAsString(),v.getTypeAsString());
            var parents=new ArrayList<String>();
            if(type instanceof ClassOrInterfaceDeclaration c){
                c.getExtendedTypes().forEach(t->parents.add(t.getNameAsString()));
                c.getImplementedTypes().forEach(t->parents.add(t.getNameAsString()));
            }
            var annotations=type.getAnnotations().stream().map(Object::toString).toList();
            var deps=new TreeSet<>(fields.values());
            for(var ctor:type.getConstructors())ctor.getParameters().forEach(p->deps.add(p.getTypeAsString()));
            facts.add(new Fact(path,owner,owner,type.getClass().getSimpleName(),type.getBegin().orElseThrow().line,
                type.getEnd().orElseThrow().line,-1,annotations,List.copyOf(deps),List.of(),parents));
            for(var member:type.getMembers()){
                if(!(member instanceof CallableDeclaration<?> m))continue;
                var types=new HashMap<>(fields);
                m.getParameters().forEach(p->types.put(p.getNameAsString(),p.getTypeAsString()));
                m.findAll(VariableDeclarator.class).forEach(v->types.put(v.getNameAsString(),v.getTypeAsString()));
                var calls=new ArrayList<Call>();
                for(var expr:m.findAll(MethodCallExpr.class)){
                    String scope=expr.getScope().map(Object::toString).orElse("this");
                    String receiver=expr.getScope().orElse(null) instanceof ObjectCreationExpr o?o.getTypeAsString():scope.equals("this")?owner:types.getOrDefault(scope.replaceFirst("^this\\.",""),"?");
                    calls.add(new Call(receiver,expr.getNameAsString(),expr.getArguments().size(),expr.getBegin().orElseThrow().line,expr.getArguments().stream().map(x->infer(x,types)).toList()));
                }
                var tags=new ArrayList<>(annotations);
                m.getAnnotations().forEach(a->tags.add(a.toString()));
                facts.add(new Fact(path,owner,owner+"."+m.getSignature(),m.getClass().getSimpleName(),
                    m.getBegin().orElseThrow().line,m.getEnd().orElseThrow().line,m.getParameters().size(),tags,List.of(),calls,List.of()));
            }
        }
        return facts;
    }

    static void replace(JdbcTemplate db,UUID id,String path,List<Fact> facts){
        db.update("delete from declarations where repo=? and path=?",id,path);
        db.batchUpdate("insert into declarations values(?,?,?,?,?,?)",facts,100,(ps,f)->{
            ps.setObject(1,id);ps.setString(2,path);ps.setString(3,f.symbol);
            ps.setInt(4,f.first);ps.setInt(5,f.last);
            try{ps.setString(6,JSON.writeValueAsString(f));}
            catch(Exception ex){throw new java.sql.SQLException("Invalid declaration");}
        });
    }
    static List<Fact> load(JdbcTemplate db,UUID repo){
        return db.query("select detail from declarations where repo=? order by path,first_line",(rs,n)->{
            try{return JSON.readValue(rs.getString(1),Fact.class);}
            catch(Exception ex){throw new java.sql.SQLException("Invalid declaration");}
        },repo);
    }
}