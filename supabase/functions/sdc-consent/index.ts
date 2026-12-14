import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";
const cors={ "Access-Control-Allow-Origin":"*", "Access-Control-Allow-Headers":"authorization, x-client-info, apikey, content-type, x-sdc-device-id, x-sdc-device-token", "Access-Control-Allow-Methods":"POST, OPTIONS" };
const json=(body:unknown,status=200)=>new Response(JSON.stringify(body),{status,headers:{...cors,"Content-Type":"application/json"}});
const hex=(b:Uint8Array)=>Array.from(b).map(x=>x.toString(16).padStart(2,"0")).join("");
const hash=async(v:string)=>hex(new Uint8Array(await crypto.subtle.digest("SHA-256",new TextEncoder().encode(v))));
const allowed=new Set(["camera","microphone","location","media","notifications"]);
const statusAllowed=new Set(["granted","denied","revoked","limited","unavailable"]);
const windows=new Map<string,{start:number,count:number}>();
function rateAllowed(key:string,limit:number,period:number){
 const now=Date.now(), old=windows.get(key);
 if(!old||now-old.start>=period){windows.set(key,{start:now,count:1});return true;}
 old.count+=1;return old.count<=limit;
}
Deno.serve(async(req)=>{
 if(req.method==="OPTIONS") return new Response("ok",{headers:cors});
 if(req.method!=="POST") return json({error:"Method not allowed"},405);
 const url=Deno.env.get("SUPABASE_URL")!, key=Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!;
 const db=createClient(url,key,{auth:{persistSession:false}});
 try {
  const body=await req.json();
  const ip=req.headers.get("cf-connecting-ip")||req.headers.get("x-forwarded-for")?.split(",")[0]?.trim()||"unknown";
  if(body.action==="register"){
   if(!rateAllowed("register:"+ip,8,15*60*1000)) return json({error:"Too many registration attempts. Try again later."},429);
   if(body.consent_confirmed!==true || typeof body.installation_id!=="string" || typeof body.device_name!=="string" || body.device_name.trim().length<1 || body.device_name.length>100) return json({error:"Explicit device consent and valid device details are required."},400);
   const installationId=body.installation_id;
   if(!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(installationId)) return json({error:"Invalid installation identifier."},400);
   const {data:existing}=await db.from("sdc_consent_devices").select("id").eq("installation_id",installationId).maybeSingle();
   if(existing) return json({error:"This installation is already registered. Restore its saved device credential or contact the administrator."},409);
   const token=hex(crypto.getRandomValues(new Uint8Array(32)));
   const {data:device,error}=await db.from("sdc_consent_devices").insert({installation_id:installationId,device_name:body.device_name.trim(),manufacturer:String(body.manufacturer||"").slice(0,80),model:String(body.model||"").slice(0,100),os_version:String(body.os_version||"").slice(0,80),app_version:String(body.app_version||"").slice(0,40),platform:"android",last_seen_at:new Date().toISOString()}).select("id,device_name,created_at,consent_confirmed_at").single();
   if(error||!device) return json({error:"Device registration failed."},500);
   const {error:credError}=await db.from("sdc_consent_device_credentials").insert({device_id:device.id,token_hash:await hash(token)});
   if(credError){await db.from("sdc_consent_devices").delete().eq("id",device.id);return json({error:"Secure device credential could not be created."},500);}
   return json({device,device_token:token,message:"Thanks for your permission. Device registration completed."},201);
  }
  if(body.action==="permission"){
   const id=req.headers.get("x-sdc-device-id")||"";
   if(!rateAllowed("permission:"+id,90,60*1000)) return json({error:"Too many permission updates. Try again shortly."},429);
   const token=req.headers.get("x-sdc-device-token")||"";
   if(!id||token.length<32) return json({error:"Device credential required."},401);
   const {data:cred}=await db.from("sdc_consent_device_credentials").select("device_id").eq("device_id",id).eq("token_hash",await hash(token)).is("revoked_at",null).maybeSingle();
   if(!cred) return json({error:"Invalid device credential."},403);
   if(!allowed.has(body.permission)||!statusAllowed.has(body.status)||typeof body.purpose!=="string"||body.purpose.length<3||body.purpose.length>240) return json({error:"Invalid permission status."},400);
   const now=new Date().toISOString();
   const {data,error}=await db.from("sdc_consent_device_permissions").upsert({device_id:id,permission:body.permission,status:body.status,purpose:body.purpose,confirmed_at:now,updated_at:now},{onConflict:"device_id,permission"}).select("permission,status,confirmed_at").single();
   if(error) return json({error:"Permission status could not be saved."},500);
   await db.from("sdc_consent_devices").update({last_seen_at:now}).eq("id",id);
   return json({permission:data});
  }
  return json({error:"Unknown action."},400);
 } catch(_e){return json({error:"Invalid request."},400);}
});