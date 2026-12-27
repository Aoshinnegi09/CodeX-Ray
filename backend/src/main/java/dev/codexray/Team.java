package dev.codexray;

import java.security.Principal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1/workspaces")
class Team {
    final JdbcTemplate db;
    Team(JdbcTemplate db){this.db=db;}

    @GetMapping
    List<Map<String,Object>> list(@RequestHeader("Authorization") String auth){
        return db.queryForList("""
            select w.id,a.login as owner_name,case when s.scope_id=w.id or (s.scope_id is null and w.owner_id=s.account) then true else false end as active,case when w.owner_id=s.account then 'ADMIN' else m.permission end as permission
            from sessions s join workspaces w on true join accounts a on w.owner_id=a.id
            left join memberships m on m.workspace=w.id and m.account=s.account
            where s.token=? and s.expires>current_timestamp and (w.owner_id=s.account or m.account is not null)
            order by a.login
            """,Access.hash(auth.substring(7)));
    }

    @PostMapping("/{workspace}/select")
    void select(@RequestHeader("Authorization") String auth,@PathVariable UUID workspace){
        int rows=db.update("""
            update sessions set scope_id=? where token=? and expires>current_timestamp and
            (account in (select owner_id from workspaces where id=?) or
             account in (select account from memberships where workspace=?))
            """,workspace,Access.hash(auth.substring(7)),workspace,workspace);
        if(rows==0) throw new ResponseStatusException(NOT_FOUND);
    }

    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('ADMIN')")
    @GetMapping("/members")
    List<Map<String,Object>> members(Principal p){
        return db.queryForList("select login,permission from memberships m join accounts a on a.id=m.account where workspace=? order by login",UUID.fromString(p.getName()));
    }

    record Grant(String login,String permission){}
    @org.springframework.security.access.prepost.PreAuthorize("hasAuthority('ADMIN')")
    @PostMapping("/members") @Transactional
    public void grant(Principal p,@RequestBody Grant input){
        if(input.permission==null || !Set.of("VIEWER","MEMBER","REVOKE").contains(input.permission))
            throw new ResponseStatusException(BAD_REQUEST);
        UUID workspace=UUID.fromString(p.getName());
        UUID target=db.queryForList("select id from accounts where login=? and id<>(select owner_id from workspaces where id=?)",UUID.class,input.login,workspace)
            .stream().findFirst().orElseThrow(()->new ResponseStatusException(NOT_FOUND));
        db.update("delete from memberships where workspace=? and account=?",workspace,target);
        if(!input.permission.equals("REVOKE"))
            db.update("insert into memberships values(?,?,?)",workspace,target,input.permission);
        else db.update("update sessions set scope_id=null where account=? and scope_id=?",target,workspace);
    }
}