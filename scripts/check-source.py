"""Offline source checks. Requires Python 3.10+ and no third-party packages."""
from pathlib import Path
import re, xml.etree.ElementTree as ET
root=Path(__file__).resolve().parents[1]
main=root/'app/src/main'
src=main/'java/com/cinxi/app'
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
  assert intent.get('{http://schemas.android.com/apk/res/android}targetClass')=='com.cinxi.app.app.MainActivity'
  assert intent.get('{http://schemas.android.com/apk/res/android}targetPackage')=='com.cinxi.app'+suffix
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
assert 'package com.cinxi.app.core.utils' in plans
assert 'object CallingPlans' in plans and 'fun parse(' in plans
assert 'fun normalizeLocalBook(' in (src / 'settings/LocalNumberReview.kt').read_text()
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
assert 'MissedCalls.channel(this)' in (src/'app/CinxiApplication.kt').read_text()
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
assert guide.count('    Topic(')==8 and 'BatteryReview()' in guide and 'CallAlertChecks(fullScreen,guide = true)' in guide and 'HorizontalPager(' in guide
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
                    'Privacy','Backup','Guide','Permissions']:
    assert home.count('backStack.add(SettingsScreens.'+destination+')') == 1
assert 'onClick = onReport' in home
assert 'backStack.add(SettingsScreens.Gestures)' not in home
assert 'SettingsPhone(); IncomingOptions(); GestureSettings()' in single('SettingsScreen')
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
assert 'CallType.USER_ENDED -> R.drawable.call_missed' in single('CallLogItem')
assert 'CallType.BLOCKED -> R.drawable.block' in single('CallLogItem')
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
assert 'callLog.sim?.slot' in row and 'networkName' not in row
assert 'R.drawable.ci_tile_on' in row and '0xFF9082FF' in row and 'ScreeningMark.DECLINED' in row
assert 'CallMarks.save' in single('CallService') and 'CallMarks.save' in single('CallScreeningService')
repo = single('CallLogsRepository')
assert 'account == cursor.getString(columns.subId)' in repo and 'screening(time,type) == screening(next,type)' in repo
assert 'searchSelection(query)' in single('CallLogsViewModel') and 'CallQuery.parse(input)' in repo
assert '0xFF9082FF' in single('CinxiStyle') and '#9082FF' in (res/'values/ic_launcher_background.xml').read_text()
print('Beta 5 checks passed for SIM labels, screening marks, grouping, call search wiring and violet theme.')

# Beta 6
assert 'CallType.REJECTED -> R.drawable.call_missed' in row
assert 'ci11_hangup' not in row
assert 'github.com/reonxi/cinxi/issues' not in single('SettingsScreen')
assert 'former = if (memory) emptyList() else channels?.retained.orEmpty()' in single('ContactDetailsScreen') and 'personal || expanded' in single('ContactInfos')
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
assert 'copy(service)' in detail8 and 'navigate(Screen.Dialer(service))' in detail8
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

# Beta 10
lines = single('LineChecks')
assert 'PhoneNumberUtil.PhoneNumberFormat.E164' in lines and 'isValidNumber' in lines
assert 'missing(8-local.length)' in lines and 'ten_duplicate' in lines and 'ten_exists' in lines
assert 'normalizeLocalBook' in single('MainActivity')
assert 'ci_launcher_off_adaptive' in (res/'drawable/icon_splash.xml').read_text()
assert (res/'drawable/app_icon.xml').read_bytes()==(res/'drawable/ci_launcher_off.xml').read_bytes()
assert 'LoopView(' in single('RingtoneSettings') and 'Slider(' not in single('RingtoneSettings')
assert 'book.pages.size < 3' in single('FlipEditor')
assert 'CallLauncher' not in single('MiniGames') and 'ACTION_CALL' not in single('MiniGames')
assert 'APP_LOCK_ENABLED' in single('QuickWidget')
print('Beta 10 number checks, branding, ringtone editor, sketch limits, game and widget wiring checked.')

# Beta 11. Check the actual dispatch table and both reservation points.
routes = single("SpecialSequence")
targets = dict(re.findall(r'"([*#0-9]+)" -> (-?[0-9]+)',routes))
assert targets == {"*#24694":"-1","*#24694*1":"0","*#24694*2":"1","*#24694*3":"2","*#24694*4":"3"}
assert "if (!implied && !code.endsWith('#')) return null" in routes
dial = single('DialerScreen')
assert 'if (!restricted && special == true && number == "#")' in dial
assert dial.index('sequenceTarget(entered,true)') < dial.index('serviceDial(entered')
assert 'if (!restricted && !reserved && textFieldState.text.isNotBlank())' in dial
dispatch = single('CallLauncher')
assert dispatch.index('sequenceTarget(entered,implied = true)') < dispatch.index('if (reserved) return') < dispatch.index('serviceDial(number,guardDial)') < dispatch.index('telecomManager.handleMmi(')
assert 'SPECIAL_DIAL] != false' in dispatch and 'SPECIAL_DIAL,true' in single("SettingsPhone")
assert 'FlipEditor' not in single('MiniGames') and 'R.string.ten_games' not in single('SettingsScreen')
assert '++taps >= 3' in single('SettingsScreen')
assert 'editPage(null,true)' in notes and 'editPage(note)' in notes
assert 'onion' not in single('FlipEditor').split('private fun readBook')[0]
assert 'delay(book.interval.toLong())' in single('FlipEditor')
print("Beta 11 shortcut table, guard ordering, triple tap and Notes wiring checked.")

# Beta 12
games = single("MiniGames")
assert "AlertDialog" not in games and "LongClickButton(" not in games
assert dial.count("LongClickButton(") == 1
assert "onLongClick = if (pad == null) onLongClick else null" in dial
assert dial.index("pad.press(digit)") < dial.index("return@tap") < dial.index("val shortcut =")
assert "if (gameActions != null) gameActions() else" in single("AdaptiveDialer")
assert "IconButton(onClick = close" in games and "pad.wrong != -1" in games
assert "ci_bubble_on else R.drawable.ci_bubble_off" in single("DialCat")
assert "requestGames.value = true" in single("Navigation")
assert "onGames()" in single("SettingsScreen")
assert "DialCat" not in single("Dialpad")
print("Beta 12 shared keypad, exit, speed dial guard, cat and About route checked.")

