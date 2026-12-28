"""Offline source checks. Requires Python 3.10+ and no third-party packages."""
from pathlib import Path
import re, xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
main=root/'app/src/main'
src=main/'java/com/sosauce/cinnamon'
res=main/'res'
xml=list((root/'app/src').rglob('*.xml'))
for p in xml: ET.parse(p)
names=[node.get('name') for node in ET.parse(res/'values/strings.xml').getroot().findall('string')]
assert len(names)==len(set(names))
for p in src.rglob('*.kt'):
 s=p.read_text()
 for k in re.findall(r'(?<!android\.)\bR\.string\.(\w+)',s):
  if k not in names: print('Review string reference',p.name,k)
 for k in re.findall(r'(?<!android\.)\bR\.drawable\.(\w+)',s):
  if not list((res/'drawable').glob(k+'.*')):print('Review drawable reference',p.name,k)
for variant,suffix in [('main',''),('debug','.debug'),('smooth','.debug')]:
 shortcuts=ET.parse(root/f'app/src/{variant}/res/xml/shortcuts.xml')
 for intent in shortcuts.iter('intent'):
  assert intent.get('{http://schemas.android.com/apk/res/android}targetPackage')=='com.sosauce.cinnamon.privacy'+suffix
for f in ['SmsReceiver','MmsReceiver']:
 s=(src/f'core/system/receivers/{f}.kt').read_text()
 assert s.index('quarantineThread') < s.index('sendOrAppendMessageNotification')
s=(src/'features/contacts/data/repository/ContactsRepository.kt').read_text()
for a in ['GIVEN','MIDDLE','FAMILY']:
 assert s.count('StructuredName.PHONETIC_'+a+'_NAME')==2
for k in ['FIRST','MIDDLE','LAST']:
 for f in ['ContactsImportRepository','ContactsBackupRepository']:
  assert 'X-PHONETIC-'+k+'-NAME' in (src/f'features/contacts/data/backup/{f}.kt').read_text()
print(len(xml),'XML documents,',len(names),'base strings. Source checks complete.')

# Regression checks for the source distribution.
for path in src.rglob('*.kt'):
    code = path.read_text()
    if re.search(r'\d+\.dp\b', code):
        assert re.search(r'import androidx\.compose\.ui\.unit\.(dp|\*)', code), path
manager = (src/'core/telephony/message/MessageNotificationManager.kt').read_text()
assert manager.count('notificationManager.notify(') == len(re.findall(r'notificationManager.notify\(\s*conversationId\(threadId\)',manager))
assert manager.index('if (appLockEnabled)') < manager.index('ShortcutManagerCompat.pushDynamicShortcut')
for receiver in ['SmsReceiver','MmsReceiver']:
    code = (src/f'core/system/receivers/{receiver}.kt').read_text()
    assert code.index('messageRule(context') < code.index('sendOrAppendMessageNotification')
    assert 'RuleResult.SILENT -> return@launch' in code and 'RuleResult.HIDE' in code
for receiver in ['ArchiveThreadReceiver','MarkAsReadReceiver','CopyOtpReceiver','DeleteMessageReceiver']:
    assert 'cancel("thread_$threadId", threadId.toInt())' in (src/f'core/system/receivers/{receiver}.kt').read_text()
icons = (src/'core/utils/SenderDirectory.kt').read_text()
assert 'connection.instanceFollowRedirects = false' in icons and 'failed.lastModified()' in icons
assert 'URL("https://" + host + "/favicon.ico")' in icons
print('Import, notification routing, rule order and icon cache checks passed.')

utils = src / 'core/utils'
plans = (utils / 'CallingPlans.kt').read_text()
assert 'package com.sosauce.cinnamon.core.utils' in plans
assert 'object CallingPlans' in plans and 'fun parse(' in plans
assert 'fun LocalNumberReview(' in (src / 'settings/LocalNumberReview.kt').read_text()
print('Number display and contact settings dependencies present.')

