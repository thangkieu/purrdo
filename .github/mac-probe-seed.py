# usage: seed.py db minutes_ahead title
import sqlite3,sys,time,datetime,uuid
db,ahead,title=sys.argv[1],int(sys.argv[2]),sys.argv[3]
c=sqlite3.connect(db); t=datetime.datetime.now()+datetime.timedelta(minutes=ahead)
v={'title':title,'dueDate':(t.date()-datetime.date(1970,1,1)).days,'dueMinute':t.hour*60+t.minute,'remind':1,'remindOffset':0}
now=int(time.time()*1000)
for _,n,ty,nn,d,pk in c.execute('pragma table_info(tasks)').fetchall():
    if n in v or pk or not nn: continue
    v[n]= uuid.uuid4().hex if n=='uid' else now if n in('createdAt','updatedAt') else (0 if ty=='INTEGER' else '')
c.execute(f"insert into tasks({','.join(v)}) values({','.join('?'*len(v))})",list(v.values())); c.commit(); print(t.strftime('%H:%M'))
