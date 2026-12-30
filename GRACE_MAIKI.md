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
