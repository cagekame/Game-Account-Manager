# Game Account Manager

An Android app that finds free PC games on the stores you use, tells you about them and helps you claim them.

*[Leggi in italiano](#in-italiano)*

## What it does

- **Finds free games** on Steam, Epic Games Store, GOG, Amazon Luna and Ubisoft. Keys and giveaways from other sites are left out.
- **Notifies you** when a new one appears, with a choice of stores, content types and quiet hours.
- **Skips what you already own.** It reads your Steam, GOG and Epic libraries and does not suggest a game you have on any of them.
- **Searches your games**, so you can see which account has them.
- **Shows only the DLC you can use**, for games you own on the same store. You can turn it off.
- **Hides games you do not want.** They are no longer listed or notified, and you can bring them back.

| Store | Sign-in | How a game is claimed | Reads your library |
|---|---|---|---|
| Steam | Yes | The app opens the game's page, you confirm | Yes |
| GOG | Yes | The app opens GOG's home page, you confirm | Yes |
| Epic Games Store | Yes | The app opens the game's page, you confirm | Yes |
| Amazon Luna | Yes, needs Prime | The app opens the game's page, you confirm | No |
| Ubisoft | No | Opens in your browser | No |

The app is young. Reading the libraries and claiming on Epic have been tried on a real phone; claiming on the other stores still needs more testing.

## Your data

- You sign in on each store's own page. The app does not read or store your passwords.
- Sign-ins and the list of your games stay on your phone and are left out of backups.
- Offers are read without your accounts, except on Luna. Your libraries are read only when you sign in, come back from a claim or tap refresh.
- There is no server, no account to create, no ads and no tracking. The app talks directly to the stores and to [GamerPower](https://www.gamerpower.com), which have their own privacy policies.

## Bugs and ideas

[Report a bug](https://github.com/cagekame/Game-Account-Manager/issues/new?template=bug.yml) or [suggest a feature](https://github.com/cagekame/Game-Account-Manager/issues/new?template=feature.yml), in English or Italian. Issues are public: do not include passwords, emails or order numbers.

## Build it

There is no ready-made download yet. You need JDK 21 and the Android SDK; no API key is required. The app runs on Android 7.0 and later.

```bash
git clone https://github.com/cagekame/Game-Account-Manager.git
cd Game-Account-Manager
./gradlew :app:assembleDebug
```

## Credits and license

This is a modified version of [GDealz](https://github.com/Rajkumarbhakta/GDealz) by Rajkumarbhakta, changed since December 2026: deals, search and price tracking were removed; store sign-in, libraries and claiming were added.

Released under the [GNU General Public License v3.0](LICENSE), like the original.

Not affiliated with Valve, Epic Games, GOG, Amazon, Ubisoft or GamerPower. Names and trademarks belong to their owners.

---

## In italiano

Un'app Android che trova i giochi PC gratis sugli store che usi, ti avvisa e ti aiuta a riscattarli.

### Cosa fa

- **Trova i giochi gratis** su Steam, Epic Games Store, GOG, Amazon Luna e Ubisoft. Codici e omaggi di altri siti sono esclusi.
- **Ti avvisa** quando ne esce uno nuovo: scegli tu store, tipi di contenuto e ore silenziose.
- **Salta quelli che hai già.** Legge le tue librerie Steam, GOG ed Epic e non ti propone un gioco che possiedi su una di queste.
- **Cerca tra i tuoi giochi** e ti dice su quale account li hai.
- **Mostra solo i DLC che puoi usare**, cioè quelli dei giochi che hai sullo stesso store. Puoi disattivarli.
- **Nasconde i giochi che non ti interessano.** Non li mostra e non li notifica più; puoi sempre farli tornare.

| Store | Accesso | Come si riscatta | Legge la libreria |
|---|---|---|---|
| Steam | Sì | L'app apre la pagina del gioco, confermi tu | Sì |
| GOG | Sì | L'app apre la home di GOG, confermi tu | Sì |
| Epic Games Store | Sì | L'app apre la pagina del gioco, confermi tu | Sì |
| Amazon Luna | Sì, serve Prime | L'app apre la pagina del gioco, confermi tu | No |
| Ubisoft | No | Si apre nel browser | No |

L'app è giovane. La lettura delle librerie e il riscatto su Epic sono stati provati su un telefono vero; il riscatto sugli altri store va ancora provato meglio.

### I tuoi dati

- Accedi sulla pagina ufficiale di ogni store. L'app non legge e non salva le password.
- Gli accessi e l'elenco dei tuoi giochi restano sul telefono e sono esclusi dai backup.
- Le offerte si leggono senza i tuoi account, tranne su Luna. Le librerie si leggono solo quando accedi, dopo un riscatto o se premi aggiorna.
- Non ci sono server, account da creare, pubblicità o tracciamento. L'app comunica direttamente con gli store e con [GamerPower](https://www.gamerpower.com), che hanno le loro informative sulla privacy.

### Bug e idee

[Segnala un bug](https://github.com/cagekame/Game-Account-Manager/issues/new?template=bug.yml) o [proponi una funzione](https://github.com/cagekame/Game-Account-Manager/issues/new?template=feature.yml), in italiano o in inglese. Le segnalazioni sono pubbliche: non inserire password, email o numeri d'ordine.

### Crediti e licenza

È una versione modificata di [GDealz](https://github.com/Rajkumarbhakta/GDealz) di Rajkumarbhakta, distribuita con la stessa licenza, la [GNU GPL v3.0](LICENSE). Non è affiliata agli store citati né a GamerPower.
