"""Create/migrate only the isolated campus_repair database named in .local/runtime.json."""
import argparse
import hashlib
import json
import os
import re
import shutil
import subprocess
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def read_config(path):
    if not path.is_file():
        raise RuntimeError('Run setup-local.bat first to create .local/runtime.json.')
    config = json.loads(path.read_text(encoding='utf-8-sig'))
    if not re.fullmatch(r'campus_repair_[0-9]{8}', config.get('database', '')):
        raise RuntimeError('Only an isolated campus_repair_ database with eight digits is permitted.')
    if not config.get('username') or not isinstance(config.get('password'), str):
        raise RuntimeError('Set username and password in .local/runtime.json.')
    return config


def find_mysql(config):
    explicit = config.get('mysqlExecutable')
    if explicit:
        if not Path(explicit).is_file():
            raise RuntimeError('mysqlExecutable must point to mysql.exe in .local/runtime.json.')
        return explicit
    installed = shutil.which('mysql.exe')
    if installed:
        return installed
    for variable in ('ProgramW6432', 'ProgramFiles', 'ProgramFiles(x86)'):
        directory = os.environ.get(variable)
        if directory:
            servers = Path(directory) / 'MySQL'
            for candidate in sorted(servers.glob('MySQL Server 8.*/bin/mysql.exe')):
                if candidate.is_file():
                    return str(candidate)
    raise RuntimeError('MySQL client not found. Add mysql.exe to PATH or use setup-local.bat -MysqlExecutable with its full path.')


def query(sql, database=None, *, config=None):
    """Use stdin and a child-process password environment, never print credentials."""
    if config is None:
        config = CONFIG
    env = os.environ.copy()
    env['MYSQL_PWD'] = config['password']
    args = [find_mysql(config), '--no-defaults', '--host=127.0.0.1', '--port=3306',
            '--connect-timeout=5', '--user=' + config['username'],
            '--default-character-set=utf8mb4', '--batch', '--skip-column-names']
    if database:
        if database != config['database']:
            raise RuntimeError('Refusing to query a database outside the isolated local configuration.')
        args.append(database)
    result = subprocess.run(args, input=sql.encode('utf-8'), stdout=subprocess.PIPE,
                            stderr=subprocess.PIPE, env=env)
    if result.returncode:
        raise RuntimeError(result.stderr.decode('utf-8', errors='replace'))
    return result.stdout.decode('utf-8', errors='replace').strip()


def schema_exists(config):
    database = config['database']
    return bool(query(f"SELECT SCHEMA_NAME FROM information_schema.SCHEMATA WHERE SCHEMA_NAME='{database}'", config=config))


def prepare():
    """First import into an absent schema, then apply the versioned additive migration."""
    if not schema_exists(CONFIG):
        sql = (ROOT / 'backend/sql/reggie.sql').read_text(encoding='utf-8').replace('`reggie`', '`' + DB + '`')
        assert '`reggie`' not in sql
        # A concurrent creation must stop the import before any DROP TABLE statement.
        sql = sql.replace('CREATE DATABASE /*!32312 IF NOT EXISTS*/', 'CREATE DATABASE', 1)
        sql = sql.replace('/*!50013 DEFINER=`root`@`localhost` SQL SECURITY DEFINER */', '/*!50013 SQL SECURITY INVOKER */')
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

    for version, filename in [('V3', 'V3__canteen_forum.sql'), ('V4', 'V4__coupon_campaigns.sql'), ('V5', 'V5__campus_menu.sql')]:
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


def main():
    global CONFIG, DB
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--check-new-config', type=Path, help='Verify MySQL login and that the new database name is available.')
    args = parser.parse_args()
    try:
        if args.check_new_config:
            config = read_config(args.check_new_config)
            server_version = query('SELECT VERSION()', config=config)
            if not re.match(r'^8\.', server_version):
                raise RuntimeError('The local database must be MySQL 8.')
            if schema_exists(config):
                raise RuntimeError('The new database name is already in use. Rerun setup to select an unused name.')
            print('MySQL connection verified.')
            return
        CONFIG = read_config(ROOT / '.local/runtime.json')
        DB = CONFIG['database']
        prepare()
    except (RuntimeError, OSError, ValueError, AssertionError) as error:
        parser.exit(1, f'Local database setup failed: {error}\n')


if __name__ == '__main__':
    main()
else:
    CONFIG = read_config(ROOT / '.local/runtime.json')
    DB = CONFIG['database']
