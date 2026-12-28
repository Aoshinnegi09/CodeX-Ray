import {useEffect, useMemo, useRef, useState} from 'react'
import {Background, BaseEdge, Controls, Handle, MarkerType, Position, ReactFlow,
  useReactFlow, useNodesInitialized, useViewport, type Edge, type EdgeProps, type Node, type NodeProps} from '@xyflow/react'
import '@xyflow/react/dist/style.css'
import './graph.css'
import type {Report, Site} from './Impact'

type Props = {
  report: Report
  depth: number
  setDepth: (n:number)=>void
  onOpen: (site:Site)=>void
  onSelect: (symbol:string)=>void
  error: string
  busy: boolean
}
type Method = Node<{site:Site, rank:number, vertical:boolean, inspect:()=>void, open:()=>void}, 'method'>

function identity(site:Site){
  return encodeURIComponent(JSON.stringify([site.path,site.symbol,site.first]))
}
function category(site:Site){
  const owner=site.symbol.split('(')[0].split('.').at(-2) || ''
  const tags=site.annotations.map(a=>a.split('(')[0])
  if(tags.includes('@Test') || /Test(s)?$/.test(owner))return 'Test'
  if(tags.some(a=>a==='@Controller'||a==='@RestController') || owner.endsWith('Controller'))return 'Controller'
  if(tags.includes('@Repository') || owner.endsWith('Repository'))return 'Repository'
  if(tags.includes('@Service') || owner.endsWith('Service'))return 'Service'
  return 'Method'
}

function MethodCard({data:{site,rank,vertical,inspect,open}}:NodeProps<Method>){
  const role=category(site)
  const signature=site.symbol.slice(site.symbol.split('(')[0].lastIndexOf('.')+1)
  const relation=rank===0?'Selected':rank<0?'Caller · '+(-rank):'Dependency'
  return <>
    <Handle type="target" position={vertical?Position.Top:Position.Left}/>
    <button type="button" className={'method-card '+role+(rank===0?' root':rank<0?' affected':' downstream')}
      aria-label={'Open source for '+site.symbol} title={site.symbol+' · '+site.path+' L'+site.first}
      onPointerEnter={inspect} onFocus={inspect} onClick={()=>{inspect();open()}}>
      <span className="method-meta"><b>{role}</b><span>{relation}</span></span>
      <code>{signature}</code>
      <span className="method-file">{site.path.split('/').pop()} · L{site.first}</span>
    </button>
    <Handle type="source" position={vertical?Position.Bottom:Position.Right}/>
  </>
}

// A recursive call needs a route around the card, not through its label.
function Loop({sourceX:x,sourceY:y,targetX:u,targetY:v,style,markerEnd}:EdgeProps){
  const path=x===u
    ? 'M'+x+' '+y+' c0 44 148 44 148 -42 S'+u+' '+(v-50)+' '+u+' '+v
    : 'M'+x+' '+y+' C'+(x+64)+' '+y+' '+(x+64)+' '+(y-82)+' '+x+' '+(y-82)+
      ' H'+u+' C'+(u-64)+' '+(y-82)+' '+(u-64)+' '+v+' '+u+' '+v
  return <BaseEdge path={path} style={style} markerEnd={markerEnd}/>
}
const nodeTypes={method:MethodCard}
const edgeTypes={loop:Loop}
const fitOptions={padding:0.15,maxZoom:1.15}
function ZoomLabel(){
  const {zoom}=useViewport()
  return <span className="zoom-level">{Math.round(zoom*100)}%</span>
}
function AutoFit({layout}:{layout:string}){
  const ready=useNodesInitialized()
  const {fitView}=useReactFlow()
  useEffect(()=>{
    if(!ready)return
    const frame=requestAnimationFrame(()=>void fitView(fitOptions))
    return ()=>cancelAnimationFrame(frame)
  },[ready,layout,fitView])
  return null
}

function topology(report:Report,depth:number){
  const entries=new Map<string,{site:Site,rank:number}>()
  const arcs=new Map<string,Edge>()
  const calls=report.callers.filter(c=>c.depth<=depth)
  function add(site:Site,rank:number){
    const key=identity(site)
    const prior=entries.get(key)
    if(!prior || Math.abs(rank)<Math.abs(prior.rank))entries.set(key,{site,rank})
  }
  report.definitions.forEach(site=>add(site,0))
  for(const call of calls){
    add(call.caller,-call.depth)
    add(call.callee,1-call.depth)
  }
  for(const call of report.callees){
    add(call.caller,0)
    add(call.callee,1)
  }
  const sites=[...calls,...report.callees]
  for(const call of sites){
    const source=identity(call.caller), target=identity(call.callee)
    const id=source+":"+target
    const color=entries.get(source)?.rank===0?'#aa99ff':'#f7b965'
    arcs.set(id,{id,source,target,type:source===target?'loop':'default',
      style:{stroke:color,strokeWidth:2},markerEnd:{type:MarkerType.ArrowClosed,color,width:18,height:18}})
  }
  return {entries,edges:[...arcs.values()],sites}
}

