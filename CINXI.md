# Cinxi Alpha 4

This personal fork continues Cinnamon Privacy Alpha 2. The original GPL license and upstream credits are included. Changes were made with AI assistance.

## Update the existing installation

1. Back up important data first. Keep the current app installed.
2. Extract this archive to a new folder. Open the Cinxi folder containing settings.gradle.kts in Android Studio.
3. Sync using compile SDK 37.2. This release selects Android Gradle plugin 9.4.0 for the Studio version that reported that limit. The Gradle wrapper is unchanged.
4. Use the same build variant and signing key as your working build. For a normal Android Studio debug build, use the same Windows user and PC, select your phone and press Shift + F10. The application ID remains com.sosauce.cinnamon.privacy with the usual .debug suffix for debug builds. If Android reports a signature mismatch, stop and locate the old signing key. Uninstalling can erase local data.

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

Static XML, resource and shortcut checks are in scripts/check-source.py. Standalone Kotlin tests in scripts/CinxiChecks.kt compile alongside app/src/main/java/com/sosauce/cinnamon/core/utils/Cinxi.kt. These checks do not build the Android app.

On the phone, use test contacts to check both SIM choices, Me and favorites, block and unblock a pinned conversation, search for an archived message, and export a test contact and call note. Check an Arabic SMS containing a Latin URL and a phone number. Use only familiar carrier codes since some codes can change service settings. No Android build or device test was performed for this release.
