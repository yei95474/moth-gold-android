"""Run the sibling Flask routes on loopback with synthetic, in-memory rows only."""
from pathlib import Path
import json
import os
import sys
from uuid import UUID


api = Path(__file__).resolve().parents[2] / "moth-gold-api"
sys.path.insert(0, str(api))
from app import create_app
from flask import redirect, request
from tests.fixtures.guest_offer_search import GuestOffersFixture, OFFER

def uid(n):
    return str(UUID(int=n))

roles = ["contributor", "moderator", "administrator", "system_administrator"]
sessions = {role: uid(i+1) for i, role in enumerate(roles)}
os.environ["SESSION_TOKENS"] = json.dumps(sessions)
mine = sessions["contributor"]
other = OFFER["owner_uuid"]
cat, thread, req = uid(6), uid(7), uid(8)
old = "2025-01-01T00:00:00Z"
future = "2099-01-01T00:00:00Z"
accounts = [dict(uuid=value, account_role=role, display_name="Test "+role,
                 eligibility="verified", account_status="active", pilot_area_uuid=OFFER["pilot_area_uuid"])
            for role, value in sessions.items()]
policies = [dict(uuid=uid(i+20), policy_type=t, title=t, body="Fixture policy", version="1", published_at=old)
            for i,t in enumerate(["terms","community_rules","privacy_notice","support_contact"])]

class Market(GuestOffersFixture):
    def __init__(self):
        self.tables = {
            "category":[dict(uuid=cat, name="Books", is_active=True)],
            "offer":[dict(OFFER, category_uuid=cat, kind="good",status="active",expires_at=future)],
            "request":[dict(OFFER, uuid=req,title="Need a textbook",category_uuid=cat,status="open",expires_at=future)],
            "account":accounts+[dict(uuid=other, display_name="Fixture Maker",account_status="active")],
            "setting":[dict(uuid=uid(9),name="listing_expiry_days",value="30")],
            "policy":policies,
            "policy_acceptance":[dict(uuid=uid(i+30),policy_uuid=p["uuid"],account_uuid=mine,policy_version="1",accepted_at=old) for i,p in enumerate(policies[:2])],
            "conversation":[dict(uuid=thread,offer_uuid=OFFER["uuid"],owner_uuid=other,participant_uuid=mine)],
            "message":[dict(uuid=uid(10),body="Hello from campus",created_by=other,conversation_uuid=thread,created_at=old)],
            "report":[dict(uuid=uid(11),status="open",target_type="message",reason_code="spam",target_uuid=uid(10))],
            "account_deletion_request":[dict(uuid=uid(12),status="pending",account_uuid=mine)],
            "backup_run":[dict(uuid=uid(13),status="scheduled",scheduled_at=future)],
        }

    def select(self, table, params):
        args = dict(params)
        if table=="category" and args.get("select")=="uuid,name,is_active,rank":
            return [{"uuid": cat, "name": "Books", "is_active": True, "rank": 1}]
        if table=="pilot_area":
            return super().select(table,params)
        if table=="offer" and "title" in args and not super().select(table,params):
            return []
        rows=self.tables.get(table,[])
        for key,value in args.items():
            if value.startswith("eq.") and key in ("uuid","owner_uuid","account_uuid","policy_type","category_uuid","status"):
                rows=[r for r in rows if r.get(key)==value[3:]]
            if value.startswith("in.(") and key in ("uuid","policy_type"):
                rows=[r for r in rows if r[key] in value]
        return rows

    def count(self,table,params):
        return len(self.select(table,params))

    def pilot_pull(self,actor,table,since,offset,size):
        role=next(r for r in roles if sessions[r]==actor)
        access={"contributor":"account category account_block account_deletion_request review policy_acceptance consent",
                "moderator":"report moderation_action","administrator":"category setting account_deletion_request",
                "system_administrator":"staff_role_assignment account backup_run"}
        if table not in access[role].split():
            return None
        items=self.tables.get(table,[])
        if table=="account":
            items=accounts if role=="system_administrator" else accounts[:1]
        return dict(items=items[offset:offset+size],total=len(items))

    def pull_exchange_records(self,actor,table,since,offset,size):
        items=self.tables.get(table,[])
        return dict(items=items,total=len(items))

    def insert_once(self,table,rows):
        for item in rows:
            item.setdefault("updated_at",old)
            self.tables[table].append(item)
        return rows

    def update_owned_listings(self,table,owner,changes):
        for change in changes:
            item=next(i for i in self.tables[table] if i["uuid"]==change["uuid"])
            item.update(change)
            if change["action"]=="close":
                item["status"]="closed"
        return [i["uuid"] for i in changes]

    def operation(self,action,actor,op,target,body):
        if op=="inbox":
            return dict(unread=1,pending=0,threads=[dict(uuid=thread,unread=1,pending=0)])
        if op=="replies":
            return [dict(uuid=uid(15),offerUuid=OFFER["uuid"],available=True),dict(uuid=uid(16),offerUuid=uid(17),available=False)]
        if op=="evidence":
            return dict(uuid=uid(10),body="Hello from campus")
        if op=="expiry":
            self.tables["setting"][0]["value"]=str(body["days"])
        if op=="backup":
            self.tables["backup_run"][0].update(body)
        if op=="claim":
            self.tables["report"][0]["assigned_to"]=actor
        return dict(uuid=target)

    def renew_offer(self, actor, listing, expiry, days):
        return future

    def photo_record(self, actor, listing, key, path):
        if key:
            self.photo = dict(uuid=key,path=path)
        return getattr(self,"photo",{"uuid":listing,"path":"fixture"})

    def photo_bytes(self,path,content=None):
        if content:
            self.image=content
        return self.image

    def push_commands(self,actor,name,items):
        return dict(accepted=items,older=[],orphans=[],conflicts=[])

    def accept_policy(self,*args): return True
    def open_conversation(self,*args): return thread
    def link_offer(self,*args): return uid(15)
    def send_message(self,actor,conversation,key,body):
        self.tables["message"].append(dict(uuid=key,body=body,created_by=actor,conversation_uuid=conversation,created_at=old))
        return key

    def mark_message_read(self,*args): return old
    def act_on_exchange(self,actor,target,op,key=None):
        if op=="open":
            self.tables["exchange"]=[dict(uuid=key,status="pending",conversation_uuid=target)]
        else:
            self.tables["exchange"][0]["status"]="completed" if op=="confirm" else "cancelled"
        return dict(uuid=key or target)

    def submit_review(self,*args): return uid(18)

if __name__=="__main__":
    db=Market()
    app=create_app(database_factory=lambda:db)

    @app.after_request
    def faults(result):
        if request.path=="/api/categories" and os.getenv("SABAI_LEGACY_PROXY")=="1":
            return redirect("/")
        if request.path=="/api/offers":
            if request.args.get("q")=="qc-malformed":
                result.set_data('{"data":{"items":{}},"feedback":{"opCode":"MG-000"}}')
            if request.args.get("q")=="qc-unauthorized":
                result.status_code=401
        return result

    app.run(host="127.0.0.1",port=19781)
