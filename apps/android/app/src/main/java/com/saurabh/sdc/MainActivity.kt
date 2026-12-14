package com.saurabh.sdc

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.ViewGroup
import android.widget.*
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private lateinit var root: LinearLayout
    private lateinit var status: TextView
    private lateinit var prefs: android.content.SharedPreferences
    private lateinit var supabaseUrl: EditText
    private lateinit var anonKey: EditText
    private lateinit var apiUrl: EditText
    private lateinit var email: EditText
    private lateinit var otpCode: EditText
    private var deviceId: String? = null
    private val mediaPicker = 7301
    private val defaultSupabaseUrl = "https://ulijbhqzcmlhamxzpzwo.supabase.co"
    private val defaultPublishableKey = "sb_publishable_0ii8fwRxVb2EpFtx-dxH5g_AmegMZY5"
    private val defaultApiUrl = "https://sdc-api-nofs.onrender.com"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val master = MasterKey.Builder(this).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
        prefs = EncryptedSharedPreferences.create(this,"sdc_secure",master,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
        prefs.edit()
            .putString("supabase_url",prefs.getString("supabase_url",defaultSupabaseUrl))
            .putString("anon_key",prefs.getString("anon_key",defaultPublishableKey))
            .putString("api_url",prefs.getString("api_url",defaultApiUrl))
            .apply()
        render()
        if(intent?.getBooleanExtra("review_requests",false)==true) loadSessions()
    }

    private fun render() {
        root = LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(40,48,40,40); setBackgroundColor(0xFF080D18.toInt()) }
        val scroll=ScrollView(this); scroll.addView(root)
        fun label(text:String)=TextView(this).apply { this.text=text; textSize=13f; setTextColor(0xFFB9C9DD.toInt()); setPadding(0,14,0,6) }
        fun field(hint:String,secret:Boolean=false)=EditText(this).apply { this.hint=hint; textSize=14f; setSingleLine(true); setTextColor(0xFFEAF3FF.toInt()); setHintTextColor(0xFF70829C.toInt()); if(secret) inputType=android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_VARIATION_PASSWORD }
        fun button(text:String,action:()->Unit)=Button(this).apply { this.text=text; setOnClickListener { action() }; isAllCaps=false }
        root.addView(TextView(this).apply { text="SAURABH DEVICE CONTROL"; textSize=22f; setTextColor(0xFFEAF3FF.toInt()) })
        root.addView(label("SDC COMPANION · SIGN-IN AND DEVICE CONSENT"))
        status=TextView(this).apply { text="Sign in once to register this phone automatically. Camera and media access remain off until you explicitly approve them."; textSize=13f; setTextColor(0xFF91A4BD.toInt()); setPadding(0,12,0,18) };root.addView(status)
        root.addView(label("Supabase project URL"));supabaseUrl=field("https://your-project.supabase.co");supabaseUrl.setText(prefs.getString("supabase_url",defaultSupabaseUrl));root.addView(supabaseUrl)
        root.addView(label("Supabase public anon/publishable key"));anonKey=field("Public client key");anonKey.setText(prefs.getString("anon_key",defaultPublishableKey));root.addView(anonKey)
        root.addView(label("SDC API URL"));apiUrl=field("https://your-api.example.com");apiUrl.setText(prefs.getString("api_url",defaultApiUrl));root.addView(apiUrl)
        root.addView(button("Save connection settings"){saveConfig()})
        root.addView(label("Account email"));email=field("you@example.com");email.setText(prefs.getString("email",""));root.addView(email)
        root.addView(label("Email verification code"))
        otpCode=field("6-digit email code")
        otpCode.inputType=android.text.InputType.TYPE_CLASS_NUMBER
        otpCode.filters=arrayOf(android.text.InputFilter.LengthFilter(6))
        otpCode.visibility=android.view.View.GONE
        root.addView(otpCode)
        root.addView(button("Send sign-in code"){sendEmailOtp()})
        root.addView(button("Verify code & register device"){verifyEmailOtp()})
        root.addView(label("Automatic device registration"))
        root.addView(TextView(this).apply { text="After you sign in, this phone registers to your account automatically and appears in your SDC website device list. No pairing code is needed."; textSize=12f; setTextColor(0xFF91A4BD.toInt()); setPadding(0,4,0,12) })
        root.addView(label("Owner-controlled permissions"))
        root.addView(button("Request camera permission"){requestPermissions(arrayOf(Manifest.permission.CAMERA),410)})
        root.addView(button("Choose media to sync"){if(deviceId==null) show("Sign in to register this phone first.") else { val i=Intent(Intent.ACTION_OPEN_DOCUMENT).apply { type="*/*"; putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("image/jpeg","image/png","image/webp","video/mp4","video/quicktime")); addCategory(Intent.CATEGORY_OPENABLE) }; startActivityForResult(i,mediaPicker) }})
        root.addView(button("Refresh permission status"){refreshPermissionStatus()})
        root.addView(button("Check assistance requests"){loadSessions()})
        root.addView(button("Check notifications"){loadNotifications()})
        root.addView(button("Open Android app permissions"){startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))})
        root.addView(button("Sign out"){stopService(Intent(this,CompanionService::class.java));prefs.edit().remove("access_token").remove("refresh_token").apply();show("Signed out. Background connection stopped.")})
        root.addView(TextView(this).apply { text="SDC never records or uploads in the background. Media sync requires choosing each file here. Every future camera or screen-sharing session must be visibly approved on this device and use Android's system prompts."; textSize=12f; setTextColor(0xFF91A4BD.toInt()); setPadding(0,24,0,10) })
        setContentView(scroll)
        deviceId=prefs.getString("device_id",null)
        if(prefs.getString("access_token",null)!=null) show("Signed in. "+(deviceId?.let{"Automatically registered device: $it"}?:"Sign in to register this phone automatically."))
    }

    private fun saveConfig(){val u=supabaseUrl.text.toString().trim().trimEnd('/');val k=anonKey.text.toString().trim();val a=apiUrl.text.toString().trim().trimEnd('/');if(!u.startsWith("https://")||k.isBlank()||!a.startsWith("https://")){show("Enter valid HTTPS URLs and a public anon/publishable key.");return};prefs.edit().putString("supabase_url",u).putString("anon_key",k).putString("api_url",a).apply();show("Connection settings saved securely on this device.")}
    private fun show(text:String){runOnUiThread{status.text=text}}
    private fun configOk()=!prefs.getString("supabase_url",defaultSupabaseUrl).isNullOrBlank()&&!prefs.getString("anon_key",defaultPublishableKey).isNullOrBlank()&&!prefs.getString("api_url",defaultApiUrl).isNullOrBlank()
    private fun request(method:String,url:String,body:JSONObject?=null,bearer:String?=null,authHeader:Boolean=true,deviceAuth:Boolean=false):JSONObject{
        val c=URL(url).openConnection() as HttpURLConnection;c.requestMethod=method;c.connectTimeout=15000;c.readTimeout=20000
        if(authHeader)c.setRequestProperty("apikey",prefs.getString("anon_key","")?:"")
        c.setRequestProperty("Accept","application/json")
        if(bearer!=null)c.setRequestProperty("Authorization","Bearer $bearer")
        if(deviceAuth){c.setRequestProperty("x-sdc-device-id",prefs.getString("device_id","")?:"");c.setRequestProperty("x-sdc-device-token",prefs.getString("device_token","")?:"")}
        if(body!=null){c.doOutput=true;c.setRequestProperty("Content-Type","application/json");c.outputStream.use{it.write(body.toString().toByteArray(Charsets.UTF_8))}}
        val code=c.responseCode;val stream=if(code in 200..299)c.inputStream else c.errorStream
        val text=stream?.bufferedReader()?.use{it.readText()}?:"{}";c.disconnect()
        val json=try{JSONObject(text)}catch(_:Exception){JSONObject().put("message",text)}
        if(code !in 200..299)throw Exception(json.optString("msg",json.optString("message",json.optString("error","Request failed ($code)"))))
        return json
    }
    private fun background(block:()->String){Thread{try{show(block())}catch(e:Exception){show(e.message?: "Request failed.")}}.start()}
    private fun sendEmailOtp() {
        if(!configOk()){show("Save Supabase and API connection settings first.");return}
        val e=email.text.toString().trim()
        if(!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches()){show("Enter a valid email address.");return}
        saveEmail(e)
        background {
            request("POST",prefs.getString("supabase_url",defaultSupabaseUrl)!!.trimEnd('/')+"/auth/v1/otp",
                JSONObject().put("email",e).put("create_user",true))
            runOnUiThread { otpCode.visibility=android.view.View.VISIBLE }
            "If email delivery is configured, a 6-digit sign-in code has been sent. Enter the latest code."
        }
    }

    private fun verifyEmailOtp() {
        val e=email.text.toString().trim()
        val code=otpCode.text.toString().trim()
        if(!android.util.Patterns.EMAIL_ADDRESS.matcher(e).matches() || !code.matches(Regex("\\d{6}"))){
            show("Enter your email and the 6-digit code.");return
        }
        background {
            val result=request("POST",prefs.getString("supabase_url",defaultSupabaseUrl)!!.trimEnd('/')+"/auth/v1/verify",
                JSONObject().put("email",e).put("token",code).put("type","email"))
            val token=result.optString("access_token")
            if(token.isBlank()) throw Exception("Code verified but no session was returned. Request a new code.")
            prefs.edit().putString("access_token",token).putString("refresh_token",result.optString("refresh_token")).apply()
            val registered=autoRegisterDevice(token)
            runOnUiThread { startCompanionService() }
            registered
        }
    }
    private fun saveEmail(e:String){prefs.edit().putString("email",e).apply()}
    private fun autoRegisterDevice(token:String):String {
        val existingId=prefs.getString("device_id",null)
        val existingToken=prefs.getString("device_token",null)
        if(!existingId.isNullOrBlank()&&!existingToken.isNullOrBlank()) {
            deviceId=existingId
            return "Signed in. This phone is already registered with SDC (device $existingId)."
        }
        val device=JSONObject().put("device_name",Build.MANUFACTURER+" "+Build.MODEL)
            .put("platform","android").put("manufacturer",Build.MANUFACTURER)
            .put("model",Build.MODEL).put("os_version",Build.VERSION.RELEASE).put("app_version","0.3.0")
        val result=request("POST",prefs.getString("api_url","")+"/api/v1/devices/auto-register",device,token,false)
        val registered=result.getJSONObject("device")
        val id=registered.getString("id")
        val deviceToken=result.getString("device_token")
        prefs.edit().putString("device_id",id).putString("device_token",deviceToken).apply()
        deviceId=id
        return "Signed in and automatically registered: "+registered.optString("device_name","Android device")+". It will appear in your SDC website."
    }

    private fun loadNotifications(){
        val token=prefs.getString("access_token",null)?:return show("Sign in first.")
        background{
            val r=request("GET",prefs.getString("api_url","")+"/api/v1/notifications",null,token,false)
            val items=r.optJSONArray("notifications")?:org.json.JSONArray()
            val unread=(0 until items.length()).map{idx->items.getJSONObject(idx)}.filter{it.isNull("read_at")}
            if(unread.isEmpty()) "No unread notifications."
            else {
                runOnUiThread {
                    val labels=unread.map{it.optString("title")+": "+it.optString("body")}.toTypedArray()
                    android.app.AlertDialog.Builder(this).setTitle("SDC notifications").setItems(labels){_,which->
                        val item=unread[which]
                        Thread{try{request("POST",prefs.getString("api_url","")+"/api/v1/notifications/"+item.optString("id")+"/read",JSONObject(),token,false)}catch(_:Exception){}}.start()
                    }.setPositiveButton("Close",null).show()
                }
                "You have ${unread.size} unread notification(s)."
            }
        }
    }

    override fun onNewIntent(intent:Intent?) {
        super.onNewIntent(intent)
        setIntent(intent)
        if(intent?.getBooleanExtra("review_requests",false)==true) loadSessions()
    }

    private fun loadSessions(){
        getSystemService(android.app.NotificationManager::class.java).cancel(2027)
        val token=prefs.getString("access_token",null)
        if(token==null){show("Sign in first.");return}
        background {
            val result=request("GET",prefs.getString("api_url","")+"/api/v1/device/sessions",null,token,false,true)
            val list=result.optJSONArray("sessions")?:org.json.JSONArray()
            val pending=(0 until list.length()).map{idx->list.getJSONObject(idx)}.filter{item->item.optString("status")=="pending"}
            if(pending.isEmpty()) "No pending assistance requests."
            else {
                runOnUiThread {
                    val choices=pending.map{item->"${item.optString("session_type")} · ${item.optString("id")}"} .toTypedArray()
                    android.app.AlertDialog.Builder(this).setTitle("Assistance request — choose one")
                        .setItems(choices){_,which->showSessionDecision(pending[which].optString("id"),pending[which].optString("session_type"))}
                        .setNegativeButton("Close",null).show()
                }
                "Found ${pending.size} pending request(s). Review the on-device approval prompt."
            }
        }
    }
    private fun showSessionDecision(id:String,type:String){
        android.app.AlertDialog.Builder(this)
            .setTitle("Approve $type session?")
            .setMessage("This request comes from your SDC account. Approval is visible on this device. You can reject it or end it later. No sensor or screen is accessed by simply receiving this request.")
            .setPositiveButton("Approve"){_,_->decideSession(id,"approved",type)}
            .setNegativeButton("Reject"){_,_->decideSession(id,"rejected",type)}
            .setNeutralButton("Cancel",null).show()
    }
    private fun decideSession(id:String,decision:String,type:String){
        val token=prefs.getString("access_token",null)?:return
        background{
            request("POST",prefs.getString("api_url","")+"/api/v1/sessions/$id/decision",
                JSONObject().put("decision",decision),token,false,true)
            if(decision=="approved"){
                runOnUiThread {
                    if(type=="camera" && checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)
                        requestPermissions(arrayOf(Manifest.permission.CAMERA),410)
                    else if(type=="screen_share"){
                        val mgr=getSystemService(MEDIA_PROJECTION_SERVICE) as android.media.projection.MediaProjectionManager
                        startActivityForResult(mgr.createScreenCaptureIntent(),7302)
                    } else show("Request approved on this device. Live media transport is not enabled in this build.")
                }
                "Request approved on this device. Live media transport is not enabled in this build."
            } else {
                show("Request rejected on this device.")
                "Request rejected on this device."
            }
        }
    }

    private fun startCompanionService() {
        if (prefs.getString("access_token",null).isNullOrBlank() ||
            prefs.getString("device_id",null).isNullOrBlank() ||
            prefs.getString("device_token",null).isNullOrBlank()) return
        val intent=Intent(this,CompanionService::class.java)
        if(Build.VERSION.SDK_INT>=Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }

    override fun onResume() {
        super.onResume()
        if(!::prefs.isInitialized) return
        if(Build.VERSION.SDK_INT>=33 &&
            !prefs.getBoolean("notification_permission_prompted",false) &&
            !prefs.getString("access_token",null).isNullOrBlank() &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            prefs.edit().putBoolean("notification_permission_prompted",true).apply()
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS),411)
            return
        }
        startCompanionService()
    }

    private fun refreshPermissionStatus(){val camera=checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;show("Camera permission: "+if(camera)"Granted" else "Not granted")}
    override fun onRequestPermissionsResult(requestCode:Int,permissions:Array<out String>,grantResults:IntArray){super.onRequestPermissionsResult(requestCode,permissions,grantResults);if(requestCode==410){val granted=grantResults.isNotEmpty()&&grantResults[0]==PackageManager.PERMISSION_GRANTED;val token=prefs.getString("access_token",null);val id=deviceId;if(token!=null&&id!=null)background{request("PUT",prefs.getString("api_url","")+"/api/v1/devices/$id/permissions",JSONObject().put("permission","camera").put("status",if(granted)"granted" else "denied").put("purpose","User granted or denied camera access in Android system prompt."),token,false,true);"Camera permission status updated: "+if(granted)"granted" else "denied"}else show("Camera permission "+if(granted)"granted" else "denied")}}
    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?){super.onActivityResult(requestCode,resultCode,data);if(requestCode==7302){show(if(resultCode==RESULT_OK&&data!=null) "Screen capture was approved in Android's system dialog. Live transport is not configured in this build, so no screen is being transmitted." else "Screen sharing permission was declined. No screen data was accessed.");return};if(requestCode==mediaPicker&&resultCode==RESULT_OK&&data?.data!=null){val uri=data.data!!;contentResolver.takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);uploadChosenMedia(uri)}}
    private fun uploadChosenMedia(uri:Uri){val token=prefs.getString("access_token",null);val id=deviceId;if(token==null||id==null){show("Sign in and register this device first.");return};background{
        val mime=contentResolver.getType(uri)?:throw Exception("Unknown file type");val allowed=setOf("image/jpeg","image/png","image/webp","video/mp4","video/quicktime");if(mime !in allowed)throw Exception("This file type is not supported.")
        val name=uri.lastPathSegment?.substringAfterLast('/')?.take(100)?: "selected-media";val bytes=contentResolver.openInputStream(uri)?.use{it.readBytes()}?:throw Exception("Cannot read selected file");if(bytes.size>50*1024*1024)throw Exception("Maximum upload size is 50 MB.")
        request("PUT",prefs.getString("api_url","")+"/api/v1/devices/$id/permissions",JSONObject().put("permission","media").put("status","granted").put("purpose","User selected this individual file with Android document picker."),token,false,true)
        val body=JSONObject().put("device_id",id).put("original_name",name).put("mime_type",mime).put("size_bytes",bytes.size).put("consent_confirmed",true)
        val grant=request("POST",prefs.getString("api_url","")+"/api/v1/media/upload-url",body,token,false)
        val up=grant.getJSONObject("upload");val path=up.getString("path");val uploadToken=up.getString("token")
        val project=prefs.getString("supabase_url","")!!.trimEnd('/');val storagePath=path.split("/").joinToString("/") { java.net.URLEncoder.encode(it,"UTF-8").replace("+","%20") }
        val conn=URL("$project/storage/v1/object/upload/sign/sdc-user-media/$storagePath?token="+java.net.URLEncoder.encode(uploadToken,"UTF-8")).openConnection() as HttpURLConnection
        conn.requestMethod="PUT";conn.doOutput=true;conn.connectTimeout=20000;conn.readTimeout=30000;conn.setRequestProperty("Content-Type",mime);conn.outputStream.use{it.write(bytes)}
        val code=conn.responseCode;val response=(if(code in 200..299)conn.inputStream else conn.errorStream)?.bufferedReader()?.use{it.readText()}?:"";conn.disconnect();if(code !in 200..299)throw Exception("Private upload failed ($code): $response");"Selected file uploaded to private storage."
    }}
}
