# Cinxi Beta 22

This personal fork continues Cinnamon Privacy Alpha 2. The original GPL license and upstream credits are included. Changes were made with AI assistance.

**Current source** `1.0.0-cinxi-beta.22.102` · versionCode 102

[Release checklist](#release-checklist) · [Setup](#installation-and-upgrades) · [Migration](#moving-from-cinnamon-or-an-older-cinxi) · [Patch history](#beta-22-patch-history) · [Historical releases](#historical-release-notes)

## Release checklist

### Before editing

- Read the latest feedback and the current setup and patch history below. Identify the starting version in `app/build.gradle.kts` and the supported upgrade paths. Preserve local edits.
- Review Back, rotation, permissions, missing SIMs, interrupted writes, duplicate sends and restoration where relevant. Keep dialer games separate from real phone actions.
- Preserve the upstream credit, licence and notices. Follow [NOTICE](NOTICE) for distribution. Publishing on behalf of Cinxi requires explicit approval from reonxi for the release and destination.

### Before packaging

1. Choose the intended patch number independently. For Beta 22, set versionCode to N and versionName to `1.0.0-cinxi-beta.22.N`. Keep variant suffixes. Confirm About reads BuildConfig.VERSION_NAME.
2. Update the **Current source** line above and add a dated **Patch N** entry at the top of the history below. Preserve older entries. Update setup and migration guidance if behaviour changed. State any limits and outstanding device tests.
3. Run the checks below. The public checkout must pass without local maintainer files.

```sh
python scripts/check-source.py
python scripts/check-private-book.py
git diff --check
```

4. Compare the proposed changes with the previous version. Test upgrades on disposable copies of each supported baseline. Review the staged files before committing. Exclude local notes, credentials, generated output, private archives and device data.
5. Report the supported starting versions, checks run and remaining device tests. For authorized distribution, build from a reviewed source tree, preserve licence notices and provide the corresponding source. Never publish a private maintainer archive.

## Installation and upgrades

For a normal update, keep the same application ID and signing key. Back up private data before changing installations. Smooth and Debug share an application ID, so installing one may replace the other. About shows the build version with the corresponding suffix.

For a source overlay, start from a supported project copy, save your local edits and compare replacement files before merging at the project root. An overlay is not an APK or a complete checkout. Keep a copy of the previous project until the new build and its data have been verified.

### Switching from a different package

Release uses `com.cinxi.app`. Smooth and Debug use `com.cinxi.app.debug`.

1. Keep your old installation. Export Notes and private contacts before switching. App-private files, PIN settings, scheduled tasks and preferences do not transfer automatically.
2. Open this project in Android Studio and sync. Use the default launch activity or `com.cinxi.app.app.MainActivity` if a previously saved run configuration points to an old activity.
3. Open the new app and check its identity before assigning default phone, SMS and call screening roles. Review permissions, private data and scheduled messages before retiring the old installation. Avoid duplicating scheduled sends.
4. Future updates must keep the same application ID and signing key.

### Moving from Cinnamon or an older Cinxi

- Before changing default apps, export contacts (VCF), messages and calls (separate JSON files) in the old app. Keep backups private. In earlier Cinxi also export blocked numbers and use Notes → ⋮ → Export notes and files.
- In the new app open Settings → Backup & restore → Move to Cinxi. Check existing phone records first. Use Skip existing in each preview. A matching call can recover an empty note. Matching contacts are skipped, so compare fields before removing the original.
- Check a few old conversations, attachments, calls, recordings and notes. MMS metadata does not restore the media itself. Check Me, former numbers and memorial details separately. Local self-chats, settings, PIN, scheduled sends and reminder jobs are outside these imports. Keep the old installation if anything is missing. Cancel old scheduled sends before recreating them.
- The new Smooth build uses `com.cinxi.app.debug`. The two launcher labels may look identical.

## Beta 22 patch history

The patch numbers below identify changes within Beta 22. Earlier releases used different version names and build numbers. When upgrading, compare the installed application ID, signing key and version code. The dates below describe source changes, not store releases.

### Patch 102 · 2 January 2027

The release checklist, setup instructions and patch history now share one public guide. The README points here. Source checks run without a local maintainer checkout. This update changes documentation, verification and version metadata only.

### Patch 101 · 2 January 2027

The setup guide now covers the changes since the initial Beta 22 release. The maintainer checklist and packaging checks compare this guide against the Android version and About screen. No new app features, permissions or data migrations in this patch.

### Patch 100

- **Tap Type** adds a fourth dialer game. With special dial codes enabled, enter `*#24694#` and choose 4. Tap a key repeatedly to select a letter. Pause or use # to accept, use 0 for a space and * to clear a pending letter. Only the first launch offers an untimed warm-up. Finish it for a watermelon animation. The timed game draws everyday words in shuffled order and grades speed and accuracy after 30 seconds.
- **Trace it** opens when you hold Draw on the Notes quick bar. Follow the outline and tap Check to see how much you covered and how closely you followed it. Undo, retry or try another of six shapes. Leaving discards the practice drawing. Tap Draw normally to start a real note.

### Patch 99

- Hold the microphone to import an audio file. Tap it to record. Hold the frame or playback button to edit frames. Look for Background, Zoom and Chowder in the note menu.
- The pen picker shows names and strokes. Ballpoint uses fine parallel tracks. The Draw icon keeps its size, tools move within a steady bar and switching to typing keeps the text field in place.
- Outgoing calls with a recorded duration stay separate from nearby untimed attempts. Grey indicates a local cancellation while pending. Amber indicates no recorded duration. Green indicates a timed connection. A timed connection can include voicemail or a carrier service. The icons cannot confirm who answered or whether another phone rang.

### Patches 96–98

- Opening a message notification from a cold start puts the inbox behind the conversation. Only the visible, loaded conversation clears its alerts. Search and linked conversations use stable ordering for messages with equal times. Image and video viewers retain their place across rotation.
- Text drafts save during pauses in typing and when leaving the app. Conflicting changes preserve recovery text. A sudden process stop can still lose the last edits. Draft recovery does not include attachments, reply context or scheduling.
- Wallpaper changes validate the replacement before switching. Theme edits update the selected field. Each multipart SMS attempt tracks distinct results for all parts. A missing callback may leave it pending. Successful sending does not guarantee delivery.
- From patch 98, cumulative archives include the Android build version. Check Settings → About Cinxi after installing. Older overlays could leave an earlier version label in place.

### Patches 92–95

- Linked conversation drafts move only when the source still matches and the destination is free. Conversations preserve reading position during refresh. Returning to an active call is separate from starting a new call. Posters follow the current caller.
- Notes prepares preview metadata during loading. Thumbnails scale pen widths and movement with the drawing. Switching tools keeps the keyboard and overflow actions in position.
- Contacts distinguishes the All accounts filter from real accounts named All. Message recipient search has a single set of navigation actions. Settings search preserves its position on Back.
- Attachment previews and received files resolve details off the UI thread. Contact cards handle missing access. Audio rows start a player on demand and release it when the row leaves the screen.

### Patches 87–91

- Contacts shows the assigned SIM slot. Service codes use their own saved phone account. Tap a code to run it. If its assignment is missing, choose a SIM. The editor previews grouped digits such as `123 45` as `*123*45#`. Review the preview before saving. Changing contact type alone leaves existing numbers intact.
- The live call screen no longer includes Notes. The temporary call probe was retired and its private cache cleaned up. Previously exported files remain yours. Record microphone uses Android microphone permission and a visible stop action. Audio availability varies by device.
- Quick voice notes keep a recovery copy until the recording and metadata pass verification. Reopen Notes to retry an unfinished save. Note replacement and restore check staged data and expected media. Existing IDs and the current wall take precedence. Review skipped entries after an import.

### Patches 79–86

- Notes gained ballpoint, animated Wobbly previews, a size control, an eraser toggle, drawing defaults and favourite colours. Tap a colour to cycle and hold for options. Text colours and drawing ink have separate controls.
- Linked names and dates remain in the text. Tap the clock for writing times, tap headings to fold sections or hold the clock to find a nearby time. Reminder suggestions use the time the words were written. Confirm alarm actions explicitly.
- Photo cutting keeps the surrounding page visible. Zoom offers a closer view. Updates addressed link editing and release shrinking, brush previews, frame transitions, call symbols and returning to a live call. Temporary diagnostics from this period were removed in patch 87.

### Patches 73–78

- Calls, Contacts and Messages share list sizing. Dialer sizing stays independent. Contact selection follows filters. Number display and copy controls were refined.
- Locked shortcuts use the restricted dialer. Authentication, message pins, saved-message navigation and contact loading received separate checks. Scheduling rechecks time while the dialog is open.
- Notes added writing-time data, alarm actions, drawing edits and approximate location insertion. Location lookup runs on request without background or precise location access. Navigation, shared portraits and menus gained shorter transitions.

### Patches 62–72

- Migration and backup changes covered contacts, call history, messages and Notes. The private address book gained revisions to merging, moving contacts into Me, former numbers, duplicate handling and portable exports.
- Contact identity, sender matching, SIM choices and call notifications were refined together. Check that the intended card, photo and saved number remain after a merge. Keep a backup until you have verified the destination.

### Earlier Beta 22 work through patch 61

- **Calls and navigation.** Quick replies, short service codes, dialer search, recent calls, caller cards, call symbols, voicemail, tab switching and returning to a previous list were updated. Ringtone tools gained more precise trimming.
- **Messages and Notes.** Changes covered self-messages, preview access, chat bubbles, backgrounds, text selection, drawing, animated strokes, the note grid, media controls and writing times.
- **Access and appearance.** Changes covered profiles, favourites, avatars, the dialer mascot, guest shortcuts, locked navigation, unlock handling, pattern screens, icon colours and smaller build assets.
- **Installation.** The move to the Cinxi application IDs and namespace introduced a separate installation for users of older packages. Follow the migration steps above before removing an older app.

## Historical release notes

The sections below preserve the earlier release labels, installation paths and feature limits as originally recorded. Use the current setup instructions above for a new installation.

## Beta 22 • 1.6.0-cinxi-beta.22 (55)

Apply the changes archive at the Beta 21 project root or open the full source separately. Export Notes before upgrading. Older versions cannot read all new attachments or formatting.

- Text begins independently of drawings and attachments. Hold empty space with the keyboard closed and drawing off to add a movable caption. Use its handles to move it or change its width. The main text keeps its formatting controls.
- Hold the keyboard for Style, Fonts, size and the palette. Type a dash or asterisk followed by a space at the beginning of a line for bullets. Numbered lists continue from “1. ”. Press Enter on an empty item to finish.
- Choose one of three theme colors or open the palette for shades, recent colors, RGB and two-color gradients. Tap the top check to close the tools.
- Select a picture to resize or cut it. Hold scissors for corners. The overflow menu includes layer order, restore and delete. Layer order applies to the whole drawing or both parts of the photo.
- Each recording gets a separate speaker. Drag it onto a word, picture or stroke and release when the target appears. Tap the linked item to play or pause. Hold past the normal selection delay for speed. The Recordings menu lets you play, detach or delete individual clips. Each target plays one clip at a time. Replacing a pairing releases the earlier clip onto the canvas.
- Complete single-field codes such as *121# skip confirmation on explicit dial actions. Extra parameters still prompt. An automatically supplied trailing # retains the earlier SIM trust rules.

On-device checks should cover a narrow display, opening and closing the keyboard, multiple linked recordings after a backup round trip, and long presses with Android touch delay customized.

## Beta 21 • 1.6.0-cinxi-beta.21 (54)

Apply the patch over Beta 20 with the Notes update. Recording cards keep Play and the waveform together. Tap the waveform to seek or hold Play or Pause to change speed.

Tap the grid and pencil above Notes to draw on the wall. Hold the pen to select a brush. Only strokes made with the wobbly brush move on their own. The stacked frames button adds a frame once each existing frame contains a drawing. The three-dot menu holds frame timing, the previous frame overlay, clear and remove. Undo can restore a cleared or removed frame while the editor stays open.

## Beta 20 • 1.6.0-cinxi-beta.20 (53)

Apply over Beta 19 with the audio fix and root icons update, or open the full archive. Back up Notes before updating. Recording-only cards show a waveform and duration. Tap the waveform to seek. Mixed notes keep their playback controls inside the editor. The GPL is in LICENSE and the Cinxi project notice is in NOTICE. Both are available offline in Settings.

## Beta 19 • 1.6.0-cinxi-beta.19 (52)

Apply the changes ZIP at the Beta 18 project root, or open the complete source separately. Settings → About Cinxi includes offline license notices and a link to project releases. Verify any store listing with the project before installing. The README uses SVGs in the repository’s `icons/` folder. Keep that folder next to `README.md` when pushing to GitHub. Android uses the separate resources in `app/src/main/res/`.

## Beta 18 • 1.6.0-cinxi-beta.18 (51)

Back up Notes first. Apply the changes ZIP over Beta 17 or open the complete source separately.

- Use + for the editor. Type and send to save directly. The microphone on an empty wall composer creates a separate voice card. Tap the speaker on the card to play. Files are available in the Notes overflow menu.
- In a note, start recording and tap the text area to type. The waveform follows microphone levels. Tap the check by the timer to finish. Hold the keyboard icon for formatting.
- Drag a recording to a word, pen stroke or picture. Release when the hint shows the intended target. Tap the target to listen. Unlink audio in the overflow menu to recover the speaker. Each note supports one recording and one link.
- Tap a photo, then tap scissors and trace a closed shape. Hold scissors to place corners manually and use the check to confirm. Hold a piece to resize or delete it. One split per photo is supported. Restore the picture before making a different cut.
- Check on your phone that the recording continues with the keyboard open, that playback works after reopening and that both halves of a cut survive a save and restore.

## Beta 17 • 1.6.0-cinxi-beta.17 (50)

Apply the changes ZIP in the Beta 16 project root or open the full source separately. Export Notes first. Earlier versions do not preserve the new layout fields.

- Hold the flower beside a memorial contact to show or hide voicemail controls.
- Tap T to type. Hold T for fonts, bullets, colours and headings. Tap T again to close formatting. While the keyboard is open, T moves up by the title. Hide the keyboard and hold T to find Move text. Drag that control to move the text block.
- Select letters to style them, or choose a style for the next letters you type. Headings apply to paragraphs. Press Enter on an empty bullet to end the list.
- Tap a photo and drag its corner to resize. Use scissors to trace a shape or switch to Corners for straight edges. Split keeps the two pieces. Other piece switches between them. Restore photo rejoins them. One split per photo is supported.
- Drag the speaker to reposition a recording. Each note supports one voice clip linked to one target at a time. Select a word and hold T to link it. In pen mode, tap a stroke to link it. Tap a linked item to play. Editing the linked word can remove the link.
- On a phone, verify the title and placement after reopening, try different colours within one word, and check that Play only appears after drawing a second frame. Check a backup round trip before relying on an export.

## Beta 16 • 1.6.0-cinxi-beta.16 (49)

Apply the changes ZIP at the Beta 15 project root, or open the full source separately. Back up Notes and contacts before updating.

- On a memorial contact, the flower opens voicemail options. Call starts local playback. Messages opens existing one-to-one history in read-only mode. Cinxi blocks deletion of those threads, including mixed selections. Other SMS apps can still change the system history.
- Open Organize contact → Add event. Saved anniversaries and other dates appear under About regardless of labels.
- In Notes, tap the pen to draw or hold it for brushes and colours. Use T for text formatting. Wobbly strokes move independently. Add another frame to see Play.
- Phone check: open Calls and read pending messages. Restart and unlock. Check that old alerts stay cleared, then try one new missed call and SMS. Cinxi skips pre-boot missed calls even if unread. It needs access to a current call log entry to post an alert. If a generic alert returns, hold it to identify its source.

## Beta 15 • 1.6.0-cinxi-beta.15 (48)

Apply the changes ZIP over a clean Beta 14 project root or open the full source separately. Keep the same signing key and build variant. Export Notes first. A Beta 15 archive with the new photo entry requires Beta 15 to restore.

### Notes and wall

- Use the pen above the grid for the wall. Open a note to draw directly in unused space. Toggle the lower pen to draw across text and pictures. Toggle it off to type. Scroll from the right edge.
- Tap a stroke, then drag it or pull the corner. Tap the same stroke twice to select the frame. Drag the short bar above text to reposition it. Tap that bar for text sizing.
- The palette has pen, marker, fine, wobbly ink and a stroke eraser. Add a frame with + after drawing. The frame toolbar scrolls sideways. Tap the duration to change speed. Use the note menu to edit existing frames.
- Insert a photo, tap it and choose Cut. Tap three or more points around the part you want. Invert swaps the kept side. The mask lives in the note. The source image stays intact and is included in backups. Do not rely on a cut for redaction.
- Select a stroke, photo or text handle and use the microphone to link one local recording. Tap the checkmark to stop. Tap the linked element to play or use the speaker. The menu can also load audio. Each note supports one recording, one inserted picture, an attachment and a separate cover.
- Back saves the open note. Leaving the frame tools first returns to the page. Save before clearing the app or restarting. Use the card menu to choose a cover.

### Checks on your phone

1. Reopen an older drawing, move and resize a stroke, mix Arabic and Latin text, record, play and reopen. Verify crops, animation speed and ZIP restore on a spare copy.
2. Check that deleting back to the game prefix leaves the cat still. Timed games deduct two seconds and one point for mistakes. A wrong key ends the memory round.
3. Drag the waveform sides to trim and the lower line to fade. Loop centers the end/start join. Half speed affects playback only. Check the published ringtone at normal speed.
4. Check the voicemail layout, private local playback for a memorial contact, optional tile setup and SMS composer with blank text and an attachment.

These are manual follow-up checks. The source package has no APK.

## Beta 14 • 1.6.0-cinxi-beta.14 (47)

Apply the changes ZIP to the Beta 13 project root or open the full source separately. Keep the same signing key and build variant.

### Playing on the dial pad

The game selector opens on the normal dial pad. Tap a game or press 1, 2 or 3 to begin immediately. The keys light up for play. Calls, SIM selection, typing and speed-dial holds are unavailable during a game. Tap the stationary cat beside the controls or use Android Back to return to dialing, including mid-round. In Shhh! the moving cat on the keypad is the target. About still opens the selector with three taps on the icon.

The dialer cat briefly shushes after a wrong move. During ordinary dialing it can also hint at an invalid Tunisian prefix or excessive length. This is a local format check and never decides whether a number is reachable. The launcher and the in-call keypad are unchanged.

On-device checks to perform before release include exiting during sequence playback, holding a speed-dial key during a round, and checking that the first ordinary digit entered after exit appears alone when starting with an empty field.

### Special dial sequences

Open Settings → Phone → Special dial sequences to turn local shortcuts on or off. They start enabled. When off, these strings follow ordinary service-code handling and may reach the network if you confirm them. Never send a code to test whether the setting is off.

Type `*#24694#` in the normal dialer to choose a game. Insert `*1`, `*2` or `*3` before the final hash for Bingus Says, Shhh! or Number Rush. Only a typed final hash or a complete entered sequence opens a shortcut. With shortcuts on, the call action is blocked for the matching forms with or without that hash. The in-call tone keypad has no game triggers. Triple-tap the cat in About Cinxi for another way in.

### Notes

The wall is the background behind your cards. Use the pen in the header to draw on it, then tap the checkmark. Wall strokes save automatically. Tap the pen in the lower bar for a new sketch or tap a card to edit it. A typed draft and attachment carry into the new page.

Sketch adds handwriting inside the page. Markup draws over the whole page. Use the scroll toggle in markup to reach lower content. Drag the handle above text to reposition it. The microphone uses your recorder, and the picture button adds an optional cover. Choose an existing audio clip from the overflow menu. A page holds a single text block, one voice clip, an optional cover and the original attachment. The most recent recording replaces the previous voice clip when saved.

Tap + at the bottom after drawing a frame. The Play icon appears beside the numbered frames. Each drawing supports up to three frames. Done returns to the page. Tap Save to commit the page. Export a separate Notes ZIP before updating. Older versions cannot import archives with new media layers.

### Beta 10 features

### Try these first

- In a new Tunisian contact, enter 111 and check for five remaining digits. Try an invalid prefix, an extra digit and the same valid number with +216 or 00216. The editor uses the home country for national input and the explicit prefix for international input. Validation checks numbering plans offline. It cannot check ownership or whether a subscriber is active.
- The private address book automatically normalizes valid local Tunisian numbers on upgrade. Existing collisions and conflicting international forms stay separate. Review any old malformed entries when editing them. Export a backup before upgrading.
- Save a service code. The faint # is a suggestion. Trust is optional for exact simple codes on a known SIM. Parameterized codes still require confirmation. A carrier can charge for a service. Reset trusted codes in protection settings.
- Use Organize contact for memorial protection. Playback uses media volume, two synthesized rings and a saved clip when available. No call goes out. Check with a test card first.
- In the ringtone editor, adjust the start, end and fade with plus and minus. Tap the step to change precision. Zoom toward either edge and tap a suggested join to try it. Preview before saving. Matching compares a short opening sample with the final two seconds and can miss a musical loop. Android controls per-SIM exceptions.
- Try the optional Cinxi shortcuts and Shh home widgets. The shortcuts open Dial, Contacts and Note to Self. Shh needs the call screening role. When app lock is on, open Cinxi to change the setting.
- Check the cat icon on cold start and in About. Test light, dark, AMOLED and system colours, voicemail search, call labels and the guide on your device.

### Previous Beta 9 features

- Hold the Messages tab to mark all received messages read, including archived and private chats. Hold Calls to clear missed calls. Confirm the action before it changes Android’s shared data. The + button floats over the list.
- Automatic website previews are off by default. Hold an eligible message and pick Load preview for this visit. To opt in globally, use Settings → Messages → Website previews and review the privacy warning. Explicitly saved preferences are respected. A preview request can reveal your IP and access time to the site.
- Use + → Draw and tap the pen colour for a vertical palette. Use the eraser while editing and the checkmark to save. Each save creates one image without the chat background. Drawings follow nearby messages. Reflow or deleting those messages can affect positioning.
- Hold a drawing to hide, delete or attach it for MMS review. Hold a blank area to hide all drawings or confirm deletion of all drawings. Hiding expires when you leave. Earlier drawings have no message anchors. Access them through the blank-area menu.
- Calendar chips show relative dates and your preferred time format. In a one-to-one conversation a birthday chip appears up to seven days ahead for favourites and two days ahead for other contacts. Tap it to review an event in your calendar. No automatic event creation or extra notifications.
- Backup & restore has a single contact export and import pair. The VCF works with Google Contacts. Messages, calls and blocked numbers retain their separate formats.
- Check on a phone before release. Scroll past a saved sketch and back, check blank-space holds, re-enter after hiding, verify preview consent and review a birthday draft. Test bulk read actions only with disposable unread items.

### Dialer and navigation

The tabs now run Dial, Calls, Messages, Contacts. The navigation bar shows new missed calls and unread messages. Private and archived threads are excluded. Dialer favorites use a horizontal strip with larger circular avatars. Recent contacts stay compact.

In Blocking & spam, Block incomplete codes controls a trailing star such as `*121*`. Turning it off still requires confirmation for service codes. A normal numeric service code gets a closing #. Recognized caller ID prefixes, voicemail when provided by Android and supported special codes are handled separately. Review the full code and SIM in the confirmation before sending. A service code can cost money.

### Messages

- Use the note icon beside Archive to open the local Note to Self. Its arrow saves locally. A real SMS conversation with your own number remains separate.
- The short-chat notice disappears when message rows fill the available height. Enable automatic previews in Settings → Messages → Website previews if desired. A request can reveal viewing time and IP address. Public HTTPS pages can supply text metadata. Other links may show only the domain and path. Private chats, blocked contacts, former numbers and recognized OTP messages skip automatic fetching. No cookies, redirects or scripts are used.
- Tap a detected date to review a proposed calendar entry. Relative words use the message date. Examples include `tomorrow 14:30`, `demain 9h`, `ghodwa 13h30`, `غدوة 17:00`, `30/12/2026` and ISO dates. Check the title, time and place, then save in the calendar app.
- In a chat choose + → Draw. Each save creates one local drawing anchored to chat content. Hold a drawing, choose Attach for MMS, review the draft and send normally. Saved drawings are local to the thread and outside the SMS backup. Deleting the thread through Cinxi removes its drawings.
- In the one-to-one chat menu choose Cinxi mode. Agree with the other person first and enable it on both phones. There is no automatic detection or handshake. Hold a text message for a reply or reaction. The short suffix is ordinary message text, can add SMS segments and can appear in other apps, previews or backups. References use direction and a content checksum within loaded history. Missing or ambiguous matches show a placeholder. This is not an authenticated protocol. Emoji conversion is an independent per-number option.
- Backup & restore includes VCF transfer to and from Google Contacts. Check account selection in Google Contacts to avoid unwanted syncing. Android supplies the shared phone call history on the same device. The call-log JSON file is for Cinxi. It does not import directly into Google Phone.

### Device checks before distribution

1. Sync and build the smooth variant. Verify the trailing-star toggle both ways. Cancel the confirmation without sending any purchase code.
2. Test a private thread and a short chat with the keyboard open and closed. Review a calendar draft without saving. Test a public website and confirm that disabling previews removes cards.
3. Save two drawings. Hold one and check that only it appears in an empty MMS draft. Check both sides of a Cinxi reply, including repeated messages.
4. Export a small set of test contacts and preview a VCF import. Verify preferred numbers and the exclusion of private and former numbers.

Drawing dependency [Sketchbook Compose](https://github.com/GetStream/sketchbook-compose) by Stream.IO, Inc. is licensed under Apache 2.0. Its license is included in app/src/main/assets/licenses/sketchbook.txt.

## Beta 6 • 1.6.0-cinxi-beta.6 (39)

Extract the changes ZIP over an unchanged Beta 5 project. For earlier versions use the full source. Keep the existing signing key and variant. Set the Android Studio launch target to Specified Activity and enter `com.cinxi.app.app.MainActivity` if Studio tries a disabled launcher alias.

### Messages

- Pinned conversations keep their separate strip. Favorite contacts, explicitly starred chats and conversations with starred messages rise above the remaining inbox, ordered by recent activity. A chat may still have a star if another source qualifies it.
- Open conversation details to star a chat or turn on Private notifications. This covers the current linked threads. Cinxi requests a secret lock-screen notification and uses a generic count without previews, inline replies or bubbles. Messages remain available inside Cinxi. Review the setting if you link additional numbers later.
- Save your own numbers under Me in Contacts. Search Messages for `me`, `self`, `note to self`, `moi` or `أنا`. A shortcut opens a thread without sending. Sending uses the actual SMS service. The separate notebook is still available.
- Empty conversations and first messages show short prompts. Incoming messages can offer a copy action for unambiguous verification codes including Arabic text and numerals. Tap a message containing a complete service code to reveal Review in dialer.

### Calls and contacts

- Generic historical rejections and manual hang-ups use the red prohibition symbol. Known automatic screening decisions keep their own icons. Call logs cannot identify who rejected every older call.
- Former numbers start collapsed. A match warns about possible reassignment on calls and in conversations. Existing restrictions stay in place. Private to Cinxi keeps a number available locally while excluding it from contact exports and WhatsApp shortcuts. Custom is last in the number type list.
- Custom SIM names take priority. Distinct lines use carrier names. Matching carriers use two or three initial digits when available, otherwise the SIM slot. The full number is never used as an automatic label.
- The dialer previews a final # for an eligible numeric service code and includes it when requesting confirmation. Incomplete input such as `*121*` disables calling. Caller-ID prefixes with a destination remain phone calls. Service requests require confirmation even when ordinary call confirmation is off. If an entry point cannot show a prompt it will not send the code.
- About Cinxi links to GitHub Issues. Keep personal information out of reports.

### Device checks

Check an update over Beta 5 with both SIMs, a private conversation on the lock screen, and a former number saved for testing. Verify service code previews and cancel the confirmation dialog. Do not send a chargeable code to test the dialog.

## Beta 5 • 1.6.0-cinxi-beta.5 (38)

Apply the changes ZIP over Beta 4 only, or open the full source. Keep the same signing key and variant. If Android Studio targets RegularLauncher while the quiet icon is active, choose Specified Activity and enter `com.cinxi.app.app.MainActivity`.

- Appearance → App theme offers Cinxi and System. The violet theme uses #9082FF icons, layered surfaces, rounded shapes and distinct title weights. Display mode still controls light, dark and AMOLED.
- Calls shows the SIM nickname next to the time. If Android cannot match a line, the label reads SIM unknown. Use the three-dot menu for contact details.
- The violet shushing cat means Cinxi selected Silence. Red means automatic rejection under Contacts only or Hidden callers. Other spam blocks and manual hang-ups retain their own symbols. Up to 2,000 decision timestamps are stored locally without phone numbers. There is no retroactive guessing.
- Search examples include `today`, `yesterday`, `last week`, `date:this week`, `from:"Ahmed Ali" after:2026-12-01 before:2026-12-15`, and `date:26/12/2026`. From excludes outgoing calls. Before and after exclude the specified period. Weeks follow device locale. Use date for an exact day or period.

## Beta 4 • 1.6.0-cinxi-beta.4 (37)

For an unchanged Beta 3 project, extract the changes ZIP into the project root alongside settings.gradle.kts and replace matching files. For older releases, use the full source. Preserve your signing key and build variant.

- **Contacts only** is the new Quick Settings tile name. Pausing it allows visible unsaved numbers through while keeping the hidden caller preference.
- In Blocking & spam, **Hidden callers** defaults to Silence. Choose Allow to let calls ring or Decline to reject them. Cinxi needs the default phone role. Android can briefly ring before the silence request takes effect.
- Appearance now defaults to **Cinxi**. Choose **System** to return to the previous palette.
- **App icon counts** requests counts on new message and missed call notifications by default. Turn it off to stop supplying counts. If the launcher still shows badges, use the Android notification settings link. Dismiss existing notifications to clear old counts.

## Beta 3 • 1.6.0-cinxi-beta.3 (36)

Use the full source or overlay the changes archive at the project root of Beta 2. Keep the same signing key and variant. For an existing smooth installation, run `.\gradlew.bat :app:installSmooth` in PowerShell from the project root and open Cinxi. The package, permissions and databases are unchanged. This source update was made with AI assistance. It has not been built or tested on a device.

- About Cinxi appears at the end of Settings. Tap it for [reonxi/cinxi](https://github.com/reonxi/cinxi). Thank you to sosauce for creating Cinnamon. Free Palestine.
- The white receiver marks the launcher. The chat tail marks messages. A shushing hand indicates that Quiet callers is enabled with the screening role and no pause. The launcher uses two aliases targeting MainActivity. Some launchers may cache icons or move shortcuts. A timed pause that expires while Cinxi is stopped refreshes on the next launch or tile refresh. Android colors the tile. The supplied SVG backgrounds can be edited or hidden.
- On Android 11 or later, turn on Settings → Messages → Floating messages. Check Android bubble settings, then open a one-to-one chat, open its details and enable the number. The default is off. Only new eligible SMS notifications request bubbles. Android controls whether and how to display them. No overlay or usage-access permission is required. Drag to Remove to dismiss any existing bubble. Turning off the setting prevents future requests.
- The request is skipped for app lock, recognized OTPs, blocked or restricted numbers, detected fixed lines, short senders, archived, quarantined or deleted threads, a locked or sleeping device, Do Not Disturb, or multiple visible displays. The expanded activity requests FLAG_SECURE. Cinxi cannot reliably detect every game, capture or sharing session, or control what Android shows outside that window. Turn off floating messages and remove existing bubbles before recording, sharing or gaming. Normal notifications remain subject to system settings.

### Device checks

1. Confirm one launcher entry after upgrade. Compare both states using the tile, an indefinite pause and a timed pause. Check static shortcuts and default dialer and SMS roles.
2. Check About Cinxi and the project link. Verify Settings search finds the credit and bubble switch.
3. With a consenting contact, check ordinary SMS with bubbles off, on, then dismissed. Verify thread routing, reply, lock redaction, silent rules and notification delivery with bubble access denied.

## Earlier Beta 2 • 1.6.0-cinxi-beta.2 (35)

Use the full project or overlay the changes archive on Beta 1. Keep the same signing key and variant. For an existing smooth installation, use `.\gradlew.bat :app:installSmooth` in PowerShell from the project root. This AI-assisted update includes no APK, new permissions, launcher or tile artwork. Beta 1 instructions below are historical.

- Contacts defaults to given name followed by uppercase family name. Change capitalization and order independently under Contacts. Cinxi refreshes its local display and sort fields in the background. Structured fields stay intact. Single unstructured names are left alone. Formatted vCard labels follow the display format.
- Conversation replies use one compact row. Send still opens number and SIM selection for a single recipient. Hold Send to schedule. The down arrow floats over history. Messages includes an optional offline English phrase check for a few common typos. It leaves the draft unchanged and preserves multipart and group confirmations. Notification replies are outside this check.
- Under Calls, dial tones and dial vibration default on independently. System audio and haptic settings still apply. In-call network tones remain separate. A red barred circle marks manual stops before connection recorded by Cinxi. Automatic blocks have a shield.
- Device test before distribution. Toggle all four contact display combinations and check the editor retains the original spelling. Test fast dialing, zero hold, both SIMs and silent mode. On a test thread, try “kind retards”, keep editing and verify the draft. Check normal and scheduled sends with a consenting recipient. Compare a declined incoming call and a screened call.

## Beta 1 • 1.6.0-cinxi-beta.1 (34)

This is a source beta for testing. Apply the changes archive at the project root of Alpha 18, or open the full project separately. Both contain the same edits. Keep your signing key, local configuration and any newer edits. This release keeps the package IDs, build variants, permissions and databases. AI assisted with this update.

### What changed

- A single rounded navigation bar highlights the current tab. Search gets a fine focus outline. Settings now groups communication, personalization, privacy and setup with smaller icons and directional press feedback.
- Key presses soften the shape and surface. The handset responds to touch and the keypad folds away. The existing call actions and long presses are unchanged.
- Contact and call details use evenly spaced digits. Missed calls and unread messages have stronger type. Chat text is larger and uses regular weight. Timing details expand when tapped. Starred rows keep their marker.
- The call screen can display a local directory name for an otherwise unnamed full Tunisian number. Local eight-digit numbers require Tunisia as home country. Explicit +216 and 00216 numbers work abroad. Contact or carrier names take priority. A directory match cannot authenticate a caller. The lookup works offline. The separate optional website icon feature remains opt-in. No spam endpoint or reporting was added.

New public listings were checked against [Attijari bank](https://www.attijaribank.com.tn/fr/decouvrir-attijari-bank/centre-de-relation-client), [AMEN BANK](https://www.amenbank.com.tn/contactez-nous.html) and [UIB](https://www.uib.com.tn/reclamations/non-categorise/reclamations.html). These are directory entries only. No block or allow decisions use them.

### First device pass

The Android SDK was unavailable in the editing environment. Source checks do not verify compilation, frame times or phone behavior. In Android Studio use the same smooth variant and signing key as before. For an existing smooth install, run `.\gradlew.bat :app:installSmooth` from the project root in PowerShell with the phone connected, then open Cinxi.

1. Check an upgrade retains contacts, message history, default roles and both SIM choices. Check that a saved number still overrides a listing.
2. Tap rapidly, hold 0 and speed dial, collapse and restore the keypad. Check landscape and large text. Place and receive a normal test call with a consenting contact.
3. Scroll long lists and switch tabs. Search Settings, clear the query and open each group. Check light, dark, AMOLED, RTL and disabled system animations.
4. Check a mixed Arabic and Latin chat, a starred message and a long SMS. Test incoming and outgoing messages on the intended SIM. Repeat the Alpha 18 safety checks below before broader distribution.

## Earlier releases


## Alpha 18

This source update was made with AI assistance. Version code 33. Use the complete source or overlay the changes ZIP at the root of a clean Alpha 17 copy. Keep a copy of local edits and compare before replacing files. No signing key, APK, new permission or database migration is included.

### Where to look

- Dial opens on favourites and Recent. Recent ranks up to six additional contacts from up to 300 answered outgoing calls in the last 90 days. Newer calls count more. The query runs off the UI thread after contact or call log changes. Without access or history the section stays empty. Digits bring back number and T9 search.
- Calls keeps search visible and trims the margins on scroll. Shared header and settings spacing, green call controls, a new declined handset and a quiet-mode tile icon are included. Change local SIM names in Settings → Calls. Clear a name to reset it. Aliases follow Android subscription IDs, which can change. Carrier estimates are no longer presented beside the entire chat.
- Messages has a folder menu with separate Archive, Spam and Bin entries. Spam has Filtered and Blocked views. Favourites appear together when selecting recipients. Chats use fixed header and composer surfaces. The header indicates one-way conversations.
- Tap a bubble for its time, number and local SIM if available. The two-minute threshold hides small differences. For outgoing SMS the confirmation time is when Cinxi received the report. It is not a read receipt. Settings → Messages can keep times visible. Details opens in a short sheet.
- Hold a message to star it, quote a short excerpt as ordinary text or request a reminder. Quotes count toward SMS length. Stars refer to original messages and do not back them up. The starred list excludes hidden conversations. Use the chat menu for stars in that thread or the folder menu for all visible stars.
- Recognized codes have a copy button. Tap a received message to show possible numbers, then choose copy, dialler or add contact. Detection can be wrong. Inspect the number before calling. The dialler shortcut only fills in digits.
- Audio uses an installed recorder or audio picker. The regular composer asks for confirmation on group or likely MMS sends. Several attachments may use several MMS messages. Cancelling the camera no longer adds an attachment.
- Messages → folder menu → Note to Self stores local notes, including files and recordings. Tap an attachment name to save a copy. Supported audio has playback speed controls. Hold on to the original until you verify the copy. The menu supports search via the screen, stars, pins, reminders and manual ZIP export/import. Sharing plain text into Cinxi opens a draft. Notes never require an SMS. Reminder notifications show generic text and open the notebook or inbox. Notification permission and background scheduling affect them.
- Notes are outside automatic app backup. Their separate ZIP contains unencrypted text and attachments. Store it privately. Import skips existing note IDs. Import limits include 20,000 entries, 2 GB expanded content and 16 MB of note metadata. Reminders and message stars are not in the ZIP. Removing the app can erase notes.
- In memory uses a local call screen, the person's picture, ringback and one automatic playback if voicemail is available. The profile allows voicemail selection and export. A normal in-app call request to a recognized memorial number can open this screen with the newest matching local clip. Ambiguous numbers, external callers and unsupported routes may simply stop. The player uses media volume and may be audible over speakers. No carrier voicemail download or protection from deletion by another app is implied.

### Checks and stop conditions

Python source and private book checks passed, including XML parsing, provider routing, merge and rollback simulations. The Kotlin compiler parser found no syntax errors in changed Kotlin files. Standalone JVM runs passed CheckCallPolicy (26), Alpha18Checks (16), MessagingChecks (206 calling code ranges), PartChecks, WindowChecks, ScreeningChecks and CinxiChecks. These checks do not compile Compose or verify Android APIs. No Gradle build, device run, live carrier test or performance measurement was performed.

Before daily use, keep Alpha 17 source and backups. Compile with the same variant and key. Test with disposable contacts, files and consenting test numbers only. Never test with an actual reassigned number or emergency number.

1. In airplane mode with Wi-Fi calling off, mark a test contact In memory. Try local and international spellings, shortcuts, recents and the message header. End during ringback, leave the app, and test missing audio. Stop if a SIM chooser, actual outgoing call, system call log entry, SMS, external app or continuing playback appears. Test an ordinary contact separately after restoring connectivity.
2. With two active SIMs, rename and switch them, then check sender number and receiving SIM independently. Verify unknown senders, blocked threads, long texts, camera cancellation, draft recovery, scheduled sends and failed delivery. Stop if a recipient changes, a send duplicates, hidden content resurfaces or an unconfirmed delivery shows success.
3. Check archive, filter, block, restore and delete against Stars. Share a draft, add a small note and recording, export and reimport a test ZIP. Confirm an existing ID is preserved. Keep private backups before any reinstall.
4. Check large fonts, Arabic mixed with Latin, keyboard insets, orientation and both navigation modes. Compare repeated tab switches and scrolls on the same device and variant. No smoothness improvement is claimed without comparable traces.
5. Check missed calls, voicemail, notification taps and reminder permissions with the screen locked and unlocked. Confirm the default phone and SMS roles survive the update.

If a check fails, stop using the affected path. Restore the previous default phone or messaging app if necessary. Build a corrective update from the saved source with the same signing identity and a higher version code. Do not clear storage or uninstall to force a downgrade.

### Remaining limitations

Delivery timing requires reports enabled and a supported 3GPP status PDU for every SMS part. Missing, unsupported and historical reports do not establish delivery time. MMS pricing and carrier acceptance are unknown. Retry and scheduled execution do not show a second fee prompt. Large notes collections and starred threads still need profiling. The offline experience does not implement a real call audio route. The separate spam server remains deferred.

## Alpha 17

Apply the changes ZIP over Alpha 16 at the project root, or open the full source separately. Use the same signing key and build variant. This release used AI assistance.

- SIM change alerts default to on. An explicit off setting stays off. The watcher waits for phone and notification access and checks permission changes when the app resumes. The five-minute grace period remains. No texts are sent.
- Discover Cinxi offers five swipeable chapters with scrollable content, progress, and persistent navigation. Open it in Settings to replay it. A completed or skipped tour stays dismissed on upgrade.
- Blocking & spam groups call behavior, message rules, shared exceptions and the Android blocklist. Blocked calls has a centered alert panel with Off, Every blocked call and Several callers in a row. The last choice needs three distinct numbers in ten minutes. Alerts remain silent and off by default. Calls silenced without rejection stay in Calls.
- The Spam tabs explain the difference between blocked numbers and chats held by rules. Spam opens Quarantine when only that folder has results. Unarchiving releases a chat without changing future filters.

On-device checks still needed include a fresh and upgraded install, permission denial and regrant, retained SIM opt-out, all three alert choices, both spam tabs, and all tour pages at large font sizes and in landscape.

## Alpha 16

Apply the changes archive over Alpha 15 at the project root or open the complete source separately. Keep the same signing key and application ID. This update used AI assistance. Disclose that in any upstream PR.

### What changed

- The first launcher visit offers Discover Cinxi. Replay it from Settings. Search now covers the nine settings groups. Find exports under Backup & restore.
- Choose Cinxi as Phone and Caller ID & spam, allow contacts and notifications, and complete the contact import. On Android 10+, unsaved numbers ring silently by default with a low-priority answer control and regular call history. Existing explicit opt-outs are respected. Screening can be unavailable for hidden callers, emergency callbacks, missing permission, or provider timeouts.
- Under Blocking & spam, choose Decline instead for rejection. Expecting a call? allows a custom period of 1 minute to 7 days, the next eligible unknown caller or an indefinite pause. Quiet callers in Quick Settings controls this filter. Spam and text rules stay active. The master switch controls both. The separate blocked list stays in effect.
- Enable Flip to silence in Accessibility & gestures. Start face up and turn the phone face down during ringing. This asks Android to silence the ringer without dismissing the call. Manual declines now use a handset.
- Calls offers optional SIM change alerts. After a changed subscription set persists for five minutes, a local alert opens wireless settings. Background restrictions can delay checks. Airplane mode, service errors and missing permissions are ignored. Subscription IDs can also change after intentional carrier settings changes. No automatic SMS or remote spam database.
- Missed calls show repeat callers and times when Telecom counts match readable new call rows, up to 40. App lock hides names. Carrier voicemail notifications use Android’s per-account broadcasts and optional carrier actions. SMS, MMS and scheduled send failures now have alerts. Privacy & security includes channel and role diagnostics.
- On a contact choose Keep in memory. Start a memory call rings locally and automatically plays the selected available voicemail at media volume, newest first. Stop, End or leave the app to stop playback. Without audio the simulation still runs. No number is dialed. Cinxi checks individual and bulk voicemail deletions against protected numbers including former numbers. Number matching cannot establish the speaker’s identity, especially with reassigned numbers. Check dates before listening. Save a copy with Export voicemail and verify it separately. Cinxi cannot recover expired messages, guarantee provider access or protect against removal by the carrier or other apps.

### ColorOS 14 acceptance checks still needed

1. Check Phone, SMS and Caller ID roles, notification permission and channels. With the screen unlocked and then locked, compare an allowed call and an unsaved call. Confirm quiet history, no duplicate popup and manual decline icon. Test flip, timed pause, one-call pass twice, tile and a spam rule during a pause.
2. Miss two calls from one saved contact and one from another. Verify names, times, lock redaction, dismissal and tapping through to Calls. Test SMS and MMS taps and replies from distinct threads, failed sends and a scheduled failure. Confirm blocked messages stay quiet. Check birthday and opt-in blocked alerts. Long-press unexpected notifications to see which app posted them.
3. Check a carrier voicemail on each SIM, refresh without sound, count clearing and setup where supported. Use a disposable test contact and test recording for export, offline playback, interruption and deletion checks. Never test deletion with an irreplaceable recording.
4. Enable SIM alerts, test a short interruption and airplane mode, then a sustained change. Check that one local alert appears after the grace period. Also try large text, TalkBack, screen rotation and returning from a notification during the guide.

## Alpha 15

Apply the changes ZIP over Alpha 14 at the project root. This AI-assisted update adds a Telecom missed-call receiver and a separate Missed calls channel. Tapping a Cinxi missed-call alert opens Calls and clears the previous search and filter. Opening or dismissing the alert asks Telecom to acknowledge missed calls. Cinxi uses the count supplied by the phone, respects notification permissions and hides caller details when app lock is enabled. No extra polling or call-log monitor runs in the background.

SMS and MMS alerts and reply actions use explicit per-thread links. Existing spam, archive and app-lock rules remain in place. Settings → Privacy & security → Diagnostics includes the missed-call channel and any missing Phone or SMS role.

On the phone, select Cinxi as Phone and SMS app, and as caller ID and spam app for screening. Allow notifications. Clear old notifications, miss a new call from a saved contact, then tap the alert. Also check two missed calls, dismissal, a blocked call, two separate SMS senders, a background tap and a locked tap. Long-press any unexpected notification to identify the posting app. A vendor component can handle missed calls before Cinxi receives them. Cinxi cannot redirect other apps’ alerts.

## Alpha 14

Apply the changes ZIP over Alpha 13. This AI-assisted update restores short tab and detail transitions, tab press feedback, timestamp reveals and a loading pulse. Cached pages and scroll positions remain in place. Old messages still avoid per-row entrance effects.

For local testing after a debug install, select smooth under View → Tool Windows → Build Variants and run with Shift + F10. This keeps the debug package, local signing key and matching launcher shortcuts. Never publish smooth.

Release uses a separate package. Without all four signing environment variables, assembling release produces an unsigned artifact that requires signing before installation. Use Build → Generate Signed Bundle / APK with your own release key for distribution. For automated signing set KEYSTORE_FILE, KEYSTORE_PASSWORD, KEY_ALIAS and KEY_PASSWORD outside the repository. A supplied invalid key still fails validation. Keep the same key for future release updates.

## Alpha 13

Apply the changes ZIP at the Alpha 12 project root beside settings.gradle.kts. Use the source ZIP for a complete copy. These source changes were made with AI assistance.

- The four main tabs retain their paging state during the activity lifetime. Lists still refresh on provider changes. Process death, role changes and first visits can require new reads. No separate copy of message history is written.
- Dialler matches and inbox rows have an inset divider. Tap a text bubble to see its time. Incoming SMS and MMS show the sender time when supplied by Android, plus local receipt time. Failed messages still offer retry.
- Android 10 and later have an experimental microphone button during an active single call. Use only with consent. This cannot access the remote call stream. Audio may be one-sided or unavailable. The app discards detected silent attempts after five seconds. Successful clips are shared audio in Music/Cinxi. Leaving the call screen, holding, muting, changing calls or reaching an hour stops the session.
- For a useful performance comparison, open each tab once. Reset counters in Settings → Privacy & security → Diagnostics, switch tabs ten times and scroll through each list. Refresh the checks. Compare the 100 ms count and longest frame over the same actions. Layout, drawing and waiting counts can overlap. A system trace is required to attribute a stall to a specific method.
- On the phone, also check that a new message appears after returning to the inbox, that linked threads stay grouped, that calling and SIM choice work, and that the recorder stops as described. These need real device verification.

## Alpha 12

The changes ZIP applies over Alpha 11. Extract beside settings.gradle.kts and sync. Keep local.properties, your signing key and .git. Before updating in place, back up important data. Never uninstall to resolve a signing mismatch.

### Choosing a build

- For an existing Android Studio debug install, the optional smooth variant uses the same .debug application ID and local debug key. It replaces that install when signed by the same key. It enables R8 and turns off debugging. Keep the debug build for normal development. Keep using release for an existing release install.
- To try smooth, open Build Variants in Android Studio, choose smooth for app, then use Run. Alternatively build with gradlew.bat :app:assembleSmooth on Windows and install the APK from app/build/outputs/apk/smooth. This build is for local tests only. Never publish a debug-signed APK.
- If comparing variants, launch each once, then open Settings → Privacy & security → Diagnostics. Reset frame counters, repeat the same scroll and menu actions, then refresh the checks. Compare the fraction of frames taking at least 32 ms and the longest frame. These are main-window totals. They cannot identify the exact cause of a slow frame.
- If lag persists, an Android Studio System Trace of a short scroll and tab switch can distinguish slow UI work, rendering and provider delays. Review any trace for private data before sharing.

### Changes

- Settings → Look & feel → Controls → Font size scales Cinxi text relative to the phone setting. System restores the original size.
- Contacts shows favorites in the first starred section. Dialler favorites keep their layout. Contacts and calls use grouped rows with consistent photo alignment. Directory icons have a padded background. Contact actions clear the bottom bar.
- A paging source keeps its ordered contact metadata until invalidation. Phone details still load by page. The cache contains photo references only. Default-app checks are shared across main screens and refreshed on resume. Navigation uses short fades. Removed redundant row scale effects and inactive swipes.
- Performance references include [Compose best practices](https://developer.android.com/develop/ui/compose/performance/bestpractices) and [Android performance guidance](https://developer.android.com/develop/ui/compose/performance).

## Alpha 11

For Alpha 10, extract the changes alongside settings.gradle.kts. Keep the same signing key and build variant. Review local changes before replacing files. Back up important data first, including separate copies of numbers omitted from vCards.

- Back from an SMS conversation restores the inbox thread and scroll offset while the screen state is retained. Search changes, removal of the thread or process death can reset the position.
- Tap the long sender ID caption to inspect the original address. Original messages stay intact. Check the filename and extension before opening. When absent, the app uses the reported MIME type to suggest an extension or displays the type. A .bin file is generic binary data. Metadata cannot establish whether a file is safe.
- Open WhatsApp goes straight to the first eligible international number, preferring the default. Keep in memory and Former number still guard calls and messages inside Cinxi. Cinxi only also excludes the number from WhatsApp shortcuts. See Alpha 10 for limits.
- The compact SIM selector closes on Back or a tap outside. Ended by you denotes an explicit decline or cancellation before connection. Matching uses the exact call start time, direction and zero duration. Cinxi retains up to 500 action timestamps and directions locally. Some phone providers change timestamps or group calls, so individual markers may be missing.
- CNAP indicates a network-provided name. The checkmark on a live call indicates Android reported successful number verification. Neither establishes who is speaking. Directory match opens a service profile and never grants a spam exception.
- Tunisia-specific short codes, sender aliases and carrier menu items follow the home SIM. Explicit international numbers, global services and Android emergency number listings are handled independently. Visibility depends on permissions and network data. Regional directory coverage varies.
- Search for Blocked calls in settings to open the report. Call screening must be active. Test with a consenting caller, including with the phone locked. For memorial checks, use a spare test contact.

### Directory references

- [Orange Tunisie](https://www.orange.tn/contact)
- [Topnet](https://www.topnet.tn/contacts/contactez-nous.html)
- [BH Bank](https://www.bhbank.tn/centre-de-contact)
- [BIAT](https://www.biat.com.tn/mediateur-bancaire)
- [Exam results](https://www.lapresse.tn/2026/06/17/bac-2026-comment-consulter-ses-resultats-par-sms-a-partir-de-demain/)

## Alpha 10

The cumulative changes ZIP works over Alpha 8 or 9. Extract its contents beside settings.gradle.kts, keeping your local files, then sync and run with the same variant and key. For the full source ZIP, follow the instructions above.

- Open a contact and choose Number privacy → Keep in memory. This keeps the card while preventing calls and texts through Cinxi to its numbers. Restore active contact reverses the contact setting. A phone labeled Former number stays protected until you change its type.
- In the editor, use Former number for a single retired line or Cinxi only for an active private line. Both are excluded from WhatsApp shortcuts and vCard phone fields. Memorial cards are omitted from vCards. Keep separate copies of irreplaceable information. Free text such as notes may still contain numbers.
- Check any numbers saved separately in Android, Google or WhatsApp. Cinxi leaves those copies alone and cannot control WhatsApp profile visibility. Review your WhatsApp privacy settings separately.
- Use Organize contact for labels and placement. Search with a tag such as #family. Open your own card from the profile menu.
- Settings → Privacy & security → Blocked calls shows recent rejections by Cinxi with call screening active. The report keeps up to 200 entries for 30 days, pruning on access. Clearing the report leaves the system call log intact. Optional quiet alerts can be limited to three or more distinct callers in ten minutes.
- Before relying on protection, try a spare test contact, check the vCard and verify call screening on the device. Avoid testing with a reassigned number.

## Alpha 9

If upgrading from Alpha 8, back up contacts and messages first. Copy the contents of the changes ZIP over the existing project beside settings.gradle.kts. Keep .git, local.properties and the signing key. Open the project in Android Studio, sync, select the same variant and run on the phone. Do not uninstall or clear app data. No Google reimport is needed. A fresh checkout can use the full source ZIP.

### What to check on the phone

- Check a contact saved only under a phonetic name. The local index refreshes once. For Arabic-region SIMs or contact numbers, names starting with a digit immediately followed by a letter, such as 3m, sort after S in ascending order. Pure numbers and service codes retain separate handling.
- Verify a contact with two active mobile numbers and a fixed line. Eligible one-to-one threads share the inbox and timeline without modifying Android thread IDs. Shared numbers, group chats and hidden folders stay separate. Tap a message for extra information. Media and conversation-specific settings still belong to the underlying thread. Archive and bin operations on an inbox group affect the linked threads.
- Tap Send for the destination and SIM prompt. Check the preselected number and SIM. The first eligible number prefers the primary contact number. A saved calling SIM, phone default and SMS default are tried in order. If Android does not expose SIM information, system defaults apply. Fixed-only numbering patterns and office, fax and former labels are excluded from this picker. Numbering data cannot guarantee SMS support. The picker covers one-to-one conversations, including retries. Existing group sending is separate. Notification Reply opens the chat.
- Hold Send on a text message to choose a time. Confirm the number and SIM when scheduling. Android background work can run late. Confirm the SIM remains available. A carrier failure is different from a missing delivery report. Failed SMS text appears under Restore draft. Recovery never automatically resends or replaces newer text. Discard or restore saved copies as needed. A multipart SMS may have delivered some parts. Check before resending. Attachments are not included in text recovery.
- In Messages, the folder icon opens Archived, Spam and Bin. Spam contains Blocked and Quarantine. Tap the magnifier for inline search. Hold it for global search. Try from:"My Bank" contains:"your balance" after:2026-12-01 before:2027-01-01 or date:2026-12-23. Use ISO dates. Before and after exclude the named day. The filters narrow matching conversations. Opening one shows its full timeline.
- Open Settings → Messages → Priority alerts. Match an exact name, sender ID or number, a text fragment or both. Vibration wins a tie. Use Customize selected alert to choose the sound or vibration in Android. Rules share one channel per mode. Android notification controls and Do Not Disturb still apply. Spam, silence and hidden-thread rules run first. A sender match does not authenticate a bank.

This source update has standalone Kotlin checks and simulated database checks. It needs Android Studio compilation and testing on your own device before daily use.

## Alpha 8

For an existing Alpha 7 project, back up your contacts as VCF first. Extract the changes ZIP directly beside settings.gradle.kts and allow replacement. Keep .git, local.properties, your key and the existing app installation. For a fresh project use the source ZIP instead. This is a source release. Verify on your phone before relying on the new call or privacy behavior.

### Check the first copy

1. Grant contact access and open Settings → Contacts → Private address book. Check the local count. If the copy failed, tap to retry. Wait for success before editing or enabling contacts-only filtering.
2. Cinxi takes a one-time copy of supported Android contact fields. Multiple accounts linked in Android become one editable card. WhatsApp-only records are skipped. Imported pictures use available contact thumbnails. Later Android or Google changes do not sync. Earlier changes already made to Google are not reversed.
3. Try merging two test cards from the contact menu. The destination keeps its name and defaults. The source disappears from the private list. Merging into Me transfers numbers and retires the private card. Me is a separate profile and does not display every source field.
4. To move active contacts back to Google, export contacts in Backup and import the VCF in Google Contacts. Review duplicates. VCF excludes Me and former numbers and is not a full copy of Cinxi data. Clearing storage or uninstalling deletes private data.
5. Use the Former number label to keep a reference without ordinary caller matching or VCF sharing. This does not remove numbers from Google, Android or WhatsApp or change WhatsApp privacy settings. Opening a WhatsApp chat passes that number to WhatsApp.

### Verify on ColorOS

- In Settings, search for a setting and open the matching section. Enable Birthday reminders under Contacts if wanted. Background checks run roughly every six hours during the day for today and tomorrow, with at most one notification per day.
- Preview uses media volume even in silent mode. Android controls ringing. SIM choices, contact overrides and Do Not Disturb may change the result. A ringtone preference stored solely on a Cinxi card cannot force Android to use it.
- Test incoming calls while unlocked and locked. Android chooses the banner or full-screen notification. Check notification and full-screen permissions, default phone and SMS roles, and caller ID and spam screening. Test a known and unknown caller separately.
- In Calls, open a saved contact and edit it. Recheck the entry after saving. The app caches contact lookups and invalidates them on edits. Backup shows app, data and cache sizes. Recheck frame times in Diagnostics on your own phone.

## Earlier release notes

### Alpha 7

For an existing Alpha 5, 6 or 7 checkout with the cumulative repair archive, extract the changes archive at the root next to settings.gradle.kts. Keep .git, local.properties and your existing signing configuration. Use the full archive for a fresh checkout.

- Settings → Contacts displays the home SIM country. Cinxi checks the default voice SIM, then the default SMS SIM, then a single country shared by active SIMs. If Android hides the list, it can use the default SIM country. Without a reliable result, the region stays unknown. Opening or resuming Cinxi refreshes this value. Roaming does not change it. No GPS or IP lookup is used.
- The fixed +972 and 00972 rule precedes exceptions and pauses. For incoming calls grant Caller ID and spam screening plus Contacts access. For SMS and MMS select Cinxi as default SMS app. Matching messages delivered to Cinxi are retained without alerts in Blocked. The rule needs a visible international prefix. It cannot infer a withheld or spoofed identity.
- Tap the magnifying glass in Calls, Contacts or Messages to search across them. The results are limited previews. Message content follows your search preference. Archived, blocked, quarantined and binned threads are excluded. A call match opens the dialer.
- Settings → Privacy → Conversation bin holds whole conversations until restored or permanently erased. New messages in them remain hidden and silent. Restoring respects existing archive and block rules. This is a local folder, so other apps can still access the messages and clearing app data removes folder assignments. Individual message and contact deletion bypass the bin.
- Start a keyword rule with = for a whole word or phrase. For example, =win ignores window. The sample tester in Privacy supports the same syntax.
- Notification actions run on an IO dispatcher and keep the receiver active until completion. Unchanged list preferences no longer trigger redundant updates. Frequently displayed numbers are cached in process memory. Stutter still needs comparison on the target phone.

## Alpha 6 history

- Tunisia is the home numbering plan. A local number or +216 / 00216 number displays as 22 123 456. No home flag or country label is added. The full address remains available in the editor. Copying an ordinary local contact or call number includes +216. Dialing, SMS routing and the original text of messages are unchanged.
- The ≈ mark estimates the originally assigned carrier based on the prefix. Check the conversation header, contact details or a call. It cannot identify a ported line or a named SMS gateway. Some uncertain ranges have no label. Reference sources include the ITU Tunisia numbering plan https://www.itu.int/dms_pub/itu-t/oth/02/02/T02020000D50002PDFF.pdf and the INT numbering dossier https://www.intt.tn/fr/index.php?rub=265&srub=372.
- Foreign + and 00 numbers use offline numbering metadata and localized region names. Flags refer to the numbering plan, never real-time location or sender authentication. Special, ambiguous and unrecognized numbers can remain numeric. +972 has no flag or country name. No additional network permission or service is used. See THIRD_PARTY_PHONE.txt.
- The changes archive is relative to your Alpha 5 project root. Keep .git and any local build settings. This release has not been compiled or tested on a device here.

## Alpha 5

- Open a saved contact, then choose Merge contacts to pick another card or review a shared number. Compare both names and number counts. Android links the source records and marks the chosen structured name as preferred when available. Your accounts may resync records or change the displayed name. Back up contacts first. Account-specific fields remain on their original records. Local preferences tied to old IDs may need to be set again.
- Hold the profile button in Contacts. Save any changes and reopen Me to review shared numbers. Keeping Me adds phone numbers to the local profile. Keeping the Android card writes missing profile numbers to the first underlying account and copies the saved name to Me. Linked cards remain accessible. Only the separately confirmed delete action removes a whole Android contact, potentially across synced accounts. It never copies unique fields.
- Calls and Messages have a voicemail or folder icon beside settings. Clear the search text to show it.
- Settings → Privacy → Message keyword rules. One literal substring per line. Silent matches suppress the alert. Block moves the whole conversation, including a group thread, to Quarantine until you restore it. This does not add a permanent system block. Rules start empty and normally skip saved or unresolvable contacts. The sample tester checks phrases only. Existing system blocks, archived threads, contact restrictions, pause and exceptions still apply. Only SMS bodies and MMS plain text are checked. The app must receive the message to filter it.
- Privacy also shows channel status and main-window frame totals for this process. Refresh after navigating. A 32 ms threshold flags substantial delays, not all missed frames. These numbers cannot identify the cause. No telemetry is uploaded.
- Online icons are off by default. Enabling them requests /favicon.ico over HTTPS from a fixed set of public sites, without sending the address, message, contact name or a search query. Sites can see the request time and IP. No redirects. Successful icons are cached for 90 days and failed downloads for 30 days in private storage. Turning off the switch stops new requests. Existing photos win. Unsupported icons retain the normal fallback.
- A check in a profile means a local directory match only. Phone numbers and sender names can be spoofed. The directory never bypasses filtering. 21621 has no assigned identity. Message contents do not establish sender identity. The list is partial.
- Directory sources include https://www.gov.uk/foreign-travel-advice/tunisia/getting-help and https://www.interieur.gov.tn/actualite/3268 for emergency lines, https://www.ooredoo.tn/Personal/fr/nous-contacter and https://play.orange.tn/contact for mobile service, https://www.tunisietelecom.tn/ for telecom support, https://www.steg.com.tn/fr/centre-national-des-services-a-distance and https://www.sonede.com.tn/nous-contacter/ for utilities, https://www.poste.tn/ and https://www.tunisair.com/ for post and airline services. Local aliases and brand names are hints.

## Layout and contacts in Alpha 4

- Tap the arrow beside Call to collapse the keypad. Tap the keypad icon to restore it. Results scroll separately. Wide landscape windows use two panes.
- Search is at the top of Contacts, Calls and Messages. Tap the round profile button in Contacts for your profile or Settings. Hold it to edit your profile. Photo access depends on the chosen document remaining available on this device.
- In the editor, choose a category, enter a phonetic name or reveal extra fields. Unedited phonetic parts are retained. Changing the pronunciation stores it as a single phonetic given name. Category overrides stay local. Choose Custom in a phone type menu to enter a label. Cinxi writes the Android label and a per-number vCard extension for Cinxi imports. Other apps may ignore this extension.
- Navigation reads the initial tab asynchronously. Tab changes skip the full-screen animations. Compare repeated tab changes with the same contacts and build type on your phone. No frame timings were collected here.

## Using Cinxi

- The default tab order from the left is Dialer, Calls, Contacts, Messages. An explicitly saved launch preference still wins. Select Dialer in the default launch screen setting if needed.
- Use the profile button to add a name and separate phone fields. Alternatively, open a contact and select Add to my profile. Review the numbers before saving. Matching cards move out of the Contacts and dialer lists, even if starred. Long press the profile button to access linked cards. Remove a number from Me to undo the association. This does not edit Android contacts. Any card sharing a listed number will be grouped here. The profile itself stays local.
- In a contact’s settings, choose a calling SIM per number. For an unsaved number or a code such as `*100#`, type it into the dialer and tap the SIM icon next to backspace. Choose Use call settings to clear the override. Speed dials use the same rules. The matching logic assumes eight-digit domestic numbers are Tunisian and matches +216 and 00216 forms. These preferences affect calls and service codes. SMS retains its separate SIM controls. Android and the carrier ultimately handle service codes.
- Open Messages → Message folders for Archived, Blocked and Quarantine. Blocked takes precedence for whole threads with a blocked participant, including groups. Unblocking restores the previous folder. Unarchive moves an archived or quarantined thread back into the inbox. These folders hide conversations from ordinary browsing, pinned items, inbox search and forwarding suggestions. They do not encrypt messages or prevent access through a direct link, another app or a backup. Android may discard new blocked messages before delivery. The system block list must be accessible to Cinxi.
- Orange, Ooredoo and public services have distinct labels based on common names. These are visual hints, never identity verification. Use Service label on a contact to correct or remove a label. Manual labels are tied to local contact IDs. SIM preferences and labels are local.
- In a contact, tap Add note to append to the Android contact. Edit contact allows changes to existing notes. These notes may sync with the contact account. In Calls, open a row’s menu to add or edit its note. Saving an empty call note clears it. If calls are grouped, the row represents the displayed call. Turn off grouping to work on individual calls.
- Under Backup and restore, contact vCards include contact notes. Call-history JSON includes notes for selected calls. Both formats are readable, so store them privately. Existing backups without call notes remain readable. Importing skipped duplicate calls does not overwrite their notes. Older scratchpad notes use approximate call timestamps. Ambiguous matches may be omitted.
- Arabic and Latin display changes preserve the stored SMS body and dial string. Mixed text uses direction isolation for numbers and Latin tokens.

## Verification

Static XML, resource and shortcut checks are in scripts/check-source.py. Standalone Kotlin tests in scripts/CinxiChecks.kt compile alongside Cinxi.kt, HomeCountry.kt, KeywordMatcher.kt, CallingPlans.kt and NumberDisplay.kt from app/src/main/java/com/cinxi/app/core/utils. These checks do not build the Android app.

On the phone, use test contacts to check both SIM choices, Me and favorites, block and unblock a pinned conversation, search for an archived message, and export a test contact and call note. Check an Arabic SMS containing a Latin URL and a phone number. Use only familiar carrier codes since some codes can change service settings. No Android build or device test was performed for this release.
