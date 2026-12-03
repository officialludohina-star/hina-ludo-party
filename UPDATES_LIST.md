# Voice Ludo Party — saare updates (shuru se ab tak)

Yeh dono zip (voiceparty.zip = app, backend-admin.zip = backend + admin panel) LATEST hain. In mein is chat ke saare badlav shamil hain.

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
