import assert from "node:assert/strict";
import worker from "./worker.mjs";
const token="a".repeat(64), env={FELRIA_GATEWAY_TOKEN:token,OPENAI_API_KEY:"fake-openai",GEMINI_API_KEY:"fake-gemini",ANTHROPIC_API_KEY:"fake-claude"};
const question="Explain photosynthesis.";
const calls=[];
const fixtures={
  "api.openai.com":{output:[{type:"reasoning",content:[{type:"text",text:"hidden"}]},{type:"message",content:[{type:"output_text",text:"OpenAI answer"}]}]},
  "generativelanguage.googleapis.com":{steps:[{type:"thought",summary:[{text:"hidden"}]},{type:"model_output",content:[{type:"text",text:"Gemini answer"}]}]},
  "api.anthropic.com":{content:[{type:"thinking",thinking:"hidden"},{type:"text",text:"Claude answer"}]}
};
globalThis.fetch=async (url,opts)=>{calls.push({url,opts,body:JSON.parse(opts.body)});return Response.json(fixtures[new URL(url).host])};
const ask=(provider,q=question,extra={})=>new Request("https://felria.example.workers.dev/v1/ask",{method:"POST",headers:{Authorization:"Bearer "+token,"Content-Type":"application/json"},body:JSON.stringify({provider,question:q,...extra})});
const status=await worker.fetch(new Request("https://felria.example.workers.dev/v1/status",{headers:{Authorization:"Bearer "+token}}),env);
assert.deepEqual(await status.json(),{version:1,providers:{openai:true,gemini:true,claude:true}});assert.equal(calls.length,0);
assert.equal((await worker.fetch(new Request("https://felria.example.workers.dev/v1/status"),env)).status,401);
for(const [id,expected,host] of [["openai","OpenAI answer","api.openai.com"],["gemini","Gemini answer","generativelanguage.googleapis.com"],["claude","Claude answer","api.anthropic.com"]]){
  const res=await worker.fetch(ask(id),env);assert.equal(res.status,200);assert.equal(res.headers.get("Cache-Control"),"no-store");
  const data=await res.json();assert.equal(data.answer,expected);assert.equal(data.provider,id);
  const c=calls.at(-1);assert.equal(new URL(c.url).host,host);assert.equal(c.opts.redirect,"error");
  assert(!JSON.stringify(c).includes(token));assert(!JSON.stringify(data).includes("fake-"));assert(JSON.stringify(c.body).includes(question));
  assert(!("tools" in c.body));if(id!=="claude")assert.equal(c.body.store,false);
}
let n=calls.length;
for(const req of [ask("bad"),ask("__proto__"),ask(["openai"]),ask("gemini","my password is 123"),ask("claude", "x".repeat(181)),ask("openai",question,{history:["private"]}),ask("openai","someone@example.com"),ask("openai","hello\nworld")]) assert.equal((await worker.fetch(req,env)).status,400);
assert.equal((await worker.fetch(ask("gemini"),{...env,GEMINI_API_KEY:""})).status,503);assert.equal(calls.length,n);
globalThis.fetch=async()=>new Response("raw provider error with sensitive data",{status:403});
const wrong=await worker.fetch(ask("openai"),env);assert.equal(wrong.status,502);assert.equal((await wrong.json()).error,"upstream_failed");
globalThis.fetch=async()=>new Response("x".repeat(530000));
assert.equal((await worker.fetch(ask("openai"),env)).status,502);
console.log("PASS: three provider adapters, status, authentication, input limits, no history, no tools, no key leakage, bounded and sanitized failures (mocked only).");
