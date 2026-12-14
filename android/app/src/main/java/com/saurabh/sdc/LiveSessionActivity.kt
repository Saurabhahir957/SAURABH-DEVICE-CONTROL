package com.saurabh.sdc

import android.annotation.SuppressLint
import android.os.Bundle
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import org.json.JSONObject

class LiveSessionActivity : ComponentActivity() {
    private var sessionId: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sessionId = intent.getStringExtra(EXTRA_SESSION_ID).orEmpty()
        if (sessionId.isBlank()) { finish(); return }
        setContent {
            MaterialTheme {
                Column(Modifier.fillMaxSize().padding(8.dp)) {
                    Text("Live assistance session", style = MaterialTheme.typography.titleLarge)
                    Text("The user-approved stream is visible only while this session remains active.", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    LiveWebView(sessionId, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }

    override fun onDestroy() {
        if (sessionId.isNotBlank()) Thread { runCatching { Api.endBrowserSession(sessionId) } }.start()
        super.onDestroy()
    }

    companion object { const val EXTRA_SESSION_ID = "browser_session_id" }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun LiveWebView(sessionId: String, modifier: Modifier = Modifier) {
    val api = BuildConfig.API_URL.trimEnd('/')
    val token = Store.access.orEmpty()
    val html = """
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<style>
body{margin:0;padding:16px;background:#0b1118;color:#eef4fa;font:16px sans-serif}
video{width:100%;max-height:65vh;background:#000;border-radius:14px}
button{margin-top:16px;padding:13px 18px;border:0;border-radius:9px;background:#a83e49;color:white;font-weight:700}
#status{color:#aebaca;line-height:1.5}
</style></head><body>
<h3>SDC · Live session</h3><p id="status">Connecting securely…</p>
<video id="remote" autoplay playsinline controls></video><br>
<button id="end">End session</button>
<script>
const API=${JSONObject.quote(api)};
const TOKEN=${JSONObject.quote(token)};
const SID=${JSONObject.quote(sessionId)};
const statusEl=document.getElementById('status');
const video=document.getElementById('remote');
const socketUrl=API.replace(/^http/,'ws')+'/signal';
let ws=null,pc=null,ending=false,pendingIce=[];
function status(s){statusEl.textContent=s;}
function send(x){if(ws&&ws.readyState===WebSocket.OPEN)ws.send(JSON.stringify(x));}
function closePeer(){if(pc){try{pc.close();}catch(e){}pc=null;}video.srcObject=null;}
async function finish(){
 if(ending)return; ending=true; status('Ending session…');
 try{await fetch(API+'/admin/browser-sessions/'+SID+'/end',{method:'POST',headers:{Authorization:'Bearer '+TOKEN}});}catch(e){}
 send({type:'hangup'}); closePeer(); if(ws){try{ws.close();}catch(e){}}
 status('Session ended. You may close this screen.');
}
document.getElementById('end').onclick=finish;
document.addEventListener('visibilitychange',()=>{if(document.hidden)finish();});
window.addEventListener('pagehide',()=>{send({type:'hangup'});closePeer();});
ws=new WebSocket(socketUrl);
ws.onopen=()=>ws.send(JSON.stringify({type:'auth',role:'admin',token:TOKEN,session_id:SID}));
ws.onmessage=async ev=>{
 let m;try{m=JSON.parse(ev.data);}catch(e){return;}
 try{
  if(m.type==='ready'){
   pc=new RTCPeerConnection({iceServers:m.iceServers||[]});
   pc.ontrack=e=>{video.srcObject=e.streams[0];video.play().catch(()=>{});status('Connected · user-approved live stream');};
   pc.onicecandidate=e=>{if(e.candidate)send({type:'ice',candidate:e.candidate});};
   pc.onconnectionstatechange=()=>status('Connection: '+pc.connectionState);
   status('Waiting for the user’s camera/microphone stream…');
  }else if(m.type==='offer'&&pc){
   await pc.setRemoteDescription(new RTCSessionDescription(m.description));
   for(const candidate of pendingIce)await pc.addIceCandidate(new RTCIceCandidate(candidate));pendingIce=[];
   const answer=await pc.createAnswer();await pc.setLocalDescription(answer);
   send({type:'answer',description:pc.localDescription});
  }else if(m.type==='ice'&&pc){
   if(pc.remoteDescription)await pc.addIceCandidate(new RTCIceCandidate(m.candidate));else pendingIce.push(m.candidate);
  }else if(m.type==='hangup'){
   closePeer();status('The user or server ended this session.');
   if(ws){try{ws.close();}catch(e){}}
  }
 }catch(e){status('Connection error: '+e.message);finish();}
};
ws.onerror=()=>status('Could not connect. Check server WebSocket and TURN settings.');
ws.onclose=()=>{if(!ending){closePeer();status('Connection closed.');}};
</script></body></html>
""".trimIndent()
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false
                webChromeClient = WebChromeClient()
                webViewClient = WebViewClient()
                loadDataWithBaseURL(api, html, "text/html", "UTF-8", null)
            }
        },
        update = {}
    )
}
