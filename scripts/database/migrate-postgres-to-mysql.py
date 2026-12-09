#!/usr/bin/env python3
"""Copy a consistent, read-only PostgreSQL snapshot into an EMPTY MySQL 8.4 schema.
No secrets/row values are printed. Migrate V001 first; install V002 triggers AFTER copying.
Set PG_DSN and MYSQL_HOST/PORT/DATABASE/USER/PASSWORD through the environment.
Freeze source writers for the final cutover; the report is a snapshot, not a CDC system.
"""
import argparse, datetime as dt, decimal, hashlib, json, os, pathlib, struct, sys
import psycopg2
from psycopg2 import sql
import pymysql

EXCLUDED={'spatial_ref_sys','flyway_schema_history'}

def exact_decimal(value):
    text=format(decimal.Decimal(value),'f')
    if '.' in text:text=text.rstrip('0').rstrip('.')
    return '0' if text in ('-0','') else text

def canonical(value,kind):
    if value is None:return None
    if kind=='bytea' or kind=='geometry':return {'binary':bytes(value).hex()}
    if kind=='jsonb':
        def typed(v):
            if isinstance(v,dict):return ['object',[[k,typed(v[k])]for k in sorted(v)]]
            if isinstance(v,list):return ['array',[typed(x)for x in v]]
            if isinstance(v,bool):return ['boolean',v]
            if isinstance(v,(int,float,decimal.Decimal)):return ['number',exact_decimal(str(v))]
            return ['null'] if v is None else ['string',v]
        return typed(json.loads(value,parse_float=decimal.Decimal,parse_int=decimal.Decimal) if isinstance(value,str) else value)
    if kind=='bool':return bool(value)
    if kind in ('int4','int8'):return int(value)
    if kind=='float8':return {'ieee754':struct.pack('!d',float(value)).hex()}
    if kind=='numeric':return exact_decimal(value)
    if kind=='timestamptz':
        if value.tzinfo is None:value=value.replace(tzinfo=dt.timezone.utc)
        return value.astimezone(dt.timezone.utc).isoformat(timespec='microseconds')
    if kind=='date':return value.isoformat()
    return str(value)

def digest(rows,cols):
    hashes=[]
    for row in rows:
        payload=[canonical(v,c['kind']) for v,c in zip(row,cols)]
        hashes.append(hashlib.sha256(json.dumps(payload,sort_keys=True,separators=(',',':'),ensure_ascii=False).encode()).digest())
    return hashlib.sha256(b''.join(sorted(hashes))).hexdigest()

def load_schema(connection,path):
    delimiter=';';buf=''
    with connection.cursor() as cursor:
        for line in pathlib.Path(path).read_text().splitlines():
            if not line.strip() or line.strip().startswith('--'):continue
            if line.upper().startswith('DELIMITER '):delimiter=line.split()[1];continue
            buf+=line+'\n'
            if buf.strip().endswith(delimiter):cursor.execute(buf.strip()[:-len(delimiter)]);buf=''
    if buf.strip():raise ValueError('Unterminated migration statement')

