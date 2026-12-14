import express from "express";
import cors from "cors";
import helmet from "helmet";
import rateLimit from "express-rate-limit";
import { createClient } from "@supabase/supabase-js";
import { z } from "zod";
import { createHash, randomBytes, randomUUID, randomInt } from "node:crypto";

const app = express();
app.disable("x-powered-by");
app.use(helmet());
app.use(cors({ origin: process.env.APP_BASE_URL ? process.env.APP_BASE_URL.split(",") : false }));
app.use(express.json({ limit: "32kb" }));
app.use("/api", rateLimit({ windowMs: 60_000, limit: 90, standardHeaders: "draft-8", legacyHeaders: false }));

const url = process.env.SUPABASE_URL;
const anonKey = process.env.SUPABASE_ANON_KEY;
if (!url || !anonKey) console.warn("Supabase configuration missing; protected endpoints will return 503.");

app.get("/health", (_req, res) => res.json({ service: "sdc-api", status: "ok", version: "0.2.0" }));

async function requireUser(req, res, next) {
  try {
    if (!url || !anonKey) return res.status(503).json({ error: "Backend is not configured." });
    const token = req.headers.authorization?.match(/^Bearer\s+(.+)$/i)?.[1];
    if (!token) return res.status(401).json({ error: "Authentication required." });
    const client = createClient(url, anonKey, {
      auth: { persistSession: false, autoRefreshToken: false },
      global: { headers: { Authorization: `Bearer ${token}` } }
    });
    const { data, error } = await client.auth.getUser(token);
    if (error || !data?.user) return res.status(401).json({ error: "Invalid or expired session." });
    req.user = data.user;
    req.supabase = client;
    next();
  } catch { res.status(401).json({ error: "Authentication could not be verified." }); }
}


async function requireDevice(req, res, next) {
  await requireUser(req, res, async () => {
    const deviceId = req.headers["x-sdc-device-id"];
    const deviceToken = req.headers["x-sdc-device-token"];
    if (typeof deviceId !== "string" || typeof deviceToken !== "string" || deviceToken.length < 32)
      return res.status(401).json({ error: "Paired companion credentials required." });
    const hash = createHash("sha256").update(deviceToken).digest("hex");
    const { data, error } = await req.supabase.rpc("validate_sdc_device_token", {
      p_device_id: deviceId, p_token_hash: hash
    });
    if (error || data !== true) return res.status(403).json({ error: "This companion is not authorized for the device." });
    req.deviceId = deviceId;
    req.deviceTokenHash = hash;
    next();
  });
}

async function requireAdmin(req, res, next) {
  const { data, error } = await req.supabase.from("profiles").select("role").eq("id", req.user.id).maybeSingle();
  if (error || data?.role !== "admin") return res.status(403).json({ error: "Administrator access required." });
  next();
}
function audit(req, action, details = {}, deviceId = null) {
  return req.supabase.from("audit_logs").insert({
    actor_id: req.user.id, owner_id: req.user.id, device_id: deviceId, action, details
  });
}
const deviceSchema = z.object({
  device_name: z.string().trim().min(1).max(80),
  platform: z.enum(["android", "ios", "web", "other"]),
  manufacturer: z.string().trim().max(80).optional(),
  model: z.string().trim().max(100).optional(),
  os_version: z.string().trim().max(80).optional(),
  app_version: z.string().trim().max(40).optional()
});
const permissionSchema = z.object({
  permission: z.enum(["camera", "microphone", "location", "media", "notifications"]),
  status: z.enum(["granted", "denied", "revoked", "limited", "unavailable"]),
  purpose: z.string().trim().min(3).max(240)
});
const sessionSchema = z.object({
  device_id: z.string().uuid(),
  session_type: z.enum(["camera", "microphone", "screen_share"])
});

app.get("/api/v1/me", requireUser, async (req, res) => {
  const { data: profile } = await req.supabase.from("profiles").select("display_name,role").eq("id", req.user.id).maybeSingle();
  res.json({ id: req.user.id, email: req.user.email ?? null, display_name: profile?.display_name ?? null, role: profile?.role ?? "user" });
});

