# Cambios

## v2.5.1 (2026-12-23) — aviso falso de DNS privado y título cortado

- Corregido el aviso "El DNS privado está activo, ponlo en Automático"
  que salía aunque ya estuviera en Automático: en ese modo Android puede
  marcar el DNS privado como activo (DoT oportunista), pero las consultas
  siguen pasando por el filtro de BLOK. Ahora el aviso solo sale si hay
  un servidor especificado en DNS privado, que sí se salta el bloqueo.
- El título "BLOK by EGX" ya no se corta arriba: la app respeta la barra
  de estado y la de navegación en pantallas altas.
- Tests de lógica en JVM: 47 pruebas.

## v2.5 (2026-12-23) — que nunca te deje sin internet

- Al cambiar de red (WiFi a datos o al revés) el túnel se reconstruye solo;
  antes podía quedar apuntando a la red anterior y el DNS moría, lo que se
  sentía como quedarse sin señal.
- Si ningún servidor DNS responde, BLOK contesta error rápido (SERVFAIL)
  y prueba servidores de respaldo, en vez de dejar las apps esperando.
- Vigilancia del túnel: si muere en silencio se reinicia, y si no puede,
  BLOK se apaga limpio y avisa, para que el teléfono siga con su internet.
- El estado encendido/pausado/apagado se guarda: si el teléfono mata el
  proceso, al volver se respeta lo último que pidió el usuario.
- Aviso en la app y en la notificación si Android tiene activo
  "Bloquear conexiones sin VPN", porque eso corta el internet al apagar
  BLOK. Nueva tarjeta en Ajustes: "Si se va el internet".
- Tests de lógica en JVM en `tests/LogicTest.java` (39 pruebas en esa versión).

## v2.4

- Botón de reinicio de contador en Ajustes, con confirmación.

## v2.3

- Bienvenida de primera instalación con la historia del proyecto,
  agradecimiento, Instagram @_egxgio y lenguaje de programación.

## v2.2

- Nuevo nombre **BLOK by EGX** y logo (escudo dorado con B).

## v2.1

- Fácil de usar: Inicio ultra simple, bienvenida de una pantalla,
  ajustes con explicación de una línea.

## v2.0

- Listas actualizables, pausa 5 minutos, registro en vivo, estadísticas,
  lista blanca, apps excluidas, DNS a elegir, encendido al reiniciar,
  widget.