def migrate(args):
    pg=psycopg2.connect(os.environ['PG_DSN']);pg.set_session(isolation_level='REPEATABLE READ',readonly=True,autocommit=False)
    mysql=pymysql.connect(host=os.getenv('MYSQL_HOST','127.0.0.1'),port=int(os.getenv('MYSQL_PORT','3306')),
        user=os.environ['MYSQL_USER'],password=os.environ['MYSQL_PASSWORD'],database=os.environ['MYSQL_DATABASE'],
        charset='utf8mb4',autocommit=False)
    with mysql.cursor() as target:
        target.execute("SET time_zone='+00:00'")
        target.execute('SELECT COUNT(*) FROM information_schema.triggers WHERE trigger_schema=DATABASE()')
        if target.fetchone()[0] and not args.verify_only:raise ValueError('Install V002 triggers after import; target must be a pristine V001 schema')
        target.execute("SELECT table_name FROM information_schema.tables WHERE table_schema=DATABASE() AND table_type='BASE TABLE'")
        for (table,) in target.fetchall():
            if table in EXCLUDED:continue
            target.execute('SELECT COUNT(*) FROM `'+table.replace('`','``')+'`')
            if target.fetchone()[0] and not args.verify_only:raise ValueError('Target is not empty; no data was overwritten')
    with pg.cursor() as source:
        source.execute("SET TIME ZONE 'UTC'")
        source.execute("""SELECT c.table_schema,c.table_name,c.column_name,c.udt_name FROM information_schema.columns c
          JOIN information_schema.tables t USING(table_schema,table_name)
          WHERE c.table_schema IN('public','hub_iam') AND t.table_type='BASE TABLE' AND c.is_generated='NEVER'
          ORDER BY c.table_schema,c.table_name,c.ordinal_position""")
        tables={};names=set()
        for schema,table,column,kind in source.fetchall():
            if table in EXCLUDED:continue
            key=(schema,table)
            if key not in tables:
                if table in names:raise ValueError('Schemas contain colliding table names')
                names.add(table);tables[key]=[]
            tables[key].append(dict(name=column,kind=kind))
    # PostgreSQL sequences are nontransactional: even rolled-back reserved payment codes must never be reused.
    with pg.cursor() as source:
        source.execute('SELECT last_value,is_called FROM payos_order_code_seq')
        last,called=source.fetchone();next_order=max(100000,last+1 if called else last)
    with mysql.cursor() as target:
        if not args.verify_only:target.execute('ALTER TABLE payos_orders AUTO_INCREMENT='+str(next_order))
    report={'sourceSnapshotAt':dt.datetime.now(dt.timezone.utc).isoformat(),'tables':[],'payosNextOrderCodeAtLeast':next_order,'verified':False,'verifyOnly':args.verify_only}
    try:
        with mysql.cursor() as target:
            target.execute('SET FOREIGN_KEY_CHECKS=0')
            for (schema,table),cols in tables.items():
                select=[]
                for c in cols:
                    ident=sql.Identifier(c['name'])
                    select.append(sql.SQL('ST_AsBinary({})').format(ident) if c['kind']=='geometry' else sql.SQL('{}::text').format(ident) if c['kind']=='jsonb' else ident)
                with pg.cursor() as source:
                    for col in cols:
                        if col['kind']=='geometry':
                            source.execute(sql.SQL('SELECT COUNT(*) FROM {}.{} WHERE {} IS NOT NULL AND (ST_SRID({})<>4326 OR NOT ST_IsValid({}))').format(sql.Identifier(schema),sql.Identifier(table),sql.Identifier(col['name']),sql.Identifier(col['name']),sql.Identifier(col['name'])))
                            if source.fetchone()[0]:raise ValueError('Invalid geometry/SRID in '+table)
                    source.execute(sql.SQL('SELECT {} FROM {}.{}').format(sql.SQL(',').join(select),sql.Identifier(schema),sql.Identifier(table)))
                    rows=source.fetchall()
                insert_cols=','.join('`'+c['name']+'`'for c in cols)
                placeholders=','.join("ST_GeomFromWKB(%s,4326,'axis-order=long-lat')"if c['kind']=='geometry'else'%s'for c in cols)
                insert='INSERT INTO `'+table+'` ('+insert_cols+') VALUES ('+placeholders+')'
                values=[]
                for row in rows:
                    values.append(tuple(bytes(v)if isinstance(v,memoryview)else v if c['kind']=='jsonb'and isinstance(v,str)else json.dumps(v,ensure_ascii=False)if c['kind']=='jsonb'and v is not None else v.astimezone(dt.timezone.utc).replace(tzinfo=None)if isinstance(v,dt.datetime)and v.tzinfo else str(v)if c['kind']=='uuid'and v is not None else v for v,c in zip(row,cols)))
                if not args.verify_only:
                    for offset in range(0,len(values),100):target.executemany(insert,values[offset:offset+100])
                mysql_select=','.join("ST_AsBinary(`"+c['name']+"`,'axis-order=long-lat')"if c['kind']=='geometry'else'`'+c['name']+'`'for c in cols)
                target.execute('SELECT '+mysql_select+' FROM `'+table+'`');copied=target.fetchall()
                before=digest(rows,cols);after=digest(copied,cols)
                if len(rows)!=len(copied) or before!=after:raise ValueError('Row/hash mismatch in '+table)
                report['tables'].append({'table':table,'rows':len(rows),'sha256':after})
                print(table+': '+str(len(rows))+' rows verified',flush=True)
            # Re-enabling FK checks alone does not validate rows imported with checks disabled.
            target.execute("""SELECT constraint_name,table_name,column_name,referenced_table_name,referenced_column_name,ordinal_position
                FROM information_schema.key_column_usage WHERE table_schema=DATABASE() AND referenced_table_name IS NOT NULL
                ORDER BY constraint_name,ordinal_position""")
            fks={}
            for key,table,col,parent,pcol,_ in target.fetchall():fks.setdefault((key,table,parent),[]).append((col,pcol))
            for (key,table,parent),columns in fks.items():
                predicates=' AND '.join('c.`'+a+'` IS NOT NULL'for a,_ in columns)
                join=' AND '.join('c.`'+a+'`=p.`'+b+'`'for a,b in columns)
                target.execute('SELECT COUNT(*) FROM `'+table+'` c WHERE '+predicates+' AND NOT EXISTS(SELECT 1 FROM `'+parent+'` p WHERE '+join+')')
                if target.fetchone()[0]:raise ValueError('Orphaned foreign key: '+key)
            target.execute('SET FOREIGN_KEY_CHECKS=1')
        mysql.commit();report['verified']=True;report['foreignKeysVerified']=len(fks)
    except Exception:
        mysql.rollback();raise
    finally:
        pg.rollback();pg.close();mysql.close()
        pathlib.Path(args.report).write_text(json.dumps(report,indent=2))
    print('Verified',len(tables),'tables and',sum(x['rows']for x in report['tables']),'rows. Source unchanged.')

if __name__=='__main__':
    parser=argparse.ArgumentParser(description=__doc__);parser.add_argument('--report',required=True);parser.add_argument('--verify-only',action='store_true',help='Compare an existing target without changing schema or rows')
    args=parser.parse_args()
    try:migrate(args)
    except Exception as error:
        # Driver errors may include raw values (PDF/email); print only their category.
        print('Migration aborted; MySQL transaction rolled back. Error category: '+type(error).__name__,file=sys.stderr)
        sys.exit(1)
