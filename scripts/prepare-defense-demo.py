"""只向本机隔离验收库追加答辩样例；重复执行不重置账号、订单或余额。"""
import base64
import hashlib
import http.cookiejar
import importlib.util
import json
import secrets
import time
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('localdb', ROOT / 'scripts/prepare-local-db.py')
db = importlib.util.module_from_spec(spec)
spec.loader.exec_module(db)
MANIFEST = ROOT / '.local/defense-demo.json'
EVIDENCE = ROOT / '.local/defense-demo-preservation.json'
NOW = time.strftime('%Y-%m-%d %H:%M:%S')


def sql(statement):
    return db.query(statement, db.DB)


def encode(password):
    salt = secrets.token_bytes(16)
    digest = hashlib.pbkdf2_hmac('sha256', password.encode(), salt, 600000, 32)
    return 'pbkdf2$600000$' + base64.b64encode(salt).decode() + '$' + base64.b64encode(digest).decode()


def value(item):
    if item is None:
        return 'NULL'
    if isinstance(item, int):
        return str(item)
    raw = str(item).encode('utf-8').hex()
    return "''" if not raw else 'CONVERT(0x' + raw + ' USING utf8mb4)'


def insert(table, row):
    return 'INSERT INTO `' + table + '` (' + ','.join('`' + col + '`' for col in row) + ') VALUES (' + ','.join(value(v) for v in row.values()) + ');'


def write(path, data):
    path.write_text(json.dumps(data, ensure_ascii=False, indent=2), encoding='utf-8')


def export_accounts(manifest):
    lines = ['# 答辩演示专用账号（仅保存在本机）', '',
             '这些账号属于独立演示食堂，不是原有用户账号。请勿把本文件提交到 GitHub。', '',
             '| 身份 | 名称 | 登录账号 | 密码 |', '| --- | --- | --- | --- |']
    roles = {'admin': '管理员', 'merchant': '商家', 'student': '学生'}
    for account in manifest['accounts']:
        lines.append('| ' + ' | '.join([roles[account['role']], account['name'], account.get('username', account['phone']), account['password']]) + ' |')
    lines += ['', '管理员：http://127.0.0.1:3000/user', '', '商家：http://127.0.0.1:3001/order', '',
              '学生：http://127.0.0.1:3002', '', '学生页面选择“答辩演示食堂”。正常余额学生初始 300 元；余额不足学生初始 0 元。', '',
              '同一浏览器可同时登录三端。演示学生学号为 90 加手机号后 8 位。']
    (ROOT / '.local/答辩演示账号.md').write_text('\n'.join(lines) + '\n', encoding='utf-8')


def existing_snapshot():
    """只记录原数据的 ID 与散列，不把原账号密码/个人信息写入报告。"""
    result = {}
    tables = sql("SELECT TABLE_NAME FROM information_schema.COLUMNS WHERE TABLE_SCHEMA=DATABASE() AND COLUMN_NAME='id' ORDER BY TABLE_NAME").splitlines()
    for table in tables:
        assert table.replace('_', '').isalnum()
        ids = sql('SELECT id FROM `' + table + '` ORDER BY id').splitlines()
        if not ids:
            continue
        assert all(item.isdigit() for item in ids)
        content = sql('SELECT * FROM `' + table + '` ORDER BY id')
        result[table] = {'ids': ids, 'sha256': hashlib.sha256(content.encode()).hexdigest(), 'count': len(ids)}
    return result


def verify_preserved(snapshot):
    for table, record in snapshot.items():
        content = sql('SELECT * FROM `' + table + '` WHERE id IN (' + ','.join(record['ids']) + ') ORDER BY id')
        assert hashlib.sha256(content.encode()).hexdigest() == record['sha256'], 'Original rows changed: ' + table


