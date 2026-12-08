# MKMODZ VPN

Android WireGuard VPN client (Kotlin, Jetpack Compose, Material 3) in black and gold, plus a small self-hosted backend with an admin dashboard.
Package `com.mkmodz.vpn` · version 1.0.0 · min Android 8.0 (API 26).

**Status:** this project was written without being able to run a Gradle build in the authoring environment. The first GitHub Actions run is the real compile check. If it fails, open the failed step's log and fix the line it names, or send me the log.

## How it works

| Part | Implementation |
|---|---|
| Tunnel | Official `com.wireguard.android:tunnel` (`GoBackend`, runs in the library's own `VpnService`) |
| Keys | Device WireGuard keypair generated on the phone; private key encrypted with an Android Keystore AES-256-GCM key |
| Mode A, my servers | App downloads your server list from your backend over HTTPS (`x-access-code` header) |
| Mode B, providers | `ProviderAdapter` interface. Built-in adapter imports `.conf` files your provider lets you use in any WireGuard client. No provider APIs are invented; add an adapter only for a provider that documents an API |
| Admin | `backend/`: Node/Express, bcrypt login, JWT (role `admin`), rate limiting, web dashboard at `/admin.html`. No admin credentials exist in the APK |
| Status, speed, IP | Real: byte counters from the WireGuard backend, public IP fetched from `api.ipify.org` over HTTPS, ping is ICMP and shows `—` if the host does not answer |
| Leak protection | Peer `AllowedIPs = 0.0.0.0/0, ::/0` (IPv4 and IPv6 both tunneled), DNS set inside the tunnel config |
| Kill switch | Android's own Always-on VPN + "Block connections without VPN" (button in Settings opens it) |
| Reconnect | Retries with backoff on stalls and when a network returns |

Known limits: session byte totals reset on each connection; a stall is detected only if the server never answers after connecting; Room is not used (settings live in SharedPreferences).

## 1. WireGuard server (your VPS)

Ubuntu 22.04/24.04 VPS with a public IP, UDP 51820 open.

```bash
sudo apt update && sudo apt install -y wireguard
wg genkey | sudo tee /etc/wireguard/server.key | wg pubkey | sudo tee /etc/wireguard/server.pub
sudo sysctl -w net.ipv4.ip_forward=1 && echo 'net.ipv4.ip_forward=1' | sudo tee /etc/sysctl.d/99-wg.conf
IFACE=$(ip route show default | awk '{print $5}')   # e.g. eth0
sudo tee /etc/wireguard/wg0.conf >/dev/null <<CONF
[Interface]
Address = 10.8.0.1/24
ListenPort = 51820
PrivateKey = $(sudo cat /etc/wireguard/server.key)
PostUp = iptables -t nat -A POSTROUTING -s 10.8.0.0/24 -o $IFACE -j MASQUERADE; iptables -A FORWARD -i wg0 -j ACCEPT; iptables -A FORWARD -o wg0 -j ACCEPT
PostDown = iptables -t nat -D POSTROUTING -s 10.8.0.0/24 -o $IFACE -j MASQUERADE; iptables -D FORWARD -i wg0 -j ACCEPT; iptables -D FORWARD -o wg0 -j ACCEPT
CONF
sudo chmod 600 /etc/wireguard/wg0.conf
sudo systemctl enable --now wg-quick@wg0
cat /etc/wireguard/server.pub     # <- server public key for the dashboard
```

**Add a phone as a peer:** in the app open Settings and copy "This device's WireGuard public key", then on the server:

```bash
sudo wg set wg0 peer <PHONE_PUBLIC_KEY> allowed-ips 10.8.0.2/32
sudo wg-quick save wg0
```

Use a different `10.8.0.x/32` per device. Put that address in the dashboard as the server's "Client address". IPv6 inside the tunnel is optional; without a server-side IPv6 route, IPv6 is simply dropped (no leak).

## 2. Backend + admin dashboard

Needs Node 18+ and HTTPS (the app refuses plain `http://`). Run it on the same or another VPS.

```bash
cd backend && npm install
cp .env.example .env
npm run hash -- 'your-strong-password'     # paste output into ADMIN_PASSWORD_HASH
openssl rand -hex 32                       # JWT_SECRET
openssl rand -hex 16                       # APP_ACCESS_CODE
set -a; . ./.env; set +a; npm start        # listens on :3000
```

HTTPS with Caddy (auto certificates; point a DNS name at the VPS first):

```bash
sudo apt install -y caddy
echo 'vpn-admin.example.com { reverse_proxy 127.0.0.1:3000 }' | sudo tee /etc/caddy/Caddyfile
sudo systemctl reload caddy
```

Open `https://vpn-admin.example.com/admin.html`, sign in, and add servers (name, country, 2-letter code, city, host, port, server public key, DNS, client address, status). Enable/disable, edit, delete, and "Health" (TCP reachability check on port 22 by default) are on each card.

In the app: Settings → Backend URL = `https://vpn-admin.example.com`, Access code = your `APP_ACCESS_CODE` → Save.

## 3. Provider mode (Mode B)

Only providers that let you use their WireGuard configs in third-party clients work. Download a `.conf` from your provider account, then Servers → Provider → Import (paste or open file). The config is validated by the real WireGuard parser and stored encrypted. To add an API-based provider, implement `ProviderAdapter` in `data/ProviderAdapter.kt` against that provider's documented API and register it in `Providers.all`.

## 4. Upload to GitHub (from Android with Termux)

```bash
pkg install -y git unzip
termux-setup-storage
cd ~ && unzip /sdcard/Download/MKMODZ-VPN.zip && cd mkmodz-vpn
git init && git add . && git commit -m "MKMODZ VPN 1.0.0"
git branch -M main
git remote add origin https://github.com/<you>/<repo>.git
git push -u origin main      # username = GitHub user, password = a personal access token (repo scope)
```

Adjust the zip path to wherever you saved it. Never paste the token into chats or commit it.

## 5. Build the APK on GitHub

Pushing to `main` starts **Actions → Build APK** (or run it manually via *Run workflow*). When it is green, open the run and download the artifact **mkmodz-vpn-debug-apk** (a zip containing `app-debug.apk`). It uses JDK 17, Gradle 8.9, and AGP 8.5.2. No secrets are required for the debug build. For a signed release later, store the keystore as a GitHub Secret and never commit it.

## 6. Install the APK

Unzip the artifact on your phone, tap `app-debug.apk`, allow "Install unknown apps" for your file manager or browser, install, open MKMODZ VPN, and approve Android's VPN permission on first connect. Optional: Android Settings → Network → VPN → MKMODZ VPN gear → Always-on VPN.

## What you must supply

A VPS with a public IP (WireGuard), a domain name for the backend's HTTPS, and your own admin password, JWT secret and access code. Nothing here ships with working servers.
