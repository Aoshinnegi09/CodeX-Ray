import {useState} from 'react'
type Row={mode:string,precision:number,recall:number,mrr:number,ndcg:number,abstained:number,median:number,p95:number}
export function Results({token}:{token:string}){
 const [data,set]=useState<Record<string,Row[]>>()
 const [corpus,choose]=useState('orders')
 const [error,fail]=useState(false)
 async function load(){
    fail(false)
    try{
      const response=await fetch('/api/v1/evaluation',{headers:{Authorization:'Bearer '+token}})
      if(!response.ok)throw Error()
      set(await response.json())
    }catch{fail(true)}
 }
 return <details className="metrics" onToggle={e=>{if(e.currentTarget.open&&!data)load()}}>
 <summary>Retrieval benchmarks</summary>
 {error?<p role="alert">Report unavailable. <button onClick={load}>Retry</button></p>:!data?<p>Loading measurements…</p>:<>
 <p>Recorded offline evaluation · H2 and test hash vectors. Each positive query has one target file. Cutoff is three distinct files.</p>
 <select aria-label="Evaluation corpus" value={corpus} onChange={e=>choose(e.target.value)}>
 <option value="orders">Order fixture · 50 questions</option><option value="backend">CodeX-Ray backend · 22 questions</option></select>
 <div className="table-scroll"><table><thead><tr>{['Mode','P@3','Recall@3','MRR@3','nDCG@3','Abstentions','Median ms','p95 ms'].map(label=><th key={label}>{label}</th>)}</tr></thead>
 <tbody>{data[corpus].map(r=><tr key={r.mode}><td>{r.mode}</td><td>{r.precision}</td><td>{r.recall}</td><td>{r.mrr}</td><td>{r.ndcg}</td><td>{r.abstained} / {corpus==='orders'?6:2}</td><td>{r.median}</td><td>{r.p95}</td></tr>)}</tbody></table></div>
 <p>These measurements describe the packaged test run. Higher MRR means relevant files appeared earlier.</p>
 <details><summary>Live Gemini sample · three labeled questions</summary>
 <p>Each method ranked first for its own question with all three rankers. Keyword overlap tied on the first question. No accuracy gain was measured.</p>
 <div className="table-scroll"><table><thead><tr><th>Expected file</th><th>Cosine</th><th>Query time</th></tr></thead>
 <tbody>{[['OrderService.java','.710','1483 ms'],['OrderController.java','.713','493 ms'],['OrderServiceTest.java','.743','428 ms']].map(row=><tr key={row[0]}>{row.map(v=><td key={v}>{v}</td>)}</tr>)}</tbody></table></div>
 <p>One method per file. Query time includes remote embedding and local scoring. The planner run ended before new answers could be evaluated.</p></details></>}
 </details>
}