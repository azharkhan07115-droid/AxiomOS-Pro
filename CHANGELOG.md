# Cambios

## 0.11.2

- Las vistas previas y las variantes por pulsación larga aparecen sobre su tecla.
- El teclado conserva la pulsación activa si la aplicación reinicia la conexión
  con el mismo campo de texto.
- La pestaña de emojis recientes guarda hasta 48 emojis con sus variantes.
  El historial se oculta en campos privados y no registra lo que se escribe en ellos.

## 0.11.1

- El panel de emojis reúne 3.944 secuencias de Unicode 17 en nueve categorías.
  Mantén pulsado un emoji para elegir entre las variantes que admite Android.

- El teclado conserva la primera letra de cada palabra al escribir rápido.
  Solo dos espacios consecutivos activan el atajo de punto.
- Con Fingerprint shortcut activo, deslizar hacia arriba sobre el reloj o
  tocar el acceso ampliado muestra la pantalla nativa de Android. El sistema
  decide si admite huella. El botón de PIN sigue disponible.
- Vitreo descarta los avisos de encendido pendientes al volver al bloqueo
  nativo y conserva la notificación elegida durante la autenticación.

## 0.11.0

- Vitreo Keyboard opcional en el mismo APK. Se habilita y selecciona desde
  Settings → Keyboard con la autorización de Android.
- 100 perfiles con 76 distribuciones locales basadas en FlorisBoard 0.5.2.
  Cambio con el globo, variantes por pulsación larga, composición de hangul,
  kana, Telex y candidatos chinos mediante Zhengma.
- Temas claro, oscuro y Cyberpunk, altura, separación, fila numérica,
  vibración y desplazamiento del cursor con la barra espaciadora.
- Tamaño, tipografía y margen inferior independientes en vertical y horizontal,
  modo a una mano, símbolos secundarios, vista previa y sonido opcional.
- Actualizadas las acciones de compilación y la dependencia JSON de pruebas.

## 0.10.20

- Home carga los iconos que necesita y acota la caché. Los cambios de paquetes
  que llegan durante una consulta se aplican antes de guardar el escritorio.
- Liquid Glass aplaza la primera compilación de cada panel hasta que se asienta
  la transición. Mantiene la refracción durante el movimiento una vez disponible.
- El desbloqueo espera el resultado de Android aunque Vitreo recupere el foco
  antes. Home elimina la pausa inicial de la entrada radial y muestra los iconos
  en reposo si la cuadrícula llega después del primer fotograma.
- La galería de widgets reutiliza vistas previas más pequeñas. Cinco fondos de
  Cyberpunk se empaquetan como WebP sin pérdida.
- La release arranca el APK firmado en Android 12 y 15 y falla si Android registra
  un ANR de Vitreo durante las comprobaciones.

## 0.10.19

- Recupera la entrada radial al desbloquear directamente en Home. Los iconos
  exteriores inician el movimiento y cada icono vuelve a su celda. La animación
  empieza cuando Android descubre Home y el escritorio está listo. Si se
  interrumpe, Home recupera los iconos automáticamente.
- Los modos de iconos de iOS conservan el icono original a color cuando una app
  no ofrece una silueta monocroma válida. Clear ya no tiñe una capa opaca entera.

## 0.10.18

- Corrige el escritorio vacío después de desbloquear directamente a Home.
  Si Android no completa el inicio de la transición o deja de enviar
  fotogramas, los iconos recuperan su posición sin salir de Home. Las señales
  que llegan después de la recuperación no reinician la entrada.

## 0.10.17

- Home prepara la entrada de los iconos con la pantalla apagada. Al desbloquear,
  los iconos empiezan en su posición de entrada y ya no aparecen colocados antes
  de animarse. Una señal de apagado que llega después de encender la pantalla no
  mueve un escritorio que ya está visible.

## 0.10.16

- El reloj moderno de la pantalla de bloqueo vuelve a tener un tirador de
  esquina para alargarlo o encogerlo. El rango se adapta al espacio de la
  vista previa y el panel de reloj mantiene un ajuste de altura accesible.
- Home reúne los iconos una sola vez tras desbloquear sobre el escritorio.
  Al regresar desde una app abierta en Home, el escritorio recupera su escala
  con un movimiento corto y el icono de origen se asienta en su sitio.
  Recientes y las ventanas flotantes no reproducen la entrada de desbloqueo.

## 0.10.15

- Rendimiento: Home reutiliza el catálogo en regresos rápidos; los cambios de
  paquetes se agrupan en una consulta pendiente. Los nombres y los iconos de Home
  y Dock aparecen antes de terminar de procesar el resto de la biblioteca. Las apps
  recién instaladas se publican junto a su disposición para que una acción rápida
  no se adelante a su incorporación al Home.
- El reloj actualiza sus consumidores sin recomponer todo el escritorio cada
  segundo. La animación de regreso se recupera al reanudar la actividad.
- Fondos: caché compartida y limitada para Home y Lock Screen, decodificación
  acotada y miniaturas más económicas. El editor agrupa cambios rápidos de dim;
  la galería del editor carga las vistas visibles.
- Notificaciones: lectura de estado, nombres e iconos fuera del hilo principal;
  las ráfagas de publicaciones y cambios de ranking se agrupan y se descartan
  resultados pendientes al desactivar el acceso.
- Persistencia: lectores y escritores del mismo archivo comparten transacción,
  también cuando pertenecen a instancias distintas del almacén.
- Lock Screen: recuperación de autenticación interrumpida por apagado rápido,
  protección frente a callbacks atrasados y salida a Android si la petición no
  responde. Recuperación inmediata cuando la señal de apagado llega después del
  encendido, sin ampliar la ventana ni repetir intentos tardíos. Se mantienen la
  autenticación y el bloqueo seguros de Android.
