# Desplegar el backend en Oracle Cloud Always Free

El backend corre en una VM ARM gratuita de Oracle que nunca se apaga. Caddy pone HTTPS
automático delante de Spring Boot. La base de datos sigue en Neon y el frontend en Cloudflare.

```
Cloudflare (frontend) ──HTTPS──> Caddy :443 ──> bookflow-api :8080 ──> Neon (Postgres)
                                 └──────── VM Oracle (Docker) ────────┘
```

Límites del plan Always Free (diciembre 2026): hasta 2 OCPU y 12 GB de RAM en Ampere A1,
200 GB de disco y 10 TB de tráfico al mes. Oracle puede reclamar una VM que pase 7 días
con CPU, red y RAM por debajo del 20%; con 1 OCPU / 6 GB y el JVM usando ~1.5 GB eso no
debería pasar, pero pasar la cuenta a Pay As You Go (sigue siendo gratis si no te sales
de los límites) elimina ese riesgo.

## 1. Crear la cuenta

1. Regístrate en <https://www.oracle.com/cloud/free/>. Pide tarjeta para verificar
   identidad; no cobra mientras uses recursos "Always Free".
2. Elige bien la **región de inicio** (home region): no se puede cambiar y las VMs
   gratis solo se crean ahí. Para usuarios en Latinoamérica, `Bogotá`, `São Paulo`,
   `Querétaro` o `Ashburn` (cerca de Neon en us-east) son buenas opciones.

## 2. Crear la VM

1. Menú → **Compute → Instances → Create instance**.
2. **Image**: Canonical Ubuntu 24.04. **Shape**: `VM.Standard.A1.Flex` (Ampere),
   1 OCPU y 6 GB (o 2 OCPU y 12 GB). Debe aparecer la etiqueta *Always Free-eligible*.
3. **Networking**: deja que cree una VCN nueva con subred pública y *Assign a public IPv4 address*.
4. **SSH keys**: descarga la llave privada (o sube tu llave pública).
5. Crear. Si sale *Out of host capacity*, prueba otro *Availability Domain* o reintenta
   más tarde; es normal en el plan gratis.
6. Apunta la **IP pública** de la instancia.

## 3. Abrir los puertos 80 y 443 en Oracle

Instancia → **Subnet** → **Security Lists** → *Default Security List* → **Add Ingress Rules**:

| Source CIDR | Protocol | Destination port |
|-------------|----------|------------------|
| 0.0.0.0/0   | TCP      | 80               |
| 0.0.0.0/0   | TCP      | 443              |

## 4. Preparar la VM

```bash
ssh -i tu-llave.key ubuntu@<IP_PUBLICA>
git clone https://github.com/Parca15/bookflow.git
cd bookflow
bash deploy/oracle/setup-vm.sh   # instala Docker y abre 80/443 en iptables
exit                             # vuelve a entrar para usar docker sin sudo
```

## 5. Configurar y arrancar

```bash
ssh -i tu-llave.key ubuntu@<IP_PUBLICA>
cd bookflow/deploy/oracle
cp .env.example .env
nano .env
```

- `API_DOMAIN`: si no tienes dominio, usa sslip.io con tu IP con guiones, por ejemplo
  `api.143-47-10-20.sslip.io`. Si tienes dominio, crea un registro A apuntando a la IP
  (en Cloudflare, con la nube gris / *DNS only*).
- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`: los de Neon.
- `JWT_SECRET`: mínimo 32 caracteres.
- `CORS_ORIGINS`: la URL del frontend en Cloudflare.

```bash
docker compose up -d --build
docker compose logs -f backend      # espera "Started BookflowApplication"
curl https://$API_DOMAIN/actuator/health   # -> {"status":"UP"}
```

La primera compilación tarda unos minutos. Caddy saca el certificado HTTPS solo.

## 6. Apuntar el frontend a la nueva API

En Cloudflare, cambia la variable de build `VITE_API_URL` a `https://<API_DOMAIN>` y
vuelve a desplegar el frontend.

## 7. Actualizar después de un cambio

```bash
cd ~/bookflow && git pull
cd deploy/oracle && docker compose up -d --build
docker image prune -f
```

Los contenedores tienen `restart: unless-stopped`, así que vuelven solos si la VM se reinicia.

## 8. Apagar Render

Cuando la API en Oracle responda bien y el frontend ya la use, suspende o borra el
servicio `bookflow-api` en Render.
