let token = sessionStorage.getItem('t') || '';
let editing = null;
const $ = (id) => document.getElementById(id);
const api = async (m, p, b) => {
  const r = await fetch(p, { method: m, headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + token }, body: b ? JSON.stringify(b) : undefined });
  if (r.status === 401 && p !== '/api/admin/login') { logout(); throw new Error('Session expired'); }
  const j = r.status === 204 ? {} : await r.json();
  if (!r.ok) throw new Error(j.error || r.status);
  return j;
};
function logout() { token = ''; sessionStorage.removeItem('t'); $('panel').hidden = true; $('login').hidden = false; }
function form() {
  return { name: $('f_name').value, country: $('f_country').value, countryCode: $('f_cc').value, city: $('f_city').value,
    host: $('f_host').value, port: $('f_port').value, publicKey: $('f_pub').value, dns: $('f_dns').value,
    clientAddress: $('f_addr').value, healthPort: $('f_hp').value, status: $('f_status').value, enabled: $('f_en').checked };
}
function fill(s) {
  $('f_name').value = s.name; $('f_country').value = s.country; $('f_cc').value = s.countryCode; $('f_city').value = s.city;
  $('f_host').value = s.host; $('f_port').value = s.port; $('f_pub').value = s.publicKey; $('f_dns').value = s.dns;
  $('f_addr').value = s.clientAddress; $('f_hp').value = s.healthPort || 22; $('f_status').value = s.status; $('f_en').checked = s.enabled;
}
function clearForm() { editing = null; fill({ name: '', country: '', countryCode: '', city: '', host: '', port: 51820, publicKey: '', dns: '', clientAddress: '', healthPort: 22, status: 'online', enabled: true }); }
async function refresh() {
  const { servers } = await api('GET', '/api/admin/servers');
  const list = $('list'); list.textContent = '';
  for (const s of servers) {
    const d = document.createElement('div'); d.className = 'card';
    const t = document.createElement('div'); t.textContent = `${s.name} — ${s.city}, ${s.country} (${s.host}:${s.port})`;
    const m = document.createElement('div'); m.className = 'muted'; m.textContent = `status: ${s.status} · ${s.enabled ? 'enabled' : 'disabled'}`;
    const h = document.createElement('span'); h.className = 'muted';
    const btn = (label, fn) => { const b = document.createElement('button'); b.textContent = label; b.onclick = fn; return b; };
    d.append(t, m,
      btn('Edit', () => { editing = s.id; fill(s); scrollTo(0, 0); }),
      btn(s.enabled ? 'Disable' : 'Enable', async () => { await api('PUT', '/api/admin/servers/' + s.id, { enabled: !s.enabled }); refresh(); }),
      btn('Health', async () => { h.textContent = ' …'; try { const r = await api('GET', `/api/admin/servers/${s.id}/health`); h.textContent = r.reachable ? ` reachable (${r.ms} ms)` : ' unreachable'; } catch (e) { h.textContent = ' ' + e.message; } }),
      btn('Delete', async () => { if (confirm('Delete ' + s.name + '?')) { await api('DELETE', '/api/admin/servers/' + s.id); refresh(); } }),
      h);
    list.append(d);
  }
}
async function show() { $('login').hidden = true; $('panel').hidden = false; clearForm(); await refresh(); }
$('loginBtn').onclick = async () => {
  try { const r = await api('POST', '/api/admin/login', { username: $('u').value, password: $('p').value }); token = r.token; sessionStorage.setItem('t', token); $('p').value = ''; $('lerr').textContent = ''; show(); }
  catch (e) { $('lerr').textContent = e.message; }
};
$('saveBtn').onclick = async () => {
  try { await api(editing ? 'PUT' : 'POST', '/api/admin/servers' + (editing ? '/' + editing : ''), form()); $('serr').textContent = ''; clearForm(); refresh(); }
  catch (e) { $('serr').textContent = e.message; }
};
$('clearBtn').onclick = clearForm;
$('logout').onclick = logout;
if (token) show().catch(logout);