- Cámara y linterna: respuesta háptica del sistema y feedback de pulsación;
  respeta las preferencias de vibración. Accesos opcionales y ocultables.
- Personalización: widgets eliminables desde la vista previa, área Add Widgets,
  orden y posición configurables. Tamaño del reloj en el editor y altura ajustada
  al espacio disponible para mantener los controles de desbloqueo accesibles.

- Documentación reorganizada por uso, desarrollo y diseño, con guías actualizadas
  y un README más conciso. Nueva galería del APK firmado 0.10.14 con capturas de
  iOS 26, iOS 16 Classic y Cyberpunk, perfiles de ejemplo y procedencia verificable.

## 0.10.14

- Home: arrastre con hueco y recolocación en directo, conservación del punto de
  agarre y aterrizaje suave. En edición los iconos se arrastran sin otra pulsación
  larga. Cancelar conserva el orden guardado; soltar lo guarda una sola vez.
- Gestos: mejor detección de deslizamientos diagonales, páginas vecinas preparadas
  y corrección de la animación de cambio de página desde el borde que podía
  cancelarse a mitad. Las carpetas mantienen la espera deliberada sobre otro icono.
- Lock Screen: efecto de profundidad experimental, opcional y desactivado por
  defecto. Segmentación local de personas con modelo incluido, sin Play Services;
  conserva el fondo habitual cuando el recorte no sea fiable o tape demasiado la
  hora. Notificaciones y controles de desbloqueo quedan despejados.
- Cyberpunk: variantes de David, Lucy, Rebecca y Kiwi con paletas completas y
  cuatro fondos originales incluidos. Se pueden aplicar solo los colores o el
  estilo con fondos para Home y Lock Screen. Se conservan las facciones existentes
  y las preferencias de efectos, movimiento y seguridad.

## 0.10.13

- Centro de Control (Control Center) renovado con fidelidad iOS 18 e integración Android:
  - Módulo de conectividad 2x2 actualizado con los 4 botones esenciales estilo iOS: Modo Avión (naranja), Datos Móviles / Red Celular (verde con detección en tiempo real), Wi-Fi / Internet (azul con panel emergente nativo de Android) y Bluetooth (azul).
  - Acceso directo a la página expandida de conectividad con botón dedicado y navegación rápida de vuelta.
  - Reproductor multimedia Now Playing en Control Center con indicador animado de ecualizador en tiempo real durante la reproducción de audio, carátula en alta definición y controles de transporte pulidos.
  - Manija inferior de descarte (`controls_dismiss_handle`) interactiva con soporte para toque y deslizamiento gestual hacia arriba.
- Centro de Notificaciones (Notification Center) estilo iOS Cover Sheet:
  - Estructura y atmósfera iOS Cover Sheet con fecha localizada dinámica y reloj de gran escala con sombras realistas.
  - Tarjeta Now Playing integrada en el Notification Center si hay audio en reproducción (carátula, artista, título, barra de progreso seekable, ecualizador animado y controles previos/pausa/siguiente).
  - Agrupación inteligente de notificaciones por aplicación con soporte para pilas colapsables ("X notificaciones de [App]") y expansión en un toque estilo iOS.
  - Tarjetas de notificación con icono de app en squircle, título, texto, botones de acción directa en píldoras translúcidas y descarte gestual por deslizamiento hacia la izquierda con acción "Clear".
  - Barra de acciones inferior estilo iOS Cover Sheet con botón circular de Linterna con estado activo en tiempo real, manija de cierre central y botón circular de Cámara para acceso instantáneo.

## 0.10.12

- Pantalla de bloqueo / Fondo de pantalla independiente:
  - Añadida opción y toggle explícito "Separate wallpaper from Home" tanto en los Ajustes de la Pantalla de Bloqueo como en el editor interactivo de personalización.
  - Permite configurar un fondo de pantalla propio e independiente de la colección para el lock screen sin afectar al Home Screen, manteniendo el dimming y ajustes personalizados.
  - Cuando la opción está desactivada, el lock screen sigue automáticamente el fondo, foto, recorte y paleta del Home.
  - Renovado el selector de fondos en los Ajustes de Pantalla de Bloqueo con tarjetas de vista previa miniaturas completas, bordes redondeados e indicador visual de selección activa.

## 0.10.11

- Barra inferior / Quickhack Dock:
  - Se sustituye limpiamente la barra de navegación inferior en lugar de superponer elementos. Al activar el dock cyberdeck, la navbar se reemplaza por completo por el chasis Quickhack Cyberdeck modular con buffer de memoria, telemetría y bahías individuales para cada slot con indicación `01`-`04`.
  - Se elimina la doble tarjeta superpuesta y se quitan los fondos y bordes redundantes bajo los iconos dentro del dock.
  - Al desactivar el efecto, el dock se muestra limpio sin superposiciones ni líneas residuales.
- Colores de facciones de Night City unificados y cohesivos:
  - Corrección completa del perfil de color de facción: ahora la facción elegida (Kiroshi Optics, Arasaka Corpo, Netrunner Deep-Net, Trauma Team) transforma de forma integral y armónica todo el launcher.
  - La paleta de facción se propaga dinámicamente a la barra de estado y raíl HUD, switches, sliders del Centro de Control, botones y badges de batería/wifi/bloqueo, widgets de reloj y calendario, tarjetas de notificación, iconos y selectores de temas.
  - Añadida vista previa con muestras de color (accent, structural, info) en el selector de facciones de Ajustes.

## 0.10.10