# Telecom delegates missed calls separately from ringing and ongoing calls.
ns = '{http://schemas.android.com/apk/res/android}'
manifest = ET.parse(main/'AndroidManifest.xml')
receivers = {r.get(ns+'name'): r for r in manifest.findall('application/receiver')}
missed = receivers['.core.system.receivers.MissedCallReceiver']
assert missed.get(ns+'exported') == 'true'
assert missed.get(ns+'permission') == 'android.permission.MODIFY_PHONE_STATE'
assert missed.find('intent-filter/action').get(ns+'name') == 'android.telecom.action.SHOW_MISSED_CALLS_NOTIFICATION'
assert receivers['.core.system.receivers.DismissMissedCalls'].get(ns+'exported') == 'false'
handler = (src/'core/system/receivers/MissedCallReceiver.kt').read_text()
assert 'count == 0' in handler and 'manager.cancel(CHANNEL, ID)' in handler
assert 'isDefaultDialerApp' in handler and 'Intent(c, MainActivity::class.java)' in handler
assert 'APP_LOCK_ENABLED' in handler and 'VISIBILITY_PRIVATE' in handler
assert 'MissedCalls.channel(this)' in (src/'app/CinnamonApplication.kt').read_text()
assert 'MissedCalls.OPEN' in (src/'app/navigation/Navigation.kt').read_text()
assert 'onNewIntent' in (src/'app/MainActivity.kt').read_text()
assert 'cinxi://thread/' in manager and 'threadOpen(threadId)' in manager
assert 'setContentIntent(contentIntent)' not in manager
print('Missed-call and thread notification source checks passed.')

# Alpha 16 notification entry points and safety boundaries
manifest=ET.parse(main/'AndroidManifest.xml')
android='{http://schemas.android.com/apk/res/android}'
receiver=next(x for x in manifest.iter('receiver') if x.get(android+'name','').endswith('.CarrierVoicemailReceiver'))
assert receiver.get(android+'permission')=='android.permission.MODIFY_PHONE_STATE'
assert any(a.get(android+'name')=='android.telephony.action.SHOW_VOICEMAIL_NOTIFICATION' for a in receiver.iter('action'))
alert=(src/'core/system/receivers/MoreAlerts.kt').read_text()
assert 'count == 0' in alert and 'if (refresh) builder.setSilent(true)' in alert
assert 'MoreAlerts.VOICE -> navigate(Screen.Voicemail)' in (src/'app/navigation/HandleIntents.kt').read_text()
for name in ['SmsSentReceiver','CuteMmsSentReceiver']:
 assert 'MoreAlerts.failure(' in (src/f'core/system/receivers/{name}.kt').read_text()
assert 'MoreAlerts.failure(' in (src/'core/system/workers/SendMessageWorker.kt').read_text()
memory=(src/'features/contacts/presentation/MemoryPanel.kt').read_text()
assert all(x not in memory for x in ('placeCall(', 'ACTION_CALL','TelecomManager','sendMessage('))
assert 'playing = clip != null' in memory and 'CreateDocument(' in memory
repo=(src/'features/phone/data/repository/VoicemailsRepository.kt').read_text()
assert repo.index('PrivateBook.isRestricted(')<repo.index('resolver.applyBatch(')
tile=(src/'core/system/services/PrivacyTile.kt').read_text()
assert 'prefs[Keys.CALL_BREAK] = Long.MAX_VALUE' in tile and 'prefs[Keys.FILTER_ENABLED] = ' not in tile
assert 'sendMessage(' not in (src/'settings/SimWatch.kt').read_text()
print('Alpha 16 route and safety source checks passed.')

sim=(src/'settings/SimWatch.kt').read_text()
assert 'rememberPreference(PreferencesKeys.SIM_ALERT,true)' in sim
assert 'it[PreferencesKeys.SIM_ALERT] != false' in sim
assert 'data.first()[PreferencesKeys.SIM_ALERT] == false' in sim
assert 'if (!access) return@collectLatest' in sim
guide=(src/'settings/Discover.kt').read_text()
assert guide.count('    Topic(')==5 and 'HorizontalPager(' in guide
report=(src/'settings/BlockReport.kt').read_text()
assert 'Role.RadioButton' in report and 'selectableGroup()' in report
assert 'putBoolean("notify",enabled).putBoolean("bursts",burstOnly)' in report
print('Alpha 17 SIM defaults, guide and alert selection source checks passed.')

# Alpha 18 source invariants. Runtime behaviour must also be tested separately.
def single(filename):
    path, = src.rglob(filename+'.kt')
    return path.read_text()
