# NexoDroid

[English](../README.md) · [Español](es.md) · [Compilació](build.md) · [Proves](testing.md)

Explora F-Droid, instal·la APK i actualitza les aplicacions del rellotge Wear OS i d’Android TV. Pots gestionar tots dos dispositius des del mòbil o fer servir la botiga al rellotge i al televisor.

<table>
  <tr>
    <td width="28%" rowspan="2" align="center"><img src="images/phone-ca.png" alt="NexoDroid en català al mòbil"></td>
    <td align="center"><img src="images/tv-ca.png" alt="Catàleg d’aplicacions a Android TV"></td>
  </tr>
  <tr>
    <td align="center">
      <img src="images/update-ca.png" width="29%" alt="El punt verd indica que hi ha una actualització">
      &nbsp;
      <img src="images/update-detail-ca.png" width="29%" alt="GlucoWatch es pot actualitzar de la versió 0.1.42 a la 0.1.44">
      &nbsp;
      <img src="images/watch-ca.png" width="29%" alt="Aplicacions al dia al rellotge">
    </td>
  </tr>
</table>

## Comença pel mòbil

Instal·la [**NexoDroid-0.1.5-phone.apk**](https://github.com/borborborja/NexoDroid/releases/download/v0.1.5/NexoDroid-0.1.5-phone.apk) en un telèfon amb Android 8 o posterior. Inclou els dos instal·ladors. També pots [compilar l’aplicació](build.md). El rellotge ha de tenir Android API 28 o superior i el televisor Android TV o Google TV amb API 26 o superior. Les opcions de depuració i l’instal·lador del sistema depenen del fabricant.

1. Connecta el mòbil i el rellotge o televisor a la mateixa xarxa wifi de confiança. Mantén les pantalles enceses. Toca **Vincula un dispositiu** i tria **Wear OS** o **Android TV**.
2. Al rellotge, obre **Configuració → Sistema → Informació → Versions** i toca set vegades el número de compilació. Als Galaxy Watch, busca la versió del programari. Al televisor, ves a **Configuració → Sistema → Informació** i prem set vegades la compilació d’Android TV amb el comandament.
3. A les opcions de desenvolupador, activa la depuració ADB si hi apareix i la depuració sense fil. Autoritza només la teva xarxa.
4. Al mòbil, tria **Vincula per wifi**. A la pantalla de depuració sense fil del receptor, tria l’opció per vincular un dispositiu nou. Comprova l’adreça IP i el port suggerits o escriu-los. Introdueix al mòbil el codi de sis xifres que et mostra Android.
5. Torna a la pantalla principal de depuració sense fil i introdueix el port de connexió. És diferent del port de vinculació. Si el rellotge amaga el permís per instal·lar aplicacions, pots activar **Permet sol·licitar instal·lacions**. Continuaràs confirmant cada instal·lació.
6. Prem **Instal·la i vincula**. El primer telèfon queda vinculat automàticament. **Desactiva ADB i la depuració sense fil** tan bon punt acabis. La gestió habitual es fa per la xarxa local.

ADB dona un accés ampli al dispositiu. Utilitza’l només en equips propis. Si el fabricant no ofereix depuració per wifi, pots instal·lar a mà l’APK de rellotge o televisor i seguir els passos del QR.

## Actualitza des de F-WearDroid

Instal·la l’APK del mòbil sobre la versió que ja tens **sense desinstal·lar-la ni esborrar-ne les dades**. Obre l’aplicació que ja tens al rellotge o al televisor i connecta el mòbil a la mateixa xarxa. A **Dispositius**, prem **Actualitza NexoDroid** a la targeta corresponent. Confirma l’actualització al mòbil i al dispositiu. Quan Android acabi, torna a obrir NexoDroid al rellotge o al televisor.

Es conserven els vincles i els repositoris. No cal activar ADB ni escanejar un altre QR. Si gestiones el televisor des de dos mòbils, actualitza cada mòbil per separat. Només cal actualitzar el televisor una vegada.

## Comparteix un receptor entre diversos mòbils

Al rellotge o al televisor, obre **Telèfons vinculats → Afegeix un telèfon**. Al mòbil nou, prem **Vincula un dispositiu → Escaneja el codi QR**. També pots obrir una imatge del QR o introduir l’adreça i el codi a mà. Al rellotge, toca la icona del teclat sota el QR per veure’ls.

Compara el PIN que apareix a les dues pantalles. Si coincideix i has iniciat la petició, confirma-la al receptor. El QR dura dos minuts i només es pot fer servir un cop. Tens un minut per confirmar el PIN. No cal tornar a activar ADB.

Per treure l’accés d’un mòbil, selecciona’l a **Telèfons vinculats** del receptor. Els altres mòbils continuaran vinculats. Si has oblidat el dispositiu al telèfon mentre estava fora de línia, revoca també el telèfon al receptor.

## Aplicacions i repositoris

- A partir de la 0.1.4, tria el dispositiu i obre **Repos → Repositoris alternatius**. Borja · Apps, Guardian Project, IzzyOnDroid, KDE i NewPipe estan desactivats per defecte. Al Wear OS també hi trobaràs Hale. Pots consultar l’URL i l’empremta sense connectar-te al repositori. Compara-la amb la [publicada pel responsable](setup.md#alternative-repositories) i prem **Activa** si hi confies. Al rellotge i al televisor, obre **Repositoris**. Si desactives una font, conserva la posició. Si l’elimines, torna a aparèixer com a opció desactivada.
- Cada dispositiu té la seva llista de repositoris. Els telèfons que el gestionen en comparteixen els canvis. Afegeix una URL HTTPS compatible amb F-Droid v2 o escaneja el codi QR. Els APK de repositoris externs no passen per la revisió de F-Droid. Comprova l’empremta SHA-256 publicada pel responsable abans de confiar-hi. També pots canviar-ne l’ordre, desactivar-los o eliminar-los.
- Pots enganxar l’enllaç sencer amb `?fingerprint=…`. El mòbil en verifica la signatura encara que el rellotge o el televisor estiguin desconnectats. Per desar el repositori, obre NexoDroid al dispositiu triat, connecta tots dos a la mateixa wifi i prem **Confia-hi i afegeix-lo**. Si es perd la connexió, prem **Torna-ho a provar** al mateix formulari i confirma l’operació. No cal activar l’ADB.
- Prem **Explora** a la targeta del repositori per veure’n les aplicacions. Al rellotge o al televisor, tria la font a **Repositoris** i prem **Explora**. **Totes les aplicacions** inclou versions per a mòbil que poden ser difícils de fer servir en altres pantalles. Es mantenen els requisits de maquinari, versió d’Android i signatura. El catàleg general respecta la prioritat entre editors. Si coincideixen el paquet i la signatura, dona preferència a l’APK específic del dispositiu. La × al costat del nom treu el filtre.
- A **Explora**, filtra per repositori o categoria. El catàleg inicial inclou [Immich Wear](https://f-droid.org/packages/fi.nikosavola.immichwear/), [ClockifyWearOS](https://f-droid.org/packages/fi.nikosavola.clockifywear.fdroid/) i [GlucoWatch](https://f-droid.org/packages/io.github.antonkulaga.glucowatch/). Les aplicacions que només mostren captures del rellotge poden necessitar un APK diferent.
- A **Les meves apps**, sincronitza les dades per veure les actualitzacions disponibles. Tria **Consulta el catàleg complet** per comprovar altres aplicacions instal·lades. La primera baixada de l’índex complet pot ocupar desenes de megabytes. Si el repositori ho permet i la memòria cau es conserva, les properes baixades poden incloure només els canvis signats.
- Per enviar un fitxer local, tria **Les meves apps → Tria un APK**. També pots triar l’arxiu a Baixades i tocar **Comparteix → NexoDroid**. Cal un únic APK signat i autònom de fins a 512 MiB. No s’admeten paquets dividits, XAPK ni AAB.
- Un punt verd al botó d’actualitzacions del rellotge indica que hi ha una versió nova. Comprova les dues versions abans d’actualitzar. Si una baixada del repositori coincideix amb el catàleg del receptor, hi veuràs els avisos sobre publicitat, seguiment o serveis privatius. Un fitxer local pot no tenir avisos.
- Revisa l’aplicació rebuda i confirma la instal·lació al rellotge o al televisor. Si Android t’ho demana, autoritza NexoDroid a instal·lar aplicacions desconegudes i torna a la pantalla de revisió.
- Obre NexoDroid al receptor per gestionar-lo. **Mantén la connexió** permet que continuï disponible en segon pla. Consumeix més bateria i s’ha de tornar a activar després d’un reinici.

### Si has instal·lat la versió de mòbil al rellotge

**Encara tens NexoDroid 0.1.4?** Per a Haul, selecciona el rellotge i envia l’[APK de Wear OS 1.15.0 de Borja · Apps](https://borborborja.github.io/fdroid/repo/com.bor_devs.shoplist_11500_wear.apk) des de **Les meves apps → Tria un APK**. Comprova que ocupa 2,2 MB. Per detectar l’edició instal·lada, fes servir [NexoDroid 0.1.5](https://github.com/borborborja/NexoDroid/releases/download/v0.1.5/NexoDroid-0.1.5-phone.apk).

A la versió 0.1.5, el nom de dalt indica el dispositiu de destinació. L’etiqueta **Per a Wear OS** identifica l’APK del rellotge. Si hi diu **Android genèric**, podria ser la versió de mòbil. Per veure també aquests APK en un repositori, tria **Totes les aplicacions**.

1. Deixa l’aplicació instal·lada. Obre NexoDroid al rellotge i tria’l al mòbil.
2. A **Repos**, comprova que la font estigui activa per a aquest rellotge. Prem **Sincronitza** i obre **Les meves apps → Actualitzacions**.
3. En aplicacions com ara Haul, prem **Fes servir la versió de Wear OS**. Revisa l’APK, toca **Envia** i confirma la instal·lació al rellotge. Pots canviar d’edició encara que totes dues es diguin 1.15.0. El paquet i la signatura han de coincidir i el codi de versió no pot ser inferior.
4. Comprova que a **Instal·lades** ara hi digui **Wear OS**. Si el rellotge encara té una versió anterior de NexoDroid i els codis coincideixen, obre la fitxa al mòbil i tria **Torna a instal·lar per a Wear OS**. Per detectar l’edició instal·lada, actualitza NexoDroid des de **Dispositius**.

<table>
  <tr><th width="33%">Fitxer local</th><th width="33%">Aplicació instal·lada</th><th width="34%">Confirmació al rellotge</th></tr>
  <tr>
    <td><img src="images/variant-choice-ca.png" alt="El mòbil ofereix la versió de Wear OS de Haul en comptes de l’APK genèric"></td>
    <td><img src="images/variant-repair-ca.png" alt="Les meves apps detecta que la versió instal·lada és la d’Android genèric"></td>
    <td align="center"><img src="images/variant-review-ca.png" alt="El rellotge mostra Haul per a Wear OS abans de la instal·lació"></td>
  </tr>
</table>

## Privacitat i llicència

No cal cap compte. Els mòbils autoritzats poden veure les aplicacions instal·lades i canviar els repositoris. Els repositoris reben les peticions dels índexs, les imatges i els APK. Consulta els detalls de [privacitat](../PRIVACY.md) i [seguretat](../SECURITY.md).

La 0.1.2 va ser la primera versió pública. Es distribueix a [GitHub](https://github.com/borborborja/NexoDroid/releases) i encara no s’ha enviat al repositori oficial de F-Droid. Encara cal validar-la en dispositius físics de diferents marques. La interfície és disponible en 20 idiomes i les descripcions externes depenen del repositori.

El treball original es dedica al domini públic mitjançant [CC0](../LICENSE) en la mesura que permet la llei. Les dependències i els recursos de tercers conserven les seves [llicències](../THIRD_PARTY_NOTICES.md).
