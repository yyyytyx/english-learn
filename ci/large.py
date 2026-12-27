"""Migration and search test for the disposable Gradle debug emulator only."""
import os, subprocess, sqlite3, time, tempfile
from smoke import adb, launch, tap, screen

pkg='com.yyyytyx.leafwords'
assert os.environ.get('GITHUB_ACTIONS')=='true'
assert adb('shell','getprop','ro.kernel.qemu').strip()==b'1'
with tempfile.TemporaryDirectory() as folder:
    path=folder+'/legacy.db'
    db=sqlite3.connect(path)
    db.executescript("""
    PRAGMA user_version=1;
    CREATE TABLE cards(id INTEGER PRIMARY KEY AUTOINCREMENT,raw TEXT,at INTEGER DEFAULT 0,star INTEGER DEFAULT 0,example INTEGER DEFAULT 0,photo BLOB,known INTEGER DEFAULT 0);
    CREATE TABLE rounds(id INTEGER PRIMARY KEY,data TEXT);
    CREATE TABLE draft(id INTEGER PRIMARY KEY,card INTEGER,raw TEXT,photo BLOB);
    """)
    picture=open('app/src/main/res/drawable-nodpi/turtle.png','rb').read()
    db.executemany('INSERT INTO cards(raw,photo) VALUES(?,?)',
        ((f'单词：word{i:05}\n释义：第{i}个\n例句：Example {i} | 测试',picture if i%100==0 else None) for i in range(10000)))
    db.commit()
    db.close()
    subprocess.run(['adb','shell','run-as',pkg,'mkdir','-p','databases'],check=True)
    with open(path,'rb') as source:
        subprocess.run(['adb','shell','-T','run-as',pkg,'tee','databases/ming.db'],stdin=source,stdout=subprocess.DEVNULL,check=True)
start=time.monotonic()
launch()
tap('搜索单词或中文释义')
print('10k migration + launch + first UI probe (s)',round(time.monotonic()-start,2))
adb('shell','input','text','00100')
tap('word00100')
assert any('第100个' in n.get('text','') for n in screen().iter('node'))
adb('shell','am','force-stop',pkg)
launch()
tap('选择张数')
assert any('10000' in n.get('text','') for n in screen().iter('node'))
tap('全部')
tap('开始复习')
time.sleep(1)
adb('shell','input','tap','500','900')
tap('记住了')
time.sleep(1)
adb('shell','am','force-stop',pkg)
launch()
tap('选择张数')
assert any('1 / 10000' in n.get('text','') for n in screen().iter('node'))
print('PASS: 10000 cards, 100 images, migration, search, scoring and resume')