launcher=single('CallLauncher')
assert launcher.index('MemoryRouter.open') < launcher.index('telecomManager.placeCall(')
assert launcher.index('confirmation.awaitConfirmation') < launcher.index('PrivateBook.isRestricted(context,destination)') < launcher.index('telecomManager.placeCall(numberUri')
assert 'confirmation != null' in launcher[:launcher.index('MemoryRouter.open')]
assert 'sessions.tryEmit' in memory and 'ON_PAUSE' in memory
assert all(x not in memory for x in ('placeCall(', 'ACTION_CALL','sendMessage(', 'startActivity('))
notes=single('Notebook')
assert 'noBackupFilesDir' in notes and 'pattern.matches(entry.name)' in notes
assert 'sendMessage(' not in notes and 'SmsManager' not in notes
assert 'it.threadId.toString() !in hidden' in single('Starred')
assert 'parts.size < count' in single('DeliveryReportsReceiver')
assert 'if (it) addAttachmentsIfNotTooLarge' in single('ConversationBottomBar')
assert 'if (digits.isBlank()) state.recent else null' in single('DialerScreen')
print('Alpha 18 source checks passed for memorial routing, local notes, hidden stars, delivery, camera and dial suggestions.')

# Beta 1. Check the directory for collisions and guard the fallback path.
tn=single('SenderDirectory').split('private val global')[0]
numbers=re.findall(r'"([0-9]{8})"', tn)
assert len(numbers)==len(set(numbers))
assert {'71111300','71148888','71148000','81102525'} <= set(numbers)
call=single('CallScreen')
assert 'callUiState.displayName.isNullOrBlank() && callUiState.contactId == -1L' in call
assert 'publicCallLabel(callUiState.number)' in call and 'R.string.beta_match' in call
home=single('SettingsScreen').split('private fun SettingsHome(')[1].split('private data class PreferenceLink')[0]
for destination in ['Phone','Contacts','Messages','Navigation','LookAndFeel','Protection',
                    'Privacy','Gestures','Backup','Guide','Permissions']:
    assert home.count('backStack.add(SettingsScreens.'+destination+')') == 1
assert 'onClick = onReport' in home
print('Beta 1 settings routes and directory checks passed.',len(numbers),'unique full Tunisian numbers.')

# Beta 2. Exercise the literal typo patterns against synthetic messages.
rules=re.findall(r'Regex\("""(.*?)""", RegexOption.IGNORE_CASE\) to "(\w+)"',single('TypoCheck'))
assert len(rules)==4
for sample,expected in [('Kind retards, A','regards'),('PUBIC transport','public'),
    ('night shit starts at 8','shift'),('cover my shit tomorrow','shift'),
    ('shit',None),('pubic hair',None),('kind regards',None),('night shift',None),
    ('n3aytlek ghodwa',None),('public holiday',None),('a shitty morning',None)]:
    assert next((word for pattern,word in rules if re.search(pattern,sample,re.I)),None)==expected
bar=single('ConversationBottomBar')
assert 'R.string.ci9_to' not in bar and 'RecipientPicker(' in bar
assert 'rememberScrollSpin' not in bar and 'ScrollToBottomCookie(' in single('ConversationDetailsScreen')
assert bar.index('possibleTypo(')<bar.index('requiresConfirmation(')<bar.index('ConversationActions.ScheduleMessage(')
assert 'reviewedText = true' in bar
for key in ('B2_TAP','B2_BEEP'):
    assert key in single('SettingsPhone') and key in single('DialFeedback')
assert 'CallType.USER_ENDED -> R.drawable.block' in single('CallLogItem')
assert 'CallType.BLOCKED -> R.drawable.ic_screened' in single('CallLogItem')
print('Beta 2 phrase, review ordering, dial settings and call icon checks passed.')

# Beta 3 source and resource checks.
ns='{http://schemas.android.com/apk/res/android}'
app=ET.parse(main/'AndroidManifest.xml').getroot().find('application')
aliases=app.findall('activity-alias')
assert len(aliases)==2 and sum(x.get(ns+'enabled')=='true' for x in aliases)==1
for alias in aliases:
    assert alias.get(ns+'targetActivity')=='.app.MainActivity'
    assert any(x.get(ns+'name')=='android.intent.category.LAUNCHER' for x in alias.iter('category'))
    assert alias.find('meta-data').get(ns+'resource')=='@xml/shortcuts'
    assert (res/'mipmap-anydpi-v26'/(alias.get(ns+'icon').split('/')[-1]+'.xml')).exists()
