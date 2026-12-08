#!/usr/bin/env bash
# Run as root on a fresh Ubuntu 22.04/24.04 VPS:  bash setup-wireguard.sh
# Installs WireGuard, enables NAT, opens UDP 51820, prints the server public key.
set -euo pipefail
[ "$(id -u)" = 0 ] || { echo "Run as root (sudo -i)"; exit 1; }
apt-get update -y && apt-get install -y wireguard iptables
umask 077
[ -f /etc/wireguard/server.key ] || wg genkey | tee /etc/wireguard/server.key | wg pubkey > /etc/wireguard/server.pub
echo 'net.ipv4.ip_forward=1' > /etc/sysctl.d/99-wg.conf
echo 'net.ipv6.conf.all.forwarding=1' >> /etc/sysctl.d/99-wg.conf
sysctl --system >/dev/null
IFACE=$(ip route show default | awk '{print $5; exit}')
cat > /etc/wireguard/wg0.conf <<CONF
[Interface]
Address = 10.8.0.1/24
ListenPort = 51820
PrivateKey = $(cat /etc/wireguard/server.key)
PostUp = iptables -t nat -A POSTROUTING -s 10.8.0.0/24 -o $IFACE -j MASQUERADE; iptables -A FORWARD -i wg0 -j ACCEPT; iptables -A FORWARD -o wg0 -j ACCEPT
PostDown = iptables -t nat -D POSTROUTING -s 10.8.0.0/24 -o $IFACE -j MASQUERADE; iptables -D FORWARD -i wg0 -j ACCEPT; iptables -D FORWARD -o wg0 -j ACCEPT
CONF
command -v ufw >/dev/null && ufw allow 51820/udp || true
systemctl enable --now wg-quick@wg0
echo
echo "Server public key (paste into the admin dashboard):"
cat /etc/wireguard/server.pub
echo "Server public IP: $(curl -s https://api.ipify.org || echo unknown)"
echo "Also open UDP 51820 in your VPS provider's firewall panel if it has one."
