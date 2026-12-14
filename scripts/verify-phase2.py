"""Real HTTP/MySQL regression. Creates fixtures only in the isolated repair database."""
import concurrent.futures
import http.cookiejar
import importlib.util
import json
import time
import socket
import base64
import hashlib
import hmac
import urllib.error
import urllib.request
from decimal import Decimal
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
spec = importlib.util.spec_from_file_location('localdb', ROOT / 'scripts/prepare-local-db.py')
db = importlib.util.module_from_spec(spec)
spec.loader.exec_module(db)
RUN = str(time.time_ns())
RESULTS = []


def sql(statement):
    return db.query(statement, db.DB)


class Client:
    def __init__(self, token=None):
        self.token = token
        self.jar = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), urllib.request.HTTPCookieProcessor(self.jar))

    def call(self, method, path, body=None, port=8080):
        headers = {'Content-Type': 'application/json'}
        if self.token:
            headers['Authorization'] = 'Bearer ' + self.token
        request = urllib.request.Request('http://127.0.0.1:' + str(port) + path,
                                         data=None if body is None else json.dumps(body).encode(), headers=headers, method=method)
        try:
            response = self.opener.open(request, timeout=30)
        except urllib.error.HTTPError as error:
            response = error
        raw = response.read()
        try:
            payload = json.loads(raw)
        except ValueError:
            payload = {'rawLength': len(raw)}
        return response.status, payload


def check(name, condition):
    RESULTS.append({'test': name, 'passed': bool(condition)})
    print(('PASS ' if condition else 'FAIL ') + name, flush=True)
    assert condition, name


def ok(result):
    return result[0] == 200 and result[1].get('code') == 1


def new_student():
    phone = '19' + str(time.time_ns())[-9:]
    result = Client().call('POST', '/userAuth/register', {'phone': phone, 'studentNo':'07'+phone[-8:], 'password': 'Fixture-pass-2026'})
    assert ok(result), result
    user = result[1]['data']['user']
    assert 'passwordHash' not in user
    return Client(result[1]['data']['token']), int(user['id']), phone


def employee(name):
    client = Client()
    result = client.call('POST', '/employee/login', {'username': name, 'password': '123456'})
    assert ok(result), result
    assert 'password' not in result[1]['data']
    return client


def adjust(admin, uid, amount, key):
    return admin.call('POST', '/payment/adjust', {'userId': str(uid), 'balance': amount, 'requestId': RUN + key, 'reason': 'phase2 regression'})


def balance(uid):
    return Decimal(sql('SELECT balance FROM user WHERE id=' + str(uid)))


def seed_orders(uid, count, cents=10000):
    start = time.time_ns()
    ids = [start + n for n in range(count)]
    for oid in ids:
        sql(f"INSERT INTO orders(id,number,user_id,merchant_id,status,amount,order_time,pay_method) VALUES ({oid},'{oid}',{uid},1,1,{cents},NOW(),3)")
    return ids


def concurrent_calls(token, ids, path):
    def call(oid):
        return Client(token).call('POST', path, {'orderId': str(oid)})
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        return list(pool.map(call, ids))


def websocket(client, merchant_id, port=8080):
    connection = socket.create_connection(('127.0.0.1', port), timeout=5)
    cookie = '; '.join(c.name + '=' + c.value for c in client.jar)
    if port == 3001:
        cookie = cookie.replace('JSESSIONID=', 'CAMPUS_MERCHANT=')
    request = (f'GET /ws/order?merchantId={merchant_id} HTTP/1.1\r\nHost: 127.0.0.1:{port}\r\n'
               'Upgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\n'
               'Sec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\nOrigin: http://127.0.0.1:3001\r\n'
               f'Cookie: {cookie}\r\n\r\n')
    connection.sendall(request.encode())
    data = b''
    while b'\r\n\r\n' not in data:
        chunk = connection.recv(1)
        if not chunk:
            break
        data += chunk
    return connection, int(data.split(b' ')[1])