# Beta 13
ink = single('FlipEditor')
assert 'FlipEditor(wall,wall = true' in notes and 'NoteInk(wall,' not in notes
assert 'InkLayer(wall,' in notes and 'ten_wall_tab' not in notes and 'if (searching)' in notes
assert 'if (wall) persist(adjusted)' in ink and 'inkQueue.submit' in ink
assert 'book.pages + listOf(emptyList<List<Offset>>())' in ink
assert 'onLongClick' not in ink and 'ten_next' in ink and 'ten_play' in ink
assert 'expandLegacyWall(ratio)' in ink and 'orderedArchive' in notes
print('Beta 13 wall, saved aspect ratio, archive order and frame controls checked.')

# Beta 14
assert 'if (!menu) start()' in games and 'pad.press(digit)' in dial
assert 'LazyVerticalStaggeredGrid' in notes and 'MixedPage(page' in notes
assert 'verticalItemSpacing = 10.dp' in notes and 'StaggeredGridItemSpan.FullLine' in notes
assert 'R.drawable.ci_note_width' in single('NoteObjects') and 'R.drawable.ci_note_move' in single('NoteObjects')
assert 'if(ime || contains("text",root))' not in notes and 'keyboard?.hide()' in notes
assert 'note|file|ink|cover|voice|overlay|photo' in notes
assert 'listOf("note","file","ink","cover","voice","overlay","photo")' in notes
assert 'changed.save()' in notes and 'rollback.renameTo(live)' in notes
assert 'inkHeight + 8f' not in notes and 'overlay.bottomDp' not in notes and 'CaptionBox(' in notes
assert 'under = if (sheet == "overlay")' in notes and 'under?.invoke()' in ink
assert 'if (book.pages.size > 1) Surface' in ink and 'overlay.animated || legacyInk.animated' in notes
print('Beta 14 game entry, note layers, rollback, layout and archive wiring checked.')

# Beta 15
assert 'RECORD_SOUND_ACTION' not in notes and 'MediaRecorder()' in single('NoteMedia')
assert 'overlay.Draw(' in notes and 'appendFrame = append' in notes
assert 'clipPath(outline' in single('NoteMedia') and 'File(dir,deleting).delete()' in notes
assert 'page.adjust(pick' in ink and 'hitAt(start)' in ink and 'optJSONArray("styles")' in ink
assert 'ten_pick_game' not in games and 'deadline -= 2000L' in games
assert 'if (!added) return@LaunchedEffect' in single('DialCat')
assert 'detectDragGestures' in single('LoopView') and 'setSpeed' in single('RingtoneSettings')
assert 'CuteNavigationButton(' not in single('VoicemailScreen')
print('Beta 15 note, game, ringtone and voicemail source wiring checked.')

assert 'MemoryThreads.allow(' in single('MessagesRepository')
assert 'MemoryThreads.allowRow(' in single('MessagesRepository')
assert 'lastPosted' in single('MissedCallReceiver')
assert 'val animated get() = book?.playable() == true' in single('FlipEditor')
print('Beta 16 memorial, alert and animation checks passed')

assert "pages.count { frame -> frame.any { it.isNotEmpty() } } >= 2" in ink
assert "if (book.playable()) IconButton" in ink
assert "if((!ime || recording) && !cutting && !contextBar" in notes and "title=title,photoPos=main" in notes
assert "onLongClick=toggle" in memory and "menuOpen" not in memory
assert "continueList" in notes and "trackWord" in notes
assert "pieceMask" in single("NoteMedia") and "scrap=main" in notes
print("Beta 17 Notes, cutting, gesture and playback wiring checked.")

for field in ("photoPos", "scrap", "sound", "title", "typeRuns", "link"):
    assert '.put("' + field + '"' in notes
    assert '"' + field + '"' in notes.split('private fun readNote',1)[1].split('private fun archive',1)[0]

media = single("NoteMedia")
assert "VoiceButton(quickVoice" in notes and "VoiceCard(note.dir,wallPlayer==note.id" in notes
assert "maxAmplitude" in media and "elapsedRealtime()" in media
assert "hover=hitAt(it)" in notes and "bind(clip.id,hover)" in notes and "wordRange(text)" in notes
assert "R.string.ten_invert" not in notes and "R.string.ten_trim17" not in notes
assert "onLongClick={ startCut(true) }" in notes and "finish={cutDraft=it}" in notes and "onClick={ split(cutDraft) }" in notes
assert "PathEffect.dashPathEffect" in media and "pieceMask" in media
print("Beta 18 quick voice, recording meter, drag targets and two-piece cuts wired.")

# Keep the offline notices and README artwork synchronized with their sources.
assets=main/'assets/licenses'
for doc,asset in [('NOTICE','notice.txt'),('LICENSE','cinxi.txt'),('THIRD_PARTY_PHONE.txt','phone.txt')]:
    assert (root/doc).read_text()==(assets/asset).read_text()
assert (assets/'sketchbook.txt').is_file()
readme=(root/'README.md').read_text()
for icon,android in [('cinxi','launcher_off'),('quiet','tile_on'),('messages','bubble_off'),('screening','launcher_on')]:
    path=f'icons/{icon}.svg'
    assert path in readme
    svg=ET.parse(root/path).findall('{http://www.w3.org/2000/svg}path')
    vector=ET.parse(res/f'drawable/ci_{android}.xml').findall('path')
    assert svg and [p.get('d') for p in svg]==[p.get('{http://schemas.android.com/apk/res/android}pathData') for p in vector]
assert 'github.com/reonxi/cinxi/releases' not in single('SettingsScreen')
print('Beta 19 offline license copies, README icons and release link checked.')

# Beta 20
voice_card = single('VoiceCard')
assert 'if (note.recordingOnly) {' in notes and 'VoiceCard(note.dir,wallPlayer==note.id,revision,clip)' in notes
assert 'file.absolutePath' in voice_card and 'MediaCodec.createDecoderByType' in voice_card
assert 'currentPosition' in voice_card and 'seekTo(position)' in voice_card
assert 'notice.txt' in single('SettingsScreen') and '(NOTICE)' in readme
assert (root/'LICENSE').read_text().lstrip().startswith('GNU GENERAL PUBLIC LICENSE')
print('Beta 20 recording-only cards and separate Cinxi notices checked.')