app.get("/api/v1/devices", requireUser, async (req, res) => {
  const { data, error } = await req.supabase.from("devices")
    .select("id,device_name,platform,manufacturer,model,os_version,app_version,status,last_seen_at,created_at")
    .order("created_at", { ascending: false });
  if (error) return res.status(400).json({ error: "Unable to retrieve devices." });
  res.json({ devices: data ?? [] });
});

app.post("/api/v1/devices", requireUser, async (req, res) => {
  const parsed = deviceSchema.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "Invalid device details.", issues: parsed.error.issues });
  const { data, error } = await req.supabase.from("devices")
    .insert({ ...parsed.data, owner_id: req.user.id, status: "offline" })
    .select("id,device_name,platform,status,created_at").single();
  if (error) return res.status(400).json({ error: "Device registration failed." });
  await audit(req, "device.registered", { platform: parsed.data.platform }, data.id);
  res.status(201).json({ device: data });
});

app.post("/api/v1/devices/auto-register", requireUser, async (req, res) => {
  const parsed = deviceSchema.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "Invalid device details.", issues: parsed.error.issues });
  const { data: device, error } = await req.supabase.from("devices")
    .insert({ ...parsed.data, owner_id: req.user.id, status: "offline" })
    .select("id,device_name,platform,status,created_at").single();
  if (error) return res.status(400).json({ error: "Automatic device registration failed." });
  const deviceToken = randomBytes(32).toString("base64url");
  const deviceHash = createHash("sha256").update(deviceToken).digest("hex");
  const { error: credentialError } = await req.supabase.from("device_credentials").insert({
    device_id: device.id, owner_id: req.user.id, token_hash: deviceHash
  });
  if (credentialError) {
    await req.supabase.from("devices").delete().eq("id", device.id);
    return res.status(400).json({ error: "Could not create secure companion credentials." });
  }
  await audit(req, "device.auto_registered", { platform: parsed.data.platform }, device.id);
  res.status(201).json({ device, device_token: deviceToken, message: "Device registered to the signed-in owner's account. Sensitive access still requires on-device approval." });
});

app.post("/api/v1/pairing-codes", rateLimit({ windowMs: 5 * 60_000, limit: 5, standardHeaders: "draft-8", legacyHeaders: false }), requireUser, async (req, res) => {
  const raw = String(randomInt(1_000_000_000, 10_000_000_000));
  const tokenHash = createHash("sha256").update(raw).digest("hex");
  const expiresAt = new Date(Date.now() + 5 * 60_000).toISOString();
  const { error } = await req.supabase.from("device_pairing_codes").insert({
    owner_id: req.user.id, token_hash: tokenHash, expires_at: expiresAt
  });
  if (error) return res.status(400).json({ error: "Could not create a pairing code." });
  await audit(req, "pairing_code.created", { expires_at: expiresAt });
  res.status(201).json({ code: raw, expires_at: expiresAt, note: "10-digit pairing code. Share only with the device you are pairing. One use, five-minute expiry. It does not grant data access." });
});

app.post("/api/v1/pairing/claim", rateLimit({ windowMs: 5 * 60_000, limit: 5, standardHeaders: "draft-8", legacyHeaders: false }), requireUser, async (req, res) => {
  const parsed = z.object({ code: z.string().regex(/^\d{10}$/), device: deviceSchema }).safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "Invalid pairing request." });
  const hash = createHash("sha256").update(parsed.data.code).digest("hex");
  const { data: consumed, error: consumeError } = await req.supabase.rpc("consume_sdc_pairing_code", { p_token_hash: hash });
  if (consumeError || consumed !== true) return res.status(400).json({ error: "Pairing code is invalid, expired, already used, or belongs to another account." });
  const { data: device, error } = await req.supabase.from("devices").insert({
    ...parsed.data.device, owner_id: req.user.id, status: "offline"
  }).select("id,device_name,platform,status").single();
  if (error) return res.status(400).json({ error: "Device registration failed. Generate a fresh pairing code." });
  const deviceToken = randomBytes(32).toString("base64url");
  const deviceHash = createHash("sha256").update(deviceToken).digest("hex");
  const { error: credentialError } = await req.supabase.from("device_credentials").insert({
    device_id: device.id, owner_id: req.user.id, token_hash: deviceHash
  });
  if (credentialError) {
    await req.supabase.from("devices").delete().eq("id", device.id);
    return res.status(400).json({ error: "Could not create companion credentials. Check migration 004." });
  }
  await audit(req, "device.paired", {}, device.id);
  res.status(201).json({ device, device_token: deviceToken, warning: "Save this device token securely. It is shown only once." });
});

