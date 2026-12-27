package dev.codexray;

import com.fasterxml.jackson.databind.*;
import java.net.URI;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import org.eclipse.jgit.lib.*;

final class Github {
    static boolean allowed(String slug){
        return slug!=null && slug.matches("[a-zA-Z0-9][a-zA-Z0-9-]{0,38}/[a-zA-Z0-9_][a-zA-Z0-9_.-]{0,98}")
            && !slug.contains("..") && !slug.endsWith(".git");
    }

    private final String base;
    private final String credential;
    static String credential(String slug,UUID workspace,String allowRepo,String allowWorkspace,String token,boolean cloud){
        if(allowRepo.isBlank()||!allowRepo.equalsIgnoreCase(slug))return "";
        if(!workspace.toString().equals(allowWorkspace)||token.isBlank()||cloud)
            throw new IllegalStateException("Private import requires an approved offline workspace");
        return token;
    }
    private final HttpClient http=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(4))
        .followRedirects(HttpClient.Redirect.NEVER).build();
    private final ObjectMapper mapper=new ObjectMapper();
    Github(String slug,String credential){
        this.credential=credential;
        if(!allowed(slug))throw new IllegalArgumentException();
        base="https://api.github.com/repos/"+slug;
    }
    private JsonNode get(String path,int cap) throws Exception {
        var req=HttpRequest.newBuilder(URI.create(base+path)).timeout(Duration.ofSeconds(8))
            .header("Accept","application/vnd.github+json").GET();
        if(!credential.isEmpty())req.header("Authorization","Bearer "+credential);
        var response=http.send(req.build(),HttpResponse.BodyHandlers.ofInputStream());
        try(var in=response.body()){
            if(response.statusCode()!=200)throw new IllegalStateException();
            byte[] data=in.readNBytes(cap+1);
            if(data.length>cap)throw new IllegalArgumentException();
            return mapper.readTree(data);
        }
    }
    static String hash(JsonNode node){
        String value=node.path("sha").asText();
        if(!ObjectId.isId(value))throw new IllegalArgumentException();
        return value;
    }

    String read(String branch,Index.Batch batch) throws Exception{
        if(!branch.matches("[a-zA-Z0-9_-]{1,80}"))throw new IllegalArgumentException();
        String rev=hash(get("/git/ref/heads/"+branch,32768).path("object"));
        batch.approve(rev);
        String tree=hash(get("/git/commits/"+rev,131072).path("tree"));
        var result=get("/git/trees/"+tree+"?recursive=1",1000000);
        if(result.path("truncated").asBoolean(true)||!result.path("tree").isArray())throw new IllegalArgumentException();
        int downloads=0;
        try(var formatter=new ObjectInserter.Formatter()){
            for(var file:result.path("tree")){
                if(!file.path("mode").asText().equals("100644"))continue;
                String path=file.path("path").asText();
                String oid=hash(file);
                if(!batch.accept(path,oid,file.path("size").asLong(Long.MAX_VALUE)))continue;
                if(++downloads>35)throw new IllegalStateException();
                byte[] data=Base64.getMimeDecoder().decode(get("/git/blobs/"+oid,200000).path("content").asText());
                if(data.length!=file.path("size").asLong() || !formatter.idFor(Constants.OBJ_BLOB,data).name().equals(oid))
                    throw new IllegalStateException();
                batch.add(path,oid,new String(data,StandardCharsets.UTF_8));
            }
        }
        return rev;
    }
}