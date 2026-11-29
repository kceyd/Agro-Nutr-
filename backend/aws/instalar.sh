#!/usr/bin/env bash
# Instala Docker y levanta los 3 microservicios + MySQL en una instancia EC2.
# Sirve para Ubuntu 22.04/24.04 y Amazon Linux 2023. Se puede volver a ejecutar sin problema
# (por ejemplo, para desplegar una versión nueva del código): no borra datos ni cambia las claves.
#
# Uso, dentro de la carpeta backend/ copiada al servidor:
#   sudo bash aws/instalar.sh
set -euo pipefail

if [[ $EUID -ne 0 ]]; then
  echo "Ejecuta este script con sudo: sudo bash aws/instalar.sh" >&2
  exit 1
fi

# Carpeta backend/ (la que contiene docker-compose.aws.yml), sin importar desde dónde se llame.
BACKEND_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$BACKEND_DIR"
COMPOSE=(docker compose -f docker-compose.aws.yml --env-file .env)
COMPOSE_VERSION="v2.29.7"   # solo se usa en Amazon Linux, que no trae el plugin de Compose

paso() { echo; echo "==> $*"; }

# ---------- 1. Docker ----------
if ! command -v docker >/dev/null 2>&1; then
  paso "Instalando Docker"
  . /etc/os-release
  case "$ID" in
    ubuntu|debian)
      apt-get update -y
      apt-get install -y docker.io docker-compose-v2 openssl
      ;;
    amzn)
      dnf install -y docker openssl
      ;;
    *)
      echo "Sistema no soportado: $ID. Usa Ubuntu o Amazon Linux 2023." >&2
      exit 1
      ;;
  esac
  systemctl enable --now docker
fi

if ! docker compose version >/dev/null 2>&1; then
  paso "Instalando Docker Compose $COMPOSE_VERSION"
  mkdir -p /usr/local/lib/docker/cli-plugins
  curl -fsSL "https://github.com/docker/compose/releases/download/${COMPOSE_VERSION}/docker-compose-linux-$(uname -m)" \
    -o /usr/local/lib/docker/cli-plugins/docker-compose
  chmod +x /usr/local/lib/docker/cli-plugins/docker-compose
fi
systemctl enable --now docker >/dev/null 2>&1 || true

# Permite usar docker sin sudo al usuario que llamó al script (ubuntu / ec2-user).
if [[ -n "${SUDO_USER:-}" ]]; then
  usermod -aG docker "$SUDO_USER" || true
fi

# ---------- 2. Swap si la instancia tiene menos de 2 GB (por ejemplo t2.micro / t3.micro) ----------
MEM_MB=$(awk '/MemTotal/ {print int($2/1024)}' /proc/meminfo)
if [[ $MEM_MB -lt 1900 ]] && ! swapon --show | grep -q '/swapfile'; then
  paso "La instancia tiene ${MEM_MB} MB de RAM: creando 2 GB de swap"
  fallocate -l 2G /swapfile || dd if=/dev/zero of=/swapfile bs=1M count=2048
  chmod 600 /swapfile
  mkswap /swapfile
  swapon /swapfile
  grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

# ---------- 3. Claves (.env) ----------
if [[ ! -f .env ]]; then
  paso "Creando .env con claves al azar"
  clave() { openssl rand -hex 16; }
  cat > .env <<EOF
MYSQL_ROOT_PASSWORD=$(clave)
PREDIOS_DB_PASSWORD=$(clave)
USUARIOS_DB_PASSWORD=$(clave)
MEDICIONES_DB_PASSWORD=$(clave)
DEMO_USUARIOS=true
EOF
  chmod 600 .env
else
  paso "Se mantiene el .env existente (las claves de MySQL no se pueden cambiar con la base ya creada)"
fi

# ---------- 4. Construir y levantar ----------
# Se construye un servicio a la vez para no agotar la memoria con 3 compilaciones de Maven en paralelo.
for servicio in predios-service usuarios-service mediciones-service; do
  paso "Construyendo $servicio"
  "${COMPOSE[@]}" build "$servicio"
done

paso "Levantando los contenedores"
"${COMPOSE[@]}" up -d

# ---------- 5. Esperar a que respondan ----------
paso "Esperando a que los servicios respondan (puede tardar 1-2 minutos)"
for puerto in 8081 8082 8083; do
  for _ in $(seq 1 60); do
    if curl -fs -o /dev/null "http://localhost:${puerto}/v3/api-docs"; then
      echo "   puerto ${puerto}: OK"
      continue 2
    fi
    sleep 3
  done
  echo "   puerto ${puerto}: no responde. Revisa: sudo ${COMPOSE[*]} logs" >&2
done

# IP pública desde el servicio de metadatos de EC2 (IMDSv2).
TOKEN=$(curl -fs -X PUT "http://169.254.169.254/latest/api/token" \
  -H "X-aws-ec2-metadata-token-ttl-seconds: 60" 2>/dev/null || true)
IP=$(curl -fs -H "X-aws-ec2-metadata-token: ${TOKEN}" \
  "http://169.254.169.254/latest/meta-data/public-ipv4" 2>/dev/null || echo "<IP pública de la instancia>")

cat <<EOF

Listo. Desde tu PC:
  Swagger:     http://${IP}:8081/swagger-ui.html  (8082 usuarios, 8083 mediciones)
  Prueba:      bash probar.sh ${IP}
  En la app:   backend.host=${IP}   (en local.properties) y vuelve a generar el APK.

Ver estado:    sudo ${COMPOSE[*]} ps
Ver logs:      sudo ${COMPOSE[*]} logs -f
Apagar:        sudo ${COMPOSE[*]} down      (agrega -v para BORRAR los datos)
EOF
