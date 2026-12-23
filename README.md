# NavBLOK

<p align="center"><img src="screenshots/navblok-logo.png" width="160" alt="Logo de NavBLOK"></p>

Navegador sin anuncios y descargador de videos, gratis, además de
bloqueador de anuncios y rastreadores para todo el teléfono usando una
VPN local que solo filtra consultas DNS. Ligera (menos de 1 MB), sin
cuentas, sin suscripción, sin pagos y sin enviar tu tráfico a ningún
servidor.

**Autor:** Edgar Giovani Escamilla · Proyecto personal en desarrollo · Versión 2.7

## La historia del proyecto

Hola, soy Edgar. Este proyecto surgió porque no me gustaban los anuncios
que me salían en el teléfono, así que decidí hacer mi propia app para
bloquearlos. Es un proyecto personal en desarrollo; agradezco tu apoyo
probándola, tu opinión me ayuda a mejorarla.

Sígueme en Instagram: [@_egxgio](https://www.instagram.com/_egxgio)

> Antes se llamaba EGX Sin Anuncios y después **BLOK by EGX**; desde la
> v2.6.1 es **NavBLOK**, porque ya es navegador y descargador de videos
> además de bloqueador. Logo: escudo dorado con la letra N.

| La app | Prueba de bloqueo |
|---|---|
| ![NavBLOK](screenshots/navblok-v261-vista-previa.png) | ![Prueba: 97% bloqueado](screenshots/prueba-97.png) |

## Resultado de la prueba

En [adblock.turtlecute.org](https://adblock.turtlecute.org), con la app
encendida en un HONOR Magic8 Lite:

- **97% bloqueado: 126 de 130** comprobaciones.
- Los 4 restantes son pruebas cosméticas y de scripts, que solo puede pasar
  una extensión de navegador. El 97% es el techo posible para un bloqueador
  por DNS en esa prueba.

## Características

- **Fácil de usar desde la primera vez**: bienvenida de una sola pantalla,
  permiso explicado en palabras simples y pantalla principal con solo el
  estado (Bloqueando / Apagado / En pausa), el botón grande, la pausa de
  5 minutos y el contador. Lo avanzado vive en Registro y Ajustes.
- Contadores de bloqueados (hoy, últimos 7 días y total), top de dominios
  bloqueados y registro en vivo de consultas permitidas y bloqueadas,
  con buscador. Botón **Reiniciar contador** en Ajustes para ponerlos en
  cero cuando quieras, sin tocar tus ajustes.
- **Listas que se actualizan solas**: actualización automática semanal
  (OISD small + StevenBlack + lista propia) y botón para actualizar al
  momento, con fecha y total de dominios. Si la descarga falla, se
  conserva la lista anterior.
- **Lista blanca editable**: dominios que nunca se bloquean.
- **Apps excluidas del filtro**: elige qué apps no pasan por el bloqueador,
  útil si alguna se rompe.
- Servidor DNS a elegir: Cloudflare, Google o Quad9.
- Encendido automático al reiniciar el teléfono (opcional) y widget de
  pantalla de inicio con estado y contador.
- Lista de bloqueo de **114,937 dominios** de anuncios y rastreadores,
  con bloqueo por sufijo (si `doubleclick.net` está en la lista,
  `ads.doubleclick.net` también cae).
- Aviso en pantalla solo si hay un servidor especificado en DNS privado,
  porque ese modo sí se salta el filtro (en Automático el bloqueo funciona).
- Botón para permitir la ejecución en segundo plano, para que el sistema
  no mate el servicio.
- Diseño negro con dorado, en español. Sin librerías externas: solo el
  framework de Android.
- **Navegador integrado 100% gratis, sin pagos ni anuncios propios**:
  barra de dirección/búsqueda, atrás/adelante/recargar y la misma lista
  de bloqueo dentro de las páginas (los anuncios y rastreadores no
  cargan), con contador de bloqueados en el navegador.
- **Modo privado y buscador a elegir**: botón de modo privado que no
  guarda historial, cookies ni caché y borra todo al salir; buscador
  DuckDuckGo, Google o Bing en Ajustes; botón para borrar datos del
  navegador. Anti-rastreo con la lista de bloqueo y cookies de
  terceros apagadas.
- **Descargar videos con enlace directo**: pega un enlace mp4/webm
  público, o comparte el video desde otra app y elige **NavBLOK** en el
  menú Compartir; se guarda solo en Descargas. Sin sesión, sin
  historias privadas y sin saltar protecciones: si el enlace de una
  red social no deja descargar directo, la app lo dice en simple.

## Cómo funciona

La app crea una VPN local con `VpnService`, pero con una ruta muy
específica: **solo intercepta las consultas DNS** (UDP 53, IPv4 e IPv6,
incluidas las dirigidas a DNS públicos conocidos como 8.8.8.8 o 1.1.1.1).
El resto del tráfico no pasa por la VPN.

Para cada consulta:

1. Si el dominio está en la lista de bloqueo, responde `NXDOMAIN` al
   instante y el anuncio nunca carga.
2. Si no está, reenvía la consulta al DNS elegido (Cloudflare, Google o Quad9) y devuelve
   la respuesta. Las respuestas truncadas se repiten por TCP para no dejar
   ninguna app sin resolver.

Nada sale a un servidor propio: todo el filtrado ocurre dentro del teléfono.

La lista (`assets/blocklist.txt`) es la fusión de
[StevenBlack/hosts](https://github.com/StevenBlack/hosts) +
[OISD small](https://oisd.nl) + una lista suplementaria propia
(`extra-blocklist.txt`), deduplicada y podada con `merge_lists.py`.

## Limitaciones honestas

- No quita los anuncios de YouTube ni de Instagram: salen desde sus propios
  dominios, igual que el contenido.
- Android permite una sola VPN activa a la vez: no puede ir junto con otra
  VPN (Proton, WARP, etc.).
- Si el DNS privado del sistema está activado, Android lo usa en vez del
  DNS de la VPN y el filtro se salta. La app lo detecta y avisa; la solución
  es poner el DNS privado en **Automático** mientras la app esté encendida.
- Apps con DNS cifrado propio (DoH/DoT) pueden escaparse del filtro.
- No es una VPN de otro país: la VPN local solo filtra DNS dentro del
  teléfono, tu IP pública no cambia. Tampoco acepta extensiones de
  Chrome ni trae funciones de IA.
- La lista es fija en cada versión; actualizarla es recompilar.

## Instalar el APK

1. Descarga `EGX.apk` y ábrelo en tu teléfono Android (8.0 o superior).
2. Android avisará que es una instalación fuera de Play Store y Play
   Protect puede decir "app desconocida": toca **Instalar de todas formas**.
   Es normal en una app que no está publicada en la tienda.
3. Abre NavBLOK, toca **ENCENDER** y acepta el permiso de VPN y
   el de notificaciones.
4. Usa tus apps y juegos: el contador y la lista de bloqueados deben subir.

## Compilar desde el código

Requisitos: JDK 17 y Android SDK con platform `android-34` y
build-tools `34.0.0`. No usa Gradle; compila directo con
`aapt2 + javac + d8 + zipalign + apksigner`.

```bash
export JAVA_HOME=/ruta/a/jdk17
export ANDROID_HOME=/ruta/a/android-sdk
./build.sh
```

El resultado es `EGX.apk` en la raíz del proyecto. La firma usa un
`debug.keystore` **local** que el script genera si no existe; ese archivo
está en `.gitignore` y nunca debe subirse al repositorio. Si compilas tu
propia copia, Android la tratará como una app distinta a efectos de
actualización, porque la llave de firma será otra.

Para regenerar la lista de bloqueo:

```bash
python3 merge_lists.py            # lista actual + extra-blocklist.txt
python3 merge_lists.py oisd.txt   # además fusiona OISD small (domainswild)
```

## Estructura del proyecto

```
├── AndroidManifest.xml
├── assets/blocklist.txt        # 114,937 dominios bloqueados
├── extra-blocklist.txt         # lista suplementaria propia
├── merge_lists.py              # fusiona y poda las listas
├── build.sh                    # compila y firma el APK
├── res/                        # ícono vectorial (escudo dorado)
├── screenshots/
└── src/com/egxgio/sinanuncios/
    ├── MainActivity.java       # pantalla principal
    ├── AdBlockVpnService.java  # VPN local y filtro DNS
    ├── BlockList.java          # carga y búsqueda en la lista
    └── Stats.java              # contadores y últimos bloqueados
```

- Paquete: `com.egxgio.sinanuncios`
- minSdk 26 (Android 8.0) · targetSdk 34
- Lenguaje: Java, Android SDK (`VpnService`)

## Autor

**Edgar Giovani Escamilla** — proyecto personal en desarrollo.

## Licencia

MIT. Ver [LICENSE](LICENSE). Las listas de dominios provienen de
StevenBlack/hosts y OISD, cada una con su propia licencia.

---

## English summary

NavBLOK is a lightweight Android ad-free browser, video downloader and
ad/tracker blocker by Edgar Giovani Escamilla. It is completely free,
with no payments. It runs a local `VpnService` that intercepts only
DNS queries: known ad/tracker domains (114,937 in the bundled list) get an
instant `NXDOMAIN`, everything else is forwarded to 1.1.1.1. No account, no
server, no traffic leaves the phone. In the adblock.turtlecute.org test it
blocked 126 of 130 checks (97%), the ceiling for DNS-only blocking. It
cannot remove YouTube/Instagram ads, and Android's private DNS or in-app
encrypted DNS can bypass the filter. Build with JDK 17 + Android SDK 34 via
`./build.sh` (no Gradle). MIT licensed.

## Novedades v2.7 (complementos propios del navegador)

Nueva sección **Complementos de NavBLOK** en el navegador: poderes
extra hechos en la app, gratis, sin tienda y sin extensiones de
Chrome. Modo oscuro en páginas (reversible), quitar huecos de
anuncios bloqueados, velocidad de video 1x/1.5x/2x, traducir la
página a español con el traductor web público de Google (la dirección
se manda a ese traductor; páginas con sesión pueden no traducirse) y
lector limpio que muestra solo el texto del artículo en negro/dorado.
Los interruptores se guardan y se aplican al cargar cada página.
Scripts propios fijos, sin código remoto arbitrario. Tests de lógica:
100.

## Novedades v2.6.1 (nuevo nombre: NavBLOK)

La app se renombró a **NavBLOK**, sin EGX en el nombre: navegador sin
anuncios y descargador de videos, gratis, además de bloqueador de
anuncios para todo el teléfono. Nombre nuevo en lanzador, título,
bienvenida, notificación, sesión VPN, widget, menú Compartir
("Descargar con NavBLOK") y Acerca de; logo con la letra N en el mismo
escudo dorado. El paquete y la llave de firma no cambiaron, así que se
instala encima de BLOK by EGX conservando contador y ajustes. Crédito
del creador, Edgar Giovani Escamilla, e Instagram @_egxgio se
mantienen. Suma **modo privado** en el navegador (no guarda historial,
cookies ni caché; borra todo al entrar y al salir), **buscador a
elegir** (DuckDuckGo, Google o Bing) y botón **Borrar datos del
navegador**. Anti-rastreo incluido: la lista de bloqueo frena
rastreadores dentro de las páginas y las cookies de terceros están
apagadas. Honesto: no es VPN de otro país (la VPN local solo filtra
DNS, tu IP no cambia), no acepta extensiones de Chrome y no trae IA.
Tests de lógica: 82.

## Novedades v2.6

Interfaz más bonita y amigable: estado con color claro (verde
bloqueando, ámbar en pausa, gris apagado), botón principal dorado con
anillo, tarjetas redondeadas, pestañas con íconos y estadísticas en
cajitas. Nuevo **navegador integrado gratuito** sin pagos, con la misma
lista de bloqueo dentro de las páginas, y sección **Descargar** para
videos con enlace directo público (mp4/webm), también compartiendo
desde otra app hacia BLOK. Límite honesto: no descarga historias ni
contenido privado, no inicia sesión en tus cuentas y no salta
protecciones de Instagram, TikTok, Facebook ni X; el navegador tampoco
quita los anuncios dentro de la app de YouTube. Tests de lógica: 72.

## Novedades v2.5.1

Gracias a los reportes con capturas: corregido el aviso falso de DNS
privado que salía aunque el ajuste ya estaba en Automático (en ese modo
el bloqueo sí funciona; solo un servidor especificado se lo salta, y
ahora el aviso solo aparece en ese caso) y el título cortado arriba en
pantallas altas.

## Novedades v2.5 (que nunca te deje sin internet)

Corrección tras un reporte real: al apagar datos y la app, el teléfono
se quedó sin internet. Ahora el túnel se reconstruye solo al cambiar de
red (WiFi/datos), si ningún DNS responde se contesta error rápido con
servidores de respaldo (fail-open), un vigilante reinicia el túnel si
muere en silencio o apaga BLOK limpio avisando, el estado
encendido/pausado/apagado se guarda ante cierres del sistema, y la app
avisa si Android tiene activo "Bloquear conexiones sin VPN" (eso corta
el internet al apagar BLOK). Tests de lógica en JVM en
`tests/LogicTest.java`; historial completo en `CHANGELOG.md`.