# Beta 21
assert 'ten_movebar' not in ink and 'R.drawable.notes_add_frame' in ink and 'R.drawable.notes_add_frame' in notes
assert '!wall && data.optBoolean("wobble")' in ink and ink.count('readBook(file, wall)') == 3 and 'fun validateNoteDrawing(' in ink
assert 'style.kind == 3' in ink and 'Text(if(active || position' not in voice_card
assert 'onLongClickLabel=stringResource(R.string.voice_rate21)' in voice_card
print('Beta 21 wall brush, frame controls and recording card source checks passed.')

# Beta 22
objects=single('NoteObjects')
palette=single('NoteColors')
styles=single('NoteType')
assert 'clips=clips.toList()' in notes and 'json.readClips(dir)' in notes
assert 'clips.map { it.id }' in notes.split('private fun Note.archiveParts()',1)[1].split('private fun Note.inventory',1)[0] and 'note.clips.map { it.id }' in notes
assert 'ids.add(id)' in objects and 'voice_[a-f0-9]{32}' in objects
archive_path=re.search(r'val pattern = Regex\("([^"]+)"\)',notes)[1]
folder='12345678-1234-1234-1234-123456789abc/'
for path in ['voice','voice_'+'a'*32,'note','ink','overlay','file']:
    assert re.fullmatch(archive_path,folder+path)
for path in ['../voice','voice_','voice_../photo','voice_'+'a'*33,'voice/child','/note']:
    assert not re.fullmatch(archive_path,folder+path)
assert 'viewConfiguration.longPressTimeoutMillis' in objects
assert 'if(!pickerVisible) return' in palette and 'heightIn(max=320.dp)' in palette
assert 'QuickColors(' in single('BrushPicker') and 'QuickColors(' in styles and 'listEdits' not in styles
assert 'val simple = trigger == CallTrigger.EXPLICIT' in launcher
simple=re.search(r'val simple = .*?number.matches\(Regex\("""(.*?)"""',launcher,re.S)[1]
assert re.fullmatch(simple,'*121#')
assert not any(re.fullmatch(simple,s) for s in ['#121#','*121*2#','*121*2*3#','*#06#','*121*','**21#'])
print('Beta 22 clip storage, archive paths, gestures, palette and dial matching checked.')

# The locked surface shares the keypad but never instantiates the owner contact pager.
restricted = single('Guest').split('internal fun RestrictedDialer(')[1]
assert 'DialerScreen(' in restricted and 'contacts=null' in restricted
assert 'DialerViewModel' not in restricted and 'lockedResults=shortcuts' in restricted
assert 'if (!restricted && openGames)' in dial
assert '!restricted && special == true && target != null' in dial
assert 'if(restricted) null else number.toIntOrNull()' in dial
assert dial.index('lockedResults()') < dial.index('contactsList(')
assert 'if(restricted) (0 to 0) else rememberTabCounts' in single('ScreenSelection')
assert 'val canMark = !restricted &&' in single('ScreenSelection')
assert 'selected?.sms==true' in restricted and 'lock.isLocked.value && messages.sendMessage' in restricted
assert 'R.drawable.ci_tile_on else R.drawable.ci_tile_off' in single('PinEntry')
assert 'FLAG_SECURE' not in single('AppLockGate')
print('Locked navigation, guest messaging and game guards checked.')

for screen in ('ConversationsScreen','ArchivedConversationsScreen'):
    assert 'rememberSweetSelectState<Long>()' in single(screen)
for screen in ('ConversationDetailsScreen','VoicemailScreen','CallLogsScreen','ContactsScreen'):
    assert 'memorySelection { rememberSweetSelectState<' in single(screen)
assert 'LocalSaveableStateRegistry provides null' in single('SelectedBarSurface')
assert 'callUiState.outgoing' in call and 'emergencyTitle(callUiState.number)' in call
assert 'fields.removeAt(i)' in single('ContactProtectionSettings')
print('Selection, emergency labels and rule fields checked.')

# Patch 73. All three lists share display metrics, with an independent dialer.
for row in ['ContactListItem','Conversation','CallLogItem']:
    assert 'listNameStyle(' in single(row)
for screen in ['ContactsScreen','ConversationsScreen','CallLogsScreen']:
    assert 'SizedList {' in single(screen)
assert 'allMatching = viewModel::allMatching' in single('Navigation')
assert 'DeviceChecks()' not in single('SettingsPrivacy')
assert 'contactClipboard(number.number)' in single('ContactInfos')
assert 'nanpRegion(national.take(3))' in single('NumberDisplay')
print('Shared list styles, selection, copy and country wiring checked.')

# Only the Contacts screen needs Select all. Shared list renderers have no selection callback.
contacts73 = single('ContactsScreen')
assert 'allMatching = allMatching' in contacts73
assert 'allMatching' not in contacts73.split('fun LazyListScope.contactsList(',1)[1]

# beta.22.75
assert 'allMatching = viewModel::allMatching' in single('Navigation')
assert 'allMatching = allMatching' in single('ContactsScreen')
assert 'val MESSAGE_PINS' in single('DataStore')
assert 'PreferencesKeys.STARS' not in single('UserPreferences').split('val starredThreads =')[1].split('val pinnedConversations')[0]
assert 'rememberAuthenticationLauncher' in single('AppLockScreen') and 'ACTION_APPLICATION_DETAILS_SETTINGS' not in single('AppLockScreen')
assert 'AuthenticationResult.Success' in single('SettingsPrivacy')
assert 'moving = draft' in ink and 'draft.eraseAt' in ink and 'pen.kind >= 4' in ink
assert 'marks.edited' in notes and 'photoFiles() + clips.map' in notes and 'note.photoFiles()' in notes
assert 'AlarmClock.ACTION_SET_ALARM' in single('NoteAlarms') and 'stamps=json.readStamps()' in notes
assert 'zoned.toLocalDateTime() == chosen' in single('ScheduleMessageDialog')
assert 'timePickerState.hour >= localTime.hour' not in single('ScheduleMessageDialog')
print('Beta 22.75 source wiring checked.')

location = single('NoteLocation')
permissions = {p.get('{http://schemas.android.com/apk/res/android}name') for p in ET.parse(main/'AndroidManifest.xml').findall('uses-permission')}
assert 'android.permission.ACCESS_COARSE_LOCATION' in permissions
assert not permissions.intersection({'android.permission.ACCESS_BACKGROUND_LOCATION', 'android.permission.ACCESS_FINE_LOCATION'})
assert 'NoteLocation(value, ::edit)' in notes and 'replaceRange(token.range, label)' in location
assert 'signal.cancel()' in location and 'Lifecycle.Event.ON_STOP' in location
assert 'ageSeconds() in 0L..3599L' in location and 'getLastKnownLocation' in location
assert 'MoreOptionsMenu(' in single('Starred')
assert 'if (topContent != null)' in single('SortingDropdownMenu')
print('Beta 22.76 location and menu source wiring checked.')