def extended(student, uid, other, other_id, admin, merchant, did, price):
    # Credential namespace collision must not grant employee privileges.
    def b64(value):
        return base64.urlsafe_b64encode(value).rstrip(b'=')
    uid_collision = int(sql('SELECT COUNT(*) FROM user WHERE id=1')) == 0
    if uid_collision:
        sql("INSERT INTO user(id,phone,name,status,balance,token_version) VALUES(1,'19900000001','collision fixture',1,0,0)")
        try:
            now = int(time.time())
            header = b64(b'{"alg":"HS256","typ":"JWT"}')
            payload = b64(json.dumps({'sub': '1', 'iss': 'campus-canteen', 'iat': now, 'exp': now + 60, 'type': 'user', 'version': 0}).encode())
            unsigned = header + b'.' + payload
            signature = b64(hmac.new(db.CONFIG['jwtSecret'].encode(), unsigned, hashlib.sha256).digest())
            collision = Client((unsigned + b'.' + signature).decode())
            check('student id matching admin id stays student', ok(collision.call('GET', '/userAuth/current')) and collision.call('GET', '/employee/page?page=1&pageSize=10')[0] == 403)
        finally:
            sql('DELETE FROM user WHERE id=1')
    third = employee('lisi')
    unpaid = seed_orders(uid, 1)[0]
    check('other student cannot read order', not ok(other.call('GET', '/order/' + str(unpaid))))
    check('other merchant cannot read order', not ok(third.call('GET', '/order/' + str(unpaid))))
    check('other merchant cannot change order state', not ok(third.call('PUT', '/order', {'id': str(unpaid), 'status': 3})))
    check('unpaid cancellation is repeatable and keeps balance', ok(student.call('PUT', '/order/cancel/' + str(unpaid), {})) and ok(student.call('PUT', '/order/cancel/' + str(unpaid), {})) and sql(f'SELECT COUNT(*) FROM balance_record WHERE order_id={unpaid}') == '0')
    paid = seed_orders(uid, 1)[0]
    before = balance(uid)
    assert ok(student.call('POST', '/payment/balance', {'orderId': str(paid)}))
    check('other merchant cannot refund order', not ok(third.call('POST', '/payment/refund/' + str(paid), {'reason': 'forged'})))
    check('student cannot skip cooking state', student.call('PUT', '/order', {'id': str(paid), 'status': 5})[0] == 403)
    check('merchant rejects paid order with atomic refund', ok(merchant.call('PUT', '/order', {'id': str(paid), 'status': 6})) and balance(uid) == before)
    flow = seed_orders(uid, 1)[0]
    assert ok(student.call('POST', '/payment/balance', {'orderId': str(flow)}))
    initial_exp = int(sql(f'SELECT exp FROM user WHERE id={uid}'))
    for state in (3, 4):
        assert ok(merchant.call('PUT', '/order', {'id': str(flow), 'status': state}))
    assert not ok(merchant.call('PUT', '/order', {'id': str(flow), 'status': 5}))
    assert ok(student.call('PUT', f'/order/pickup/{flow}'))
    assert ok(student.call('PUT', f'/order/pickup/{flow}'))
    check('order state timestamps and completion reward are idempotent', sql(f'SELECT accepted_time IS NOT NULL AND completed_time IS NOT NULL AND picked_up_time IS NOT NULL FROM orders WHERE id={flow}') == '1' and int(sql(f'SELECT exp FROM user WHERE id={uid}')) == initial_exp + 10)
    # A real address belonging to the second student must not be accepted.
    address = other.call('POST', '/addressBook', {'consignee': 'fixture', 'phone': '19900000002', 'sex': '1', 'detail': 'fixture address'})
    assert ok(address), address
    address_id = sql(f'SELECT id FROM address_book WHERE user_id={other_id} LIMIT 1')
    check('address ownership enforced on reads', not ok(student.call('GET', '/addressBook/' + address_id)))
    student.call('DELETE', '/shoppingCart/clean')
    assert ok(student.call('POST', '/shoppingCart/add', {'dishId': str(did)}))
    check('foreign delivery address rejected', not ok(student.call('POST', '/order/submit', {'deliveryType': 2, 'addressBookId': address_id})))
    try:
        sql(f'UPDATE dish SET status=0 WHERE id={did}')
        check('sold-out item rejected at submit', not ok(student.call('POST', '/order/submit', {})))
        sql(f'UPDATE dish SET status=1,price=price+100 WHERE id={did}')
        assert ok(student.call('POST', '/order/submit', {}))
        latest = sql(f'SELECT amount FROM orders WHERE user_id={uid} ORDER BY id DESC LIMIT 1')
        check('price changes after cart insertion applied at submit', Decimal(latest) == price + 100)
    finally:
        sql(f'UPDATE dish SET status=1,price={price} WHERE id={did}')
    # Coupons are scoped, consumed once and released on cancellation.
    coupon = time.time_ns()
    owned = coupon + 1
    foreign = coupon + 2
    sql(f"INSERT INTO coupon(id,name,amount,min_amount,status,create_time,update_time) VALUES ({coupon},'fixture',100,0,1,NOW(),NOW())")
    sql(f'INSERT INTO user_coupon(id,user_id,coupon_id,status,expire_time,create_time) VALUES ({owned},{uid},{coupon},0,NOW()+INTERVAL 1 DAY,NOW()),({foreign},{other_id},{coupon},0,NOW()+INTERVAL 1 DAY,NOW())')
    assert ok(student.call('POST', '/shoppingCart/add', {'dishId': str(did)}))
    check('foreign coupon rejected', not ok(student.call('POST', '/order/submit', {'userCouponId': str(foreign)})))
    sql(f'UPDATE coupon SET merchant_id=999 WHERE id={coupon}')
    check('coupon merchant scope enforced', not ok(student.call('POST', '/order/submit', {'userCouponId': str(owned)})))
    sql(f'UPDATE coupon SET merchant_id=NULL WHERE id={coupon}')
    check('valid coupon accepted', ok(student.call('POST', '/order/submit', {'userCouponId': str(owned)})))
    coupon_order = sql(f'SELECT order_id FROM user_coupon WHERE id={owned}')
    check('coupon discount comes from server', Decimal(sql(f'SELECT amount FROM orders WHERE id={coupon_order}')) == max(Decimal(0), price - 100))
    assert ok(student.call('PUT', '/order/cancel/' + coupon_order, {}))
    check('cancel returns reserved coupon', sql(f'SELECT status FROM user_coupon WHERE id={owned}') == '0')
    for client, mid, port, expected, name in ((Client(), 1, 8080, False, 'anonymous websocket denied'), (merchant, 2, 8080, False, 'foreign merchant websocket denied'), (merchant, 1, 3001, True, 'merchant websocket proxy authenticated')):
        connection, status = websocket(client, mid, port)
        connection.close()
        check(name, (status == 101) == expected)
    connection, status = websocket(merchant, 1)
    try:
        assert status == 101
        data = connection.recv(8192)
        notify_order = seed_orders(uid, 1)[0]
        assert ok(student.call('POST', '/payment/balance', {'orderId': str(notify_order)}))
        while b'new_order' not in data:
            data += connection.recv(8192)
        check('paid order notification arrives after committed payment', b'new_order' in data and sql(f'SELECT COUNT(*) FROM balance_record WHERE order_id={notify_order} AND type=2') == '1')
    finally:
        connection.close()


