# Nissen

En app som visar var nissen (tomten) på din gård kanske är just nu, helt på låtsas. Kartan visar i stort sett bara den egna tomten. En liten nisse med röd luva tassar runt på den, vilar ibland, sover på dagen och smiter ibland ut en bit utanför tomten.

Språk (18, samma som konserthusappen): svenska, engelska, norska (bokmål och nynorska), danska, isländska, finska, tyska, franska, italienska, spanska, portugisiska, nederländska, polska, tjeckiska, ungerska, ukrainska och turkiska. Engelska används när telefonens språk saknas. Nissen heter på respektive språk nisse/tomte, tonttu, búálfur, Wichtel, lutin, folletto, duende, kabouter, skrzat, skřítek, manó, домовик och cüce.

| Mapp | Innehåll |
|---|---|
| `android/` | Androidappen i Kotlin/Compose. Kartan är MapLibre med kartbilder från OpenFreeMap (gratis, ingen nyckel). Paket `app.nissen`. |
| `ios/` | iPhone-appen i SwiftUI med Apples karta (MapKit). Projektet skapas med XcodeGen ur `project.yml`. Bundle-id `app.nissen`. |
| `texter.json` | Alla texter på alla språk. Kör `python3 tools/texter.py` efter en ändring. Skriptet skriver Androids `strings.xml` och iPhones `Localizable.strings` och `InfoPlist.strings`. |
| `docs/` | `integritet.html`, integritetssidan som appen och butikerna länkar till (`https://stalbin.github.io/nissen/integritet.html`, kräver GitHub Pages från mappen `docs`). |
| `skiss/` | Klickbara skisser: `index.html` (kartan) och `gatubild.html` (hur gatubilden kan se ut, med ritat hus). Kör `python3 -m http.server` i repot och öppna `/skiss/`. |
| `ikon/` | `rita.py` ritar appikonen som PNG (App Store 1024 och Play 512). Androids ikon är vektorer i `res/drawable`. |

Bygget görs bara på GitHub Actions (*Android* och *iOS*), aldrig lokalt.

## Tomten
Första gången frågar appen efter platsen och lägger tomten där. Tomten är en cirkel med en radie på 10–150 meter (30 från början). Med *Flytta tomten* trycker man på kartan där tomten ska ligga och drar i reglaget för storleken. Platsen sparas bara i telefonen och skickas aldrig någonstans. Appen har ingen säkerhetskopia av den.

## Hur nissen rör sig
Samma regler finns i `NisseWalk.kt` och `NisseWalk.swift`.

- Allt räknas i bråkdelar av tomtens radie: 1,0 är tomtgränsen. En större tomt ger alltså längre promenader.
- Tiden delas i **segment om 5 minuter**. I början av varje segment har nissen en målpunkt. Han står still första delen av segmentet (35–65 %) och går sedan dit, med lite vinglande.
- **Målpunkten** räknas fram ur ett frö som slumpas en gång per installation och segmentets nummer, med en enkel hashfunktion. Därför går det att räkna ut var han varit tidigare, och **spåret** för de senaste tre timmarna kan ritas (en punkt i minuten).
  - 7 %: en bit **utanför tomten**, 1,08–1,58 radier från mitten.
  - 33 %: ett av tre **favoritställen** på tomten (fasta för varje frö).
  - 60 %: en slumpad punkt på tomten.
- **Vila**: i varje segment kan han stå kvar där han var. Sannolikheten beror på klockan: 90 % mellan 10 och 14 (då *sover* han), 55 % kl. 8–10 och 14–16, annars 25 %. Han är alltså mest i rörelse när det är mörkt.
- **Läget** i rutan överst: *utanför tomten* om han är längre bort än radien, *tassar runt* om han rör sig, annars *sover* (10–14) eller *står still och lyssnar*.

Enhetstesterna i `android/app/src/test` kontrollerar att vägen är densamma för samma frö, att han mest håller sig på tomten men någon gång smiter ut, och att han rör sig mer på natten än på dagen.

## Pris: provperiod och årsprenumeration
- **Tre dygn gratis** från första öppningen. Dag 2 kommer en påminnelse, och från dag 3 visas bara låssidan.
- Sedan **1 € per år**, en automatiskt förnyad prenumeration med produkt-id `nissen_yearly` i båda butikerna:
  - **Play Console:** Tjäna pengar → Prenumerationer → `nissen_yearly` med en årlig basplan. Butikens egen provperiod behövs inte, eftersom appen sköter den.
  - **App Store Connect:** Prenumerationer → en grupp → `nissen_yearly`, 1 år.
- Låssidan har länkar till integritetssidan och, på iPhone, Apples standardvillkor (EULA), som Apple kräver för prenumerationer.