saved = single('Starred')
repo77 = single('MessagesRepository')
assert 'savedMessages(stars, names.keys)' in saved and 'getSearchableMessages(' not in saved
assert 'thread !in visible' in repo77 and 'if (key in keys)' in repo77
assert 'savedPosition(ids, targetStar)' in single('ConversationDetailsScreen')
assert 'if (waiting)' in single('ContactDetailsScreen') and 'enabled = !waiting' in single('ContactDetailsScreen')
assert 'contact_retry77' in single('NoteTimeline') and 'CancellationException' in single('NoteTimeline')
assert 'ACTION_APPLICATION_DETAILS_SETTINGS' in location and 'here_denied' in location
assert 'repeatOnLifecycle' in single('ScheduleMessageDialog') and 'past_time77' in single('ScheduleMessageDialog')
print('Beta 22.77 saved message, contact, Notes and scheduling wiring checked.')

# Beta 22.78. Runtime timing and frame pacing are device checks.
motion = single('Motion')
assert 'LocalNavAnimatedContentScope.current' in motion and 'sharedTransitionScope = shared' in single('Navigation')
assert 'Portrait(id, favorite)' in motion and 'portraitModifier(contactId)' in single('ContactDetailsScreen')
assert 'portraitModifier(contact.id, favorite)' in single('ContactsScreen')
for screen in ['ContactsScreen','CallLogsScreen','ConversationsScreen','Starred']:
    assert 'movingRow()' in single(screen)
for screen in ['ContactListItem','Conversation','CallLogItem']:
    assert 'SelectionAvatar(' in single(screen) and 'rowTint(' in single(screen)
assert 'dockMotion.transition(true)' in notes and 'dockMotion.transition(false)' in notes
assert 'if (animateIn)' in single('MessageLayout') and 'animatedBubbleKeys.add(message.listKey)' in single('ConversationDetailsScreen')
assert 'DependentSettings(bubbles)' in single('SettingsMessages')
assert 'panelEntrance()' in single('SimPickerDialog')
print('Beta 22.78 motion and shared portrait wiring checked.')

# 22.79 Keep new note metadata paired on both sides of serialization.
picker79 = single('BrushPicker')
links79 = single('NoteLinks')
assert 'drawPath(path,ink,style=strokeStyle)' in ink and 'drawLine(ink,a,b,width' not in ink
assert 'put("widths",widths)' in ink and 'optJSONArray("widths")' in ink
assert 'style/10==6' in ink and 'pen.kind <= 5' in ink
assert 'allowEraser' in picker79 and 'pen.weight==index' in picker79
assert 'rememberNoteColors()' in palette and 'rememberNoteTool()' in picker79
assert 'links=json.readLinks()' in notes and 'links=links' in notes and 'links.map { it.json() }' in notes
assert 'links.shiftLinks' in notes and '"data7","data8","data9"' in links79
assert 'ACTION_LOCATION_SOURCE_SETTINGS' in location and 'LocationManagerCompat.isLocationEnabled' in location
assert 'NoteLink(end-5,end-5+label.length,1,coordinates)' in location
assert 'photoRatio79(' in notes and 'unbounded=true' in single('NoteMedia')
assert 'val fits by remember(totalCount,listState)' not in single('ConversationDetailsScreen')
assert 'Screen.Calls -> rememberNavBackStack(SettingsScreens.Settings,SettingsScreens.Phone)' in single('SettingsScreen')
assert 'Screen.Conversations -> rememberNavBackStack(SettingsScreens.Settings,SettingsScreens.Messages)' in single('SettingsScreen')
print('Beta 22.79 tools, note metadata, location, conversation and navigation wiring checked.')

# Notes 22.80. Keep alarm actions explicit and cut previews on the original page.
alarms80=single('NoteAlarms')
history80=single('NoteTimeline')
assert 'AlarmClock.EXTRA_SKIP_UI,direct' in alarms80 and 'onLongClick={request(true)}' in alarms80
assert 'written+minutes*60000L' in alarms80 and 'now !in alarm.written until alarm.due' in alarms80
assert 'LocalTime.now()' not in alarms80 and 'AlarmSuggestion(text)' not in notes
assert 'alarms=json.readAlarms()' in notes and 'put("alarms"' in notes and 'alarms.editAlarms' in notes
assert 'LinkAnnotation.Clickable' in history80 and 'HorizontalDivider' in history80
assert 'CalendarChip(body' not in history80 and 'eventDraft(body.substring' in history80
assert 'cutting && silhouette' in notes and 'CutPhoto(source,revision,cutDraft' in notes
assert 'cutDraft=emptyList()' in notes and 'pageScroll,enabled=!cutting || panCut' in notes
assert 'pointerInput(cutting,corners,pan)' in single('NoteMedia')
print('Beta 22.80 alarm deadlines, inline history links and in-place cut wiring checked.')

# Notes 22.81. Mentions and dates are links in the original text.
assert 'CalendarChip(' not in history80 and 'EventChip(' not in history80
assert 'openCalendarDraft(context,draft)' in history80 and 'Text(message,' in history80
assert 'wobbleAt(' in ink and 'sample.wobbleAt(' in picker79
assert 'for(k in listOf(0,6,1,2,3))' in picker79 and 'val next=if(pen.kind==5) 4 else 5' in picker79
assert 'weight=(pen.weight+1)%3' in picker79 and 'onLongClick={open=true}' in picker79
assert 'ToolSilhouette(pen.kind' in styles and 'PenButton(pen,drawOver' in notes
print('Beta 22.81 inline history, brush animation, toolbar and size controls checked.')

# Notes 22.82
assert 'if(!pen.erasing) QuickColors' not in picker79
assert 'QuickColors(pen.tone,useFavorites=true)' in picker79 and 'QuickColors(' not in picker79.split('fun Brushes(')[1].split('fun defaultNotePen')[0]
assert 'Trace(kind,tint,compact=true)' in picker79 and 'leadingIcon={ToolSilhouette' not in picker79
assert 'colorOnly=true' in notes and 'QuickColors(textTone,textTool=true' in styles
assert 'it.copy(color=0,tone=tone)' in styles and 'runs.applyStyle(a,b,base,change)' in styles
assert 'if(ring || textTool || useFavorites)' in palette
print('Beta 22.82 colour controls and wobbly icon wiring checked.')

