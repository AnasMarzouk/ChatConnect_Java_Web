import subprocess, urllib.request, urllib.error, socket, time
from pathlib import Path
root=Path(__file__).resolve().parents[1]
import tempfile, shutil
classes=tempfile.TemporaryDirectory()
subprocess.run(['javac','--release','17','-encoding','UTF-8','-d',classes.name,*map(str,(root/'src/main/java/chatconnect').glob('*.java'))],check=True)
shutil.copytree(root/'src/main/resources/web',Path(classes.name)/'web')
p=subprocess.Popen(['java','-Dchatconnect.web.port=18080','-cp',classes.name,'chatconnect.Server','--console'],cwd=root,stdout=subprocess.PIPE,stderr=subprocess.STDOUT,text=True)
base='http://127.0.0.1:18080'
def req(path,body=None,token=None):
    r=urllib.request.Request(base+path,data=body.encode() if body is not None else None,headers={'X-Session':token} if token else {})
    try:
        with urllib.request.urlopen(r,timeout=3) as f:return f.status,f.read().decode()
    except urllib.error.HTTPError as e:return e.code,e.read().decode()
def awaitmsg(token, expected):
    result=''
    for i in range(30):
        st,msg=req('/api/messages',token=token);assert st==200,(st,msg);result+=msg+'\n'
        if expected in result:return
        time.sleep(.08)
    raise AssertionError(result)
try:
    for i in range(40):
        try:
            if req('/api/status')==(200,'OK'):break
        except OSError:time.sleep(.1)
    else:raise AssertionError('server startup')
    for path,expected in [('/','ChatConnect'),('/style.css',':root'),('/script.js','fetch(')]:
        st,txt=req(path);assert st==200 and expected in txt
    print('HTTP static assets: OK')
    assert req('/api/login','anas\nwrong')[0]==401
    assert req('/api/messages')[0]==401
    st,a=req('/api/login','anas\n1234'); assert st==200
    st,b=req('/api/login','sara\n1234'); assert st==200
    assert req('/api/login','anas\n1234')[0]==401
    print('Authentication and duplicate session rejection: OK')
    s=socket.create_connection(('127.0.0.1',5000),timeout=3);s.settimeout(3);f=s.makefile('rwb');f.write(b'LOGIN|amine|1234\n');f.flush();assert f.readline().strip()==b'OK'
    assert req('/api/send','Bonjour depuis le web !',a)==(200,'OK')
    awaitmsg(b,'MSG|anas|Bonjour depuis le web !')
    while True:
        if b'MSG|anas|Bonjour depuis le web !' in f.readline():break
    f.write('MSG|Bonjour depuis TCP é !\n'.encode());f.flush()
    awaitmsg(a,'MSG|amine|Bonjour depuis TCP é !');awaitmsg(b,'MSG|amine|Bonjour depuis TCP é !')
    print('Two web users + independent raw TCP client, both directions, UTF-8: OK')
    assert req('/api/send','a\nb',a)[0]==400
    assert req('/api/logout','',a)==(200,'OK')
    assert req('/api/messages',token=a)[0]==401
    awaitmsg(b,'INFO|anas a quitté le salon.')
    f.write(b'QUIT\n');f.flush();f.close();s.close()
    assert req('/api/logout','',b)[0]==200
    print('Logout, input validation, notification: OK')
finally:
    p.terminate();print(p.communicate(timeout=5)[0])
