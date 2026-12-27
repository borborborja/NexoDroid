# NexoDroid

[English](../README.md) · [Català](ca.md) · [Compilación](build.md) · [Pruebas](testing.md)

Busca, instala y actualiza apps de F-Droid en tu reloj Wear OS o en Android TV. Puedes hacerlo desde el móvil o directamente con la pantalla del reloj y el mando de la tele.

<table>
  <tr>
    <td width="33%"><img src="images/phone-es.png" alt="Inicio de NexoDroid en castellano"></td>
    <td width="33%"><img src="images/devices-es.png" alt="El teléfono gestiona un reloj y un televisor"></td>
    <td width="33%"><img src="images/watch-apps-es.png" alt="Apps que ya están instaladas en el reloj"></td>
  </tr>
</table>

## Qué instalar

Empieza por [**NexoDroid-0.1.5-phone.apk**](https://github.com/borborborja/NexoDroid/releases/download/v0.1.5/NexoDroid-0.1.5-phone.apk) en un móvil con Android 8 o posterior. El paquete lleva dentro las versiones de Wear OS y Android TV. Puedes [compilarlo](build.md) usando el código del repositorio. Los APK independientes del reloj y la tele sirven para instalaciones manuales.

El reloj necesita Android API 28 o posterior y la tele Android TV o Google TV con API 26 o posterior. La instalación guiada depende de las opciones de depuración del fabricante. Para instalar otras apps, el dispositivo necesita un instalador de paquetes accesible.

## Actualizar desde F-WearDroid

Instala el APK del móvil sobre la versión que ya tienes **sin desinstalarla ni borrar sus datos**. Abre la app que ya tienes en el reloj o la tele y conecta el móvil a la misma red. En **Dispositivos**, pulsa **Actualizar NexoDroid** en la tarjeta correspondiente. Confirma la actualización en el móvil y en el dispositivo. Cuando Android termine, vuelve a abrir NexoDroid en el reloj o la tele.

Se conservan los vínculos y los repositorios. No necesitas activar ADB ni escanear otro QR. Si gestionas la tele desde dos móviles, actualiza cada móvil por separado. Solo hace falta actualizar la tele una vez.

<table>
  <tr>
    <th width="34%">1. Desde el móvil</th>
    <th width="32%">2. En el reloj</th>
    <th width="34%">3. Resultado en el móvil</th>
  </tr>
  <tr>
    <td rowspan="2"><img src="images/upgrade-es.png" alt="Botón Actualizar NexoDroid en un móvil Android 8 con tema oscuro"></td>
    <td><img src="images/review-upgrade-es.png" alt="El reloj permite revisar la versión 0.1.1 antes de instalarla"></td>
    <td rowspan="2"><img src="images/completed-es.png" alt="El móvil confirma la instalación de NexoDroid"></td>
  </tr>
  <tr>
    <td><img src="images/upgraded-sm-es.png" alt="Catálogo de NexoDroid tras actualizar el reloj"></td>
  </tr>
</table>

Las capturas son de emuladores. La dirección que aparece en tu móvil será la de tu dispositivo en la red local.

## Primera instalación desde el móvil

1. Conecta el móvil y el reloj o la tele a la misma wifi de confianza. Mantén las pantallas encendidas. Pulsa **Vincular dispositivo** en el móvil y elige **Wear OS** o **Android TV**.
2. En un reloj, abre **Ajustes → Sistema → Información → Versiones** y pulsa siete veces **Número de compilación**. En Galaxy Watch busca la versión de software en la información del reloj. En una tele, abre **Ajustes → Sistema → Información** y pulsa siete veces la compilación de Android TV con el mando. Los nombres varían según el modelo.
3. En **Opciones de desarrollador**, activa la depuración ADB si aparece y la depuración inalámbrica. Autoriza solo tu red.
4. En el móvil elige **Emparejar por wifi**. En el reloj o la tele abre **Depuración inalámbrica → Vincular nuevo dispositivo**. Comprueba la IP y el puerto detectados o introdúcelos a mano. Escribe el código de seis cifras de Android en el móvil.
5. Regresa a la pantalla principal de **Depuración inalámbrica**. Introduce el **puerto de conexión**, distinto del de vinculación. Si el fabricante oculta el permiso de instalación en el reloj, puedes marcar **Permitir solicitar instalaciones**. Seguirás confirmando cada instalación.
6. Pulsa **Instalar y vincular**. El primer teléfono queda registrado. **Desactiva ADB y la depuración inalámbrica al terminar**. La app conserva el vínculo por la red local.

ADB da acceso amplio al dispositivo. Úsalo solo en tus equipos. Algunos modelos antiguos ofrecen ADB por red clásico, a menudo en el puerto 5555. Úsalo únicamente si el dispositivo ofrece ese modo y en una red privada de confianza. Si la depuración inalámbrica no está disponible, instala manualmente el APK correspondiente y sigue el apartado del QR.

## Añadir otro teléfono

En el receptor abre **Teléfonos vinculados → Añadir teléfono**. En un reloj encontrarás esta sección en el icono de dispositivos. En el otro móvil elige **Vincular dispositivo → Escanear QR**. También puedes abrir una imagen del QR o introducir la dirección y el código a mano. El icono del teclado bajo el QR del reloj muestra esos datos.

**Compara el PIN que aparece después en ambas pantallas**. Si coincide y has iniciado tú la solicitud, confirma en el reloj o la tele. El QR dura dos minutos y solo sirve una vez. La confirmación posterior caduca al cabo de un minuto. No necesitas volver a activar ADB.

<p align="center"><img src="images/watch-qr.png" width="25%" alt="QR temporal en un reloj redondo"> <img src="images/compare-tv.png" width="69%" alt="Comparación del PIN en Android TV, con un código de ejemplo ya caducado"></p>

Cada teléfono tiene su propia autorización. Para retirar el acceso a uno, selecciónalo en **Teléfonos vinculados** y confirma. Si lo has olvidado en el móvil mientras estaba sin conexión, revoca el teléfono también en el receptor.

## Usar la tienda

- Desde la 0.1.4, elige el dispositivo y abre **Repos → Repositorios alternativos**. Borja · Apps, Guardian Project, IzzyOnDroid, KDE y NewPipe vienen desactivados. En Wear OS también aparece Hale. Puedes consultar la URL y la huella sin conectarte al repositorio. Compárala con la [publicada por su responsable](setup.md#alternative-repositories) y pulsa **Activar** si confías en la fuente. En el reloj y la tele, abre **Repositorios**. Al desactivar una fuente se conserva su posición. Si la eliminas, vuelve a aparecer como opción desactivada.
- En **Dispositivos** puedes cambiar de reloj o tele, ponerle un nombre local y corregir su dirección si cambia la red. Abre NexoDroid en el receptor para gestionarlo. Si prefieres que siga disponible en segundo plano, activa **Mantener conexión**. Consume más batería y tendrás que activarlo de nuevo tras reiniciar.
- En **Explorar** busca por nombre o identificador y filtra por repositorio o categoría. El catálogo inicial encontró [Immich Wear](https://f-droid.org/packages/fi.nikosavola.immichwear/), [ClockifyWearOS](https://f-droid.org/packages/fi.nikosavola.clockifywear.fdroid/) y [GlucoWatch](https://f-droid.org/packages/io.github.antonkulaga.glucowatch/) con la función de reloj declarada. Las apps con capturas para esa pantalla se muestran aparte. Algunas necesitan otro APK.
- En **Mis apps** verás las instaladas y las actualizaciones compatibles. Sincroniza para comprobar cambios. Usa **Consultar el catálogo completo** para buscar actualizaciones de otras apps instaladas. La primera descarga completa puede ocupar decenas de megabytes. Las siguientes pueden descargar solo los cambios firmados si el repositorio los ofrece y se conserva la caché.
- En **Repos** añade la URL HTTPS de un repositorio F-Droid v2 o escanea su QR. Los APK de repositorios externos quedan fuera de la revisión de F-Droid. Contrasta la huella SHA-256 con la publicada por su responsable antes de pulsar **Confiar y añadir**. El orden, las altas y las bajas se aplican al dispositivo seleccionado y se comparten con sus teléfonos. Si alguien ha cambiado la lista, sincroniza y revisa los cambios.
- Puedes pegar el enlace completo con `?fingerprint=…`. El móvil verifica la firma aunque el reloj o la tele estén sin conexión. Para guardar, abre NexoDroid en el dispositivo elegido, conecta ambos a la misma wifi y pulsa **Confiar y añadir**. Si falla la conexión, conserva el formulario abierto y pulsa **Reintentar**. Confirma la incorporación cuando se conecte. No necesitas activar ADB.
- Para ver el contenido de una fuente, toca **Explorar** en su tarjeta. En el reloj o la tele, abre **Repositorios**, selecciona la fuente y elige **Explorar**. **Todas las apps** incluye versiones para móvil. Si varias fuentes ofrecen la misma app, esta vista muestra la versión de la fuente elegida para una instalación nueva. El catálogo general respeta la prioridad entre editores. Si coinciden el paquete y la firma, da preferencia al APK específico del dispositivo. Los requisitos del dispositivo y la firma de las apps instaladas pueden reducir el número de resultados. La × junto al nombre quita el filtro.
- Para un archivo local elige **Mis apps → Elegir un APK** o el botón de archivo junto al selector de dispositivo. También puedes seleccionar el archivo en Descargas y tocar **Compartir → NexoDroid**. Se admite un APK firmado e independiente de hasta 512 MiB. No se admiten conjuntos de APK divididos, XAPK ni AAB. Revisa el destino, la firma y los permisos.
- Un punto verde sobre el botón de actualizaciones del reloj indica que hay una versión nueva. Comprueba las dos versiones antes de actualizar. Si una descarga del repositorio coincide con el catálogo del receptor, verás sus avisos sobre publicidad, seguimiento o servicios privativos. Un archivo local puede carecer de avisos.
- Confirma cada solicitud en el reloj o la tele y luego en el instalador de Android. Si Android lo pide, permite a NexoDroid instalar apps desconocidas y vuelve a la revisión. Para desinstalar una app usa los ajustes de Android.

<table>
  <tr>
    <td width="25%" rowspan="2"><img src="images/update-es.png" alt="El móvil muestra GlucoWatch 0.1.42 en el reloj y permite actualizar a la versión 0.1.44"></td>
    <td width="25%" rowspan="2"><img src="images/apk-es.png" alt="Destino del APK, huella y permisos en castellano antes del envío"></td>
    <td align="center"><img src="images/tv-es.png" alt="Tienda en Android TV en castellano"></td>
  </tr>
  <tr>
    <td align="center"><img src="images/watch-es.png" width="48%" alt="Tienda en el reloj en castellano"></td>
  </tr>
</table>

### Si has instalado la versión de móvil en el reloj

**¿Sigues en NexoDroid 0.1.4?** Para Haul, selecciona el reloj y envía el [APK de Wear OS 1.15.0 de Borja · Apps](https://borborborja.github.io/fdroid/repo/com.bor_devs.shoplist_11500_wear.apk) desde **Mis apps → Elegir un APK**. Comprueba los 2,2 MB. Para detectar la edición instalada, usa [NexoDroid 0.1.5](https://github.com/borborborja/NexoDroid/releases/download/v0.1.5/NexoDroid-0.1.5-phone.apk).

En la 0.1.5, el nombre de arriba indica el destino. La etiqueta **Para Wear OS** identifica el APK del reloj. **Android genérico** significa que podría ser la versión de móvil. Para verla en un repositorio, elige **Todas las apps**.

1. Deja la app instalada. Abre NexoDroid en el reloj y selecciónalo en el móvil.
2. Comprueba en **Repos** que la fuente de la app esté activa para ese reloj. Pulsa **Sincronizar** y abre **Mis apps → Actualizaciones**.
3. En apps como Haul, elige **Usar versión de Wear OS**. Revisa el APK, pulsa **Enviar** y confirma en el reloj. Es posible cambiar de edición aunque ambas se llamen 1.15.0. El paquete y la firma deben coincidir y el código de versión no puede ser inferior.
4. Comprueba que ahora figura **Wear OS** bajo el nombre de la app en **Instaladas**. Si el reloj aún tiene una versión anterior de NexoDroid y los códigos coinciden, abre la ficha en el móvil y pulsa **Reinstalar para Wear OS**. Para que el reloj identifique la edición instalada, actualiza NexoDroid desde **Dispositivos**.

Si elegiste un archivo local de móvil y el catálogo tiene una edición de reloj con la misma firma, **Usar versión de Wear OS** abre otra pantalla de revisión. Comprueba el origen y el tamaño antes de enviar. En Android TV funciona igual.

<p align="center">
  <img src="images/variant-choice-es.png" width="31%" alt="Haul 1.15.0, APK genérico de 4,3 MB y alternativa para Wear OS de 2,2 MB">
  &nbsp;
  <img src="images/variant-send-es.png" width="31%" alt="Confirmación de Haul para Wear OS con botón Enviar">
  &nbsp;
  <img src="images/variant-installed-es.png" width="31%" alt="Instalación completada con la etiqueta Wear OS bajo Haul en Mis apps">
</p>

### Ejemplo con Borja · Apps

<table>
  <tr>
    <th width="33%">Elige una fuente</th>
    <th width="33%">Comprueba la huella</th>
    <th width="33%">Explora sus apps</th>
  </tr>
  <tr>
    <td><img src="images/alternatives-es.png" alt="Solo F-Droid activo en el reloj y seis opciones apagadas"></td>
    <td><img src="images/alternatives-confirm-es.png" alt="Dirección y huella de Borja · Apps con los botones Cancelar y Activar"></td>
    <td><img src="images/alternatives-results-es.png" alt="El filtro Wear OS de Borja · Apps muestra Haul, Rumb y NexoDroid para el reloj de prueba"></td>
  </tr>
</table>

Comprueba la huella en [la página del repositorio](https://borborborja.github.io/fdroid/). Si ya guardaste esa URL con otro nombre, busca su tarjeta en la lista principal. Se conservan el nombre, la huella, la prioridad y el estado del interruptor.

## Privacidad y estado del proyecto

No se necesita cuenta. Los móviles vinculados pueden consultar las apps instaladas y cambiar los repositorios. Los servidores de los repositorios reciben las peticiones de catálogos, imágenes y descargas. La búsqueda se hace en el dispositivo. Consulta [privacidad](../PRIVACY.md) y [seguridad](../SECURITY.md).

La 0.1.2 fue la primera versión pública. Se distribuye en [GitHub](https://github.com/borborborja/NexoDroid/releases) y aún no se ha enviado al repositorio oficial de F-Droid. Falta validar los menús, permisos y comportamiento de batería en dispositivos físicos de diferentes marcas. La interfaz incluye 20 idiomas. Los textos de terceros dependen de cada repositorio.

El trabajo original se dedica al dominio público mediante [CC0](../LICENSE) en la medida permitida por la ley. Las dependencias y los recursos de terceros conservan sus [licencias](../THIRD_PARTY_NOTICES.md).
