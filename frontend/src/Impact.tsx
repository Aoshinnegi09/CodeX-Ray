import {Component,lazy,Suspense,useState,type ReactNode} from 'react'

const DependencyGraph=lazy(()=>import('./DependencyGraph'))

class GraphBoundary extends Component<{children:ReactNode},{failed:boolean}>{
 state={failed:false}
 static getDerivedStateFromError(){return {failed:true}}
 render(){
   return this.state.failed?<p role="alert">Graph unavailable. Switch to Text to inspect the same calls or reload to retry.</p>:this.props.children
 }
}

export type Site={path:string,symbol:string,first:number,last:number,annotations:string[],dependencies:string[]}
type Edge={caller:Site,callee:Site,line:number,depth:number,basis:string}
export type Report={target:string,commit:string,risk:string,reasons:string[],definitions:Site[],callers:Edge[],callees:Edge[],tests:string[],unresolved:number,truncated:boolean}

export function Impact({report,onOpen,onSelect,busy,error}:{busy:boolean,error:string,report:Report,onOpen:(s:Site)=>void,onSelect:(s:string)=>void}){
 const [graph,setGraph]=useState(true)
 const [depth,setDepth]=useState(4)
 const links=report.callers.filter(edge=>edge.depth<=depth)
 return <section className="impact">
 <div className="impact-heading">
   <div><small>CHANGE IMPACT · {report.commit.slice(0,10)}</small><h2>{report.target}</h2></div>
   <span className={'priority '+report.risk}>{report.risk} priority</span>
 </div>
 <p>{report.reasons.map(reason=>reason.replace(/^1 inbound call sites /,"1 inbound call site ")).join(' · ')}</p>
 {report.truncated&&<p role="status">Traversal limit reached. Some relationships may be missing.</p>}
 {!report.definitions.length?<p role="status">No indexed declaration matched. Try an exact method name, signature, class or path.</p>:<>
 <div className="impact-switch">
   <div role="group" aria-label="Impact view">
     <button aria-pressed={graph} onClick={()=>setGraph(true)}>Graph</button>
     <button aria-pressed={!graph} onClick={()=>setGraph(false)}>Text</button>
   </div>
   <span>{links.length} upstream call site{links.length===1?"":"s"} · {report.callees.length} outgoing</span>
 </div>
 {graph?<GraphBoundary><Suspense fallback={<p role="status">Loading dependency graph…</p>}>
   <DependencyGraph {...{report,depth,setDepth,onOpen,onSelect,busy,error}}/>
 </Suspense></GraphBoundary>:<>
 {report.definitions.map(s=><div key={s.path+s.symbol}>
 <button className="citation" onClick={()=>onOpen(s)}>{s.symbol} · {s.path} L{s.first}</button>
 {s.annotations.length>0&&<pre>{s.annotations.join(' ')}</pre>}
 {s.dependencies.length>0&&<p>Declared dependencies · {s.dependencies.join(', ')}</p>}</div>)}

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
 </>}
 <p className="resolution">Static estimates use declared types and argument hints. {report.unresolved} calls in this snapshot remain unresolved.</p>
 <h3>Regression checklist</h3>
 {report.tests.length===0?<p>Add or locate a focused test for the target contract.</p>:report.tests.map(t=><label key={t}><input type="checkbox"/> Run {t}</label>)}
 </>}
 </section>
}