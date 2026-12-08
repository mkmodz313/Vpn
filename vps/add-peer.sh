#!/usr/bin/env bash
# Usage (as root on the VPS):  bash add-peer.sh <PHONE_PUBLIC_KEY> <10.8.0.X>
set -euo pipefail
[ $# -eq 2 ] || { echo "Usage: $0 <phone_public_key> <10.8.0.X>"; exit 1; }
wg set wg0 peer "$1" allowed-ips "$2/32"
wg-quick save wg0
echo "Added. In the dashboard set this server's Client address to $2/32"
