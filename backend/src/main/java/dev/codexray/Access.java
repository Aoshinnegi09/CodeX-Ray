package dev.codexray;

import jakarta.servlet.*;
import jakarta.servlet.http.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.transaction.annotation.Transactional;
import static org.springframework.http.HttpStatus.*;

@Configuration
@org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity
@RestController
@RequestMapping("/api/v1")
class Access {
    final Limits limits=new Limits();
    final JdbcTemplate db;
    final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(11);
    Access(JdbcTemplate db) { this.db = db; }

    static String hash(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    @Bean SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.csrf(c -> c.disable()).sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a.dispatcherTypeMatchers(DispatcherType.ERROR).permitAll().requestMatchers("/api/v1/register","/api/v1/login","/actuator/health/**").permitAll()
                .anyRequest().authenticated())
            .addFilterBefore(new OncePerRequestFilter() {
                @Override protected boolean shouldNotFilterAsyncDispatch(){return false;}
                protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                        throws ServletException, IOException {
                    String auth = request.getHeader("Authorization");
                    if (auth != null && auth.startsWith("Bearer ")) {
                        db.query("""
                            select w.id,case when w.owner_id=s.account then 'ADMIN' else m.permission end as permission
                            from sessions s join workspaces w on (s.scope_id=w.id or (s.scope_id is null and w.owner_id=s.account))
                            left join memberships m on m.workspace=w.id and m.account=s.account
                            where token=? and expires>current_timestamp and (w.owner_id=s.account or m.account is not null)
                            """,(rs,n)->new UsernamePasswordAuthenticationToken(rs.getString(1),null,
                                org.springframework.security.core.authority.AuthorityUtils.createAuthorityList(rs.getString(2))),
                            hash(auth.substring(7))).stream().findFirst().ifPresent(identity ->
                                SecurityContextHolder.getContext().setAuthentication(identity));
                    }
                    if(request.getDispatcherType()==DispatcherType.ASYNC){
                        chain.doFilter(request,response);
                        return;
                    }
                    String path=request.getServletPath();
                    var identity=SecurityContextHolder.getContext().getAuthentication();
                    String subject=identity==null?request.getRemoteAddr():identity.getName();
                    long now=System.currentTimeMillis();
                    boolean allowed=true;
                    if(path.equals("/api/v1/register")||path.equals("/api/v1/login"))
                        allowed=limits.permit("auth:"+request.getRemoteAddr(),12,now);
                    else if(path.equals("/mcp"))
                        allowed=limits.permit("mcp:"+subject,120,now);
                    else if(path.endsWith("/agent"))
                        allowed=limits.permit("agent:"+subject,8,now);
                    else if(path.endsWith("/search")||path.endsWith("/ask")||path.endsWith("/stream"))
                        allowed=limits.permit("query:"+subject,90,now);
                    else if(request.getMethod().equals("POST")&&(path.equals("/api/v1/repos")||path.endsWith("/refresh")))
                        allowed=limits.permit("index:"+subject,10,now);
                    if(!allowed){response.setStatus(429);return;}
                    chain.doFilter(request,response);
                }
            }, UsernamePasswordAuthenticationFilter.class).build();
    }

    record Credentials(String login, String password) {
        Credentials {
            if (login==null || !login.matches("[a-zA-Z0-9_.-]{3,64}") || password==null ||
                password.length()<12 || password.getBytes(StandardCharsets.UTF_8).length>72)
                throw new ResponseStatusException(BAD_REQUEST);
        }
    }

    @PostMapping("/register") @Transactional
    public Map<String,String> register(@RequestBody Credentials c) {
        UUID id = UUID.randomUUID();
        try { db.update("insert into accounts values(?,?,?)",id,c.login,encoder.encode(c.password)); }
        catch (org.springframework.dao.DuplicateKeyException e) { throw new ResponseStatusException(CONFLICT); }
        db.update("insert into workspaces values(?,?)",UUID.randomUUID(),id);
        return issue(id);
    }

    @PostMapping("/login")
    Map<String,String> login(@RequestBody Credentials c) {
        var ids = db.query("select * from accounts where login=?", (rs,n) ->
            encoder.matches(c.password,rs.getString("digest")) ? rs.getObject("id",UUID.class) : null,c.login);
        if (ids.isEmpty() || ids.getFirst()==null) throw new ResponseStatusException(UNAUTHORIZED);
        return issue(ids.getFirst());
    }

    Map<String,String> issue(UUID id) {
        db.update("delete from sessions where expires<=current_timestamp");
        String token = UUID.randomUUID().toString()+UUID.randomUUID();
        db.update("insert into sessions(token,account,expires) values(?,?,?)",hash(token),id,java.time.OffsetDateTime.now().plusHours(2));
        return Map.of("token",token);
    }

    @GetMapping(value="/evaluation",produces="application/json")
    byte[] evaluation() throws IOException {
        return new org.springframework.core.io.ClassPathResource("evaluation.json").getContentAsByteArray();
    }

    @PostMapping("/logout")
    void logout(@RequestHeader("Authorization") String auth) {
        db.update("delete from sessions where token=?",hash(auth.substring(7)));
    }
}