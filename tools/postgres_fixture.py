"""Isolated Android acceptance server. Run only on a fresh local PostgreSQL test cluster.

Uses the sibling Flask routes and the migrated SQL functions. Translates the
subset of PostgREST query operators used by those routes to parameterized SQL.
Private synthetic JPEGs stay inside the disposable cluster directory. No production service keys are used.
"""
import json
import os
from pathlib import Path
import re
import sys
from uuid import UUID

import psycopg
from psycopg.types.json import Jsonb

sys.path.insert(0, str(Path(__file__).resolve().parents[2] / "moth-gold-api"))
from app import create_app
from moth_gold.database import SupabaseRestDatabase

def uid(n):
    return str(UUID(int=n))

def connect():
    host = os.environ["PGHOST"]
    if not host.startswith("/tmp/sabai.") or not re.fullmatch(r"android_qc[0-9]*",os.environ["PGDATABASE"]):
        raise RuntimeError("Requires a disposable android_qc database on a private Unix socket")
    return psycopg.connect(host=host, port=int(os.environ["PGPORT"]), dbname=os.environ["PGDATABASE"])

def name(value):
    if not re.fullmatch("[a-z_]+",value):
        raise ValueError(value)
    return '"'+value+'"'

def read_rows(db,table,params,count):
    where,values=[],[]
    args=dict(params)
    def condition(key,expr):
        op,raw=expr.split(".",1)
        if op=="is" and raw=="null":
            return name(key)+" is null"
        if op=="in":
            parts=raw[1:-1].split(",")
            values.extend(parts)
            return name(key)+" in ("+",".join(["%s"]*len(parts))+")"
        values.append(raw.replace("*","%") if op=="ilike" else raw)
        return name(key)+{"eq":" = ","gt":" > ","lte":" <= ","ilike":" ilike "}[op]+"%s"
    for key,expr in params:
        if key in ("select","limit","offset","order"):
            continue
        if key=="or":
            where.append("("+" or ".join(condition(*part.split(".",1)) for part in expr[1:-1].split(","))+")")
        else:
            where.append(condition(key,expr))
    select=",".join(name(x) for x in args["select"].split(","))
    query="select "+select+" from "+name(table)
    if where:
        query+=" where "+" and ".join(where)
    if "order" in args:
        query+=" order by "+",".join(name(x.split(".")[0])+(" desc" if x.endswith(".desc") else " asc")
                                      for x in args["order"].split(","))
    for key in ("limit","offset"):
        if key in args:
            query+=" "+key+" "+str(int(args[key]))
    field="count(*)" if count else "coalesce(json_agg(t),'[]')"
    return db.execute("select "+field+" from ("+query+") t",values).fetchone()[0]

class LocalDatabase(SupabaseRestDatabase):
    def photo_bytes(self,path,content=None):
        if not re.fullmatch(r"[a-f0-9-]{36}/[a-f0-9-]{36}[.]jpg",path):
            raise ValueError("Unexpected photo key")
        target=Path(os.environ["PGHOST"])/os.environ["PGDATABASE"]/path
        if content is not None:
            target.parent.mkdir(parents=True,exist_ok=True)
            target.write_bytes(content)
        return target.read_bytes()

    def _request(self,method,table,params=None,rows=None,prefer=None,count=False):
        with connect() as db:
            db.execute("set local role service_role")
            if table.startswith("rpc/"):
                args=",".join(name(k)+" => %s" for k in rows)
                values=[Jsonb(v) if isinstance(v,(list,dict)) else v for v in rows.values()]
                query="select to_json(public."+name(table[4:])+"("+args+"))"
                cursor=db.execute(query,values)
                if table=="rpc/sync_owned_listing_changes":
                    return [r[0] for r in cursor.fetchall()]
                return cursor.fetchone()[0]
            if method in ("GET","HEAD"):
                return read_rows(db,table,params,count)
            assert table in ("offer","request")
            result=[]
            for item in rows:
                query="insert into "+name(table)+"("+",".join(map(name,item))+") values ("+",".join(["%s"]*len(item))+") on conflict (uuid) do nothing returning uuid"
                record=db.execute(query,list(item.values())).fetchone()
                if record:
                    result.append({"uuid":str(record[0])})
            return result

def seed():
    sessions={}
    with connect() as db:
        db.execute("insert into pilot_area(uuid,name) values(%s,'Fixture Pilot')",(uid(9),))
        db.execute("insert into category(uuid,name) values(%s,'Books')",(uid(8),))
        db.execute("insert into setting(uuid,feature,name,value) values(%s,'marketplace','listing_expiry_days','30')",(uid(7),))
        for i,person in enumerate(["maker","buyer","third","moderator","administrator","system_administrator"],1):
            role="contributor" if i<=3 else person
            sessions[person]=uid(i)
            db.execute("insert into account(uuid,display_name,account_role,eligibility,pilot_area_uuid) values(%s,%s,%s,'verified',%s)",(uid(i),person,role,uid(9)))
            if i>3:
                db.execute("insert into staff_role_assignment(uuid,account_uuid,assigned_role) values(gen_random_uuid(),%s,%s)",(uid(i),role))
        for i,kind in enumerate(["terms","community_rules","privacy_notice","support_contact"],10):
            db.execute("insert into policy(uuid,policy_type,title,body,version,published_at,effective_at) values(%s,%s,%s,'Local test','1',now(),now())",(uid(i),kind,kind))
        db.execute("insert into offer(uuid,owner_uuid,category_uuid,pilot_area_uuid,title,description,kind,status,published_at,expires_at) values(%s,%s,%s,%s,'Expired','Demo','service','active',now()-interval '40 days',now()-interval '10 days')",(uid(14),uid(1),uid(8),uid(9)))
    os.environ["SESSION_TOKENS"]=json.dumps(sessions)

if __name__=="__main__":
    seed()
    create_app(database_factory=LocalDatabase).run(host="127.0.0.1",port=int(os.getenv("QC_PORT","19782")))
