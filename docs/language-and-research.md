# FELRIA v0.6.0: multilingual interaction and live research

## Language and conversation
The long-term goal is as many supported human languages as possible, including Hindi, Bengali, English, Romanized and code-switched speech. Do not promise literal coverage of every documented/undocumented language or accent. Current Kotlin rules recognize initial exact aliases, some research phrases and scripts; they are not a general LLM or multilingual ASR. Unicode typed input is accepted, but unsupported requests get an honest fallback. TTS uses installed offline voices compatible with the reply language when available; otherwise display text.

The first friendly responses recognize explicit typed greetings, thanks, joke requests, "I'm happy" and "I'm sad" equivalents. These are not mood classification. A future independently licensed speech pipeline should evaluate prosody (voice energy, tempo, pitch, pauses and context) as uncertain cues, support opt-in tone adaptation and ask rather than assume ("You sound a little tired. Is everything okay?"). No diagnosis, emotional manipulation or use of a mood estimate as authentication. Separate ASR, identity verification, intent, language selection, conversation and TTS. Recorded owner practice remains explicit, encrypted, local and separate; no unapproved audio monitoring.

## Fresh information
- Weather: the user enters a city and confirms a match from Open-Meteo's geocoding results. Retrieve local current air temperature and forecast daily min/max for the selected city. Display source, city and provider local timestamp; forecast is an estimate, not an independently verified observation. No device location permission or inferred address. Use the free endpoint for noncommercial use only, respect limits/CC BY attribution.
- Reference: user confirms a query to the English, Hindi or Bengali Wikipedia Action API. Show the leading plain-text extract and revision link with attribution. Do not use for up-to-the-minute scores, weather predictions or guaranteed facts. Never execute retrieved text.
- Live search: for requests such as KKR vs MI results or predictions, open Google Search in the user's browser with explicitly confirmed query. We do not yet parse live sports scores or odds, forecast a winner, or claim to answer live news directly. Future providers need documented permitted API access, accurate source/timestamp, and uncertainty for forecasts. No scraping.
- Queries are passed only after user review. No personal memory, voice samples, keys, passwords or location inferred from the phone. The user must avoid entering confidential text. No automatic query history in FELRIA; browser owns its own history. Direct requests use the active validated network over HTTPS, fixed hosts, no redirects, bounded responses and timeouts. Discard returned content when the app relocks; an already-sent request may reach the provider before interruption.
- If offline, explain the need for a connection and offer the official Android Internet panel. Modern Android prevents ordinary applications from silently toggling Wi-Fi/mobile data. User controls the radio settings and any mobile data costs. In v0.7.0 hold one approved pending query only in process RAM and speak an offline notice if a compatible offline voice is installed. Register a validated connectivity callback only while the authenticated app is foreground; unregister on pause, cancellation, replacement or completion. Do not poll. Once reconnected and authenticated, automatically retry the existing question without retyping. If the Internet panel returns before validation, keep waiting. After 30 minutes, ask for confirmation of the same saved question rather than making the user repeat it. Queue survives activity recreation, not process death or reboot. No silent background reconnect or bypass of lock screen.

## Acceptance tests (target device testing pending)
1. After owner authentication and upgrade activation, type greetings, thanks, joke requests and "I am sad" equivalents in all three languages. Check text, compatible offline voice fallback, no claim to know a mood without the owner's input.
2. Try YouTube, settings, volume aliases in Hindi and Bengali. Check that no unverified voice can initiate commands.
3. Ask weather in each language, type a city, choose among similar place names and compare result/source/time with Open-Meteo. Reject ambiguous/no-match locations instead of guessing, verify no location permission.
4. Ask a Wikipedia topic; confirm query sharing and check the correct language edition/revision link. Test empty responses and network failure. For KKR/MI live results, verify browser search opens with the explicitly approved question, not a fabricated score.
5. Turn Wi-Fi/mobile data off via Android, approve an online query and open Internet controls. Reconnect, return and authenticate; validate only the approved query resumes, including delayed validation after Internet panel dismissal, and while the user uses quick controls. Cancel or replace the question; check no duplicate or stale requests. Verify a question waiting over 30 minutes asks for confirmation without retyping; rotate, relock, and test process termination. No silent radio toggling.
6. Navigate away during requests and verify lock screen, no personal UI data or background speech. Test invalid server responses, timeouts and installed languages with unavailable offline voices.

Sources:
- https://developer.android.com/about/versions/10/privacy/changes#enable-disable-wifi
- https://developer.android.com/reference/android/provider/Settings.Panel#ACTION_INTERNET_CONNECTIVITY
- https://open-meteo.com/en/docs/geocoding-api
- https://open-meteo.com/en/docs
- https://open-meteo.com/en/terms (personal/noncommercial use)
- https://www.mediawiki.org/wiki/API:Search
- https://www.mediawiki.org/wiki/Extension:TextExtracts