# 22.83 shared colour gestures and inline reading controls
assert 'if(textTool || ring)' in palette and 'onLongClick={pickerVisible=true}' in palette
assert 'InkColors(pen)' in notes and 'Brushes(pen,showColors=false)' in notes
assert 'kind=next,previousInk=lastInk' in picker79
assert 'NoteTimeline(text,marks,links,runs,timeSearch)' in notes and 'list.scrollToItem(index)' in history80
assert 'folded[i]=!collapsed' in history80 and 'detectTransformGestures' in notes
assert 'R.drawable.ci_no_time83' in single('CallLogItem') and 'R.string.seconds83' in single('PhoneMappers')
print('Beta 22.83 tool, reading and call label wiring checked.')

# 22.87. Service codes use explicit assignments, never the ordinary call default.
resolver=launcher.split('private suspend fun resolvePhoneAccountHandle',1)[1].split('private fun fetchSimChoices',1)[0]
assert resolver.index('if (useOverride)') < resolver.index('if (service) return HandleResolution.AskUser') < resolver.index('if (accounts.size <= 1)') < resolver.index('getDefaultPhoneHandle()')
assert 'if (service) throw SecurityException()' in resolver
assert 'telecomManager.handleMmi(number, phoneAccountHandle)' in launcher and 'telecomManager.handleMmi(number)' not in launcher
assert 'if(service) CallTrigger.EXPLICIT' in single('ContactInfos')
assert 'if(service) R.string.guest_sim' in single('CinxiContacts')
assert 'if (singleName)' in single('EditContactScreen') and 'field.text.replaceRange' in single('EditContactScreen')
assert 'if(!recording) typeKey()' in notes and 'PenButton(pen,drawOver,!frozen,startDrawing,startDrawing)' in notes
assert 'ci_cancel_dial' not in single('Discover') and 'ci_cancel_dial' not in single('CallLogItem')
assert 'CallProbe85' not in single('CallService') and 'ProbeDialog85' not in single('SettingsScreen')
print('Beta 22.87 SIM routing, contact fields, drawing controls and diagnostics retirement checked.')

# 22.88. Preserve saved phone-account keys while showing slots in Contacts.
slots=single('CinxiContacts').split('private val LocalContactRoutes')[1].split('fun AddContactNote(')[0]
assert 'componentName.flattenToString() + "|" + id' in slots and 'handle.routeKey() to card?.slot' in slots
assert 'card?.slot' in slots and 'card?.name' not in slots and 'account.label' not in slots
assert 'stringResource(R.string.b6_sim,slot)' in slots and 'stringResource(R.string.b6_sim,choice)' in slots
assert 'assignedOnly=!service' in single('ContactInfos') and 'val carrier =' in single('ContactInfos')
assert (src/'app/navigation/Navigation.kt').read_text().count('useSlots = true') == 2
assert 'slot != null -> stringResource(R.string.b6_sim,slot)' in single('SimPickerDialog')
assert 'noBackupFilesDir, "TEMP_CALL_PROBE_85.json")).delete()' in single('CinxiApplication')
print('Beta 22.88 contact SIM labels, picker and cache cleanup wiring checked.')

rec89 = single('CallRecorderButton')
assert 'ci13_consent' not in rec89 and 'AlertDialog' not in rec89
assert all(t in rec89 for t in ['checkSelfPermission(Manifest.permission.RECORD_AUDIO)', 'permission.launch(', 'R.string.ci13_stop', 'Lifecycle.Event.ON_PAUSE'])
note89 = single('Notebook')
assert 'quickVoice.renameTo' not in note89
assert note89.index('check(matchesQuickVoice(source, temp))') < note89.index('check(!live.exists() && temp.renameTo(live))') < note89.index('check(matchesQuickVoice(source, live))') < note89.index('check(source.delete())')
assert 'quickName.matches(it.name)' in note89 and 'saveVoice(source)' in note89
editor89 = single('EditContactScreen')
assert editor89.count('SaveEditedContact(prepared') == 2 and 'rememberLineChecks(prepared,' in editor89
assert 'if (!serviceMode || phone.number in originals)' in editor89
assert 'fun serviceDraft(' in single('LineChecks')
print('Beta 22.89 manual microphone, quick voice publication order and both service-code save paths checked.')

# 22.90. A number maps to a stable account key even if its SIM moves.
assert slots.count("repository.simLookup()") == slots.count("repository.fetchPhoneHandles()") == 1
assert 'repository.' not in slots.split('fun NumberSim(')[1]
assert 'ContactSimScope {' in single('ContactDetailsScreen')
assert 'LifecycleResumeEffect' in slots and 'removeOnSubscriptionsChangedListener' in slots
assert 'ambiguous[choice] == 1' in slots and 'SimRecovery' in slots
assert 'rows.count { it.slot == sim.slot } == 1' in single('SimPickerDialog')
assert 'sim.handle.routeKey()' in single('SimPickerDialog')
assert 'R.string.assigned90' in editor89 and 'saveNumberAccount(' not in editor89
assert 'category == "auto" && !state.rawContact.company.isNullOrBlank()' in editor89
assert 'accounts.singleOrNull' in resolver
assert launcher.count('phoneAccountHandle !in telecomManager.callCapablePhoneAccounts.orEmpty()') >= 3
assert launcher.split('private fun fetchSimChoices()',1)[1].count('simsRepository.simLookup()') == 1
print('Beta 22.90 shared contact SIM lookups, routing safeguards and editor preview checked.')

# Synthetic account model. No calls or Android provider access.
def check_account_scenarios():
    a, b = 'demo/sim|a', 'demo/sim|b'
    routes = set()
    def assign(code, account):
        prefix = code + '|'
        routes.difference_update([r for r in routes if r.startswith(prefix)])
        if account is not None:
            routes.add(prefix + account)
    def resolve(code, slots):
        prefix = code + '|'
        saved = [r[len(prefix):] for r in sorted(routes) if r.startswith(prefix)]
        if len(saved) == 1 and saved[0] in slots:
            return saved[0], slots[saved[0]]
        return None
    def usable(slots):
        return {k for k,v in slots.items() if list(slots.values()).count(v) == 1}
    assign('*100#', a)
    assign('*101#', b)
    assert resolve('*100#',{a:1,b:2}) == (a,1)
    assert resolve('*100#',{b:1,a:2}) == (a,2)
    assert resolve('*100#',{b:1}) is None
    assert resolve('*101#',{}) is None
    assert usable({a:None,b:2}) == {a,b}
    assert usable({a:None,b:None}) == usable({a:1,b:1}) == set()
    assign('*100#', b)
    assert resolve('*100#',{a:1,b:2}) == (b,2)
    assign('*100#',None)
    assert resolve('*100#',{a:1,b:2}) is None and resolve('*101#',{a:1,b:2}) == (b,2)
    routes.add('*101#|' + a)
    assert resolve('*101#',{a:1,b:2}) is None
