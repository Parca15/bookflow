#!/usr/bin/env bash
# Restaura una copia cifrada de BookFlow en una base PostgreSQL.
#
# Uso:
#   scripts/db/restore-backup.sh <archivo.dump.gpg | s3://bucket/ruta/archivo.dump.gpg> <URL_DESTINO>
#
# Ejemplos:
#   # Restaurar desde Oracle Object Storage a una rama nueva de Neon
#   scripts/db/restore-backup.sh s3://bookflow-backups/daily/bookflow-2026-12-09T080000Z.dump.gpg \
#     "postgresql://neondb_owner:...@ep-xxx.us-east-2.aws.neon.tech/neondb?sslmode=require"
#
#   # Restaurar un archivo descargado a un Postgres local (docker compose)
#   scripts/db/restore-backup.sh ./bookflow-2026-12-09T080000Z.dump.gpg \
#     "postgresql://bookflow:bookflow123@localhost:5432/bookflow"
#
# Variables de entorno:
#   BACKUP_PASSPHRASE   la frase usada para cifrar (si no está, gpg la pide)
#   Para rutas s3:// además: AWS_ACCESS_KEY_ID, AWS_SECRET_ACCESS_KEY,
#   AWS_DEFAULT_REGION y S3_ENDPOINT (los mismos valores de los secrets OCI_S3_*).
#
# Requiere: gpg, pg_restore (misma versión mayor que la copia o más nueva) y,
# para s3://, la CLI de AWS.
set -euo pipefail

if [ $# -ne 2 ]; then
  sed -n '2,22p' "$0" | sed 's/^# \{0,1\}//'
  exit 1
fi

src=$1
target=$2
workdir=$(mktemp -d)
trap 'rm -rf "$workdir"' EXIT

if [[ "$src" == s3://* ]]; then
  : "${S3_ENDPOINT:?Define S3_ENDPOINT (https://<namespace>.compat.objectstorage.<region>.oraclecloud.com)}"
  export AWS_REQUEST_CHECKSUM_CALCULATION=when_required
  export AWS_RESPONSE_CHECKSUM_VALIDATION=when_required
  echo "Descargando $src ..."
  aws s3 cp --endpoint-url "$S3_ENDPOINT" --only-show-errors "$src" "$workdir/backup.gpg"
  if aws s3 cp --endpoint-url "$S3_ENDPOINT" --only-show-errors "$src.sha256" "$workdir/backup.sha256" 2>/dev/null; then
    expected=$(awk '{print $1}' "$workdir/backup.sha256")
    actual=$(sha256sum "$workdir/backup.gpg" | awk '{print $1}')
    [ "$expected" = "$actual" ] || { echo "El checksum no coincide, la copia está dañada" >&2; exit 1; }
    echo "Checksum correcto."
  fi
else
  cp "$src" "$workdir/backup.gpg"
fi

echo "Descifrando ..."
if [ -n "${BACKUP_PASSPHRASE:-}" ]; then
  gpg --batch --yes --quiet --pinentry-mode loopback --passphrase-fd 3 \
    --output "$workdir/backup.dump" --decrypt "$workdir/backup.gpg" 3<<< "$BACKUP_PASSPHRASE"
else
  gpg --quiet --output "$workdir/backup.dump" --decrypt "$workdir/backup.gpg"
fi

echo "Contenido de la copia:"
pg_restore --list "$workdir/backup.dump" | grep -E '^;' | head -n 12

host=$(sed -E 's#^[a-z]+://([^:@/]+(:[^@/]*)?@)?([^/:?]+).*#\3#' <<< "$target")
echo
echo "Se va a restaurar en: $host"
echo "Los objetos que ya existan con el mismo nombre se BORRARÁN y se recrearán (--clean)."
read -r -p "Escribe RESTAURAR para continuar: " answer
[ "$answer" = "RESTAURAR" ] || { echo "Cancelado."; exit 1; }

pg_restore --dbname="$target" --clean --if-exists --no-owner --no-privileges \
  --single-transaction --exit-on-error "$workdir/backup.dump"

echo "Restauración terminada."
