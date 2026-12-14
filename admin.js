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
    const [overview, users, devices, sessions] = await Promise.all([
      api("/api/v1/admin/overview"),
      api("/api/v1/admin/users"),
      api("/api/v1/admin/devices"),
      api("/api/v1/admin/sessions")
    ]);
    $("counts").innerHTML = [
      ["ACCOUNTS", overview.counts.users],
      ["PAIRED DEVICES", overview.counts.devices],
      ["ASSISTANCE REQUESTS", overview.counts.sessions]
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
$("loginForm").addEventListener("submit", async event => {
  event.preventDefault();
  const email = $("email").value.trim();
  const password = $("password").value;
  if (!email || !password) return status("Enter your administrator email and password.", true);
  $("loginButton").disabled = true;
  status("Checking administrator credentials…");
  try {
    const { error } = await client.auth.signInWithPassword({ email, password });
    if (error) throw error;
    await loadAdmin();
  } catch (error) {
    status(error.message || "Administrator sign-in failed.", true);
  } finally {
    $("loginButton").disabled = false;
  }
});
$("resetButton").addEventListener("click", async () => {
  const email = $("email").value.trim();
  if (!email) return status("Enter your admin email first.", true);
  const { error } = await client.auth.resetPasswordForEmail(email, { redirectTo: location.origin + location.pathname });
  status(error ? error.message : "If the account exists, a password reset email has been sent.", !!error);
});
$("refreshButton").addEventListener("click", loadAdmin);
$("logoutButton").addEventListener("click", async () => {
  await client.auth.signOut();
  hide("dashboard");
  show("login");
  status("Signed out.");
});
init();
