# ChangeLog Histórico de DashPilotAuto

## v0.4.6 (Build 50) — Comandos de Voz, Modo Dual (Voz / Filtros) e Inicio Limpio
- **Motor de Comandos de Voz:** Reconocimiento inteligente para aceptar o rechazar ofertas en pantalla, enviar mensajes rápidos al cliente (Mensaje 1, Mensaje 2, Mensaje 3, Llegando, Entregado), leer oferta y controlar burbuja/pausa sin pulsaciones erróneas.
- **Selector de Modo (Filtros vs Comandos de Voz):** Configurable desde Inicio antes de abrir la burbuja, en el panel de administración y en el Simulador.
- **Simulador de Voz:** Permite probar comandos reales por micrófono o botones simulados sobre las ofertas del simulador.
- **Inicio Depurado:** Eliminación definitiva de Modo Lluvia/Noche y botones Accesibilidad/Notificaciones en Inicio, con controles de burbuja estilo iOS.
- **ChangeLog Histórico Completo:** Actualización integral de todas las versiones previas dentro de la app.

## v0.4.5 (Build 46) — Rediseño iOS de Acciones de Burbuja en Inicio
- Reestructuración de controles de burbuja (Expandir Burbuja, Burbuja On/Off y Pausar) con superficie cristalina estilo iOS.
- Ajustes de presentación en la pestaña Inicio.

## v0.4.4 (Build 45) — Batería No Restringida y Sondeo OTA Acelerado
- Nuevo permiso del sistema de Batería en modo No Restringido (sin optimización) para máximo rendimiento en segundo plano.
- Aceleración de verificación de actualizaciones OTA a cada 45 segundos cuando el modo No Restringido está activo.

## v0.4.3 (Build 44) — Centro de Control en Inicio y Pestaña Permisos
- Centralización de permisos del sistema (Accesibilidad, Superposición, Notificaciones, Barra en Vivo e Instalación OTA) en una pestaña dedicada con auditoría automática post-instalación.
- Administrador de visibilidad de pestañas y apartados desde Inicio.

## v0.4.2 (Build 43) — Diálogo Emergente OTA al Frente
- Cuadro emergente (UpdateAvailablePopupDialog) al frente cuando existe una nueva versión en GitHub Releases.
- Lectura sin caché de version.json y descarga monitoreada en tiempo real.

## v0.4.1 (Build 42) — Sincronización Obligatoria de Release Notes
- Validación de versionCode remoto frente a instalado y generación automática de notas de versión en cada compilación.

## v0.4.0 (Build 41) — Automatización de Compilación y Verificación SHA-256
- Flujo unificado de compilación en terminal verde y verificación HTTP 200 + huella SHA-256 en GitHub.
