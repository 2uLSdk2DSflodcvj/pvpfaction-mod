# Mod PvP 1.8 / Faction / Économie (FR / EN) — Minecraft 26.3 (Fabric)

Mod complet **bilingue Français / Anglais** client/serveur développé pour **Minecraft 26.3** sous **Fabric** (Java 25, Loom 1.19, Fabric API 26.3) avec persistance transactionnelle **SQLite** (`world/pvpfaction/pvpfaction.db`) et configuration **JSON** (`config/pvpfaction.json`).

---

## Support Bilingue Français / Anglais (FR / EN)

- **Détection automatique par joueur (`AUTO` par défaut)** : chaque joueur voit automatiquement les menus GUI, le Scoreboard latéral, les messages du chat, l'ActionBar, les annonces globales, les objets spéciaux (Boussole de Pilleur / *Raider Compass*, Potions de Traceur de TP / *TP Tracker Potions*, Kit Duel P4U3), la signature des crafts (`Crafté par ...` / `Crafted by ...`) et le nom du PNJ (`Contrebandier` / `Smuggler`) dans la langue de son client Minecraft (`fr_*` ou `en_*`).
- **Commande joueur `/lang [fr|en|auto]`** : permet à chaque joueur de basculer à chaud sa langue personnelle (sauvegardée en SQLite dans `players.lang_pref`) et rafraîchit instantanément son Scoreboard et ses interfaces.
- **Commande admin `/admin lang <fr|en>`** : définit et sauvegarde dans `config/pvpfaction.json` (`defaultLanguage`) la langue de repli du serveur pour les clients utilisant une autre langue.
- **Dictionnaires client & composants partagés** : `assets/pvpfaction/lang/fr_fr.json` et `assets/pvpfaction/lang/en_us.json`.

---

## Système de Mise à Jour Automatique (Auto-Updater Client) & `/modversion`

- **Exécution avant Minecraft (`PreLaunchEntrypoint`)** : `PvpFactionPreLaunch` s'exécute automatiquement au lancement côté **client uniquement** (désactivé sur un serveur dédié).
- **Configuration locale (`config/pvpfaction_updater.json`)** : générée automatiquement avec `"auto_update": true`, `"version_url"` pointant vers le `version.json` distant (GitHub Raw / Releases) et un timeout court de **4 secondes** (aucun blocage hors-ligne).
- **Fenêtre native sombre (Java Swing) & Sécurité SHA-256** : affiche la nouvelle version, le `changelog` et une barre de progression en direct pendant le téléchargement dans `mods/pvpfaction-<version>.jar.tmp`, vérifie l'empreinte **SHA-256**, renomme le `.jar` validé et planifie la suppression différée (Windows `cmd` / Linux & macOS `sh`) de l'ancien `.jar` après la fermeture automatique (`System.exit(0)`).
- **Vérification Client/Serveur & `/modversion`** : le serveur vérifie la version du mod de chaque joueur dès la connexion et déconnecte les clients non à jour avec un message explicite ; `/modversion` affiche en jeu la version installée.
- **Publier une nouvelle version automatiquement via GitHub Actions (`.github/workflows/release.yml`)** :
  1. Modifiez uniquement `version=` dans `gradle.properties` (ex : `version=1.0.1`).
  2. *(Optionnel)* Si vous souhaitez personnaliser les notes affichées aux joueurs, mettez `"version": "1.0.1"` et votre `"changelog"` dans `version.json` (sinon les messages de vos derniers commits seront utilisés automatiquement).
  3. Faites `git commit` et `git push` sur `main` : **GitHub Actions** compile le `.jar` sous Java 25, exécute les tests JUnit, crée la **GitHub Release `v1.0.1`**, calcule le hash **SHA-256** et met à jour `version.json` tout seul. Tous les joueurs recevront automatiquement la mise à jour à leur prochain lancement !

---

## Fonctionnalités incluses

