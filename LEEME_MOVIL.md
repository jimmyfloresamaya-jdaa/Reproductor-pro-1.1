# Cómo obtener el APK desde el celular (sin PC y sin Android Studio)

GitHub compila el APK por ti, gratis. Solo necesitas el navegador del móvil.

## 1. Cuenta y repositorio
1. Entra a github.com y crea una cuenta (o inicia sesión). En Chrome activa **Sitio de escritorio** (menú ⋮) para que sea más fácil.
2. Toca **+ → New repository**. Nombre: `reproductor`. Déjalo **Private**. Toca **Create repository**.

## 2. Subir los archivos (todos juntos, sin carpetas)
1. En el repositorio nuevo: **uploading an existing file**.
2. Selecciona estos 8 archivos de la carpeta donde guardaste el contenido del zip:
   `index.html`, `package.json`, `capacitor.config.json`, `prepare_android.py`,
   `MediaLibraryPlugin.java`, `AudioKeepAliveService.java`, `AudioKeepAlivePlugin.java`.
3. Abajo toca **Commit changes**.

## 3. Crear el archivo de compilación (es el único que va en carpeta)
1. **Add file → Create new file**.
2. En el nombre escribe exactamente: `.github/workflows/build-apk.yml`
   (al escribir cada `/` se crea la carpeta).
3. Pega todo el contenido del archivo `build-apk.yml` del zip y toca **Commit changes**.

## 4. Compilar
1. Ve a la pestaña **Actions**. La compilación empieza sola (si no: *Compilar APK → Run workflow*).
2. Espera 6 a 10 minutos hasta que salga una palomita verde ✅.
3. Entra a esa ejecución y, abajo en **Artifacts**, descarga **reproductor-apk** (es un .zip).

## 5. Instalar
1. Descomprime el zip con la app **Archivos** y toca `app-debug.apk`.
2. Android pedirá permitir **instalar apps desconocidas** para esa app: acéptalo.
3. Abre la app y toca **📱 MÚSICA DEL TELÉFONO** para dar el permiso de audio.

## Si sale una X roja ❌
Abre la ejecución, toca el paso que falló y mándame una captura del texto en rojo.

## Opcional
- **Nombre del paquete:** cambia `com.miapp.reproductor` en `capacitor.config.json` (solo minúsculas y puntos).
- **Ícono propio:** se agrega después con una imagen de 1024×1024.
- **Actualizar la app:** sube el nuevo `index.html` (Add file → Upload) y vuelve a compilar.
