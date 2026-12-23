# Cinxi Alpha 10

This personal fork continues Cinnamon Privacy Alpha 2. The original GPL license and upstream credits are included. Changes were made with AI assistance.

## Update the existing installation

1. Back up important data first. Keep the current app installed.
2. Extract this archive to a new folder. Open the Cinxi folder containing settings.gradle.kts in Android Studio.
3. Sync using compile SDK 37.2. This release selects Android Gradle plugin 9.4.0 for the Studio version that reported that limit. The Gradle wrapper is unchanged.
4. Use the same build variant and signing key as your working build. For a normal Android Studio debug build, use the same Windows user and PC, select your phone and press Shift + F10. The application ID remains com.sosauce.cinnamon.privacy with the usual .debug suffix for debug builds. If Android reports a signature mismatch, stop and locate the old signing key. Uninstalling can erase local data.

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
- In Phone → Ringtone editor, select up to 30 seconds. Release the fade slider to hear the join, tap Check loop to repeat it, or play the whole clip once. Preview uses media volume.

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
- In Phone, review the default sound, ringer mode and volume. On Android 10+ choose an audio file, trim 1–45 seconds, set the crossfade to zero or up to three seconds, preview the loop, then save it. The rendered WAV is in Ringtones/Cinxi. Grant Modify system settings only to apply it directly. Otherwise pick it in phone settings.
- Preview uses media volume even in silent mode. Android controls ringing. SIM choices, contact overrides and Do Not Disturb may change the result. A ringtone preference stored solely on a Cinxi card cannot force Android to use it.
- Test incoming calls while unlocked and locked. Android chooses the banner or full-screen notification. Check notification and full-screen permissions, default phone and SMS roles, and caller ID and spam screening. Test a known and unknown caller separately.
- In Calls, open a saved contact and edit it. Recheck the entry after saving. The app caches contact lookups and invalidates them on edits. Backup shows app, data and cache sizes. Recheck frame times in Diagnostics on your own phone.

## Earlier release notes

### Alpha 7

For an existing Alpha 5, 6 or 7 checkout with the cumulative repair archive, extract the changes archive at the root next to settings.gradle.kts. Keep .git, local.properties and your existing signing configuration. Use the full archive for a fresh checkout.

- Settings → Contacts displays the home SIM country. Cinxi checks the default voice SIM, then the default SMS SIM, then a single country shared by active SIMs. If Android hides the list, it can use the default SIM country. Without a reliable result, the region stays unknown. Opening or resuming Cinxi refreshes this value. Roaming does not change it. No GPS or IP lookup is used.
- Tunisian local formatting and the bulk +216 conversion tool require a Tunisian home SIM. Other home regions use Android international formatting for recognized new local numbers. Existing contacts remain unchanged until edited.
- The fixed +972 and 00972 rule precedes exceptions and pauses. For incoming calls grant Caller ID and spam screening plus Contacts access. For SMS and MMS select Cinxi as default SMS app. Matching messages delivered to Cinxi are retained without alerts in Blocked. The rule needs a visible international prefix. It cannot infer a withheld or spoofed identity.
- Tap the magnifying glass in Calls, Contacts or Messages to search across them. The results are limited previews. Message content follows your search preference. Archived, blocked, quarantined and binned threads are excluded. A call match opens the dialer.
- Settings → Privacy → Conversation bin holds whole conversations until restored or permanently erased. New messages in them remain hidden and silent. Restoring respects existing archive and block rules. This is a local folder, so other apps can still access the messages and clearing app data removes folder assignments. Individual message and contact deletion bypass the bin.
- Start a keyword rule with = for a whole word or phrase. For example, =win ignores window. The sample tester in Privacy supports the same syntax.
- Notification actions run on an IO dispatcher and keep the receiver active until completion. Unchanged list preferences no longer trigger redundant updates. Frequently displayed numbers are cached in process memory. Stutter still needs comparison on the target phone.

## Alpha 6 history

- Tunisia is the home numbering plan. A local number or +216 / 00216 number displays as 22 123 456. No home flag or country label is added. The full address remains available in the editor. Copying an ordinary local contact or call number includes +216. Dialing, SMS routing and the original text of messages are unchanged.
- Newly entered ordinary eight-digit local numbers are saved with +216. Include a foreign prefix when entering foreign numbers. Existing unedited rows, short codes, USSD, extensions, imports and backups are left alone. To convert existing rows, go to Settings → Contacts → Review numbers for +216. Review up to 100 selected rows at a time and confirm. Only choose known local lines. Back up first because edits can sync to your contact accounts.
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
- A check in a profile means a local directory match only. Phone numbers and sender names can be spoofed. The directory never bypasses filtering. 21621 alone has no assigned identity. A Free Fire or Garena snippet can suggest a possible match. The list is partial.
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

Static XML, resource and shortcut checks are in scripts/check-source.py. Standalone Kotlin tests in scripts/CinxiChecks.kt compile alongside Cinxi.kt, HomeCountry.kt, KeywordMatcher.kt, CallingPlans.kt and NumberDisplay.kt from app/src/main/java/com/sosauce/cinnamon/core/utils. These checks do not build the Android app.

On the phone, use test contacts to check both SIM choices, Me and favorites, block and unblock a pinned conversation, search for an archived message, and export a test contact and call note. Check an Arabic SMS containing a Latin URL and a phone number. Use only familiar carrier codes since some codes can change service settings. No Android build or device test was performed for this release.
