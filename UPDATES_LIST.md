## UPDATE — Rewards par asli diamond (Dec 2026)

- CDK Rewards screen par diamonds ka ASLI icon (admin panel "gemPill", warna game ka pf_diamond) — wahi jo wallet par lagta hai. `GemIcon` ab internal.

## UPDATE — Settings asli list + CDK Collect + Bag Everyone (Dec 2026)

- Settings ab poori screen, asli apps jaisi: upar back + "Settings", groups (Account / Sound / Gift code), har row saaf, asli switch, "CDK code" row par "Redeem" button, neeche "Log out".
- CDK lagne par "Rewards": diamonds + har gift ka ASLI game sticker, upar xN (kitne mile), neeche "Collect".
- Bag tab se "Everyone" ko bhi bhej sakte hain: room ke har asli active bande ko (bots nahi) ek ek. Bag mein kam hon to "Need X · have Y".

## NAYA — Settings naya design + Redeem Code + Backpack (Dec 2026)

- Settings (Home → Settings): naya professional design — gehra neela/jamni panel, profile patti (Game ID + login), Sound / Account / Rewards sections, neeche chamakdar "Redeem Code" aur saaf "Log out". App version JAAN BOOJH kar nahi dikhta.
- Redeem Code dialog: code likho → server → "+5,000 diamonds" aur Backpack mein aaye gifts ki list.
- Room gift panel mein 4th tab "🎒 Bag": CDK ke gifts (tasveer, xN, kitne din baqi). Kisi ek bande ko FREE bhejo (Everyone nahi).
- Files: `YallaHomeScreen.kt`, `StickerUi.kt`, `PartyScreens.kt`, `BackendClient.kt`.

## NAYA — Poore app ka code obfuscate (R8) (Dec 2026)

- `app/build.gradle.kts` release mein `isMinifyEnabled = true` + `app/proguard-rules.pro`.
- R8 ab POORE app ke Kotlin code ke class/method naam a,b,c... kar deta hai — jadx se decompile karne par code parhna bahut mushkil. Yahi asal "modding hard" wali cheez hai (sirf .so wala 300 KB nahi).
- Resource shrinking band rakhi (RoomPanelScreens getIdentifier se drawable load karta hai).
- keep-rules: JNI (appguard), WebView JS bridge, enum, Parcelable, OkHttp, Play Integrity, Billing, SVGAPlayer, Concentus.
- ZAROORI: release build pehli dafa TEST karein (login, room, DP, gift, YouTube, awaaz, purchase). Koi screen crash kare to logcat ki line bhejein. Band karna ho: isMinifyEnabled = false.

## NAYA — Server ka address native (.so) mein (Dec 2026)

**App (voiceparty.zip)** — `cpp/appguard.c`, `AppGuardNative.kt`, `BackendClient.kt`, `scripts/appguard_gen.py`
- Server ka WS address ab app ke native library (.so) ke andar XOR-obfuscated hai. jadx / apktool se APK decompile karne par server ka pata plaintext nahi milta (pehle Kotlin mein saaf likha tha).
- Library load na ho to Kotlin fallback (purane build na tooten).
- Host badlein to: `python3 scripts/appguard_gen.py --url "wss://<naya host>/ws"` chala kar output `appguard.c` ke SERVER_URL[] mein paste karein.
- Signature check pehle se native mein tha (appguard.c) — chalu karne ke liye `--cert` wala tareeqa isi file mein likha hai.

## NAYA — Update screen + Versions (Dec 2026)

**App (voiceparty.zip)** — naya file `ui/common/AppBlockScreen.kt`, badlav `MainActivity.kt`
- Purani app ko ab chhota dialog nahi, poori screen (asli screen jaisi): bada icon, "Update Available", saaf paigham aur bada "Update Now" button. Modded app par "App Not Genuine".
- App ke andar version number kahin nahi dikhta (modders ko madad na mile). Version sirf server ko header mein jata hai, aur admin ko /admin/versions par.

# Voice Ludo Party — saare updates (shuru se ab tak)

Yeh dono zip (voiceparty.zip = app, backend-admin.zip = backend + admin panel) LATEST hain. In mein is chat ke saare badlav shamil hain.

## NAYA — 15 mic + Room Level / Room EXP (is baar)

**Backend (backend-admin.zip)** — naya file `party_roomexp.go`, `party.go` aur `party_pk.go` / `hub.go` mein chhote badlav
- 15 mic: OFFICIAL room (jis room ka owner Official ho) ko pehle din se. Baaki sab rooms ko room level 30 unlock hone par hi. Owner Mic Settings mein 5 / 10 / 15 chun sakta hai (default 10). Team Mode aur PK Battle pehle jaise 10 / 8 mic par.
- 11-15 numbar ki seat par bhi awaz aur chat baqi seats jaisi.
- Room EXP: koi bhi ID room mein 1 ghanta baithe to room ko +2,000 EXP. Ek ID roz zyada se zyada 5,000 EXP room ko de sakti hai (hadd ID par, kisi bhi room mein baithe).
- Room level (har level ka naya EXP): L1 1,000 | L2 4,000 | L3 6,000 | L4 9,000 | L5 13,000 | L6 19,000 | L7 27,000 | L8 38,000 | L9 55,000 | L10 80,000 | L11 90,000 | L12 100,000 ... har level +10,000 (L30 280,000, L50 480,000). Table badalni ho to `party_roomexp.go` mein `partyLevelSteps`.
- Panel Settings se badal sakte ho (khali = default): `room_exp_per_hour` (2000), `room_exp_daily_cap` (5000), `room_seats15_level` (30).
- Room chat ka purana +1 EXP pehle jaisa chalta hai.

**App (voiceparty.zip)**
- Room mein 15 mic (teen line, har line mein 5). Mic Settings aur room Settings dono mein "15 Mic" ka option. Jis room mein 15 allowed nahi wahan option par "Room Level 30 or Official room" likha dikhta hai.
- Awaz ke slots 0..14 (VoiceEngine).
- Royal Vehicle (Entry Car) mein naya "Flaming Supercar" (aapki SVGA file). Room mein jis ne lagayi ho uske aate hi gaadi ek baar chalti hai (~2.6 sec); Store > Royal Vehicle mein list mein loop mein dikhti hai, tap par preview + Replay. Qeemat 10,000 diamonds (admin panel > Coming soon > Royal Vehicle mein badal sakte ho).

## App (voiceparty.zip)

### Profile / ID
1. Chhoti ID (3 ya 4 digit) wale users ke liye "ID:" ki jagah GIF badge, aur number ka rang tier ke hisaab se (peela / turquoise / neela). Room, search, social, user card, share sab jagah.
2. Mic seat par Magic Card lagne se DP chhoti ho jati thi, theek ki.

### Store (sab abhi "Coming soon")
3. Entry Effects: 6 naye chalte hue banners. Tap karne par preview. Royal 3/4/5 ke cards par wahi asli patti (SVGA) jo game mein chalti hai.
4. Profile Card: Starry Promise, Cars (asli gulab ki pattiyan girti hain, gaadiyan aage-peeche) aur Butterfly. Preview mein room ke user card mein DP ke peeche dikhta hai.
5. Royal Vehicle: sunehri sports car ki entry, preview ke saath.
6. NAYA: admin panel se "Coming soon" sirf chuni hui IDs ke liye kholo, ya sab ke liye (neeche backend mein dekho). Khule user ko "Coming soon" ki jagah "Available" dikhta hai.

### Official restriction
7. Official report se lagi pabandi: mic seat, room chat aur DP band. Private chat (DM) band NAHI. Error par baqi waqt ka popup aur room mein chhoti patti (kitna waqt bacha).

### Events
8. Level Reward: naya design. "My Level" card mein kul XP (pichli XP saath), aaj ki Game XP aur Gift XP ki patti, levels ki seedhi, chamakta sunehra Collect button, "Collect all".
9. Daily Reward: naya popup. Day 1-6 grid aur Day 7 chest, game ke apne coin / diamond / chest, tick, "TODAY", har din EK reward (x2 nahi).
10. Daily Tasks: diary jaisa design, har task ka dabba (chhota sona / bada sona / neela diamond), Go / Claim / Done. Claim par dabba khulta hai aur reward dikhta hai.

### Room
11. Room chat ki photo ab 24 ghante baad khud mit jati hai (MongoDB mein nahi jati).
12. Rooms ki list: pehle jaisi (aap ka design), koi badlav nahi.

### Crash fixes (room mein background par)
13. Android ne app band kar di ho to wapsi par app saaf shuru hoti hai (purani room screen khali memory ke saath nahi khulti, jis se "Close app" aata tha).
14. Mic service ka crash (background mein) theek.
15. Background mein aane wale room messages ya awaz ke kisi error se app band nahi hoti.
16. App crash ho to agli baar error screen dikhti hai (Copy karke bhej sakte ho).

### Ludo game
17. Diamond se dobara roll (re-roll): kabhi kabhi tap ke baad bhi nahi ghoomta tha, theek kiya. Tap karte hi foran ghoomta hai. Atak kar ghoomta rehne wala bug theek.
18. Re-roll ki ring 2 second. Token na chal sake aur re-roll na kiya to ring khatam hote hi turn agle player ko.
19. Token khana-ba-khana smooth aur aaram se chalta hai (koi chhalaang nahi), aur khane ke andar fit rehta hai (khane se bada nahi hota).
20. Dice: wahi pehle wala safed dice (admin panel ki images). Mera koi dice nahi laga.
21. Game chat yaad rehti hai: chat kholo to upar game ki saari baatein (game khatam hone tak). Naye message par laal ginti.
22. Token ghar pahunche to upar "TOKEN HOME!" ki chhoti animation, ek baar.
23. VIP aur Royal crown ab naam ke aage (DP ke upar nahi).

## Backend + Admin panel (backend-admin.zip)

