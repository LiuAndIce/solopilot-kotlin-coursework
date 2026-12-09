#!/bin/sh
set -eu
cd /opt/speakmate-v2
live=/etc/nginx/conf.d/solopilot.qirin.love.conf
backup=/opt/speakmate-v2/nginx-before-$(date +%s).conf
cp -p "$live" "$backup"
install -m 644 practice.html practice.js /var/www/solopilot/
install -m 644 solopilot.nginx.conf "$live"
if nginx -t && systemctl reload nginx; then
    curl -fsS http://127.0.0.1:18773/api/health
else
    cp -p "$backup" "$live"
    exit 1
fi