- Comprehensive fix and modular activation for all 15 Cyberpunk 2077 Night City effects:
  - App icons & HUD framing:
    - Fixed Cyberware Tier Rarity Pips (`CYBER_EFFECT_TIER_PIPS`): moved from clipped cut corner to the top-start anchor, featuring 5 distinct cyberware rarity tiers (Common white-gray, Uncommon green, Rare cyan, Epic purple, Legendary/Iconic gold) with high-contrast diegetic chip corners and indicator dots.
    - App Icon Diegetic HUD Styling: normal installed apps now feature cyberpunk HUD corner brackets, subtle telemetry grid backing, and faction-adaptive borders so non-bundled apps integrate naturally into Night City.
    - Tactile Relic RGB Press Glitch (`CYBER_EFFECT_PRESS_GLITCH`): animated 160ms burst on tap and press, rendering displaced red and cyan chromatic aberration channels and scanline interference across app tiles.
  - Settings modular visibility:
    - The "Night City modular effects" section and all 15 toggles are now directly visible and customizable whenever the Cyberpunk theme is selected, decoupled from the Immersive preset.
  - Ambient and surface effects:
    - Reticles, telemetry, bloom, cyberspace grid, acid rain, scanlines, and glitch effects now dynamically render whenever toggled on and adapt to the active faction's color profile (Kiroshi, Arasaka, Netrunner, Trauma Team).
    - Quickhack Dock (`CYBER_EFFECT_QUICKHACK_DOCK`): updated with faction-adaptive bus sockets, corner ticks, and memory rails.
    - Control Center Sliders (`CYBER_EFFECT_CYBERWARE_CONTROLS`): updated with active faction accent neon fill, ladder rungs, and percentage readouts.
    - Standalone Home Widgets: standalone Clock and Calendar widget cards on Home now dynamically adapt to Cyberdeck digital RAM chronometers and Data Shard calendar cards in Cyberpunk theme.

## 0.10.9

- Major Cyberpunk 2077 HUD & immersion overhaul with full modular customization:
  - Night City Factions: Selectable sub-theme color profiles in Settings → Themes & Icons (Kiroshi Optics Yellow & Red, Arasaka Corporate Blood Red & Carbon, Netrunner Matrix Green & Cyan, Trauma Team Medical Cyan & Amber).
  - Kiroshi Optics HUD Reticles: Diegetic corner brackets `[ + ]`, ocular distance scales, and azimuth telemetry along screen perimeters.
  - Relic Malfunction Press Glitch: Tactile chromatic aberration and RGB split (red/cyan channel displacement) when tapping icons and interactive surfaces.
  - Cyberware Rarity Tier Pips: Distinctive angled rarity pips (Iconic Gold, Tier 5 Purple, Tier 4 Cyan) on app icons, emulating installed cyberware modules.
  - Cyberdeck RAM & Shard Widgets: Redesigned widgets featuring live military chronometer `21:42:08 SEC`, active segmented RAM buffer graph `[■■■■■■■□□□]`, and Militech Encrypted Data Shard calendar with clearance telemetry.
  - Quickhack Dock Tray: Themed dock featuring segmented deck slots `[01]`, `[02]`, `[03]`, `[04]` connected by printed circuit traces and status indicators.
  - Netwatch Terminal Search: Home search pill styled as an authentic `NETWATCH // QUERY █` prompt with block cursor and Rajdhani typography.
  - Holocall Notifications: Alert cards styled as incoming fixer holocalls and high-clearance encrypted shard transmissions.
  - Segmented Cyberware Sliders: Control Center volume and brightness sliders with stepped digital ladder meters and percentage readouts.
  - Modular Effects Toggles: All 15 Cyberpunk effects can be individually enabled or disabled in Settings → Themes & Icons.

## 0.10.8

- Fidelity overhaul for iOS 16 Classic and Modern Liquid Glass materials:
  - iOS 16 Classic: Pure silky Gaussian blur without sharp wallpaper bleed-through, refined translucent Apple material opacities for the Dock, folders, cards, and capsules, subtle 0.5dp hairline perimeter border for dark and light modes, and soft 3dp elevation drop shadows.
  - Modern Liquid Glass (iOS 26): Light/dark adaptive beveled specular edge highlights with ground occlusion on light cards, rich crystalline and smoked obsidian transmission body, and continuous C2 refractive curvature.
- Dynamic theme-adaptive styling for built-in widgets:
  - Calendar widget: Fully adopts regular glass material, transitioning from a flat opaque card to authentic iOS frosted glass with dynamic dark/light typography (system red day name, white numeral in dark mode, charcoal in light mode).
  - Clock widget: Dial and hands adapt dynamically to dark and light modes (black dial with white hands and orange second hand in dark mode, white dial with charcoal hands in light mode).
- Home folders & Dock fidelity: Updated squircle corner ratios and authentic Apple system material opacities.

## 0.10.7

- Fix Clock widget card bounds and column gutter alignment: widgets now align pixel-perfectly with icon columns and provide full shadow clearance, completely eliminating left-edge clipping.
- Free widget movement across the entire Home screen: Clock, Calendar, and native widgets can now be dragged, moved, or swapped across any column, row, and page.
- Immediate drag in edit (jiggle) mode: touching any app icon or widget and moving starts dragging immediately without needing an awkward second long press, matching iOS SpringBoard.
- Authentic live widget drag preview: dragging Clock, Calendar, or native widgets renders a live elevated preview scaled to 1.05x with iOS drop shadow floating under finger.
- Add "Reset Position to Top of Home" shortcut in Builtin Widget Editor to quickly return Clock or Calendar to the top grid row.
- Harmonize Calendar widget drop shadow with GlassPanel elevation.

## 0.10.6