app.post("/api/v1/devices/:id/heartbeat", requireDevice, async (req, res) => {
  if (req.params.id !== req.deviceId) return res.status(403).json({ error: "Device credential mismatch." });
  const { data, error } = await req.supabase.from("devices")
    .update({ status: "online", last_seen_at: new Date().toISOString() })
    .eq("id", req.deviceId).eq("owner_id", req.user.id)
    .neq("status", "revoked")
    .select("id,status,last_seen_at").maybeSingle();
  if (error || !data) return res.status(404).json({ error: "Device is revoked or unavailable." });
  res.json({ device: data });
});

app.post("/api/v1/devices/:id/revoke", requireUser, async (req, res) => {
  const { data, error } = await req.supabase.rpc("revoke_sdc_device", { p_device_id: req.params.id });
  if (error || data !== true) return res.status(400).json({ error: "Device could not be revoked or was already revoked." });
  await audit(req, "device.revoked", {}, req.params.id);
  res.json({ revoked: true, device_id: req.params.id });
});

app.get("/api/v1/devices/:id/permissions", requireUser, async (req, res) => {
  const { data, error } = await req.supabase.from("device_permissions")
    .select("id,permission,status,purpose,updated_at").eq("device_id", req.params.id).order("permission");
  if (error) return res.status(400).json({ error: "Unable to retrieve permission status." });
  res.json({ permissions: data ?? [] });
});

app.put("/api/v1/devices/:id/permissions", requireDevice, async (req, res) => {
  if (req.params.id !== req.deviceId) return res.status(403).json({ error: "Device credential mismatch." });
  const parsed = permissionSchema.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "Invalid permission update.", issues: parsed.error.issues });
  const { data, error } = await req.supabase.rpc("set_sdc_device_permission", {
    p_device_id: req.params.id, p_token_hash: req.deviceTokenHash,
    p_permission: parsed.data.permission, p_status: parsed.data.status, p_purpose: parsed.data.purpose
  });
  if (error || !data) return res.status(400).json({ error: "Permission update failed. Confirm OS permission and paired-device authorization." });
  await audit(req, "permission.updated", { permission: data.permission, status: data.status }, req.params.id);
  res.json({ permission: data });
});

app.post("/api/v1/sessions", requireUser, async (req, res) => {
  const parsed = sessionSchema.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "Invalid session request.", issues: parsed.error.issues });
  const { data, error } = await req.supabase.from("assistance_sessions").insert({
    device_id: parsed.data.device_id, owner_id: req.user.id, requested_by: req.user.id,
    session_type: parsed.data.session_type, status: "pending"
  }).select("id,device_id,session_type,status,requested_at").single();
  if (error) return res.status(400).json({ error: "Session request failed. The device must belong to your account." });
  await audit(req, "session.requested", { session_type: data.session_type }, data.device_id);
  await req.supabase.from("notifications").insert({ user_id: req.user.id, kind: "session", title: "Assistance request created", body: `A ${data.session_type} assistance request is awaiting on-device review.` });
  res.status(201).json({ session: data, message: "The companion device must visibly approve this request before any sensor or screen access." });
});

app.get("/api/v1/sessions", requireUser, async (req, res) => {
  const { data, error } = await req.supabase.from("assistance_sessions")
    .select("id,device_id,session_type,status,requested_at,approved_at,ended_at")
    .order("requested_at", { ascending: false }).limit(100);
  if (error) return res.status(400).json({ error: "Unable to retrieve sessions." });
  res.json({ sessions: data ?? [] });
});