## Gatubilden (Google Street View)
- När nissen är på framsidan, alltså närmare vägen än tomtens mitt och inom 40 grader från där Googles kamera tittar, visas knappen *Nissen syns i gatubilden!*.
- Gatubilden kan öppnas **högst 2 gånger per dygn**, eftersom varje öppning kostar pengar hos Google (ungefär 0,013 € efter gratiskvoten). Med 1 € per år blir det ungefär 0,68 € per användare efter moms och butikens avgift.
- Var Googles kamera står hämtas från Street View-metadatatjänsten, som är gratis. Därmed vet appen om nissen syns från vägen innan bilden öppnas.
- I bilden ritas nissen där han står, med en kamerahöjd på 2,5 m och en nisse som är 0,9 m hög med luvan. Står han bakom huset står det det i stället.
- **Nyckeln:** I Google Cloud skapar du ett projekt med betalning och aktiverar *Maps SDK for Android*, *Maps SDK for iOS* och *Street View Static API* (metadatan). Skapa sedan en API-nyckel och lägg den som hemligheten `MAPS_API_KEY` i repot. Lås nyckeln till de här API:erna. Sätt en daglig kvot och ett budgetlarm. Utan nyckeln byggs apparna utan gatubild.

## Jakten
- Telefonens position visas som en blå prick medan appen syns på skärmen. Den följs inte i bakgrunden.
- Med *Jaga nissen* stannar nissen där han är. När telefonen kommer inom **6 meter** smiter han på 1,5 sekunder till ett nytt ställe 10–25 meter bort. Han springer ungefär bort från telefonen, men aldrig längre än 1,25 radier från tomtens mitt. Är positionen osäker räcker det att komma närmare än GPS-noggrannheten (högst 15 m).
- Rutan överst visar *Nästan fångad* och antalet gånger han smitit. Spåret döljs under jakten, och han går tillbaka till sin vanliga runda när jakten slutar.
- Reglerna finns i `Chase.kt` och i `Chase` i `NisseWalk.swift`. Testerna finns i `ChaseTest.kt`.

## Nära nissen
Knappen *Nära nissen* zoomar in så att kartan visar ungefär 12 meter i bredd (`CLOSE_UP_M` i Android, `closeUpDistance` på iPhone). Kartan följer sedan nissen. Trycker man igen visas hela tomten. På så nära håll har kartan få detaljer, oftast bara gräsytor, gångar och husens konturer.

## Flygbild
Knappen *Flygbild* byter kartan mot satellitbild med vägnamn. På iPhone är det Apples bild (`.hybrid` i MapKit). På Android är det Googles bild i Maps SDK (`AerialMap.kt`), som kräver `MAPS_API_KEY`. Knappen syns inte utan nyckeln. Lantmäteriets aktuella flygbilder (Ortofoto Visning) har en licensavgift, och de historiska är för gamla, så de används inte.

## Nissens ben
Nissen har korta ben och stövlar. När han flyttar sig (mer än 0,003 radier på en sekund) eller smiter under jakten byts bilden mellan vänster och höger fot lyft var 220:e millisekund.

## Leta efter nissedockan
En vuxen gömmer en riktig nissedocka. Föräldraknappen uppe till höger (en vuxen och ett barn) öppnar *Föräldraläge* när man håller den intryckt i tre sekunder. Ett vanligt tryck visar bara en påminnelse. Där trycker man på kartan där dockan ligger. Platsen sparas bara i telefonen och syns bara i föräldraläget (`DollHunt` i `Doll.kt` och `Doll.swift`).

Barnen ser sedan i statusrutan hur långt telefonen är från dockan:

| Avstånd | Text |
|---|---|
| under 3 m | Brännhett! Dockan är alldeles här |
| 3–6 m | Hett! |
| 6–12 m | Varmt |
| 12–20 m | Ljummet |
| 20–35 m | Kallt |
| över 35 m | Iskallt |

Under föräldraknappen visas en termometer som stiger från blått (iskallt, 35 m eller mer) till eldrött (dockan inom 3 m). *Varmare …* och *Kallare …* visas när avståndet har ändrats med minst 1,5 meter. GPS:en missar ofta några meter, så de sista metrarna får barnen leta med ögonen.

## Nissen tittar ut mot vägen
När Google har en gatubild nära tomten (inom 150 m) går nissen var 7:e minut fram mot vägen och tittar ut i 2 minuter. Han går dit och tillbaka på 20 sekunder och står 60 % av radien från mitten, i riktning mot platsen där Googles bil tog fotot (`StreetView.position` och `visitWeight` i båda apparna). Under tiden står det *Nissen tittar ut mot vägen*, och gatubildsknappen syns. Resten av tiden visas en rad med texten *Nissen är på baksidan av huset just nu*, så att man vet att det finns en gatubild att vänta på.