- Fix Clock widget horizontal offset and padding on Home screen so dial marks, hands, and drop shadow never clip or get cut off on the left.
- Decouple Clock and Calendar widgets: each can now be enabled, placed, and edited individually on the Home screen.
- Introduce Builtin Widget Editor with live interactive widget previews, Home screen visibility toggles, and direct removal.
- Allow configuring custom linked applications for Clock and Calendar widgets, with a dedicated searchable application picker and graceful fallback to system apps or search discovery when no default is present.
- Refine Clock widget dial geometry with 12 baton index marks, authentic baton hour/minute hands, orange second hand with counterweight tail and orange center cap.
- Refine Calendar widget layout with localized system day of week in iOS Red (#FF3B30), large SF-style numeral, and localized month/year subheader.

## 0.10.5

- Implement strictly critically damped spring physics (damping ratio = 1.0) across all panels,
  menus, switches and navigation transitions to eliminate unnatural oscillations and mirror
  Apple Fluid Interfaces.
- Add authentic tactile icon press response: 0.92 scale compression with a subtle dark scrim
  overlay and snappy return spring.
- Upgrade icon squircle geometry (IconShape) to a 192-point continuous superellipse, eliminating
  polygonal faceting on high-DPI displays.
- Introduce organic, multi-axis icon jiggle mode with alternating rotation (±2.2°) and 2D
  translation jitter (X/Y) with randomized phase and frequency across icons.
- Add counterweight tail and secondary orange cap to the live Clock icon; localize live Calendar
  day name to the system locale with iOS system red header.
- Smooth out return-to-home arrival zoom transition to match iOS SpringBoard's natural deceleration.

## 0.10.3

- Refine iOS 26 Control Center using the supplied component kits: larger primary
  network buttons, a grouped expansion target, restrained press feedback and
  smoothly settling sliders. Reserve readable space for compact media metadata.
- Give iOS 16 distinct controls, single-page navigation, Screen Mirroring,
  neutral frost, dock/search/menu geometry and grouped-settings corners.
- Render the Classic lock clock solid and unstretched while retaining the saved
  modern glass/height preferences for switching back.
- Refine original control symbols and notification typography, reuse real app
  icons and animate expanded notification height without overflowing actions.
- Follow actual text color for regular glass, including light-theme overrides;
  soften the outer optical lip while retaining continuous refraction and a quiet
  center. Keep Reduce Motion, opaque panels and Cyberpunk behavior.
- Morph island corners with its current geometry and refine expanded actions,
  preserving committed-frame handoff, overlay coexistence and immediate lock cleanup.
- Document the reviewed repositories and local Figma component records; add
  contrast, navigation, corner-motion and theme screenshot verification.

## 0.10.2

- Hand off island coordinate spaces only after a hardware frame is submitted,
  preserving the previous surface until its replacement can draw. Release its
  input immediately and avoid moving an old fullscreen buffer into the capsule.
- Disable additional Android 14+ overlay-window movement and start entrance motion
  after the window's first committed draw.
- Continue interrupted morphs from the visible frame, retain fullscreen coordinates
  through collapse, and ignore stale completion callbacks after a new transition.
- Expand an arriving capsule from its currently visible width and opacity when
  tapped before its entrance finishes.
- Avoid rebuilding the island for unchanged appearance or foreground refreshes.
- Keep outgoing search cleanup from closing the IME of a newly opened editor.
- Add native checks for compositor position, rapid reversal and mid-collapse
  replacements while preserving reduced-motion behavior and permission cleanup.

## 0.10.1

- Match Aoede's centre-opening/closing notification capsule: 280 ms horizontal
  entrance and 180 ms exit, anchored to the capsule even with offset handles.
- Release input immediately on exit; remove retiring windows on replacement,
  screen-off and permission loss. Keep Reduce Motion / Battery Saver immediate.
- Add Android banner setup under Dynamic Island, with recent app/category
  shortcuts and an optional, reversible ADB guide for system-wide heads-up control.
  Notifications remain enabled; no notification cancellation or new permissions.
- Verify real native motion, interruption cleanup, reduced motion and category
  navigation while preserving notification delivery.

## 0.10.0

- Preserve Home when dismissing Aoede and other floating panels; only real app or
  Overview departures prepare the radial icon arrival.
- Default Lock Screen to Android’s native status bar. One explicit custom-bar
  switch now applies to both Home and Lock Screen.
- Show real app icons, grouped counts and timestamps on private lock notification
  cards while keeping message contents behind native authentication.
- Add optional notification Dynamic Island above apps, with compact/expanded
  motion, Open/Dismiss, all twelve Aoede placement controls, previews, accessibility
  timeouts and independent Android permission/activation controls.
- Add conservative music-island detection, configurable reserved space, pause/below
  policies and manual coexistence controls for other overlays.
- Organize Settings by Home/appearance, lock/notifications/panels and maintenance.
- Cover focus-only foreign overlays, native notification interactions, permission
  revocation, screen-off cleanup and shared status-bar behavior on emulators.

## 0.9.0

- Add direct HTTPS release-file fallback for unavailable/rate-limited GitHub API,
  server retry deadlines, pinned metadata/checksums and legacy APK-length lookup.
- Raise icon preferences to 100 dp. Opened folders match actual Home icons; App
  Library defaults to matching Home and offers its own size with adaptive grids.
- Drag a held app directly over another app/folder without first entering Edit;
  show hover/readiness feedback before grouping and retain the stationary app menu.
- Add an explicit multi-app folder creator in Edit Home.
- Add optional iOS 16 Classic with uniform frosted panels, restrained shadows and
  original colored icons; retain iOS 26 optical preferences when switching back.
- Remove the artificial inset rim in hardware and cached glass. Smooth the optical
  transition while retaining visible edge refraction and a stable text-bearing centre.

## 0.8.1

- Default Today News to direct publisher RSS, without Google services or accounts;
  retain optional Google News and a configurable independent publisher fallback.
- Add cover photos and article thumbnails from publisher RSS, lazy image loads,
  a photo toggle and bounded image memory/disk caches.
- Explain network-permission, DNS, timeout, TLS and provider failures; add a total
  news-request deadline, useful retry/settings actions and explicit loading state.
- Keep offline headlines, photos and source attribution isolated by provider,
  edition and topic; migrate existing preferences without changing widget layouts.

## 0.8.0

- Add stable GitHub self-updates with automatic daily checks, unmetered downloads,
  progress, manual controls and Android installation consent when required.
  Verify release SHA-256, identity, newer version and installed signing certificate.
- Add optional Google News in Today, with edition/topic selection, refresh,
  bounded offline headlines and preserved widget layouts when switching back.
- Show privacy-preserving lock notification cards independently of Home panels;
  authenticate with Android before opening a notification.
- Return the custom lock surface to native keyguard after configurable inactivity
  and handle notification activity launches correctly on Android 14/15.


## 0.7.1

- Fix stale glass in App Library while scrolling: moving cards resample the wallpaper without requiring a press. Observe actual placement changes during drawing, retaining cached textures and the existing parent-animation tracking.
- Add native pixel regressions comparing an untouched, scrolled lens with a fresh lens at the same destination, with full and reduced effects on Android 12 and 15.

## 0.7.0

- Refine the iOS visual system using six reviewed community repositories and Apple's material / motion guidance. Document pinned source revisions, selected patterns, rejected approximations and Android integration limits.
- Align Home and dock icon columns, refine the floating dock, unify capsule search fields and smoothly transition Search into a continuously weighted page indicator. Keep the active page visible in large collections.
- Clear glass follows foreground contrast and wallpaper dimming, including the full-screen Control / Notification Center backdrop. Android 12 / Battery Saver blends cached sharp and frosted textures; Android 13+ retains bounded optical refraction, subtle color transmission and illuminated edges. Track parent movement at draw time without rebuilding wallpaper bitmaps.
- Roomier iOS Control Center modules, readable media typography, animated active states, gentle touch feedback and a restrained module reveal. Brightness / volume capsules resist overscroll while their hit areas and real Android values stay bounded; Reduce Motion disables deformation.
- App Library previews fit their cards on narrow screens. Refine category grids and centered headings, folder titles, contextual menu lift and interruption / lifecycle handling.
- A fresh panel gesture starts a new navigation session after dismissal, preventing a closing category from briefly resurfacing; keep the outgoing content intact through its own last frame.
- Add slider resistance / page-window regression coverage and native verification of actual glass stretch, stable hit regions, endpoint clamping and reduced motion.

## 0.6.2

- Optional Fingerprint shortcut in Lock Screen settings, hidden by default. Hands control to Android / GrapheneOS's native keyguard; only the OS decides whether fingerprint, a secondary factor or credentials are permitted. Preview never authenticates.
- Move the unlock gesture into the central clock / accessories area, away from Android's bottom navigation gesture. Remove the misleading bottom pill and retain an accessible PIN / password button.
- Slim Cyberpunk status rail across Home, Lock and Notification Center, preserving camera insets. Themes & Icons adds live-preview thickness (16–40 dp), opacity (20–100%) and Reset controls; choices persist in backups. Subtle scanning light reuses Immersive ambience; Classic, Battery Saver and Reduce Motion keep it still.
- Cyberpunk Control Center uses consistent angular tiles, network controls and small action buttons. Remove circular clipping around HUD outlines; iOS retains its rounded controls.
- Native coverage checks both shortcut settings, central gesture placement, cancellation and the native handoff without dismissing keyguard.

## 0.6.1

- Build the glass clock rim from filled glyph silhouettes so stretched bold fonts have no internal contour seams. Verify the editor’s visible height readout before taking its capture.

- Emulator preflight prevents a first-boot stock-launcher ANR and the immersive tutorial from covering native scenarios. Keep strict focus/assertion checks; save full window/ANR diagnostics and query the editable clock’s unmerged semantics for gesture geometry.

- Full-screen Lock Screen editor with isolated drafts, Cancel / Done, six font designs, live colors, Glass / Solid lettering, wallpaper thumbnails, dim and accessory switches. Tap the clock or drag its corner to change vertical height; tall iOS clocks move accessories below. Settings remain behind Android authentication.
- Refined iOS status geometry against visual references: two filled Wi-Fi bands and lower sector, compact rounded battery, solid lock and camera/flashlight controls. Power Saver uses a yellow battery. Cyberpunk retains its angular HUD symbols.

- Prepare the optional lock screen immediately at screen-off, removing the fixed 120 ms delay. A single immediate recovery handles quick off/on cycles within 600 ms while Android remains securely locked; existing authentication/camera sessions are retained.
- Position network/battery in the physical status band and one centered lock below the camera cutout. Remove duplicate padding and lock buttons; previews now show the actual status layout.
- Original rounded iOS status glyphs with an integrated battery percentage; Cyberpunk uses angular cyan/red geometry and a segmented HUD battery across Lock, Home, Notification Center and Control Center. Live charging and connectivity remain system data.
- Bundle the maintainer's Neural Pearl, Neural Carbon and Neural Crimson PNGs unchanged, selectable for Home and Lock. Preserve existing wallpaper IDs and backup compatibility.
- Gallery thumbnails use bounded copies; HUD labels and status chrome remain readable over light wallpapers. Graphite clock lettering is available for bright backgrounds.
- Native quick-cycle authentication and top-edge layout checks; recovery timing and all new wallpaper IDs covered by regression tests.

## 0.6.0

- Fixed wallpaper dimming in Cyberpunk Classic and Immersive / Neon city. Both now use the same exposure slider as iOS for photos and all presets, without an extra fixed dark layer. Home, Android Home synchronization, lock previews and appearance previews share the renderer.
- Home dismisses a late Android keyboard-show completion after closing Search, without suppressing keyboards in editable panels. Native coverage closes alphabetical search during IME startup and verifies a fresh search can still show its keyboard.

- Optional lock-screen surface for iOS and Cyberpunk, off by default. Requires default Home and an existing secure Android lock; designed around Pixel / GrapheneOS public APIs without Google Play services.
- Real Android keyguard authentication: incorrect credentials and cancellation keep the device locked. No app-managed PIN, biometric database, overlay, accessibility or persistent foreground service.
- Clock editor with three weights, bounded size, glass lettering and colors; follow Home or choose an independent built-in wallpaper and dimming. Preview does not activate the surface.
- Battery and next-alarm accessories, secure camera, flashlight and a direct return to Android's system / emergency screen. Private notification content and third-party widgets stay hidden.
- Cyberpunk Classic and opt-in Immersive HUD ambience; lifecycle, screen power, Battery Saver and Reduce Motion pause animation work.
- Separate task, no Recents entry, screenshots protected in real use, activation excluded from portable backups. Native keyguard remains the fallback after reboot, process death or delayed locking.
- Isolated secure-emulator phase tests actual PIN rejection/authentication, gesture cancellation, returning to the previous app and disabling the surface without dismissing keyguard. Source and APK checks enforce its private activity contract.

## 0.5.4

- Optional Home status bar and Notification Center with independently configurable gesture zones. Android SystemUI remains in other apps.
- User-authorized notification listener displays live alerts, expansion, actions and clearable dismissal without saving content.
- Optional real MediaSession integration: title, artist, artwork, supported transport actions and seeking; clean disconnect on disable/revocation.
- Paused players remain selectable when Android ranks an idle voice-assistant session first; empty and failed sessions do not appear as music.
- Control Center gains original iOS 26-inspired symbols, a diffuse wallpaper backdrop and continuous pull/release/cancel motion. Reduced motion/transparency remain respected.
- Removed redundant widget captions from Home and Today; catalog names and accessible editing remain.
- Widget search has an explicit Done action that keeps the filter and dismisses the keyboard before choosing a provider.
- Native emulator coverage for notification access, real notifications/media, status bar restoration and permission revocation. Release verification now enforces the exact system-bound listener contract.
- CI isolates real Home/Recents tests in a final instrumentation process, with separate reports and mandatory totals, so global launcher-role changes cannot disturb the remaining UI checks.


## 0.5.3 — Cyberpunk Immersive, iconos por app y Control Center — 2026-10-18

- Change Icon permite asignar cualquiera de los 23 iconos integrados a cualquier app. La elección se adapta a iOS/Cyberpunk, se incluye en las copias y se puede restablecer; no necesita un pack externo ni modifica la app que se abre.
- Al volver del selector de iconos se conserva la consulta de búsqueda de la app; abrir una búsqueda nueva empieza vacía.
- La búsqueda desactiva su entrada durante la animación de salida y oculta el teclado al retirar el panel, evitando peticiones tardías de apertura sobre Home.
- CI compila cada variante una sola vez y comparte sus APKs entre ambos emuladores. Activa caché de tareas/dependencias con escritura en main; pruebas nativas mediante AndroidJUnitRunner/ADB, XML verificable y logcat completo. La firma sigue aislada de los emuladores y la publicación exige ambos dispositivos, lint, JVM y comprobación independiente de firma.

- Cyberpunk conserva Classic y añade Immersive, optativo: lluvia, iluminación ambiental, escáner y bordes HUD en movimiento. Un reloj compartido leído en dibujo; se detiene al perder foco, abrir un panel o salir de Home. Respeta Reducir movimiento, ahorro y HUD Effects.
- Dos fondos originales incluidos, Neon Rider y Digital Dusk, seleccionables sin descargas; conservar el tema no sustituye automáticamente una foto. Android y el launcher comparten el mismo póster estático al volver de Recientes.
- Control Center con módulos compactos, círculos sin etiquetas externas, páginas verticales de Favoritos, multimedia y conectividad e indicadores laterales. El botón de energía abre las opciones de batería de Android.
- Edición sobre los accesos: quitar, ampliar/contraer, mantener y arrastrar para ordenar; selector con búsqueda y flechas accesibles. Preferencias compatibles con copias previas y Classic como valor de migración.
- Regresiones de empaquetado de todos los tamaños, copias y migración, experiencia Immersive y movimiento reducido, páginas del panel, tamaños y búsqueda de controles. Sin permisos, servicios ni dependencias nuevos.

## 0.5.2 — Dock continuo, Today editable y Control Center — 2026-10-17

- Dock e indicador inferior siguen el desplazamiento entre Home, Today y App Library con deslizamiento y opacidad continuos. Home reserva su espacio sin recolocar las apps al aparecer o desaparecer.
- Today permite reordenar Clock & Calendar, Suggestions y el grupo de widgets con asas o flechas, quitar y recuperar las tarjetas integradas y trasladar Clock & Calendar a Home. Los widgets Android tienen orden propio persistente y conservan su vinculación.
- Control Center opcional, accesible con un gesto corto desde la zona superior derecha en las tres vistas o con el botón de Today. Cierre hacia arriba desde su borde inferior y activación en Settings → Control Center.
- Nueva composición de conectividad, reproducción, Focus, aspecto y deslizadores verticales. Volumen multimedia real, brillo limitado a la ventana de Vitreo, linterna cuando el hardware está disponible y accesos a temporizador, calculadora, cámara y paneles Android.
- Editor para añadir, quitar, ordenar y restablecer accesos del panel; preferencias incluidas en copias compatibles con versiones anteriores. No se añaden permisos; conectividad, Focus y rotación abren las pantallas oficiales del sistema.
- Regresiones de progreso intermedio del dock, persistencia de Today, acceso/cierre/desactivación del panel, volumen Android, brillo de ventana y orden de widgets.

## 0.5.1 — Cyberpunk y regreso integrado a Home — 2026-10-17

- Regreso desde Recientes con iconos que entran radialmente desde fuera de la pantalla, sin cambiar sus celdas ni animar el fondo con el escritorio; widgets con entrada vertical suave.
- Fondo compartido con Android Home cuando Vitreo es predeterminado, incluyendo foto, recorte, oscurecimiento y Cyberpunk. Ventana integrada con la superficie de wallpaper del sistema y fallback local con transición. Sync with Android Home se puede desactivar; se añade el permiso normal SET_WALLPAPER.

- Tema Cyberpunk opcional en Themes & Icons: HUD oscuro rojo/cian, esquinas recortadas, fondo de cuadrícula, tipografía Rajdhani y reloj/calendario digitales.
- Tratamiento compartido en Home, Dock, carpetas, biblioteca, búsqueda, menús, controles y ajustes. iOS sigue siendo el predeterminado y el layout se conserva.
- 23 iconos de familias de apps de Arcticons (CC BY-SA 4.0) y 13 controles CYBERCORE (MIT), con fuentes, hashes y licencias en el repo y APK.
- Packs ADW/Nova instalados: mapeo estático por actividad y selección individual con búsqueda desde More → Change Icon; fallback si falta el recurso o se desinstala el pack.
- Barrido de paneles y acentos glitch breves, sin bucle en reposo; interruptor HUD Effects y respeto al movimiento reducido/ahorro. Entradas con muelles críticamente amortiguados y cancelación continua.
- Copias compatibles con versiones anteriores, referencias de iconos portables, caché de recursos en IO y limpieza/migración de overrides al desinstalar/cambiar alias.
- Pruebas de parsers, límites, instalación/actualización/eliminación de un pack de fixture, selección y persistencia de iconos y recorrido visual del tema.

## 0.5.0 — Widgets en Home y movimiento — 2026-10-17

- Desinstalar elimina automáticamente los accesos de Home, dock, carpetas y sugerencias. Las actualizaciones conservan su posición; una comprobación al refrescar limpia fantasmas de desinstalaciones ocurridas con el launcher cerrado.

- Widgets Android en Home y Today, tamaños Small/Medium/Large, cambio de página, arrastre en edición y traslado entre vistas sin volver a vincularlos.
- Cuadrícula que reserva rectángulos de widgets y redistribuye las apps sin eliminarlas. Conserva tamaño/página al reiniciar y migra los widgets anteriores a Today.
- Más margen superior/interior en el catálogo; preferencia por imágenes completas del proveedor frente a layouts que dependen de un host vivo. Los widgets solo notifican cambios de tamaño cuando cambian sus dimensiones.
- Cierres interactivos con velocidad, cancelación al invertir el gesto y continuidad del muelle. Navegación de ajustes y More/Back con dirección coherente; movimiento de celdas al cambiar el tamaño del widget.
- Pulsación/edición de iconos e indicador segmentado animados en la capa de dibujo, sin recomposición o layout por fotograma. Se mantienen movimiento reducido y ahorro de batería.
- Las invalidaciones de paquetes ya no esperan en el hilo de UI al bloqueo del renderizado de iconos. El host conserva el padding Android del proveedor y lo incluye al calcular su tamaño mínimo.
- Contactos usa una agenda vectorial original con pestañas de color; se conservan los otros 22 recursos de SVG Stack y sus licencias.
- README reorganizado, referencias de movimiento y guía de pruebas físicas actualizadas. Retirados logs/manifiesto de la preparación inicial y helper de creación de repositorios obsoleto.
- Regresiones de empaquetado de cuadrícula, vinculación y persistencia, redimensionado y cambio de vista, márgenes de catálogo y capturas sincronizadas con el fotograma actual.

## 0.4.1 — Iconos, widgets y catálogo — 2026-10-17

- 23 recursos de iconos de SVG Stack, con fuentes, hashes y atribución CC BY 4.0 incluidos; reloj y calendario mantienen hora y fecha reales.
- Tamaño de iconos de inicio y dock hasta 84 puntos, con límite según el ancho real de cada columna y altura del dock adaptada.
- Widgets nativos con recorte redondeado en Android, altura mínima del proveedor y ajuste proporcional cuando no cabe su ancho. Las vistas previas se renderizan a su proporción y se muestran completas dentro de las tarjetas; calendario integrado adaptado a alturas pequeñas y fuentes grandes.
- Preparación de la regresión de alias mediante la API de componentes con identidad de shell, comprobación explícita del override y sin depender de una segunda consulta de enabled.
- Catálogo mediante LauncherApps: incluye alias activados en tiempo de ejecución, como los iconos alternativos de Telegram, sin descartarlos por el estado predeterminado del manifiesto.
- Unión con MAIN/LAUNCHER para conservar actividades cuando una consulta omite entradas o falla; el diagnóstico registra contadores y errores, sin nombres de apps.
- Al cambiar de icono se conservan la posición en inicio, dock y carpetas y las sugerencias recientes cuando el alias apunta a la misma actividad. Los cambios de paquetes invalidan su arte en caché.
- Refracción más visible en los bordes de controles y paneles, con centro difuso para los textos, reflejos proporcionales a la densidad de pantalla y filtrado bilineal explícito de las texturas AGSL.
- Vista previa de cristal sobre el propio fondo; ajustes explican cuándo el modo opaco, movimiento reducido o ahorro sustituyen el efecto. Diagnóstico local incluye configuración gráfica y número de actividades disponibles, sin nombres de apps.
- Regresión nativa de alias desactivados en el manifiesto y activados por Android, cambio de icono sin duplicar accesos y comparación de píxeles entre cristal plano y refractado en ambos materiales.

## 0.4.0 — Continuidad, biblioteca y menús — 2026-10-16

- Icono adaptativo con fondo completo, marca sin recuadro interior, recurso roundIcon circular y soporte monocromático.
- Widgets, licencias y editor de fotos recuperan la página de ajustes de origen.
- Caché de arte por componente, versión instalada y configuración: volver de una app reutiliza los bitmaps y evita recomponer y guardar el escritorio sin cambios.
- Apertura desde los límites reales del icono en inicio, dock, Hoy, búsqueda, carpetas y biblioteca, con LauncherApps y sourceBounds de pantalla.
- Al volver de una app con Atrás o HOME se conserva la carpeta, categoría o búsqueda y su consulta; un segundo HOME vuelve al inicio.
- Animación coordinada del escritorio al abrir y regresar; prevención de dobles aperturas y recuperación si Android rechaza el cambio de tarea.
- Menús contextuales junto al icono, elevación del icono original y colocación arriba/abajo según el espacio; acciones principales, More y accesos rápidos reales de la app cuando Android concede al launcher acceso a ellos.
- La categoría, carpeta o búsqueda permanece debajo del menú; cerrar y cancelar una selección de carpeta recupera su contexto.
- Cierre de paneles hacia el origen y gesto vertical desde la cabecera con cancelación; mismo progreso para superficie, desenfoque y scrim.
- Búsqueda de biblioteca en lista alfabética con índice lateral, distinta de las sugerencias de Spotlight.
- Cristal dibujado directamente en Compose sin AndroidView ni listeners por panel; normales analíticas del shader, borde curvo, doble reflejo y brillo que sigue la pulsación. Alternativa esmerilada en Android 12 y opciones de movimiento/transparencia conservadas.
- Pruebas de regresión de menús anclados, navegación, gesto de cierre, lista alfabética y apertura/retorno de una app real con animaciones activadas.

## 0.3.0 — Glass, movimiento y personalización — 2026-10-15

- Interfaz, mensajes, fechas y categorías en inglés por defecto.
- Cristal con refracción en los bordes, reflejos direccionales y respuesta a la pulsación; material más denso y texto adaptado al tema para carpetas y categorías.
- Transiciones con muelles, apertura diferenciada de paneles, desenfoque progresivo y pulsación de iconos; respeto de Reducir movimiento y ahorro de batería.
- Ajustes reorganizados con vistas previas, navegación animada, deslizadores de pista fina, controles de refracción y escarcha y oscurecimiento del fondo.
- Contraste global corregido en el tema oscuro, etiquetas y barra de estado adaptadas a fondos claros; animación del desenfoque sin recomponer todo el escritorio.
- Apertura de apps desde el icono con la transición nativa de Android; guardado del fondo preparado antes de cerrar el editor para evitar destellos del fondo anterior.
- Galería de widgets con búsqueda y previsualizaciones suministradas por las apps, sin asignar IDs para mostrarlas.
- Editor de fotos con pellizco, arrastre, Fit/Fill/Reset, guardar y cancelar; extensión desenfocada para ver la imagen completa y original conservado para ajustes posteriores.
- Geometría del fondo compartida entre editor y cristal; zoom y posición persistentes con compatibilidad de copias anteriores.


## 0.2.1 — Revisión y releases normales — 2026-10-15

- Publicación como release normal y selección de Latest por versión; promoción de las prereleases existentes sin cambiar tags ni assets.
- Los paneles modales bloquean los toques y arrastres hacia el inicio y ocultan sus controles de fondo a accesibilidad.
- Cuadrícula estable al editar y abrir el teclado; el modo edición termina al salir de las páginas de inicio.
- Cancelación y resultados tardíos de configuración de widgets controlados por ID; una solicitud activa impide dobles asignaciones.
- El selector respeta los widgets ocultos y la categoría de pantalla de inicio.
- Restablecer la distribución recupera el dock de apps preferidas; las carpetas llenas dejan de ofrecerse como destino.
- Las transiciones de los paneles respetan Reducir movimiento; se retira el teclado al salir de la búsqueda.
- Nuevas pruebas de regresión de publicación, edición, teclado, restablecimiento y ciclo de vinculación de widgets.
- Documentación actualizada para reflejar el build, la interfaz y la publicación reales.

## 0.2.0 — Inicio inspirado en iOS — 2026-10-14

- Inicio de cuatro columnas sin cabecera permanente, dock inferior de cristal e iconos con esquinas continuas.
- Cuatro estilos de iconos, aspecto claro/oscuro/automático y fondos originales.
- Hoy a la izquierda, Spotlight al deslizar hacia abajo y Biblioteca categorizada después de la última página.
- Reloj y calendario integrados; widgets Android en Hoy con autorización, configuración y persistencia local.
- Carpetas 3×3 con páginas y renombrado; agrupación por arrastre, intercambio con el dock y cambio de página por el borde.
- Ajustes agrupados y Centro de control con accesos a paneles de Android.
- Compatibilidad con las copias anteriores, mismo applicationId y continuidad de firma.
- Release firmada publicada tras pasar JVM/lint y las pruebas de emulador API 31/35.

## 0.1.0 — Primera release — 2026-10-14

- Escritorio paginado, dock, carpetas, búsqueda local, selección HOME, fondos locales y persistencia atómica.
- Backups y diagnóstico local. Shader AGSL propio con alternativa esmerilada.
- Geometría adaptada de Folio con atribución MIT conservada.
- CI y publicación firmada con verificación de APK, hashes y pruebas de emuladores obligatorias.
- Correcciones de conservación de accesos al crear carpetas y con el escritorio lleno.
- Regresión HOME corregida iniciando ActivityScenario en una tarea MAIN/HOME.

Las pruebas de emulador no acreditan pruebas físicas de GrapheneOS.