check_account_scenarios()
print('Synthetic dual-SIM routing and slot ambiguity model passed.')

recovery91 = notes.split('private fun recoverPage(',1)[1].split('private fun recoverPages(',1)[0]
assert recovery91.index('checkedPage(live,') < recovery91.index('rollback.deleteRecursively()')
assert recovery91.index('checkedPage(rollback)') < recovery91.index('live.renameTo(') < recovery91.index('rollback.renameTo(live)')
assert 'it.list()?.isEmpty() == true' in notes
archive91 = notes.split('private fun archive(',1)[1].split('finally { staging.deleteRecursively()',1)[0]
assert 'entry.extra = noteExtra(inventory)' in archive91 and 'entry.noteSizes()' in archive91
assert archive91.index('checkedPage(it,inventories[it.name])') < archive91.index('it.renameTo(dest)') < archive91.index('wall.renameTo(targetWall)')
assert 'checkedPage(live, inventory)' in notes and 'File(page.dir,".pending").writeText' in notes
print('Beta 22.91 rollback validation, draft retention and Notes ZIP publication order checked.')

# Run the DAO statements against synthetic rows in SQLite without opening app storage.
import sqlite3
dao92 = single('ConversationSettingsDao')
def sql92(name):
    return re.search(r'@Query\("([^"]+)"\)\s+suspend fun '+name+r'\(', dao92)[1]
assert '@Transaction\n    suspend fun moveLinkedDraft' in dao92
def move92(db, source, dest, text, fail=False):
    args = dict(source=source, destination=dest, body=text)
    with db:
        db.execute(sql92('insertIfMissing'), dict(threadId=dest))
        if db.execute(sql92('claimEmptyDraft'),args).rowcount != 1:
            return False
        if fail:
            raise RuntimeError('interrupted move')
        assert db.execute(sql92('clearIfUnchanged'),dict(threadId=source,body=text)).rowcount == 1
        return True
db92 = sqlite3.connect(':memory:')
db92.execute("CREATE TABLE conversationsettingsentity(threadId INTEGER PRIMARY KEY, draft TEXT NOT NULL, wallpaper TEXT, wallpaperBlurIntensity INTEGER, color INTEGER)")
with db92:
    db92.executemany("INSERT INTO conversationsettingsentity VALUES (?,?,?,2,4)",[(1,'test','paper'),(2,'typing','blue'),(3,'','green')])
def rows92():
    return list(db92.execute('SELECT * FROM conversationsettingsentity ORDER BY threadId'))
before92=rows92()
assert not move92(db92,1,2,'test') and rows92()==before92
assert not move92(db92,1,3,'stale') and rows92()==before92
try:
    move92(db92,1,4,'test',True)
except RuntimeError:
    assert rows92()==before92
else:
    raise AssertionError('missing rollback')
assert move92(db92,1,3,'test')
assert rows92()==[(1,'','paper',2,4),before92[1],(3,'test','green',2,4)]
assert not move92(db92,1,3,'test')
assert move92(db92,3,4,'test') and rows92()[-1]==(4,'test','',0,-1)
assert db92.execute("SELECT COUNT(*) FROM conversationsettingsentity WHERE draft='test'").fetchone()==(1,)
db92.close()
vm92=single('BottomBarViewModel')
assert 'moveLinkedDraft(source, threadId, text)' in vm92 and 'upsertDraft(' not in vm92
assert 'viewModel.draftToSave()' in bar and 'readOnly = !editing' in bar
assert 'listState.firstVisibleItemScrollOffset == 0' in detail8 and 'heights.size > 160' in detail8
assert 'if (!launchConsumed && initialIntent.action == Intent.ACTION_CALL)' in single('CallActivity')
assert 'number == state.number' in single('CallingViewModel')
retry92=single('CuteTelephonyManager')
assert 'if (claimed != 1)' in retry92 and 'retries.remove(row.toString())' in retry92
print('Beta 22.92 SQLite draft conflicts, rollback, repeat and theme preservation passed. Retry, scroll and return guards checked in source.')

# 22.93. The card composable reads prepared metadata. Keep file probes in loadCards.
grid93 = notes.split('gridItems(visibleNotes',1)[1].split('if(wallRecording) Box',1)[0]
assert not any(token in grid93 for token in ['.exists()', '.isFile', '.lastModified()'])
assert 'readNote(it).forWall()' in notes and 'remember(notes, starredOnly, query)' in notes
assert 'gridMedia' not in notes.split('fun save() {',1)[1].split('private fun readNote',1)[0]
assert 'if (note.gridMedia.overlayTime != null' in grid93
assert 'dockMotion.tools(drawOver)' in notes and 'animateContentSize' not in notes
assert 'TextDirection.Ltr' in editor89 and 'isolatedNumber(check.value)' in editor89
assert 'style.widthDp.dp.toPx() * inkScale' in ink
assert 'editorWidth * inkScale / w' in ink and 'editorHeight * inkScale / h' in ink
# Model the fit for a point, horizontal, vertical, diagonal and full-page marks.
from math import isclose
cases93=0
for source93,ratio93,w93,h93 in [(332,.5,122,68),(360,1.55,145,68),(640,2.4,280,142)]:
    for dx93,dy93 in [(0,0),(.9,0),(0,.9),(.25,.4),(1,1)]:
        for kind93,base93 in [(0,3.2),(1,11),(2,1.5),(3,3.2),(6,1.15)]:
            for weight93 in [.58,1,1.7]:
                margin93 = base93*weight93*(2.2 if kind93==6 else 1)+(2.6 if kind93==3 else 0)
                wide93 = dx93*source93+margin93
                tall93 = dy93*source93/ratio93+margin93
                scale93 = min(1,.94*w93/wide93,.94*h93/tall93)
                assert wide93*scale93 <= .94*w93+1e-6 and tall93*scale93 <= .94*h93+1e-6
                assert isclose((source93*scale93/w93)*w93/source93,scale93)
                assert isclose((source93/ratio93*scale93/h93)*h93*ratio93/source93,scale93)
                cases93+=1