def build():
    base = time.time_ns() // 1000
    counter = [base]
    rows = []
    def add(table, **fields):
        counter[0] += 1
        fields['id'] = counter[0]
        rows.append({'table': table, 'row': fields})
        return fields['id']
    stamp = str(base)[-7:]
    accounts = []
    def account(role, label, index):
        result = {'role': role, 'name': label, 'password': 'Demo-' + secrets.token_urlsafe(12), 'phone': '190' + stamp + str(index)}
        if role != 'student':
            result['username'] = 'defense_' + role + '_' + stamp + str(index)
        accounts.append(result)
        return result
    admin = account('admin', '答辩演示管理员', 0)
    def employee(a, merchant_id=None):
        uid = add('employee', name=a['name'], username=a['username'], password=encode(a['password']), phone=a['phone'], sex='1', id_number='DEMO', status=1, role=a['role'], merchant_id=merchant_id, create_time=NOW, update_time=NOW, create_user=base + 1, update_user=base + 1)
        a['id'] = str(uid)
        return uid
    aid = employee(admin)
    def meta():
        return dict(create_time=NOW, update_time=NOW, create_user=aid, update_user=aid)
    canteen = add('canteen', name='答辩演示食堂', location='教学楼旁（演示场景）', description='独立课程演示数据，只支持到店自取', address='演示校区', business_hours='07:00-22:00', status=1, sort=90, **meta())
    shops = []
    menus = [
        ('答辩·家常饭窗口', [('答辩·宫保鸡丁饭',1600),('答辩·番茄鸡蛋饭',1200),('答辩·清炒时蔬',400)]),
        ('答辩·面食窗口', [('答辩·番茄鸡蛋面',1200),('答辩·红烧牛肉面',1800),('答辩·酸梅汤',300)])
    ]
    for index, (name, menu) in enumerate(menus, 1):
        a = account('merchant', name + '商家', index)
        eid = employee(a)
        mid = add('merchant', canteen_id=canteen, name=name, window_number='D0'+str(index), contact='课程演示', phone=a['phone'], description='现点现做，凭订单号到窗口自取', employee_id=eid, status=1, sort=90+index, delivery_fee=0, create_time=NOW, update_time=NOW)
        # 在尚未插入的专用员工记录上填写关联，不更新已有数据库记录。
        next(item['row'] for item in rows if item['table']=='employee' and item['row']['id']==eid)['merchant_id'] = mid
        add('merchant_settings', merchant_id=mid, auto_accept_order=0, business_hours_start='07:00:00', business_hours_end='22:00:00', **meta())
        cid = add('category', type=1, name=name+'餐品', sort=90, merchant_id=mid, **meta())
        dish_ids = []
        for sort, (dish_name, price) in enumerate(menu):
            did = add('dish', name=dish_name, category_id=cid, merchant_id=mid, canteen_id=canteen, price=price, image=f'campus-{(37 if index==1 else 41)+sort}.jpg', description='课程答辩演示餐品，金额为实际订单计价，窗口自取。', status=1, sort=sort, **meta())
            dish_ids.append(str(did))
            if sort < 2:
                add('dish_flavor', dish_id=did, name='口味', value=json.dumps(['正常','少辣','不辣'],ensure_ascii=False), **meta())
            if dish_name=='答辩·酸梅汤':
                add('dish_flavor', dish_id=did, name='温度', value='["常温","去冰","少冰","多冰"]', **meta())
        shops.append({'id':str(mid),'name':name,'employeeId':str(eid),'dishIds':dish_ids})
        if index == 1:
            category = add('category', type=2, name='答辩·家常组合套餐', sort=91, merchant_id=mid, **meta())
            sid = add('setmeal', category_id=category, name='答辩·鸡丁饭配时蔬套餐', price=1800, status=1, image='campus-40.jpg', description='宫保鸡丁饭一份 + 清炒时蔬一份，合计18元', **meta())
            for pos in (0,2):
                add('setmeal_dish',setmeal_id=str(sid),dish_id=dish_ids[pos],name=menu[pos][0],price=menu[pos][1],copies=1,sort=pos,**meta())
            shops[-1]['setmealId']=str(sid)
    for index, label in [(3,'答辩·正常余额学生'),(4,'答辩·余额不足学生')]:
        a=account('student',label,index)
        uid=add('user',name=label,phone=a['phone'],student_no='90'+a['phone'][-8:],status=1,user_type=1,balance=0,password_hash=encode(a['password']),**meta())
        a['id']=str(uid)
    return {'database':db.DB,'state':'prepared','createdAt':NOW,'canteenId':str(canteen),'accounts':accounts,'shops':shops,'rows':rows}