1. **Combat PvP 1.8, Parade à l'Épée (Sword Blocking), Équilibrage Haches & Pommes Cheat**
   - Suppression totale du cooldown d'attaque 1.9+ côté client et serveur (100 % des dégâts à chaque clic, spam-click actif).
   - **Physique de Knockback 1.8 stabilisée** : suppression de la double application vanilla `causeExtraKnockback`, recul horizontal et vertical constant, borné et prévisible pour enchaîner les combos au corps-à-corps (**W-Tap**, **S-Tap**, **Block-Hit**) sans propulsion aléatoire.
   - **Recalibrage 1.8 des Haches & Épées** : dégâts natifs modifiés via `DefaultItemComponentEvents.MODIFY` et serveur (Haches : Bois/Or = **3**, Pierre/Cuivre = **4**, Fer = **5**, Diamant = **6**, Netherite = **7** — toujours 1 point de moins que l'épée correspondante).
   - **Parade à l'épée 1.8 au clic droit (Sword Blocking)** : **réduction de 50 %** des dégâts entrants, rendu 1.8 en 1re et 3e personne, priorité conservée aux blocs interactifs et compatibilité **Block-Hit**.
   - **Canne à pêche PvP 1.8** : 0 dégât réel, recul de combo sans bloquer `damageCooldownTime`.
   - **Pommes Dorées Enchantées** : consommation bloquée en état de combat côté client et serveur, et cooldown configurable (45s par défaut) hors combat.
2. **Formatage Global du Chat & Signature Automatique des Crafts**
   - **Chat Global** : `[Faction] [Grade] [Pseudo] : [Message]` (ou `[Grade] [Pseudo] : [Message]` sans faction), avec couleurs et traduction par grade (`Esclave/Slave` = Gris `§7`, `Paysan/Peasant` = Vert `§a`, `Soldat/Soldier` = Cyan `§b`, `Philosophe/Philosopher` = Or `§6`) et couleur de faction personnalisable par le Chef.
   - **Signature des Crafts** : toute arme (épée, hache, lance, arc, arbalète, trident, masse) ou pièce d'armure fabriquée reçoit automatiquement le Lore traduisible `Crafté par [Pseudo]` / `Crafted by [Pseudo]`.
3. **Interface Inventaire (6 Boutons Dynamiques sans masquer les Potions)**
   - **Décalage automatique anti-chevauchement** : les 6 boutons `20x20` sur `InventoryScreen` détectent en temps réel les effets de potions actifs (`EffectsInInventory`) et se décalent proprement à droite des bannières d'effets (ou en barre horizontale sur petit écran) pour ne jamais masquer les potions.
   - **Ordre des 6 accès rapides** : `1. Ma Faction (/f menu)`, `2. Liste des Factions`, `3. Vente d'Objets (/sell)`, `4. Boutique des Grades (/ranks)`, `5. Classement Richesse`, `6. Classement Gloire & Primes`.
4. **Menu Général de Faction (`/f menu`) & 8 Améliorations Payantes (`/f money`)**
   - **Tableau de bord `/f menu`** : renommage direct via fenêtre de saisie textuelle côté client (Chef), sélecteur de couleur de faction, gestion interactive des membres triés par rôle avec têtes de joueurs (Promouvoir / Rétrograder / Exclure / Léguer Chef), accès direct au coffre `/f bank`, à la trésorerie `/f money` (dépôt/retrait rapide), aux QG `/f home 1` & `/f home 2`, à la diplomatie, à `/f seechunks` et aux améliorations.
   - **8 Améliorations de Faction** (débitées depuis la trésorerie `/f money` par le Chef ou les Officiers) :
     1. **Capacité de Membres** : `6` par défaut -> `10` (15 000 $) -> `15` (40 000 $) -> `20` (100 000 $).
     2. **Couleur de Faction personnalisée** : déblocage unique (10 000 $) pour le chat et le scoreboard.
     3. **Extension du Coffre (`/f bank`)** : `27 slots` par défaut -> `54 slots` (15 000 $) -> `2 onglets / 108 slots` avec boutons d'onglets intégrés (50 000 $).
     4. **Multiplicateur de Vente collectif (`/sell`)** : `+2 %` (20 000 $) -> `+4 %` (45 000 $) -> `+6 %` (90 000 $), cumulable avec le grade.
     5. **Renforcement des Claims (Anti Force-Unclaim)** : `+25 %` (25 000 $) -> `+50 %` (60 000 $) sur le coût d'un `/f forceunclaim` adverse.
     6. **Régénération de Power accélérée** : `5 min` par défaut -> `4 min` (20 000 $) -> `3 min` (50 000 $).
     7. **Second Home de Faction (`/f home 2`)** : déblocage unique (30 000 $) pour `/f sethome 1|2` et `/f home 1|2`.
     8. **Bonus passifs de Territoire** : `Haste I` continu dans ses claims (35 000 $) -> `Haste I + Speed I` continus (75 000 $).
5. **Repérage de Bases Non-Claim (*Nature* / *Wilderness*) & Entité `pvpfaction:contrebandier`**
   - **Contrebandier / Smuggler** enregistré en tant qu'entité personnalisée invocable via `/summon pvpfaction:contrebandier` (avec autocomplétion) et apparaissant naturellement de manière non-bloquante au centre des villages (près de la cloche/lits via POI) dès **8 villageois minimum** dans un rayon de 64 blocs (max 1 par village).
   - **Boussole de Pilleur / Raider Compass** (3 / 6 / 15 charges) & **Potions de Traceur de TP / TP Tracker Potions** (*Perception Spatiale* / *Spatial Perception* 30 / 45 / 60m).
6. **Scoreboard Latéral (*No-Flicker*), Combat Tag 30s, Duels P4U3, Grades (`/back` Philosophe), Économie, Trade, Primes & Elo**
   - Scoreboard temps réel (`/sb`), Combat Tag 30s avec vignette rouge pulsante, Duels Full P4U3 isolés, Grades évolutifs (`/ranks`, incluant `/back` jusqu'à **10 minutes après la mort** pour le grade **Philosophe**), `/sell` + Grille des tarifs, `/trade` Objets contre Argent, Primes `/bounty`, vol PvP 5 %, Killstreaks et Gloire Elo.

7. **Trois Nouveaux Minerais Endgame (Platine, Titane & Tungstène — Minage 3×3) et Tooltip Dynamique `/sell`**
   - **Platine** *(Hautes montagnes enneigées, Y -58 à 16, 2 filons/chunk, pioche Diamant+)* : durabilité 2 400, vitesse de minage accélérée (**16.0**, presque 2× la Netherite), Épée 8.5 / Hache 7.5, Armure 20 pts + 14 robustesse, vente `/sell` `250 $ / 350 $ / 3 150 $`.
   - **Titane** *(Badlands & Déserts, Deepslate Y -64 à -16, 1 filon/chunk, pioche Platine/Netherite+)* : durabilité 3 200, vitesse de minage très rapide (**24.0**, ~2,7× la Netherite), Épée 9.5 / Hache 8.5, Armure 22 pts + 18 robustesse, vente `/sell` `550 $ / 750 $ / 6 750 $`.
   - **Tungstène** *(Deep Dark & Dripstone Caves, Deepslate Y -64 à -32, 1-2 blocs, ~0.5 filon/chunk, pioche Titane+)* : durabilité 4 500, vitesse de minage extrême (**35.0**, ~4× la Netherite), **Pioche en Tungstène à minage 3×3** (plan orienté selon la face minée, mode précision 1×1 en s'accroupissant, respect total des claims, conteneurs, Fortune et Toucher de Soie), Épée 10.5 / Hache 9.5, Armure 24 pts + 24 robustesse + +10 % résistance au recul/pièce, vente `/sell` `1 100 $ / 1 500 $ / 13 500 $`.
   - **Infobulle de prix par stack en direct dans `/sell`** : affiche au survol de tout objet dans le GUI `/sell` (dépôt et inventaire) le `Prix unitaire` et la `Valeur du stack (xQuantité)` incluant les bonus actifs (ou `Non vendable`).

---

## Compilation

Prérequis : **JDK 25+**

```bash
./gradlew build
```

Le fichier `.jar` compilé (incluant `sqlite-jdbc` embarqué) est généré dans `build/libs/pvpfaction-1.1.3.jar`.
