import {useState} from 'react'

export type Site={path:string,symbol:string,first:number,last:number,annotations:string[],dependencies:string[]}
type Edge={caller:Site,callee:Site,line:number,depth:number,basis:string}
export type Report={target:string,commit:string,risk:string,reasons:string[],definitions:Site[],callers:Edge[],callees:Edge[],tests:string[],unresolved:number,truncated:boolean}

export function Impact({report,onOpen,onSelect}:{report:Report,onOpen:(s:Site)=>void,onSelect:(s:string)=>void}){
 const [depth,setDepth]=useState(4)
 const links=report.callers.filter(edge=>edge.depth<=depth)
 return <section className="impact">
 <small>CHANGE IMPACT · {report.commit.slice(0,10)}</small>
 <h2>{report.target}</h2>
 <strong>{report.risk} · review priority</strong>
 <p>{report.reasons.join(' · ')}</p>
 <p>Static estimates use receiver type, method name and argument count. {report.unresolved} calls in this snapshot remain unresolved. {report.truncated?'The traversal limit was reached.':''}</p>
 {report.definitions.map(s=><div key={s.path+s.symbol}>
 <button className="citation" onClick={()=>onOpen(s)}>{s.symbol} · {s.path} L{s.first}</button>
 {s.annotations.length>0&&<pre>{s.annotations.join(' ')}</pre>}
 {s.dependencies.length>0&&<p>Declared dependencies · {s.dependencies.join(', ')}</p>}</div>)}
 {report.definitions.length>0&&<>
 <h3>Upstream callers</h3>
 <label>Maximum hops · {depth}<input type="range" min="1" max="4" value={depth} onChange={e=>setDepth(Number(e.target.value))}/></label>
 {!links.length&&<p>No callers resolved at this depth.</p>}
 {links.map((e,i)=><div className="edge" key={i}>
 <small>{e.depth} </small>
 <button onClick={()=>onSelect(e.caller.symbol)}>{e.caller.symbol}</button> → {e.callee.symbol}
 <button onClick={()=>onOpen({...e.caller,first:e.line,last:e.line})}>L{e.line}</button>
 </div>)}
 <h3>Direct dependencies</h3>
 {!report.callees.length&&<p>No outgoing calls resolved.</p>}
 {report.callees.map((e,i)=><div key={i} className="edge">{e.caller.symbol} → <button onClick={()=>onSelect(e.callee.symbol)}>{e.callee.symbol}</button></div>)}
 <h3>Regression checklist</h3>
 {report.tests.length===0?<p>Add or locate a focused test for the target contract.</p>:report.tests.map(t=><label key={t}><input type="checkbox"/> Run {t}</label>)}
 </>}
 </section>
}