export default function DependencyGraph({report,depth,setDepth,onOpen,onSelect,busy,error}:Props){
  const [full,expand]=useState(false)
  const [width,setWidth]=useState(0)
  const [focus,inspect]=useState('')
  const panel=useRef<HTMLDivElement>(null)
  const graph=useMemo(()=>topology(report,depth),[report,depth])
  const active=graph.entries.get(focus)?.site ?? report.definitions[0]
  const vertical=width>0 && width<640
  useEffect(()=>{
    const observer=new ResizeObserver(([entry])=>setWidth(Math.round(entry.contentRect.width)))
    observer.observe(panel.current!)
    return ()=>observer.disconnect()
  },[full])
  const nodes=useMemo(()=>{
    const levels=new Map<number,Site[]>()
    for(const {site,rank} of graph.entries.values()){
      const row=levels.get(rank)??[]
      row.push(site)
      levels.set(rank,row)
    }
    const nodes:Method[]=[]
    for(const [rank,row] of levels)row.forEach((site,i)=>{
      const offset=i-(row.length-1)/2
      const id=identity(site)
      nodes.push({id,type:'method',position:vertical?{x:offset*300,y:rank*164}:{x:rank*302,y:offset*158},
        data:{site,rank,vertical,inspect:()=>inspect(id),open:()=>onOpen(site)}})
    })
    return nodes
  },[graph,vertical,onOpen])
  const outgoing=graph.sites.filter(c=>identity(c.caller)===identity(active))
  const content=<div className="dependency-panel" ref={panel}>
    <div className="graph-tools">
      <strong>Call graph</strong>
      <label>Maximum hops <input type="range" min="1" max="4" value={depth} onChange={e=>setDepth(Number(e.target.value))}/><output>{depth}</output></label>
      <button onClick={()=>expand(!full)}>{full?'Exit fullscreen':'Fullscreen'}</button>
    </div>
    {full && busy && <progress aria-label="Working"/>}
    {full && error && <p role="alert">{error}</p>}
    <div className="flow-frame">
      <ReactFlow key={vertical?'vertical':'horizontal'} nodes={nodes} edges={graph.edges} nodeTypes={nodeTypes} edgeTypes={edgeTypes}
        nodesDraggable={false} nodesConnectable={false} elementsSelectable={false} nodesFocusable={false}
        edgesFocusable={false} minZoom={0.015} maxZoom={2.5} colorMode="dark" fitView fitViewOptions={fitOptions}
        aria-label="Dependency graph" attributionPosition="bottom-right">
        <Background color="#32455a" gap={20} size={1.1}/>
        <Controls showInteractive={false} fitViewOptions={fitOptions}><ZoomLabel/></Controls>
        <AutoFit layout={width+'-'+depth+'-'+full}/>
      </ReactFlow>
    </div>
    <div className="graph-key">
      <span>Caller → callee</span><span className="up">Upstream callers</span>
      <span className="current">Selected</span><span className="down">Direct dependencies</span>
    </div>
    {!graph.edges.length&&<p>No resolved calls for this selection. Open a declaration to inspect its source.</p>}
    <div className="graph-info">
      <div><code>{active.symbol}</code>
        <button className="citation" onClick={()=>onOpen(active)}>{active.path} · L{active.first}–{active.last}</button>
      </div>
      <button disabled={busy} onClick={()=>{expand(false);onSelect(active.symbol)}}>Analyze method</button>
    </div>
    {outgoing.length>0&&<div className="call-lines">Call sites {outgoing.map((call,i)=>
      <button key={i} title={call.basis+' · '+call.callee.symbol} onClick={()=>onOpen({...active,first:call.line,last:call.line})}>L{call.line}</button>)}</div>}
  </div>
  return full?<dialog aria-label="Fullscreen dependency graph" className="graph-dialog"
    ref={el=>{if(el&&!el.open)el.showModal()}} onCancel={()=>expand(false)}>{content}</dialog>:content
}