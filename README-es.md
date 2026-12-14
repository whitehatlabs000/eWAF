<div align="center">
  <img src="src/main/webapp/images/favicon-96x96.png" alt="eWAF Logo" width="100"/>
  <h1>eWAF (Web Application Firewall)</h1>
  🔗 <strong><a href="https://ewaf.io"> eWAF.io / unico sitio web</a></strong>
  <p><strong>Enrutamiento Híbrido Inteligente & Seguridad de Grado Empresarial</strong></p>

[![License: AGPL v3](https://img.shields.io/badge/License-AGPL_v3-blue.svg)](https://www.gnu.org/licenses/agpl-3.0)
[![Java: 17](https://img.shields.io/badge/Java-17-orange.svg)](https://www.oracle.com/java/)
[![Docker: Ready](https://img.shields.io/badge/Docker-Ready-2496ED.svg?logo=docker&logoColor=white)](https://www.docker.com/)
[![ModSecurity: v3](https://img.shields.io/badge/ModSecurity-v3-red.svg)](https://github.com/SpiderLabs/ModSecurity)
</div>

---

*🇺🇸 [Read in English](README.md)*

**eWAF** es un Proxy Inverso Híbrido y Web Application Firewall de alto rendimiento. Combina el enrutamiento dinámico inteligente y la inspección de cargas útiles de un Motor Nativo en Java con la fuerza bruta en C++ de NGINX y el conjunto de reglas OWASP ModSecurity Core Rule Set (CRS).

## ✨ Características Principales

* **🛡️ Sistema de Doble Firewall (Dual WAF):** Combina un Firewall Perimetral de alto rendimiento en C++ (NGINX + ModSecurity CRS) para bloquear ataques de inyección, y un Firewall de Lógica Core en Java (Tomcat) para Rate Limiting, Control de Sesiones y Honeypots.
* **🚦 ModSecurity CRS Global e Inteligente:** El WAF de C++ está activo por defecto en la frontera de red (`location /`). Las exclusiones para rutas seguras se autogeneran dinámicamente desde el panel web de Java sin intervención manual.
* **📊 Intercepción de Amenazas "Inception":** Si ModSecurity bloquea un ataque de fuerza bruta o inyección, NGINX no corta la conexión en silencio; redirige la amenaza a un pasillo secreto de Tomcat que anota el ataque en MySQL y aplica un baneo permanente en RAM instantáneo.
* **🔄 Reescritura en Vuelo:** El motor Nativo en Java analiza y manipula cargas JSON y anclajes HTML de forma dinámica para reparar rutas rotas del backend de manera transparente.
* **⚡ Enrutamiento Multimotor:** Dirige tu tráfico a través de motores NATIVE (Tomcat), NGINX (Pasillo rápido `X-Accel-Redirect` para estáticos pesados) o SPRING (Cloud Gateway).

## 🏗️ El Flujo de Arquitectura y los Dos Firewalls

eWAF procesa el tráfico en un modelo de **Control Plane (Java)** y **Data Plane (NGINX)**:

1. **Edge WAF (NGINX - Puerto 8081):** Toda petición de Internet entra por aquí. ModSecurity evalúa el tráfico contra las estrictas reglas de OWASP. Si detecta un ataque (ej. SQLi, XSS), frena el flujo, alerta a Tomcat en segundo plano para el registro de logs, y devuelve un Error 403.
2. **Core WAF (Tomcat - Puerto 8080):** Si el tráfico es limpio, ingresa a Java. Aquí actúan los filtros del propio eWAF y las configuraciones de  `config.properties`.
3. **Orquestador Proxy:** Una vez superadas las barreras, Tomcat delega el tráfico final usando el motor seleccionado (NATIVE, NGINX o SPRING) hacia el servidor/backend de destino.

## 📂 Estructura de Archivos y Configuración Central

La complejidad del ecosistema se gestiona a través de archivos clave y volúmenes compartidos:

*   `WEB-INF/config.properties`: **El Cerebro en Java.** Aquí defines la configuracion de eWAF, diferentes tipos y limites de Rate Limit, Lista Blanca de IPs , rutas de inspeccion
*   `docker-compose.yml`: **La Infraestructura.** Configura los puertos, el enlace a la BD y las variables core de ModSecurity (Define el **Nivel de Paranoia** y tolerancias de anomalía con `PARANOIA=1`, `ANOMALY_INBOUND=5`).
*   `nginx-config/default.conf`: **La Frontera de Red.** Contiene la redirección global a Tomcat, la habilitación de ModSecurity y el bloque `@modsec_block` que captura los bloqueos de modsecurity para enviarlos al registrador de Java para integrarlos con los del eWAF
*   `nginx-config/generated/`: **Volumen Compartido.** Carpeta vital donde el código Java inyecta las reglas de exclusión (`ewaf-modsec-exclusions.conf`) y dispara el `reload.trigger` para que NGINX se actualice solo y en tiempo real.
*   `nginx-config/modsecurity.conf`: **Reglas Custom ModSecurity.** conexión con (`ewaf-modsec-exclusions.conf`) y apartado donde podemos agregar reglas personalizadas para el ModSecurity.
*   `src/main/java/com/ewaf/WafInterceptServlet.java`: **El Registrador.** Un Servlet protegido (`/internal-waf-logger`) que recibe los reportes de bloqueos desde NGINX, registrándolos en el Dashboard de métricas y activando contramedidas.
*   `src/main/webapp/META-INF/context.xml`: **Credenciales DB.** Se usa para definir la conexión a la base de datos establecida en el docker-compose.
---

## 🚀 Guía de Despliegue

### Prerrequisitos
* [Docker & Docker Compose](https://docs.docker.com/get-docker/)
* Java 17 & Maven (Para compilar la aplicación principal)

### Paso 1: Compilar el Núcleo
Antes de levantar los contenedores, empaqueta la aplicación Java usando el Maven Wrapper incluido. Esto generará el archivo `target/eWAF.war` requerido por Tomcat.

**Para Servidores Linux nuevos (Ubuntu/Debian):**
```bash
git clone https://github.com/whitehatlabs000/eWAF.git
cd eWAF
sudo apt update
sudo apt install openjdk-17-jdk -y
chmod +x mvnw
./mvnw clean install
```

**Para Desarrollo Local (Windows/Mac con Java instalado):**
```bash
git clone https://github.com/whitehatlabs000/eWAF.git
cd eWAF
./mvnw clean install
```

### Paso 2: Elige tu Entorno

eWAF está diseñado con un sistema de perfiles híbrido para adaptarse a tu flujo de trabajo.

#### Opción A: Desarrollo Local (Windows / Mac / IDE)
En este modo, Docker ejecuta la infraestructura (MySQL, NGINX, Spring Gateway), pero deja a Tomcat apagado para que puedas correr el código Java directamente desde tu IDE (IntelliJ/Eclipse) para depurar.
```bash
docker compose up -d --build
```
*Ejecuta tu servidor Tomcat desde tu IDE en el puerto `8080`. Se conectará automáticamente al MySQL contenerizado a través del puerto `3308`.*

#### Opción B: Despliegue en Producción (Linux / Servidor)
En este modo, el ecosistema completo (incluyendo el Núcleo Java) se ejecuta contenerizado dentro de la red aislada de Docker.
```bash
docker compose --profile prod up -d --build
```

### Paso 3: Puertos de Acceso y Panel Web
El ecosistema utiliza dos puertos principales por diseño de seguridad:
* **Puerto `8081` (Edge / Acceso Público):** Todo el tráfico normal e interno debe ingresar por aquí. Está protegido por el Nivel 1 (NGINX/ModSecurity) y el Nivel 2 (eWAF-Java).


Una vez desplegado, navega a `http://localhost:8081/login`.
La base de datos se autoconfigura con las siguientes credenciales por defecto:
* **Usuario:** `admin`
* **Contraseña:** `admin`

> ⚠️ **¡Importante para Desarrolladores!** Para evitar que el Firewall te banee permanentemente al realizar pruebas de estrés o inyecciones SQL/XSS, añade la IP real de tu máquina (Ej. `172.19.0.1` en Docker local) a la variable `security.whitelist.ips` dentro del archivo `config.properties`.
> ⚠️ **¡Importante para Desarrolladores!** Si fuiste baneado y no tienes acceso, puedes eliminar tu IP del archivo `blocked-ips.txt` configurado dentro de `config.properties` y reiniciar.
> ⚠️ **¡Importante para Desarrolladores!** Si una ruta está generando muchos logs o falsos positivos, puedes omitirlos configurando su omisión dentro del archivo `config.properties`.
> ⚠️ **¡Importante para Desarrolladores!** Para un despliegue rápido, configura un conector en Cloudflare apuntando a `http://localhost:8081`.

---

## 🛠️ Hoja de Trucos de Administración (Docker)

Gestiona tu despliegue de eWAF usando estos comandos estándar de Docker Compose:

```bash
# Ver logs en tiempo real para todos los servicios
docker compose logs -f

# Ver logs para un motor específico (ej., bloqueos de ModSecurity)
docker compose logs -f nginx

# Reiniciar NGINX para aplicar cambios manuales de reglas sin tirar la BD
docker compose restart nginx

# Detener todo el ecosistema de forma segura
docker compose stop

# Destruir el ecosistema (Mantiene los datos de la base de datos a salvo en volúmenes)
docker compose down

# REINICIO COMPLETO: Destruir ecosistema y borrar volúmenes de BD (PELIGRO: Borra todos los datos)
docker compose down -v
```

---

## 🤝 Contribuciones

Las contribuciones son lo que hace que la comunidad open source sea un lugar tan increíble para aprender, inspirarse y crear.

1. Haz un Fork del Proyecto
2. Crea tu Rama de Característica (`git checkout -b feature/CaracteristicaIncreible`)
3. Haz Commit a tus Cambios (`git commit -m 'Añadir alguna CaracteristicaIncreible'`)
4. Haz Push a la Rama (`git push origin feature/CaracteristicaIncreible`)
5. Abre un Pull Request

## 📝 Licencia

Distribuido bajo la Licencia GNU AGPLv3. Consulta el archivo `LICENSE` para más información.

## Contacto y donaciones

Mail: ezequielmesa@proton.me
BTC: 1LUw27B6wPNibZKrPJGCigV642358rpABg
ETH/ERC20: 0x22a1dd7cd753ba5c52db23d927fc6ded7025579d
