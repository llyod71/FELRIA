// FELRIA v0.18.0 — deploy as a Cloudflare Worker module. No API keys in source.
// No persistent storage, logging, tools, provider fallback or client-selected URL.
const providers = Object.freeze({
  openai: {secret:"OPENAI_API_KEY", model:"gpt-6-luna", url:"https://api.openai.com/v1/responses"},
  gemini: {secret:"GEMINI_API_KEY", model:"gemini-helium", url:"https://generativelanguage.googleapis.com/v1beta/interactions"},
  claude: {secret:"ANTHROPIC_API_KEY", model:"claude-haiku-5-5", url:"https://api.anthropic.com/v1/messages"}
});
const persona = "You are answering a standalone public question for FELRIA, a friendly assistant. Reply naturally and clearly in the question's language. Do not claim device access, memory, live search, or completed actions. No tools are available. State uncertainty and whether current information needs verification. Reply as plain text.";
const tokenFormat = /^[a-f0-9]{64}$/;
const json = (data,status=200) => new Response(JSON.stringify(data),{status,headers:{"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store","X-Content-Type-Options":"nosniff"}});
const fail = (status, error) => json({error},status);
function auth(req,env) {
  const expected=env.FELRIA_GATEWAY_TOKEN, given=req.headers.get("Authorization")||"";
  if(typeof expected!=="string"||!tokenFormat.test(expected)||!/^Bearer [a-f0-9]{64}$/.test(given)) return false;
  let d=0; const value=given.slice(7);
  for(let i=0;i<64;i++) d|=expected.charCodeAt(i)^value.charCodeAt(i);
  return d===0;
}
async function limited(stream,max) {
  if(!stream) throw Error("missing body");
  const reader=stream.getReader();let length=0;const chunks=[];
  try {
    for(;;){const {value,done}=await reader.read();if(done)break;length+=value.byteLength;if(length>max){await reader.cancel();throw Error("too large")}chunks.push(value)}
    const bytes=new Uint8Array(length);let off=0;for(const c of chunks){bytes.set(c,off);off+=c.length}
    return JSON.parse(new TextDecoder("utf-8",{fatal:true}).decode(bytes));
  } finally {reader.releaseLock()}
}
function allowed(question) {
  return typeof question==="string" && question.length>=1 && question.length<=180 && question.trim()===question &&
    !/[\u0000-\u001f\u007f]/.test(question) &&
    !/\b(password|passcode|api[ _-]?key|token|otp|aadhaar|aadhar|credit card|private key|my address|my phone number)\b/i.test(question) &&
    !/\b\d{7,}\b|[\w.+-]+@[\w.-]+\.[a-z]{2,}|https?:\/\//i.test(question);
}
function upstream(provider, key, question) {
  const p=providers[provider];const headers={"Content-Type":"application/json"};
  let body;
  if(provider==="openai"){
    headers.Authorization="Bearer "+key;
    body={model:p.model,instructions:persona,input:question,store:false,max_output_tokens:700,reasoning:{effort:"none"}};
  }else if(provider==="gemini"){
    headers["x-goog-api-key"]=key;headers["Api-Revision"]="2026-05-20";
    body={model:p.model,system_instruction:persona,input:question,store:false,generation_config:{max_output_tokens:900}};
  }else{
    headers["x-api-key"]=key;headers["anthropic-version"]="2026-10-21";
    body={model:p.model,system:persona,messages:[{role:"user",content:question}],max_tokens:700};
  }
  return {url:p.url,headers,body};
}
function answer(provider,data) {
  let text;
  if(provider==="openai")text=(data.output||[]).filter(x=>x.type==="message").flatMap(x=>x.content||[]).filter(x=>x.type==="output_text").map(x=>x.text);
  else if(provider==="gemini")text=(data.steps||[]).filter(x=>x.type==="model_output").flatMap(x=>x.content||[]).filter(x=>x.type==="text").map(x=>x.text);
  else text=(data.content||[]).filter(x=>x.type==="text").map(x=>x.text);
  return text.filter(x=>typeof x==="string").join("\n").trim().slice(0,12000);
}
export default {
  async fetch(req,env) {
    const path=new URL(req.url).pathname;
    if(!auth(req,env))return fail(401,"unauthorized");
    if(path==="/v1/status"&&req.method==="GET"){
      return json({version:1,providers:Object.fromEntries(Object.entries(providers).map(([id,p])=>[id,Boolean(env[p.secret])]))});
    }
    if(path!=="/v1/ask"||req.method!=="POST")return fail(404,"not_found");
    if(!(req.headers.get("Content-Type")||"").toLowerCase().startsWith("application/json"))return fail(400,"invalid_request");
    let request;try{request=await limited(req.body,4096)}catch{return fail(400,"invalid_request")}
    if(!request||typeof request!=="object"||Array.isArray(request)||Object.keys(request).sort().join(",")!=="provider,question"||
       typeof request.provider!=="string"||!Object.hasOwn(providers,request.provider)||!allowed(request.question))return fail(400,"invalid_request");
    const provider=request.provider,p=providers[provider],key=env[p.secret];
    if(!key)return fail(503,"provider_unconfigured");
    const call=upstream(provider,key,request.question);
    const ctrl=new AbortController(), timer=setTimeout(()=>ctrl.abort(),30000);
    try{
      const res=await fetch(call.url,{method:"POST",headers:call.headers,body:JSON.stringify(call.body),redirect:"error",signal:ctrl.signal});
      if(!res.ok){await res.body?.cancel();return fail(res.status===429?429:502,"upstream_failed")}
      const data=await limited(res.body,524288);
      const text=answer(provider,data);
      if(!text)return fail(502,"no_text");
      return json({provider,model:p.model,answer:text});
    }catch{return fail(502,"upstream_failed")}finally{clearTimeout(timer)}
  }
};