1. Official Panel: admin se link banta hai. Official is se diamonds daal / nikal sakte hain (koi hadd nahi), Royal 0-5, account ban / unban (hamesha), reports delete aur pabandi hatana, Official / Unofficial. Sab par chalta hai. Sab kaam ki history.
2. Admin mein record: kis Official ne kis ko report kiya.
3. Admin panel "simple": sirf zaroori kaam (accounts, coins / diamonds, users, Official). Design / game edit ek button se wapas dikhta hai (kuch delete nahi hua).
4. ID badge ke rang admin se (idbadge_color1..3).
5. Official report se timed pabandi: default waqt admin chunta hai (report_restrict_hours, default 12, 0 = hamesha), har user ka waqt alag badal sakte ho, waqt poora hote hi khud hat jati hai, admin hata sakta hai.
6. Account ban (hamesha): login band aur foran bahar.
7. Level XP (1-100): L2 = 20, L3 = 40, L30 par ~6,600, L40 par ~12,000 XP; pichli XP saath ginti. Har level ka alag Collect (coins + diamonds, har 5th level diamond dugne, har 10th level coins dugne). Roz ki hadd: Game 6,000 XP (goti kaatna 10, ghar 16), Gift 5,000 XP (3 diamond = 1 XP). Har roz nayi. Purane users ka level barqarar.
8. MongoDB mein koi photo nahi: chat photos ImgBB par 24 ghante (chat_photo_expire_hours), DP / room DP badalne par purani photo delete, purani photos ki safai ka job (lagi hui ImgBB par shift, baqi delete), /admin/api/media/cleanup se halat.
9. Daily Tasks naye: Win 1 Classic (2 Players), Win 2000 golds, Win 500 golds, Share room 1 time, Stay on mic 20 mins, Send 5 gifts. In sab ki ginti backend mein.
10. Re-roll: window 2 second (reroll_window_ms, default 2000) + 1 second mohlat; token na chal sake to ring khatam hote hi turn agay.
11. NAYA: Admin panel > Dashboard > "Coming soon (test IDs / sab ke liye)": Game IDs likho (sirf unke liye khule), ya "Sab ke liye kholo (All)". Settings: soon_test_ids, soon_open_all.

## Deploy ke baad zaroori
- Backend deploy karo, phir app ka naya build banao.
- Admin > Game tab mein reroll_window_ms pehle se 2500 save ho to 2000 kar do.
- ImgBB key (IMGBB_API_KEY) Railway mein sahi ho.
- Asal Go aur Android build yahan nahi chal saka: build mein koi error aaye to bhej dena.

## NAYA (3 Dec 2026): ID GIF + Coming soon items diamonds se

### ID ki GIF (app + admin)
- Teen GIF (level1 purple, level2 gulabi-sunehri, level3 laal-sunehri) ab APK ke andar (assets/idbadge) aur backend mein bhi (/admin/img/idbadge_level1..3.gif).
- Admin panel mein "ID badge GIF" upload na ho to bhi yahi default GIF lagti hai — pehle GIF khali hone se app mein "ID:300" ki jagah koi GIF nahi aati thi, aur Custom ID page par GIF 1/2/3 ke button band ("upload nahi") rehte the.
- Apni GIF lagani ho to pehle jaisa Layout > Home > ID badge GIF 1/2/3 — wo default se upar aati hai.

### Coming soon items ab khareed kar use (app + backend)
- Entry Effects ke 6 banners, 3 Profile Cards aur Royal Vehicle: admin > Coming soon mein jin Game IDs ko likha (ya "Sab ke liye kholo") wo item par "💎 qeemat" dabakar diamonds se khareedte hain; item hamesha ke liye unka aur usi waqt lag jata hai. Use / In use se badal / utaar sakte hain.
- Qeemat: admin > Coming soon > "Diamonds price" (khali = default: banner 3000, card 5000, gaadi 10000; 0 = muft; off = na bikay).
- Room mein: khareeda banner aate waqt chalta hai (DP + naam ke saath), gaadi poori screen par ~6 sec, profile card DP par tap wale card ke peeche.
- Backend: soon_items.go (soon_get / soon_buy / soon_use), party_join mein "vehicle", party_user_card mein "card".

## NAYA (3 Dec 2026 — raat): DM voice message + crash fix

### DM voice message (kisi ko sunai deta tha, kisi ko nahi)
- Wajah 1 (sab se badi): user room mein ho (room "Keep" / background mein chal raha ho) to room ka mic phone ka mic pakde rakhta tha.
  DM recording mein sirf khamoshi jati thi -> saamne wale ko kuch sunai nahi deta tha (aur DM ki baat room mein bhi ja sakti thi).
  Ab DM record karte waqt room ka mic thori der ke liye ruk jata hai, recording khatam hote hi wapas (VoiceEngine.pauseForDmRecording).
- Wajah 2: clip seedha URL se stream hoti thi; .m4a ka index file ke aakhir mein hota hai, kai phones / kamzor net par play fail.
  Ab clip pehle poori download (cache) hoti hai phir bajti hai. Dobara tap = foran.
- Wajah 3: room chal raha ho (call mode) to MEDIA awaz kai phones par dab jati thi. Ab call mode mein clip call ke raste / volume se bajti hai.
- Volume bilkul zero ho to "turn up the volume" ka message.
- Khali (khamosh) recording ab bheji nahi jati ("Voice message is too short").

### Crash ("Close app")
- android:largeHeap="true", images ki memory cache 35% -> 20%, RAM kam ho to cache khali (onTrimMemory). Kam RAM wale phones ke liye.
- Baqi crash ki asal wajah ke liye: crash ke baad app dobara kholo -> laal "App crash hui thi" screen -> Copy -> bhejo.
- Voice clip download par bhi login token jata hai (server GET par token maange to bhi chale). Upload ka token URL-encode.
- Error message ab asal wajah batata hai (pehle har play error par "no longer available" aata tha, chahe asal masla net / server ho).

### Backend (backend-admin.zip) — dm_voice.go
- Voice upload pehle Mongo ki 380 MB hadd (gift video chunks wali, mongoHasRoom) par ruk jata tha — DB us se bada ho to SAB users ko
  "Voice messages are not available right now" aur koi voice nahi jati. Ab voice ki apni hadd 480 MB.
- Naya: GET /voice/status — browser mein kholo: mongo_connected, mongo_size_mb, voice_upload_ok.
- Railway Logs mein "dm_voice: upload blocked" likha aaye to wajah wahin likhi hoti hai.

## NAYA (3 Dec 2026 — raat 8 baje): CRASH FIX + crash ki khud-ba-khud report

### Asli crash (Infinix X6525, Android 13 ki report se)
- Error: ForegroundServiceDidNotStartInTimeException — VoiceService (room/game ki awaz ki service).
- Wajah: room / game mein aate hi app startForegroundService() chalati thi; Android 5-10 sec mein startForeground() maangta hai.
  Sasti phone par us waqt main thread busy ho, ya user aate hi room chhod de, to service waqt par foreground nahi banti
  aur Android POORI app band kar deta tha ("Close app").
- Fix (VoiceService.kt): app saamne ho to sada startService() (koi time-limit nahi), sirf background mein purana raasta.
  startForeground se pehle room chhoda to service foreground ban kar khud band hoti hai. Notification mein masla aaye to bhi
  startForeground zaroor chalta hai.

### App band hone se bachao (CrashCatcher.kt)
- Kisi button / screen mein error aaye to app band NAHI hoti: error pakda jata hai, app saaf dobara khulti hai (splash -> home).
  60 sec mein 4 baar error = asli crash (loop se bachne ke liye).
- Har error ki report khud server par (POST /crash) — users ko copy karna nahi padta. Report mein phone, version aur SCREEN ka naam.

### Backend
- crash_report.go: POST /crash, admin page /admin/crashes (ADMIN_TOKEN maangta hai): kaun sa error kitni baar, kitne users, kaun se phone.
- /voice/status mein ab "room_game_voice": voice server main server se kitni baar poochta hai aur kya jawab milta hai
  (verify_forbidden badhe = dono Railway services ka API_SECRET alag; last_verify_seconds_ago = -1 = voice server main tak pahunch hi nahi raha).

## NAYA (3 Dec 2026 — raat 9 baje): PK Battle gift pill chhota
- PK board (4 player) mein har seat ke neeche wala gift count pill chhota: icon 14 -> 10 dp, number 12 -> 9 sp,
  min chaurai 52 -> 36 dp, upar-neeche ki padding hata di. Ab neeche wali DP ke upar nahi chadhta.
- Gift Scoring aur PK Result screen ka pill pehle jaisa (badla nahi). Size badalna ho to PkBattleUi.kt > PkPillBody (compact).

## NAYA (3 Dec 2026 — raat 11 baje): Official Panel mein VIP / coins / deals, Royal waqt ke saath, Total users, DP fix

### Official Panel (/official-panel#k=... — admin ka diya hua link)
- Diamonds ke saath ab **Coins** bhi daalo / nikalo (jaldi wale buttons: 100 se 10,000 diamonds, 10K se 10M coins).
- **Game ki deals**: jo packs game ki shop mein hain (6 coins packs, 6 diamonds packs, VIP Knight / Baron) wahi panel mein — ek tap + confirm = user ki ID mein.
- **Royal 1-5, har Royal ke neeche waqt**: 12 ghante / 24 ghante / 48 ghante / 3 din / 7 din / 30 din / Hamesha. Laga hua Royal "bacha: 23 ghante 10 min" dikhata hai.
- **VIP Knight / Baron** waqt ke saath (12h se 30 din), "Hatao" bhi.
- Sab kaam admin ke Official log mein (Coins, VIP, Deal bheji bhi).

