package dev.codexray;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.modelcontextprotocol.client.McpClient;
import io.modelcontextprotocol.client.transport.HttpClientStreamableHttpTransport;
import io.modelcontextprotocol.spec.McpSchema;
import java.util.*;
import java.util.concurrent.Semaphore;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Service
class ToolRun {
    final ServletWebServerApplicationContext server;
    final ObjectMapper json;
    final JdbcTemplate db;
    final Evidence evidence;
    final Semaphore slots=new Semaphore(2);
    ToolRun(ServletWebServerApplicationContext server,ObjectMapper json,JdbcTemplate db,Evidence evidence){
        this.server=server;this.json=json;this.db=db;this.evidence=evidence;
    }

    Search.Answer retrieve(UUID workspace,UUID repo,String query,String auth){
        if(query==null||query.isBlank()||query.length()>500||Vectors.sensitive.matcher(query).find())
            throw new ResponseStatusException(BAD_REQUEST);
        if(db.queryForList("select id from repos where id=? and workspace=? and revision is not null",UUID.class,repo,workspace).isEmpty())
            throw new ResponseStatusException(NOT_FOUND);
        try{
            var answer=json.readValue(invoke(repo,"retrieve_evidence","query",query,auth),Search.Answer.class);
            if(!repo.equals(answer.repository()))throw new IllegalStateException();
            evidence.verify(workspace,answer);
            return answer;
        }catch(Exception ex){throw new ResponseStatusException(BAD_GATEWAY,"MCP evidence unavailable");}
    }

    String invoke(UUID repo,String tool,String argument,String value,String auth){
        if(!slots.tryAcquire())throw new ResponseStatusException(TOO_MANY_REQUESTS);
        try {
            String local="http://127.0.0.1:"+server.getWebServer().getPort();
            var transport=HttpClientStreamableHttpTransport.builder(local).endpoint("/mcp").openConnectionOnStartup(false)
                .requestBuilder(java.net.http.HttpRequest.newBuilder().header("Authorization",auth)).build();
            try(var client=McpClient.sync(transport).requestTimeout(java.time.Duration.ofSeconds(18)).build()){
                client.initialize();
                if(client.listTools().tools().stream().noneMatch(t->t.name().equals(tool)))throw new IllegalStateException();
                var result=client.callTool(new McpSchema.CallToolRequest(tool,Map.of("repository",repo.toString(),argument,value)));
                if(Boolean.TRUE.equals(result.isError()) || !(result.content().getFirst() instanceof McpSchema.TextContent data))
                    throw new IllegalStateException();
                return data.text();
            }
        }catch(Exception ex){throw new ResponseStatusException(BAD_GATEWAY,"MCP evidence unavailable");}
        finally{slots.release();}
    }
}