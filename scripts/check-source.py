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