def main():
    # 第一步：校验本机库归属，保存原有记录散列；不使用 DELETE、REPLACE 或 UPDATE。
    assert sql("SELECT COUNT(*) FROM schema_migration WHERE version='V2'") == '1'
    if MANIFEST.exists():
        manifest=json.loads(MANIFEST.read_text(encoding='utf-8'))
        assert manifest['database']==db.DB
        if manifest['state']=='complete':
            export_accounts(manifest)
            print('Demo already prepared; no data, balances or passwords were reset.')
            return
    else:
        snapshot=existing_snapshot()
        write(EVIDENCE,{'database':db.DB,'before':snapshot,'preserved':False})
        manifest=build()
        write(MANIFEST,manifest)
    snapshot=json.loads(EVIDENCE.read_text(encoding='utf-8'))['before']
    present=[sql('SELECT COUNT(*) FROM `'+item['table']+'` WHERE id='+str(item['row']['id']))=='1' for item in manifest['rows']]
    assert not any(present) or all(present), 'Partial/colliding demo IDs; refusing further writes'
    if not any(present):
        # 第二步：一次事务插入新账号、窗口、餐品，失败整批回滚。
        tables={item['table'] for item in manifest['rows']}
        for table in tables:
            assert sql("SELECT ENGINE FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME="+value(table))=='InnoDB'
        sql('START TRANSACTION;\n'+'\n'.join(insert(item['table'],item['row']) for item in manifest['rows'])+'\nCOMMIT;')
    # 第三步：通过正常管理员钱包接口初始化演示余额，生成真实流水；同一编号可安全重试。
    admin=next(a for a in manifest['accounts'] if a['role']=='admin')
    student=next(a for a in manifest['accounts'] if a['name']=='答辩·正常余额学生')
    opener=urllib.request.build_opener(urllib.request.ProxyHandler({}),urllib.request.HTTPCookieProcessor(http.cookiejar.CookieJar()))
    def post(route,body):
        req=urllib.request.Request('http://127.0.0.1:8080'+route,data=json.dumps(body).encode(),headers={'Content-Type':'application/json'},method='POST')
        with opener.open(req,timeout=30) as response:
            payload=json.loads(response.read())
        assert payload['code']==1,payload.get('msg')
    post('/employee/login',{'username':admin['username'],'password':admin['password']})
    post('/payment/adjust',{'userId':student['id'],'balance':'300.00','expectedBalance':'0.00','requestId':'defense-initial-'+student['id'],'reason':'答辩演示专用账号初始化余额'})
    verify_preserved(snapshot)
    write(EVIDENCE,{'database':db.DB,'before':snapshot,'preserved':True,'verifiedAt':time.strftime('%Y-%m-%d %H:%M:%S'),'addedRows':len(manifest['rows'])})
    manifest['state']='complete'
    # 不再保存已入库的密码散列，账号明文仅保留在 Git 忽略的本地清单。
    for item in manifest['rows']:
        item['row'].pop('password',None);item['row'].pop('password_hash',None)
    write(MANIFEST,manifest)
    export_accounts(manifest)
    print('Demo created; original rows preserved. Accounts: .local/defense-demo.json')


if __name__=='__main__':
    main()
