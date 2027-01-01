"""Exercise the shipping SQLite DDL with synthetic contacts, without an Android device."""
import pathlib,sqlite3,re
root=pathlib.Path(__file__).resolve().parents[1]
src=root/'app/src/main/java/com/cinxi/app'
s=(src/'core/book/PrivateBook.kt').read_text()
schema=s.split('override fun onCreate(db: SQLiteDatabase) {',1)[1].split('\n    }\n}',1)[0]
db=sqlite3.connect(':memory:')
db.execute('pragma foreign_keys=ON')
for triple,short in re.findall(r'db.execSQL\((?:"""(.*?)"""|"([^"\n]*)")\)',schema,re.S):
 sql=(triple or short).replace('${fields.joinToString { "$it TEXT" }}',', '.join('data%d TEXT'%i for i in range(1,15))).replace('$START','1000000000000')
 if '$verb' in sql:
  for verb,ref in [('INSERT','NEW'),('UPDATE','NEW'),('DELETE','OLD')]:
   db.execute(sql.replace('$verb',verb).replace('$ref',ref))
 else:db.execute(sql)
for i in [31,32,33]:
 db.execute("insert into people(_id,display_name,lookup) values(?,?,?)",(i,'sample '+str(i),str(i)))
assert db.execute('insert into people(display_name) values("new")').lastrowid>10**12
assert db.execute('select _id,account_name from cards where contact_id=? and raw_contact_is_read_only=?',('31','0')).fetchall()==[(31,None)]
db.execute('select _id, display_name, starred,photo_uri, photo_thumb_uri,lookup from cards order by sort_key')
db.execute('select _id, title, account_name, account_type,group_is_read_only, system_id from labels where deleted=0 and group_visible=1 and auto_add=0 and favorites=0')
phone="vnd.android.cursor.item/phone_v2"
def add(who,number,default=0,old=0):
 db.execute('insert into items(raw_contact_id,mimetype,match_key,data1,is_primary,historic) values(?,?,?,?,?,?)',(who,phone,number,number,default,old))
add(31,'+21622123456',1)
add(31,'+21622123457',0,1)
add(32,'+21622123458',1)
add(32,'+21622123456')
add(33,'+21622123459')
db.commit()
# Simulate a cancelled update and verify the original card survives.
db.execute("delete from people where _id=32")
db.rollback()
assert db.execute('select count(*) from entries where contact_id=32').fetchone()[0]==2
# Replay the merge invariants against the same views used in app queries.
for key, in db.execute('select match_key from items where raw_contact_id=32').fetchall():
 if not db.execute('select _id from items where raw_contact_id=? and mimetype=? and match_key=?',('31',phone,key)).fetchone():
  add(31,key)
db.execute('delete from people where _id=32')
db.execute('update people set profile=1 where _id=33')
assert db.execute('select count(*) from entries where contact_id in (32,33)').fetchone()[0]==0
assert db.execute('select count(*),sum(is_primary) from entries where contact_id=31 and historic=0').fetchone()==(2,1)
assert db.execute("select count(*) from entries where historic=0 and match_key='+21622123457'").fetchone()==(0,)
assert db.execute('select count(*) from dirty').fetchone()==(3,)
assert not db.execute('pragma foreign_key_check').fetchall()
for p in src.rglob('*.kt'):
 t=p.read_text()
 if p.name!='PrivateBook.kt':
  assert not re.search(r'(?:ContactsContract|Book)\.AUTHORITY|(?:Contacts|RawContacts|PhoneLookup|Groups|Phone|Email|Data)\.CONTENT_(?:FILTER_)?URI\b',t),p
assert 'if (type != NotificationType.INCOMING) launchCallActivity()' in (src/'features/incall/CallService.kt').read_text()
assert 'notificationManager.notify(' not in (src/'features/incall/CallNotificationManager.kt').read_text()
print('Private schema, editor queries, rollback, simulated merge, default, profile, former number, provider routing and call checks passed.')

