# Cinxi Alpha 7

This personal fork continues Cinnamon Privacy Alpha 2. The original GPL license and upstream credits are included. Changes were made with AI assistance.

## Update the existing installation

1. Back up important data first. Keep the current app installed.
2. Extract this archive to a new folder. Open the Cinxi folder containing settings.gradle.kts in Android Studio.
3. Sync using compile SDK 37.2. This release selects Android Gradle plugin 9.4.0 for the Studio version that reported that limit. The Gradle wrapper is unchanged.
4. Use the same build variant and signing key as your working build. For a normal Android Studio debug build, use the same Windows user and PC, select your phone and press Shift + F10. The application ID remains com.sosauce.cinnamon.privacy with the usual .debug suffix for debug builds. If Android reports a signature mismatch, stop and locate the old signing key. Uninstalling can erase local data.

## Alpha 7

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
