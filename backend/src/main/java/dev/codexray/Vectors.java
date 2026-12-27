package dev.codexray;

import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;
import org.springframework.ai.openai.*;
import org.springframework.ai.openai.api.OpenAiApi;
import org.springframework.ai.document.MetadataMode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.env.Environment;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.retry.support.RetryTemplate;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@Component
class Vectors {
    final OpenAiEmbeddingModel model;
    final OpenAiChatModel chat;
    final String version;
    final String approved;
    final AtomicInteger remaining=new AtomicInteger(24);
    static final Pattern sensitive=Pattern.compile("(?i)(BEGIN .*PRIVATE KEY|AIza[\\w-]{30,}|gh[pousr]_\\w{20,}|sk-[\\w-]{20,}|(?:password|secret|api[_-]?key|access[_-]?token)\\s*[:=]|Bearer\\s+\\S{8,})");

    @Autowired Vectors(Environment env){
        this(env.getProperty("ray.provider",env.getProperty("ray.cloud",Boolean.class,false)?"openai":"offline"),
            env.getProperty("ray.provider","offline").equals("gemini")?env.getProperty("GEMINI_API_KEY",""):env.getProperty("OPENAI_API_KEY",""),
            env.getProperty("ray.approved-commit",""),env.getProperty("ray.chat-model",""),
            env.getProperty("ray.embedding-model",""),null);
    }
    Vectors(boolean enabled,String key){this(enabled?"openai":"offline",key,"","","",null);}

    Vectors(String provider,String key,String commit,String chatName,String embedding,String testUrl) {
        approved=commit;
        if(provider.equals("offline")){model=null;chat=null;version="test-hash-v1:256";return;}
        boolean google=provider.equals("gemini");
        if(!google&&!provider.equals("openai") || key.isBlank() || !commit.matches("[a-f0-9]{40}")
            || !chatName.matches("[a-z0-9.-]{2,64}") || !embedding.matches("[a-z0-9.-]{2,64}"))
            throw new IllegalStateException("Check provider, credentials, approved commit and verified model names");
        version=provider+":"+embedding+":256";
        var http=new SimpleClientHttpRequestFactory();
        http.setConnectTimeout(4000);
        http.setReadTimeout(15000);
        var builder=OpenAiApi.builder().apiKey(key).restClientBuilder(RestClient.builder().requestFactory(http));
        if(google)builder.baseUrl("https://generativelanguage.googleapis.com")
            .completionsPath("/v1beta/openai/chat/completions").embeddingsPath("/v1beta/openai/embeddings");
        if(testUrl!=null){
            if(!testUrl.matches("http://127\\.0\\.0\\.1:[0-9]+"))throw new IllegalArgumentException();
            builder.baseUrl(testUrl);
        }
        var api=builder.build();
        var once=RetryTemplate.builder().maxAttempts(1).build();
        model=new OpenAiEmbeddingModel(api,MetadataMode.NONE,
            OpenAiEmbeddingOptions.builder().model(embedding).dimensions(256).build(),once);
        var format=new org.springframework.ai.openai.api.ResponseFormat();
        format.setType(org.springframework.ai.openai.api.ResponseFormat.Type.JSON_OBJECT);
        var options=OpenAiChatOptions.builder().model(chatName).responseFormat(format).maxTokens(384);
        if(google && chatName.equals("gemini-3.1-flash-lite")) options.reasoningEffort("minimal");
        chat=OpenAiChatModel.builder().openAiApi(api).retryTemplate(once)
            .defaultOptions(options.build()).build();
    }

    void authorize(String revision){
        if(model!=null&&!approved.equals(revision)) throw new ResponseStatusException(FORBIDDEN,"Unapproved snapshot");
    }
    void reserve(String input){
        if(sensitive.matcher(input).find()) throw new ResponseStatusException(BAD_REQUEST,"Sensitive input");
        if(remaining.getAndDecrement()<=0) throw new ResponseStatusException(TOO_MANY_REQUESTS);
    }
    synchronized float[] embed(String input) {
        if(model==null) return Search.vector(input);
        reserve(input);
        float[] v;
        try { v=model.embed(input); }
        catch(RuntimeException e){throw new ResponseStatusException(SERVICE_UNAVAILABLE,"Embedding unavailable");}
        if(v.length!=256) throw new IllegalStateException("Unexpected embedding dimension");
        for(float x:v) if(!Float.isFinite(x)) throw new IllegalStateException("Invalid vector");
        return v;
    }
}
