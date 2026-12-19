# Noticias — App para Android TV

Aplicación simple y accesible para Android TV diseñada para abrir en un solo paso las transmisiones en vivo de **TN Noticias, LN+, C5N, A24 y Canal 26** en YouTube TV.

## Descargar el APK

El archivo `.apk` se compila automáticamente en la nube con GitHub Actions (no hace falta instalar Java ni Android SDK):

- **Descarga directa:** [`Noticias.apk`](https://github.com/lbatmad/noticias-tv/releases/download/latest/Noticias.apk)
- También disponible en la pestaña **Releases** o en **Actions → Compilar Noticias APK → Artifacts**.

## Cómo instalarla en el televisor Android TV

### Opción 1: Desde el celular (la más cómoda)
1. Instalá la app gratuita **Send Files to TV** tanto en tu celular como desde el Play Store del televisor.
2. Descargá `Noticias.apk` en tu celular desde el enlace de arriba.
3. En la tele abrí **Send Files to TV → Receive** y en el celular **Send** seleccionando `Noticias.apk`.
4. En la tele abrí el archivo recibido (si pide permiso para *"Instalar apps de fuentes desconocidas"*, activalo para *Send Files to TV* o el explorador de archivos).
5. Listo: el ícono **Noticias** aparece en la pantalla principal de Android TV.

### Opción 2: Directo en la tele con "Downloader"
1. Instalá la app **Downloader by AFTVnews** desde el Play Store de Android TV.
2. Ingresá la dirección:
   `https://github.com/lbatmad/noticias-tv/releases/download/latest/Noticias.apk`
3. Descargá e instalá `Noticias.apk`.

### Opción 3: Con pendrive USB
1. Copiá `Noticias.apk` a un pendrive.
2. Conectalo al televisor y abrilo con cualquier explorador de archivos (por ejemplo, *File Commander* o *Cx File Explorer*) para instalarlo.

## Uso con el control remoto

- **◀ / ▶ (Flechas):** elegir canal (navegación circular, nunca se traba en los bordes).
- **OK / Enter:** abre el vivo del canal directamente en pantalla completa en YouTube TV.
- **Botones 1 a 5** (si el control tiene números): abre ese canal directamente.
- **ATRÁS:** vuelve desde YouTube a la pantalla de los 5 canales.

## Cómo cambiar los canales sin reinstalar la app

Cada vez que se abre la app, consulta automáticamente el archivo [`canales.json`](./canales.json) de este repositorio (y guarda una copia local por si algún día se corta internet).

Para cambiar un canal, agregar otro o modificar un link:
1. Abrí [`canales.json`](./canales.json) aquí en GitHub (desde la computadora o el celular) y tocá el ícono del lápiz (**Edit**).
2. Editá el nombre, la sigla, la URL de YouTube o los colores hexadecimales y tocá **Commit changes**.
3. La próxima vez que se abra **Noticias** en la tele, se actualiza sola.

### Tipos de URLs soportadas en `canales.json`
- **Canal en vivo 24 hs (recomendado):** `https://www.youtube.com/@todonoticias/live` — la app detecta automáticamente el video en vivo actual aunque el canal reinicie la transmisión.
- **Video específico:** `https://www.youtube.com/watch?v=ID_DEL_VIDEO`
- **Canal común:** `https://www.youtube.com/@nombrecanal`
