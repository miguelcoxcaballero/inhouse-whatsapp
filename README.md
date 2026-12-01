# Inhouse WhatsApp

Aplicación Android independiente, con interfaz Inhouse, para abrir WhatsApp Web y Telegram Web y organizar accesos a conversaciones de los dos servicios. Se instala con el paquete `com.inhouse.whatsapp` y requiere Android 8 o posterior. El APK firmado se publica en [GitHub Releases](https://github.com/miguelcoxcaballero/inhouse-whatsapp/releases).

## Uso

- Abre **WhatsApp Web**. Para usarlo en el mismo móvil, elige la opción para vincular con número de teléfono en la web y confirma el código en **Dispositivos vinculados** de WhatsApp. Si la web te pide otro navegador, abre el menú **⋯** de la pestaña y selecciona **Abrir en el navegador**.
- Abre **Chats de terceros → Telegram Web** e inicia sesión en la página oficial. Este apartado pertenece a Inhouse. La interoperabilidad oficial de Meta requiere que cada servicio participe.
- En **Carpetas → + Nueva**, crea una carpeta. En **+ Añadir chat**, introduce el número internacional de WhatsApp, un enlace de invitación, un usuario de Telegram o un enlace `t.me`. Telegram también permite guardar la dirección de la conversación abierta si expone una dirección compatible. Los enlaces de invitación de WhatsApp se entregan a Android para abrirlos en la app o el navegador. Las carpetas guardan accesos locales y cada servicio mantiene su propia lista y su propio historial.
- En **Ajustes → Notificaciones**, marca «Mostrar notificaciones en Inhouse», concede el acceso de Android y guarda. Los avisos son copias de los que publiquen las apps instaladas. Tocarlos abre la pestaña web correspondiente. Por defecto se muestra el nombre de la conversación y un aviso genérico. El texto es opcional y no se guarda en Inhouse. El permiso de Android abarca notificaciones del dispositivo y la app solo procesa mensajes de los paquetes oficiales admitidos.
- En **Ajustes → Actualizaciones**, consulta los canales del actualizador Inhouse. La primera publicación está en el canal A. B es el canal predeterminado del actualizador.

Las páginas de mensajería se sirven directamente desde los dominios oficiales en WebViews sin puentes nativos. El actualizador usa su propio WebView con recursos locales. Los APK oficiales se descargan por separado desde [WhatsApp](https://www.whatsapp.com/download/android) y [Telegram](https://telegram.org/android).

## Compilación y publicación

Usa JDK 21, Android SDK 35, Build Tools 35.0.0 y Python 3.

```sh
python3 vendor/inhouse-services-updater/verify.py .
./gradlew :app:assembleRelease
```

La compilación genera un APK sin firmar. Firma con `apksigner` y la clave privada original de Inhouse WhatsApp. La huella SHA-256 del certificado de la publicación inicial es `7f3fc30fc706fd6d4afb796ba25a683dea42c4a99f6c3da00e5d4f6ead23afc0`. Mantén el nombre de paquete e incrementa `versionCode` antes de cada publicación.

Sube primero el APK firmado a una release etiquetada y verifica que el activo público coincide con el APK local. Genera después el catálogo con el `catalog.py` compartido. El archivo temporal de publicación debe incluir `version`, `versionCode`, `apkUrl`, `apkSha256` y `apkSizeBytes`. Véase [UPDATER.md](UPDATER.md) para el procedimiento de los canales A y B.

```sh
python3 vendor/inhouse-services-updater/catalog.py --manifest /ruta/a/publicacion.json --changelog 'Carpetas y chats de terceros'
```

## Verificación de los APK oficiales

Se usó [Reverse Engineer Anything](https://github.com/morluto/rea) 7.0.0 con el proveedor JADX para inspeccionar los manifiestos Android y verificar las identidades de paquete de las descargas oficiales (`com.whatsapp` y `org.telegram.messenger.web`). La app usa código propio y carga los clientes web oficiales.