### Royal ka waqt (royal_timed.go)
- Waqt poora hote hi Royal khud hat jata hai (har 30 sec check). User ke apne kharide hue Royal points wapas aa jate hain (beech mein kharide hon to wo bhi).
- Royal 3 se neeche aaya to GIF / video DP khud hat jati hai. User online ho to app aur room mein foran.
- Admin > User Control (/admin/user) mein bhi Royal ke neeche waqt ke buttons, VIP ghanton mein (12 / 24 / 48 ghante) ya din.
- API: POST /admin/api/user/royal {"game_id","level","hours"} (hours 0 = hamesha), POST /admin/api/user/vip {"game_id","tier","hours"}.
- App: Royal screen par "⏳ Ends in 23h 10m" (royal_state mein "until").

### Admin Dashboard: Total users
- Dashboard ke upar: Total users (game mein kul accounts), Online abhi, Naye (24 ghante), Naye (12 ghante). Refresh button.
- GET /admin/api/users/count (Mongo mein sirf ginti / Firestore count query — har account padha nahi jata, 30 sec cache).

### DP "server busy" fix
- Photo ab bhi MongoDB / Firestore mein NAHI jati — DB mein sirf chhota link (~50 characters). Koi limit nahi, jitni baar chaho DP badlo.
- Masla imgbb ki rate limit thi. Ab: IMGBB_API_KEY mein kai keys (comma se), baari baari; sab fail = freeimage.host (FREEIMAGE_API_KEY ho to) phir catbox.moe (bina key). Room chat photo backup litterbox par 24 ghante.
- App: upload fail (network / server) ho to app khud 2 dafa aur koshish karti hai; DP 512px (pehle 720) — chhoti file, jaldi upload.

### DM voice (pichle zip ka backend fix yahan bhi)
- Voice clip upload ki apni hadd 480 MB (pehle gift chunks wali 380 MB par ruk jata tha). Rukne par Railway log mein "dm_voice: upload blocked" + size.

## NAYA (3 Dec 2026 — raat 11:15): DP Firebase Storage mein, purani DP delete
- FIREBASE_STORAGE_BUCKET set ho to DP (profile photo, room photo, GIF DP) Firebase Storage mein jati hai. MongoDB / Firestore mein photo KABHI nahi — account mein sirf link (~200 characters).
- DP badli ya hati (user khud, admin New Users se, Royal 3 se neeche aane par GIF DP) to PURANI photo Firebase se foran delete. Room photo badli / hati to purani room photo bhi delete. Room ki alag photo ya profile DP wahi ho to nahi mitti.
- Har upload ka naya naam, is liye phone par purani DP cache mein nahi atakti.
- Firebase fail ho to DP imgbb -> catbox par (DP kabhi nahi rukti; un ki purani photo delete nahi ho sakti).
- Room chat ki 24 ghante wali photo Firebase mein nahi (imgbb / litterbox par khud mitti hai).
- Code: firebase_storage.go (+ storage.go, media_fallback.go mediaForget -> fbForget).

## NAYA (3 Dec 2026 — raat 11:45): Admin mein har kaam alag + room photo fix
- Naya page /admin/manage: upar 7 alag button — 👥 Users, 🚫 Ban, 💎 Diamonds, 🪙 Coins, 👑 Royal, 🎖 VIP, 📷 Photo. Har button par sirf wahi kaam.
  Game ID ek baar likho, tab badlo to wahi user rehta hai. Dashboard par bhi har kaam ka alag card (seedha usi hisse par khulta hai).
- Ban tab mein banned accounts ki list + Unban.
- 📷 Photo check: har photo server (Firebase, har imgbb key, catbox, litterbox) par test photo bhej kar batata hai kaun chal raha hai, kaun nahi, aur kyun.
- Room photo fix (app): gallery ki asal photo 3MB se bari ya HEIC hoti thi to server mana kar deta tha. Ab room photo bhi DP jaisi 512px JPEG ban kar jati hai. Profile DP mein HEIC bhi.

## NAYA (4 Dec 2026 — raat 2 baje): Room ki awaz unchi (media speaker), Play payment ki wajah
- Room / game mein bolne walon ki awaz ab MEDIA speaker se, media volume par (pehle call stream par thi — kai phones par bahut dheemi).
  Volume button ab media ka (pehle "Ring" badalta tha). Headphone / bluetooth lage hon to awaz wahin. Echo-canceller + noise-suppressor mic par ab bhi.
  Kisi phone par echo aaye to purana call mode: voice_prefs "call_mode" = true (VoiceEngine.callMode).
- DM voice clip room ke dauran bhi media par (unchi).
- Shop: price par tap se Play ka payment na khule to ab saaf wajah: Play se connect nahi / pack Play Console mein nahi (product ID ke saath) /
  abhi load ho raha. Play se connection / product list fail ho to app khud 5 dafa dobara koshish karti hai.
- Local qeemat (Rs / AED ...) Google Play khud deta hai — Play Console mein products ban jayein to shop par wahi dikhti hai (code pehle se).
  Play Console product IDs: vl_c1 ... vl_c6 (coins), vl_d1 ... vl_d6 (diamonds), vl_vip_knight, vl_vip_baron.

## NAYA (4 Dec 2026 — raat 2:30): Room chat photo bhi Firebase mein
- FIREBASE_STORAGE_BUCKET set ho to room chat ki photo bhi Firebase Storage mein ("chat/<mitne-ka-waqt>-..."). Har 30 min purani (24 ghante wali) khud delete — DB mein koi record nahi.
- Firebase fail ho to pehle jaisa imgbb -> litterbox.
- App: room chat photo zyada se zyada 1280px (chhoti file, jaldi upload).

## NAYA (4 Dec 2026 — raat 2:45): Gaadi (Royal Vehicle) entry sirf ek baar, neeche wali patti nahi
- Room mein gaadi ab EK baar guzarti hai — SVG ka 6 sec chakkar dohraya nahi jata (pehle 6 sec baad gaadi thori si dobara aa kar jati thi).
  AssetSvgAnim(once = true): lambi animations repeatCount="1" fill="freeze".
- Gaadi ke neeche wali sunehri "<naam> entered the room" patti hata di. Gaadi lagi ho to default entry patti bhi nahi —
  sirf user ki lagayi hui cheez (Entry Effects se khud koi banner chuna ho to wo gaadi ke saath chalta hai).
- Royal Vehicle preview bhi room jaisa (ek baar, Replay se dobara).

## NAYA (4 Dec 2026 — raat 3:30): Ludo Skin (Dice / Token / Bubble / Theme) + Gold Chest ke tukde
- Store > Ludo Skin ab khulta hai: 4 hisse isi tarteeb se — Dice, Token, Bubble, Theme.
- Har skin ke chhote hare tukde (fragments) Events ke Gold Chest se nikalte hain (har chest mein 2, admin Settings: ev_chest_frags).
  20 tukde poore (skin_frag_need) = Unlock, skin hamesha ke liye user ka.
- Dice: game mein lagana "Coming soon" (har dice par SOON). Dice par tap = preview: dice screen par pada, us par tap = 6 aane wali animation (svga).
- Theme: abhi LOCKED (tukde bhi nahi nikalte). Settings skin_board_open = 1 se khulega.
- Kis kism ke tukde nikalein: skin_drop_kinds (default dice,token,bubble).
- Chest kholne par "Fragments found!" popup (tukda, x2, 7/20, View).
- Server: skins.go (collection skinFrags), WS skins_get / skins_unlock; events.go chest claim mein frag_id / frag_n.
- App: LudoSkinScreen.kt, net/SkinStore.kt, assets/skins/ (70 files: <id>.png, <id>_frag.png, <id>_fx.svga).

## NAYA (4 Dec 2026 — subah 4 baje): Royal ke fayde (samjhane wali line) + 3 mahine ki maintenance
- Royal screen: har fayde (icon) par tap = kya milta hai, kis Royal se, aur "Active for you" / "Locked". (server royal.go royalBenefitDesc)
- MAINTENANCE (royal_keep.go): Royal aakhri deal (shop / Play se coins, diamonds, VIP) se 90 din chalta hai; har nayi deal = phir 90 din.
  90 din koi deal nahi = crown hat jata hai (points 0, GIF DP bhi), User Control log mein "royal_expired".
  Royal screen par "Royal valid until ... (N days left)" + deal lene ki hidayat (30 din se kam = laal).
  Admin / Official ka "Hamesha" Royal = maintenance nahi. Waqt wala (12h / 24h) apne waqt par. Purane Royal ka 90 din ab se shuru.
  Settings: royal_keep_days (default 90, 0 = band).
- Fayde jo ab sach mein Royal se band / khulte hain:
  Photo Enlarge (pehle se), GIF Profile Photo R3 (pehle se), Dynamic Room Photo R4 (pehle se), Longer Bio (pehle se), Room Entry Effects (pehle se),
  NAYE: Enter the Full Room (bhare room mein bhi andar, 60 tak), Room Access Protection R5 (admin kick / ban nahi kar sakte, sirf owner),
  Voice Messaging R4 (DM voice sirf R4/R5 — Settings royal_gate_voicemsg = 0 se sab ke liye), Shining Nickname R4 (room chat mein naam sunehri chamak).
- Kisi fayde ka darwaza kholna ho (sab ke liye): Settings royal_gate_<id> = 0 (jaise royal_gate_roomprotect = 0).

## NAYA (4 Dec 2026 — subah 4:30): Apni Profile Royal ke hisaab se + 2 fayde hataye
- Royal ke fayde se HATAYE: Exclusive Gallery, Royal App Icon (list, naam, line aur icons — royal/ic_gallery.png, ic_appicon.png delete).
- Apni Profile (DP tap) naye design mein: upar hara banner + beech mein DP (frame samet), naam, ID copy, crown | flag | gender, bio;
  baayein Store (shirt) button, daayein Edit (photo / naam / country / gender / bio).
  Cards: Level | Game (Total, Win Rate, League Current / Highest) | Achievements (Royal Level, Gifts) | Social (Chat room + Enter Room).
