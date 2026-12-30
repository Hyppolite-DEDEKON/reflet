"""Teste le serveur et la page dans Chrome : python3 test/browser_test.py CLASSES PORTRAIT.h264 PAYSAGE.h264"""
import subprocess, sys, time, socket, os, threading
from playwright.sync_api import sync_playwright
C, A, B = sys.argv[1:4]; root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
p = subprocess.Popen(['java','-cp',C,'ServerHarness',root+'/app/src/main/assets',A,B,'18080'],stdin=subprocess.PIPE,stdout=subprocess.PIPE,text=True,bufsize=1)
log=[]; threading.Thread(target=lambda:[log.append(l.strip()) for l in p.stdout],daemon=True).start()
def cmd(s): p.stdin.write(s+'\n'); p.stdin.flush()
fails=0
def check(n,ok,extra=''):
    global fails; fails+=not ok; print('OK  ' if ok else 'ÉCHEC',n,extra)
def raw(req):
    s=socket.create_connection(('127.0.0.1',18080)); s.sendall(req.encode()); d=s.recv(200).decode('latin1'); s.close(); return d.split('\r\n')[0]
time.sleep(1.5)
U='http://127.0.0.1:18080/'
check('Host étranger refusé','403' in raw('GET / HTTP/1.1\r\nHost: evil.com\r\n\r\n'))
check('Origin étranger refusé','403' in raw('GET /ws HTTP/1.1\r\nHost: 127.0.0.1:18080\r\nOrigin: http://evil.com\r\nSec-WebSocket-Key: x\r\n\r\n'))
check('Chemin inconnu refusé','404' in raw('GET /../AndroidManifest.xml HTTP/1.1\r\nHost: 127.0.0.1:18080\r\n\r\n'))
with sync_playwright() as pw:
    b=pw.chromium.launch(executable_path=os.environ.get('CHROME','/usr/bin/google-chrome'),args=['--autoplay-policy=user-gesture-required','--no-sandbox'])
    x=b.new_context(locale='fr-FR',viewport={'width':1280,'height':800}); g=x.new_page(); errs=[]; got=[]
    g.on('pageerror',lambda e:errs.append(str(e)))
    g.on('websocket',lambda w:w.on('framereceived',lambda d:got.append(d if isinstance(d,str) else len(d))))
    g.goto(U); g.wait_for_function("document.getElementById('title').textContent.startsWith('Confirmez')")
    n=g.text_content('#art'); check('Même nombre des deux côtés',any(l.startswith('REQ '+n) for l in log),n)
    time.sleep(1); check('Aucune image avant accord',not any(isinstance(d,int) for d in got)); g.screenshot(path='/tmp/s1.png')
    cmd('ok'); time.sleep(4)
    T=lambda:g.evaluate("[v.currentTime,v.videoWidth,v.videoHeight,v.getVideoPlaybackQuality().totalVideoFrames,v.getVideoPlaybackQuality().droppedVideoFrames,v.error&&v.error.message]".replace('v.',"document.getElementById('v')."))
    a=T(); time.sleep(3); c=T(); check('Vidéo lue en portrait',c[0]-a[0]>2.5 and c[1]==886 and c[2]==1920,f'{a} {c}')
    check('Retard de lecture < 300 ms',int(g.text_content('#lag').split()[0])<300,g.text_content('#lag')); g.screenshot(path='/tmp/s2.png')
    cmd('still'); time.sleep(6); cmd('move'); time.sleep(2.5); a=T(); time.sleep(2); c=T(); check('Reprise après 6 s d’écran immobile',c[0]-a[0]>1.5 and not c[5],f'{a} {c}')
    cmd('rotate'); time.sleep(4); a=T(); time.sleep(2); c=T(); check('Rotation en paysage',c[1]==1600 and c[2]==720 and c[0]-a[0]>1.5,str(c)); g.screenshot(path='/tmp/s3.png')
    cmd('hide'); time.sleep(.5); got.clear(); time.sleep(1.5); check('Masquer : plus rien n’est envoyé',not any(isinstance(d,int) for d in got) and g.is_visible('#cover')); g.screenshot(path='/tmp/s4.png')
    cmd('live'); time.sleep(4); a=T(); time.sleep(1.5); c=T(); check('Retour du direct',c[0]>a[0]+1 and not g.is_visible('#cover'))
    cmd('pause'); time.sleep(.5); got.clear(); time.sleep(1); check('Pause : image figée',not any(isinstance(d,int) for d in got) and g.text_content('#status')=='En pause'); cmd('live'); time.sleep(3)
    check('Son proposé au centre',g.is_visible('#askon')); g.screenshot(path='/tmp/s7.png')
    cmd('mute'); time.sleep(.5); check('Son absent signalé',g.is_visible('#nosnd') and not g.is_visible('#askon')); cmd('live'); time.sleep(3)
    g.click('#askon'); time.sleep(1); check('Invitation retirée après le clic',not g.is_visible('#ask')); check('Son activé',g.evaluate("audio.state")=='running' and g.evaluate("playAt>audio.currentTime"))
    check('Téléphone prévenu : son joué ici',log[-1].endswith('SON 1'),log[-1])
    g.click('#snd'); time.sleep(.5); check('Téléphone prévenu : son coupé ici',log[-1].endswith('SON 0'),log[-1]); g.click('#snd'); time.sleep(.5)
    cmd('suspend'); time.sleep(.5); got.clear(); time.sleep(1); check('Verrouillé : connecté, rien n’est envoyé',not any(isinstance(d,int) for d in got) and g.text_content('#status')=='Téléphone verrouillé' and g.is_visible('#cover')); g.screenshot(path='/tmp/s8.png')
    time.sleep(3); cmd('back'); time.sleep(4); a=T(); time.sleep(1.5); c=T(); check('Reprise après verrouillage : image',c[0]>a[0]+1 and not g.is_visible('#cover'),f'{a} {c}')
    q=g.evaluate("playAt"); time.sleep(1); check('Reprise après verrouillage : son',g.evaluate("playAt")>q+.3 and [l for l in log if l.startswith('VIEWERS')][-1].endswith('SON 1'))
    cmd('rotate'); time.sleep(3)
    g.click('#pen'); bx=g.locator('#ink').bounding_box(); g.mouse.move(bx['x']+50,bx['y']+50); g.mouse.down(); g.mouse.move(bx['x']+200,bx['y']+120,steps=5); g.mouse.up()
    check('Annotation dessinée',g.evaluate("[...ink.getContext('2d').getImageData(0,0,ink.width,ink.height).data].some(x=>x)"))
    with g.expect_download() as d: g.click('#shot')
    check('Capture PNG',d.value.suggested_filename.endswith('.png'))
    k=len([l for l in log if l.startswith('REQ')]); g.reload(); time.sleep(3); a=T(); time.sleep(1.5); c=T()
    check('Reconnexion sans nouvelle demande',k==len([l for l in log if l.startswith('REQ')]) and c[0]>a[0]+1,str(c))
    # Le port change à chaque partage : l'ordinateur doit garder son identifiant.
    q=subprocess.Popen(['java','-cp',C,'ServerHarness',root+'/app/src/main/assets',A,B,'0'],stdin=subprocess.PIPE,stdout=subprocess.PIPE,text=True)
    port=int(q.stdout.readline().split()[1]); check('Port au hasard entre 7000 et 9999',7000<=port<=9999,port)
    o=x.new_page(); o.goto(f'http://127.0.0.1:{port}/'); o.wait_for_function("document.getElementById('title').textContent.startsWith('Confirmez')")
    check('Même identifiant sur un autre port',o.evaluate('id')==g.evaluate('id')); o.close(); q.kill()
    # Deuxième ordinateur sur écran immobile
    cmd('still'); time.sleep(.5); y=b.new_context(locale='fr-FR',viewport={'width':1280,'height':800}); h=y.new_page(); h.goto(U); time.sleep(1.5); cmd('ok'); time.sleep(3)
    check('2e ordinateur, écran immobile : image visible',h.evaluate("document.getElementById('v').videoWidth")==1600 and not h.is_visible('#cover')); h.screenshot(path='/tmp/s5.png'); cmd('move')
    for i in range(3):
        r=b.new_context(locale='fr-FR').new_page() if i==0 else r
        if i==0: r.goto(U)
        else: r.click('#again')
        r.wait_for_function("document.getElementById('title').textContent.startsWith('Confirmez')"); time.sleep(.3); cmd('no'); r.wait_for_function("document.getElementById('title').textContent.startsWith('Demande')")
    r.click('#again'); time.sleep(.8); check('Bloqué après 3 refus',r.text_content('#title')=='Ordinateur bloqué')
    cmd('lock'); time.sleep(1); check('Verrouillage : page de fin',g.text_content('#title')=='Partage arrêté' and 'verrouillé' in g.text_content('#text')); g.screenshot(path='/tmp/s6.png')
    try: raw('GET / HTTP/1.1\r\n\r\n'); check('Port fermé',False)
    except OSError: check('Port fermé',True)
    check('Aucune erreur JavaScript',not errs,str(errs)); b.close()
cmd('quit'); print('échecs :',fails); sys.exit(fails>0)
