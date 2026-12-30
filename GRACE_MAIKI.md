# Grace Maiki

Fork personal de [Galaxy-rio/GraceLauncher](https://github.com/Galaxy-rio/GraceLauncher),
licencia GPL-3.0. Nombre e icono provisionales propios; el glifo deriva del original.

Cambios Fase 1: applicationId `com.maikikiriki.gracemaiki` para coexistir con el
original, calendario cada hora por defecto, desenfoque desactivado por defecto
(segundos ya venían desactivados), pantalla de widgets sin componer hasta visitarla,
y tamaño/márgenes de texto independientes para inicio y lista.

Extensiones: Feed/Search se siguen buscando por sus paquetes originales
`com.galaxyrio.gracelauncher.feed/search`. Al firmarse Grace Maiki con otra clave,
la marca "oficial" por firma coincidente no se cumplirá y los proveedores de las
extensiones podrían rechazar el acceso; pendiente de comprobar en el dispositivo.

## Cambios acumulados pendientes de APK

Acumulados en la rama sin compilar; se genera APK cuando Maik lo pida.

- Márgenes de inicio selectivos: interruptores «Mover reloj», «Mover píldoras
  y widgets» y «Mover aplicaciones» bajo el deslizador de márgenes.
- Vista previa real de inicio en ajustes: fondo, reloj, píldoras y favoritos
  reales, sin lanzar ni editar nada desde ajustes.
- Alto de la zona táctil A-Z regulable (30–100 %, defecto 100 %), centrado en
  las letras, también en la vista previa de edición.
- Notificaciones y ajustes rápidos sin permiso de accesibilidad por defecto
  (vía StatusBarManager); migración que lo activa en instalaciones existentes
  y interruptor en Lab para desactivarlo. Bloquear pantalla sigue requiriendo
  accesibilidad.
- Nombre «Grace Maiki» también en español y resto de idiomas (app_name).
- Animaciones de inicio: deslizador «Pantalla de inicio» en Lab › Animación
  (100–1500 ms, defecto 260 ms, el tween fijo anterior) para la transición
  inicio↔lista; sin escudo a pantalla completa durante la animación, la
  página entrante acepta toques desde el primer instante y solo la saliente
  queda bloqueada, para no perder el toque rápido al volver a inicio.
- Animación de carpetas y ventanas: deslizador «Carpetas y ventanas» en
  Lab › Animación (100–1500 ms, defecto 200 ms; antes era el spring
  expresivo de Material sin duración fija, que se sentía lento) y selector
  de estilo de apertura: Elástica (defecto, spring con ligero overshoot
  desde el origen, tipo iOS), Suave, Zoom y Deslizante. Se aplica a
  carpetas y popups que comparten SwipeRevealPanel (carpetas, accesos
  directos y selector de color de widget); las hojas de agenda/ajustes usan
  otro mecanismo y no se ven afectadas. Con la animación general
  desactivada en Lab, abren sin animación.
