const SUPABASE_URL = "https://ulijbhqzcmlhamxzpzwo.supabase.co";
const SUPABASE_KEY = "sb_publishable_0ii8fwRxVb2EpFtx-dxH5g_AmegMZY5";
const API_URL = "https://sdc-api-nofs.onrender.com";
const $ = (id) => document.getElementById(id);
let client;

function show(id) { $(id).classList.remove("hidden"); }
function hide(id) { $(id).classList.add("hidden"); }
function status(message, error=false) {
  $("status").textContent = message;
  $("status").classList.toggle("error", error);
}
function esc(value) {
  return String(value ?? "").replace(/[&<>"']/g, ch => ({
    "&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"
  }[ch]));
}
async function api(path) {
  const { data: { session } } = await client.auth.getSession();
  if (!session?.access_token) throw new Error("Admin session expired. Sign in again.");
  const response = await fetch(API_URL + path, {
    headers: { Authorization: "Bearer " + session.access_token }
  });
  const body = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(body.error || "Admin request failed (" + response.status + ").");
  return body;
}
function table(headers, rows, empty) {
  if (!rows.length) return '<p class="muted">' + empty + '</p>';
  return '<div class="table-wrap"><table><thead><tr>' +
    headers.map(h => '<th>' + h + '</th>').join("") +
    '</tr></thead><tbody>' + rows.join("") + '</tbody></table></div>';
}
async function loadAdmin() {
  hide("login");
  show("loading");
  try {
    const me = await api("/api/v1/me");
    if (me.role !== "admin") {
      await client.auth.signOut();
      throw new Error("This account is not authorized as the SDC administrator.");
    }
    $("adminEmail").textContent = me.email || "Authorized administrator";
    const [overview, users, devices, sessions, consentResult] = await Promise.all([
      api("/api/v1/admin/overview"),
      api("/api/v1/admin/users"),
      api("/api/v1/admin/devices"),
      api("/api/v1/admin/sessions"),
      client.functions.invoke("sdc-admin-consent-devices")
    ]);
    if (consentResult.error) throw new Error(consentResult.error.message || "Could not load anonymous consent devices.");
    const consentDevices = consentResult.data?.devices || [];
    $("counts").innerHTML = [
      ["ACCOUNTS", overview.counts.users],
      ["PAIRED DEVICES", overview.counts.devices],
      ["ASSISTANCE REQUESTS", overview.counts.sessions],
      ["CONSENT DEVICES", consentDevices.length]
    ].map(([label, value]) => '<article class="stat"><small>' + label + '</small><strong>' + Number(value || 0) + '</strong></article>').join("");
    $("users").innerHTML = table(["ACCOUNT ID","DISPLAY NAME","ROLE","CREATED"], users.users.map(u =>
      '<tr><td>' + esc(u.id) + '</td><td>' + esc(u.display_name || "—") + '</td><td>' + esc(u.role) + '</td><td>' + esc(new Date(u.created_at).toLocaleString()) + '</td></tr>'
    ), "No accounts found.");
    $("devices").innerHTML = table(["DEVICE","PLATFORM","STATUS","OWNER ID","LAST SEEN"], devices.devices.map(d =>
      '<tr><td>' + esc(d.device_name) + '</td><td>' + esc(d.platform) + '</td><td>' + esc(d.status) + '</td><td>' + esc(d.owner_id) + '</td><td>' + esc(d.last_seen_at ? new Date(d.last_seen_at).toLocaleString() : "Not reported") + '</td></tr>'
    ), "No paired devices found.");
    $("sessions").innerHTML = table(["REQUEST TYPE","STATUS","OWNER ID","REQUESTED"], sessions.sessions.map(s =>
      '<tr><td>' + esc(s.session_type) + '</td><td>' + esc(s.status) + '</td><td>' + esc(s.owner_id) + '</td><td>' + esc(new Date(s.requested_at).toLocaleString()) + '</td></tr>'
    ), "No assistance requests found.");
    $("consentDevices").innerHTML = table(["DEVICE","MODEL / ANDROID","CONSENTED","LAST SEEN","PERMISSIONS"], consentDevices.map(d => {
      const p = (d.permissions || []).map(x => esc(x.permission) + ": <strong>" + esc(x.status) + "</strong>").join("<br>") || "No permission status reported";
      return '<tr><td>' + esc(d.device_name) + '</td><td>' + esc([d.manufacturer,d.model,d.os_version].filter(Boolean).join(" · ")) + '</td><td>' + esc(new Date(d.consent_confirmed_at).toLocaleString()) + '</td><td>' + esc(d.last_seen_at ? new Date(d.last_seen_at).toLocaleString() : "Not reported") + '</td><td>' + p + '</td></tr>';
    }), "No anonymous consent registrations yet.");
    hide("loading");
    show("dashboard");
  } catch (error) {
    hide("loading");
    show("login");
    status(error.message, true);
  }
}
async function init() {
  try {
    if (!window.supabase?.createClient) throw new Error("Authentication library did not load. Reload the page.");
    client = window.supabase.createClient(SUPABASE_URL, SUPABASE_KEY, {
      auth: { persistSession: true, autoRefreshToken: true, detectSessionInUrl: true }
    });
    const { data: { session } } = await client.auth.getSession();
    if (session) await loadAdmin();
    else show("login");
    client.auth.onAuthStateChange((event, sessionNow) => {
      if (event === "SIGNED_OUT" || !sessionNow) {
        hide("dashboard"); hide("loading"); show("login");
      }
    });
  } catch (error) {
    show("login");
    status(error.message, true);
  }
}
$("refreshButton").addEventListener("click", loadAdmin);
$("logoutButton").addEventListener("click", async () => {
  await client.auth.signOut();
  hide("dashboard");
  show("login");
  status("Signed out.");
});
init();