bubble,=[x for x in app.findall('activity') if x.get(ns+'name')=='.app.BubbleActivity']
assert bubble.get(ns+'exported')=='false' and bubble.get(ns+'resizeableActivity')=='true'
for kind in ('launcher','bubble','tile'):
    for mode in ('on','off'):
        icon=ET.parse(res/'drawable'/f'ci_{kind}_{mode}.xml').getroot()
        parts={p.get(ns+'name') for p in icon.iter('path')}
        assert ('shush' in parts)==(mode=='on') and ('receiver' in parts)==(kind=='launcher')
assert 'https://github.com/reonxi/cinxi' in single('SettingsScreen')
assert manager.index('if (appLockEnabled)')<manager.index('FloatingMessages.metadata')
assert manager.count('.setBubbleMetadata(bubble)')==2
for guard in ('FLAG_SECURE','Keys.BIN_THREADS','Keys.QUARANTINE','INTERRUPTION_FILTER_ALL','isKeyguardLocked','LineTypes.fixed','isRestricted','setAutoExpandBubble(false)'):
    assert guard in single('FloatingMessages')
print('Beta 3 icon pairs, launcher aliases, credit link and bubble guards checked.')

# Beta 4 source invariants
assert 'HIDDEN_CALLS' not in tile and 'R.string.privacy_tile' in tile
assert 'rememberPreference(PreferencesKeys.HIDDEN_CALLS, 1)' in single('ContactProtectionSettings')
service = single('CallService')
hidden = service.split('private fun hiddenRinging')[1].split('private fun launchCallActivity')[0]
for marker in ('PRESENTATION_RESTRICTED', 'PROPERTY_EMERGENCY_CALLBACK_MODE', 'Call.STATE_RINGING', 'PreferencesKeys.HIDDEN_CALLS] ?: 1', 'if (mode == 0) return false', 'silenceRinger()', 'mode == 2 && hiddenRinging(call)'):
    assert marker in hidden
assert 'CALL_BREAK' not in hidden and 'FILTER_PAUSE' not in hidden
assert 'hiddenQuiet ||' in single('CallNotificationManager')
assert 'CINXI_PALETTE, true' in single('Theme') and 'rememberSeedColor(isDark = isDark)' in single('Theme')
assert 'ICON_COUNTS, true' in single('SettingsLookAndFeel')
assert manager.count('.countIncoming(count, counts)') == 3 and 'EXTRA_INCOMING_COUNT' in manager
assert '.setNumber(if (counts) total else 0)' in single('MissedCallReceiver')
print('Beta 4 tile independence, hidden call guards, palette and notification count paths checked.')

row = single('CallLogItem')
assert 'callLog.sim?.name' in row and 'networkName' not in row
assert 'R.drawable.ci_tile_on' in row and '0xFF9082FF' in row and 'ScreeningMark.DECLINED' in row
assert 'CallMarks.save' in single('CallService') and 'CallMarks.save' in single('CallScreeningService')
repo = single('CallLogsRepository')
assert 'account == cursor.getString(columns.subId)' in repo and 'screening(time,type) == screening(next,type)' in repo
assert 'searchSelection(query)' in single('CallLogsViewModel') and 'CallQuery.parse(input)' in repo
assert '0xFF9082FF' in single('CinxiStyle') and '#9082FF' in (res/'values/ic_launcher_background.xml').read_text()
print('Beta 5 checks passed for SIM labels, screening marks, grouping, call search wiring and violet theme.')

# Beta 6
assert 'CallType.REJECTED -> R.drawable.block' in row
assert 'ci11_hangup' not in row
assert 'github.com/reonxi/cinxi/issues' in single('SettingsScreen')
assert 'if (expanded) info.retained' in single('ContactChannels')
types = single('EditContactScreen').split('private val PhoneTypes = listOf(')[1].split(')')[0]
assert types.strip().endswith('TYPE_CUSTOM') and types.strip().splitlines()[0].endswith('TYPE_MOBILE,')
assert 'guard.awaitConfirmation(number, label)' in launcher
assert launcher.index('guard.awaitConfirmation') < launcher.index('telecomManager.handleMmi') < launcher.index('telecomManager.placeCall(serviceCode')
assert 'number.isServiceCode()' not in launcher
assert '&& !dial.incomplete' in single('DialerScreen')
assert 'PRIVATE_CHATS' in manager and 'PRIVATE_CHATS' in single('FloatingMessages')
assert 'privateChat' in manager and 'VISIBILITY_SECRET' in manager
assert 'favoriteThreads' in single('ConversationsRepository') and 'priority = stars' in single('ConversationsViewModel')
assert 'messageServices(body)' in single('ConversationDetailsScreen')
assert 'PrivateBook.isFormer' in single('CallScreen')
assert 'SimNames.label(context,id,auto)' in single('SimsRepository')
print('Beta 6 inbox, privacy, former numbers, SIM names, code confirmation and call icons checked.')

