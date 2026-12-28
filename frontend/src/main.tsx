import {Results} from './Results'
import {Threads} from './Threads'
import React, {useEffect, useState} from 'react'
import {createRoot} from 'react-dom/client'
import './style.css'
import {Impact,type Report,type Site} from './Impact'

type Team={owner_name:string,id:string,permission:string,active:boolean}
type Repo={comparisons:number,id:string,source:string,state:string,revision:string,progress:number}
type Hit={path:string,first:number,last:number,symbol:string,body:string,kind:string}
type Answer={suggestions?:string[],answer:string,commit:string,evidence:Hit[],inferred:string[],uncertainty:string}

function App(){
 const [token,session]=useState(''), [error,warn]=useState('')
 const [repos,setRepos]=useState<Repo[]>([]), [id,select]=useState('')
 const [answer,show]=useState<Answer>(), [busy,wait]=useState(false)
 const [viewer,view]=useState<{hit:Hit|Site,lines:string[]}>()
 const [history,remember]=useState<{question:string,response:string}[]>([])
 const [plan,setPlan]=useState<{trace:{tool:string,millis:number,result:unknown}[],review:unknown}>()
 const [changes,compare]=useState<Record<string,string>>()
 const [teams,setTeams]=useState<Team[]>([])
 const [notice,note]=useState('')
 const [inventory,controls]=useState<{commit:string,controls:{path:string,symbol:string,line:number,annotation:string}[],truncated:boolean}>()
 const [review,summary]=useState<{from:string,to:string,affected:{symbol:string,risk:string,incoming:number}[],checklist:string[],truncated:boolean}>()
 const [impact,setImpact]=useState<Report>()
 const active=teams.find(t=>t.active)
 const admin=active?.permission==='ADMIN'
 const viewerOnly=active?.permission==='VIEWER'
 function analyze(target:string){
   setImpact(undefined)
   show(undefined)
   setPlan(undefined)
   run(async()=>{const r=await api<Report>('repos/'+id+'/impact?'+new URLSearchParams({target}));show(undefined);setImpact(r)})
 }
 const repo=repos.find(r=>r.id===id)
 useEffect(()=>{setPlan(undefined);view(undefined);controls(undefined);summary(undefined);setImpact(undefined);remember([]);compare(undefined)},[id,token,repo?.revision])
 function openSource(hit:Hit|Site,commit=answer?.commit){
   if(!commit)return
   run(async()=>{
     const file=await api<{body:string}>('repos/'+id+'/source?'+new URLSearchParams({path:hit.path,commit}))
     view({hit,lines:file.body.split(/\r\n|[\r\n]/)})
   })
 }
 async function api<T>(path:string,method='GET',body?:object):Promise<T>{
   const res=await fetch('/api/v1/'+path,{method,headers:{'Content-Type':'application/json',...(token?{Authorization:'Bearer '+token}:{})},body:JSON.stringify(body)})
   if(!res.ok) throw Error(({503:'Provider unavailable. Cloud planning requires an enabled provider and approved revision.',404:'No accessible snapshot or earlier revision.',400:'Check the input format.',429:'Request limit reached. Try again later.',502:'No verified evidence available. Refresh the index and retry.',409:'This account or branch already exists.',401:'Invalid login.',403:'Sign in again to continue.'} as Record<number,string>)[res.status]??'Request failed ('+res.status+')')
   const text=await res.text()
   return text?JSON.parse(text):undefined as T
 }
 async function run(action:()=>Promise<void>){
   warn('');wait(true)
   try{await action()}catch(e){warn(String(e))}finally{wait(false)}
 }
 useEffect(()=>{
   if(!token)return
   let active=true
   async function refresh(){
     try{
       const teamList=await api<Team[]>("workspaces")
       const list=await api<Repo[]>('repos')
       if(active){setTeams(teamList);setRepos(list);select(old=>list.some(r=>r.id===old)?old:list[0]?.id??'')}
     }catch(e){if(active)warn(String(e))}
   }
   refresh()
   const timer=setInterval(refresh,2000)
   return ()=>{active=false;clearInterval(timer)}
 },[token,active?.id])
 function change(action:string){
   run(async()=>{
     await api('repos/'+id+(action?'/'+action:''),action?'POST':'DELETE')
     show(undefined)
     setRepos(await api('repos'))
   })
 }
 return <>
 <header><strong><i>⌁</i> CodeX-Ray</strong><small>CODE INTELLIGENCE</small>{token&&<button onClick={()=>run(async()=>{await api('logout','POST');session('');setTeams([]);setRepos([]);note('');show(undefined)})}>Sign out</button>}</header>
 <main>{busy&&<progress aria-label="Working"/>}{error&&<p role="alert">{error}</p>}
 {!token?<section className="login"><small>PRIVATE WORKSPACE</small><h1>Explore your code</h1><p>Sign in or create a local account to inspect committed source.</p>
 <form onSubmit={e=>{
   e.preventDefault()
   const action=((e.nativeEvent as SubmitEvent).submitter as HTMLButtonElement).value
   const data=Object.fromEntries(new FormData(e.currentTarget))
   run(async()=>session((await api<{token:string}>(action,'POST',data)).token))
 }}>
 <label>Username<input name="login" required pattern="[a-zA-Z0-9_.\\-]{3,64}" autoComplete="username"/></label>
 <label>Password · 12 characters minimum<input type="password" name="password" minLength={12} required autoComplete="current-password"/></label>
 <button className="primary" disabled={busy} value="login">Sign in</button> <button disabled={busy} value="register">Create account</button>
 </form></section>:<>
 <h1>Source explorer</h1>
 <div className="workspace"><label>Workspace <select aria-label="Workspace" disabled={busy} value={active?.id??''} onChange={e=>{
   const key=e.currentTarget.value
   run(async()=>{await api('workspaces/'+key+'/select','POST');show(undefined);setRepos([]);select('');note('');setTeams(await api<Team[]>('workspaces'))})
 }}>{teams.map(t=><option key={t.id} value={t.id}>{t.owner_name} · {t.permission}</option>)}</select></label>
 {admin&&<details><summary>Manage access</summary>
 <form onSubmit={e=>{
    e.preventDefault()
    const grant=Object.fromEntries(new FormData(e.currentTarget))
    run(async()=>{await api('workspaces/members','POST',grant);note('Updated access for '+grant.login)})
 }}><label>Existing username<input name="login" required/></label><select name="permission" aria-label="Permission"><option>VIEWER</option><option>MEMBER</option><option>REVOKE</option></select> <button disabled={busy}>Apply</button></form>{notice&&<p role="status">{notice}</p>}</details>}
 </div>
 <Results token={token}/>
 <div className="layout"><aside><small>REPOSITORIES</small>
 {admin&&<form onSubmit={e=>{
    e.preventDefault()
    const params=new URLSearchParams(new FormData(e.currentTarget) as unknown as Record<string,string>)
    run(async()=>{const key=await api<string>('repos?'+params,'POST');setRepos(await api('repos'));select(key);show(undefined)})
 }}><label>Public GitHub <input aria-label="GitHub" name="github" placeholder="owner/repo"/></label><label>Branch<input name="branch" aria-label="Branch" defaultValue="main" required/></label><button disabled={busy} className="primary">Index branch</button></form>}
 {repos.map(r=><button disabled={busy} className={r.id===id?'active branch':'branch'} key={r.id} onClick={()=>{select(r.id);show(undefined)}}>{r.source}<small>{r.state} · {r.progress}</small></button>)}
 {repo&&<><Threads key={repo.id} repo={repo.id} token={token} readonly={viewerOnly} onReply={r=>{setImpact(undefined);show(r as Answer)}}/><h3>Saved reviews</h3><button onClick={()=>run(async()=>remember(await api('repos/'+id+'/history')))}>Load history</button>
 {history.map((item,i)=><button className="branch" key={i} onClick={()=>{const r=JSON.parse(item.response);show({...r.sources,suggestions:r.suggestions})}}>{item.question}</button>)}
 {repos.length>1&&<><h3>Review selected head against base</h3>{repos.filter(r=>r.id!==id&&r.revision).map(r=><button className="branch" key={r.id} onClick={()=>run(async()=>{const delta=await api<NonNullable<typeof review>&{changes:{status:string,path:string,symbol:string}[]}>('repos/'+id+'/review/'+r.id);summary(delta);compare(Object.fromEntries(delta.changes.map(c=>[c.path+' '+c.symbol,c.status])))})}>{r.source}</button>)}</>}</>}
 </aside><div>{review&&<section><small>REVISION REVIEW · {review.from.slice(0,8)} → {review.to.slice(0,8)}</small>{review.affected.map(a=><div className="edge" key={a.symbol}><button onClick={()=>analyze(a.symbol)}>{a.symbol}</button> {a.risk} · {a.incoming} incoming calls</div>)}{review.checklist.map(item=><p key={item}>{item}</p>)}{review.truncated&&<p>Showing a bounded sample of changes.</p>}</section>}{changes&&<section><h2>Symbol changes</h2>{Object.keys(changes).length===0?'No changes':Object.entries(changes).map(([name,status])=><p key={name}>{status} · {name}</p>)}</section>}{repo?<><section><small>{repo.source} / {repo.revision?.slice(0,10)??repo.state}</small>
 <div className="row">{!viewerOnly&&(['PENDING','SCANNING'].includes(repo.state)?<button onClick={()=>change('cancel')}>Cancel</button>:<button onClick={()=>change('refresh')}>Refresh</button>)}
 {admin&&<button onClick={()=>confirm('Delete this branch index?')&&change('')}>Delete</button>}
 {repo.comparisons>0&&<button onClick={()=>run(async()=>{
 const delta=await api<NonNullable<typeof review>&{changes:{status:string,path:string,symbol:string}[]}>('repos/'+id+'/review')
 summary(delta)
 compare(Object.fromEntries(delta.changes.map(c=>[c.path+' '+c.symbol,c.status])))
 })}>Last changes</button>}
 {repo.revision&&<button onClick={()=>run(async()=>controls(await api('repos/'+id+'/controls')))}>Declared controls</button>}</div>
 {inventory&&<div><small>SECURITY ANNOTATIONS · {inventory.commit.slice(0,8)}</small>
 <p>{inventory.controls.length===0?'No recognized annotations in indexed declarations. ':''}Static declarations alone do not establish runtime enforcement.</p>
 {inventory.controls.map((c,i)=><button className="citation" key={i} onClick={()=>openSource({path:c.path,first:c.line,last:c.line,symbol:c.symbol,body:'',kind:'annotation'},inventory.commit)}>{c.annotation} · {c.symbol}</button>)}
 {inventory.truncated&&<p>Showing the first 100 declarations.</p>}</div>}
 {repo.state==='FAILED'&&<p>Check the approved Git directory, branch name and file limits.</p>}
 <form onSubmit={e=>{
   e.preventDefault()
   const params=new URLSearchParams(new FormData(e.currentTarget) as unknown as Record<string,string>)
   setPlan(undefined)
   const mode=params.get('mode')||''
   if(mode.startsWith('agent-')){
     show(undefined);setImpact(undefined)
     run(async()=>setPlan(await api('repos/'+id+'/agent','POST',{target:params.get('q'),workflow:mode.slice(6)})))
     return
   }
   if(params.get('mode')==='IMPACT'){analyze(String(params.get('q')));return}
   setImpact(undefined)
   run(async()=>{if(params.get('mode')==='REVIEW'){
     const review=await api<{sources:Answer,suggestions:string[]}>('repos/'+id+'/ask','POST',{query:params.get('q')})
     show({...review.sources,suggestions:review.suggestions})
   }else show(await api<Answer>('repos/'+id+'/search?'+params))})
 }} className="source-search"><input name="q" aria-label="Source query" defaultValue="createOrder" maxLength={500} required/>
 <select aria-label="Retrieval mode" name="mode">{['GRAPH','HYBRID','KEYWORD','VECTOR'].map(m=><option key={m}>{m}</option>)}<option value="IMPACT">Change impact</option>{!viewerOnly&&<option value="REVIEW">Ask & save via MCP</option>}{!viewerOnly&&['DEBUG','ARCHITECTURE','IMPACT','SECURITY','TEST'].map(w=><option key={w} value={'agent-'+w}>Cloud planner · {w} (symbol only)</option>)}</select> <button className="primary" disabled={busy||!repo.revision}>Search</button></form></section>
 {busy&&!answer&&!impact&&repo?.revision&&<p role="status">Loading repository data…</p>}
 {plan&&<section><h2>Agent trace</h2>{plan.trace.map(s=><details key={s.tool}><summary>{s.tool} · {s.millis} ms</summary><pre>{JSON.stringify(s.result,null,2)}</pre></details>)}<pre>{JSON.stringify(plan.review,null,2)}</pre></section>}
 {impact&&<Impact busy={busy} error={error} key={impact.target} report={impact} onSelect={analyze} onOpen={site=>openSource(site,impact.commit)}/>}
 {answer&&<><h2>{answer.answer}</h2><p>{answer.uncertainty}</p><small>COMMIT {answer.commit.slice(0,12)}</small>
 {answer.suggestions?.map((s,i)=><pre key={i}>{s}</pre>)}{answer.inferred.length>0&&<section><small>INFERRED CALLS · SELECT A SYMBOL</small>
 {answer.inferred.map(path=><div className="edge" key={path}>{path.split(' → ').map((name,i)=>{
   const hit=answer.evidence.find(h=>h.symbol===name)
   return <React.Fragment key={i}>{i>0&&' → '}{hit?<button onClick={()=>openSource(hit)}>{name}</button>:name}</React.Fragment>
 })}</div>)}</section>}
 {answer.evidence.map((hit,i)=><section key={i}><button className="citation" onClick={()=>openSource(hit)}>{hit.path} · L{hit.first}–{hit.last}</button><h3>{hit.symbol}</h3>{hit.path.endsWith(".java")&&<button onClick={()=>analyze(hit.symbol)}>Analyze impact</button>}<pre>{hit.body}</pre></section>)}</>}
 </>:<section><h2>Start with a branch</h2><p>Index main to explore the order service fixture. Leave GitHub blank for the approved local fixture, or enter a small public repository slug.</p></section>}</div></div></>}
 {viewer&&<dialog ref={el=>{if(el&&!el.open)el.showModal()}} onCancel={()=>view(undefined)}><button onClick={()=>view(undefined)}>Close</button> <strong>{viewer.hit.path}</strong>
 <pre>{viewer.lines.slice(Math.max(0,viewer.hit.first-9),viewer.hit.last+8).map((line,i)=>{
 const n=Math.max(1,viewer.hit.first-8)+i
 return <span key={n} className={n>=viewer.hit.first&&n<=viewer.hit.last?'highlight':''}>{n.toString().padStart(4)}   {line}{'\n'}</span>
 })}</pre></dialog>}
 </main></>
}
createRoot(document.getElementById('root')!).render(<React.StrictMode><App/></React.StrictMode>)