# IsaCell APK Extractor for Android

**Extract, back up, share and install APK and split APK (`.apks`) files.** Android 10+. No root, no ads, no internet permission.

<p><img src="docs/lista.png" width="320" alt="IsaCell APK Extractor app list"> <img src="docs/detalle.png" width="320" alt="IsaCell APK Extractor app details"></p>

**[⬇ Download the latest APK](../../releases/latest)** · [Español](#español)

## Features
- Lists your apps and system apps; search and sort by name, size or date.
- Saves to `Download/IsaCell APK Extractor` or any folder you choose. Split apps are saved as a single `.apks`.
- Batch extraction (long press to select).
- Share, save the icon as PNG, see the SHA-256 signature.
- Installs `.apk` and `.apks` files, also straight from your file manager ("Open with").

Android cannot open `.apks` by itself: the other phone needs IsaCell APK Extractor or another split APK installer.

The app interface is in Spanish.

## Permissions
| Permission | Why |
|---|---|
| `QUERY_ALL_PACKAGES` | List installed apps |
| `REQUEST_INSTALL_PACKAGES` | Install your backups; Android asks every time |

## Limits
App data and OBB files are not copied. An `.apks` from one phone may not install on a different one. Only share apps you have the right to distribute.

## Build
No Gradle needed: JDK, `aapt`, `zipalign`, `apksigner`, `android.jar` and `r8.jar`.

```sh
D8_JAR=/path/r8.jar KEY_PASS=your_password python3 build.py
```

## Español

Extractor de APK para Android 10 o superior. Pequeño, oscuro, sin anuncios y **sin permiso de internet**.

### Qué hace
- Lista tus apps y las del sistema, con búsqueda y orden por nombre, tamaño o fecha.
- Guarda el APK en `Download/IsaCell APK Extractor` o en la carpeta que elijas. Las apps divididas (split) se guardan como `.apks`.
- Extrae varias a la vez (mantén pulsada una para seleccionar).
- Comparte, guarda el icono en PNG y muestra la firma SHA-256.
- Instala archivos `.apk` y `.apks`, también con "Abrir con" desde Archivos.

### Permisos
| Permiso | Para qué |
|---|---|
| `QUERY_ALL_PACKAGES` | Ver las apps instaladas |
| `REQUEST_INSTALL_PACKAGES` | Instalar tus copias; Android pide confirmación |

### Límites
- No copia los datos de las apps (cuentas, partidas, ajustes) ni archivos OBB.
- Un `.apks` sacado de un teléfono puede no instalar en otro distinto.
- Comparte solo apps que tengas derecho a distribuir.

### Compilar
Sin Gradle: JDK, `aapt`, `zipalign`, `apksigner`, `android.jar` y `r8.jar`.

```sh
D8_JAR=/ruta/r8.jar KEY_PASS=tu_clave python3 build.py
```

## Licencia
MIT — ver [LICENSE](LICENSE).
