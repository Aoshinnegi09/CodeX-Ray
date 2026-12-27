import {useEffect,useRef,useState} from 'react'

type Thread={id:string,title:string}
type Message={question:string,response:string}
type Reply={answer:string,commit:string,evidence:{path:string,first:number,last:number,body:string}[],suggestions?:string[],inferred:string[],uncertainty:string}

export function Threads({repo,token,readonly,onReply}:{repo:string,token:string,readonly:boolean,onReply:(r:Reply)=>void}){
 const root='/api/v1/repos/'+repo+'/threads'
 const [threads,list]=useState<Thread[]>([]),[selected,select]=useState('')
 const [messages,setMessages]=useState<Message[]>([])
 const [status,setStatus]=useState(''),[loading,setLoading]=useState(false)
 const pending=useRef<AbortController|null>(null)
 async function request(path:string,method='GET',body?:object){
   const res=await fetch(root+path,{method,headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},body:JSON.stringify(body)})
   if(!res.ok)throw Error('Request failed ('+res.status+')')
   const text=await res.text()
   return text?JSON.parse(text):undefined
 }
 function error(){setStatus('Conversation unavailable. Check permissions or retry.')}
 useEffect(()=>{
   let active=true
   request('').then(items=>{if(active)list(items)}).catch(error)
   return ()=>{active=false;pending.current?.abort()}
 },[root,token])
 useEffect(()=>{
   let active=true
   setMessages([])
   if(selected)request('/'+selected).then(items=>{if(active)setMessages(items)}).catch(error)
   return ()=>{active=false}
 },[selected])
 async function ask(query:string){
   const controller=new AbortController()
   pending.current=controller
   setLoading(true)
   setStatus('Starting review…')
   const path='/'+selected
   try{
     const response=await fetch(root+path+'/stream',{method:'POST',headers:{Authorization:'Bearer '+token,'Content-Type':'application/json'},
       body:JSON.stringify({query}),signal:controller.signal})
     if(!response.ok||!response.body)throw Error()
     const reader=response.body.pipeThrough(new TextDecoderStream()).getReader()
     let buffer='',complete=false
     while(true){
       const {value,done}=await reader.read()
       if(done)break
       buffer+=value
       const packets=buffer.split(/\r?\n\r?\n/)
       buffer=packets.pop()??''
       for(const packet of packets){
         const lines=packet.split(/\r?\n/)
         const type=lines.find(l=>l.startsWith('event:'))?.slice(6).trim()
         const data=lines.filter(l=>l.startsWith('data:')).map(l=>l.slice(5)).join('\n')
         if(type==='progress')setStatus(data)
         if(type==='sources'){onReply(JSON.parse(data));setStatus('Checking the response…')}
         if(type==='report'){
           const r=JSON.parse(data)
           onReply({...r.sources,suggestions:r.suggestions})
           complete=true
         }
       }
     }
     if(!complete)throw Error()
     setMessages(await request(path))
     setStatus('Review saved')
   }catch{if(controller.signal.aborted)setStatus('Review cancelled');else error()}
   finally{setLoading(false);pending.current=null}
 }
 return <details className="threads"><summary>Conversations</summary>
 {!readonly&&<form onSubmit={e=>{
   e.preventDefault()
   const title=String(new FormData(e.currentTarget).get('title'))
   request('','POST',{title}).then(async id=>{list(await request(''));select(id);setStatus('')}).catch(error)
 }}><input name="title" aria-label="Conversation title" required maxLength={96} placeholder="Conversation title"/><button disabled={loading}>New conversation</button></form>}
 {threads.length>0?<select aria-label="Conversation" disabled={loading} value={selected} onChange={e=>select(e.currentTarget.value)}>
 <option value="">Select a conversation</option>{threads.map(t=><option key={t.id} value={t.id}>{t.title}</option>)}</select>:<p>No conversations yet.</p>}
 {selected&&<>
 {messages.map((m,i)=><button className="branch" key={i} onClick={()=>{const r=JSON.parse(m.response);onReply({...r.sources,suggestions:r.suggestions})}}>{m.question}</button>)}
 {!readonly&&<><form onSubmit={e=>{e.preventDefault();ask(String(new FormData(e.currentTarget).get('question')));e.currentTarget.reset()}}>
 <input name="question" aria-label="Conversation question" placeholder="Ask a follow-up" required maxLength={500}/>
 {loading?<button type="button" onClick={()=>{pending.current?.abort();request('/'+selected+'/cancel','POST').catch(error)}}>Cancel review</button>:<button className="primary">Send question</button>}</form>
 <button disabled={loading} onClick={()=>{if(confirm('Delete this conversation?'))request('/'+selected,'DELETE').then(async()=>{select('');list(await request(''));setStatus('')}).catch(error)}}>Delete conversation</button></>}
 </>}
 <p role="status">{status}</p></details>
}