# Alpha 10. Use the actual provider fragments with the in-memory book above.
def literal(name):
 return re.search('const val '+name+' = "([^"]+)"',s).group(1)
memories=literal("MEMORIES")
active=literal("ACTIVE").replace('$MEMORIES',memories)
restricted=s.split('if (kind == "restricted") return db.query(',1)[1].split('"',2)[1]
restricted=restricted.replace('$MEMORIES',memories).replace('$PHONE',phone).replace('${PrivateBook.LOCAL}',literal('LOCAL'))
def inactive():
 return dict(db.execute('select match_key,inactive from '+restricted))
def live():
 return {r[0] for r in db.execute('select match_key from entries where '+active)}
db.execute("update items set data2='0',data3=? where match_key='+21622123458'",(literal('LOCAL'),))
assert inactive()=={'+21622123457':1,'+21622123458':0}
before=live()
assert before=={'+21622123456','+21622123458'}
db.execute("insert into meta values('memory:31','1')")
assert not live() and len(inactive())==3 and all(inactive().values())
assert db.execute('select count(*) from cards where _id=31').fetchone()==(1,)
db.execute("delete from meta where k='memory:31'")
assert live()==before
db.execute("insert into meta values('me','31')")
assert db.execute('select count(*) from cards where _id=31 and '+literal('LIST_ONLY')).fetchone()==(0,)
assert db.execute('select count(*) from cards where _id=31').fetchone()==(1,)
assert 'PrivateBook.isRestricted' in (src/'features/incall/CallLauncher.kt').read_text()
assert 'PrivateBook.isRestricted' in (src/'core/telephony/message/CuteTelephonyManager.kt').read_text()
assert 'PrivateBook.isRestricted(context,n,true)' in (src/'features/contacts/presentation/ContactChannels.kt').read_text()
print('Memorial activation and restoration, former and private numbers, Me isolation and routing checks passed.')

# The same card drives the private profile, the editor and Me.json.
transfer=(src/'core/book/MeTransfer.kt').read_text()
owner_where=re.search(r'"(raw_contact_id=\(SELECT CAST\(v AS INTEGER\) FROM meta WHERE k=\'me\'\))"',transfer).group(1)
columns=['mimetype','is_primary','is_super_primary','historic']+['data'+str(n) for n in range(1,16)]+['starred','send_to_voicemail']
read_me='SELECT '+','.join(columns)+' FROM entries WHERE '+owner_where+' ORDER BY _id ASC'
for n in [150,151,152,153]:
 db.execute('INSERT INTO people(_id,display_name) VALUES (?,?)',(n,str(n)))
 add(n,'demo-'+str(n))
db.execute("INSERT OR REPLACE INTO meta VALUES('me','150')")
assert [r[4] for r in db.execute(read_me)]==['demo-150']
db.execute("UPDATE items SET data1='edited' WHERE raw_contact_id=150")
assert [r[4] for r in db.execute(read_me)]==['edited']
assert not db.execute("SELECT 1 FROM cards WHERE _id=150 AND _id NOT IN (SELECT CAST(v AS INTEGER) FROM meta WHERE k='me')").fetchone()
db.commit()
# Simulate a later source becoming unavailable. Even the first deletion must roll back.
def simulate_many(sources):
 with db:
  for source in sources:
   db.execute('UPDATE items SET raw_contact_id=151 WHERE raw_contact_id=?',(source,))
   if not db.execute('DELETE FROM people WHERE _id=?',(source,)).rowcount: raise ValueError
try: simulate_many([152,999999])
except ValueError: pass
else: raise AssertionError('missing source was accepted')
assert db.execute('SELECT count(*) FROM entries WHERE raw_contact_id=152').fetchone()==(1,)
simulate_many([152,153])
assert db.execute('SELECT count(*) FROM entries WHERE raw_contact_id=151').fetchone()==(3,)
assert 'ids.forEach { source -> db.merge(target,source) }' in s
assert 'target != owner' in s and 'ids.none { it == owner }' in s
print('Live Me projection, list isolation and simulated multi-merge rollback checked.')