app.get("/api/v1/device/sessions", requireDevice, async (req, res) => {
  const { data, error } = await req.supabase.from("assistance_sessions")
    .select("id,device_id,session_type,status,requested_at").eq("device_id", req.deviceId)
    .eq("status", "pending").order("requested_at", { ascending: false }).limit(30);
  if (error) return res.status(400).json({ error: "Unable to retrieve pending requests." });
  res.json({ sessions: data ?? [] });
});
app.post("/api/v1/sessions/:id/decision", requireDevice, async (req, res) => {
  const parsed = z.object({ decision: z.enum(["approved", "rejected"]) }).safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "Decision must be approved or rejected." });
  const { data, error } = await req.supabase.rpc("decide_sdc_session", {
    p_session_id: req.params.id, p_device_id: req.deviceId,
    p_token_hash: req.deviceTokenHash, p_decision: parsed.data.decision
  });
  if (error || !data) return res.status(409).json({ error: "Session decision failed: request is no longer pending or belongs to another device." });
  await audit(req, `session.${data.status}`, {}, req.deviceId);
  await req.supabase.from("notifications").insert({ user_id: req.user.id, kind: "session", title: `Session ${data.status}`, body: `Your ${req.params.id} request was ${data.status} on the companion device.` });
  res.json({ session: data });
});

app.post("/api/v1/sessions/:id/end", requireUser, async (req, res) => {
  const { data, error } = await req.supabase.rpc("end_sdc_session", { p_session_id: req.params.id });
  if (error || !data) return res.status(400).json({ error: "Session could not be ended." });
  await audit(req, "session.ended");
  res.json({ session: data });
});

app.get("/api/v1/media", requireUser, async (req, res) => {
  const { data, error } = await req.supabase.from("media_assets")
    .select("id,device_id,original_name,mime_type,size_bytes,created_at").order("created_at", { ascending: false }).limit(100);
  if (error) return res.status(400).json({ error: "Unable to retrieve authorized media." });
  res.json({ media: data ?? [] });
});


const mediaUploadSchema = z.object({ device_id: z.string().uuid(), original_name: z.string().trim().min(1).max(180), mime_type: z.enum(["image/jpeg","image/png","image/webp","video/mp4","video/quicktime"]), size_bytes: z.number().int().positive().max(50 * 1024 * 1024), consent_confirmed: z.literal(true) });
app.post("/api/v1/media/upload-url", requireUser, async (req, res) => {
  const parsed = mediaUploadSchema.safeParse(req.body);
  if (!parsed.success) return res.status(400).json({ error: "Invalid upload details or explicit consent missing." });
  const { data: permission, error: permissionError } = await req.supabase.from("device_permissions").select("status").eq("device_id", parsed.data.device_id).eq("permission", "media").maybeSingle();
  if (permissionError || !["granted","limited"].includes(permission?.status)) return res.status(403).json({ error: "Media permission must be granted by the device owner first." });
  const safeName = parsed.data.original_name.replace(/[^a-zA-Z0-9._-]/g, "_").slice(-100);
  const objectPath = `${req.user.id}/${parsed.data.device_id}/${randomUUID()}-${safeName}`;
  const { data: signed, error: signError } = await req.supabase.storage.from("sdc-user-media").createSignedUploadUrl(objectPath);
  if (signError || !signed) return res.status(400).json({ error: "Could not prepare a private upload." });
  const { data: asset, error: insertError } = await req.supabase.from("media_assets").insert({ device_id: parsed.data.device_id, owner_id: req.user.id, storage_path: objectPath, original_name: safeName, mime_type: parsed.data.mime_type, size_bytes: parsed.data.size_bytes, sync_consent_at: new Date().toISOString() }).select("id,storage_path,original_name").single();
  if (insertError) return res.status(400).json({ error: "Could not register authorized media." });
  await audit(req, "media.upload_authorized", { mime_type: parsed.data.mime_type, size_bytes: parsed.data.size_bytes }, parsed.data.device_id);
  res.status(201).json({ asset, upload: { path: signed.path, token: signed.token }, expires_in_seconds: 7200, instruction: "Upload only after the device owner confirms OS permission and this opt-in action. The signed token is valid for up to two hours and cannot be individually revoked; delete the object if upload must be stopped." });
});
app.delete("/api/v1/media/:id", requireUser, async (req, res) => {
  const { data: asset, error: lookupError } = await req.supabase.from("media_assets").select("id,storage_path,device_id").eq("id", req.params.id).maybeSingle();
  if (lookupError || !asset) return res.status(404).json({ error: "Media item not found." });
  const { error: storageError } = await req.supabase.storage.from("sdc-user-media").remove([asset.storage_path]);
  if (storageError) return res.status(400).json({ error: "Could not delete private media object." });
  const { error } = await req.supabase.from("media_assets").delete().eq("id", asset.id);
  if (error) return res.status(400).json({ error: "Media record could not be deleted." });
  await audit(req, "media.deleted", {}, asset.device_id); res.status(204).end();
});

