"""Create/migrate only the isolated campus_repair database named in .local/runtime.json."""
import hashlib
import json
import os
import re
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CONFIG = json.loads((ROOT / '.local/runtime.json').read_text(encoding='utf-8-sig'))
DB = CONFIG['database']
assert re.fullmatch(r'campus_repair_\d{8}', DB), 'Only isolated campus_repair_YYYYMMDD databases are permitted'
MYSQL = CONFIG.get('mysqlExecutable', r'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe')


def query(sql, database=None):
    """Use stdin and a child-process password environment, never print credentials."""
    env = os.environ.copy()
    env['MYSQL_PWD'] = CONFIG['password']
    args = [MYSQL, '--host=127.0.0.1', '--user=' + CONFIG['username'],
            '--default-character-set=utf8mb4', '--batch', '--skip-column-names']
    if database:
        assert database == DB
        args.append(database)
    result = subprocess.run(args, input=sql.encode('utf-8'), stdout=subprocess.PIPE,
                            stderr=subprocess.PIPE, env=env)
    if result.returncode:
        raise RuntimeError(result.stderr.decode('utf-8', errors='replace'))
    return result.stdout.decode('utf-8', errors='replace').strip()


def prepare():
    """First import into an absent schema, then apply the versioned additive migration."""
    exists = query("SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='" + DB + "'")
    if not exists:
        sql = (ROOT / 'backend/sql/reggie.sql').read_text(encoding='utf-8').replace('`reggie`', '`' + DB + '`')
        assert '`reggie`' not in sql
        query(sql)
        query('CREATE TABLE schema_migration (version varchar(32) PRIMARY KEY, checksum char(64) NOT NULL, applied_at datetime NOT NULL DEFAULT CURRENT_TIMESTAMP)', DB)
        query("INSERT INTO schema_migration(version,checksum) VALUES ('baseline','" + hashlib.sha256(sql.encode()).hexdigest() + "')", DB)
    else:
        marker = query("SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA='" + DB + "' AND TABLE_NAME='schema_migration'")
        if marker != '1':
            raise RuntimeError('Existing database has no ownership/migration marker; refusing changes')
    migration = (ROOT / 'backend/sql/migrations/V2__security_wallet.sql').read_text(encoding='utf-8')
    checksum = hashlib.sha256(migration.encode()).hexdigest()
    applied = query("SELECT checksum FROM schema_migration WHERE version='V2'", DB)
    if applied:
        assert applied == checksum, 'Applied migration changed; create a new migration instead'
        print(DB + ': V2 already applied; no changes')
    else:
        if query('SELECT phone FROM user GROUP BY phone HAVING COUNT(*)>1 LIMIT 1', DB):
            raise RuntimeError('Duplicate phone numbers; resolve data before adding the unique constraint')
        query(migration, DB)
        query("INSERT INTO schema_migration(version,checksum) VALUES ('V2','" + checksum + "')", DB)
        print(DB + ': baseline and V2 applied successfully')

    for version, filename in [('V3', 'V3__canteen_forum.sql'), ('V4', 'V4__coupon_campaigns.sql')]:
        migration = (ROOT / 'backend/sql/migrations' / filename).read_text(encoding='utf-8')
        checksum = hashlib.sha256(migration.encode()).hexdigest()
        applied = query(f"SELECT checksum FROM schema_migration WHERE version='{version}'", DB)
        if applied:
            assert applied == checksum, 'Applied migration changed; create a new migration instead'
            print(DB + f': {version} already applied; no changes')
            continue
        query(migration, DB)
        query(f"INSERT INTO schema_migration(version,checksum) VALUES ('{version}','{checksum}')", DB)
        print(DB + f': {version} applied successfully')


if __name__ == '__main__':
    prepare()