- Royal ke hisaab se design (RoyalProfileUi.kt, sab Canvas se bana): R0 saada, R1 rose-gold, R2 silver-blue + patte, R3 purple-gold + crest,
  R4 emerald-gold + bara crest + chalti chamak + banner par roshni / taare + naam neeli chamak, R5 laal-gold + sab kuch + jhilmilate taare + naam sunehri chamak.
- Jo cheezein game mein nahi (Favorite Dice, Nameplates, Badges) — profile par nahi.

## NAYA (4 Dec 2026 — subah 4:45): Maintenance ab har Royal ke liye points (diamonds) kharidne se
- Har Royal ko 90 din chalane ke liye utne din mein kam se kam itne Royal points KHARIDNE: R1 2,250 (~25,700 diamonds), R2 6,300 (~72,000),
  R3 45,000, R4 90,000, R5 150,000 (default = level ki hadd ka 30%; Settings royal_keep_pts_1 .. royal_keep_pts_5). Chhoti ek deal se kuch nahi.
- 90 din poore: points poore = agle 90 din (ginti 0 se); nahi = crown hat jata hai. Upar ka Royal milte hi naya chakkar.
- App Royal screen: "Keep Royal 2: 41 days left" + patti (1,200 / 6,300 points) + "aur ~58,000 diamonds kharido".

## NAYA (4 Dec 2026 — subah 5 baje): Profile design zyada asli (dhaat jaisa) + shirt menu + Profile Card banner
- Card borders ab do-tehi dhaat (gehra -> roshan -> gehra), andar roshni ki lakeer, card ke neeche saaya; gem tarashe hue (facets + sitara chamak + sunehri bezel);
  R2+ kono par sunehri bel (filigree), R3+ teen-tehi crest; patti (ribbon) par chamak + R3+ sunehri kinari.
- Upar ka banner: user ka laga hua Profile Card (chalta hua) — warna hara pattern. Ek waqt mein ek hi card (server pehle se).
- Close: game ka apna pf_close icon. Shirt button = menu: Profile Card / Avatar Frame / Ludo Skin. Pencil = wahi purani photo + frame wali screen.
- Jhanda aur gender par tap = badlo; naam / bio par tap = badlo.

## NAYA (4 Dec 2026 — subah 5:15): Doosre user ki profile bhi wahi Royal design
- Kisi ki profile kholo (room / list mein DP tap): upar us ka Profile Card banner (chalta hua), DP + frame (tap = badi photo, Photo Enlarge),
  naam us ke Royal ke hisaab se chamakta (R4 neela, R5 sunehra), ID copy, Royal / VIP / Official badge, level, jhanda, gender, bio;
  baayein "..." (Delete dost / Report), upar daayein game ka close icon.
- Cards us ke Royal level ke design mein (sab ko wahi animation): Game (Total, Win Rate, League), Achievements (Royal Level, Gifts),
  Social (us ka Chat room + Enter Room). Neeche Message / Add Friend.
- Server user_profile ab "card" (laga hua Profile Card) aur "room" (us ka apna room) bhi bhejta hai.
- Favorite Dice / Badges / Nameplates / Supported Room nahi (game mein nahi).

## NAYA (4 Dec 2026 — subah 5:20): Profile par game wala chalta hua (SVGA) Royal crown
- Apni aur doosre ki profile par Royal crown ab wahi SVGA (svga/r1..r5 / admin panel ka crown) jo room / chat mein chalta hai (RoyalCrownLive), PNG nahi.

## NAYA (4 Dec 2026): Royal SVGA alag folder + foran dikhna
- Royal / VIP ki SVGA ab app/src/main/assets/svga_royal/ (r1..r5, royalN_congrats, royal_entry_r3..5, vip_knight_tag, vip_baron_tag).
  Game ki baaki SVGA app/src/main/assets/svga/ mein hi.
- RoyalCrownLive: admin ne apna crown na chuna ho to seedha app ka crown (download nahi). App khulte hi crown 1..5 + VIP tags pehle se decode (RoyalSvgaPreload).
## NAYA (4 Dec 2026 — subah 5 baje): Royal fayde — "Soon" nishan + Home SVGA foran
- Royal screen par har level ke fayde wahi jo us level ke hain (server royalHas — ek level ko doosre ka fayda nahi milta).
- Jo fayde abhi game mein bane hi nahi (Display on Top, Priority Ranking, Customer Service, Recharge Ticket, Pin Friends, Mic Wave,
  Gift Slide, Send Photos, Gift Broadcast, Announcement Image, More Name Changes, Birthday Gift, Reward Tower) par "Soon" — halka icon,
  tap par "Coming soon". Server royal_state mein har fayde ke saath "ready". Settings royal_ready_<id> = 1 / 0 se khol / band.
- Photo Enlarge ki line theek: "Tap anyone's profile photo to see it bigger" (Royal wala doosron ki DP bari dekh sakta hai).
- App: Home ke 6 SVGA (5 mode card + chand-taare) app khulte hi pehle se tayyar (SvgaMem) — Home khulte hi foran chalte hain.

## NAYA (4 Dec 2026 — subah 5 baje): Neeche ke bataan (Events / Battle / Chat / Social)
- Icon bare: 46dp -> 58dp (dabba 78x57 -> 90x68). Home aur Chat / Social dono par.
- Tap ka asar (navTapFx): dabate hi andar dabta hai, chhorte hi uchhal kar wapas, peeche sunehri roshni ka chhalla. Click awaaz foran, screen 120ms baad.
- Home par bataan ke peeche ki kaali patti hata di; naam par halka saya (har background par parha jaye).

## NAYA (4 Dec 2026 — subah 5:15): Nakli icon hata kar game ke apne icon
- Naya GameIcons.kt: GameCloseIcon (pf_close), GameGemIcon (pf_diamond), GameCoinIcon (coin-v), IconText (likhai ka 💎 -> game ka heera).
- 29 jagah "✕" akshar ki jagah game ka close icon (Gifts sheet, Royal Level, Room Themes, Room Users, Share, Lock, Music, PK, Trophy,
  Events, Login, Shop, Report, Team / Mode screens waghera).
- Gifts sheet: banaya hua (Canvas) heera hata kar game ka heera; "Everyone" ka 👥 -> game ka group SVGA.
- 💎 emoji -> game ka heera: Room club fee / Join Club / upgrade dialog, Room Themes, Soon shop, Trophy list.
- 👑 -> game ka Royal crown (Shop tab, PK winner); 🏆 -> room trophy; 🎁 -> game ka gift; music volume 🔈🔊 -> game ka speaker.
- Default heera (admin ne gemPill na lagaya ho): assets/img/diamond_game.png (pehle img/diamond.png jo project mein thi hi nahi).

## NAYA (4 Dec 2026 — subah 5:30): Ludo Skin screen naya design (shelf wala)
- Upar: heere (game ka heera + ginti + "+" = Diamond shop), "?" (skin kaise milti hai), game ka close.
- Bari tab patti: Dice / Token / Bubble / Theme — har tab par game ki classic tasveer; chuna hua roshan hara.
- Chhanti: All / Owned / Collecting (jin ke tukde jama ho rahe). Beech mein teer wali patti par section ka naam.
- Har qatar 4 card (Theme 3) hari shelf par: upar naam ki neeli patti, roshan neela dabba, neeche tukdon ki patti; khuli hui par "Owned".
- Tap = popup: neeli ribbon par naam, kirnon wala roshan dabba, bari skin, kone mein ▶ — dabao to 6 aane wali animation (dice);
  dono taraf game ke teer (agla / pichhla), neeche haal (tukde 7 / 20) aur peela button (Unlock / Locked / In use).

## NAYA (4 Dec 2026 — subah 5:35): Profile — naam saaf, jhanda, level shield
- Royal 4/5 ka naam (RoyalNameText): gehri kinari + thos rang (R5 sunehra, R4 chandi-neela) + guzarti safed chamak; R5 par 2 jhilmilate taare.
  Pehle sirf naranji roshni thi jis se naam nazar nahi aata tha. Royal 0-3 saada.
- Jhanda: peeche ka hara dabba hata diya, jhanda bara (apni + doosre ki profile).
- Level: banayi hui shield ki jagah game ki apni level tasveer (1-9, 10-19 ... 90+) — LevelBadge, room user card wali.

## NAYA (4 Dec 2026 — subah 5:40): Keyboard khulne par likhne wali patti keyboard ke upar
- Room, DM chat aur Ludo game: ADJUST_NOTHING -> ADJUST_RESIZE (kai phones par keyboard ki unchai app tak nahi aati thi,
  patti keyboard ke peeche chhup jati thi). Manifest: android:windowSoftInputMode="adjustResize" (purane Android ke liye).

## NAYA (4 Dec 2026 — subah 5:45): DP upload ruki nahi rehti
- uploadAvatar: photo 60s (video 120s) intezar; timeout par 3 dafa dobara nahi (pehle minton tak loading); saaf paigham.
- Server (storage.go) ab 50 second mein jawab deta hai aur kharab photo server chhor deta hai.

## NAYA (4 Dec 2026 — subah 5:50): Profile + Ludo Skin
- Apni profile: shirt wala button hata diya (sirf pencil).
- Profile (apni + doosre ki) par "Gifts" tap -> Gift Wall: saare mile hue gifts (tasveer, naam, x ginti), sab se zyada wala pehle, kul ginti.
- Ludo Skin cards: card ke neeche "0/20" hata diya (shelf mein kat raha tha) — band skin par sirf game ka taala; tukde popup mein.
  Card zyada asli: chamakdar kinari (khuli hui = sunehri), naam ki patti par chamak, saaya, skin ke neeche zameen ka saaya.
  Shelf asli takhta jaisa: upar ki satah + saamne ka hissa + saaya; card us par rakhe hue.