def run():
    anon = Client()
    admin = employee('admin')
    merchant = employee('zhangsan')
    student, uid, phone = new_student()
    other, other_id, _ = new_student()
    check('anonymous mutation rejected', anon.call('PUT', '/canteen', {'id': 1, 'name': 'forged'})[0] == 401)
    check('student admin orders rejected', student.call('GET', '/order/page?page=1&pageSize=10')[0] == 403)
    check('student employee list rejected', student.call('GET', '/employee/page?page=1&pageSize=10')[0] == 403)
    check('phone-only login rejected', not ok(anon.call('POST', '/userAuth/login', {'phone': phone})))
    check('password login succeeds', ok(anon.call('POST', '/userAuth/login', {'phone': phone, 'password': 'Fixture-pass-2026'})))
    check('invalid bearer rejected', Client('forged').call('GET', '/userAuth/current')[0] == 401)
    check('public catalog accessible', ok(anon.call('GET', '/canteen/list')))
    check('traversal rejected', anon.call('GET', '/common/download?name=..%2Fapplication.yml')[0] == 400)
    check('missing image is 404', anon.call('GET', '/common/download?name=nonexistent_phase2.png')[0] == 404)
    check('student adjustment forbidden', student.call('POST', '/payment/adjust', {})[0] == 403)
    check('other wallet records denied', not ok(student.call('GET', '/payment/records?userId=' + str(other_id))))
    check('admin adjustment succeeds', ok(adjust(admin, uid, 500, 'initial')))
    check('adjustment retry idempotent', ok(adjust(admin, uid, 500, 'initial')) and sql(f'SELECT COUNT(*) FROM balance_record WHERE user_id={uid} AND type=4') == '1')
    check('conflicting adjustment retry rejected', not ok(adjust(admin, uid, 999, 'initial')) and balance(uid) == 500)
    ids = seed_orders(uid, 8)
    responses = concurrent_calls(student.token, ids, '/payment/balance')
    check('8 concurrent 100-yuan orders allow exactly 5 with 500 yuan', sum(ok(r) for r in responses) == 5 and balance(uid) == 0)
    check('one ledger per successful order', sql(f'SELECT COUNT(*) FROM balance_record WHERE user_id={uid} AND type=2') == '5')
    check('another student cannot pay order', not ok(other.call('POST', '/payment/balance', {'orderId': str(ids[0])})))
    check('only wallet payment accepted', not ok(student.call('POST', '/payment/pay', {'orderId': str(ids[0]), 'payMethod': 1})))
    adjust(admin, uid, 500, 'sameorder')
    single = seed_orders(uid, 1)[0]
    responses = concurrent_calls(student.token, [single] * 8, '/payment/balance')
    check('same order 8 retries debit once', all(ok(r) for r in responses) and balance(uid) == 400 and sql(f'SELECT COUNT(*) FROM balance_record WHERE order_id={single} AND type=2') == '1')
    with concurrent.futures.ThreadPoolExecutor(max_workers=8) as pool:
        responses = list(pool.map(lambda _: merchant.call('POST', '/payment/refund/' + str(single), {'reason': 'regression refund'}), range(8)))
    check('same order 8 refunds credit once', all(ok(r) for r in responses) and balance(uid) == 500 and sql(f'SELECT COUNT(*) FROM balance_record WHERE order_id={single} AND type=3') == '1')
    check('cancelled order cannot pay', not ok(student.call('POST', '/payment/balance', {'orderId': str(single)})))
    rollback = seed_orders(uid, 1)[0]
    trigger = 'phase2_fail_' + RUN
    sql(f"DELIMITER $$\nCREATE TRIGGER {trigger} BEFORE INSERT ON balance_record FOR EACH ROW BEGIN IF NEW.order_id={rollback} THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='phase2 forced rollback'; END IF; END$$\nDELIMITER ;")
    try:
        check('ledger failure rolls back order and balance', not ok(student.call('POST', '/payment/balance', {'orderId': str(rollback)})) and balance(uid) == 500 and sql(f'SELECT status FROM orders WHERE id={rollback}') == '1')
    finally:
        sql('DROP TRIGGER ' + trigger)
    dish = sql('SELECT d.id,d.merchant_id,d.price FROM dish d JOIN merchant m ON m.id=d.merchant_id WHERE d.status=1 AND d.is_deleted=0 AND m.status=1 LIMIT 1').split()
    did, mid, price = int(dish[0]), int(dish[1]), Decimal(dish[2])
    result = student.call('POST', '/shoppingCart/add', {'dishId': str(did), 'amount': 1, 'merchantId': 999, 'userId': str(other_id), 'number': 99})
    check('cart ignores client price owner merchant and quantity', ok(result) and Decimal(str(result[1]['data']['amount'])) == price and int(result[1]['data']['merchantId']) == mid and int(result[1]['data']['userId']) == uid and result[1]['data']['number'] == 1)
    sql(f'UPDATE shopping_cart SET amount=1 WHERE user_id={uid}')
    result = student.call('POST', '/order/submit', {'amount': 1, 'userId': str(other_id), 'merchantId': 999, 'status': 5, 'deliveryType': 1, 'couponAmount': 999999})
    check('submit reprices corrupt cart and ignores forged order fields', ok(result))
    created = sql(f'SELECT amount,merchant_id,status FROM orders WHERE user_id={uid} AND id NOT IN ({",".join(map(str,ids+[single,rollback]))}) ORDER BY order_time DESC LIMIT 1').split()
    check('stored order has authoritative price merchant and unpaid status', Decimal(created[0]) == price and int(created[1]) == mid and created[2] == '1')
    foreign_dish = sql('SELECT id FROM dish WHERE merchant_id<>1 LIMIT 1')
    before = sql('SELECT status FROM dish WHERE id=' + foreign_dish)
    check('merchant cannot modify another merchant dish', not ok(merchant.call('POST', '/dish/status/0?ids=' + foreign_dish, {})) and sql('SELECT status FROM dish WHERE id=' + foreign_dish) == before)
    check('profile cannot overwrite wallet', ok(student.call('PUT', '/user/update', {'balance': 999999, 'name': 'phase2 student'})) and balance(uid) == 500)
    check('frontend admin proxy works', ok(anon.call('GET', '/api/canteen/list', port=3000)))
    check('frontend merchant proxy works', ok(anon.call('GET', '/api/canteen/list', port=3001)))
    extended(student, uid, other, other_id, admin, merchant, did, price)
    check('student logout invalidates existing token', ok(other.call('POST', '/userAuth/logout', {})) and other.call('GET', '/userAuth/current')[0] == 401)
    sql(f'UPDATE user SET status=0 WHERE id={uid}')
    check('disabled student token immediately rejected', student.call('GET', '/userAuth/current')[0] == 401)
    sql(f'UPDATE user SET status=1 WHERE id={uid}')
    check('employee password upgraded from MD5', sql("SELECT password LIKE 'pbkdf2$%' FROM employee WHERE username='admin'") == '1')


if __name__ == '__main__':
    try:
        run()
    finally:
        target = ROOT / 'docs/phase2-evidence/integration.json'
        target.parent.mkdir(parents=True, exist_ok=True)
        target.write_text(json.dumps({'database': db.DB, 'run': RUN, 'checks': RESULTS}, ensure_ascii=False, indent=2), encoding='utf-8')
