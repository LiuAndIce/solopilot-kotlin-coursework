#!/bin/sh
set -eu
root=/opt/speakmate-v2
stage=$(pwd -P)
case "$stage" in "$root"/release-*) ;; *) exit 2 ;; esac
backup=$(mktemp -d "$stage/previous-XXXXXXXX")
old=speakmate-api-before-$(date +%s)
for file in practice.html practice.js solopilot.nginx.conf speech.py; do cp -p "$root/$file" "$backup/$file"; done
cp -p "$root/lib/speakmate-service.jar" "$backup/"
cd "$root"
docker stop speakmate-api-v2 >/dev/null
docker rename speakmate-api-v2 "$old"
rollback() {
    docker rm -f speakmate-api-v2 >/dev/null 2>&1 || true
    cp "$backup/speakmate-service.jar" lib/
    for file in practice.html practice.js solopilot.nginx.conf speech.py; do cp "$backup/$file" "$file"; done
    docker rename "$old" speakmate-api-v2
    docker start speakmate-api-v2 >/dev/null
    docker restart speakmate-phones-v2 >/dev/null
    sh publish-site.sh
}
trap 'rollback' EXIT
for file in practice.html practice.js solopilot.nginx.conf speech.py; do cp "$stage/$file" "$file"; done
install -m 644 "$stage/speakmate-service.jar" lib/speakmate-service.jar
docker run -d --name speakmate-api-v2 --restart unless-stopped --read-only --user 65534 --pids-limit 64 --memory 98m --cpus 0.5 --tmpfs /tmp:size=4m -v "$root/lib:/srv/lib:ro" --env-file "$root/provider.env" -e ENABLE_SILICONFLOW_FREE_MODELS=true -p 127.0.0.1:18773:18773 public.ecr.aws/docker/library/eclipse-temurin:17-jre-alpine java -Xms8m -Xmx32m -Xss384k -XX:+UseSerialGC -XX:ActiveProcessorCount=1 -cp '/srv/lib/*' PracticeKt >/dev/null
docker restart speakmate-phones-v2 >/dev/null
for attempt in 1 2 3 4 5 6 7 8 9 10; do
    if curl -fsS --max-time 2 http://127.0.0.1:18773/api/health; then break; fi
    sleep 1
done
ready=false
for attempt in 1 2 3 4 5 6 7 8 9 10; do
    if curl -fsS --max-time 8 -H 'Origin: https://solopilot.qirin.love' -H 'Content-Type: application/json' -d '{"text":"rice"}' http://127.0.0.1:18774/api/speak -o "$stage/voice-check.wav" && test "$(head -c4 "$stage/voice-check.wav")" = RIFF; then ready=true; break; fi
    sleep 1
done
test "$ready" = true
sh publish-site.sh
trap - EXIT