## NAYA (4 Dec 2026 — subah 6 baje): Level Reward + inaam khulne ki animation
- Level Reward: banayi hui shield ki jagah game ki apni level tasveerein (1-9, 10-19 ... 90+) — upar "My Level" aur har level ki qatar.
- Taala, Game XP (game ka dice), Gift XP (game ka gift) — emoji hata kar game ke icon.
- Inaam ka popup (Events ke dabbe, Level reward, Shop, VIP) naya: dabba upar se gir kar hilta hai, safed chamak, peeche ghoomti sunehri kirnein,
  bahar udte chamakte taare, dhadakta sunehra gola, coins / heere 0 se gin kar barhte hain, "Tap anywhere to collect".
  Level reward par game ki level shield, VIP par game ka Knight / Baron badge.

## NAYA (4 Dec 2026 — subah 6:10): Store ki andar wali screens naye design mein (Ludo Skin jaisa)
- Naya StoreUi.kt: ek jaisa design — hara roshan background, upar heere (+) aur game ka close, teer wali patti par naam,
  har cheez chamakdar card mein shelf par (naam ki patti, roshan dabba, neeche "Tap to preview" + button), "In use" sunehri kinari.
- Profile Cards, Entry Effects, Royal Vehicle — purani saadi list hata kar yahi design. Entry Effects: band par game ka taala (emoji nahi).
- Preview: neeli ribbon par naam, peeche ghoomti roshni, hara Replay button aur game ka close icon.
- Aap ke apne icons / tasveerein jahan lage hain un ko nahi chheda.

## NAYA (4 Dec 2026 — subah 6:20): Shop (Golds / Diamonds) zyada asli
- Pack cards: chamakdar kinari + saaya, upar chamak, amount ki chamakdar patti, pack ki tasveer dheere tairti hai aur peeche roshni dhadakti hai,
  price ka 3D hara button (neeche gehra kinara) jis par chamak guzarti hai.
- Cards asli shelf par rakhe hue (Ludo Skin wali shelf). Admin ki shelf / card / button images (shpShelf, shpCardBg, shpPriceBtn) pehle jaisi chalti hain.
- "HOT" par emoji ki jagah game ka apna chalta hua hot.svga. Tabs par kinari. Royal card par sunehri kinari + guzarti chamak.
- VIP (Subscriptions) aur admin ke sab icons / tasveerein nahi chheri.
- Fix: StoreUi.kt mein animateFloat import.

## NAYA (4 Dec 2026 — subah 8 baje): Profile saaf + asli roshni + dabba khulne ki asli animation
- Apni profile: shirt wala button aur us ka menu (Profile Card / Frame / Ludo Skin) code se bhi poori tarah hata diya. Pencil wahi.
- Royal 4/5 ka naam: ab ek chamakdar "nameplate" par (R5 gehri laal patti + sunehri kinari, R4 gehri neeli + chandi kinari).
  Akshar dhaat jaise (upar roshan -> neeche gehra sunehra), moti gehri kinari, chhota saaya, chamak guzarti hai. Halke hare par bhi saaf.
- "Royal 5", Total, Win Rate ki peeli ginti: gehri bhoori kinari + sunehra gradient (pehle chamak mein gum thi).
- Bio: halki safed patti par gehra hara, bara aur saaf; apni profile par pencil ka nishan ("Tap to write your bio").
- Level: game ki apni level tasveer (LevelBadge) thori bari + chamakdar XP patti (sheesha + chalti chamak, ginti safed).
- Gifts ki line par teer (>) — tap = saare gifts ki list (Gift Wall), apni aur doosre ki profile dono.
- Upar ka gehra banner: har Royal par asli roshni (StageFx.kt) — narm kirnein, uthte jugnu / bokeh, guzarti chamak, kinaron par gehrai.
- Royal Level screen: crown ke peeche ghoomti kirnein, dhadakti roshni, chabutre ki chamak, uthte zarre; crown halka tairta hai;
  "ROYAL N" sunehri dhaat + kinari; «» ki jagah game ke apne teer (img/vip/arrow_l / arrow_r).
- VIP (Knight / Baron) stage: badge ke peeche wahi asli roshni (Knight hari, Baron sunehri), badge dheere tairta hai. Admin ki images nahi chheri.
- Level Reward > My Level card: level tasveer ke peeche sunehri kirnein + zarre, tasveer tairti hai, sunehri kinari.
- Daily Tasks ka dabba (ChestOpenFx.kt): dabba BAND aata hai -> 3 baar hilta hai (darzon se roshni) -> dhakkan qabze par ghoom kar
  jhatke se khulta hai -> andar se roshni ka sutoon -> coins / heere fawware ki tarah ud kar girte hain -> phir inaam ki ginti.
  Game ki apni chest tasveer hi istemal (upar ka hissa dhakkan, neeche dabba).
- Aap ke icons / PNG / SVGA kahin delete nahi kiye.

## NAYA (4 Dec 2026 — subah 8:30): Mic seat ka naam, YouTube audio language, frames ka size
- Mic seat ka naam (PartyScreens.kt > MicSeat): naam hamesha beech mein aur saaf. Naam ke shuru / aakhir ki khali jagah aur chhupe
  akshar (zero-width, direction badalne wale bidi controls) hata diye jo naam ko ek taraf dhakel kar chhupa dete the; naam ki jagah
  thodi chaudi (seat nahi hilti), lamba naam aakhir mein "..."; crown / VIP ab naam ke upar nahi chadhta (offset 8 -> 4dp); halka saaya.
- YouTube audio language (Hindi dubbed waghera): IFrame API audio tracks deti hi nahi thi, is liye AUDIO list khali aati thi.
  Ab YouTube ke frame ke andar chalne wali script (YouTubePlayerWebView.kt > H264_ONLY_JS) asal player se audio languages
  padhti / badalti hai aur postMessage se app ko batati hai. AUDIO dabao -> jo languages YouTube us video ke liye deta hai (jaise
  Hindi, English original). Chuni hui language agli video mein bhi (agar ho) khud lag jati hai. Sirf apni screen par.
- Frames (FrameCatalog.kt > FrameDef.fit): frame ab DP se sirf thoda bada (zyada se zyada ~1.39x). Pehle bari sajawat wale frame
  DP se do guna ho kar bahar nikalte the. Frame ka andar wala kinara DP ke kinare ko thora dhakta hai (gap nahi). Basic Info (DP badlo),
  profile, user card, game sab jagah.

## NAYA (4 Dec 2026 — subah 8:45): Mic par VIP nahi + dabba khulne ki poori asli screen
- Mic seat: VIP tag ab mic par NAHI dikhta (beech mein aa jata tha). Royal crown pehle jaisa (wahi jagah, offset 8dp).
- Dabba khulne ki POORI screen (ChestRewardScene.kt) — Gold Chest, Daily Tasks ke dabbe, Day 7 chest:
  andhera kamra + upar se spotlight -> dabba gir kar zameen par takrata hai (dhool) -> 3 baar hilta hai, darzon se roshni ->
  KHULTA hai: poori screen safed chamak, zameen hilti hai (screen shake), roshni ki lehar (shockwave), andar se roshni ka sutoon,
  coins / heere ka fawwara -> peeche poora stage roshan (ghoomti sunehri kirnein, dhadakti roshni, uthte zarre) -> upar se coins /
  heeron ki baarish -> neeche se inaam ka card uchhal kar (har inaam ka dabba, 0 se ginti, card par chamak) -> "Tap anywhere to collect".
  Ye popup ab 7 sec rehta hai (pehle 2.4 sec mein band ho jata tha), tap se pehle bhi band.
- Gold Chest ab aam "You got" ki jagah isi screen par khulta hai (game ki apni chest tasveer).
- Daily Tasks ki list ke dabbe "zinda": tayyar (Claim) = peeche dhadakti sunehri roshni + har thodi der hilta + jhilmilate taare,
  dabbe par tap se bhi khulta hai; khul chuka = madham + ✔; baaki halka saans leta hai.
- Events par Gold Chest tayyar ho to "Collect" button dhadakta hai.

## NAYA (4 Dec 2026 — subah 9 baje): Level Reward asli feel + game ki level shields
- Level Reward sheet mein naya "LEVEL BADGES" card (LevelRewardUi.kt > LevelTierStrip): game ki apni level tasveerein
  (icon_level_1_9 ... icon_level_91_95) ki seedhi — 1-9, 10-19, 20-29, 30-39, 40-49, 50-59, 60-69, 70-89, 90+.
  Jo mil chuki roshan, apni wali bari + dhadakti sunehri roshni + "YOU", aage wali madham + game ka taala. Khulte hi apni shield par scroll.
- Level ki qatar: Collect wali qatar ki sunehri kinari dhadakti hai. (Qatar mein pehle se game ki level shield.)
- Level Collect par naya "LEVEL UP!" screen (LevelRewardPopup): stage roshan, game ki level shield 3D ghoom kar aati hai aur tairti hai,
  safed chamak, roshni ki lehar, ghoomti sunehri kirnein, coins / heeron ki baarish, neeche inaam ka card (0 se ginti). 7 sec / tap.

## NAYA (4 Dec 2026 — subah 9:15): Room Settings naya (asli) design
- RoomPanelScreens.kt > RoomSettingsOverlay: peeche halki roshni + uthte chamakte zarre (StageFx), header par sheesha + sunehri lakeer.
- Hisse alag sar-naamon ke saath: ROOM INFO | PERMISSIONS | MANAGEMENT | MEMBERS.
- Room card: peeche room ki apni photo (halki), DP par sunehri kinari + saaya, saaf teer.
- Har row ke shuru mein game ka apna icon (gol roshan tile par): Mic Permission = mic, Messaging = message, Keyword = @,
  Admin = set-role, Fee = heera, Auto remove = jhaadu, Remove = remove, Blocked = ban, Records = rank.
