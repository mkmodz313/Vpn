'use strict';
const express = require('express');
const fs = require('fs');
const path = require('path');
const net = require('net');
const crypto = require('crypto');
const jwt = require('jsonwebtoken');
const bcrypt = require('bcryptjs');
const helmet = require('helmet');
const rateLimit = require('express-rate-limit');

const { ADMIN_USER, ADMIN_PASSWORD_HASH, JWT_SECRET, APP_ACCESS_CODE, PORT = 3000 } = process.env;
if (!ADMIN_USER || !ADMIN_PASSWORD_HASH || !JWT_SECRET || !APP_ACCESS_CODE) {
  console.error('Missing ADMIN_USER / ADMIN_PASSWORD_HASH / JWT_SECRET / APP_ACCESS_CODE (see .env.example)');
  process.exit(1);
}

const DB = path.join(__dirname, 'data', 'servers.json');
fs.mkdirSync(path.dirname(DB), { recursive: true });
const load = () => (fs.existsSync(DB) ? JSON.parse(fs.readFileSync(DB, 'utf8')) : []);
const save = (l) => fs.writeFileSync(DB, JSON.stringify(l, null, 2), { mode: 0o600 });
const sha = (s) => crypto.createHash('sha256').update(String(s)).digest();
const safeEq = (a, b) => crypto.timingSafeEqual(sha(a), sha(b));

const app = express();
app.set('trust proxy', 1); // behind Caddy/nginx terminating HTTPS
app.use(helmet());
app.use(express.json({ limit: '20kb' }));
app.use(express.static(path.join(__dirname, 'public')));

// ---- validation -------------------------------------------------------------------------
const STATUSES = ['online', 'maintenance', 'offline'];
function clean(b) {
  const e = [];
  const str = (k, max = 80) => String(b[k] ?? '').trim().slice(0, max);
  const out = {
    name: str('name'), country: str('country'), countryCode: str('countryCode', 2).toUpperCase(), city: str('city'),
    host: str('host', 253), port: parseInt(b.port ?? 51820, 10), publicKey: str('publicKey', 44),
    dns: str('dns', 120), clientAddress: str('clientAddress', 100), healthPort: parseInt(b.healthPort ?? 22, 10),
    enabled: b.enabled !== false, status: STATUSES.includes(b.status) ? b.status : 'online',
  };
  if (!out.name) e.push('name required');
  if (!/^[A-Z]{2}$/.test(out.countryCode)) e.push('countryCode must be 2 letters');
  if (!/^[A-Za-z0-9.:\-]+$/.test(out.host)) e.push('invalid host');
  if (!(out.port > 0 && out.port < 65536)) e.push('invalid port');
  if (!/^[A-Za-z0-9+/]{43}=$/.test(out.publicKey)) e.push('publicKey must be a 44-char WireGuard base64 key');
  if (!out.clientAddress) e.push('clientAddress required (e.g. 10.8.0.2/32)');
  return { out, e };
}

// ---- app-facing API (access code) ---------------------------------------------------------
app.get('/api/v1/servers', rateLimit({ windowMs: 60_000, limit: 60 }), (req, res) => {
  if (!safeEq(req.get('x-access-code') || '', APP_ACCESS_CODE)) return res.status(401).json({ error: 'unauthorized' });
  const servers = load().filter((s) => s.enabled).map(({ healthPort, ...pub }) => pub);
  res.json({ servers });
});

// ---- admin API (JWT, role=admin) ----------------------------------------------------------
app.post('/api/admin/login', rateLimit({ windowMs: 15 * 60_000, limit: 10 }), async (req, res) => {
  const { username = '', password = '' } = req.body || {};
  const okUser = safeEq(username, ADMIN_USER);
  const okPass = await bcrypt.compare(String(password), ADMIN_PASSWORD_HASH);
  if (!(okUser && okPass)) return res.status(401).json({ error: 'invalid credentials' });
  res.json({ token: jwt.sign({ role: 'admin' }, JWT_SECRET, { expiresIn: '2h' }) });
});

function admin(req, res, next) {
  try {
    const t = (req.get('authorization') || '').replace(/^Bearer /, '');
    if (jwt.verify(t, JWT_SECRET).role !== 'admin') throw new Error('role');
    next();
  } catch { res.status(401).json({ error: 'unauthorized' }); }
}

app.get('/api/admin/servers', admin, (_req, res) => res.json({ servers: load() }));

app.post('/api/admin/servers', admin, (req, res) => {
  const { out, e } = clean(req.body || {});
  if (e.length) return res.status(400).json({ error: e.join('; ') });
  const list = load();
  const s = { id: crypto.randomUUID(), ...out };
  list.push(s); save(list); res.status(201).json(s);
});

app.put('/api/admin/servers/:id', admin, (req, res) => {
  const list = load();
  const i = list.findIndex((s) => s.id === req.params.id);
  if (i < 0) return res.status(404).json({ error: 'not found' });
  const { out, e } = clean({ ...list[i], ...req.body });
  if (e.length) return res.status(400).json({ error: e.join('; ') });
  list[i] = { id: list[i].id, ...out }; save(list); res.json(list[i]);
});

app.delete('/api/admin/servers/:id', admin, (req, res) => {
  const list = load();
  const next = list.filter((s) => s.id !== req.params.id);
  if (next.length === list.length) return res.status(404).json({ error: 'not found' });
  save(next); res.status(204).end();
});

// Reachability check: TCP connect to healthPort (default 22/SSH). WireGuard is UDP and silent,
// so this tells you the VPS is up, not that the tunnel is healthy.
app.get('/api/admin/servers/:id/health', admin, (req, res) => {
  const s = load().find((x) => x.id === req.params.id);
  if (!s) return res.status(404).json({ error: 'not found' });
  const t0 = Date.now();
  const sock = net.connect({ host: s.host, port: s.healthPort || 22, timeout: 3000 });
  const done = (reachable) => { sock.destroy(); res.json({ reachable, ms: reachable ? Date.now() - t0 : null }); };
  sock.once('connect', () => done(true));
  sock.once('timeout', () => done(false));
  sock.once('error', () => done(false));
});

app.listen(PORT, () => console.log(`MKMODZ backend listening on ${PORT}`));