print('Beta 22.93 Notes card reads, toolbar and RTL checks passed with',cases93,'thumbnail geometry model cases.')

# Shared menus and recipient search
sort94 = single('SortingDropdownMenu')
assert 'selected = current' in sort94 and 'stateDescription =' in sort94
assert 'overflowIndicator' not in sort94 and 'weight(1f).height(48.dp)' in sort94
assert 'activeFilter =' in single('ContactsScreen') and 'activeFilter =' in single('CallLogsScreen')
accounts94 = single('ContactsViewModel')
assert 'ALL_ACCOUNTS' not in accounts94 and 'put(null, it.size)' in accounts94
assert 'account ?: stringResource(R.string.all_accounts94)' in single('ContactsScreen')
assert 'accountFilter.value = action.accountName' in accounts94
assert 'CallLogsFilter.entries.forEach' in single('CallLogsScreen')
recipient94 = single('SimpleSearchbar')
for action94 in ('navigationButton?.invoke()', 'fab?.invoke()', 'textFieldState::clearText'):
    assert recipient94.count(action94) == 1
print('Beta 22.94 shared filters, sort state and recipient search source checks passed.')

# Returning to settings and reading attachments
assert 'if (query != previousQuery)' in single('SettingsScreen')
preview95 = single('ReadyToSendAttachment')
assert 'isImage(context)' not in preview95 and 'isVideo(context)' not in preview95
assert preview95.count('getType(attachment)') == 1
assert preview95.index('Dispatchers.IO') < preview95.index('getType(attachment)') < preview95.index('getMMSSize(attachment)')
assert 'takeIf { it >= 0 }' in preview95 and 'onClick = onRemoveAttachment' in preview95
audio95 = single('AudioAttachment')
assert audio95.index('fun togglePlayback()') < audio95.index('ExoPlayer.Builder') < audio95.index('current.prepare()') < audio95.index('current.play()')
assert 'onDispose { player?.release() }' in audio95 and 'rotation.animateTo' not in audio95
assert 'Player.STATE_ENDED) current.seekTo(0)' in audio95 and 'onPlayerError' in audio95
assert 'withContext(Dispatchers.IO) { context.contentResolver.getType(details.uri) }' in single('MmsBubble')
vcf95 = single('Extensions').split('fun Uri.getVcfName',1)[1].split('// Source',1)[0]
assert 'CharArray(65537)' in vcf95 and 'while (used < chars.size)' in vcf95 and 'take(256)' in vcf95
print('Beta 22.95 settings return, attachment preview, vCard limit and audio lifecycle source checks passed.')

# Conversation ownership, delayed results and linked-thread ordering.
screen96 = single('ConversationDetailsScreen')
vm96 = single('ConversationDetailsViewModel')
assert 'active.compareAndSet(session, null)' in single('MessageNotificationManager')
assert 'snapshot.items.isNotEmpty()' in screen96 and 'Lifecycle.Event.ON_RESUME ->' in screen96
assert 'Lifecycle.Event.ON_CREATE' not in screen96 and 'ActiveThreadId.leave(session)' in screen96
assert 'ConversationActions.ClearThreadNotifications' not in vm96
read96 = vm96.split('is ConversationActions.MarkAsRead ->',1)[1].split('is ConversationActions.SendMessage',1)[0]
assert read96.index('markConversationAsRead(id)') < read96.rindex('ActiveThreadId.owns(session)') < read96.index('clearThreadNotifications(id)')
assert 'matchIndex in 0 until totalCount' in screen96 and 'lastJump == destination' in screen96
assert 'if (search.currentMatch == null) 0' in single('ConversationSearchTopBar')
assert 'SideEffect {' not in single('ConversationSearchTopBar')
assert 'val messages = ids.flatMap' in single('ThreadMessagesPagingSource')
assert 'retain(image)' in single('ImageAttachment') and 'onDispose { exoPlayer.removeListener(listener) }' in single('VideoAttachment')
# Stable date ordering must match the full linked index at every page boundary.
from itertools import permutations
rows96 = {1:[90,80,50,50,10], 2:[100,90,50,20], 3:[100,80,70,50,10]}
cases96 = 0
for ids96 in permutations(rows96):
    index96 = sorted([(date,t,i) for t in ids96 for i,date in enumerate(rows96[t])],key=lambda r:-r[0])
    for start96 in range(len(index96)):
        for limit96 in (1,2,3,5,8,24):
            window96 = index96[start96:start96+limit96]
            loaded96 = []
            for t in ids96:
                offsets96 = [r[2] for r in window96 if r[1]==t]
                if offsets96:
                    loaded96.extend((rows96[t][i],t,i) for i in range(offsets96[0],offsets96[0]+len(offsets96)))
            assert sorted(loaded96,key=lambda r:-r[0]) == window96
            cases96 += 1
print('Beta 22.96 notification, search and rotation source checks passed with',cases96,'linked paging model cases.')

# Run the new conditional writes from Room directly on disposable SQLite rows.
db97 = sqlite3.connect(':memory:')
db97.execute("CREATE TABLE conversationsettingsentity(threadId INTEGER PRIMARY KEY, draft TEXT NOT NULL, wallpaper TEXT, wallpaperBlurIntensity INTEGER, color INTEGER)")
def write97(name, **params):
    return db97.execute(sql92(name), params).rowcount
for id97 in (7, 8, -1):
    write97('insertIfMissing',threadId=id97)
