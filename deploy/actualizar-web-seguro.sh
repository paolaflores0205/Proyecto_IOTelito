#!/usr/bin/env bash
set -euo pipefail
origen=/tmp/taxiweb-verificado.jar
destino=/opt/taxiweb/taxiweb.jar
test -s "$origen"
test -s "$destino"
respaldo="/opt/taxiweb/taxiweb.jar.bak-$(date -u +%Y%m%dT%H%M%SZ)"
sudo cp -p "$destino" "$respaldo"
revertir() {
    echo 'El nuevo artefacto no arranco; restaurando el respaldo.' >&2
    sudo cp -p "$respaldo" "$destino"
    sudo systemctl restart taxiweb
}
trap revertir ERR
sudo install -m 644 "$origen" "$destino"
sudo systemctl restart taxiweb
listo=0
for intento in $(seq 1 45); do
    if curl --silent --fail http://localhost:8081/api/v1/health | grep -q '"ok":true'; then
        listo=1
        break
    fi
    sleep 2
done
test "$listo" = 1
sudo systemctl is-active taxiweb
sha256sum "$destino"
echo "Respaldo: $respaldo"
trap - ERR