# Exercise the actual restore guard with an automatic SIM, then an edited one.
db.execute("INSERT INTO people(_id,lookup,display_name) VALUES (512,'owner72','Me')")
db.execute("INSERT INTO items(raw_contact_id,mimetype,data1,data2) VALUES (512,'name','Me','Me')")
line=db.execute("INSERT INTO items(raw_contact_id,mimetype,data1,data2,match_key,is_primary) VALUES (512,'phone','12345678','2','12345678',1)").lastrowid
db.execute("INSERT OR REPLACE INTO meta VALUES('me','512')")
db.execute("INSERT INTO meta VALUES(?,?)",('autoLine:'+str(line),'12345678'))
source=(src/'core/book/PrivateBook.kt').read_text()
guard=next(x for x in re.findall(r'scalar\("([^"]+)"',source) if x.startswith('SELECT count(*) FROM items WHERE raw_contact_id=? AND NOT'))
def protected_rows(): return db.execute(guard,('512','phone')).fetchone()[0]
assert protected_rows()==1
db.execute(next(x for x in re.findall(r'execSQL\("([^"]+)"',source) if x.startswith('UPDATE items SET is_primary=0,is_super_primary=0 WHERE raw_contact_id=(SELECT')))
assert db.execute('SELECT is_primary FROM items WHERE _id=?',(line,)).fetchone()==(0,)
db.execute("UPDATE items SET data3='Home' WHERE _id=?",(line,))
assert protected_rows()==2
db.execute("INSERT INTO items(raw_contact_id,mimetype,data1) VALUES(512,'phone','  ')")
blank=next(x for x in re.findall(r'delete\("items","([^"]+)"',source) if x.startswith('raw_contact_id IN (?,?) AND mimetype IN'))
assert db.execute('DELETE FROM items WHERE '+blank,('512','513','phone','email')).rowcount==1
print('Automatic SIM restore, edited profile protection, defaults and blank field checks passed.')

# Names are not identity keys, even when an imported contact has the profile name.
db.execute(next(sql for sql in re.findall(r'execSQL\("([^"]+)"',source) if 'INDEX IF NOT EXISTS people_names' in sql))
db.execute("INSERT INTO people(_id,lookup,display_name) VALUES (515,'peer73','Me')")
visible=re.search(r'const val LIST_ONLY = "([^"]+)"',source).group(1)
assert db.execute("SELECT _id FROM cards WHERE display_name='Me' AND "+visible).fetchall()==[(515,)]
assert db.execute("SELECT v FROM meta WHERE k='me'").fetchone()==('512',)
print('Separate profile and contact named Me passed.')

# A WhatsApp-only number is protected across duplicate entries until the last
# active copy is removed. Clean-up must leave other metadata untouched.
number = '+21620000001'
for person in (515,512):
    db.execute("INSERT INTO items(raw_contact_id,mimetype,match_key,data1,historic) VALUES (?,?,?,?,0)",(person,phone,number,number))
db.execute("INSERT INTO meta(k,v) VALUES (?,?)",("waOnly:"+number,number))
cleanup = re.search(r'execSQL\("(DELETE FROM meta WHERE k LIKE \'waOnly:%\'.*?)"\)',source).group(1).replace('$PHONE',phone)
lookup = re.search(r'if \(kind == "waOnly"\) return db.query\("([^"]+)"',source).group(1)
def protected():
    return db.execute('SELECT match_key FROM '+lookup+' WHERE match_key IN (?,?)',(number,'unrelated')).fetchall()
assert protected()==[(number,)]
db.execute("DELETE FROM items WHERE raw_contact_id=515 AND match_key=?",(number,))
db.execute(cleanup)
assert protected()==[(number,)]
db.execute("UPDATE items SET historic=1 WHERE match_key=?",(number,))
db.execute(cleanup)
assert not protected()
assert db.execute("SELECT v FROM meta WHERE k='me'").fetchone()==('512',)
print('WhatsApp-only alias, duplicate, stale flag and unrelated metadata checks passed.')
