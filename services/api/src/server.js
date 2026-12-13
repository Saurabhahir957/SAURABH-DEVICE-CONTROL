import express from "express";
import cors from "cors";
import helmet from "helmet";
import rateLimit from "express-rate-limit";
import { createClient } from "@supabase/supabase-js";
import { z } from "zod";

const app = express();
app.disable("x-powered-by");
app.use(helmet());
app.use(cors({ origin: process.env.APP_BASE_URL ? process.env.APP_BASE_URL.split(",") : false }));
app.use(express.json({ limit: "32kb" }));
app.use("/api", rateLimit({ windowMs: 60_000, limit: 90, standardHeaders: "draft-8", legacyHeaders: false }));

const url = process.env.SUPABASE_URL;
const anonKey = process.env.SUPABASE_ANON_KEY;
if (!url || !anonKey) console.warn("Supabase configuration missing; protected endpoints will return 503.");

app.get("/health", (_req, res) => res.json({ service: "sdc-api", status: "ok", version: "0.1.0" }));

async function requireUser(req, res, next) {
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
}

app.get("/api/v1/me", requireUser, (req, res) => {
  res.json({ id: req.user.id, email: req.user.email ?? null });
});

const deviceSchema = z.object({
  device_name: z.string().trim().min(1).max(80),
  platform: z.enum(["android", "ios", "web", "other"]),
  manufacturer: z.string().trim().max(80).optional(),
  model: z.string().trim().max(100).optional(),
  os_version: z.string().trim().max(80).optional(),
  app_version: z.string().trim().max(40).optional()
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
  res.status(201).json({ device: data });
});

app.use((err, _req, res, _next) => {
  console.error("Unhandled API error:", err?.message ?? "unknown");
  res.status(500).json({ error: "Unexpected server error." });
});

const port = Number(process.env.PORT || 8080);
app.listen(port, () => console.log(`SDC API listening on port ${port}`));
