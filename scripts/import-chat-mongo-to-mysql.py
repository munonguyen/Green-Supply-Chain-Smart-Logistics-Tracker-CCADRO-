#!/usr/bin/env python3
"""Offline cutover: import three mongoexport files into empty SQL chat tables atomically.
MongoDB is not a runtime dependency. Read docs/simplification/MYSQL_ONLY_VI.md first.
"""
import argparse, datetime as dt, hashlib, json, os, pathlib

COLUMNS = {
    'chat_conversation': ('id','version','type','title','owner','container_code','shipment_code','created_at'),
    'chat_member': ('conversation_id','username'),
    'chat_message': ('id','conversation_id','sender_username','sender_name','sender_role','message_text','message_type','metadata','created_at'),
    'chat_message_read': ('message_id','username'),
    'chat_reaction': ('message_id','username','emoji'),
    'chat_preference': ('id','username','conversation_id','pinned','muted'),
}

def documents(path):
    raw=path.read_text(encoding='utf-8').strip()
    return json.loads(raw) if raw.startswith('[') else [json.loads(line) for line in raw.splitlines() if line.strip()]

def instant(value):
    if isinstance(value,dict):
        value=value['$date']
        if isinstance(value,dict): value=int(value['$numberLong'])
    if isinstance(value,(int,float)): return dt.datetime.fromtimestamp(value/1000,dt.timezone.utc).replace(tzinfo=None)
    parsed=dt.datetime.fromisoformat(value.replace('Z','+00:00'))
    if parsed.tzinfo is None: raise ValueError('Source timestamp must include timezone')
    return parsed.astimezone(dt.timezone.utc).replace(tzinfo=None)

def identity(value):
    if not isinstance(value,str) or not 0<len(value)<=100: raise ValueError('Expected original string ID/username, max 100 characters')
    return value

def source_rows(directory):
    rows={table:[] for table in COLUMNS}
    for c in documents(directory/'conversations.json'):
        cid=identity(c['_id']);members=sorted(set(map(identity,c['members'])))
        if c['owner'] not in members or c['type'] not in ('DM','GROUP') or not 2<=len(members)<=50: raise ValueError('Invalid conversation membership')
        version=c.get('version',0)
        if isinstance(version,dict): version=int(version['$numberLong'])
        rows['chat_conversation'].append((cid,version or 0,c['type'],c.get('title',''),identity(c['owner']),c.get('containerCode'),c.get('shipmentCode'),instant(c['createdAt'])))
        rows['chat_member'].extend((cid,u) for u in members)
    for m in documents(directory/'messages.json'):
        mid=identity(m['_id'])
        rows['chat_message'].append((mid,identity(m['conversationId']),identity(m['senderUsername']),m.get('senderName') or m['senderUsername'],m.get('senderRole') or 'CUSTOMER',m['messageText'],m['messageType'],json.dumps(m.get('metadata') or {},ensure_ascii=False),instant(m['createdAt'])))
        rows['chat_message_read'].extend((mid,identity(u)) for u in sorted(set(m.get('readBy',[]))))
        for emoji,users in (m.get('reactions') or {}).items(): rows['chat_reaction'].extend((mid,identity(u),emoji) for u in sorted(set(users)))
    for p in documents(directory/'preferences.json'):
        rows['chat_preference'].append((identity(p['_id']),identity(p['username']),identity(p['conversationId']),bool(p.get('pinned',False)),bool(p.get('muted',False))))
    return rows

def fingerprint(table,rows):
    normalized=[]
    for row in rows:
        cells=list(row)
        if table=='chat_message': cells[7]=json.loads(cells[7])
        if table=='chat_preference': cells[3:]=[bool(v) for v in cells[3:]]
        normalized.append(json.dumps(cells,ensure_ascii=False,sort_keys=True,default=str,separators=(',',':')))
    return hashlib.sha256('\n'.join(sorted(normalized)).encode()).hexdigest()

def main():
    parser=argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--source',type=pathlib.Path,required=True,help='Folder containing conversations.json, messages.json, preferences.json')
    parser.add_argument('--database',required=True,help='Explicit target MySQL schema; V009 must already be applied')
    parser.add_argument('--apply',action='store_true',help='Write into empty SQL chat tables; otherwise validate/export counts only')
    args=parser.parse_args();rows=source_rows(args.source)
    result={'rows':{t:len(r) for t,r in rows.items()},'sha256':{t:fingerprint(t,r) for t,r in rows.items()},'applied':False}
    if args.apply:
        import pymysql
        conn=pymysql.connect(host=os.environ.get('MYSQL_HOST','127.0.0.1'),port=int(os.environ.get('MYSQL_PORT','3306')),user=os.environ.get('MYSQL_USER','ccadro'),password=os.environ['MYSQL_PASSWORD'],database=args.database,charset='utf8mb4',autocommit=False)
        try:
            with conn.cursor() as cursor:
                cursor.execute("SET time_zone='+00:00'")
                # Operator must stop old/new Chat writers during cutover. No overwrite/merge.
                for table in COLUMNS:
                    cursor.execute('SELECT COUNT(*) FROM '+table)
                    if cursor.fetchone()[0]: raise ValueError('Target chat tables must be empty; import refused')
                for table,columns in COLUMNS.items():
                    if rows[table]: cursor.executemany('INSERT INTO '+table+' ('+','.join(columns)+') VALUES ('+','.join(['%s']*len(columns))+')',rows[table])
                for table,columns in COLUMNS.items():
                    cursor.execute('SELECT '+','.join(columns)+' FROM '+table)
                    if fingerprint(table,cursor.fetchall())!=result['sha256'][table]: raise ValueError('Round-trip fingerprint mismatch: '+table)
            conn.commit();result['applied']=True
        except BaseException:
            conn.rollback();raise
        finally: conn.close()
    print(json.dumps(result,ensure_ascii=False,indent=2))

if __name__=='__main__': main()