- Cards: halka gradient, saaya, patli kinari, upar sheeshe ki chamak. Row dabane par halki andar dabti hai.
- Value (jaise "Everyone") hari goli (pill) mein; "▶" ki jagah saaf teer. Auto Remove ka naya switch (phisalta gola).
- Admin / Remove / Blocked / Records / Keyword pages ke card bhi naye. Admin panel ke icons / naam / rang (rmSet*, st_*) pehle jaise chalte hain.

## NAYA (4 Dec 2026 — subah 9:30): Profile Card neeche tak + Magic Card mic jitna
- Room user card (RoomUserCard.kt): Profile Card ka banner ab DP + frame ke NEECHE tak aata hai (pehle panel ke kinare par —
  DP ke beech mein — khatam ho jata tha). Card ka neeche ka kinara = frame ke neeche (UcDpBox / 2 + 8dp), aakhri hissa halka
  ho kar panel mein mil jata hai. DP aur frame card ke upar.
- Mic seat Magic Card (PartyScreens.kt > MicSeat): card ka poora size = mic seat jitna (52dp) — na mic se bada, na chhota.
  Pehle card 92dp tak ban jata tha (baaki mics se bada). DP card ke andar wale gol hisse mein. Admin Settings "magic_card_size" (40..80).

## NAYA (4 Dec 2026 — subah 9:45): Chat tab (rooms ki list) — asli feel, design wahi
- PartyScreens.kt > PartyLobbyScreen: peeche bahut halke uthte roshni ke zarre + kinaron par halka andhera (gehrai).
  Explore / Hot / My par halka saaya; Recently / Joined ... ki pill andar se gehri, chuni hui tab par sheesha.
- Room card (RoomTile): gehra saaya, chamakdar safed kinari, photo par upar halki roshni / neeche halka andhera, members chip sheeshe jaisi;
  room mein log hon to chip mein chalti "LIVE" awaz ki pattiyan; dabane par card halka andar dabta hai. Rang, jagah, OFFICIAL ribbon, "My room" card,
  garland, admin ki images — sab pehle jaise.

## NAYA (4 Dec 2026 — subah 10 baje): Store asli design, Settings naya, loading bina dabbe ke
- Store (Ludo Skin: Dice / Token / Bubble / Theme + Entry Effects / Profile Card / Royal Vehicle) — cartoon jaisa chamakdar neela
  hata kar asli "display case" andaaz: gehra emerald background + halke uthte zarre, tabs aur filter sheeshe jaise (chuni hui tab hari
  chamak + sunehri kinari, filter sunehri goli), section ka naam saaf safed + dono taraf sunehri lakeer (teer wali patti hata di),
  shelf ab patla sheeshe ka takhta, card gehra sheesha + upar se spotlight + skin ke neeche chamakti zameen, naam neeche saaf,
  khuli / lagi hui cheez par sunehri kinari, dabane par card halka andar. (LudoSkinScreen.kt, StoreUi.kt)
- Settings (Home > settings): naya panel — upar "Settings" + game ka close; AUDIO card (Sound / Music, game ke icons, asli switch);
  ACCOUNT card (ID, login method, device); neeche laal 3D "Log out" (dabane par andar dabta hai) + "Log out?" pakka karne ka sawal.
- Loading: "Joining room..." / "Logging in..." waghera mein ab koi kaala dabba nahi — halka parda + Reels jaisa ghoomta rangeen chhalla
  + chhoti likhai. Room mein aate waqt ka "Loading" popup bhi bina dabbe ke (admin ka rmLoadBox ab nahi lagta; spinner / likhai admin se).

## NAYA (4 Dec 2026 — subah 10:15): Events / Chat / Social par neeche kaali patti nahi
- LobbyBottomNav (PartyScreens.kt): 4 bataan (Events / Battle / Chat / Social) ke peeche ki kaali patti (35% kala) hata di —
  Home jaisa, screen ka apna hara rang neeche tak. Admin Colors > "nav_bar" ya "socNavBarBg" image lagi ho to wohi lagti hai.

## NAYA (4 Dec 2026 — subah 10:30): League screen asli + crop wale icons saaf + Basic Info (DP / frame) naya
- Crop kiye hue icons ka dabba (background) saaf (res/drawable-nodpi, wahi naam): lg_help, lg_close, lg_star, lg_gem — ab peeche
  transparent. Top 3 ke medal (lg_medal1..3 / lg_m1..3, jin ke peeche dabba tha) ki jagah game ke saaf medal gs_medal_1..3 + upar number.
  Divisions mein heera = game ka heera (GameGemIcon).
- League screen (LeagueScreen.kt): gehra hara background + halki roshni; har qatar sheeshe jaisa card (saaya), top 1/2/3 par
  sona / chandi / kaansa ki halki chamak + kinari; baaki rank gol badge mein; naam safed, coins sunehre; meri qatar sunehri + sheesha + saaya.
  Divisions popup ke plates gehra sheesha (Legend jamni + sunehri kinari).
- Basic Info (DP badlo / frame chuno) — BasicInfoDialog.kt: gehra emerald sheesha panel + sunehri kinari, game ka close icon,
  DP ke peeche roshni ka gola, "Upload" ab sunehra 3D button (crop wali tasveer bi_btn_upload ki jagah), Use / Buy sunehre 3D button,
  Active hara; tabs sheeshe ke segmented (chuni hui hari chamak); photos par saaya + chuni hui par sunehri kinari + tick;
  frame categories sunehri goli; frame tiles gehra sheesha + spotlight, chuna hua sunehri kinari.

## NAYA (4 Dec 2026 — subah 10:45): Music chalane wale ki mic par icon nahi, sirf DP se music-notes
- Mic seat (PartyScreens.kt > MusicNotes): mic ke upar wala gol music badge / icon hata diya. Jis ne music chalaya us ki DP se
  sirf rang-birange music-notes uthte rehte hain.
- Music band (stop) karte hi notes band. NAYA: music PAUSE karne par bhi band (RoomMusicPlayer.togglePause ab server ko
  party_music false / true bhejta hai — sab ko foran), dobara chalao to phir shuru. Apni seat par bhi pause par foran band.

## FIX (4 Dec 2026 — subah 9:15): Build error (compileDebugKotlin)
- ProfilePageUi.kt + RoyalLevelScreen.kt: "Unresolved reference: animateFloat" -> import androidx.compose.animation.core.animateFloat.
- StageFx.kt: "Unresolved reference: dp" -> import androidx.compose.ui.unit.dp.

## NAYA (4 Dec 2026 — subah 9:30): Royal 4/5 naam ke peeche ki laal / neeli patti hata di
- RoyalProfileUi.kt > RoyalNameText: nameplate (laal / neeli gol patti) hata di. Naam ki chamak wahi: sunehra (R5) / chandi-neela (R4)
  dhaat jaisa rang, gehri moti kinari (halke hare par bhi saaf), saaya, guzarti chamak aur do jhilmilate taare.

## NAYA (4 Dec 2026 — subah 9:35): Profile Card par hamari roshni nahi
- ProfilePageUi.kt (apni + doosre ki profile): Profile Card laga ho to upar banner par hamari StageFx kirnein / zarre (RoyalBannerFx)
  nahi — sirf card ki apni animation / roshni. Card na ho (hara pattern) to pehle jaisi halki roshni.

## Network capture ki rok + native signed token (server: app_token.go)
- `app/src/main/cpp/appguard.c`: har server connection (/ws) aur upload (/avatar, /voice) par signed token — HMAC-SHA256, secret .so mein chhupa, APK signature C ke andar PackageManager se. Badli hui APK ka token khud ghalat. Har token ek dafa, 5 minute.
- Native jaanch: root (su / Magisk) aur hook tools (Frida / Xposed / LSPosed / Substrate).
- Kotlin: VPN, proxy, user CA certificate ki jaanch — flags token mein signed (badle nahi ja sakte). Server setting se band.
- Sab OkHttp clients `Proxy.NO_PROXY`: phone par proxy (Charles / Fiddler) laga ho to bhi traffic us se nahi guzarti.
- `res/xml/network_security_config.xml`: sirf system certificates — HttpCanary jaise tool ka user certificate nahi mana jata.
- Server ne roka to poori screen: "Secure Connection Blocked — Turn off VPN / capture apps" + Retry.
- Secret badalna ho: `python3 scripts/appguard_gen.py --secret new` (Railway APP_TOKEN_SECRET bhi wahi).

## Profile card, room share, mention, chat DP, Royal Gallery
- Naya Profile Card "Lion vs Tiger Royale" (assets/profilecard/lionroyal.svg + .webp) — Store > Profile Cards. Laga ho to profile ke upar aur room user card ke peeche chalta hai.
- Room share (Share to friends): pehle online + jin se baat hui, phir online, phir jin se baat hui, phir baaki. Hara nuqta + "Online".
- "entered the room" patti par tap = us ka @naam chat box mein + keyboard.
- Room chat mein kisi ki DP par tap = us ka user card (Profile / Message / Gift / @).
- RoyalGallery.kt: profile ke Achievements mein Royal Level ke neeche Gallery (Royal 2 = 2 ... Royal 5 = 5 photos). Ghoomti sunehri kinari, guzarti roshni, chamakte sitaare. "+" = phone se photo, tap = poori photo, lamba dabao = hatao. Doosre ki profile par bhi dikhti hai.
- lionroyal.svg: neeche ki gehri navy patti hata di, tasveer card mein poori bhar kar aati hai.
- Room user card pehle jaisa (card DP ke neeche thora sa, baaki cards jaisa). lionroyal.svg ki neeche ki kaali patti hata di + kone roshan — card mein koi kaali jagah nahi.
- Lion vs Tiger card sirf Royal 5 (15,000 diamonds): Royal 5 se kam par button "👑 Royal 5 only" (SoonShopUi.kt, SoonStore.kt).
- Naye account ki default DP (/defdp/dp_N.webp, N 1..12) app apni copy (assets/avatars/defaultPhoto_N.webp) se dikhati hai — BundledAssets.kt.