app.get("/api/v1/activity", requireUser, async (req, res) => {
  const { data, error } = await req.supabase.from("audit_logs")
    .select("id,device_id,action,details,created_at").order("created_at", { ascending: false }).limit(100);
  if (error) return res.status(400).json({ error: "Unable to retrieve activity." });
  res.json({ activity: data ?? [] });
});


app.get("/api/v1/notifications", requireUser, async (req, res) => {
  const { data, error } = await req.supabase.from("notifications")
    .select("id,kind,title,body,read_at,created_at").order("created_at", { ascending: false }).limit(50);
  if (error) return res.status(400).json({ error: "Unable to retrieve notifications." });
  res.json({ notifications: data ?? [] });
});
app.post("/api/v1/notifications/:id/read", requireUser, async (req, res) => {
  const { data, error } = await req.supabase.from("notifications")
    .update({ read_at: new Date().toISOString() }).eq("id", req.params.id).select("id,read_at").maybeSingle();
  if (error || !data) return res.status(404).json({ error: "Notification not found." });
  res.json({ notification: data });
});
app.get("/api/v1/admin/users", requireUser, requireAdmin, async (req, res) => {
  const { data, error } = await req.supabase.from("profiles")
    .select("id,display_name,role,created_at").order("created_at", { ascending: false }).limit(200);
  if (error) return res.status(400).json({ error: "Unable to retrieve accounts." });
  res.json({ users: data ?? [] });
});
app.get("/api/v1/admin/devices", requireUser, requireAdmin, async (req, res) => {
  const { data, error } = await req.supabase.from("devices")
    .select("id,owner_id,device_name,platform,status,last_seen_at,created_at").order("created_at", { ascending: false }).limit(200);
  if (error) return res.status(400).json({ error: "Unable to retrieve devices." });
  res.json({ devices: data ?? [] });
});
app.get("/api/v1/admin/sessions", requireUser, requireAdmin, async (req, res) => {
  const { data, error } = await req.supabase.from("assistance_sessions")
    .select("id,owner_id,device_id,session_type,status,requested_at,approved_at,ended_at").order("requested_at", { ascending: false }).limit(200);
  if (error) return res.status(400).json({ error: "Unable to retrieve sessions." });
  res.json({ sessions: data ?? [] });
});

app.get("/api/v1/admin/overview", requireUser, requireAdmin, async (req, res) => {
  const [profiles, devices, sessions, logs] = await Promise.all([
    req.supabase.from("profiles").select("id", { count: "exact", head: true }),
    req.supabase.from("devices").select("id", { count: "exact", head: true }),
    req.supabase.from("assistance_sessions").select("id", { count: "exact", head: true }),
    req.supabase.from("audit_logs").select("id,action,created_at,owner_id").order("created_at", { ascending: false }).limit(50)
  ]);
  if ([profiles, devices, sessions, logs].some(x => x.error)) return res.status(400).json({ error: "Admin overview query failed." });
  res.json({ counts: { users: profiles.count ?? 0, devices: devices.count ?? 0, sessions: sessions.count ?? 0 }, recent_activity: logs.data ?? [] });
});

app.use((err, _req, res, _next) => {
  console.error("Unhandled API error:", err?.message ?? "unknown");
  res.status(500).json({ error: "Unexpected server error." });
});
const port = Number(process.env.PORT || 8080);
app.listen(port, () => console.log(`SDC API listening on port ${port}`));
