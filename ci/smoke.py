"""Run on a disposable Android emulator with the APK installed."""
import subprocess
import time
import re
import xml.etree.ElementTree as ET

def adb(*args):
    return subprocess.check_output(['adb', *map(str,args)],timeout=40)

def launch():
    adb('shell','am','start','-W','-n','com.yyyytyx.leafwords/cn.words.MainActivity')

def screen():
    time.sleep(1)
    adb('shell','uiautomator','dump','/sdcard/test.xml')
    return ET.fromstring(adb('exec-out','cat','/sdcard/test.xml'))

def tap(label):
    for _ in range(7):
        try: tree=screen()
        except (ET.ParseError, subprocess.CalledProcessError): continue
        nodes=list(tree.iter('node'))
        if any(n.get('text','') in ("Pixel Launcher isn't responding", "Quickstep isn't responding") for n in nodes):
            wait=next(n for n in nodes if n.get('text')=='Wait')
            l,t,r,b=map(int,re.findall(r'\d+',wait.get('bounds')))
            adb('shell','input','tap',(l+r)//2,(t+b)//2)
            continue
        for node in tree.iter('node'):
            if label in (node.get('text'),node.get('content-desc')):
                l,t,r,b=map(int,re.findall(r'\d+',node.get('bounds')))
                print('Tap',label,flush=True)
                adb('shell','input','tap',(l+r)//2,(t+b)//2)
                return
    raise AssertionError((label,[n.get('text') for n in tree.iter('node')]))

if __name__=='__main__':
    launch()
    tap('＋ 添加')
    tap('示例')
    tap('预览')
    tap('保存')
    tap('显示中文')
    tap('隐藏中文')
    tap('选择张数')
    tap('开始复习')
    tap('bloom')
    audio=adb('shell','dumpsys','audio').decode(errors='replace')
    print('Audio playback:',[l.strip()[:230] for l in audio.splitlines() if 'soundpool' in l.lower() and 'USAGE_MEDIA' in l][-2:])
    tap('再练')
    tap('只练未记住的 · 1 张')
    adb('shell','am','force-stop','com.yyyytyx.leafwords')
    launch()
    tap('选择张数')
    tap('继续本轮')
    tap('bloom')
    tap('记住了')
    tap('返回首页')
    tap('最近练过')
    tap('bloom')
    assert any('开花' in n.get('text','') for n in screen().iter('node'))
    print('PASS')