assert write97('replaceDraft',threadId=7,expected='',draft='first') == 1
assert write97('replaceWallpaper',id=7,expected='',replacement='old') == 1
assert write97('replaceDraft',threadId=7,expected='first',draft='أهلا 🌙') == 1
assert write97('replaceDraft',threadId=7,expected='first',draft='') == 0
assert write97('replaceDraft',threadId=7,expected='',draft='share') == 0
assert write97('updateColor',id=7,color=99) == 1
assert write97('replaceWallpaper',id=7,expected='old',replacement='new') == 1
assert write97('replaceWallpaper',id=7,expected='old',replacement='') == 0
assert write97('updateBlur',id=7,expected='old',blur=88) == 0
assert write97('updateBlur',id=7,expected='new',blur=3) == 1
assert db97.execute('SELECT * FROM conversationsettingsentity WHERE threadId=7').fetchone()==(7,'أهلا 🌙','new',3,99)
assert write97('replaceDraft',threadId=7,expected='أهلا 🌙',draft='') == 1
assert db97.execute('SELECT COUNT(*) FROM conversationsettingsentity WHERE draft=? AND wallpaper=?',('','')).fetchone()==(2,)
db97.close()
assert 'writes.withLock' in vm92 and 'saveDraftIfUnchanged' in vm92 and 'delay(500)' in vm92
assert 'Lifecycle.Event.ON_PAUSE' in bar and 'viewModel.checkpoint(restored, committed)' in bar
assert '(it.attachments + uris).distinct()' in vm92
theme97 = single('ThemingViewModel')
assert theme97.index('decodeFile(staged.path') < theme97.index('conversationSettingsDao.replaceWallpaper') < theme97.index('wallpaperReferences') < theme97.index('old.delete()')
assert 'Screen.Conversations, Screen.ConversationDetails(thread)' in single('Navigation')
print('Beta 22.97 SQLite draft and theme conflicts passed. Recovery, picker and cold notification wiring checked.')

# Every maintainer handoff must also run check-patch.py with the intended ZIP.
current_patch = 103
build98 = (root/'app/build.gradle.kts').read_text()
assert f'versionName = "1.0.0-cinxi-beta.22.{current_patch}"' in build98
assert re.findall(r"(?m)^\s*versionCode\s*=\s*(\d+)\s*$", build98) == [str(current_patch)]
assert 'Text(BuildConfig.VERSION_NAME,' in single('SettingsScreen')
sent98 = single('SmsSentReceiver')
assert sent98.index('token != current') < sent98.index('done.size < count') < sent98.index('resolver.update(')
assert 'SmsSentReceiver.beginAttempt(' in single('CuteTelephonyManager')
assert 'synchronized(SmsSentReceiver.attemptLock)' in single('DeliveryReportsReceiver')
# All orderings of success, failure and duplicate callbacks for three parts.
from itertools import product
def accept98(state, attempt, index, ok):
    active, parts, status = state
    if active != attempt or index not in range(3):
        return state
    if not ok:
        return None, set(), 'failed'
    parts = parts | {index}
    return (None, set(), 'sent') if len(parts)==3 else (active, parts, 'outbox')
cases98 = 0
for order98 in permutations(range(3)):
    for results98 in product((False, True), repeat=3):
        state98 = ('new',set(),'outbox')
        for i98, part98 in enumerate(order98):
            assert accept98(state98,'old',part98,False) == state98
            state98 = accept98(state98,'new',part98,results98[part98])
            assert accept98(state98,'new',part98,results98[part98]) == state98
            if i98 < 2:
                assert state98[2] != 'sent'
        assert state98[2] == ('sent' if all(results98) else 'failed')
        cases98 += 1
print('Beta 22.98 About and SMS wiring checked with',cases98,'multipart callback model cases.')

# 22.99 Keep the outgoing icon meaningful even when adjacent rows are grouped.
logs99 = single('CallLogsRepository')
assert 'if (duration != 0L) return type' in logs99 and 'date until date + 1000L' in logs99
assert '(durationA > 0L) == (cursor.getLong(columns.duration) > 0L)' in logs99
assert 'details.connectTimeMillis > 0' in single('InCallRepository')
assert 'drawBallpoint(points,ink' in picker79 and 'else if(style.kind==6) drawBallpoint(' in ink
assert 'if(!behind) content()' not in ink and 'zIndex(if(behind)' in ink
assert 'LaunchedEffect(openKeyboard,drawOver' in notes and 'onImport={ audio.launch' in notes
assert all('Modifier.panelEntrance()' in file for file in (notes,picker79,single('NoteMedia')))
assert 'onLongClick={ frames=true }' in notes and 'onLongClick={ options=true }' in single('NoteMedia')
print('Beta 22.99 outgoing groups, keyboard handoff, ink and menus checked.')

# 22.100 Both hidden games stay isolated from phone and note storage.
typing100 = single('TapType')
trace100 = single('TracePage')
assert 'digit in 1..4' in games and 'digit <= 4' in dial and '(1..4).any' in routes
assert 'TapTypeCard(' in games and 'pad.typing?.practice!=true' in games
assert 'putBoolean(INTRO,true)' in typing100 and 'if(!practice) right++' in typing100
assert 'celebrate=false; practice=false; begin()' in typing100 and 'MelonBurst()' in typing100
assert all(x not in typing100 for x in ('CallLauncher','ACTION_CALL','textFieldState'))
assert 'TracePage { tracing=false }' in notes and notes.count('tracing=true') == 1
assert 'DialCat(' in trace100 and 'gradeTrace(shape,strokes)' in trace100
assert 'contrast(colors.primary)>=4.5f' in trace100
assert all(x not in trace100 for x in ('File(', 'editPage(', 'MixedPage(', 'ACTION_CALL'))
strings100={n.get('name'):n.text for n in ET.parse(res/'values/strings.xml').getroot().findall('string')}
words100=strings100['dial_type_words'].lower().split()
intro100=strings100['dial_type_intro'].lower().strip()
keys100=re.search(r'private val keys = listOf\((.*?)\)',typing100).group(1)
keys100=re.findall(r'"([^"]*)"',keys100)
assert len(keys100)==10 and len(set(words100))==len(words100)>=80 and intro100
for word in words100+[intro100]:
    taps100=[next((i,row.index(ch)+1) for i,row in enumerate(keys100) if ch in row) for ch in word]
    assert ''.join(keys100[i][n-1] for i,n in taps100)==word
print('Beta 22.100 game isolation and keypad spelling checks passed for the intro and',len(words100),'words.')

# Public release notes ship independently of the private maintainer override.
summary = (root/'release.md').read_text(encoding='utf-8')
assert summary.startswith(f'# Cinxi · 1.0.0-cinxi-beta.22.{current_patch}\n')
assert re.findall(r'^## (.+)$',summary,re.M) == ['Major updates','Release checklist']
assert 'href="release.md"' in readme
assert not re.search(r'(?:href="|\()(?:\./)?(?:AGENTS\.override|CINXI|CINXI_RELEASE|cinxip)\.md',readme,re.I)
assert not any(x in summary for x in ('AGENTS.override.md','Review counter','### Patch ','## Version record'))
print('Public release title, sections and README link verified.')