# Beta 7
assert 'Screen.Dialer(), Screen.Calls, Screen.Conversations, Screen.Contacts' in single('MainSearchbar')
assert 'rememberTabCounts' in single('ScreenSelection') and 'PRIVATE_CHATS' in single('TabCounts')
assert 'guardDial' in launcher and 'confirmation ?: return LaunchCallResult.Failed' in launcher
assert 'guard.awaitConfirmation' in launcher and 'GUARD_DIAL' in single('DialerScreen')
assert 'size = 68.dp' in single('FavoriteContact')
assert 'getSketchbookBitmap()' in single('SketchShelf') and 'addAttachmentsIfNotTooLarge(listOf(uri))' in single('ConversationBottomBar')
assert 'io.getstream:sketchbook' in (root/'gradle/libs.versions.toml').read_text()
assert 'Intent.ACTION_INSERT' in single('MessageCards') and 'CalendarContract.Events.CONTENT_URI' in single('MessageCards')
assert 'endpointIdentificationAlgorithm = "HTTPS"' in single('SiteInfo')
assert 'addresses.any { !publicAddress(it) }' in single('SiteInfo')
assert 'LocalPreviews provides loadSites' in single('ConversationDetailsScreen')
assert 'differentPeer' in single('ConversationBottomBar') and 'singleOrNull' in single('ChatTools')
assert 'X-ABLabel' in single('ContactsImportRepository') and 'X-ABLabel' in single('ContactsBackupRepository')
print('Beta 7 navigation, dial guard, sketches, event drafts, preview guards, replies and VCF source checks passed.')

# Beta 8
detail8 = single('ConversationDetailsScreen')
assert 'verticalArrangement = Arrangement.Top' in detail8 and 'options != null' in detail8
assert 'copy(service)' not in detail8 and 'navigate(Screen.Dialer(service))' in detail8
assert 'backgroundColor = Color.Transparent' in single('SketchShelf') and 'b8_hide' in single('SketchShelf')
assert 'garena' not in single('SenderDirectory').lower()
assert 'b8_delete' in single('DeleteConversationsDialog')
assert 'card?.image' in single('MessageCards') and 'host.equals(u.host,true)' in single('SiteInfo')
assert 'isDefaultDialerApp' in single('SeenActions') and 'isDefaultSmsApp' in single('SeenActions')
assert 'postTime <= now' in single('SeenActions') and 'now/1000L' in single('SeenActions')
print('Beta 8 chat, sender labels, code actions, previews and seen controls checked.')

# Beta 9
tabs9 = single('ScreenSelection')
assert 'SeenActions(calls)' in tabs9 and 'onLongClick =' in tabs9
assert 'SeenActions(' not in single('SettingsScreen')
assert 'floatingActionButton =' in single('ConversationsScreen') and 'fab()' not in single('MainSearchbar')
assert 'PreferencesKeys.PREVIEWS,false' in single('SettingsMessages')
assert 'PreferencesKeys.PREVIEWS) == true' in detail8 and 'LocalManualSites' in detail8
assert 'b9_load' in detail8 and 'b7_preview_hint' in single('SettingsMessages')
assert 'b7_preview_warning' not in single('MessageCards') + single('ChatTools')
assert 'setEraseMode(' in single('SketchShelf') and 'b7_shelf' not in single('SketchShelf')
assert 'viewportEndOffset - row.offset - row.size' in single('InkPosition')
assert 'ink.hidden' in single('InkPosition') and 'inkHold' in detail8
assert 'BirthdayChip(state)' in detail8 and 'if (favorite) 7L else 2L' in single('MessageCards')
assert single('SettingsBackup').count('showContactsDialog = true') == 1
assert single('SettingsBackup').count('contactsImportPicker.launch') == 1
print('Beta 9 tab actions, chat drawings, previews, calendar, floating buttons and VCF paths checked.')