## Room Timer
- Timer ke jaldi buttons: seconds (10s, 20s, 30s, 45s, 60s) aur minutes (5m, 10m, 15m, 20m, 30m). Koi bhi aur waqt khud likho (jaise 0 : 34 = 34 seconds).
- Waqt khatam: patti wahin khadi, LAAL aur dhadakti, "Time up! Tap to restart". Owner / admin patti par tap kare = jitna waqt set tha (jaise 30 sec) wahin se dobara shuru. Tap tak ruki rehti hai. (▶ aur ✕ bhi pehle jaise.)
- Patti ko ungli se upar / neeche / left / right kheench sakte hain (pehle jaisa).
- Clock screen par khatam timer ka button "Restart".

## Edit Profile (pencil)
- Profile ka pencil ab POORI screen "Edit Profile" kholta hai: upar DP + naam + crown ka live preview, "Basic Info" card (Name, Bio, Gender, Country) aur "Royal Badge" card — profile jaise sunehre cards. Photo / frame ke liye DP par tap (pehle jaisa).
- "Royal Badge": game ke ASLI chalte crowns (svga_royal) — Hide (be-rang crown + laal lakeer) / Royal 1 ... apna asli Royal. Fayde wahi rehte hain, sirf doosron ko dikhne wala badge badalta hai.

## Gift panel + Activity + YouTube Deputy Owner + mute music + DM toast (2026-12-10)
- App StickerUi.kt / DmPickers.kt: gift panel naya (gehra jamni, sunehri chuni hui cell, ✓ wala recipient, sunehra Send). Pichla chuna banda + gift + tab yaad — dobara kholo to wahi selected. Bhejne ke baad panel band nahi hota (dobara Send = wahi banda).
- App PartyScreens.kt: Royal "shining name" wale ka naam mic seat par bhi chamakta hai (SeatShiningName).
- NAYA Room Activity: server room_activity.go (m_room_act, 1h-3 din), hub.go room_act_set/del/get, party.go room mein aate hi bhejta hai, main.go /avatar?kind=activity. App RoomActivity.kt: Fun Center > Activity (photo + title + baat), room mein aane wale ko neeche ~8 sec photo card, tap = poori activity.
- NAYA Deputy Owner: server party_deputy.go + party.go (deputies Firestore/Mongo mein, party_admin deputy_add/deputy_remove sirf owner/Official, can_yt flag). youtube.go: YouTube sirf Owner + Deputy Owner + Official (aam admin NAHI).
- App: RoomUserCard.kt "Make Deputy Owner" / "Make Admin", RoomPanelScreens.kt Admins list mein "Deputy" button, BackendClient.kt can_yt / deputy.
- App YouTubeRoomPanel.kt: naya saaf design (Now playing card, progress, bade buttons, owner ke liye "Stop for everyone", na chala sakne walon ko saaf samjhana, 1-2-3 hint).
- App VoiceEngine.kt: mic MUTE ho to gaana room tak NAHI jata (sirf apne phone par). Mute par music player mein peela note. Server party.go: mute par seat ka music nishan bhi nahi.
- App FriendsStore.kt: DM aane par neeche kaala toast ("Naam: message") band — sirf unread ginti.

## Room Settings naya look (2026-12-10)
- RoomPanelScreens.kt: screenshot jaisa — section titles aur icons hataye, bayen DP + pencil | khadi dash lakeer | naam / announcement, hare bhare teer, value hare text mein, bade rows, cards ke beech zyada jagah.

## Ludo: arrow par step-by-step, token aur dice tez (2026-12-10)
- BUG FIX (asal wajah "seedha jump"): server ludo.go mein move ka from/to 0 hone par JSON mein nahi jata tha (omitempty). App use -1 (yard) samajh kar chaal skip kar deti thi, token seedha aakhri jagah par aa jata tha. Ab server hamesha from/to bhejta hai, aur app (BackendClient.kt) bhi khali from/to ko 0 maanti hai.
- App LudoGameState.kt: arrow par token 1-2-3-4 khana-ba-khana TAIL tak jata hai, wahan ~0.26 sec rukta hai, phir chhota hoke gayab aur arrow ke aage nikalta hai (panel t_arrow_tail_pause_ms).
- App GameTuning.kt: token har khana 260ms -> 185ms (tez, phir bhi step-by-step). Dice ghoomna 620ms -> 420ms (panel se max 800).
- App: apni bari mein dice TAP karte hi ghoomne lagta hai (server ke jawab ka intezar nahi), kul waqt barabar.
- Server ludo.go: turn khatam hone ke baad agle player ko dice 2.5 sec -> 1.4 sec (panel key turn_pass_delay_ms, 800-3000).
- admin.html: dice roll ms default 420, max 800.

## Fire Eagle poori screen + Profile card neeche (2026-12-10)
- assets/vehicle/fire_eagle.svg: naya khada (1000x2000) — baaz poori chaurai mein, par / zoom kahin nahi katte; mask wale chaukor dabbe hata diye (Android par kharab dikhte the). Generator /eagle/gen5.py.
- RoyalVehiclesScreen.kt: tall entry poori screen par (room + preview), tap sirf beech mein.
- RoomUserCard.kt: Profile card 2:1 -> 2.4:1 (3:1 bahut crop tha) — panel ke upar kam jagah leta hai.

## Red Supercar (Royal 3+) + entry par tap = naam + keyboard (2026-12-10)
- assets/vehicle/red_supercar.svg (+ .webp list ki tasveer): user ki di hui gaadi, Android ke liye halki (1.9MB -> 430KB, mask wali chamak hatai).
- RoyalVehiclesScreen.kt: "Red Supercar" (Royal 3+). Saari SVG gaadiyan / baaz ab alag parde mein (PassThroughSvgOverlay) jo tap nahi pakadta — entry ke dauraan room ke button, entry patti waghera chalte hain. Gaadi par tap = @naam.
- EntryEffectsScreen.kt svgPlayOnce: sirf sab se lamba chakkar ek baar; chhote chakkar (girti pattiyan) chalte rahte hain.
- PartyScreens.kt: entry patti / gaadi par tap = @naam chat box mein aur keyboard KHUD khulta hai.
- Server soon_items.go: veh_red_supercar (10000, MinRoyal 3). admin.html: coming-soon list mein.

## Room Activity chat ke andar (2026-12-10)
- PartyScreens.kt + RoomActivity.kt: activity ab neeche popup nahi, CHAT ke andar card (photo + title + baat) — naye message aate hi baaqi chat ke saath upar khisakti hai. Tap = poori activity. Activity hatao to chat se bhi hat jati hai.

## Mic emoji ek jaise size (2026-12-10)
- EmojiUi.kt: har emoji GIF ka asal size naap kar zarb (EMOJI_SEAT_SCALE) — mic par sab emoji barabar (pehle kuch bade kuch chhote).

## Deputy Owner room type se + room naam chalta hua (2026-12-10)
- Server party_tier.go / party_deputy.go: Deputy Owner — Standard, Superior, Deluxe = 0 (nahi laga sakte), Premier (40,000) = 1, Suite = 3, Villa = 3.
- App PartyScreens.kt: room ka lamba naam upar patti par chalta hai (marquee) taake poora padha jaye.

## Crash fix + halki animation + Eagle HD (2026-12-10)
- NAYA ui/common/SafeWebView.kt: WebView ka renderer gire (memory kam) to POORI APP band hoti thi — ab sirf wo animation hat-ti hai (onRenderProcessGone). Laga: EntryEffectsScreen (SVG/banner/profile card), RoyalVehiclesScreen (gaadi/baaz), ConfigScreens, YouTube browse.
- assets/vehicle/fire_eagle.svg v6: mix-blend-mode hata (phone par bhaari), aag kam layers, par POORI resolution (Full HD), zoom 1.65 (dhundla nahi).
- assets/vehicle/red_supercar.svg: chalti blur, glow filter, blend-mode hata (halki).

## Eagle v7 (pyari animation) + Red Supercar Royal 3-5 likha (2026-12-10)
- fire_eagle.svg v7: aaram se jhoolta (bank), dheere bade par (1 sec), halka tairna, peeche sunehra gol halo dhadakta, aas paas chamakte sitare.
- RoyalVehiclesScreen.kt: Red Supercar par "Royal 3, 4 & 5" likha.

## Entry kat-ti nahi (qataar) (2026-12-10)
- PartyScreens.kt: "entered the room" patti aur gaadi / baaz ab QATAAR mein — chalti entry poori hoti hai, phir agli (pehle naya banda aate hi purani beech mein kat jati thi). Zyada log ek saath: patti 3 sec.
- RoyalVehiclesScreen.kt: gaadi / baaz screen par poora waqt + load ki der (7.8 sec, laal gaadi 8.8 sec) — aakhir nahi kat-ta.

## Deputy Owner ka naam dikhe (2026-12-10)
- RoomUserCard.kt: deputy ke card par "Deputy Owner" chip (neela) + neela icon — "Admin" nahi.
- RoomUsersList.kt: users list mein "Deputy Owner".
- RoomPanelScreens.kt: members list mein neela icon + "Deputy Owner" chip.
- res/drawable-nodpi/uc_chip_deputy.png, uc_role_deputy.png (naye).

## Room ki upar DP patti ki tarteeb (2026-12-10)
- Server party.go: Owner sab se pehle -> Royal wale (Royal 5 > 4 > ... > 1) -> Deputy Owner -> Admin -> baaqi (jo pehle aaya) -> bots.
- App RoomUsersList.kt: upar ki patti ab server ki tarteeb mein (pehle apni ID sab se aage aati thi).

