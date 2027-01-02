# Vista Launcher

Fork personal de [Galaxy-rio/GraceLauncher](https://github.com/Galaxy-rio/GraceLauncher),
licencia GPL-3.0. Símbolo propio: una «V» dibujada para este fork con el
lenguaje visual de la «G» de Grace Launcher (mismo artboard de 1080 px,
banda geométrica gruesa, terminales planos, trazo de 18 px con uniones a
inglete) y los colores propios de Vista (fondo verde azulado #0F766E,
glifo menta #ECFDF5). Es un diseño derivado del original, no el archivo de
la G reutilizado; la atribución GPL-3.0 a Grace Launcher se mantiene.
Historial de nombre: nació como «Grace Maiki» (2026-12-30) y ese mismo día
Maik lo renombró a **Vista Launcher** en todos los sitios visibles
(app_name en todos los idiomas, textos, Acerca de con atribución GPL-3.0 a
Grace Launcher, y nombres de archivo de copia vista-launcher-*; las copias
antiguas se siguen pudiendo restaurar porque el formato interno no cambia).
El applicationId `com.maikikiriki.gracemaiki` y los nombres internos de
código se quedan como están a propósito: cambiarlos rompería la
actualización encima y la restauración de copias.

Versión: fase 1 con versionName «1.0.0» en todas las APK hasta que Maik
diga que está óptimo; a partir de ahí empezarán a subir las versiones
visibles. El versionCode es interno y debe seguir subiendo en cada APK
para que Android acepte actualizar encima (21 en el renombrado).

Cambios Fase 1: applicationId `com.maikikiriki.gracemaiki` para coexistir con el
original, calendario cada hora por defecto, desenfoque desactivado por defecto
(segundos ya venían desactivados), pantalla de widgets sin componer hasta visitarla,
y tamaño/márgenes de texto independientes para inicio y lista.

Feed y Search integrados: Vista Launcher ya no usa las apps externas Grace Feed
ni Grace Search (sus proveedores rechazaban al fork por paquete/firma). El
feed RSS/Atom y la búsqueda de archivos/sugerencias/divisas son internos;
las apps aparte ya no hacen falta y Maik puede desinstalarlas cuando pruebe
la APK. El sistema genérico de extensiones de terceros se mantiene, pero
excluye expresamente esos dos paquetes. Permisos nuevos: INTERNET (el
original no lo tenía; solo fuentes configuradas y opciones de búsqueda que
Maik active) y medios (solo al activar la búsqueda de archivos, sin acceso
a todos los archivos).

## Cambios acumulados pendientes de APK

Acumulados en la rama sin compilar; se genera APK cuando Maik lo pida.

- Actualización de widgets a elección de Maik: en Ajustes › Pantalla de
  widgets, ajuste general para widgets nuevos y ajuste individual por
  widget colocado (Automático = comportamiento actual, Solo manual, o
  cada 15/30 min, 1/3/6/12 h o 1 día), botón «Actualizar ahora» por
  widget y última vez que se pidió. Manual = cero peticiones de Vista en
  segundo plano; los intervalos se comprueban cada minuto solo mientras
  Vista está en uso, sin despertares en segundo plano. Límite honesto,
  dicho en la propia pantalla: la app del widget puede actualizarse por
  su cuenta cuando quiera y Android no permite a un launcher impedirlo;
  Vista decide sus peticiones, no las del proveedor.

- Posición de los iconos del Feed: el grupo de tres (categorías, +/− y
  engranaje) se mueve como grupo desde Ajustes › Pantalla de feed, con
  vista previa en vivo: arriba/abajo, izquierda/centro/derecha y ajuste
  fino horizontal (-160 a 160 dp) y vertical (-240 a 240 dp), con
  restablecer. Defecto arriba a la derecha, como hasta ahora. La lista
  reserva la franja donde esté el grupo para no tapar artículos; abajo
  queda sobre la barra de gestos y el tirar para actualizar sigue arriba.

- Resolvedor de URL del Feed: al añadir o editar una fuente se puede pegar
  la web tal cual, sin esquema o con http antiguo; se normaliza, se prueba
  la dirección, si es una página se busca el feed que declara
  (RSS/Atom/JSON Feed, este último ahora también se lee) y las rutas
  habituales (/feed, /rss.xml, /atom.xml, WordPress ?feed=rss2, Blogger…),
  validando cada candidato parseándolo con entradas, no basta un 200. Si
  hay uno claro se guarda la URL corregida y se avisa en español; si hay
  varios se elige el que tiene título; si ninguno funciona, error claro
  en español, se conserva lo escrito y no se guarda nada. Las fuentes
  guardadas que fallen al actualizar se reparan igual (máx. cinco por
  actualización, las que funcionan no se tocan) y la dirección corregida
  queda guardada con aviso en el Feed. Límites: 16 candidatos, 45 s,
  tamaños y redirecciones acotados, solo http/https.

- Posición y separación de las pastillas: en el mismo ajuste, deslizador
  «Subir o bajar» (-96 a 96 dp, defecto 0 = sitio actual) y «Separación»
  (0-48 dp extra alrededor del bloque y entre filas al expandir, defecto
  0). Solo afecta al bloque en la pantalla de inicio (y su vista previa);
  lista, widgets y ventanas emergentes no se mueven. En los extremos puede
  acercarse al botón Vista o a otros bloques: es a gusto de cada persona y
  «Restablecer la pastilla» lo devuelve todo a su sitio.

- Pastillas personalizables: en Ajustes › Pila de aplicaciones, con vista
  previa en vivo, color de fondo y transparencia (ya existían), forma
  (redondez de esquinas 0-100 %, 100 % = pastilla actual, más bajo = más
  cuadrada), letra de la pastilla (número de notificaciones y símbolos):
  tipo de letra entre las de la app/sistema y las importadas, color,
  tamaño 50-200 % y grosor 100-900, y «Restablecer la pastilla» para
  volver a los valores por defecto. Defectos idénticos al aspecto actual,
  así que al actualizar no cambia nada hasta tocarlo; se guarda en la
  copia de seguridad con el resto de la apariencia de la lista.

- Traducción automática del Feed al español: interruptor «Traducir al
  español» en Ajustes › Pantalla de feed, activado por defecto. Detecta el
  idioma de cada artículo y traduce título y resumen mostrados (también en
  el lector; el cuerpo completo sigue en el idioma original) solo si no
  están ya en español. Vía elegida: ML Kit Translate + Language ID en el
  dispositivo (com.google.mlkit:translate 17.0.3 y language-id 17.0.6,
  SDK propietario gratuito bajo los términos de ML Kit, no código
  abierto): el texto nunca sale del móvil, frente a un servicio externo
  que lo enviaría fuera. El modelo de cada idioma (unos 30 MB) se descarga
  una vez y solo por Wi-Fi; después traduce sin conexión. Caché por
  artículo en disco sin copia (máx. 500) y en memoria, máximo dos
  traducciones a la vez; si el modelo aún no está, se ve el original y se
  reintenta más tarde. Idiomas que ML Kit no soporta quedan en original.

- Botón Vista por página: en Ajustes › Botón Vista › Posición y tamaño,
  «Mostrar en» pasa a cuatro interruptores independientes —Pantalla de
  inicio (activado por defecto), Lista de aplicaciones, Pantalla del
  feed y Pantalla de widgets (desactivados por defecto)—. Instalaciones
  y copias antiguas, que solo guardaban Favoritos/Lista/Ambos, quedan
  solo en inicio hasta que se activen las demás páginas. En diseños
  partidos de pantalla ancha cuenta cualquiera de las dos superficies
  visibles.

- Pantalla completa en horizontal (Fold abierto apaisado): opción
  «Pantalla completa en horizontal» en Ajustes › Tabletas y plegables,
  activada por defecto también en copias antiguas. En ventana ancha
  apaisada, inicio, lista, Feed y widgets usan una sola pantalla a todo
  el ancho, sin panel partido ni doble columna; en vertical ancho se
  mantiene el diseño partido (dos columnas / pantalla derecha), y al
  desactivarla vuelve el partido también en horizontal. La vista previa
  de disposición sigue la orientación. Limitaciones reales: la altura en
  apaisado sigue siendo la que es, así que caben las filas que permite el
  alto (se gana ancho, no alto); los ajustes conservan su panel de
  navegación en pantallas anchas, que es navegación y no la pantalla de
  inicio.

- Símbolo «V» de Vista Launcher: icono adaptativo completo (foreground,
  background y monocromo), glifo interno (botón Vista, Acerca de, licencias
  y directorio de ajustes), SVG de diseño, todo con
  la V propia descrita arriba; los PNG heredados pre-v26 se retiran
  (minSdk 28: el icono adaptativo es el que se usa siempre); ya no se muestra la G de Grace como símbolo
  propio en ningún sitio.

- Botones de esquina en Feed y widgets: en el Feed, engranaje junto a
  categorías y +/− que abre directo los ajustes del Feed; en la pantalla
  de widgets, botón + (añadir mediante el editor existente) y engranaje
  que abre directo sus ajustes, mismo estilo que el Feed. En widgets no
  hay botón de eliminar: se deja pulsado el widget y se elimina desde
  sus controles de edición.

- Márgenes de inicio selectivos: interruptores «Mover reloj», «Mover píldoras
  y widgets» y «Mover aplicaciones» bajo el deslizador de márgenes.
- Vista previa real de inicio en ajustes: fondo, reloj, píldoras y favoritos
  reales, sin lanzar ni editar nada desde ajustes. La vista previa se
  desplaza en vertical con el dedo (inicio y lista, sin pelearse con el
  scroll de los controles) y tiene botón de ampliar: a pantalla completa
  dentro de ajustes, con los controles ocultos, para ver la pantalla de
  inicio entera tirando hacia arriba; se vuelve con el botón de cerrar o
  con Atrás. En modo vista previa no se aplica el anclaje de línea base ni
  el margen superior de la barra de estado, que impedían desplazarla.
- Alto de la zona táctil A-Z regulable (30–100 %, defecto 100 %), centrado en
  las letras, también en la vista previa de edición.
- Notificaciones y ajustes rápidos sin permiso de accesibilidad por defecto
  (vía StatusBarManager); migración que lo activa en instalaciones existentes
  y interruptor en Lab para desactivarlo. Bloquear pantalla sigue requiriendo
  accesibilidad.
- Nombre «Vista Launcher» en todos los sitios visibles (antes «Grace
  Maiki»); versionName «1.0.0» fijo en fase 1, versionCode interno subiendo.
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

- Feed integrado propio (sin Grace Feed): fuentes RSS/Atom editables en
  Ajustes › Pantalla de feed › Fuentes (añadir/editar/borrar), importar
  OPML, artículos con lector y apertura en navegador. Actualización manual
  por defecto: sin icono de actualizar, se recarga tirando hacia abajo
  desde arriba del todo del feed (pull-to-refresh); en opciones, intervalo
  automático a elegir (Manual,
  1, 5, 15, 30 min, 1, 2, 4, 6, 12, 24 h). En manual no se refresca solo
  ni al abrir; con intervalo solo al abrir si la caché lo supera, sin
  sondeo en segundo plano ni WorkManager; la primera carga con la caché
  vacía sí se hace al abrir, para que la página no parezca rota. Copias
  antiguas: el antiguo defecto (0 = 30 min) pasa a Manual y la opción de
  3 h a 4 h. Parser XML propio sin entidades externas (DOCTYPE rechazado),
  descarga acotada a 5 MB por fuente. Las fuentes http antiguas (OPML)
  prueban primero su versión https y las redirecciones se siguen a mano
  entre protocolos; si una fuente falla, la pantalla dice cuál y por qué
  (código HTTP, tiempo agotado, http bloqueado, demasiado grande, ilegible
  o sin artículos), también cuando el resto sí carga.
  Icono +/− en el propio feed para añadir o eliminar direcciones sin ir a
  ajustes, e icono de categorías para ver Todas, Sin categoría o una
  categoría creada por Maik (Noticias, Juegos, Tecnología…); cada fuente
  lleva su categoría (editable en ajustes y en el alta, las carpetas OPML
  se importan como categoría) y las fuentes antiguas quedan sin categoría,
  sin perder nada; la selección se guarda en la copia de seguridad.
  Iconos de fuente (imagen del canal RSS/Atom o favicon del sitio) e
  imágenes de artículo (media:content/thumbnail, enclosure de imagen,
  primera img real del contenido, píxeles de rastreo descartados):
  descarga acotada (512 KB icono, 2 MB imagen, http→https como las
  fuentes), caché en disco sin copia de seguridad (máx. 300 archivos,
  fallo recordado un día), decodificación al tamaño mostrado y placeholder
  con inicial si falla; solo se contacta con dominios que el propio feed
  nombra, sin telemetría.
  Limitaciones: sin cuentas FreshRSS/Google Reader (fase siguiente si Maik
  la quiere).
- Search integrado propio (sin Grace Search): archivos locales por
  MediaStore (fotos, vídeos, audios y descargas; permiso de medios solo al
  activar la opción, sin MANAGE_EXTERNAL_STORAGE), sugerencias web
  opcionales desactivadas por defecto (Google/Bing/DuckDuckGo directos) y
  conversión de divisas con tipos BCE vía Frankfurter, solo al buscar una
  divisa. Sin búsqueda en la nube WebDAV/Nextcloud (no simulada; fase
  siguiente si Maik la quiere). Ajustes antiguos se leen de forma tolerante:
  la opción de nube guardada se ignora y las sugerencias quedan apagadas
  salvo que estuvieran activadas expresamente en el ajuste nuevo.
- Área de gestos regulable: con «Reducir zona de gesto» activado, deslizador
  «Extender la zona de gesto tras el nombre» (0–100 % del espacio restante
  de la fila; defecto 0 % = icono+nombre como antes, 100 % = fila completa),
  con vista previa en ajustes. Solo inicio, como la reducción actual; las
  filas con notificaciones siguen respondiendo a todo el ancho.
- Copia de seguridad en la nube: sección «Copia en la nube» en Copia de
  seguridad y restaurar. «Guardar copia en la nube» y «Restaurar desde la
  nube» usan el selector de documentos del sistema (SAF), así que sirven
  Google Drive, Dropbox, OneDrive, pCloud, MEGA y cualquier nube instalada,
  sin OAuth, sin SDKs de terceros y sin contraseñas en la app. Mismo formato
  .zip de siempre, nombre vista-launcher-copia-AAAA-MM-DD.zip. La última
  ubicación elegida se recuerda con permiso persistente (preferencias
  propias, fuera de la copia) y «Actualizar copia en la nube» la sobrescribe
  de un toque. Al restaurar, el archivo se valida entero antes de pedir
  confirmación; una copia inválida no toca la configuración actual. Sin
  subidas automáticas en segundo plano (fase siguiente si Maik la quiere).
- Pantalla de widgets infinita en vertical: el lienzo ya hacía scroll y
  crecía al arrastrar; ahora también al redimensionar. Al estirar un widget
  por el borde inferior (o superior) hasta el borde de la pantalla, el
  lienzo se desplaza solo y esa distancia se suma al estirado, sin soltar
  el dedo. El tope propio de altura pasa de 20 a 200 filas (MaxWidgetRows,
  límite seguro contra datos corruptos, no de pantalla); el máximo que
  declare cada proveedor (maxResizeHeight) sigue aplicando. Alturas y
  posiciones se guardan como antes y solo se compone lo visible.
- Shizuku opcional (apagado por defecto): interruptor y estado en Ajustes ›
  Avanzado › Shizuku (no instalado / instalado sin arrancar / sin permiso /
  activo), con botón para pedir permiso. Sin sondeo: se comprueba al abrir
  ajustes y al usar una acción; el UserService se vincula solo durante la
  acción (daemon desactivado). Con Shizuku activo, el menú de cada app
  (Avanzado) ofrece Forzar detención, Borrar caché, Congelar (con
  confirmación) y Descongelar, con mensaje de resultado o error. Vía
  UserService AIDL propio que solo ejecuta argv fijos am/pm tras validar el
  nombre de paquete en cliente y servidor; sin shell arbitrario desde la UI.
  Solo usuario principal (0), sin desinstalar silencioso ni borrar datos en
  esta fase. API oficial dev.rikka.shizuku:api/provider 13.1.5 (Maven
  Central; licencia MIT de Shizuku-API; la app Shizuku es Apache-2.0 y no se
  redistribuye). A verificar en dispositivo: arranque/permiso en el Fold,
  «pm clear --cache-only» en su versión de Android y congelar/descongelar
  una app de prueba.
- Comandos de voz con IA en la nube (apagado por defecto): botón de micrófono
  en inicio solo si se activa en Ajustes › Avanzado › Comandos de voz;
  reconocimiento con SpeechRecognizer del sistema solo mientras el diálogo
  escucha (permiso de micrófono al activar; nada en segundo plano).
  IA BYOK compatible con API tipo OpenAI (URL base, modelo y clave propia;
  clave en EncryptedSharedPreferences con Keystore, excluida de la copia de
  Android y de la del launcher, nunca en registros ni mostrada tras
  guardarla). La frase transcrita y los nombres de apps van al proveedor
  elegido solo al usar la voz; HTTP solo para endpoints locales
  autohospedados. Sin clave, reglas locales básicas ES/EN. La IA devuelve
  una acción de lista cerrada en JSON validado (nunca texto libre):
  fondo color/degradado/más claro/más oscuro/tiñe el último fondo puesto por
  voz, abrir app, abrir app en ventana emergente, buscar en Search interno,
  abrir ajustes, tema, Feed on/off e intervalo, animaciones, acciones
  Shizuku y desinstalar. Desinstalar/congelar/borrar caché piden
  confirmación en pantalla (y desinstalar además el diálogo del sistema).
  Se muestra lo escuchado y el resultado; si no entiende o la IA falla
  (timeout 25 s, cancelable), mensaje claro y nada cambia. Siguiente fase
  no simulada: crear carpetas/recordatorios por voz y gesto configurable
  más allá del botón.
- Ventana emergente por voz («abre X en ventana emergente/flotante/en
  pequeño»): ActivityOptions con launch bounds centrados (tamaño
  configurable 40–95 % en ajustes de voz) y windowing mode freeform vía API
  oculta donde el sistema lo permita. Limitaciones reales: Android solo
  honra freeform si el fabricante lo habilita (Samsung: vista emergente con
  Good Lock/One UI o «forzar redimensionado» en opciones de desarrollador;
  en otros fabricantes puede ignorarse). Si no se permite y Shizuku está
  activo, se intenta «am start --windowingMode 5» vía Shizuku; si tampoco,
  se abre normal avisando en pantalla, nunca en silencio. A verificar en
  el Fold plegado y desplegado.
- Rediseño Feed estilo Inoreader (local, sin cuenta ni pago): menú lateral
  (Descubrir con colecciones locales, Fuente de noticias, Leer más tarde,
  Biblioteca con Anotaciones/Leído recientemente/Páginas guardadas/Etiquetas,
  feeds por categorías expandibles con iconos y contadores, editor de feeds
  reordenable, aviso de feeds con error, Reglas, Focos, tema Día/Noche/Auto
  del feed, configuración de interfaz y propiedades del feed con crear regla
  y categoría inicial), cabecera con categoría y «N no leídos», pastilla de
  acciones (solo no leídos, buscar, marcar todo leído), vistas
  Lista/Revista/Tarjeta, orden recientes/antiguos, filtro
  todos/no leídos/destacados, agrupación ninguna/feed/fecha, búsqueda local,
  deslizar para leído/no leído y leer más tarde, compartir, menú marcar
  superiores/inferiores leídos y deshacer con snackbar. Estado por artículo
  (leído, leer más tarde, destacado, etiquetas, anotaciones, resaltados,
  historial, páginas guardadas), reglas locales por palabra/fuente
  (etiquetar/leído/destacar/ocultar/avisar en la app), focos que resaltan
  palabras, filtros permitir/eliminar, deduplicación de la misma noticia y
  preferencias de interfaz completas; todo persiste en los ajustes del feed
  y viaja en la copia de seguridad con valores por defecto seguros para
  copias antiguas. Lector con título/autor/fuente/fecha/imagen, serif y
  tamaño configurables, texto completo extraído en local de la web del
  artículo (heurístico, con aviso y abrir original siempre disponible),
  barra inferior Compartir/No leído/Resumir/Leer más tarde/Etiqueta/Anotar/
  Escuchar, anotaciones y resaltados locales, resumen con la IA BYOK ya
  configurada para la voz si existe y si no resumen extractivo local
  diciéndolo claro, y lectura TTS de Android frase a frase con la frase
  actual resaltada y avance automático. Se conservan categorías, traducción
  automática ML Kit, iconos movibles, resolvedor de URL, +/−, engranaje,
  tirar para recargar y botón Vista por página. Avisos de reglas: solo
  dentro de la app (sin permiso de notificaciones nuevo); no hay push.
  NO incorporado (sin fingir): sincronización con cuenta Inoreader,
  Descubrir con catálogo/tendencias/popularidad global, búsqueda global,
  feeds sociales/boletines, push de servidor, proxy de imágenes, «Ordenar
  Mágicamente» en la nube e iconos premium. Siguiente fase si Maik la pide:
  importar/exportar OPML desde Descubrir, notificaciones Android reales de
  reglas con su permiso, y extracción de texto completo con reglas por
  medio. Sin compilar: pendiente la APK que pida Maik y su prueba en el Fold.
- Descubrir por país: catálogo local empaquetado por país y categoría
  (España primero; también México, Argentina, Francia, Alemania, Italia,
  Reino Unido, Estados Unidos, Canadá, Brasil, Australia, India y Japón),
  con selector de país, buscador dentro del catálogo, añadir con un toque a
  la categoría elegida (o a la suya), marca de ya añadidos y validación con
  el resolvedor al añadir. Fuentes consultadas el 2026-12-31: directorio
  FeedShow (feeds españoles comprobados en noviembre de 2026), checkrss.com
  (comprobaciones del 28-12-2026), la lista pública feeds.json de
  waltz4replica/periodico-de-ayer (en uso diario) y los OPML públicos por
  país de plenaryapp/awesome-rss-feeds. Límite honesto: 100 feeds
  verificados por país no es viable hoy desde directorios públicos sin
  inventar direcciones; España queda con los feeds documentados de esas
  fuentes y el resto de países con los de sus OPML. No se rellena con URL
  inventadas; si una dirección deja de funcionar, el resolvedor la repara
  al actualizar como con cualquier fuente.
- Compatibilidad máxima de fuentes: al añadir se acepta pegar canal, lista,
  @usuario o dirección clásica de YouTube (se resuelve a su RSS oficial
  feeds/videos.xml; el @usuario busca el id de canal en la página), perfil
  de Reddit (subreddit o usuario), Mastodon (@usuario.rss de su instancia),
  Bluesky (RSS del perfil), GitHub (usuario o releases/commits de un repo),
  podcasts y blogs (resolvedor genérico: feed declarado y rutas habituales).
  Los vídeos de YouTube se ven con miniatura e icono de play en la lista y
  en el lector se reproducen dentro del feed en ventana emergente con el
  reproductor embebido oficial (youtube-nocookie), con agrandar a pantalla
  completa, reducir, cerrar y abrir en YouTube; sin descargar vídeos ni
  saltar anuncios. Twitter/X: no tiene feed oficial, así que un perfil se
  resuelve solo vía instancias públicas tipo Nitter/RSSHub configurables en
  la configuración del feed (con marcador {user} y opción de instancia
  propia); si la instancia cae o X la bloquea, error claro en español y no
  se guarda nada. Compatibilidad de X NO garantizada: depende de terceros
  y puede dejar de funcionar en cualquier momento.
- Optimización de batería (principio de Maik: las funcionalidades están,
  pero actualizar depende de él; cero actividad continua por defecto y
  trabajo solo bajo demanda o al abrir si él lo configuró). Auditoría y
  cambios: clima sin bucle de cada minuto (antes un temporizador mientras
  el launcher estaba abierto llamaba a refrescar; ahora solo al reanudar,
  abrir agenda o manual, con la política de 15 min y lectura local sin
  red); agenda con refresco por defecto al entrar en inicio en vez de
  sondeo cada hora en instalaciones nuevas (quien ya eligió un intervalo
  lo conserva); widgets con intervalo solo en primer plano y durmiendo
  hasta el próximo vencimiento en vez de despertar cada minuto (manual y
  automático siguen sin coste de Vista); Feed manual de verdad (sin
  sondeo en segundo plano, primera carga o intervalo elegido solo con la
  página visible), sin tic de reloj por minuto en la página, traducción
  ML Kit de una en una con caché en memoria y disco, imágenes cacheadas y
  decodificadas al tamaño mostrado, y texto completo del lector solo
  automático si el cuerpo del feed es un extracto corto (si ya hay texto,
  se pide con un toque, sin ráfaga de red por artículo abierto);
  estadísticas de uso con freno de 5 minutos al reanudar en vez de leer
  en cada vuelta a inicio. Ya era así y se conserva: desenfoque apagado
  por defecto, Shizuku y voz apagados sin coste, listener de
  notificaciones/media solo con acceso concedido y sesiones activas,
  observadores de paquetes/perfiles por eventos (sin sondeo), Search sin
  trabajo hasta buscar, reloj alineado al minuto solo en primer plano
  (segundos solo si se muestran). Sin cifras inventadas: la medición real
  es BetterBatteryStats en el Fold de Maik, antes/después de esta APK.
- Shizuku Next y variantes: el oficial, Shizuku Next y el fork de thedjchi
  comparten paquete (moe.shizuku.privileged.api) y API, así que se usan
  igual; OmniShizuku en su build por defecto va con paquete propio
  (com.krishna.omnishizuku) y también se detecta. El estado muestra el
  nombre real de la app instalada. Corregido el falso «instalado pero no
  en marcha»: faltaba declarar ShizukuProvider en el manifiesto, sin el
  cual el binder nunca llegaba; además el estado se refresca cuando el
  binder llega o muere, sin sondeo.
- Voz más comprensiva: reglas locales con sinónimos y formas naturales en
  español («ir a ajustes», «llévame a…», «quiero abrir…», «ponme…»,
  «quita…») y relleno cortés ignorado; la IA recibe ejemplos de intención
  para interpretar frases libres y dictado deformado. Tests con variantes.
- Ayuda de voz: icono pequeño junto al título «Comandos de voz» en ajustes;
  al tocarlo explica en sencillo qué hace y ejemplos de qué decir.
- Proveedores de IA en comandos de voz: desplegable OpenAI, Google Gemini,
  Claude (Anthropic) o personalizada; al elegir, la URL base se rellena y
  en Modelo salen los modelos más usados de ese proveedor (editable para
  modelos nuevos). Los tres usan el formato compatible con OpenAI que ya
  usa el cliente: Gemini por su endpoint de compatibilidad
  (generativelanguage.googleapis.com/v1beta/openai) y Claude por la capa
  de compatibilidad de Anthropic (api.anthropic.com/v1), que Anthropic
  orienta a probar/comparar; la clave sigue cifrada como hasta ahora.
- Voz sin mensajes fantasma: cada escucha es una sesión; callbacks tardíos
  de una sesión terminada/cancelada se ignoran y el reconocedor se destruye
  al terminar. Silencio, sin coincidencia o reconocedor ocupado cierran en
  silencio (o «no te he entendido» si sí habló); el mensaje de error solo
  sale ante problemas reales de permiso/red/audio.
- Reconocimiento de voz optimizado: motor en el dispositivo cuando existe
  (privado, sin red), español de España, resultados parciales visibles y
  hasta 5 alternativas evaluadas contra intenciones conocidas (se elige la
  que encaja, no solo la primera); con IA va la frase tal cual para que
  interprete la intención. Límite real: el dictado de Muse en la nube usa
  modelos mucho mayores; en el móvil manda el reconocedor de Android/Samsung
  y no siempre acertará nombres raros.
- «Muse, añádeme esto»: abre la app Muse con la petición preparada vía
  compartir de Android (dirigido a Muse si está instalada). No hay API ni
  enlace público de Muse para inyectar y enviar el mensaje, así que el
  envío lo confirma Maik dentro de Muse; dicho claro en la ayuda de voz.
- Botón de voz: pulsación larga va directo a su edición en ajustes;
  personalizable color, esquina, ajuste fino horizontal/vertical y tamaño,
  con vista previa y restablecer. Defecto: abajo a la derecha como hasta
  ahora.

## Auditoría de batería/calor (2026-12-31, pendiente de APK)

Modelo de Maik aplicado en toda la pasada: todo bajo demanda, nada
continuo, sin quitar funciones. Sin cifras inventadas: lo de abajo es
qué trabajo desaparece o se difiere; la medición real es
BetterBatteryStats en el Fold, antes/después de esta APK.

### Hallazgos y antes/después

| Bloque | Antes | Después |
|---|---|---|
| Voz | Cada lectura creaba `MasterKey` + `EncryptedSharedPreferences` (Keystore + descifrado); `buttonStyle` se leía en cada recomposición de inicio, también con la voz apagada. | Instancia cifrada creada una vez por proceso (lazy sincronizado, fallo no cacheado); el estilo se lee una vez al entrar en la rama visible y solo si la voz está activada. Al volver de ajustes se relee. |
| Catálogo en reposo | El colector de revisión y el receptor de fecha/configuración/fondo reconstruían el catálogo completo aunque la pantalla estuviera apagada o Vista en segundo plano; cualquier app que tocaba sus accesos directos incrementaba la revisión global; la caché de arranque se reescribía (PNG+base64+disco) aunque las entradas fueran idénticas. | Señales en segundo plano solo marcan sucio; reconstrucción al volver a primer plano, con debounce de 3 s si ya está visible. `CONFIGURATION`/`WALLPAPER`/`TIME` sin cambio de entradas (densidad, noche, idioma, día, semilla de tema) no invalidan. Accesos directos: invalidación fina por paquete; catálogo solo si hay un acceso guardado de ese paquete. Caché de arranque solo se guarda si cambia la firma de entradas (metadatos + píxeles de iconos). Una pasada ya en curso termina; no empiezan pasadas nuevas en segundo plano. |
| Notificaciones/media | Cada reposteo (heartbeats, progreso) publicaba estado y recomponía; la posición media publicaba en cada callback. | Dedupe por proyección visible ignorando revisión/iconos (las revisiones publicadas siguen válidas para descartar/abrir); ráfagas de notificaciones coalescidas 300 ms sin perder el estado final; heartbeats de posición en reproducción no publican (la UI extrapola; un seek en pausa sí publica). |
| Feed | Traducción ML Kit arrancaba en páginas retenidas fuera de pantalla y durante el scroll; reparar una fuente caída se intentaba en cada refresco automático; un fallo automático se reintentaba al revisitar la página; cada refresco descargaba el feed entero; la misma imagen/icono se leía y decodificaba por tarjeta y en paralelo. | Traducción solo con página Feed asentada/visible y `RESUMED`, con 350 ms de asentamiento cancelable. Reparación automática máximo 1 vez/24 h por fuente (persistido; manual/alta siempre puede), cancelación entre candidatos. Fallo automático: backoff mínimo 30 min (persistido; manual siempre puede). Peticiones condicionales `ETag`/`Last-Modified`: un 304 reutiliza las filas cacheadas de esa fuente; si no hay filas, se repide sin validadores. Imágenes: dedupe en vuelo por URL/tamaño + `LruCache` de bitmaps (32 MB) + muestreo por dimensión mayor; carga solo `RESUMED`. |
| Widgets | El host escuchaba desde `STARTED` (también tapado); el motor enumeraba todos los proveedores instalados para encontrar los widgets propios; `notifyViewDataChanged` se llamaba siempre con `android.R.id.list`; si todos los widgets vencían a la vez, el motor dormía 1 h en vez de un intervalo. | Escucha solo en `RESUMED` (multiventana visible sigue escuchando hasta `STOPPED`). IDs propios desde el almacenamiento de Vista, sin enumerar proveedores. `notifyViewDataChanged` solo a vistas de colección reales detectadas en el widget alojado, con sus IDs. Delay calculado tras pedir: lo recién pedido cuenta desde ahora. |
| UI/uso | El fundido de la barra de estado componía la pantalla entera en una capa offscreen; el radio de desenfoque cambiaba en cada frame de la transición; el progreso media ticaba cada 250 ms; `refreshUsage` lanzaba trabajo en cada resume aunque estuviera desactivado/sin acceso; el clima sin snapshot reintentaba en cada resume/push y los pushes forzaban lectura. | Capa offscreen solo de la franja del fundido (contenido inferior directo con clip). Radio de blur cuantizado en pasos de 12 px animando el scrim; la ventana solo se toca si el radio cuantizado cambia. Progreso media cada 1 s. Uso desactivado/sin acceso: limpieza una vez y retorno temprano. Clima: throttle de 15 min también sin snapshot y pushes sin forzar (manual y cambio de petición siguen saltándolo). |
| Búsqueda/red | Sugerencias y divisas descargaban con topes de 5 MB y timeouts de 10/20 s; divisas reintentaban en cada tecla tras un fallo; MediaStore escaneaba sin `LIMIT` en el proveedor; una descarga de feed podía encadenar upgrade https + fallback http + redirecciones sin deadline total. | Sugerencias 64 KB, 3/4 s, deadline 6 s, consulta ≤128; divisas 64 KB, deadline 10 s, una descarga cada vez, éxito 6 h y fallo con backoff 30 min. MediaStore con `LIMIT` en el proveedor (Bundle en API 30+, `LIMIT` en sortOrder antes) y cancelación entre colecciones. Deadline total de descarga: feed 45 s, resto 60 s por defecto, repartido entre candidatos y redirecciones; el resolvedor reparte su deadline de 45 s entre candidatos. |

### Qué medir en BetterBatteryStats (antes/después, misma rutina)

- Reposo (pantalla apagada, varias horas, sin tocar): %/h, wakelocks
  parciales de Vista Launcher, tiempo de CPU en segundo plano y
  despertares. Esperado: sin reconstrucciones de catálogo ni trabajo de
  Feed/widgets/clima en reposo; solo callbacks del sistema.
- Uso en inicio (pantalla encendida en HOME, 15-30 min): %/h, CPU de
  Vista, temperatura al inicio/fin y si el Fold se calienta en reposo
  visual (sin scroll). Esperado: sin lecturas cifradas por
  recomposición, sin offscreen de pantalla completa y progreso media a
  1 s si hay música.
- Transiciones repetidas (abrir/cerrar lista y búsqueda con blur
  activado): temperatura y fluidez; el blur ya no cambia de radio en
  cada frame.
- Feed: entrar, salir y volver a la página varias veces; con una fuente
  caída, comprobar que no se repara ni se reintenta en bucle; segunda
  visita con fuentes sin cambios debería costar solo cabeceras (304)
  donde el servidor lo soporte.
- Widgets: dejar Vista tapada por otra app y comprobar que no llegan
  actualizaciones hasta volver; widgets con intervalo vencidos se piden
  al volver, una vez.
- Notificaciones/media: música en reproducción con Vista visible;
  CPU/temperatura sin picos por heartbeats de posición.

### Limitaciones y riesgos de esta pasada

- No se ha compilado ni generado APK en esta pasada (por instrucción);
  la primera compilación Kotlin real es la CI cuando Maik pida la APK.
  Revisión estática de imports/símbolos hecha; tests unitarios añadidos
  donde encajaba (backoffs del Feed, proyección de notificaciones,
  IDs propios de widgets, radio de blur, política de clima).
- Catálogo: en multiventana sin foco, los cambios de paquetes esperan a
  recuperar el foco. Una reconstrucción ya en curso al apagar la
  pantalla termina esa pasada.
- Notificaciones: la coalescencia retrasa el badge/lista hasta 300 ms.
- Feed: el 304 depende de que el servidor envíe `ETag`/`Last-Modified`
  y lo respete; sin validadores se descarga como antes. La traducción
  se compuerta por página asentada, no por tarjeta individual: las
  tarjetas precargadas por la lista perezosa junto a las visibles
  pueden traducirse tras el asentamiento.
- Widgets: una colección nunca alojada en esta sesión no recibe
  `notifyViewDataChanged` (sí recibe la petición de actualización al
  proveedor). En multiventana sin foco se sigue escuchando a propósito.
- MediaStore en API 28-29 usa `LIMIT` en el sortOrder; si un proveedor
  OEM lo rechazara, la búsqueda de archivos devolvería vacío en vez de
  resultados (en API 30+ va por Bundle, la vía oficial).
- El fundido de barra de estado dibuja el contenido dos veces (franja y
  resto con clip) a cambio de no componer la pantalla entera offscreen.

## Correcciones 1-55 (2027-01-01, rama maiki/optimizacion-bateria)

Aplicadas sin checkout local, vía conector GitHub, en commits por bloque.
Versión sigue 1.0.0, paquete y firma sin tocar, PR #2 sin fusionar, sin CI
lanzada en esta pasada: la compilación real queda para cuando Michael pida
la APK. Estado honesto por número (hecho / ya estaba / alternativa):

| N.º | Estado | Nota |
|---|---|---|
| 1 | hecho | Timeout 60 s + finally: el indicador siempre para; fallo = estado de error con reintento |
| 2 | hecho | Sin píldora: iconos compactos en la cabecera (no leídos, buscar, marcar todo, filtro) |
| 3 | hecho | Fuente pequeña con icono arriba en lista y revista; fuera la línea inferior |
| 4 | hecho | Deshacer revierte, banner con cierre, se descarta el anterior y va sobre los flotantes |
| 5 | hecho | Teclado y foco se cierran al cambiar de página/panel; no reabre solo |
| 6 | hecho | Descubrir filtra por sección (Todas + temas del país); España ampliada (AS, Mundo Deportivo, El País por secciones, 20minutos/ABC Deportes, El Economista, MeriStation) sin inventar URL: portadas oficiales resueltas por el resolver al añadir |
| 7 | hecho | Paneles con insets de barra de estado/navegación |
| 8 | hecho | Atrás retrocede: panel→Feed, cajón/buscar/fuente/etiqueta se cierran por capas |
| 9 | hecho | «Sin categoría» con flecha plegable como el resto |
| 10 | hecho | Pulsación larga del micrófono → sus ajustes, sin disparar escucha (un solo clickable) |
| 11 | hecho | Color/tamaño/posición se releen al volver (ON_RESUME) y se aplican en vivo |
| 12 | hecho | Arrastrar a cualquier sitio, tamaño 40-96 dp, bloqueo y escondido en lateral semitransparente recuperable al tocar |
| 13 | hecho | Deslizar derecha→izquierda sobre noticia desactivado: cambia de página |
| 14 | hecho | Deslizar izquierda→derecha abre opciones sin ejecutar nada; umbral 35 % para no robar el atrás del borde |
| 15 | hecho | Un solo botón gestiona fuentes y categorías (+ engranaje) |
| 16 | hecho | Modelos verificados 2027-01-01 en docs oficiales: Gemini 3.8 Flash/Helium/Hydrogen/3.6/3.5-3.1 Flash-Lite (cuota gratis) y Carbon/Neon/3.1 Pro (pago); OpenAI GPT-6.3 Astra/6.2/6.1 Sol-Terra/6 Luna/5.4 mini; Claude Sonnet/Opus 5.6, Haiku 5.5, Fable 5.2. Carga dinámica GET /models con la clave + ID manual |
| 17 | hecho | Cuerpo completo traducido en el móvil al abrir, botón pequeño original/traducción |
| 18 | hecho | Hueco inferior, flotantes se atenúan al desplazar, banner sobre flotantes |
| 19 | hecho/parcial | Título 3 líneas, fuente arriba, resumen 2 líneas; limpieza HTML ya existía en el parser |
| 20 | hecho | Leída atenuada suave (0.72) solo texto, punto y título fuerte en no leída |
| 21 | hecho | Contador exacto + «actualizado hace…», título por categoría/fuente, marcar todo con deshacer |
| 22 | hecho | Buscador en vivo con X y sin-resultados; también en Descubrir y cajón de fuentes |
| 23 | hecho | Añadida marcada, ocultar añadidas, vista previa de titulares, tema/país con bandera, orden A-Z/sugeridas, recuerda país y sección |
| 24 | parcial | Ya existían editar/pausar vía propiedades, reparar URL y borrar; ahora borrar con deshacer. Falta reordenar arrastrando en el diálogo unificado (sí en Editar feeds) |
| 25 | hecho | Contadores por categoría/fuente, selección resaltada, plegar/desplegar todo, buscador |
| 26 | hecho/parcial | Orden, agrupar fecha/fuente y dedupe ya existían; añadidos no-leídos-primero y volver arriba. Comparar duplicadas: ver 50 |
| 27 | ya estaba | Vacío/error/sin fuentes con reintento y caché offline con fecha (actualizado hace…) |
| 28 | hecho/parcial | Etiquetas en iconos, objetivos ≥44 dp, pulsación larga = menú; TalkBack completo no auditado |
| 29 | parcial | Lector máx. 740 dp e insets; dos columnas lista+lector en desplegado no implementadas |
| 30 | ya estaba/hecho | Hueco de imagen, miniaturas con caché, sin imágenes y ahorro extremo; sin trabajo en fondo fuera del intervalo elegido |
| 31 | hecho/parcial | Progreso, tamaño, autor/fecha, minutos, guardar/compartir/escuchar ya existían |
| 32 | ya estaba | OPML importar/exportar y copia de biblioteca en el backup del launcher |
| 33 | hecho | Distintivo gratis/pago y recomendado, probar clave/modelo, aviso de nube, cancelar escucha ya existía |
| 34 | hecho/parcial | Gestos desacoplados (13/14/8); indicador de página y vibración: no añadidos |
| 35 | ya estaba | Marcar al abrir/al pasar/manual con deshacer; la lista conserva posición (LazyListState) |
| 36 | parcial | Aplicación inmediata y restablecer interfaz; vista previa en vivo solo en ajustes de apariencia existentes, buscador de ajustes no |
| 37 | ya estaba | Fallos agrupados en lista y cajón con reparar/pausar en propiedades |
| 38 | hecho/parcial | Vista previa en Descubrir; detección de duplicada por URL ya existía |
| 39 | hecho/parcial | Límite por fuente configurable; favoritas/silenciar temporal no |
| 40 | ya estaba | Reglas y focos por palabras en local |
| 41 | hecho/parcial | Resumen del día bajo demanda en Configuración; lectura por voz del resumen no |
| 42 | parcial | Compartir con enlace limpio de rastreadores; enviar a Notas/Obsidian y detección paywall no |
| 43 | ya estaba/parcial | YouTube con miniatura y reproductor interno; podcasts con reproductor propio no |
| 44 | parcial | Búsqueda por texto y focos guardados ya existían; filtros fecha/leído en búsqueda no |
| 45 | alternativa | Sin widget del Feed: el launcher ya tiene pantalla de widgets y un widget propio exige AppWidgetProvider + actualización; no se simula. Alternativa local: categoría inicial del Feed |
| 46 | parcial | Comandos de voz generales ya existían; comandos específicos del Feed no |
| 47 | hecho/parcial | Solo Wi-Fi para autoactualizar y manual por defecto; WebSub/push no (sin servidor) |
| 48 | hecho/parcial | Olvidar leídos tras N días; descarga offline de guardados ya vía caché |
| 49 | hecho/parcial | Enlaces compartidos sin utm/fbclid/gclid; sin imágenes remotas con ahorro; navegador privado no |
| 50 | alternativa | Dedupe agrupa repetidas pero no hay pantalla comparativa por medio |
| 51 | ya estaba/parcial | Resumir con IA bajo demanda en el lector; preguntas sobre la noticia no |
| 52 | hecho/parcial | Estado del Feed en Configuración (conteos sin URL ni claves); exportar informe no |
| 53 | hecho | Novedades una sola vez tras actualizar + en Configuración |
| 54 | alternativa | Sin accesos directos/tile: exigirían intents y servicio QS nuevos sin verificar en el Fold; no se simulan |
| 55 | hecho | Ahorro extremo: sin imágenes, sin traducción, actualización manual |

Límites honestos: sin compilación local ni CI en esta pasada, los cambios
Kotlin/Compose están revisados por patrón (imports, llaves, strings %,
apóstrofos) pero no compilados; la primera compilación real es la CI al
pedir la APK. Catálogo: las URL nuevas de portada se resuelven al añadir;
si un medio no declara feed, el resolver lo dirá en vez de guardar basura.

## Widgets 56-59 (2027-01-01, acumulados sin APK)

- 56: botones +/engranaje de la pantalla de widgets arriba a la derecha
  (defecto, como hasta ahora) o abajo a la derecha, elegible en Ajustes ›
  Pantalla de widgets › «Botones abajo»; abajo quedan sobre el inset de
  gestos y la lista reserva su altura para que la última fila pueda
  desplazarse por encima. Ajuste nuevo en la copia (`buttonsAtBottom`,
  ausente = arriba, copias antiguas intactas).
- 57: redimensionar ya no se atasca. Causas corregidas: el auto-scroll al
  crecer acumulaba delta invisible más allá del límite que había que
  deshacer antes de que encoger respondiera (ahora el delta se limita a
  los límites efectivos); el auto-scroll solo funcionaba creciendo (ahora
  también encogiendo con el asa inferior hacia arriba y viceversa, y con
  el signo correcto en el asa superior); un tamaño guardado fuera de los
  límites actuales del proveedor ya no salta de golpe, se acerca celda a
  celda. Además, steppers −/+ de alto y ancho en la píldora para cuando
  un asa queda fuera de pantalla. Test unitario nuevo
  `WidgetGridResizeTest` (sin ejecutar: no hay JDK local).
- 58: la barra al mantener pulsado un widget en la pantalla de widgets es
  una píldora flotante compacta (máx. 440 dp, esquinas 28 dp) con la fila
  de acciones y los steppers; color y escala quedan tras «Más opciones».
  En inicio/popups la barra sigue expandida como antes.
- 59: las asas de redimensionar (pantalla de widgets y editor popup)
  tienen la zona táctil de 48 dp mayoritariamente dentro del widget,
  alejada de los bordes de gesto, con exclusión de gesto del sistema;
  solo el punto visual queda sobre el contorno.

Límites honestos: sin compilación local ni CI en esta pasada (por
instrucción, no se lanzó APK); revisión por patrón de imports, llaves y
strings ES/EN. La primera compilación real es la CI al pedir la APK, y
el tacto de asas/píldora hay que probarlo en el Fold.


## Bloque de estabilización ChatGPT — 2027-01-02 (pendiente de compilación)

Base: 0087133, CI #24. Se acumulan cambios en `maiki/optimizacion-bateria`, sin fusionar PR #2 y sin lanzar Actions. No se modifican firma, applicationId, versionName, workflow ni datos del usuario. Estos cambios son de código fuente, no resultados medidos en el Fold.

| Punto | Estado en fuente |
|---|---|
| 60 | Dedupe de imágenes por URL/tamaño/tipo, contador de consumidores, máximo dos cargas simultáneas, cancelación al perder el último consumidor y timeouts menores. La interrupción de HttpURLConnection no garantiza cancelación instantánea de toda I/O nativa. |
| 61 | La caché conserva la última respuesta válida de fuentes fallidas durante refrescos parciales; las fuentes eliminadas se purgan tras una actualización válida. |
| 62 | Feed en RESUMED, precarga con visibilidad y presupuesto de 20 s, lecturas interrumpibles y timeouts menores; sigue pendiente el cliente HTTP con cancelación real y presupuesto global que conserve resultados parciales. |
| 63 y 71 | URI de IA validada, HTTP solo IP privada literal/loopback, sin redirecciones automáticas, límite de respuesta de 1 MiB, cabeceras nativas Anthropic solo a su host exacto. HTTP local sigue sin cifrar: preferir HTTPS. |
| 64 | Shizuku limita ejecución a 15 s, descarta salida y termina el proceso en caso de bloqueo. Probar en Fold. |
| 65 y 66 | No se omiten los párrafos posteriores al límite de 80; se conservan en original. Una cancelación no activa el backoff de descarga ML Kit. La UI de traducción parcial y cancelación de tareas internas de ML Kit siguen pendientes. |
| 67 | Motor de intervalos de widgets limitado a copias interactivas y en viewport; sin bucle si ninguna visible tiene intervalo. Los proveedores externos mantienen su autonomía. |
| 68 | Migración caché SQLite 2→3 (URL de suscripción independiente de nombre, estado de refresco); conserva hasta 50 artículos por fuente y evita reescribir filas de 304/errores ya cacheadas. Se conserva temporalmente el máximo de 100 artículos en el índice UI; paginación y equidad de fuentes pendientes. |
| 69 | Identidad única para filas del Feed incluso si se desactiva dedupe; marcado al desplazar según claves de filas y orden visible agrupado, no según offsets de cabeceras. |
| 70 | Las lecturas meteorológicas se difieren al primer plano y se cancela la tarea activa al salir. |
| 72 | Rechazo explícito previo de DOCTYPE, defensa de resolución de entidades, procesamiento seguro cuando disponible y comprobación del DOM. |
| 73 | Enlaces relativos resueltos; GUID/ID nativos para artículos sin enlace, conservando identidad por enlace de los artículos existentes. Soporte completo de xml:base y casos raros pendiente. |

Pruebas añadidas (todavía no ejecutadas en CI): VoiceActionsTest para endpoints privados y malformados; BuiltInFeedParserTest para enlaces relativos, GUID y DTD UTF-16; FeedCacheMigrationTest instrumentado para migración v2, nombres repetidos, preservación de fuentes y eliminación. La CI #24 corresponde a la base, no a estos cambios.

Antes de la próxima APK: revisar todo el diff, ejecutar tests y compilación cuando Maik lo autorice, subir versionCode sin variar versión visible, comprobar que la migración no pierde estados y efectuar pruebas instrumentadas y BBS en el Fold. No eliminar artefactos ni publicar una APK sin verificar. La siguiente fase (75–122 y parciales anteriores) permanece pendiente.


## Bloque 2 ChatGPT — red, autonomía y lector (pendiente de compilación)

Base del bloque: ab2dcc8. Cambios acumulados, sin publicar APK ni lanzar CI.

- **62 / 75–76 (avance):** controlador común ForegroundNetwork para las conexiones HTTP existentes del Feed, imágenes, extracción de artículos, resolución de fuentes y API de voz/IA. La cancelación interrumpe al trabajador y solicita desconexión de la conexión activa en IO, manteniendo el trabajador como hijo estructurado. DNS/TLS y llamadas nativas pueden tardar en finalizar; no se garantiza cancelación instantánea. Sin dependencias nuevas.
- **62 / 77:** presupuesto compartido de red de 25 s por refresco, reloj monotónico, hasta cuatro fuentes concurrentes y prioridad persistida para fuentes menos recientemente intentadas. Se conserva contenido cacheado y se reportan como timeout las fuentes no alcanzadas. La siguiente actualización manual continúa priorizando las pendientes. El presupuesto no es una garantía de duración total: una lectura bloqueante y la persistencia pueden añadir tiempo.
- **65 / 66:** traducción del cuerpo con presupuesto de 20 s y límite de 80 párrafos traducidos, conservando el resto. Se distingue traducción parcial en el lector (EN/ES), se preservan pares sustitutos de caracteres Unicode y se libera el cliente ML Kit al cancelar; las descargas de modelos gestionadas por el SDK podrían continuar.
- **76:** lectura y traducción del artículo vinculadas a RESUMED, indicadores de carga liberados con finally, botón para solicitar/reintentar extracción completa. Se cancela resumen al salir y se distingue cancelación de error. TTS espera inicialización, utiliza una frase cada vez, valida disponibilidad de voz y descarta callbacks de sesiones anteriores; detiene y libera el motor al pausar o cerrar el lector.
- **77:** modo ahorro extremo del Feed pasa a actualización estrictamente manual, sin primera carga automática, sin precarga/traducción/extracción automática ni descargas remotas de imágenes/iconos del lector y la lista. Lectura de caché y de estado de refresco en IO, solo al visitar el Feed. No cambia la preferencia preexistente del usuario ni el comportamiento normal fuera de ahorro extremo.
- **Pruebas nuevas:** ForegroundNetworkTest verifica retorno normal y desconexión/cierre estructurado de una conexión simulada que ignora interrupciones. Pendiente ejecución con el resto de tests; TTS, ciclo de vida de diálogos y comportamiento de ML Kit requieren pruebas instrumentadas/dispositivo.

Pendiente: controlador de actividad general de todas las superficies (75–76 parcialmente abordados), diagnóstico de energía, catálogo y recomposiciones, paginación/equidad del índice, Fold y gestos, buscador y demás funcionalidades 78–122. Sin cambiar versionCode, versionName, paquete, firma, workflow ni PR. No se declaran resultados energéticos ni compilación hasta verificarlos.


## Bloque 3 ChatGPT — catálogo, Compose y Vista Health (pendiente de compilación)

Base: 25bd482. Se mantiene la arquitectura incremental existente y se continúa en la misma rama sin modificar el pipeline de compilación.

- **75–76 / 78 (avance):** al abandonar el primer plano se cancelan cargas opcionales de catálogo, perfiles, espacio privado y descubrimiento de packs; las revisiones pendientes se retoman al volver. No se cancelan las escrituras de preferencias iniciadas por el usuario. Se añaden puntos de cancelación durante decoración de aplicaciones y se restringe la publicación de la vista previa al primer plano.
- **78:** vista previa de inicio prioriza favoritos como antes y publica después lotes de 48 aplicaciones personales. La caché desechable tiene límite de 64 MiB de archivo y 6 MiB de texto Base64 por icono; se comprueban dimensiones antes de decodificar (máximo 2048 × 2048). Si supera límites, la vista previa se descarta o se omite y sigue disponible el catálogo en vivo. Hash de iconos con un buffer de una fila y comprobaciones de cancelación. No se modifica la caché privada.
- **79 (avance):** cálculo de miembros de categorías del cajón depende explícitamente del catálogo, identidades, perfiles, visibilidad, notificaciones de categoría y estadísticas de uso, no del estado completo del launcher. Se conservan las comprobaciones de privacidad. Medir en dispositivo para verificar reducción de recomposiciones y ausencia de regresiones.
- **80 / 81 / 121 (primera implementación):** Vista Health en Ajustes avanzados. Captura puntual de batería del dispositivo, temperatura, carga, ahorro Android, estado térmico (API 29+), PSS del proceso, memoria Java y CPU acumulada; segunda captura permite CPU media relativa a un núcleo. Compartir informe de texto mediante selector Android, exclusivamente a petición del usuario. Sin permisos nuevos, servicios, telemetría ni bucle periódico. Las métricas de batería/temperatura son del dispositivo y no atribuyen consumo a Vista; CPU no equivale a mAh. Los datos no están persistidos ni contienen nombres de apps, identificadores, artículos o claves. Faltan jank/frame timing, mediciones BBS/Perfetto y diagnóstico energético de intervalos largos.
- **Pruebas añadidas:** VistaHealthTest (delta CPU normal, multicore, cero y muestras inválidas). Pendiente ejecutar CI; comprobar arranque en frío, perfiles bloqueados/desbloqueados, catálogo tras pausa, cambios de tema y packs, categorías dinámicas, temperatura y compatibilidad plegada/desplegada. Verificar que la vista previa de lotes no introduce más trabajo de Compose del que ahorra.

Continúan pendientes las funciones 82–120 y 122 no desarrolladas, los parciales previos y completar 121. No se ha compilado ni cambiado versión, firma, paquete, secretos o rama principal.


## Bloque 4 ChatGPT — adaptación Fold, lector y navegación (pendiente de compilación)

Base: f1eb92b. La nueva interfaz utiliza el ancho real disponible, no identifica el modelo de teléfono ni impone una orientación.

- **83 / 85:** lector adaptable con lista y artículo simultáneos a partir de 680 dp útiles, escalado según el tamaño de letra de Android. Dos paneles (44 % y 56 %) en noticias, pendientes, historial, guardados y etiquetas; los paneles de administración conservan el ancho completo. En ventana compacta se mantiene el diálogo del lector. Preferencia `adaptiveReader` activada de forma predeterminada en ventanas suficientemente anchas; se puede desactivar en Ajustes del Feed. Sin migración de Room: se guarda en el JSON existente.
- **84:** selección elevada fuera de los elementos de la lista, de forma que el filtro no leídos o el marcado como leído no destruya el lector. La sesión comparte el estado de desplazamiento, texto cargado, traducción y preferencia original entre presentación compacta y expandida. Se guardan metadatos acotados del artículo y banderas de restauración, no el cuerpo ni imágenes, en el estado de instancia Android. Al recrearse la actividad, el texto se recupera de caché o fuente; el lector espera contenido antes de medir la lista. El índice y offset de lectura se retienen en memoria/estado guardado; no se garantiza la misma línea exacta cuando cambia la fuente, longitud del texto o traducción. No se promete continuidad tras borrar caché o forzar detención.
- **86 / 87:** indicador opcional del escritorio y vibración opcional al completar un cambio de página, ambos desactivados de fábrica y persistidos en el JSON de ListAppearance. Solo se ofrecen páginas existentes; se permite navegar con un toque y se respeta el ajuste global de vibración. Se oculta durante desplazamiento, edición u overlays que bloquean la navegación.
- **88 / 89 (avance):** deslizamiento físico a la derecha para opciones de artículo, también en RTL, dejando el sentido contrario para el paginador. La apertura del lector cierra el teclado, los paneles de configuración no reciben el lector compacto por error y el botón atrás cierra primero el panel lector cuando corresponde. La barra de acciones permite desplazamiento horizontal cuando no cabe. Falta prueba física de arbitraje de gestos, IME y navegación predictiva.
- **90 (avance):** puntos de página con semántica seleccionable, etiquetas EN/ES y objetivo táctil de 48 dp; selección visual/semántica del artículo en dos paneles; controles de tipografía y etiquetas del lector se ajustan a varias líneas; botones del lector de 48 dp sin duplicar la descripción accesible. Falta validación TalkBack en Fold.
- Protección de notas: la limpieza de artículos leídos no elimina estados con etiquetas, anotaciones o resaltados.
- **Pruebas añadidas:** FeedAdaptiveLayoutTest verifica ancho compacto/expandido, escalado tipográfico, dimensiones inválidas y valores predeterminados. Pendiente ejecución, junto con pruebas instrumentadas de cambio de tamaño, apertura desde no leídos, rotación, texto completo, navegación atrás y accesibilidad.

La preferencia adaptativa se ha activado para anchos suficientes sin modificar las preferencias anteriores ni la estructura de datos. El indicador y la vibración son opt-in. La presentación real, los márgenes y el umbral deberán confirmarse en el Fold. No se han compilado los cambios, disparado CI, alterado versión, firma, paquete, workflows o rama principal. Próximo bloque: diagnóstico de modelos de traducción (82), funciones de Feed (91–99), voz (100–108), Shizuku/widgets (109–117) y módulos diferenciales (118–122), con parciales anteriores aún abiertos.


## Bloque 5 ChatGPT — fuentes, búsqueda, biblioteca y exportación (pendiente de compilación)

Base: be765c2. Se mantiene la misma rama y no se modifica el pipeline.

- **91:** fuentes favoritas y silenciadas por URL de suscripción (no por nombre). Filtro de fuentes favoritas; las silenciadas se ocultan del flujo general pero siguen actualizándose y pueden abrirse individualmente. Se trasladan las preferencias al reparar URLs. Reordenación por identidad, flechas y gesto en el tirador; controles adaptados a ventanas estrechas. Los nombres repetidos se distinguen en filtrado y contadores cuando existe URL en la caché; las filas antiguas sin URL solo se asignan por nombre inequívoco.
- **92:** búsqueda local sin distinguir mayúsculas o acentos, frases entre comillas, exclusiones con guion y campos title:, source:, tag: e is: (read/unread/starred/saved/later y equivalentes españoles definidos). Solo busca sobre el índice de noticias disponible o la sección de biblioteca actual; no consulta Internet ni indexa todo el texto de cada artículo. Sigue pendiente ampliar/paginar el índice (68).
- **93 (avance):** comparación local de titulares de medios diferentes con coincidencia léxica conservadora y ventana temporal de tres días cuando hay fecha. Hasta ocho sugerencias, sin fusionar ni eliminar noticias y sin afirmar equivalencia factual; se puede abrir cada artículo. No se agrupan automáticamente todas las noticias.
- **95:** exportación manual de artículo, texto disponible, etiquetas, notas y resaltados a Markdown mediante CreateDocument de Android. Se puede seleccionar una ubicación accesible para Obsidian; no descubre ni sincroniza bóvedas, no requiere permiso de almacenamiento general. Cabeceras de metadatos bilingües parcialmente (Source/Published/Original/Tags y Notes / Notas). Validar selector, recreación de actividad durante exportación y lectura real del archivo en Obsidian.
- **98 (avance):** validación de enlaces HTTP(S) antes de abrir originales o enlaces del lector, rechazo de credenciales y esquemas ajenos, limpieza de parámetros de seguimiento conocidos al compartir/exportar preservando codificación y parámetros significativos. No es una política completa de protección frente a destinos privados o redirecciones; no modifica la URL de apertura para evitar romper enlaces firmados.
- **99 (avance):** sección específica de artículos favoritos, separada de guardados y pendientes; filtros de noticias no ocultan la biblioteca. Identidad de instantáneas de artículos sin enlace preservada mediante ID; conserva URL de fuente. Las entradas protegidas por favoritos, guardado, etiquetas o anotaciones tienen prioridad sobre historial ordinario; actualizaciones masivas en una sola copia de mapas. Los límites de historial siguen siendo 1000 estados / 500 instantáneas, pero el contenido protegido puede superar dichos límites para evitar borrado silencioso. Para bibliotecas grandes queda pendiente almacenamiento dedicado y límites explícitos; no se garantiza conservación del cuerpo completo sin conexión ni tamaño ilimitado de copias de seguridad.
- **Pruebas añadidas:** FeedAdvancedTest cubre búsqueda, coincidencias, identidad sin enlace, retención, exportación y enlaces. Comprobación estática realizada de referencias nuevas vista_feed_ en recursos EN/ES: sin claves ausentes ni duplicadas. Las pruebas unitarias, compilación y pruebas de dispositivo no se han ejecutado.

Pendientes de este bloque ampliado: 82 (gestión de modelos), 94 (podcasts), 96 (widget Feed), 97 (resúmenes multiartículo y preguntas), completar parciales de 93/98/99 y la paginación 68. Continúan los bloques 100–122 no terminados. No se cambian versionCode, versionName, paquete, firma, secretos, workflow ni rama principal.


## Bloque 6 ChatGPT — modelos, podcasts y comparación local (pendiente de compilación)

Base: 8dee458. Se mantiene la misma rama sin modificar el pipeline.

- **82:** gestor de modelos de traducción ML Kit en Ajustes del Feed. Inventario de idiomas descargados, búsqueda, descarga manual solo con Wi-Fi y borrado con confirmación; inglés integrado excluido de operaciones. Usa RemoteModelManager y comparte el semáforo de traducción; cierra los clientes antes de borrar modelos. No añade dependencias. El SDK puede terminar descargas independientemente del diálogo; si la traducción automática está habilitada puede descargar de nuevo un modelo borrado. No se muestran tamaños individuales estimados como si fueran medidos. Referencia de API: https://developers.google.com/ml-kit/language/translation/android.
- **94 (primera implementación):** detección de adjuntos con MIME audio/* y URL inicial HTTPS en RSS/Atom/JSON Feed, sin reproducir ni descargar automáticamente. La caché SQLite pasa de 3 a 4 de forma aditiva, guardando audio_url; los validadores anteriores se invalidan una vez para recuperar metadatos de podcasts en los siguientes refrescos. Se conservan las URLs de episodios en biblioteca y restauración del lector. Reproductor MediaPlayer abierto manualmente, con foco de audio, estado de preparación, progreso durante reproducción, pausa/reanudación dentro del diálogo y parada. Libera el reproductor y el foco al pausar, cerrar, salir del primer plano, perder el foco o recibir aviso de desconexión de auriculares. No hay servicio, wake lock, descarga de episodios, notificación persistente ni reproducción en segundo plano. La compatibilidad real de formatos, redirecciones del reproductor, latencia y foco de audio requiere pruebas en Android; la validación de la URL inicial no garantiza todos los destinos de red internos de MediaPlayer.
- **97 (avance):** comparación local de fragmentos por medio, con hasta nueve fuentes disponibles, y búsqueda de evidencia textual sobre una pregunta por coincidencia de palabras. Solo utiliza resúmenes locales, sin enviar textos a proveedores de IA ni simular una respuesta factual. No es un asistente generativo ni una comparación de todos los artículos completos.
- **Pruebas añadidas:** reconocimiento RSS y Atom, rechazo de adjuntos no audio/HTTP/credenciales, restauración de episodios, coincidencias de preguntas, ausencia de coincidencias y migración instrumentada 3→4. Comprobación estática de 20 referencias nuevas de recursos EN/ES: sin claves ausentes ni duplicadas. No se ejecutaron pruebas ni compilación.

Pendientes: widget propio de noticias (96), paginación (68), persistencia offline del texto completo (99), comparación multiartículo completa y BYOK opcional (97), ampliación de comandos de voz y configuración IA (100–108), Shizuku/widgets (109–117) y módulos diferenciales (118–122). No se cambian versionCode, versionName, paquete, firma, secretos, workflow ni rama principal.