## Likhte waqt khud naam na aaye (2026-12-10)
- PartyScreens.kt: gaadi / baaz par tap se @naam band (wo screen ke beech, keyboard khulne par message box ke upar aa jati thi — likhte waqt naam khud aa jata tha). Naam sirf "entered the room" patti par tap se.

## PK points panel ke upar na aayen (2026-12-10)
- PartyScreens.kt: PK Battle ke points (laal / neele pill) ab sirf room par — room Profile / Settings / Members, gift sheet, user card ya koi bhi panel khula ho to chhup jate hain.

## Message mein @naam bhi chamakta (2026-12-10)
- PartyScreens.kt: chat message ke andar Royal "Shining" wale ka @naam ab sunehra + narangi roshni (upar naam jaisa). Emoji wale naam (\uFE0F farq) bhi ab pakde jate hain.

## Google login fix (2026-12-10)
- app/proguard-rules.pro: Credential Manager ke keep rules — R8 Play Services provider hata deta tha ("getCredentialAsync no provider dependencies found").

## Google login kuch phones par (2026-12-10)
- GoogleSignInHelper.kt: jin phones par naya Credential Manager nahi ("no provider dependencies found" — purani Play Services / Huawei / kuch ROM) wahan khud PURANA Google login (Gmail account chunne ki screen). Play Services hi na ho / purani ho to Update ka dialog + saaf message.
- build.gradle.kts: play-services-auth:21.2.0. proguard-rules.pro: signin keep.

## AWAZ FIX — mic, background, door ke mulk (2026-12-10)
- VoiceEngine.kt: mic recorder SELF-HEAL — mara hua / doosri app ne pakda / phone ne chup kara diya (silenced) / bilkul 0 data -> naya recorder (pehle mic ON dikhta, awaz kabhi nahi jati). Mic thread ruk jaye to 3 sec mein khud dobara.
- VoiceSockets.kt: (1) voice server "no_seat" bole jab app ke paas seat hai -> SPEAK socket naya (server seat dobara pooche). Seat badle to bhi naya. (2) LISTEN watchdog: koi mic par khula ho aur 20 sec se kuch na aaye -> naya LISTEN socket (max 45 sec mein ek baar).
- BackendClient.kt: othersMicOn watchdog ke liye.
- NAYA audio/BatteryHelper.kt + PartyScreens.kt + Manifest: room mein ek dafa "Keep voice running" — phone ki battery-saver se app bahar (Xiaomi/Vivo/Oppo/Infinix background mein net + mic band karte the).
- Server party_seat_hold.go: net toote to seat 25 -> 60 sec tak usi ki.

## R8 poora + chhote SVGA nishan halke (2026-12-11)
- build.gradle.kts: R8 (minify + resource shrink) DEBUG aur RELEASE dono APK par. res/raw/keep.xml: room_tier_* tasveerein bachi.
- proguard-rules.pro: SVGA (Wire protobuf), androidsvg, Firebase/GMS, MainActivity, SafeWebViewClient keep rules.
- SvgaAssetFill.kt (SvgaFrames) + RoyalBadges.kt: chhote chalte nishan (Royal crown, VIP tag, hot, gift/group/music icon) ab Android View (SVGAImageView) mein nahi — ek dafa frames ban kar Compose Canvas par. Chat / mic / list mein darjanon View + animator ki wajah se lag + crash khatam.

## Ludo: dice dabbe mein + tez token (2026-12-11)
- LudoGameScreen.kt: dice ke peeche dabba (DiceTray: gehra sheesha + sunehri kinara, apni bari par chamak). Ghoomte waqt aur number aate waqt dice kabhi bada nahi hota (zoom max 100%), dabbe ke andar hi ghoomta / kat-ta hai. 6 ki talwaar wali animation ek dafa chal kar dice wapas dabbe mein (3 sec hifazat timer).
- PyramidDice.kt: onDone callback.
- GameTuning.kt: token har khana 150ms (slide 132ms) — pehle 185/150.

## Dice skins game mein + reference jaisi chaal / jagah (2026-12-11)
- DiceSkins.kt (naya): har player ka apna KHULA dice skin (server profiles[color].dice). Ghoomna = skin .svga ke shuru frames, 6 = poori 6 animation ek dafa, 1-5 = assets/skins/<id>_<n>.webp (apni banawat). Na khula = Classic. Admin dice_skin=pyramid ho tabhi sab ko Pyramid (default ab Classic).
- PyramidDice.kt: SkinDiceFx (har skin ka canvas / dice jagah naapi hui).
- LudoSkinScreen.kt: khule dice par "Use" / "In use", preview mein 1-6 chehre. SkinStore.dice, BackendClient.skinsEquip.
- GameTuning.kt: token 150ms fi khana, seedhi barabar speed, bina thehraav (reference video se naapa).
- LudoGameScreen.kt: profiles ki oonchai board se (profileRowY) — reference jaisi nazdeek; jama hue dice bhi skin wale.
- assets/skins/100xx_1..6.webp (66 tasveerein).

## Aap ki dice tasveerein (2026-12-11)
- assets/skins/100xx_1..5.webp: Dice_1_to_5.zip se (trim + 192px). 6 = skin .svga ka aakhri frame. Soccer 1 ka kata hua safed number bhara.

## Naam / buttons (2026-12-11)
- LudoGameScreen.kt: naam pehle (left), VIP/Royal baad mein (right); naam 12dp neeche (dice ke dabbe mein nahi ghusta). Mic/emoji/chat buttons neeche (6.44% -> 4.2%).

## Naam chhota, bada chat bubble, reference jaisa dice dabba (2026-12-11)
- NameUtils.kt gameShortName: sada naam 7 harf tak poora (1-2 dil/emoji chalega), lamba = pehle 4 + "…", stylish = pehle 3 + "…" — phir VIP/Royal.
- LudoGameScreen.kt: GameChatBubble — bada (16sp bold), kreem rang, player ke rang ka kinara + teer; upar walon ka neeche (board par), neeche walon ka UPAR (board par). DiceTray: halka safed sheesha + DP ki taraf teer (reference jaisa).

## Dice lock pakka, naya dabba, trophy number (2026-12-11)
- DiceSkins.kt / GameTuning.kt: admin "dice_skin=pyramid" wala sab-ke-liye Pyramid BAND — dice skin sirf khula (owned + laga hua) ho to; warna Classic.
- ChestOpenFx.kt + assets/img/chest/ (naye 12 hisse: gold / blue / wood x body / lid / open / inside): game ka apna dabba, band aata hai, hilta hai, dhakkan peeche mud kar khulta hai, andar coins / heere. ChestRewardScene.kt LiveBoxArt: Daily Tasks mein band / khula dabba.
- PartyScreens.kt: Trophy (room) ke number chhote: 21K, 200K, 1M, 2.5M, 1B.

## Asli 3D dabba + 2 skin tukde popup (2026-12-11)
- assets/img/chest/chest_{gold,blue,wood}_f00..f09.webp (naye 30 frames, purane 12 cartoon hisse hataye): asli lakdi / dhaat / kile wala 3D dabba, dhakkan qabze par khulta hai.
- ChestOpenFx.kt: frames se khulna (hilna, dhakkan halka uthna, darz se roshni, khulna + uchhal, roshni, coins). ChestRewardScene.kt LiveBoxArt: band = f00, khula = f09.
- SkinStore.kt lastDrops (1-2), LudoSkinScreen.kt SkinDropPopup: dono skins ke tukde saath, EventsScreen.kt.

## Naya dabba sirf Daily Tasks (2026-12-11)
- EventsScreen.kt: Gold Chest / Day 7 popup mein naya 3D dabba nahi — apni pehli tasveer (coin_6) seedhi, bina kaate. Naya dabba sirf Daily Tasks.

## Gaadiyan khuli, cheel hatayi (2026-12-11)
- SoonStore.kt always, SoonShopUi.kt: "always" item sab khareed sakte. RoyalVehiclesScreen.kt: Fire Eagle list se hataya, header "Available".

## Bluetooth par awaz (2026-12-11)
- VoiceEngine.kt: Bluetooth headphone / earbuds lage hon to recording hamesha phone ke apne mic se (setPreferredDevice BUILTIN_MIC) — pehle kai phones Bluetooth ke band (SCO) mic se record karte the aur sirf khamoshi jati thi. Phir bhi khamoshi aaye to MIC source fallback. Purana CALL mode + Bluetooth mein Bluetooth ka mic hi.

## GitHub build fix (2026-12-11)
- BatteryHelper.kt (! ki jagah .not()), LudoGameScreen.kt (pyFx ki jagah), SvgaAssetFill.kt (SVGADrawable frame reflection se + animateFloat import). GitHub Actions build-225 kamyab.

## Play Store requirements (2026-12-11)
- API level 34 -> 36 (targetSdk/compileSdk 36). AGP 8.5.2 -> 8.9.1, CI Gradle 8.7 -> 8.11.1, gradle.properties suppressUnsupportedCompileSdk=36.
- Play Billing 7.1.1 -> 8.0.0: PlayBillingManager.kt enablePendingPurchases(PendingPurchasesParams), queryProductDetailsAsync callback ab QueryProductDetailsResult.

## Gift icon (aur chhote SVGA) wapas (2026-12-11)
- SvgaAssetFill.kt: SvgaFrames.render() ab SVGADrawable ka "cleared" flag false karta hai (warna off-screen draw khaali bitmap banata tha -> gift/crown/VIP icon gayab). Frames na banein to SvgaFramesBadge asli SVGAImageView (SvgaViewBadge) se dikhata hai, khaali nahi chhodta. RoyalBadges.kt: SvgaViewBadge internal.

## Royal / VIP / gift SVGA pakka (2026-12-12)
- SvgaAssetFill.kt: frames sab khaali bane to failed -> asli SVGA player (SvgaViewBadge). Crown / VIP / gift icon kabhi gayab nahi.
